package com.nagrikconnect.service;

import com.nagrikconnect.config.AppConfig;
import com.nagrikconnect.config.AppConfig.CacheManager;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.exception.NagrikException.AuthorizationException;
import com.nagrikconnect.exception.NagrikException.FileStorageException;
import com.nagrikconnect.exception.NagrikException.ResourceNotFoundException;
import com.nagrikconnect.exception.NagrikException.ValidationException;
import com.nagrikconnect.model.CivicModels.FieldWorker;
import com.nagrikconnect.model.CivicModels.RoutingSuggestion;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.Complaint.Attachment;
import com.nagrikconnect.model.Complaint.Draft;
import com.nagrikconnect.model.Complaint.Feedback;
import com.nagrikconnect.model.Complaint.Priority;
import com.nagrikconnect.model.Complaint.Status;
import com.nagrikconnect.model.Complaint.TimelineEvent;
import com.nagrikconnect.model.User;
import com.nagrikconnect.model.User.Role;
import com.nagrikconnect.repository.JdbcCivicRepository;
import com.nagrikconnect.repository.JdbcComplaintRepository;
import com.nagrikconnect.repository.JdbcUserRepository;
import com.nagrikconnect.service.RoutingService.SmartRoutingService;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Core grievance lifecycle and media attachment storage service.
 */
public class ComplaintService {

    private static final Map<String, String> EXTENSION_MIME_MAP = Map.ofEntries(
            Map.entry("jpg", "image/jpeg"), Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"), Map.entry("webp", "image/webp"),
            Map.entry("mp4", "video/mp4"), Map.entry("webm", "video/webm"),
            Map.entry("mp3", "audio/mpeg"), Map.entry("wav", "audio/wav"),
            Map.entry("ogg", "audio/ogg"), Map.entry("m4a", "audio/m4a")
    );

    private final JdbcComplaintRepository complaintRepository;
    private final JdbcCivicRepository civicRepository;
    private final JdbcUserRepository userRepository;
    private final RoutingService routingService;

    public ComplaintService() {
        this(new JdbcComplaintRepository(), new JdbcCivicRepository(),
                new JdbcUserRepository(), new SmartRoutingService());
    }

    public ComplaintService(JdbcComplaintRepository complaintRepository, JdbcCivicRepository civicRepository,
                            JdbcUserRepository userRepository, RoutingService routingService) {
        this.complaintRepository = complaintRepository;
        this.civicRepository = civicRepository;
        this.userRepository = userRepository;
        this.routingService = routingService;
    }

    public Complaint submitComplaint(Draft draft, User actor) throws NagrikException {
        if (draft == null || draft.getDescription() == null || draft.getDescription().isBlank()) {
            throw new ValidationException("Complaint description is required.");
        }

        String locationRef = (draft.getLandmark() != null && !draft.getLandmark().isBlank())
                ? draft.getLandmark().trim()
                : (draft.getAddress() != null && !draft.getAddress().isBlank() ? draft.getAddress().trim() : "Bengaluru");
        String effectiveTitle = (draft.getComplaintType() != null && !draft.getComplaintType().isBlank()
                ? draft.getComplaintType() : "Civic Grievance") + " near " + locationRef;

        RoutingSuggestion suggestion = routingService.recommendDepartment(
                effectiveTitle, draft.getDescription(), draft.getComplaintType());

        Priority resolvedPriority = draft.getPriority() != null ? draft.getPriority() : suggestion.getPriority();
        String resolvedType = (draft.getComplaintType() != null && !draft.getComplaintType().isBlank())
                ? draft.getComplaintType() : suggestion.getCategory();
        String complaintId = routingService.generateComplaintId("W14");
        String userId = actor != null ? actor.getId()
                : userRepository.findFirstByRole(Role.CITIZEN).map(User::getId).orElse(null);

        Complaint complaint = new Complaint();
        complaint.setId(complaintId);
        complaint.setTitle(effectiveTitle);
        complaint.setDescription(draft.getDescription().trim());
        complaint.setComplaintType(resolvedType);
        complaint.setPriority(resolvedPriority);
        complaint.setStatus(Status.PENDING_DISPATCH);
        complaint.setAddress(draft.getAddress() != null && !draft.getAddress().isBlank()
                ? draft.getAddress().trim() : "Municipal Area");
        complaint.setPinCode(draft.getPinCode() != null && !draft.getPinCode().isBlank()
                ? draft.getPinCode().trim() : AppConfig.DEFAULT_PINCODE);
        complaint.setLandmark(draft.getLandmark() != null && !draft.getLandmark().isBlank()
                ? draft.getLandmark().trim() : null);
        complaint.setLatitude(draft.getLatitude());
        complaint.setLongitude(draft.getLongitude());
        complaint.setWardId(AppConfig.DEFAULT_WARD_ID);
        complaint.setDepartmentId(suggestion.getDepartmentId());
        complaint.setUserId(userId);
        complaint.setTargetCompletion(routingService.calculateSlaTargetDate(resolvedPriority, 48));

        complaintRepository.save(complaint);

        for (File file : draft.getFiles()) {
            complaintRepository.saveAttachment(storeAttachment(complaintId, file));
        }

        complaintRepository.saveTimelineEvent(new TimelineEvent(
                UUID.randomUUID().toString(), complaintId, "Complaint Registered",
                "Grievance registered under " + resolvedType + ". Categorized and routed to " + suggestion.getDepartmentName() + ".",
                "Registered", null, actor != null ? actor.getName() : "Citizen Portal", 1, LocalDateTime.now()));

        CacheManager.getInstance().invalidateAllOperationalCaches();
        return complaintRepository.findById(complaintId).orElse(complaint);
    }

