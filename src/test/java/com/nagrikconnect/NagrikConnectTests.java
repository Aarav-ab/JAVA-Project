package com.nagrikconnect;

import com.nagrikconnect.config.AppConfig;
import com.nagrikconnect.config.DatabaseManager;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.model.CivicModels;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.User;
import com.nagrikconnect.repository.JdbcCivicRepository;
import com.nagrikconnect.repository.JdbcComplaintRepository;
import com.nagrikconnect.service.*;
import com.nagrikconnect.util.AppUtils;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Consolidated JUnit 5 test suite covering input validation, bcrypt hashing,
 * smart department routing, SQLite persistence, authentication, complaint lifecycle,
 * field worker dispatch, citizen feedback, analytics, and advisories.
 */
class NagrikConnectTests {

    @Nested
    class ValidationAndCryptoTests {

        @Test
        void validatesEmailsCorrectly() {
            assertTrue(AppUtils.isValidEmail("citizen123@gmail.com"));
            assertTrue(AppUtils.isValidEmail("user.name+1@thapar.edu"));
            assertFalse(AppUtils.isValidEmail("invalid-email"));
            assertFalse(AppUtils.isValidEmail("user@.com"));
        }

        @Test
        void validatesPhonesAndPincodes() {
            assertTrue(AppUtils.isValidPhone("+91 98765 43210"));
            assertTrue(AppUtils.isValidPhone("9876543210"));
            assertFalse(AppUtils.isValidPhone("12345"));
            assertTrue(AppUtils.isValidPincode("560038"));
            assertFalse(AppUtils.isValidPincode("56003"));
            assertFalse(AppUtils.isValidPincode("56A038"));
        }

        @Test
        void validatesPasswordComplexity() {
            assertTrue(AppUtils.isStrongPassword("Citizen@123"));
            assertFalse(AppUtils.isStrongPassword("weak"));
            assertFalse(AppUtils.isStrongPassword("nouppercase1@"));
            assertFalse(AppUtils.isStrongPassword("NoSpecial123"));
            assertFalse(AppUtils.isStrongPassword("NoNumber@Abc"));
        }

        @Test
        void hashesAndVerifiesBcryptPasswords() {
            String hash = AppUtils.hashPassword("Citizen@123");
            assertTrue(AppUtils.verifyPassword("Citizen@123", hash));
            assertFalse(AppUtils.verifyPassword("WrongPassword", hash));
        }
    }

    @Nested
    class RoutingTests {

        private final RoutingService routingService = new RoutingService.SmartRoutingService();

        @Test
        void honorsExplicitCategoryOverStreetKeywords() {
            CivicModels.RoutingSuggestion suggestion = routingService.recommendDepartment(
                    "Garbage near Nabha Road",
                    "Overflowing waste bin near Nabha Road corner",
                    "Garbage / Waste"
            );
            assertEquals("swm", suggestion.getDepartmentId());
            assertEquals("Garbage / Waste", suggestion.getCategory());
            assertEquals(Complaint.Priority.MEDIUM, suggestion.getPriority());
        }

        @Test
        void infersUrgentPriorityFromKeywords() {
            CivicModels.RoutingSuggestion electrical = routingService.recommendDepartment(
                    "Sparking wire",
                    "Exposed wire sparking and danger near pole",
                    null
            );
            assertEquals("electrical", electrical.getDepartmentId());
            assertEquals(Complaint.Priority.URGENT, electrical.getPriority());

            CivicModels.RoutingSuggestion water = routingService.recommendDepartment(
                    "Drain flood",
                    "Severe sewer contamination flooding road",
                    null
            );
            assertEquals("water", water.getDepartmentId());
            assertEquals(Complaint.Priority.URGENT, water.getPriority());
        }

        @Test
        void generatesValidComplaintIdAndSlaDate() {
            String id = routingService.generateComplaintId("W14");
            assertTrue(id.matches("GRV-\\d{4}-W14-\\d{4}"));

            LocalDateTime now = LocalDateTime.now();
            LocalDateTime urgentTarget = routingService.calculateSlaTargetDate(Complaint.Priority.URGENT, 48);
            assertTrue(urgentTarget.isAfter(now.plusHours(23)));
            assertTrue(urgentTarget.isBefore(now.plusHours(25)));
        }
    }

    @Nested
    class EndToEndWorkflowTests {

        @TempDir
        Path tempDir;

        private AuthService authService;
        private ComplaintService complaintService;
        private CivicAdminService civicAdminService;
        private AnalyticsService analyticsService;

