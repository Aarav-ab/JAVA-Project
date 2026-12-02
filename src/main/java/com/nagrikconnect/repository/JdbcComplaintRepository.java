package com.nagrikconnect.repository;

import com.nagrikconnect.config.DatabaseManager;
import com.nagrikconnect.exception.NagrikException.DatabaseException;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.Complaint.Attachment;
import com.nagrikconnect.model.Complaint.Feedback;
import com.nagrikconnect.model.Complaint.Priority;
import com.nagrikconnect.model.Complaint.Status;
import com.nagrikconnect.model.Complaint.TimelineEvent;
import com.nagrikconnect.util.AppUtils;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC repository for Complaints along with TimelineEvents, Attachments, and Feedback.
 */
public class JdbcComplaintRepository implements CrudRepository<Complaint, String> {

    private final JdbcUserRepository userRepository;
    private final JdbcCivicRepository civicRepository;

    public JdbcComplaintRepository() {
        this(new JdbcUserRepository(), new JdbcCivicRepository());
    }

    public JdbcComplaintRepository(JdbcUserRepository userRepository, JdbcCivicRepository civicRepository) {
        this.userRepository = userRepository;
        this.civicRepository = civicRepository;
    }

    @Override
    public Complaint save(Complaint c) {
        LocalDateTime now = LocalDateTime.now();
        if (c.getCreatedAt() == null) c.setCreatedAt(now);
        c.setUpdatedAt(now);

        String sql = """
                INSERT INTO complaints (
                    id, title, description, complaint_type, priority, status,
                    address, pin_code, landmark, latitude, longitude,
                    ward_id, department_id, assigned_worker_id, user_id,
                    target_completion, resolved_at, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, c.getId());
            ps.setString(2, c.getTitle());
            ps.setString(3, c.getDescription());
            ps.setString(4, c.getComplaintType());
            ps.setString(5, c.getPriority().getLabel());
            ps.setString(6, c.getStatus().getLabel());
            ps.setString(7, c.getAddress());
            ps.setString(8, c.getPinCode());
            ps.setString(9, c.getLandmark());
            if (c.getLatitude() != null) ps.setDouble(10, c.getLatitude()); else ps.setNull(10, Types.REAL);
            if (c.getLongitude() != null) ps.setDouble(11, c.getLongitude()); else ps.setNull(11, Types.REAL);
            ps.setString(12, c.getWardId());
            ps.setString(13, c.getDepartmentId());
            ps.setString(14, c.getAssignedWorkerId());
            ps.setString(15, c.getUserId());
            ps.setString(16, AppUtils.toIsoString(c.getTargetCompletion()));
            ps.setString(17, AppUtils.toIsoString(c.getResolvedAt()));
            ps.setString(18, AppUtils.toIsoString(c.getCreatedAt()));
            ps.setString(19, AppUtils.toIsoString(c.getUpdatedAt()));
            ps.executeUpdate();
            return findById(c.getId()).orElse(c);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed saving complaint.", ex);
        }
    }

    @Override
    public Optional<Complaint> findById(String id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM complaints WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Complaint complaint = mapComplaint(rs);
                    hydrateRelations(complaint);
                    return Optional.of(complaint);
                }
                return Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed finding complaint by ID.", ex);
        }
    }

    @Override
    public List<Complaint> findAll() {
        return findFiltered(null, null, null, null, null);
    }

    public List<Complaint> findFiltered(String statusFilter, String categoryFilter,
                                        String departmentId, String search, String userId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM complaints WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (statusFilter != null && !statusFilter.isBlank()
                && !statusFilter.equalsIgnoreCase("All") && !statusFilter.equalsIgnoreCase("All Status")) {
            sql.append(" AND status = ?");
            params.add(statusFilter.trim());
        }
        if (categoryFilter != null && !categoryFilter.isBlank() && !categoryFilter.equalsIgnoreCase("All")) {
            sql.append(" AND LOWER(complaint_type) LIKE ?");
            params.add("%" + categoryFilter.trim().toLowerCase() + "%");
        }
        if (departmentId != null && !departmentId.isBlank() && !departmentId.equalsIgnoreCase("All")) {
            sql.append(" AND department_id = ?");
            params.add(departmentId.trim());
        }
        if (userId != null && !userId.isBlank()) {
            sql.append(" AND user_id = ?");
            params.add(userId.trim());
        }
        if (search != null && !search.isBlank()) {
            String q = "%" + search.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(id) LIKE ? OR LOWER(title) LIKE ? OR LOWER(description) LIKE ? OR LOWER(address) LIKE ? OR LOWER(COALESCE(landmark,'')) LIKE ?)");
            for (int i = 0; i < 5; i++) params.add(q);
        }
        sql.append(" ORDER BY created_at DESC");

        List<Complaint> results = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) results.add(mapComplaint(rs));
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed querying complaints.", ex);
        }

        for (Complaint c : results) hydrateRelations(c);
        return results;
    }

    public void updateStatus(String complaintId, Status status, LocalDateTime resolvedAt) {
        String sql = "UPDATE complaints SET status = ?, resolved_at = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.getLabel());
            ps.setString(2, AppUtils.toIsoString(resolvedAt));
            ps.setString(3, AppUtils.toIsoString(LocalDateTime.now()));
            ps.setString(4, complaintId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed updating complaint status.", ex);
        }
    }

    public void assignWorker(String complaintId, String workerId, Status newStatus) {
        String sql = "UPDATE complaints SET assigned_worker_id = ?, status = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, workerId);
            ps.setString(2, newStatus.getLabel());
            ps.setString(3, AppUtils.toIsoString(LocalDateTime.now()));
            ps.setString(4, complaintId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed assigning worker to complaint.", ex);
        }
    }

    public List<String> findOpenComplaintIdsByWorker(String workerId) {
        List<String> ids = new ArrayList<>();
        String sql = "SELECT id FROM complaints WHERE assigned_worker_id = ? AND status NOT IN ('Resolved', 'Closed')";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, workerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ids.add(rs.getString("id"));
            }
            return ids;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed finding open complaints for worker.", ex);
        }
    }

    public void unassignOpenComplaints(List<String> complaintIds) {
        if (complaintIds == null || complaintIds.isEmpty()) return;
        String sql = "UPDATE complaints SET status = 'Pending Dispatch', assigned_worker_id = NULL, updated_at = ? WHERE id = ?";
        String nowIso = AppUtils.toIsoString(LocalDateTime.now());
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (String cid : complaintIds) {
                ps.setString(1, nowIso);
                ps.setString(2, cid);
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed unassigning complaints.", ex);
        }
    }

    public int countResolvedByWorker(String workerId) {
        String sql = "SELECT COUNT(*) FROM complaints WHERE assigned_worker_id = ? AND status IN ('Resolved', 'Closed')";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, workerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed counting resolved complaints.", ex);
        }
    }

    @Override
    public boolean deleteById(String id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM complaints WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed deleting complaint.", ex);
        }
    }

    // --- Attachments ---

    public Attachment saveAttachment(Attachment att) {
        if (att.getCreatedAt() == null) att.setCreatedAt(LocalDateTime.now());
        String sql = "INSERT INTO attachments (id, complaint_id, filename, original_name, mime_type, size, url, data, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, att.getId()); ps.setString(2, att.getComplaintId()); ps.setString(3, att.getFilename());
            ps.setString(4, att.getOriginalName()); ps.setString(5, att.getMimeType()); ps.setLong(6, att.getSize());
            ps.setString(7, att.getUrl()); ps.setBytes(8, att.getData()); ps.setString(9, AppUtils.toIsoString(att.getCreatedAt()));
            ps.executeUpdate();
            return att;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed saving attachment.", ex);
        }
    }

    public List<Attachment> findAttachmentsByComplaintId(String complaintId) {
        List<Attachment> list = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM attachments WHERE complaint_id = ? ORDER BY created_at ASC")) {
            ps.setString(1, complaintId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Attachment(rs.getString("id"), rs.getString("complaint_id"), rs.getString("filename"),
                            rs.getString("original_name"), rs.getString("mime_type"), rs.getLong("size"),
                            rs.getString("url"), rs.getBytes("data"), AppUtils.parseIso(rs.getString("created_at"))));
                }
            }
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed loading attachments.", ex);
        }
    }

    // --- Timeline Events ---

    public TimelineEvent saveTimelineEvent(TimelineEvent event) {
        if (event.getCreatedAt() == null) event.setCreatedAt(LocalDateTime.now());
        String sql = "INSERT INTO timeline_events (id, complaint_id, title, description, status, comment, author, step, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, event.getId()); ps.setString(2, event.getComplaintId()); ps.setString(3, event.getTitle());
            ps.setString(4, event.getDescription()); ps.setString(5, event.getStatus()); ps.setString(6, event.getComment());
            ps.setString(7, event.getAuthor()); ps.setInt(8, event.getStep()); ps.setString(9, AppUtils.toIsoString(event.getCreatedAt()));
            ps.executeUpdate();
            return event;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed saving timeline event.", ex);
        }
    }

    public List<TimelineEvent> findTimelineByComplaintId(String complaintId) {
        List<TimelineEvent> list = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM timeline_events WHERE complaint_id = ? ORDER BY created_at ASC")) {
            ps.setString(1, complaintId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new TimelineEvent(rs.getString("id"), rs.getString("complaint_id"), rs.getString("title"),
                            rs.getString("description"), rs.getString("status"), rs.getString("comment"),
                            rs.getString("author"), rs.getInt("step"), AppUtils.parseIso(rs.getString("created_at"))));
                }
            }
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed loading complaint timeline.", ex);
        }
    }

    public void deleteTimelineFromStep(List<String> complaintIds, int minStep) {
        if (complaintIds == null || complaintIds.isEmpty()) return;
        String sql = "DELETE FROM timeline_events WHERE complaint_id = ? AND step >= ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (String cid : complaintIds) {
                ps.setString(1, cid);
                ps.setInt(2, minStep);
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed deleting stale timeline events.", ex);
        }
    }

    // --- Feedback ---

    public Feedback upsertFeedback(Feedback feedback) {
        if (feedback.getCreatedAt() == null) feedback.setCreatedAt(LocalDateTime.now());
        String sql = """
                INSERT INTO feedbacks (id, complaint_id, rating, comment, is_resolved_satisfied, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT(complaint_id) DO UPDATE SET
                    rating = excluded.rating, comment = excluded.comment, is_resolved_satisfied = excluded.is_resolved_satisfied
                """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, feedback.getId()); ps.setString(2, feedback.getComplaintId());
            ps.setInt(3, feedback.getRating()); ps.setString(4, feedback.getComment());
            ps.setInt(5, feedback.isResolvedSatisfied() ? 1 : 0); ps.setString(6, AppUtils.toIsoString(feedback.getCreatedAt()));
            ps.executeUpdate();
            return findFeedbackByComplaintId(feedback.getComplaintId()).orElse(feedback);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed saving feedback.", ex);
        }
    }

    public Optional<Feedback> findFeedbackByComplaintId(String complaintId) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM feedbacks WHERE complaint_id = ?")) {
            ps.setString(1, complaintId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapFeedback(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed finding feedback.", ex);
        }
    }

    public List<Feedback> findAllFeedbacks() {
        List<Feedback> list = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM feedbacks ORDER BY created_at DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapFeedback(rs));
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed listing feedbacks.", ex);
        }
    }

    private void hydrateRelations(Complaint c) {
        if (c.getDepartmentId() != null) civicRepository.findDepartmentById(c.getDepartmentId()).ifPresent(c::setDepartment);
        if (c.getAssignedWorkerId() != null) civicRepository.findWorkerById(c.getAssignedWorkerId()).ifPresent(c::setAssignedWorker);
        if (c.getUserId() != null) userRepository.findById(c.getUserId()).ifPresent(c::setUser);
        c.setAttachments(findAttachmentsByComplaintId(c.getId()));
        c.setTimeline(findTimelineByComplaintId(c.getId()));
        findFeedbackByComplaintId(c.getId()).ifPresent(c::setFeedback);
    }

    private static Complaint mapComplaint(ResultSet rs) throws SQLException {
        Complaint c = new Complaint(
                rs.getString("id"), rs.getString("title"), rs.getString("description"), rs.getString("complaint_type"),
                Priority.fromLabel(rs.getString("priority")), Status.fromLabel(rs.getString("status")),
                rs.getString("address"), AppUtils.parseIso(rs.getString("created_at")), AppUtils.parseIso(rs.getString("updated_at")));
        c.setPinCode(rs.getString("pin_code"));
        c.setLandmark(rs.getString("landmark"));
        double lat = rs.getDouble("latitude");
        if (!rs.wasNull()) c.setLatitude(lat);
        double lon = rs.getDouble("longitude");
        if (!rs.wasNull()) c.setLongitude(lon);
        c.setWardId(rs.getString("ward_id"));
        c.setDepartmentId(rs.getString("department_id"));
        c.setAssignedWorkerId(rs.getString("assigned_worker_id"));
        c.setUserId(rs.getString("user_id"));
        c.setTargetCompletion(AppUtils.parseIso(rs.getString("target_completion")));
        c.setResolvedAt(AppUtils.parseIso(rs.getString("resolved_at")));
        return c;
    }

    private static Feedback mapFeedback(ResultSet rs) throws SQLException {
        return new Feedback(rs.getString("id"), rs.getString("complaint_id"), rs.getInt("rating"),
                rs.getString("comment"), rs.getInt("is_resolved_satisfied") == 1, AppUtils.parseIso(rs.getString("created_at")));
    }
}
