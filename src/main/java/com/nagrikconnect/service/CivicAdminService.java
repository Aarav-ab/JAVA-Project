package com.nagrikconnect.service;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nagrikconnect.config.AppConfig.CacheManager;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.exception.NagrikException.ResourceNotFoundException;
import com.nagrikconnect.exception.NagrikException.ValidationException;
import com.nagrikconnect.model.CivicModels.Announcement;
import com.nagrikconnect.model.CivicModels.Department;
import com.nagrikconnect.model.CivicModels.FieldWorker;
import com.nagrikconnect.repository.JdbcCivicRepository;
import com.nagrikconnect.repository.JdbcComplaintRepository;
import com.nagrikconnect.util.AppUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Consolidated service for Field Crew management, Municipal Departments, Announcements,
 * OpenStreetMap tile fetching, and Nominatim Reverse Geocoding.
 */
public class CivicAdminService {

    public static final String USER_AGENT = "NagrikConnect-JavaFX/2.0";
    private static final String DEFAULT_TILE_URL_TEMPLATE = "https://tile.openstreetmap.org/%d/%d/%d.png";
    private static final int MAX_CACHED_TILES = 256;

    public record GeocodingResult(String address, String pinCode) {}

    private final JdbcCivicRepository civicRepository;
    private final JdbcComplaintRepository complaintRepository;
    private final HttpClient httpClient;
    private final String tileUrlTemplate;
    private final Map<String, byte[]> tileCache = Collections.synchronizedMap(
            new LinkedHashMap<>(128, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
                    return size() > MAX_CACHED_TILES;
                }
            });

    public CivicAdminService() {
        this(new JdbcCivicRepository(), new JdbcComplaintRepository());
    }

    public CivicAdminService(JdbcCivicRepository civicRepository, JdbcComplaintRepository complaintRepository) {
        this(civicRepository, complaintRepository, DEFAULT_TILE_URL_TEMPLATE);
    }

    public CivicAdminService(JdbcCivicRepository civicRepository, JdbcComplaintRepository complaintRepository, String tileUrlTemplate) {
        this.civicRepository = civicRepository;
        this.complaintRepository = complaintRepository;
        this.tileUrlTemplate = tileUrlTemplate;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    }

    // --- Field Workers ---

    public List<FieldWorker> getAllWorkers() {
        return civicRepository.findAllWorkers();
    }

    public FieldWorker createWorker(String name, String role, String department, String phone, String status) throws NagrikException {
        if (name == null || name.isBlank()) throw new ValidationException("Worker name is required.");
        String cleanPhone = AppUtils.normalizePhone(phone);
        if (!cleanPhone.isEmpty() && !AppUtils.isValidPhone(cleanPhone)) {
            throw new ValidationException("Contact number must have at least 10 digits.");
        }

        String trimmedName = name.trim();
        String trimmedRole = (role != null && !role.isBlank()) ? role.trim() : "Field Technician";
        String initialStatus = (status != null && !status.isBlank()) ? status.trim() : "Available Now";

        FieldWorker fw = new FieldWorker();
        fw.setName(trimmedName);
        fw.setInitials(AppUtils.computeInitials(trimmedName));
        fw.setRole(trimmedRole);
        fw.setDepartmentId(resolveDepartmentId(null, department, trimmedRole));
        fw.setPhone(cleanPhone.isEmpty() ? null : cleanPhone);
        fw.setStatus(initialStatus);
        fw.setDotColor(initialStatus.contains("Off-Duty") ? "#c4c6cf" : "#61b15f");
        fw.setTicketsClosedMonth(0);
        fw.setAvgResolutionHours(12.0);

        FieldWorker created = civicRepository.saveWorker(fw);
        CacheManager.getInstance().invalidateAllOperationalCaches();
        return created;
    }

    public FieldWorker updateWorker(String workerId, String name, String role, String department, String phone) throws NagrikException {
        FieldWorker existing = civicRepository.findWorkerById(workerId)
                .orElseThrow(() -> new ResourceNotFoundException("Field worker not found."));
        if (name != null && name.isBlank()) throw new ValidationException("Worker name cannot be empty.");
        String cleanPhone = AppUtils.normalizePhone(phone);
        if (!cleanPhone.isEmpty() && !AppUtils.isValidPhone(cleanPhone)) {
            throw new ValidationException("Contact number must have at least 10 digits.");
        }

        String updatedName = name != null ? name.trim() : existing.getName();
        String updatedRole = (role != null && !role.isBlank()) ? role.trim() : existing.getRole();
        String updatedDeptId = (department != null && !department.isBlank())
                ? resolveDepartmentId(null, department, updatedRole) : existing.getDepartmentId();

        existing.setName(updatedName);
        existing.setInitials(AppUtils.computeInitials(updatedName));
        existing.setRole(updatedRole);
        existing.setDepartmentId(updatedDeptId);
        existing.setPhone(cleanPhone.isEmpty() ? null : cleanPhone);

        FieldWorker updated = civicRepository.updateWorkerDetails(existing);
        CacheManager.getInstance().invalidateAllOperationalCaches();
        return updated;
    }

    public FieldWorker updateWorkerStatus(String workerId, String status, String dotColor) throws NagrikException {
        civicRepository.findWorkerById(workerId)
                .orElseThrow(() -> new ResourceNotFoundException("Field worker not found."));
        FieldWorker updated = civicRepository.updateWorkerStatus(workerId, status, dotColor);
        CacheManager.getInstance().invalidateAllOperationalCaches();
        return updated;
    }

    public List<String> freeWorker(String workerId) throws NagrikException {
        civicRepository.findWorkerById(workerId)
                .orElseThrow(() -> new ResourceNotFoundException("Field worker not found."));
        List<String> openIds = complaintRepository.findOpenComplaintIdsByWorker(workerId);
        if (!openIds.isEmpty()) {
            complaintRepository.unassignOpenComplaints(openIds);
            complaintRepository.deleteTimelineFromStep(openIds, 2);
        }
        civicRepository.updateWorkerStatus(workerId, "Available Now", "#61b15f");
        CacheManager.getInstance().invalidateAllOperationalCaches();
        return openIds;
    }

    // --- Departments & Announcements ---

    public List<Department> getDepartments() {
        return civicRepository.findAllDepartments();
    }

    public List<Announcement> getAnnouncements(boolean includeInactive) {
        return civicRepository.findAllAnnouncements(includeInactive);
    }

    public Announcement createAnnouncement(String title, String content, String category, String icon, boolean active) throws NagrikException {
        if (title == null || title.isBlank() || content == null || content.isBlank()) {
            throw new ValidationException("Schedule title and description are required.");
        }
        Announcement a = new Announcement();
        a.setTitle(title.trim());
        a.setContent(content.trim());
        a.setCategory(category != null && !category.isBlank() ? category.trim() : "Advisory");
        a.setIcon(icon != null && !icon.isBlank() ? icon.trim() : "📢");
        a.setActive(active);
        a.setWardId("ward-14");
        return civicRepository.saveAnnouncement(a);
    }

    public Announcement updateAnnouncement(String id, String title, String content, String category, String icon, Boolean active) throws NagrikException {
        Announcement existing = civicRepository.findAnnouncementById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule item not found."));
        if (title != null && title.isBlank()) throw new ValidationException("Schedule title cannot be empty.");
        if (content != null && content.isBlank()) throw new ValidationException("Schedule description cannot be empty.");
        if (title != null) existing.setTitle(title.trim());
        if (content != null) existing.setContent(content.trim());
        if (category != null) existing.setCategory(category.isBlank() ? "Advisory" : category.trim());
        if (icon != null) existing.setIcon(icon.isBlank() ? "📢" : icon.trim());
        if (active != null) existing.setActive(active);
        return civicRepository.updateAnnouncement(existing);
    }

    public void deleteAnnouncement(String id) throws NagrikException {
        if (civicRepository.findAnnouncementById(id).isEmpty()) {
            throw new ResourceNotFoundException("Schedule item not found.");
        }
        civicRepository.deleteAnnouncementById(id);
    }

    // --- Nominatim Reverse Geocoding ---

    public GeocodingResult reverseGeocode(double lat, double lon) {
        try {
            JsonObject data = fetchNominatim(lat, lon, -1);
            if (data == null || !data.has("address")) return new GeocodingResult("", "");
            JsonObject parts = data.getAsJsonObject("address");
            String city = firstPresent(parts, "city", "town", "village", "municipality");

            Set<String> uniqueParts = new LinkedHashSet<>();
            addIfPresent(uniqueParts, parts, "house_number");
            addIfPresent(uniqueParts, parts, "road");
            addIfPresent(uniqueParts, parts, "residential");
            addIfPresent(uniqueParts, parts, "neighbourhood");
            addIfPresent(uniqueParts, parts, "quarter");
            addIfPresent(uniqueParts, parts, "suburb");
            addIfPresent(uniqueParts, parts, "city_district");
            if (city != null && !city.isBlank()) uniqueParts.add(city);
            addIfPresent(uniqueParts, parts, "state");

            String streetAddress = String.join(", ", uniqueParts);
            String postcode = firstPresent(parts, "postcode");
            if (postcode == null || postcode.isBlank()) {
                JsonObject fallback = fetchNominatim(lat, lon, 10);
                if (fallback != null && fallback.has("address")) {
                    postcode = firstPresent(fallback.getAsJsonObject("address"), "postcode");
                }
            }
            return new GeocodingResult(streetAddress, postcode != null ? postcode : "");
        } catch (Exception ex) {
            return new GeocodingResult("", "");
        }
    }

    /**
     * Fetches an OpenStreetMap raster tile asynchronously with the required application User-Agent
     * and caches successful responses in memory to comply with OSM tile usage policy.
     */
    public CompletableFuture<byte[]> fetchMapTileAsync(int zoom, int x, int y) {
        if (zoom < 0 || zoom > 19) {
            return CompletableFuture.completedFuture(null);
        }
        int maxTile = 1 << zoom;
        if (x < 0 || x >= maxTile || y < 0 || y >= maxTile) {
            return CompletableFuture.completedFuture(null);
        }

        String cacheKey = zoom + "/" + x + "/" + y;
        byte[] cached = tileCache.get(cacheKey);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }

        String url = String.format(Locale.US, tileUrlTemplate, zoom, x, y);
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/png,image/*;q=0.9,*/*;q=0.8")
                .GET()
                .build();

        return httpClient.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray())
                .thenApply(resp -> {
                    byte[] body = resp.body();
                    if (resp.statusCode() != 200
                            || resp.headers().firstValue("x-blocked").isPresent()
                            || body == null
                            || body.length == 0) {
                        return null;
                    }
                    tileCache.put(cacheKey, body);
                    return body;
                })
                .exceptionally(ex -> null);
    }

    public byte[] fetchMapTile(int zoom, int x, int y) {
        return fetchMapTileAsync(zoom, x, y).join();
    }

    private JsonObject fetchNominatim(double lat, double lon, int zoom) throws Exception {
        String url = String.format(Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&addressdetails=1%s",
                lat, lon, zoom > 0 ? "&zoom=" + zoom : "");
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("User-Agent", USER_AGENT).GET().build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        return resp.statusCode() == 200 ? JsonParser.parseString(resp.body()).getAsJsonObject() : null;
    }

    private static String firstPresent(JsonObject obj, String... keys) {
        for (String key : keys) {
            if (obj.has(key) && !obj.get(key).isJsonNull()) {
                String val = obj.get(key).getAsString();
                if (!val.isBlank()) return val;
            }
        }
        return null;
    }

    private static void addIfPresent(Set<String> target, JsonObject obj, String key) {
        String val = firstPresent(obj, key);
        if (val != null) target.add(val);
    }

    public static String resolveDepartmentId(String departmentId, String department, String role) {
        if (departmentId != null && !departmentId.isBlank()) return departmentId;
        String combined = ((department != null ? department : "") + " " + (role != null ? role : "")).toLowerCase();
        if (combined.contains("road") || combined.contains("pwd") || combined.contains("pothole")) return "pwd";
        if (combined.contains("electric") || combined.contains("street") || combined.contains("light")) return "electrical";
        if (combined.contains("waste") || combined.contains("sanit") || combined.contains("swm") || combined.contains("garbage")) return "swm";
        if (combined.contains("water") || combined.contains("drain") || combined.contains("storm")) return "water";
        return "pwd";
    }
}
