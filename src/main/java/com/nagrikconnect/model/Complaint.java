package com.nagrikconnect.model;

import com.nagrikconnect.model.CivicModels.Department;
import com.nagrikconnect.model.CivicModels.FieldWorker;
import com.nagrikconnect.model.CivicModels.Ward;

import java.io.File;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Core Complaint aggregate with nested Status, Priority, Draft, Attachment, TimelineEvent, and Feedback types.
 */
public class Complaint extends BaseEntity {

    public enum Status {
        PENDING_DISPATCH("Pending Dispatch", 1),
        ASSIGNED("Assigned", 2),
        IN_PROGRESS("In Progress", 3),
        RESOLVED("Resolved", 4),
        CLOSED("Closed", 4);

        private final String label;
        private final int step;

        Status(String label, int step) {
            this.label = label;
            this.step = step;
        }

        public String getLabel() { return label; }
        public int getStep() { return step; }
        public boolean isResolvedOrClosed() { return this == RESOLVED || this == CLOSED; }

        public static Status fromLabel(String raw) {
            if (raw == null || raw.isBlank()) return PENDING_DISPATCH;
            String norm = raw.trim().toLowerCase();
            if (norm.contains("resolv")) return RESOLVED;
            if (norm.contains("close")) return CLOSED;
            if (norm.contains("progress")) return IN_PROGRESS;
            if (norm.contains("assign")) return ASSIGNED;
            return PENDING_DISPATCH;
        }
    }

    public enum Priority {
        LOW("Low", 72, "Resolution within 72 hrs"),
        MEDIUM("Medium", 48, "Resolution within 48 hrs"),
        URGENT("Urgent", 24, "Resolution within 24 hrs");

        private final String label;
        private final int slaHours;
        private final String description;

        Priority(String label, int slaHours, String description) {
            this.label = label;
            this.slaHours = slaHours;
            this.description = description;
        }

        public String getLabel() { return label; }
        public int getSlaHours() { return slaHours; }
        public String getDescription() { return description; }

        public static Priority fromLabel(String raw) {
            if (raw == null || raw.isBlank()) return MEDIUM;
            String norm = raw.trim().toLowerCase();
            if (norm.equals("urgent") || norm.equals("high")) return URGENT;
            if (norm.equals("low")) return LOW;
            return MEDIUM;
        }
    }

    public static class Draft {
        private final List<File> files = new ArrayList<>();
        private String address = "";
        private String pinCode = "";
        private String landmark = "";
        private Double latitude;
        private Double longitude;
        private String ward = "Ward 14 - Indiranagar East";
        private String complaintType = "Pothole / Road";
        private String description = "";
        private Priority priority = Priority.MEDIUM;

        public void reset() {
            files.clear();
            address = "";
            pinCode = "";
            landmark = "";
            latitude = null;
            longitude = null;
            ward = "Ward 14 - Indiranagar East";
            complaintType = "Pothole / Road";
            description = "";
            priority = Priority.MEDIUM;
        }

        public List<File> getFiles() { return files; }
        public String getAddress() { return address; }
        public void setAddress(String address) { this.address = address != null ? address : ""; }
        public String getPinCode() { return pinCode; }
        public void setPinCode(String pinCode) { this.pinCode = pinCode != null ? pinCode : ""; }
        public String getLandmark() { return landmark; }
        public void setLandmark(String landmark) { this.landmark = landmark != null ? landmark : ""; }
        public Double getLatitude() { return latitude; }
        public void setLatitude(Double latitude) { this.latitude = latitude; }
        public Double getLongitude() { return longitude; }
        public void setLongitude(Double longitude) { this.longitude = longitude; }
        public String getWard() { return ward; }
        public void setWard(String ward) { this.ward = ward; }
        public String getComplaintType() { return complaintType; }
        public void setComplaintType(String complaintType) { this.complaintType = complaintType; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description != null ? description : ""; }
        public Priority getPriority() { return priority; }
        public void setPriority(Priority priority) { this.priority = priority != null ? priority : Priority.MEDIUM; }
    }

    public static class Attachment extends BaseEntity {
        private String complaintId;
        private String filename;
        private String originalName;
        private String mimeType;
        private long size;
        private String url;
        private byte[] data;

