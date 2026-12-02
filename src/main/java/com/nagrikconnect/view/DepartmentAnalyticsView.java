package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.model.CivicModels.AnalyticsReport;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Department Analytics & Performance view:
 * Date range filters, 4 KPI cards, Department Workload progress bars, SLA Turnaround, and Operations tiles.
 */
public class DepartmentAnalyticsView {

    private static final Map<String, String> RANGES = new LinkedHashMap<>();
    static {
        RANGES.put("today", "Today");
        RANGES.put("7d", "Last 7 Days");
        RANGES.put("30d", "Last 30 Days");
        RANGES.put("all", "All Time");
    }

    private final NavigationController nav;
    private final BorderPane root;

    private String selectedRange = "all";
    private final Map<String, Button> rangeButtons = new LinkedHashMap<>();
    private VBox contentArea;

    public DepartmentAnalyticsView(NavigationController nav) {
        this.nav = nav;
        this.root = LayoutHelper.createAdminShell(nav, "analytics", buildBody());
        loadAnalytics();
    }

    public Parent getRoot() {
        return root;
    }

    private VBox buildBody() {
        VBox body = new VBox(18);
        body.setPadding(new Insets(24, 28, 32, 28));

        Label eyebrow = new Label("MUNICIPAL OPERATIONS • LIVE ANALYTICS");
        eyebrow.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
        Label title = new Label("Department Analytics & Performance");
        title.getStyleClass().add("heading-xl");
        Label sub = new Label("Real-time overview of civic operations, resolution rates, department workload, and field squad utilization.");
        sub.getStyleClass().add("text-body");
        sub.setWrapText(true);

        HBox filterBox = new HBox(8);
        filterBox.setAlignment(Pos.CENTER_RIGHT);
        for (Map.Entry<String, String> entry : RANGES.entrySet()) {
            Button b = new Button(entry.getValue());
            b.setOnAction(e -> {
                selectedRange = entry.getKey();
                updateRangeButtons();
                loadAnalytics();
            });
            rangeButtons.put(entry.getKey(), b);
            filterBox.getChildren().add(b);
        }
        updateRangeButtons();

        HBox headerRow = new HBox(16, new VBox(4, eyebrow, title, sub), new Region(), filterBox);
        HBox.setHgrow(headerRow.getChildren().get(1), Priority.ALWAYS);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        contentArea = new VBox(18);
        contentArea.getChildren().add(new Label("Loading analytics..."));

        body.getChildren().addAll(headerRow, contentArea);
        return body;
    }

    private void updateRangeButtons() {
        for (Map.Entry<String, Button> entry : rangeButtons.entrySet()) {
            entry.getValue().getStyleClass().setAll(
                    entry.getKey().equals(selectedRange) ? "chip-btn-active" : "chip-btn");
        }
    }

    private void loadAnalytics() {
        nav.runAsync(() -> nav.getAnalyticsService().getDepartmentAnalytics(selectedRange),
                this::renderReport, null);
    }