        @BeforeEach
        void setupIsolatedDatabase() {
            AppConfig.CacheManager.getInstance().clearAll();
            SessionManager.getInstance().clearSession();
            AppConfig.setJdbcUrl("jdbc:sqlite:" + tempDir.resolve("test-nagrik.db").toAbsolutePath());
            AppConfig.setUploadDirectory(tempDir.resolve("uploads"));
            DatabaseManager.resetInitializationFlag();
            DatabaseManager.initializeDatabase();

            authService = new AuthService();
            complaintService = new ComplaintService();
            civicAdminService = new CivicAdminService();
            analyticsService = new AnalyticsService();
        }

        @Test
        void seededDemoAccountsAuthenticateAndEnforceRoles() throws Exception {
            User citizen = authService.login("citizen123@gmail.com", "Citizen@123", User.Role.CITIZEN);
            assertInstanceOf(User.CitizenUser.class, citizen);
            assertFalse(citizen.canManageComplaints());

            User admin = authService.login("admin123@gmail.com", "admin@123", User.Role.ADMIN);
            assertInstanceOf(User.AdminUser.class, admin);
            assertTrue(admin.canManageComplaints());

            assertThrows(NagrikException.AuthorizationException.class,
                    () -> authService.login("citizen123@gmail.com", "Citizen@123", User.Role.ADMIN));
            assertThrows(NagrikException.AuthenticationException.class,
                    () -> authService.login("citizen123@gmail.com", "WrongPass@1", User.Role.CITIZEN));
        }

        @Test
        void citizenCanRegisterUpdateProfileAndChangePassword() throws Exception {
            User registered = authService.register(
                    "Aarav Bansal", "aarav.test@thapar.edu", "+91 98765 11111",
                    "Hostel A, Thapar University", "Bhadson Road", "Patiala", "Punjab", "147004",
                    "Strong@123", "Strong@123"
            );
            assertNotNull(registered.getId());

            User updated = authService.updateProfile(
                    registered.getId(), "Aarav Bansal Updated", "+91 98765 22222",
                    "Hostel B", null, "Patiala", "Punjab", "147004"
            );
            assertEquals("Aarav Bansal Updated", updated.getName());
            assertTrue(updated.getAddress().contains("Hostel B"));

            authService.changePassword(registered.getId(), "Strong@123", "NewPass@456");
            assertTrue(authService.verifyPassword(registered.getId(), "NewPass@456"));
            assertFalse(authService.verifyPassword(registered.getId(), "Strong@123"));
        }

        @Test
        void fullComplaintLifecycleUpdatesWorkersTimelineFeedbackAndAnalytics() throws Exception {
            User citizen = authService.login("citizen123@gmail.com", "Citizen@123", User.Role.CITIZEN);
            User admin = authService.login("admin123@gmail.com", "admin@123", User.Role.ADMIN);

            Path sampleImg = tempDir.resolve("pothole.png");
            Files.write(sampleImg, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});

            Complaint.Draft draft = new Complaint.Draft();
            draft.getFiles().add(sampleImg.toFile());
            draft.setAddress("Bhadson Road, Patiala");
            draft.setPinCode("147004");
            draft.setLandmark("Near Main Gate");
            draft.setLatitude(30.3533);
            draft.setLongitude(76.3583);
            draft.setComplaintType("Pothole / Road");
            draft.setDescription("Large deep pothole outside main gate causing vehicle damage.");
            draft.setPriority(Complaint.Priority.URGENT);

            Complaint created = complaintService.submitComplaint(draft, citizen);
            assertEquals(Complaint.Status.PENDING_DISPATCH, created.getStatus());
            assertEquals("pwd", created.getDepartmentId());
            assertEquals(1, created.getAttachments().size());
            assertEquals(1, created.getTimeline().size());

            assertThrows(NagrikException.ValidationException.class, () ->
                    complaintService.submitFeedback(created.getId(), 5, "Great", true, citizen));

            CivicModels.FieldWorker worker = civicAdminService.createWorker(
                    "Vikram Singh", "Senior Road Engineer", "Roads & Public Works (PWD)", "+91 98765 99999", "Available Now");
            Complaint assigned = complaintService.assignWorker(
                    created.getId(), worker.getId(), "Dispatched patching unit", admin.getName());
            assertEquals(Complaint.Status.ASSIGNED, assigned.getStatus());
            assertEquals(worker.getId(), assigned.getAssignedWorkerId());

