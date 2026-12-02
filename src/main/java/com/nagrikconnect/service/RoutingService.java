package com.nagrikconnect.service;

import com.nagrikconnect.model.CivicModels.RoutingSuggestion;
import com.nagrikconnect.model.Complaint.Priority;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Strategy interface for smart civic complaint routing and SLA calculation, with default {@link SmartRoutingService}.
 */
public interface RoutingService {

    RoutingSuggestion recommendDepartment(String title, String description, String explicitCategory);

    LocalDateTime calculateSlaTargetDate(Priority priority, int departmentSlaHours);

    String generateComplaintId(String wardCode);

    /**
     * Keyword and category-based smart routing implementation.
     */
    class SmartRoutingService implements RoutingService {

        private record CategoryRoute(String departmentId, String departmentName, String category, String reason) {}

        private static final Map<String, CategoryRoute> CATEGORY_ROUTING = Map.of(
                "pothole / road", new CategoryRoute("pwd", "Roads & Public Works (PWD)", "Pothole / Road",
                        "Routed by selected category to Roads & Public Works (PWD)."),
                "streetlight", new CategoryRoute("electrical", "Electrical & Streetlighting", "Streetlight",
                        "Routed by selected category to Electrical & Streetlighting."),
                "garbage / waste", new CategoryRoute("swm", "Sanitation (SWM)", "Garbage / Waste",
                        "Routed by selected category to Sanitation (SWM)."),
                "garbage", new CategoryRoute("swm", "Sanitation (SWM)", "Garbage / Waste",
                        "Routed by selected category to Sanitation (SWM)."),
                "drainage / water", new CategoryRoute("water", "Water Supply & Drainage", "Drainage / Water",
                        "Routed by selected category to Water Supply & Drainage."),
                "drainage", new CategoryRoute("water", "Water Supply & Drainage", "Drainage / Water",
                        "Routed by selected category to Water Supply & Drainage."),
                "water supply", new CategoryRoute("water", "Water Supply & Drainage", "Drainage / Water",
                        "Routed by selected category to Water Supply & Drainage.")
        );

        @Override
        public RoutingSuggestion recommendDepartment(String title, String description, String explicitCategory) {
            String safeTitle = title != null ? title : "";
            String safeDesc = description != null ? description : "";
            String descAndTitle = (safeDesc + " " + safeTitle).toLowerCase();

            if (explicitCategory != null && !explicitCategory.isBlank()) {
                CategoryRoute route = CATEGORY_ROUTING.get(explicitCategory.trim().toLowerCase());
                if (route != null) {
                    return new RoutingSuggestion(route.departmentId(), route.departmentName(), route.category(),
                            0.98, inferPriority(route.departmentId(), descAndTitle), route.reason());
                }
            }

            String text = (safeDesc + " " + safeTitle + " " + (explicitCategory != null ? explicitCategory : "")).toLowerCase();

            if (containsAny(text, "streetlight", "light", "lamp", "pole", "bulb", "dark", "wire", "blackout", "flickering")) {
                return new RoutingSuggestion("electrical", "Electrical & Streetlighting", "Streetlight",
                        0.92, inferPriority("electrical", text),
                        "Matched municipal street lighting and public electrical keywords.");
            }
            if (containsAny(text, "garbage", "waste", "trash", "bin", "dump", "litter", "smell", "debris", "sweeper")) {
                return new RoutingSuggestion("swm", "Sanitation (SWM)", "Garbage / Waste",
                        0.94, inferPriority("swm", text),
                        "Matched solid waste management and sanitation keywords.");
            }
            if (containsAny(text, "drain", "drainage", "water", "sewer", "pipe", "overflow", "leak", "contamination", "sump", "flood")) {
                return new RoutingSuggestion("water", "Water Supply & Drainage", "Drainage / Water",
                        0.91, inferPriority("water", text),
                        "Matched municipal water supply, stormwater, and drainage keywords.");
            }
            if (containsAny(text, "pothole", "road", "paver", "footpath", "sidewalk", "asphalt", "tar", "crater", "divider")) {
                return new RoutingSuggestion("pwd", "Roads & Public Works (PWD)", "Pothole / Road",
                        0.95, inferPriority("pwd", text),
                        "Matched road infrastructure and pavement maintenance keywords.");
            }

            return new RoutingSuggestion("pwd", "Roads & Public Works (PWD)",
                    (explicitCategory != null && !explicitCategory.isBlank()) ? explicitCategory : "General Civic Issue",
                    0.60, Priority.MEDIUM,
                    "Default civic department assignment based on general intake guidelines.");
        }

        @Override
        public LocalDateTime calculateSlaTargetDate(Priority priority, int departmentSlaHours) {
            int hours = priority != null ? priority.getSlaHours() : (departmentSlaHours > 0 ? departmentSlaHours : 48);
            return LocalDateTime.now().plusHours(hours);
        }

        @Override
        public String generateComplaintId(String wardCode) {
            String code = (wardCode != null && !wardCode.isBlank()) ? wardCode : "W14";
            return "GRV-" + Year.now().getValue() + "-" + code + "-" + ThreadLocalRandom.current().nextInt(1000, 10000);
        }

        private Priority inferPriority(String deptId, String text) {
            if ("pwd".equals(deptId) && containsAny(text, "accident", "deep", "severe")) return Priority.URGENT;
            if ("electrical".equals(deptId) && containsAny(text, "spark", "danger", "shock")) return Priority.URGENT;
            if ("water".equals(deptId) && containsAny(text, "flood", "sewer", "contamination")) return Priority.URGENT;
            if ("swm".equals(deptId)) return containsAny(text, "overflow", "rotten") ? Priority.MEDIUM : Priority.LOW;
            return Priority.MEDIUM;
        }

        private boolean containsAny(String text, String... keywords) {
            for (String kw : keywords) {
                if (text.contains(kw)) return true;
            }
            return false;
        }
    }
}
