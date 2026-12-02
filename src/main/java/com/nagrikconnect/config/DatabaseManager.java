package com.nagrikconnect.config;

import com.nagrikconnect.exception.NagrikException.DatabaseException;
import com.nagrikconnect.util.AppUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * SQLite JDBC connection provider, relational schema initializer, and idempotent demo data seeder.
 */
public final class DatabaseManager {

    private static volatile boolean initialized = false;

    private DatabaseManager() {
    }

    public static Connection getConnection() throws SQLException {
        ensureDirectories();
        Connection conn = DriverManager.getConnection(AppConfig.getJdbcUrl());
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
        }
        return conn;
    }

    public static synchronized void initializeDatabase() {
        if (initialized) return;
        ensureDirectories();
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            createTables(stmt);
            initialized = true;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to initialize SQLite database schema.", ex);
        }
        seedIfEmpty();
    }

    public static synchronized void resetInitializationFlag() {
        initialized = false;
    }

    private static void ensureDirectories() {
        try {
            String url = AppConfig.getJdbcUrl();
            if (url.startsWith("jdbc:sqlite:") && !url.contains(":memory:")) {
                Path dbPath = Paths.get(url.substring("jdbc:sqlite:".length())).toAbsolutePath();
                if (dbPath.getParent() != null) {
                    Files.createDirectories(dbPath.getParent());
                }
            }
            Files.createDirectories(AppConfig.getUploadDirectory());
        } catch (IOException ex) {
            throw new DatabaseException("Failed to create application data directories.", ex);
        }
    }

    private static void createTables(Statement stmt) throws SQLException {
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS wards (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    code TEXT NOT NULL UNIQUE,
                    zone TEXT,
                    active INTEGER NOT NULL DEFAULT 1,
                    created_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS departments (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    code TEXT NOT NULL UNIQUE,
                    description TEXT,
                    contact_phone TEXT,
                    contact_email TEXT,
                    default_sla_hours INTEGER NOT NULL DEFAULT 48,
                    created_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    id TEXT PRIMARY KEY,
                    email TEXT NOT NULL UNIQUE,
                    password_hash TEXT,
                    google_id TEXT UNIQUE,
                    avatar_url TEXT,
                    name TEXT NOT NULL,
                    phone TEXT,
                    address TEXT,
                    address_line_1 TEXT,
                    address_line_2 TEXT,
                    city TEXT,
                    state TEXT,
                    pincode TEXT,
                    role TEXT NOT NULL DEFAULT 'citizen',
                    ward_id TEXT REFERENCES wards(id),
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS field_workers (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    initials TEXT NOT NULL,
                    role TEXT NOT NULL,
                    department_id TEXT NOT NULL REFERENCES departments(id),
                    status TEXT NOT NULL DEFAULT 'Available Now',
                    dot_color TEXT NOT NULL DEFAULT '#61b15f',
                    phone TEXT,
                    tickets_closed_month INTEGER NOT NULL DEFAULT 0,
                    avg_resolution_hours REAL NOT NULL DEFAULT 24.0,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS complaints (
                    id TEXT PRIMARY KEY,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL,
                    complaint_type TEXT NOT NULL,
                    priority TEXT NOT NULL DEFAULT 'Medium',
                    status TEXT NOT NULL DEFAULT 'Pending Dispatch',
                    address TEXT NOT NULL,
                    pin_code TEXT,
                    landmark TEXT,
                    latitude REAL,
                    longitude REAL,
                    ward_id TEXT REFERENCES wards(id),
                    department_id TEXT REFERENCES departments(id),
                    assigned_worker_id TEXT REFERENCES field_workers(id),
                    user_id TEXT REFERENCES users(id),
                    target_completion TEXT,
                    resolved_at TEXT,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS attachments (
                    id TEXT PRIMARY KEY,
                    complaint_id TEXT NOT NULL REFERENCES complaints(id) ON DELETE CASCADE,
                    filename TEXT NOT NULL,
                    original_name TEXT NOT NULL,
                    mime_type TEXT NOT NULL,
                    size INTEGER NOT NULL,
                    url TEXT NOT NULL,
                    data BLOB,
                    created_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS timeline_events (
                    id TEXT PRIMARY KEY,
                    complaint_id TEXT NOT NULL REFERENCES complaints(id) ON DELETE CASCADE,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL,
                    status TEXT,
                    comment TEXT,
                    author TEXT,
                    step INTEGER NOT NULL DEFAULT 1,
                    created_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS feedbacks (
                    id TEXT PRIMARY KEY,
                    complaint_id TEXT NOT NULL UNIQUE REFERENCES complaints(id) ON DELETE CASCADE,
                    rating INTEGER NOT NULL,
                    comment TEXT,
                    is_resolved_satisfied INTEGER NOT NULL DEFAULT 1,
                    created_at TEXT NOT NULL
                );
                """);
        stmt.execute("""
                CREATE TABLE IF NOT EXISTS announcements (
                    id TEXT PRIMARY KEY,
                    title TEXT NOT NULL,
                    content TEXT NOT NULL,
                    category TEXT NOT NULL DEFAULT 'Advisory',
                    icon TEXT NOT NULL DEFAULT '📢',
                    active INTEGER NOT NULL DEFAULT 1,
                    ward_id TEXT REFERENCES wards(id),
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );
                """);
    }

    public static void seedIfEmpty() {
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM users")) {
            if (rs.next() && rs.getInt(1) > 0) return;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed checking existing seed data.", ex);
        }

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                seedAll(conn);
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed seeding NagrikConnect SQLite database.", ex);
        }
    }

    private static void seedAll(Connection conn) throws SQLException {
        LocalDateTime now = LocalDateTime.now();
        String nowIso = AppUtils.toIsoString(now);

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO wards (id, name, code, zone, active, created_at) VALUES (?, ?, ?, ?, ?, ?)")) {
            insertWard(ps, "ward-14", "Ward 14 - Indiranagar East", "W14", "East Zone, Bengaluru", nowIso);
            insertWard(ps, "ward-12", "Ward 12 - Domlur", "W12", "East Zone, Bengaluru", nowIso);
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO departments (id, name, code, description, contact_phone, contact_email, default_sla_hours, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            insertDept(ps, "pwd", "Roads & Public Works (PWD)", "PWD", "Road repairs, potholes, paver blocks, footpaths, bridges", "080-22221111", "pwd@nagrikconnect.gov.in", 48, nowIso);
            insertDept(ps, "electrical", "Electrical & Streetlighting", "ELEC", "Streetlights, poles, dark spots, public electric fixtures", "080-22222222", "electrical@nagrikconnect.gov.in", 24, nowIso);
            insertDept(ps, "swm", "Sanitation (SWM)", "SWM", "Solid waste management, garbage clearance, sweepers", "080-22223333", "swm@nagrikconnect.gov.in", 24, nowIso);
            insertDept(ps, "water", "Water Supply & Drainage", "BWSSB", "Water pipes, sewer leaks, open drains, manholes", "080-22224444", "water@nagrikconnect.gov.in", 36, nowIso);
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO field_workers (id, name, initials, role, department_id, status, dot_color, phone, tickets_closed_month, avg_resolution_hours, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            insertWorker(ps, "worker-manoj", "Er. Manoj Kumar", "MK", "Junior Engineer • Roads & PWD", "pwd", "On-Site: Asphalt Patching", "#9d4400", "+91 98765 43210", 14, 22.0, nowIso);
            insertWorker(ps, "worker-suresh", "Suresh Rao", "SR", "Electrician • Streetlighting", "electrical", "On-Site: Lamp Replacement", "#9d4400", "+91 98765 43211", 19, 9.0, nowIso);
            insertWorker(ps, "worker-ramesh", "K. Ramesh", "KR", "Sanitary Inspector • SWM Unit 3", "swm", "Available Now", "#61b15f", "+91 98765 43212", 27, 5.0, nowIso);
            insertWorker(ps, "worker-anita", "Anita Verma", "AV", "Zonal QC Inspector", "water", "Available Now", "#61b15f", "+91 98765 43213", 31, 2.0, nowIso);
            insertWorker(ps, "worker-deepak", "Deepak Prasad", "DP", "Compactor Driver • SWM Unit 1", "swm", "Off-Duty (Rotation)", "#c4c6cf", "+91 98765 43214", 22, 4.0, nowIso);
            insertWorker(ps, "worker-nisha", "Nisha Pillai", "NP", "Junior Engineer • Roads & PWD", "pwd", "Available Now", "#61b15f", "+91 98765 43215", 16, 26.0, nowIso);
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO users (id, email, password_hash, name, phone, address, address_line_1, address_line_2, city, state, pincode, role, ward_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            insertUser(ps, "user-citizen", "citizen123@gmail.com", AppUtils.hashPassword("Citizen@123"), "Rajesh Sharma",
                    "+91 98765 00001", "#32, 4th Cross Road, Indiranagar, Bengaluru, Karnataka, 560038",
                    "#32, 4th Cross Road", "Indiranagar", "Bengaluru", "Karnataka", "560038", "citizen", "ward-14", nowIso);
            insertUser(ps, "user-admin", "admin123@gmail.com", AppUtils.hashPassword("admin@123"), "Anita Rao (Admin)",
                    "+91 98765 00002", null, null, null, null, null, null, "admin", "ward-14", nowIso);
            insertUser(ps, "user-rajesh-demo", "rajesh@example.com", AppUtils.hashPassword("password123"), "Rajesh Sharma",
                    "+91 98765 00003", null, null, null, null, null, null, "citizen", "ward-14", nowIso);
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO complaints (id, title, description, complaint_type, priority, status, address, pin_code, landmark, latitude, longitude, ward_id, department_id, assigned_worker_id, user_id, target_completion, resolved_at, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            insertComplaint(ps, "GRV-2025-W14-8902", "Pothole repair on 12th Main Road, Ward 14",
                    "Severe pothole cluster near HAL 2nd Stage Junction causing traffic bottleneck and accident risk.",
                    "Pothole / Road", "Urgent", "In Progress", "12th Main, near HAL 2nd Stage Junction", "560038",
                    "Near 80ft Road Junction, Hoysala Nagar", 12.9716, 77.6412, "ward-14", "pwd", "worker-manoj", "user-citizen",
                    AppUtils.toIsoString(now.plusHours(12)), null, AppUtils.toIsoString(now.minusHours(3)), nowIso);
            insertComplaint(ps, "GRV-2025-W14-9140", "Broken Sump Grating & Drain Overflow",
                    "Stormwater drain grating broken, drain overflowing into pedestrian walkway near BDA complex.",
                    "Drainage / Water", "Urgent", "Pending Dispatch", "4th Cross Road, BDA Complex Perimeter", "560038",
                    "BDA Complex, 4th Cross", 12.9734, 77.6428, "ward-14", "water", null, "user-citizen",
                    AppUtils.toIsoString(now.plusHours(24)), null, AppUtils.toIsoString(now.minusHours(1)), nowIso);
            insertComplaint(ps, "GRV-2025-W14-8841", "Dislodged Pedestrian Paver Blocks",
                    "Broken paver blocks creating trip hazard along metro walkway.",
                    "Pothole / Road", "Medium", "Resolved", "100 Feet Road, Near Metro Pillar 42", "560038",
                    "Metro Pillar 42", 12.9750, 77.6440, "ward-14", "pwd", "worker-manoj", "user-citizen",
                    null, AppUtils.toIsoString(now.minusHours(5)), AppUtils.toIsoString(now.minusHours(24)), nowIso);
            insertComplaint(ps, "GRV-2025-W14-8712", "Streetlight Blackout near Sector 4 Park",
                    "Streetlight blackout near Sector 4 Park, Lane 2. Multiple poles completely unlit at night.",
                    "Streetlight", "Medium", "In Progress", "Sector 4 Central Park, Lane 2 (Poles 14-16)", "560038",
                    "Central Park Lane 2", 12.9690, 77.6390, "ward-14", "electrical", "worker-suresh", "user-citizen",
                    AppUtils.toIsoString(now.plusHours(28)), null, AppUtils.toIsoString(now.minusHours(20)), nowIso);
            insertComplaint(ps, "GRV-2025-W14-8650", "Overflowing Community Garbage Bin",
                    "Community bin overflowing onto street sidewalk causing foul odor.",
                    "Garbage / Waste", "Low", "Resolved", "Market Square Corner, Opposite Post Office", "560038",
                    "Opposite Post Office", 12.9680, 77.6430, "ward-14", "swm", "worker-ramesh", "user-citizen",
                    null, AppUtils.toIsoString(now.minusHours(40)), AppUtils.toIsoString(now.minusHours(48)), nowIso);
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO timeline_events (id, complaint_id, title, description, status, comment, author, step, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            insertTimeline(ps, "GRV-2025-W14-8902", "Complaint Registered", "Your complaint was successfully registered in Ward 14.", "Registered", null, "System / Rajesh Sharma", 1, AppUtils.toIsoString(now.minusHours(3)));
            insertTimeline(ps, "GRV-2025-W14-8902", "Department Assigned", "The complaint was forwarded to Roads & Public Works (PWD).", "Assigned", "The repair request has been assigned to the road maintenance team.", "Municipal Administrator", 2, AppUtils.toIsoString(now.minusHours(2)));
            insertTimeline(ps, "GRV-2025-W14-8902", "Work in Progress", "An on-site asphalt patching team has been deployed.", "In Progress", "Patching crew deployed with hot-mix asphalt. Work in progress.", "Junior Engineer Er. Manoj Kumar", 3, AppUtils.toIsoString(now.minusHours(1)));
            insertTimeline(ps, "GRV-2025-W14-9140", "Complaint Registered", "Complaint logged and awaiting crew assignment.", "Submitted", null, "Rajesh Sharma", 1, AppUtils.toIsoString(now.minusHours(1)));
            insertTimeline(ps, "GRV-2025-W14-8841", "Complaint Registered", "Complaint logged.", "Registered", null, "Rajesh Sharma", 1, AppUtils.toIsoString(now.minusHours(24)));
            insertTimeline(ps, "GRV-2025-W14-8841", "Resolution & Verification", "Paver blocks re-levelled and cemented firmly. Inspection verified.", "Resolved", "Completed within 19 hours. Verified by site supervisor.", "Er. Manoj Kumar", 4, AppUtils.toIsoString(now.minusHours(5)));
            insertTimeline(ps, "GRV-2025-W14-8712", "Complaint Registered", "Streetlight outage recorded.", "Registered", null, "Rajesh Sharma", 1, AppUtils.toIsoString(now.minusHours(20)));
            insertTimeline(ps, "GRV-2025-W14-8712", "Work in Progress", "Electrician dispatched with spare LED fixtures and ladder truck.", "In Progress", null, "Suresh Rao", 3, AppUtils.toIsoString(now.minusHours(2)));
            insertTimeline(ps, "GRV-2025-W14-8650", "Complaint Registered", "Garbage overflow reported.", "Registered", null, "Rajesh Sharma", 1, AppUtils.toIsoString(now.minusHours(48)));
            insertTimeline(ps, "GRV-2025-W14-8650", "Resolution & Verification", "Compactor vehicle emptied bin and sanitized perimeter.", "Resolved", null, "K. Ramesh", 4, AppUtils.toIsoString(now.minusHours(40)));
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO announcements (id, title, content, category, icon, active, ward_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            insertAnnouncement(ps, "Scheduled Water Supply Maintenance - Ward 14",
                    "BWSSB will be conducting preventive maintenance on pipeline line B tomorrow from 10:00 AM to 04:00 PM.",
                    "Maintenance", "💧", nowIso);
            insertAnnouncement(ps, "Monsoon Preparedness & Drain Cleaning Drive",
                    "BBMP PWD teams will inspect and de-silt all major roadside drains this week in Indiranagar.",
                    "Advisory", "🌧️", nowIso);
        }
    }

    private static void insertWard(PreparedStatement ps, String id, String name, String code, String zone, String createdAt) throws SQLException {
        ps.setString(1, id); ps.setString(2, name); ps.setString(3, code); ps.setString(4, zone); ps.setInt(5, 1); ps.setString(6, createdAt);
        ps.executeUpdate();
    }

    private static void insertDept(PreparedStatement ps, String id, String name, String code, String desc, String phone, String email, int sla, String createdAt) throws SQLException {
        ps.setString(1, id); ps.setString(2, name); ps.setString(3, code); ps.setString(4, desc); ps.setString(5, phone); ps.setString(6, email); ps.setInt(7, sla); ps.setString(8, createdAt);
        ps.executeUpdate();
    }

    private static void insertWorker(PreparedStatement ps, String id, String name, String initials, String role, String deptId, String status, String dot, String phone, int closed, double avgHrs, String nowIso) throws SQLException {
        ps.setString(1, id); ps.setString(2, name); ps.setString(3, initials); ps.setString(4, role); ps.setString(5, deptId);
        ps.setString(6, status); ps.setString(7, dot); ps.setString(8, phone); ps.setInt(9, closed); ps.setDouble(10, avgHrs);
        ps.setString(11, nowIso); ps.setString(12, nowIso);
        ps.executeUpdate();
    }

    private static void insertUser(PreparedStatement ps, String id, String email, String hash, String name, String phone, String addr, String l1, String l2, String city, String state, String pin, String role, String wardId, String nowIso) throws SQLException {
        ps.setString(1, id); ps.setString(2, email); ps.setString(3, hash); ps.setString(4, name); ps.setString(5, phone);
        ps.setString(6, addr); ps.setString(7, l1); ps.setString(8, l2); ps.setString(9, city); ps.setString(10, state);
        ps.setString(11, pin); ps.setString(12, role); ps.setString(13, wardId); ps.setString(14, nowIso); ps.setString(15, nowIso);
        ps.executeUpdate();
    }

    private static void insertComplaint(PreparedStatement ps, String id, String title, String desc, String type, String prio, String status, String addr, String pin, String landmark, Double lat, Double lon, String wardId, String deptId, String workerId, String userId, String target, String resolvedAt, String createdAt, String updatedAt) throws SQLException {
        ps.setString(1, id); ps.setString(2, title); ps.setString(3, desc); ps.setString(4, type); ps.setString(5, prio);
        ps.setString(6, status); ps.setString(7, addr); ps.setString(8, pin); ps.setString(9, landmark);
        if (lat != null) ps.setDouble(10, lat); else ps.setNull(10, Types.REAL);
        if (lon != null) ps.setDouble(11, lon); else ps.setNull(11, Types.REAL);
        ps.setString(12, wardId); ps.setString(13, deptId); ps.setString(14, workerId); ps.setString(15, userId);
        ps.setString(16, target); ps.setString(17, resolvedAt); ps.setString(18, createdAt); ps.setString(19, updatedAt);
        ps.executeUpdate();
    }

    private static void insertTimeline(PreparedStatement ps, String cid, String title, String desc, String status, String comment, String author, int step, String createdAt) throws SQLException {
        ps.setString(1, UUID.randomUUID().toString()); ps.setString(2, cid); ps.setString(3, title); ps.setString(4, desc);
        ps.setString(5, status); ps.setString(6, comment); ps.setString(7, author); ps.setInt(8, step); ps.setString(9, createdAt);
        ps.executeUpdate();
    }

    private static void insertAnnouncement(PreparedStatement ps, String title, String content, String cat, String icon, String nowIso) throws SQLException {
        ps.setString(1, UUID.randomUUID().toString()); ps.setString(2, title); ps.setString(3, content); ps.setString(4, cat);
        ps.setString(5, icon); ps.setInt(6, 1); ps.setString(7, "ward-14"); ps.setString(8, nowIso); ps.setString(9, nowIso);
        ps.executeUpdate();
    }
}