    @SuppressWarnings("unchecked")
    public List<Complaint> getComplaints(String status, String category, String departmentId,
                                         String search, String citizenOnlyUserId) {
        String cacheKey = "complaints:list:" + String.join("|",
                safe(status), safe(category), safe(departmentId), safe(search), safe(citizenOnlyUserId));
        Optional<List> cached = CacheManager.getInstance().get(cacheKey, List.class);
        if (cached.isPresent()) return (List<Complaint>) cached.get();

        List<Complaint> list = complaintRepository.findFiltered(status, category, departmentId, search, citizenOnlyUserId);
        CacheManager.getInstance().put(cacheKey, list);
        return list;
    }

    public Complaint getComplaintById(String id) throws ResourceNotFoundException {
        Optional<Complaint> cached = CacheManager.getInstance().get("complaints:detail:" + id, Complaint.class);
        if (cached.isPresent()) return cached.get();
        Complaint found = complaintRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found: " + id));
        CacheManager.getInstance().put("complaints:detail:" + id, found);
        return found;
    }

    public Complaint updateStatus(String complaintId, Status newStatus, String comment, String author) throws NagrikException {
        if (newStatus == null) throw new ValidationException("Status field is required.");
        Complaint existing = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found."));

        boolean isResolved = newStatus.isResolvedOrClosed();
        LocalDateTime resolvedAt = isResolved ? LocalDateTime.now() : existing.getResolvedAt();
        complaintRepository.updateStatus(complaintId, newStatus, resolvedAt);

        if (isResolved && existing.getAssignedWorkerId() != null && !existing.isResolved()) {
            int resolvedCount = complaintRepository.countResolvedByWorker(existing.getAssignedWorkerId());
            civicRepository.updateWorkerResolvedCount(existing.getAssignedWorkerId(), resolvedCount);
        }

        String cleanComment = (comment != null && !comment.isBlank()) ? comment.trim() : null;
        complaintRepository.saveTimelineEvent(new TimelineEvent(
                UUID.randomUUID().toString(), complaintId,
                isResolved ? "Resolution & Verification" : "Status updated to " + newStatus.getLabel(),
                cleanComment != null ? cleanComment : "Status transitioned to " + newStatus.getLabel() + ".",
                newStatus.getLabel(), cleanComment,
                (author != null && !author.isBlank()) ? author : "Municipal Officer",
                newStatus.getStep(), LocalDateTime.now()));

        CacheManager.getInstance().invalidateAllOperationalCaches();
        return complaintRepository.findById(complaintId).orElse(existing);
    }

    public Complaint assignWorker(String complaintId, String workerIdOrName, String comment, String author) throws NagrikException {
        Complaint existing = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found."));

        FieldWorker worker = civicRepository.findWorkerById(workerIdOrName).orElse(null);
        if (worker == null && workerIdOrName != null && !workerIdOrName.isBlank()) {
            String needle = workerIdOrName.trim().toLowerCase();
            worker = civicRepository.findAllWorkers().stream()
                    .filter(w -> w.getName().toLowerCase().contains(needle))
                    .findFirst().orElse(null);
        }

        String assignedName = worker != null ? worker.getName()
                : (workerIdOrName != null && !workerIdOrName.isBlank() ? workerIdOrName : "Field Crew");
        if (worker != null) {
            civicRepository.updateWorkerStatus(worker.getId(), "On-Site: Ticket " + existing.getShortTicketTag(), "#9d4400");
        }

        Status nextStatus = existing.getStatus() == Status.PENDING_DISPATCH ? Status.ASSIGNED : existing.getStatus();
        complaintRepository.assignWorker(complaintId, worker != null ? worker.getId() : null, nextStatus);

        String cleanComment = (comment != null && !comment.isBlank())
                ? comment.trim() : "Dispatch initiated for site inspection and resolution.";
        complaintRepository.saveTimelineEvent(new TimelineEvent(
                UUID.randomUUID().toString(), complaintId, "Field Crew Assigned",
                "Assigned to " + assignedName + ".", "Assigned", cleanComment,
                (author != null && !author.isBlank()) ? author : "Municipal Administrator", 2, LocalDateTime.now()));

        CacheManager.getInstance().invalidateAllOperationalCaches();
        return complaintRepository.findById(complaintId).orElse(existing);
    }

