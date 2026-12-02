package com.nagrikconnect.model;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Municipal domain models: Ward, Department, FieldWorker, Announcement, RoutingSuggestion, and AnalyticsReport.
 */
public final class CivicModels {

    private CivicModels() {
    }

    public static class Ward extends BaseEntity {
        private String name;
        private String code;
        private String zone;
        private boolean active = true;

        public Ward() { super(); }
        public Ward(String id, String name, String code, String zone, boolean active, LocalDateTime createdAt) {
            super(id, createdAt, createdAt);
            this.name = name; this.code = code; this.zone = zone; this.active = active;
        }
        @Override public String getDisplaySummary() { return name + " (" + code + ")"; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
        public String getZone() { return zone; }
        public void setZone(String zone) { this.zone = zone; }
        public boolean isActive() { return active; }
        public void setActive(boolean active) { this.active = active; }
    }

    public static class Department extends BaseEntity {
        private String name;
        private String code;
        private String description;
        private String contactPhone;
        private String contactEmail;
        private int defaultSlaHours = 48;

        public Department() { super(); }
        public Department(String id, String name, String code, String description, String contactPhone,
                          String contactEmail, int defaultSlaHours, LocalDateTime createdAt) {
            super(id, createdAt, createdAt);
            this.name = name; this.code = code; this.description = description;
            this.contactPhone = contactPhone; this.contactEmail = contactEmail; this.defaultSlaHours = defaultSlaHours;
        }
        @Override public String getDisplaySummary() { return name + " [" + code + "]"; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getContactPhone() { return contactPhone; }
        public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
        public String getContactEmail() { return contactEmail; }
        public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
        public int getDefaultSlaHours() { return defaultSlaHours; }
        public void setDefaultSlaHours(int defaultSlaHours) { this.defaultSlaHours = defaultSlaHours; }
        @Override public String toString() { return name; }
    }

    public static class FieldWorker extends BaseEntity {
        private String name;
        private String initials;
        private String role;
        private String departmentId;
        private Department department;
        private String status = "Available Now";
        private String dotColor = "#61b15f";
        private String phone;
        private int ticketsClosedMonth;
        private double avgResolutionHours = 24.0;
        private String activeComplaintId;
        private String activeTicketTag;

        public FieldWorker() { super(); }
        public FieldWorker(String id, String name, String initials, String role, String departmentId,
                           String status, String dotColor, String phone, int ticketsClosedMonth,
                           double avgResolutionHours, LocalDateTime createdAt, LocalDateTime updatedAt) {
            super(id, createdAt, updatedAt);
            this.name = name; this.initials = initials; this.role = role; this.departmentId = departmentId;
            this.status = status; this.dotColor = dotColor; this.phone = phone;
            this.ticketsClosedMonth = ticketsClosedMonth; this.avgResolutionHours = avgResolutionHours;
        }

        public boolean isOffDuty() { return status != null && (status.contains("Off-Duty") || status.contains("Leave")); }
        public boolean isOnSite() { return (activeComplaintId != null && !activeComplaintId.isBlank()) || (status != null && status.contains("On-Site")); }
        public String getAvatarColorHex() {
            if (role != null) {
                if (role.contains("Roads")) return "#002045";
                if (role.contains("Electrical")) return "#9d4400";
                if (role.contains("QC")) return "#ba1a1a";
            }
            return "#61b15f";
        }
        public String getEffectiveStatus() {
            if (activeComplaintId != null && !activeComplaintId.isBlank() && activeTicketTag != null && !activeTicketTag.equals("—")) {
                return "On-Site: Ticket " + activeTicketTag;
            }
            return status != null ? status : "Available Now";
        }
        public String getEffectiveDotColor() {
            if (isOnSite()) return "#9d4400";
            if (isOffDuty()) return "#c4c6cf";
            return (dotColor != null && !dotColor.isBlank() && !dotColor.startsWith("var(")) ? dotColor : "#61b15f";
        }

        @Override public String getDisplaySummary() { return name + " (" + role + ") - " + getEffectiveStatus(); }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getInitials() { return initials; }
        public void setInitials(String initials) { this.initials = initials; }
        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
        public String getDepartmentId() { return departmentId; }
        public void setDepartmentId(String departmentId) { this.departmentId = departmentId; }
        public Department getDepartment() { return department; }
        public void setDepartment(Department department) { this.department = department; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getDotColor() { return dotColor; }
        public void setDotColor(String dotColor) { this.dotColor = dotColor; }
        public String getPhone() { return phone; }
        public void setPhone(String phone) { this.phone = phone; }
        public int getTicketsClosedMonth() { return ticketsClosedMonth; }
        public void setTicketsClosedMonth(int ticketsClosedMonth) { this.ticketsClosedMonth = ticketsClosedMonth; }
        public double getAvgResolutionHours() { return avgResolutionHours; }
        public void setAvgResolutionHours(double avgResolutionHours) { this.avgResolutionHours = avgResolutionHours; }
        public String getActiveComplaintId() { return activeComplaintId; }
        public void setActiveComplaintId(String activeComplaintId) { this.activeComplaintId = activeComplaintId; }
        public String getActiveTicketTag() { return activeTicketTag; }
        public void setActiveTicketTag(String activeTicketTag) { this.activeTicketTag = activeTicketTag; }
    }