    private void renderReport(AnalyticsReport report) {
        contentArea.getChildren().clear();
        AnalyticsReport.Summary s = report.getSummary();
        AnalyticsReport.SlaTurnaround sla = report.getSlaTurnaround();
        AnalyticsReport.OperationsMetrics ops = report.getOperations();

        // 1. KPI Row
        String ratingDisplay = s.avgRating() != null ? s.avgRating() + " / 5.0" : "No ratings";
        String ratingSub = s.ratingCount() > 0
                ? s.ratingCount() + " post-resolution rating(s)" : "Awaiting post-resolution feedback";

        HBox kpiRow = new HBox(14,
                LayoutHelper.createKpiCard("Total Handled", String.valueOf(s.totalComplaints()),
                        s.resolved() + " Resolved • " + s.inProgress() + " In Progress • " + s.pendingDispatch() + " Pending",
                        "📋", "#dee8ff"),
                LayoutHelper.createKpiCard("Avg. Resolution Time",
                        s.avgResolutionHours().replaceAll("(?i)\\s*hrs$", "") + " hrs",
                        "Target ≤ 48 Hours", "⏱️", "#f0f3ff"),
                LayoutHelper.createKpiCard("SLA Compliance Rate", s.slaComplianceRate(),
                        "On-Time Redressal Charter", "✓", "#dcfce7"),
                LayoutHelper.createKpiCard("Citizen Satisfaction", ratingDisplay,
                        ratingSub, "★", "#fef3c7")
        );

        // 2. Mid Grid: Department Workload + SLA Turnaround
        VBox deptPanel = new VBox(12);
        deptPanel.getStyleClass().add("card");
        HBox.setHgrow(deptPanel, Priority.ALWAYS);
        deptPanel.setMaxWidth(Double.MAX_VALUE);

        HBox dHdr = new HBox(8, new Label("Department Workload & Distribution"), new Region(),
                new Label("Total: " + s.totalComplaints()));
        ((Label) dHdr.getChildren().get(0)).getStyleClass().add("heading-md");
        ((Label) dHdr.getChildren().get(2)).getStyleClass().add("pill-info");
        HBox.setHgrow(dHdr.getChildren().get(1), Priority.ALWAYS);
        deptPanel.getChildren().add(dHdr);

        for (AnalyticsReport.DepartmentBreakdown d : report.getDepartmentBreakdown()) {
            HBox barTop = new HBox(8,
                    new Label(d.name()),
                    new Region(),
                    new Label(d.resolved() + " Resolved • " + d.percentage() + "% (" + d.total() + ")"));
            ((Label) barTop.getChildren().get(0)).setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
            ((Label) barTop.getChildren().get(2)).getStyleClass().add("text-muted");
            HBox.setHgrow(barTop.getChildren().get(1), Priority.ALWAYS);

            ProgressBar pb = new ProgressBar(d.percentage() / 100.0);
            pb.setMaxWidth(Double.MAX_VALUE);
            pb.setPrefHeight(10);
            String barClass = switch (d.id()) {
                case "pwd" -> "bar-roads";
                case "swm" -> "bar-sanitation";
                case "electrical" -> "bar-electrical";
                default -> "bar-water";
            };
            pb.getStyleClass().add(barClass);
            deptPanel.getChildren().add(new VBox(4, barTop, pb));
        }

        VBox slaPanel = new VBox(12);
        slaPanel.getStyleClass().add("card");
        HBox.setHgrow(slaPanel, Priority.ALWAYS);
        slaPanel.setMaxWidth(Double.MAX_VALUE);

        HBox sHdr = new HBox(8, new Label("SLA & Resolution Turnaround"), new Region(),
                new Label("Compliance: " + s.slaComplianceRate()));
        ((Label) sHdr.getChildren().get(0)).getStyleClass().add("heading-md");
        ((Label) sHdr.getChildren().get(2)).getStyleClass().add("pill-info");
        HBox.setHgrow(sHdr.getChildren().get(1), Priority.ALWAYS);

        slaPanel.getChildren().addAll(
                sHdr,
                slaRow("Resolved <24 Hours", sla.under24hCount() + " complaint(s) fast-tracked",
                        sla.under24hPct() + "% Ahead", "#f0f3ff", "#2e7d32"),
                slaRow("Resolved 24–48 Hours", sla.between24And48hCount() + " complaint(s) within SLA",
                        sla.between24And48hPct() + "% On Target", "#f0f3ff", "#002045"),
                slaRow("Breached / Overdue (>48 Hours)", sla.breachedCount() + " complaint(s) requiring review",
                        sla.breachedPct() + "% Overdue", "#fff5f5", "#ba1a1a")
        );

        HBox midGrid = new HBox(18, deptPanel, slaPanel);

        // 3. Operations & Resource Utilization
        VBox opsPanel = new VBox(14);
        opsPanel.getStyleClass().add("card");
        HBox oHdr = new HBox(8, new Label("Ward Operations & Resource Utilization"), new Region(),
                new Label("Live Status"));
        ((Label) oHdr.getChildren().get(0)).getStyleClass().add("heading-md");
        ((Label) oHdr.getChildren().get(2)).getStyleClass().add("pill-resolved");
        HBox.setHgrow(oHdr.getChildren().get(1), Priority.ALWAYS);

        int onDuty = Math.max(0, ops.totalWorkers() - ops.offDutyWorkers());
        HBox opsGrid = new HBox(14,
                opsTile("Active Field Squads", ops.deployedWorkers() + " Deployed",
                        "Out of " + ops.totalWorkers() + " total staff (" + ops.offDutyWorkers() + " off-duty)",
                        ops.availableWorkers() + " Available Now"),
                opsTile("Active Crew Utilization", ops.utilizationPct() + "% In Field",
                        ops.deployedWorkers() + " on-site / " + onDuty + " on-duty",
                        ops.utilizationPct() >= 80 ? "High Load" : "Balanced Capacity"),
                opsTile("Most Reported Locality", ops.topLocality(),
                        ops.topLocalityCount() + " complaint(s) • " + ops.topLocalityPct() + "% of total",
                        "Priority Inspection Zone"),
                opsTile("Peak Reporting Hours", ops.peakReportingWindow(),
                        ops.peakCount() + " complaint(s) logged in peak window",
                        "Auto-Routing Active")
        );
        opsPanel.getChildren().addAll(oHdr, opsGrid);

        contentArea.getChildren().addAll(kpiRow, midGrid, opsPanel);
    }

    private HBox slaRow(String title, String desc, String badge, String bg, String accent) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12));
        row.setStyle("-fx-background-color: " + bg + "; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8;");
        VBox left = new VBox(2, new Label(title), new Label(desc));
        ((Label) left.getChildren().get(0)).setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
        ((Label) left.getChildren().get(1)).getStyleClass().add("text-muted");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label right = new Label(badge);
        right.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: " + accent + ";");
        row.getChildren().addAll(left, sp, right);
        return row;
    }

    private VBox opsTile(String label, String main, String sub, String footer) {
        VBox tile = new VBox(6);
        tile.setPadding(new Insets(14));
        tile.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");
        HBox.setHgrow(tile, Priority.ALWAYS);
        tile.setMaxWidth(Double.MAX_VALUE);

        Label l = new Label(label.toUpperCase());
        l.getStyleClass().add("kpi-label");
        Label m = new Label(main);
        m.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #002045;");
        m.setWrapText(true);
        Label s = new Label(sub);
        s.getStyleClass().add("text-muted");
        s.setWrapText(true);
        Label f = new Label(footer);
        f.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #2e7d32;");
        tile.getChildren().addAll(l, m, s, f);
        return tile;
    }
}