        public Attachment() { super(); }
        public Attachment(String id, String complaintId, String filename, String originalName,
                          String mimeType, long size, String url, byte[] data, LocalDateTime createdAt) {
            super(id, createdAt, createdAt);
            this.complaintId = complaintId;
            this.filename = filename;
            this.originalName = originalName;
            this.mimeType = mimeType;
            this.size = size;
            this.url = url;
            this.data = data;
        }

        public boolean isImage() { return mimeType != null && mimeType.startsWith("image/"); }
        public boolean isVideo() { return mimeType != null && mimeType.startsWith("video/"); }
        public boolean isAudio() { return mimeType != null && mimeType.startsWith("audio/"); }

        public String getFormattedSize() {
            if (size <= 0) return "";
            if (size >= 1024L * 1024L) return String.format("%.1f MB", size / (1024.0 * 1024.0));
            return Math.max(1, Math.round(size / 1024.0)) + " KB";
        }

        @Override public String getDisplaySummary() { return originalName + " (" + getFormattedSize() + ")"; }
        public String getComplaintId() { return complaintId; }
        public void setComplaintId(String complaintId) { this.complaintId = complaintId; }
        public String getFilename() { return filename; }
        public void setFilename(String filename) { this.filename = filename; }
        public String getOriginalName() { return originalName; }
        public void setOriginalName(String originalName) { this.originalName = originalName; }
        public String getMimeType() { return mimeType; }
        public void setMimeType(String mimeType) { this.mimeType = mimeType; }
        public long getSize() { return size; }
        public void setSize(long size) { this.size = size; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public byte[] getData() { return data; }
        public void setData(byte[] data) { this.data = data; }
    }

    public static class TimelineEvent extends BaseEntity {
        private String complaintId;
        private String title;
        private String description;
        private String status;
        private String comment;
        private String author;
        private int step = 1;

        public TimelineEvent() { super(); }
        public TimelineEvent(String id, String complaintId, String title, String description,
                             String status, String comment, String author, int step, LocalDateTime createdAt) {
            super(id, createdAt, createdAt);
            this.complaintId = complaintId;
            this.title = title;
            this.description = description;
            this.status = status;
            this.comment = comment;
            this.author = author;
            this.step = step;
        }

        @Override public String getDisplaySummary() { return "Step " + step + ": " + title; }
        public String getComplaintId() { return complaintId; }
        public void setComplaintId(String complaintId) { this.complaintId = complaintId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getComment() { return comment; }
        public void setComment(String comment) { this.comment = comment; }
        public String getAuthor() { return author; }
        public void setAuthor(String author) { this.author = author; }
        public int getStep() { return step; }
        public void setStep(int step) { this.step = step; }
    }

    public static class Feedback extends BaseEntity {
        private String complaintId;
        private int rating;
        private String comment;
        private boolean resolvedSatisfied = true;

        public Feedback() { super(); }
        public Feedback(String id, String complaintId, int rating, String comment,
                        boolean resolvedSatisfied, LocalDateTime createdAt) {
            super(id, createdAt, createdAt);
            this.complaintId = complaintId;
            this.rating = rating;
            this.comment = comment;
            this.resolvedSatisfied = resolvedSatisfied;
        }

        public String getStarString() {
            int clamped = Math.max(0, Math.min(5, rating));
            return "★".repeat(clamped) + "☆".repeat(5 - clamped);
        }

        public String getRatingLabel() {
            return switch (rating) {
                case 1 -> "Poor";
                case 2 -> "Fair";
                case 3 -> "Good";
                case 4 -> "Very Good";
                case 5 -> "Excellent";
                default -> "Rated";
            };
        }

        @Override public String getDisplaySummary() { return rating + "/5 (" + getRatingLabel() + ")"; }
        public String getComplaintId() { return complaintId; }
        public void setComplaintId(String complaintId) { this.complaintId = complaintId; }
        public int getRating() { return rating; }
        public void setRating(int rating) { this.rating = rating; }
        public String getComment() { return comment; }
        public void setComment(String comment) { this.comment = comment; }
        public boolean isResolvedSatisfied() { return resolvedSatisfied; }
        public void setResolvedSatisfied(boolean resolvedSatisfied) { this.resolvedSatisfied = resolvedSatisfied; }
    }

