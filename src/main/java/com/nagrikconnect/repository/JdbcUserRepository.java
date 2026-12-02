package com.nagrikconnect.repository;

import com.nagrikconnect.config.DatabaseManager;
import com.nagrikconnect.exception.NagrikException.DatabaseException;
import com.nagrikconnect.model.User;
import com.nagrikconnect.model.User.AdminUser;
import com.nagrikconnect.model.User.CitizenUser;
import com.nagrikconnect.model.User.Role;
import com.nagrikconnect.util.AppUtils;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQLite JDBC repository for {@link User} accounts.
 */
public class JdbcUserRepository implements CrudRepository<User, String> {

    @Override
    public User save(User user) {
        LocalDateTime now = LocalDateTime.now();
        if (user.getCreatedAt() == null) user.setCreatedAt(now);
        user.setUpdatedAt(now);

        String sql = """
                INSERT INTO users (
                    id, email, password_hash, google_id, avatar_url, name, phone,
                    address, address_line_1, address_line_2, city, state, pincode,
                    role, ward_id, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, user.getId());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getPasswordHash());
            ps.setString(4, user.getGoogleId());
            ps.setString(5, user.getAvatarUrl());
            ps.setString(6, user.getName());
            ps.setString(7, user.getPhone());
            ps.setString(8, user.getAddress());
            ps.setString(9, user.getAddressLine1());
            ps.setString(10, user.getAddressLine2());
            ps.setString(11, user.getCity());
            ps.setString(12, user.getState());
            ps.setString(13, user.getPincode());
            ps.setString(14, user.getRole().getCode());
            ps.setString(15, user.getWardId());
            ps.setString(16, AppUtils.toIsoString(user.getCreatedAt()));
            ps.setString(17, AppUtils.toIsoString(user.getUpdatedAt()));
            ps.executeUpdate();
            return user;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to insert user record.", ex);
        }
    }

    @Override
    public Optional<User> findById(String id) {
        return querySingle("SELECT * FROM users WHERE id = ?", id);
    }

    public Optional<User> findByEmail(String email) {
        return querySingle("SELECT * FROM users WHERE LOWER(email) = LOWER(?)", email);
    }

    public Optional<User> findByEmailOrPhone(String identifier) {
        String sql = "SELECT * FROM users WHERE LOWER(email) = LOWER(?) OR phone = ? LIMIT 1";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, identifier);
            ps.setString(2, identifier);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed querying user by identifier.", ex);
        }
    }

    public Optional<User> findFirstByRole(Role role) {
        return querySingle("SELECT * FROM users WHERE role = ? LIMIT 1", role.getCode());
    }

    @Override
    public List<User> findAll() {
        List<User> list = new ArrayList<>();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM users ORDER BY created_at DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed listing users.", ex);
        }
    }

    public User updateProfile(User user) {
        user.setUpdatedAt(LocalDateTime.now());
        String sql = """
                UPDATE users SET
                    name = ?, phone = ?, address = ?, address_line_1 = ?, address_line_2 = ?,
                    city = ?, state = ?, pincode = ?, updated_at = ?
                WHERE id = ?
                """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, user.getName());
            ps.setString(2, user.getPhone());
            ps.setString(3, user.getAddress());
            ps.setString(4, user.getAddressLine1());
            ps.setString(5, user.getAddressLine2());
            ps.setString(6, user.getCity());
            ps.setString(7, user.getState());
            ps.setString(8, user.getPincode());
            ps.setString(9, AppUtils.toIsoString(user.getUpdatedAt()));
            ps.setString(10, user.getId());
            ps.executeUpdate();
            return user;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed updating user profile.", ex);
        }
    }

    public void updatePasswordHash(String userId, String newPasswordHash) {
        String sql = "UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPasswordHash);
            ps.setString(2, AppUtils.toIsoString(LocalDateTime.now()));
            ps.setString(3, userId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DatabaseException("Failed updating password hash.", ex);
        }
    }

    @Override
    public boolean deleteById(String id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setString(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed deleting user.", ex);
        }
    }

    private Optional<User> querySingle(String sql, String param) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed querying user.", ex);
        }
    }

    private static User mapRow(ResultSet rs) throws SQLException {
        Role role = Role.fromCode(rs.getString("role"));
        String id = rs.getString("id");
        String email = rs.getString("email");
        String name = rs.getString("name");
        LocalDateTime createdAt = AppUtils.parseIso(rs.getString("created_at"));
        LocalDateTime updatedAt = AppUtils.parseIso(rs.getString("updated_at"));

        User user = role.isAdminEquivalent()
                ? new AdminUser(id, email, name, role, createdAt, updatedAt)
                : new CitizenUser(id, email, name, createdAt, updatedAt);

        user.setPasswordHash(rs.getString("password_hash"));
        user.setGoogleId(rs.getString("google_id"));
        user.setAvatarUrl(rs.getString("avatar_url"));
        user.setPhone(rs.getString("phone"));
        user.setAddress(rs.getString("address"));
        user.setAddressLine1(rs.getString("address_line_1"));
        user.setAddressLine2(rs.getString("address_line_2"));
        user.setCity(rs.getString("city"));
        user.setState(rs.getString("state"));
        user.setPincode(rs.getString("pincode"));
        user.setWardId(rs.getString("ward_id"));
        return user;
    }
}
