package com.nagrikconnect.service;

import com.nagrikconnect.config.AppConfig.CacheManager;
import com.nagrikconnect.model.CivicModels.AnalyticsReport;
import com.nagrikconnect.model.CivicModels.AnalyticsReport.DepartmentBreakdown;
import com.nagrikconnect.model.CivicModels.AnalyticsReport.OperationsMetrics;
import com.nagrikconnect.model.CivicModels.AnalyticsReport.SlaTurnaround;
import com.nagrikconnect.model.CivicModels.AnalyticsReport.Summary;
import com.nagrikconnect.model.CivicModels.Department;
import com.nagrikconnect.model.CivicModels.FieldWorker;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.Complaint.Feedback;
import com.nagrikconnect.model.Complaint.Status;
import com.nagrikconnect.repository.JdbcCivicRepository;
import com.nagrikconnect.repository.JdbcComplaintRepository;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Computes real-time municipal SLA compliance, department workload, turnaround buckets,
 * worker utilization, hotspot locality, and peak intake windows.
 */
public class AnalyticsService {

    private final JdbcComplaintRepository complaintRepository;
    private final JdbcCivicRepository civicRepository;

    public AnalyticsService() {
        this(new JdbcComplaintRepository(), new JdbcCivicRepository());
    }

    public AnalyticsService(JdbcComplaintRepository complaintRepository, JdbcCivicRepository civicRepository) {
        this.complaintRepository = complaintRepository;
        this.civicRepository = civicRepository;
    }

    public AnalyticsReport getDepartmentAnalytics(String rangeRaw) {
        String range = rangeRaw != null ? rangeRaw.trim().toLowerCase() : "all";
        String cacheKey = "analytics:summary:" + range;
        Optional<AnalyticsReport> cached = CacheManager.getInstance().get(cacheKey, AnalyticsReport.class);
        if (cached.isPresent()) return cached.get();

        LocalDateTime startDate = switch (range) {
            case "today" -> LocalDate.now().atStartOfDay();
            case "7d" -> LocalDateTime.now().minusDays(7);
            case "30d" -> LocalDateTime.now().minusDays(30);
            default -> null;
        };

        List<Complaint> complaints = new ArrayList<>();
        Set<String> inRangeIds = new HashSet<>();
        for (Complaint c : complaintRepository.findAll()) {
            if (startDate == null || (c.getCreatedAt() != null && !c.getCreatedAt().isBefore(startDate))) {
                complaints.add(c);
                inRangeIds.add(c.getId());
            }
        }

        List<Department> departments = civicRepository.findAllDepartments();
        List<FieldWorker> workers = civicRepository.findAllWorkers();
        List<Feedback> feedbacks = new ArrayList<>();
        for (Feedback f : complaintRepository.findAllFeedbacks()) {
            if (startDate == null || inRangeIds.contains(f.getComplaintId())) feedbacks.add(f);
        }

        int total = complaints.size(), inProgress = 0, pending = 0, resolved = 0, slaCompliantCount = 0;
        Map<String, Integer> categoryMap = new LinkedHashMap<>();
        Map<String, Integer> priorityMap = new LinkedHashMap<>(Map.of("Low", 0, "Medium", 0, "Urgent", 0));

        Map<String, int[]> deptCounts = new LinkedHashMap<>();
        Map<String, Department> deptLookup = new LinkedHashMap<>();
        for (Department d : departments) {
            deptLookup.put(d.getId(), d);
            deptCounts.put(d.getId(), new int[4]);
        }

        double totalResHours = 0;
        int resCountWithTime = 0, under24h = 0, between24And48h = 0, breached = 0;
        Map<String, Integer> localityCounts = new HashMap<>();
        Map<String, String> localityLabels = new HashMap<>();
        int[] hourBuckets = new int[24];
        LocalDateTime now = LocalDateTime.now();

        for (Complaint c : complaints) {
            boolean isResolved = c.isResolved();
            boolean isActive = c.getStatus() == Status.IN_PROGRESS || c.getStatus() == Status.ASSIGNED;
            if (isResolved) resolved++;
            else if (isActive) inProgress++;
            else pending++;

            if (c.getDepartmentId() != null && deptCounts.containsKey(c.getDepartmentId())) {
                int[] counts = deptCounts.get(c.getDepartmentId());
                counts[0]++;
                if (isResolved) counts[1]++;
                else if (isActive) counts[2]++;
                else counts[3]++;
            }
            categoryMap.merge(c.getComplaintType(), 1, Integer::sum);
            priorityMap.merge(c.getPriority().getLabel(), 1, Integer::sum);

            LocalDateTime created = c.getCreatedAt() != null ? c.getCreatedAt() : now;
            if (isResolved) {
                LocalDateTime resolvedAt = c.getResolvedAt() != null ? c.getResolvedAt() : created;
                double diffHours = Math.max(0.0, Duration.between(created, resolvedAt).toMinutes() / 60.0);
                totalResHours += diffHours;
                resCountWithTime++;
                if (diffHours <= 24.0) { under24h++; slaCompliantCount++; }
                else if (diffHours <= 48.0) { between24And48h++; slaCompliantCount++; }
                else breached++;
            } else {
                LocalDateTime target = c.getTargetCompletion() != null ? c.getTargetCompletion() : created.plusHours(48);
                if (now.isAfter(target)) breached++;
                else if (isActive) slaCompliantCount++;
            }

            if (c.getAddress() != null && !c.getAddress().isBlank()) {
                String clean = c.getAddress().trim();
                localityLabels.putIfAbsent(clean.toLowerCase(), clean);
                localityCounts.merge(clean.toLowerCase(), 1, Integer::sum);
            }
            hourBuckets[created.getHour()]++;
        }

        double avgResHours = resCountWithTime > 0 ? Math.round((totalResHours / resCountWithTime) * 10.0) / 10.0 : 0.0;
        int slaRate = total > 0 ? (int) Math.round((slaCompliantCount * 100.0) / total) : 100;
        int denom = Math.max(1, resolved + breached);
        int under24Pct = (resolved + breached) > 0 ? (int) Math.round((under24h * 100.0) / denom) : 0;
        int midPct = (resolved + breached) > 0 ? (int) Math.round((between24And48h * 100.0) / denom) : 0;
        int breachPct = (resolved + breached) > 0 ? Math.max(0, 100 - under24Pct - midPct) : 0;

        List<DepartmentBreakdown> deptBreakdown = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : deptCounts.entrySet()) {
            Department d = deptLookup.get(entry.getKey());
            int[] arr = entry.getValue();
            int pct = total > 0 ? (int) Math.round((arr[0] * 100.0) / total) : 0;
            deptBreakdown.add(new DepartmentBreakdown(d.getId(), d.getName(), d.getCode(), arr[0], arr[1], arr[2], arr[3], pct));
        }
        deptBreakdown.sort((a, b) -> Integer.compare(b.total(), a.total()));