    private String title;
    private String description;
    private String complaintType;
    private Priority priority;
    private Status status;
    private String address;
    private String pinCode;
    private String landmark;
    private Double latitude;
    private Double longitude;
    private String wardId;
    private String departmentId;
    private String assignedWorkerId;
    private String userId;
    private LocalDateTime targetCompletion;
    private LocalDateTime resolvedAt;

    private Ward ward;
    private Department department;
    private FieldWorker assignedWorker;
    private User user;
    private List<Attachment> attachments = new ArrayList<>();
    private List<TimelineEvent> timeline = new ArrayList<>();
    private Feedback feedback;

    public Complaint() {
        super();
        this.priority = Priority.MEDIUM;
        this.status = Status.PENDING_DISPATCH;
    }

    public Complaint(String id, String title, String description, String complaintType,
                     Priority priority, Status status, String address,
                     LocalDateTime createdAt, LocalDateTime updatedAt) {
        super(id, createdAt, updatedAt);
        this.title = title;
        this.description = description;
        this.complaintType = complaintType;
        this.priority = priority != null ? priority : Priority.MEDIUM;
        this.status = status != null ? status : Status.PENDING_DISPATCH;
        this.address = address;
    }

    public boolean isResolved() { return status != null && status.isResolvedOrClosed(); }

    public int getEffectiveStep() {
        if (isResolved()) return 4;
        if (status == Status.PENDING_DISPATCH && assignedWorkerId == null) return 1;
        int step = status != null ? status.getStep() : 1;
        if (timeline != null) {
            for (TimelineEvent ev : timeline) {
                if (ev.getStep() > step && ev.getStep() <= 4) step = ev.getStep();
            }
        }
        return step;
    }

    public String getShortTicketTag() {
        if (id == null) return "—";
        int idx = id.lastIndexOf('-');
        return "#" + (idx >= 0 ? id.substring(idx + 1) : id);
    }

    @Override
    public String getDisplaySummary() {
        return "#" + id + " [" + (status != null ? status.getLabel() : "") + "] - " + title;
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getComplaintType() { return complaintType; }
    public void setComplaintType(String complaintType) { this.complaintType = complaintType; }
    public Priority getPriority() { return priority; }
    public void setPriority(Priority priority) { this.priority = priority; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getPinCode() { return pinCode; }
    public void setPinCode(String pinCode) { this.pinCode = pinCode; }
    public String getLandmark() { return landmark; }
    public void setLandmark(String landmark) { this.landmark = landmark; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public String getWardId() { return wardId; }
    public void setWardId(String wardId) { this.wardId = wardId; }
    public String getDepartmentId() { return departmentId; }
    public void setDepartmentId(String departmentId) { this.departmentId = departmentId; }
    public String getAssignedWorkerId() { return assignedWorkerId; }
    public void setAssignedWorkerId(String assignedWorkerId) { this.assignedWorkerId = assignedWorkerId; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public LocalDateTime getTargetCompletion() { return targetCompletion; }
    public void setTargetCompletion(LocalDateTime targetCompletion) { this.targetCompletion = targetCompletion; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(LocalDateTime resolvedAt) { this.resolvedAt = resolvedAt; }
    public Ward getWard() { return ward; }
    public void setWard(Ward ward) { this.ward = ward; }
    public Department getDepartment() { return department; }
    public void setDepartment(Department department) { this.department = department; }
    public FieldWorker getAssignedWorker() { return assignedWorker; }
    public void setAssignedWorker(FieldWorker assignedWorker) { this.assignedWorker = assignedWorker; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public List<Attachment> getAttachments() { return attachments; }
    public void setAttachments(List<Attachment> attachments) { this.attachments = attachments != null ? attachments : new ArrayList<>(); }
    public List<TimelineEvent> getTimeline() { return timeline; }
    public void setTimeline(List<TimelineEvent> timeline) { this.timeline = timeline != null ? timeline : new ArrayList<>(); }
    public Feedback getFeedback() { return feedback; }
    public void setFeedback(Feedback feedback) { this.feedback = feedback; }
}