    public Feedback submitFeedback(String complaintId, int rating, String comment,
                                   Boolean isResolvedSatisfied, User actor) throws NagrikException {
        if (rating < 1 || rating > 5) throw new ValidationException("Rating between 1 and 5 is required.");
        Complaint existing = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResourceNotFoundException("Complaint not found."));
        if (!existing.isResolved()) {
            throw new ValidationException("Feedback can only be submitted after the complaint has been resolved.");
        }
        if (actor != null && actor.getRole() == Role.CITIZEN
                && existing.getUserId() != null && !existing.getUserId().equals(actor.getId())) {
            throw new AuthorizationException("You can only rate complaints that you submitted.");
        }

        boolean isUpdate = existing.getFeedback() != null;
        String cleanComment = (comment != null && !comment.isBlank()) ? comment.trim() : null;
        boolean satisfied = isResolvedSatisfied != null ? isResolvedSatisfied : rating >= 3;

        Feedback saved = complaintRepository.upsertFeedback(new Feedback(
                isUpdate ? existing.getFeedback().getId() : UUID.randomUUID().toString(),
                complaintId, rating, cleanComment, satisfied, LocalDateTime.now()));

        if (!isUpdate) {
            complaintRepository.saveTimelineEvent(new TimelineEvent(
                    UUID.randomUUID().toString(), complaintId, "Citizen Feedback Received",
                    "Citizen rated resolution " + rating + "/5 stars.", null, cleanComment,
                    actor != null ? actor.getName() : "Citizen", 4, LocalDateTime.now()));
        }

        CacheManager.getInstance().invalidateAllOperationalCaches();
        return saved;
    }

    public boolean deleteComplaint(String complaintId) throws ResourceNotFoundException {
        if (complaintRepository.findById(complaintId).isEmpty()) {
            throw new ResourceNotFoundException("Complaint not found.");
        }
        boolean deleted = complaintRepository.deleteById(complaintId);
        CacheManager.getInstance().invalidateAllOperationalCaches();
        return deleted;
    }

    // --- File Attachment Storage ---

    public String detectMimeType(File file) throws FileStorageException {
        if (file == null || !file.exists() || !file.isFile()) {
            throw new FileStorageException("Selected file does not exist.");
        }
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase() : "";
        String mime = EXTENSION_MIME_MAP.get(ext);
        if (mime == null) {
            throw new FileStorageException("Unsupported file format (" + name + "). Please upload JPG, PNG, WEBP, MP4, or audio files.");
        }
        if (file.length() > AppConfig.MAX_UPLOAD_SIZE_BYTES) {
            throw new FileStorageException(name + ": exceeds the maximum file size of 25 MB.");
        }
        return mime;
    }

    public Attachment storeAttachment(String complaintId, File sourceFile) throws FileStorageException {
        String mimeType = detectMimeType(sourceFile);
        try {
            Path uploadDir = AppConfig.getUploadDirectory();
            Files.createDirectories(uploadDir);
            String id = UUID.randomUUID().toString();
            String sanitized = sourceFile.getName().replaceAll("[^a-zA-Z0-9.-]", "_");
            String uniqueName = System.currentTimeMillis() + "-"
                    + ThreadLocalRandom.current().nextInt(100_000_000, 999_999_999) + "-" + sanitized;
            Path targetPath = uploadDir.resolve(uniqueName);
            Files.copy(sourceFile.toPath(), targetPath, StandardCopyOption.REPLACE_EXISTING);
            return new Attachment(id, complaintId, uniqueName, sourceFile.getName(),
                    mimeType, sourceFile.length(), "/uploads/" + uniqueName,
                    Files.readAllBytes(targetPath), LocalDateTime.now());
        } catch (IOException ex) {
            throw new FileStorageException("Failed to store uploaded evidence file: " + sourceFile.getName(), ex);
        }
    }

    public Path resolveAttachmentFile(Attachment attachment) {
        if (attachment == null) return null;
        Path diskPath = AppConfig.getUploadDirectory().resolve(attachment.getFilename());
        if (Files.exists(diskPath)) return diskPath;
        if (attachment.getData() != null && attachment.getData().length > 0) {
            try {
                Files.createDirectories(AppConfig.getUploadDirectory());
                Files.write(diskPath, attachment.getData());
                return diskPath;
            } catch (IOException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String safe(String val) {
        return val == null ? "" : val;
    }
}