        int totalW = workers.size();
        int offDutyW = (int) workers.stream().filter(FieldWorker::isOffDuty).count();
        int deployedW = (int) workers.stream().filter(FieldWorker::isOnSite).count();
        int availW = Math.max(0, totalW - offDutyW - deployedW);
        int utilPct = totalW > 0 ? (int) Math.round((deployedW * 100.0) / Math.max(1, totalW - offDutyW)) : 0;

        String topLocality = "No complaints yet";
        int topLocCount = 0;
        for (Map.Entry<String, Integer> e : localityCounts.entrySet()) {
            if (e.getValue() > topLocCount) {
                topLocCount = e.getValue();
                topLocality = localityLabels.get(e.getKey());
            }
        }
        int topLocPct = total > 0 ? (int) Math.round((topLocCount * 100.0) / total) : 0;

        int peakStart = -1, peakCount = 0;
        for (int h = 0; h < 24; h++) {
            int w = hourBuckets[h] + hourBuckets[(h + 1) % 24];
            if (w > peakCount) { peakCount = w; peakStart = h; }
        }
        String peakWindow = peakStart >= 0 ? formatHour(peakStart) + " – " + formatHour((peakStart + 2) % 24) : "No data";

        String avgRating = null;
        if (!feedbacks.isEmpty()) {
            double avg = feedbacks.stream().mapToInt(Feedback::getRating).average().orElse(0.0);
            avgRating = String.format(Locale.ENGLISH, "%.1f", Math.round(avg * 10.0) / 10.0);
        }

        AnalyticsReport report = new AnalyticsReport(
                range,
                new Summary(total, inProgress, pending, resolved, slaRate + "%",
                        resCountWithTime > 0 ? avgResHours + " hrs" : "0 hrs", avgRating, feedbacks.size()),
                categoryMap, priorityMap, deptBreakdown,
                new SlaTurnaround(under24h, under24Pct, between24And48h, midPct, breached, breachPct),
                new OperationsMetrics(totalW, deployedW, availW, offDutyW, utilPct, topLocality, topLocCount, topLocPct, peakWindow, peakCount));

        CacheManager.getInstance().put(cacheKey, report);
        return report;
    }

    private static String formatHour(int h) {
        return String.format("%02d:00 %s", (h % 12 == 0) ? 12 : (h % 12), h >= 12 ? "PM" : "AM");
    }
}
