package com.nagrikconnect.repository;

import com.nagrikconnect.config.DatabaseManager;
import com.nagrikconnect.exception.NagrikException.DatabaseException;
import com.nagrikconnect.model.CivicModels.Announcement;
import com.nagrikconnect.model.CivicModels.Department;
import com.nagrikconnect.model.CivicModels.FieldWorker;
import com.nagrikconnect.util.AppUtils;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Consolidated SQLite JDBC repository for Departments, FieldWorkers, and Citizen Hub Announcements.
 */
public class JdbcCivicRepository {

    // --- Departments ---

    public Optional<Department> findDepartmentById(String id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM departments WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapDepartment(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed finding department.", ex);
        }
    }

    public List<Department> findAllDepartments() {
        List<Department> list = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM departments ORDER BY name ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapDepartment(rs));
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed listing departments.", ex);
        }
    }

    // --- Field Workers ---

    private static final String WORKER_SELECT = """
            SELECT fw.*,
                   d.name AS dept_name, d.code AS dept_code, d.description AS dept_desc,
                   d.contact_phone AS dept_phone, d.contact_email AS dept_email,
                   d.default_sla_hours AS dept_sla, d.created_at AS dept_created_at
            FROM field_workers fw
            LEFT JOIN departments d ON fw.department_id = d.id
            """;

    public FieldWorker saveWorker(FieldWorker worker) {
        LocalDateTime now = LocalDateTime.now();
        if (worker.getCreatedAt() == null) worker.setCreatedAt(now);
        worker.setUpdatedAt(now);
        String sql = """
                INSERT INTO field_workers (
                    id, name, initials, role, department_id, status, dot_color,
                    phone, tickets_closed_month, avg_resolution_hours, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, worker.getId());
            ps.setString(2, worker.getName());
            ps.setString(3, worker.getInitials());
            ps.setString(4, worker.getRole());
            ps.setString(5, worker.getDepartmentId());
            ps.setString(6, worker.getStatus());
            ps.setString(7, worker.getDotColor());
            ps.setString(8, worker.getPhone());
            ps.setInt(9, worker.getTicketsClosedMonth());
            ps.setDouble(10, worker.getAvgResolutionHours());
            ps.setString(11, AppUtils.toIsoString(worker.getCreatedAt()));
            ps.setString(12, AppUtils.toIsoString(worker.getUpdatedAt()));
            ps.executeUpdate();
            return findWorkerById(worker.getId()).orElse(worker);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed creating field worker.", ex);
        }
    }

    public Optional<FieldWorker> findWorkerById(String id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(WORKER_SELECT + " WHERE fw.id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    FieldWorker w = mapWorker(rs);
                    enrichWorkerMetrics(conn, w);
                    return Optional.of(w);
                }
                return Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed finding field worker.", ex);
        }
    }

    public List<FieldWorker> findAllWorkers() {
        List<FieldWorker> workers = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(WORKER_SELECT + " ORDER BY fw.name ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) workers.add(mapWorker(rs));
            for (FieldWorker w : workers) enrichWorkerMetrics(conn, w);
            return workers;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed listing field workers.", ex);
        }
    }

    public FieldWorker updateWorkerStatus(String workerId, String status, String dotColor) {
        String sql = "UPDATE field_workers SET status = COALESCE(?, status), dot_color = COALESCE(?, dot_color), updated_at = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, dotColor);
            ps.setString(3, AppUtils.toIsoString(LocalDateTime.now()));
            ps.setString(4, workerId);
            ps.executeUpdate();
            return findWorkerById(workerId).orElse(null);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed updating worker status.", ex);
        }
    }

    public FieldWorker updateWorkerDetails(FieldWorker worker) {
        worker.setUpdatedAt(LocalDateTime.now());
        String sql = "UPDATE field_workers SET name = ?, initials = ?, role = ?, department_id = ?, phone = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, worker.getName());
            ps.setString(2, worker.getInitials());
            ps.setString(3, worker.getRole());
            ps.setString(4, worker.getDepartmentId());
            ps.setString(5, worker.getPhone());
            ps.setString(6, AppUtils.toIsoString(worker.getUpdatedAt()));
            ps.setString(7, worker.getId());
            ps.executeUpdate();
            return findWorkerById(worker.getId()).orElse(worker);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed updating worker details.", ex);
        }
    }

    public void updateWorkerResolvedCount(String workerId, int resolvedCount) {
        String sql = "UPDATE field_workers SET status = 'Available Now', dot_color = '#61b15f', tickets_closed_month = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, resolvedCount);
            ps.setString(2, AppUtils.toIsoString(LocalDateTime.now()));
            ps.setString(3, workerId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed syncing worker resolved count.", ex);
        }
    }

    private void enrichWorkerMetrics(Connection conn, FieldWorker worker) throws SQLException {
        String activeSql = "SELECT id FROM complaints WHERE assigned_worker_id = ? AND status IN ('Pending Dispatch', 'Assigned', 'In Progress') ORDER BY created_at DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(activeSql)) {
            ps.setString(1, worker.getId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String cid = rs.getString("id");
                    worker.setActiveComplaintId(cid);
                    int idx = cid.lastIndexOf('-');
                    worker.setActiveTicketTag("#" + (idx >= 0 ? cid.substring(idx + 1) : cid));
                } else {
                    worker.setActiveComplaintId(null);
                    worker.setActiveTicketTag("—");
                }
            }
        }
        String resolvedSql = "SELECT COUNT(*) FROM complaints WHERE assigned_worker_id = ? AND status IN ('Resolved', 'Closed')";
        try (PreparedStatement ps = conn.prepareStatement(resolvedSql)) {
            ps.setString(1, worker.getId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int dbResolved = rs.getInt(1);
                    if (dbResolved > 0 || worker.getTicketsClosedMonth() == 0) {
                        worker.setTicketsClosedMonth(dbResolved);
                    }
                }
            }
        }
    }

    // --- Announcements ---

    public Announcement saveAnnouncement(Announcement a) {
        LocalDateTime now = LocalDateTime.now();
        if (a.getCreatedAt() == null) a.setCreatedAt(now);
        a.setUpdatedAt(now);
        String sql = "INSERT INTO announcements (id, title, content, category, icon, active, ward_id, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, a.getId()); ps.setString(2, a.getTitle()); ps.setString(3, a.getContent());
            ps.setString(4, a.getCategory()); ps.setString(5, a.getIcon()); ps.setInt(6, a.isActive() ? 1 : 0);
            ps.setString(7, a.getWardId()); ps.setString(8, AppUtils.toIsoString(a.getCreatedAt())); ps.setString(9, AppUtils.toIsoString(a.getUpdatedAt()));
            ps.executeUpdate();
            return a;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed saving announcement.", ex);
        }
    }

    public Optional<Announcement> findAnnouncementById(String id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM announcements WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapAnnouncement(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed finding announcement.", ex);
        }
    }

    public List<Announcement> findAllAnnouncements(boolean includeInactive) {
        String sql = includeInactive
                ? "SELECT * FROM announcements ORDER BY created_at ASC"
                : "SELECT * FROM announcements WHERE active = 1 ORDER BY created_at ASC";
        List<Announcement> list = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapAnnouncement(rs));
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed listing announcements.", ex);
        }
    }

    public Announcement updateAnnouncement(Announcement a) {
        a.setUpdatedAt(LocalDateTime.now());
        String sql = "UPDATE announcements SET title = ?, content = ?, category = ?, icon = ?, active = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, a.getTitle()); ps.setString(2, a.getContent()); ps.setString(3, a.getCategory());
            ps.setString(4, a.getIcon()); ps.setInt(5, a.isActive() ? 1 : 0);
            ps.setString(6, AppUtils.toIsoString(a.getUpdatedAt())); ps.setString(7, a.getId());
            ps.executeUpdate();
            return a;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed updating announcement.", ex);
        }
    }

    public boolean deleteAnnouncementById(String id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM announcements WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed deleting announcement.", ex);
        }
    }

    private static Department mapDepartment(ResultSet rs) throws SQLException {
        return new Department(rs.getString("id"), rs.getString("name"), rs.getString("code"),
                rs.getString("description"), rs.getString("contact_phone"), rs.getString("contact_email"),
                rs.getInt("default_sla_hours"), AppUtils.parseIso(rs.getString("created_at")));
    }

    private static FieldWorker mapWorker(ResultSet rs) throws SQLException {
        FieldWorker fw = new FieldWorker(rs.getString("id"), rs.getString("name"), rs.getString("initials"),
                rs.getString("role"), rs.getString("department_id"), rs.getString("status"), rs.getString("dot_color"),
                rs.getString("phone"), rs.getInt("tickets_closed_month"), rs.getDouble("avg_resolution_hours"),
                AppUtils.parseIso(rs.getString("created_at")), AppUtils.parseIso(rs.getString("updated_at")));
        String deptName = rs.getString("dept_name");
        if (deptName != null) {
            fw.setDepartment(new Department(rs.getString("department_id"), deptName, rs.getString("dept_code"),
                    rs.getString("dept_desc"), rs.getString("dept_phone"), rs.getString("dept_email"),
                    rs.getInt("dept_sla"), AppUtils.parseIso(rs.getString("dept_created_at"))));
        }
        return fw;
    }

    private static Announcement mapAnnouncement(ResultSet rs) throws SQLException {
        return new Announcement(rs.getString("id"), rs.getString("title"), rs.getString("content"),
                rs.getString("category"), rs.getString("icon"), rs.getInt("active") == 1, rs.getString("ward_id"),
                AppUtils.parseIso(rs.getString("created_at")), AppUtils.parseIso(rs.getString("updated_at")));
    }
}