            Complaint resolved = complaintService.updateStatus(
                    created.getId(), Complaint.Status.RESOLVED, "Repaired with hot-mix asphalt", admin.getName());
            assertTrue(resolved.isResolved());
            assertNotNull(resolved.getResolvedAt());

            CivicModels.FieldWorker refreshedWorker = civicAdminService.getAllWorkers().stream()
                    .filter(w -> w.getId().equals(worker.getId()))
                    .findFirst().orElseThrow();
            assertEquals("Available Now", refreshedWorker.getStatus());
            assertEquals(1, refreshedWorker.getTicketsClosedMonth());

            Complaint.Feedback fb = complaintService.submitFeedback(created.getId(), 5, "Fast repair!", true, citizen);
            assertEquals(5, fb.getRating());

            CivicModels.AnalyticsReport report = analyticsService.getDepartmentAnalytics("all");
            assertTrue(report.getSummary().totalComplaints() >= 6);
            assertEquals("5.0", report.getSummary().avgRating());

            assertTrue(complaintService.deleteComplaint(created.getId()));
            assertTrue(complaintService.getComplaints(null, null, null, created.getId(), null).isEmpty());
        }

        @Test
        void announcementCrudAndFreeWorkerWorkCorrectly() throws Exception {
            CivicModels.Announcement created = civicAdminService.createAnnouncement(
                    "Feeder Maintenance", "Power cut 10 AM - 12 PM", "Power", "⚡", true);
            assertTrue(created.isActive());

            civicAdminService.updateAnnouncement(created.getId(), "Feeder Maintenance Updated", null, null, null, false);
            List<CivicModels.Announcement> activeOnly = civicAdminService.getAnnouncements(false);
            assertTrue(activeOnly.stream().noneMatch(a -> a.getId().equals(created.getId())));

            civicAdminService.deleteAnnouncement(created.getId());
            List<CivicModels.Announcement> all = civicAdminService.getAnnouncements(true);
            assertTrue(all.stream().noneMatch(a -> a.getId().equals(created.getId())));

            List<String> freed = civicAdminService.freeWorker("worker-manoj");
            assertTrue(freed.contains("GRV-2025-W14-8902"));
            Complaint unassigned = complaintService.getComplaintById("GRV-2025-W14-8902");
            assertEquals(Complaint.Status.PENDING_DISPATCH, unassigned.getStatus());
            assertNull(unassigned.getAssignedWorkerId());
        }
    }

    @Nested
    class MapTileFetchingTests {

        @Test
        void sendsUserAgentCachesTilesAndRejectsBlockedResponses() throws Exception {
            byte[] fakePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
            AtomicInteger requestCount = new AtomicInteger();
            AtomicReference<String> receivedUserAgent = new AtomicReference<>();

            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/tiles/", exchange -> {
                requestCount.incrementAndGet();
                receivedUserAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
                String path = exchange.getRequestURI().getPath();
                if (path.endsWith("/15/1/2.png")) {
                    exchange.getResponseHeaders().add("x-blocked", "Access denied");
                    exchange.sendResponseHeaders(200, fakePng.length);
                    exchange.getResponseBody().write(fakePng);
                } else {
                    exchange.getResponseHeaders().add("Content-Type", "image/png");
                    exchange.sendResponseHeaders(200, fakePng.length);
                    exchange.getResponseBody().write(fakePng);
                }
                exchange.close();
            });
            server.start();

            try {
                String template = "http://127.0.0.1:" + server.getAddress().getPort() + "/tiles/%d/%d/%d.png";
                CivicAdminService service = new CivicAdminService(
                        new JdbcCivicRepository(), new JdbcComplaintRepository(), template);

                assertNull(service.fetchMapTile(-1, 0, 0));
                assertNull(service.fetchMapTile(15, 1 << 15, 0));

                byte[] tile = service.fetchMapTile(15, 10, 20);
                assertArrayEquals(fakePng, tile);
                assertEquals(CivicAdminService.USER_AGENT, receivedUserAgent.get());
                assertEquals(1, requestCount.get());

                byte[] cachedTile = service.fetchMapTile(15, 10, 20);
                assertArrayEquals(fakePng, cachedTile);
                assertEquals(1, requestCount.get(), "Tile should be served from memory cache");

                assertNull(service.fetchMapTile(15, 1, 2), "Blocked tile responses must be rejected");
                assertEquals(2, requestCount.get());
            } finally {
                server.stop(0);
            }
        }
    }
}
