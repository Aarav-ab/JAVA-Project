package com.nagrikconnect.model;

import java.time.LocalDateTime;

/**
 * Abstract User model with Role enum and polymorphic CitizenUser / AdminUser subtypes.
 */
public abstract class User extends BaseEntity {

    public enum Role {
        CITIZEN("citizen", "Citizen / User"),
        ADMIN("admin", "Admin / Officer"),
        DEPARTMENT_STAFF("department_staff", "Department Staff");

        private final String code;
        private final String displayName;

        Role(String code, String displayName) {
            this.code = code;
            this.displayName = displayName;
        }

        public String getCode() { return code; }
        public String getDisplayName() { return displayName; }
        public boolean isAdminEquivalent() { return this == ADMIN || this == DEPARTMENT_STAFF; }

        public static Role fromCode(String raw) {
            if (raw == null) return CITIZEN;
            String clean = raw.trim().toLowerCase();
            for (Role r : values()) {
                if (r.code.equals(clean)) return r;
            }
            return CITIZEN;
        }
    }

    private String email;
    private String passwordHash;
    private String googleId;
    private String avatarUrl;
    private String name;
    private String phone;
    private String address;
    private String addressLine1;
    private String addressLine2;
    private String city;
    private String state;
    private String pincode;
    private Role role;
    private String wardId;

    protected User() {
        super();
        this.role = Role.CITIZEN;
    }

    protected User(String id, String email, String name, Role role,
                   LocalDateTime createdAt, LocalDateTime updatedAt) {
        super(id, createdAt, updatedAt);
        this.email = email;
        this.name = name;
        this.role = role != null ? role : Role.CITIZEN;
    }

    public abstract boolean canManageComplaints();
    public abstract String getPortalTitle();
    public abstract String getRoleDisplayLabel();

    public String getInitials() {
        if (name == null || name.isBlank()) return "NC";
        String[] parts = name.trim().split("\\s+");
        if (parts.length >= 2) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
        }
        return name.trim().substring(0, Math.min(2, name.trim().length())).toUpperCase();
    }

    public String getLocationTag() {
        return (city != null && !city.isBlank()) ? city.trim().toUpperCase() : "WARD 14";
    }

    @Override
    public String getDisplaySummary() {
        return name + " (" + getRoleDisplayLabel() + ") - " + email;
    }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getGoogleId() { return googleId; }
    public void setGoogleId(String googleId) { this.googleId = googleId; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getAddressLine1() { return addressLine1; }
    public void setAddressLine1(String addressLine1) { this.addressLine1 = addressLine1; }
    public String getAddressLine2() { return addressLine2; }
    public void setAddressLine2(String addressLine2) { this.addressLine2 = addressLine2; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getPincode() { return pincode; }
    public void setPincode(String pincode) { this.pincode = pincode; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public String getWardId() { return wardId; }
    public void setWardId(String wardId) { this.wardId = wardId; }

    public static class CitizenUser extends User {
        public CitizenUser() {
            super();
            setRole(Role.CITIZEN);
        }

        public CitizenUser(String id, String email, String name, LocalDateTime createdAt, LocalDateTime updatedAt) {
            super(id, email, name, Role.CITIZEN, createdAt, updatedAt);
        }

        @Override public boolean canManageComplaints() { return false; }
        @Override public String getPortalTitle() { return "NagrikConnect Citizen Hub"; }
        @Override public String getRoleDisplayLabel() {
            return (getCity() != null && !getCity().isBlank()) ? getCity().trim() + " Citizen" : "Ward 14 Citizen";
        }
    }

    public static class AdminUser extends User {
        public AdminUser() {
            super();
            setRole(Role.ADMIN);
        }

        public AdminUser(String id, String email, String name, Role role, LocalDateTime createdAt, LocalDateTime updatedAt) {
            super(id, email, name, (role != null && role.isAdminEquivalent()) ? role : Role.ADMIN, createdAt, updatedAt);
        }

        @Override public boolean canManageComplaints() { return true; }
        @Override public String getPortalTitle() { return "NagrikConnect Administration Core"; }
        @Override public String getRoleDisplayLabel() {
            return getRole() == Role.DEPARTMENT_STAFF ? "Department Staff" : "Officer Gr. I";
        }

        public String getWardScopeLabel() {
            return (getCity() != null && !getCity().isBlank()) ? getCity().trim() + " • Municipal Core" : "All Wards • Municipal Core";
        }
    }
}