    public static class Announcement extends BaseEntity {
        private String title;
        private String content;
        private String category = "Advisory";
        private String icon = "📢";
        private boolean active = true;
        private String wardId;

        public Announcement() { super(); }
        public Announcement(String id, String title, String content, String category, String icon,
                            boolean active, String wardId, LocalDateTime createdAt, LocalDateTime updatedAt) {
            super(id, createdAt, updatedAt);
            this.title = title; this.content = content;
            this.category = category != null ? category : "Advisory";
            this.icon = icon != null ? icon : "📢";
            this.active = active; this.wardId = wardId;
        }

        public String getResolvedIcon() {
            if (icon != null && !icon.isBlank() && !icon.equals("📢")) return icon;
            String text = ((category != null ? category : "") + " " + (title != null ? title : "")).toLowerCase();
            if (text.contains("power") || text.contains("electric") || text.contains("light")) return "⚡";
            if (text.contains("water") || text.contains("pipe")) return "💧";
            if (text.contains("waste") || text.contains("garbage") || text.contains("sanit")) return "🚛";
            if (text.contains("drain") || text.contains("monsoon")) return "🌧️";
            if (text.contains("road") || text.contains("pothole")) return "🚧";
            if (text.contains("maint")) return "🔧";
            return (icon != null && !icon.isBlank()) ? icon : "📢";
        }

        @Override public String getDisplaySummary() { return getResolvedIcon() + " " + title; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public String getIcon() { return icon; }
        public void setIcon(String icon) { this.icon = icon; }
        public boolean isActive() { return active; }
        public void setActive(boolean active) { this.active = active; }
        public String getWardId() { return wardId; }
        public void setWardId(String wardId) { this.wardId = wardId; }
    }

    public static class RoutingSuggestion {
        private final String departmentId;
        private final String departmentName;
        private final String category;
        private final double confidence;
        private final Complaint.Priority priority;
        private final String reason;

        public RoutingSuggestion(String departmentId, String departmentName, String category,
                                 double confidence, Complaint.Priority priority, String reason) {
            this.departmentId = departmentId; this.departmentName = departmentName;
            this.category = category; this.confidence = confidence;
            this.priority = priority; this.reason = reason;
        }

        public String getDepartmentId() { return departmentId; }
        public String getDepartmentName() { return departmentName; }
        public String getCategory() { return category; }
        public double getConfidence() { return confidence; }
        public Complaint.Priority getPriority() { return priority; }
        public String getReason() { return reason; }
    }

    public static class AnalyticsReport {
        public record Summary(int totalComplaints, int inProgress, int pendingDispatch, int resolved,
                              String slaComplianceRate, String avgResolutionHours, String avgRating, int ratingCount) {}
        public record DepartmentBreakdown(String id, String name, String code, int total,
                                          int resolved, int inProgress, int pending, int percentage) {}
        public record SlaTurnaround(int under24hCount, int under24hPct, int between24And48hCount,
                                    int between24And48hPct, int breachedCount, int breachedPct) {}
        public record OperationsMetrics(int totalWorkers, int deployedWorkers, int availableWorkers,
                                        int offDutyWorkers, int utilizationPct, String topLocality,
                                        int topLocalityCount, int topLocalityPct,
                                        String peakReportingWindow, int peakCount) {}

        private final String range;
        private final Summary summary;
        private final Map<String, Integer> categoryBreakdown;
        private final Map<String, Integer> priorityBreakdown;
        private final List<DepartmentBreakdown> departmentBreakdown;
        private final SlaTurnaround slaTurnaround;
        private final OperationsMetrics operations;

        public AnalyticsReport(String range, Summary summary, Map<String, Integer> categoryBreakdown,
                               Map<String, Integer> priorityBreakdown, List<DepartmentBreakdown> departmentBreakdown,
                               SlaTurnaround slaTurnaround, OperationsMetrics operations) {
            this.range = range; this.summary = summary; this.categoryBreakdown = categoryBreakdown;
            this.priorityBreakdown = priorityBreakdown; this.departmentBreakdown = departmentBreakdown;
            this.slaTurnaround = slaTurnaround; this.operations = operations;
        }

        public String getRange() { return range; }
        public Summary getSummary() { return summary; }
        public Map<String, Integer> getCategoryBreakdown() { return categoryBreakdown; }
        public Map<String, Integer> getPriorityBreakdown() { return priorityBreakdown; }
        public List<DepartmentBreakdown> getDepartmentBreakdown() { return departmentBreakdown; }
        public SlaTurnaround getSlaTurnaround() { return slaTurnaround; }
        public OperationsMetrics getOperations() { return operations; }
    }
}
