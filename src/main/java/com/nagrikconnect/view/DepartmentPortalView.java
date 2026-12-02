package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.model.CivicModels;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.User;
import com.nagrikconnect.service.SessionManager;
import com.nagrikconnect.util.AppUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.ArrayList;
import java.util.List;

/**
 * Municipal Department Administration dashboard together with DepartmentComplaintDialog:
 * KPI strip, live search, status and category chips, pagination (7/page), Assign Crew and View Details modal.
 */
public class DepartmentPortalView {

    private static final int PAGE_SIZE = 7;

    private final NavigationController nav;
    private final BorderPane root;

    private List<Complaint> allComplaints = List.of();
    private String searchQuery = "";
    private String statusFilter = "All Status";
    private String categoryFilter = "All";
    private int currentPage = 1;

    private VBox kpiRowContainer;
    private VBox rowsContainer;
    private HBox pagerContainer;
    private final List<Button> statusButtons = new ArrayList<>();
    private final List<Button> categoryButtons = new ArrayList<>();
    private String avgSlaDisplay = "—";

    public DepartmentPortalView(NavigationController nav) {
        this.nav = nav;
        this.root = LayoutHelper.createAdminShell(nav, "complaints", buildBody());
        loadData();
    }

    public Parent getRoot() {
        return root;
    }

    private VBox buildBody() {
        VBox body = new VBox(18);
        body.setPadding(new Insets(24, 28, 32, 28));

        Label heading = new Label("Department Complaints");
        heading.getStyleClass().add("heading-xl");
        Label sub = new Label("View and manage incoming ward grievances");
        sub.getStyleClass().add("text-body");

        kpiRowContainer = new VBox();

        VBox toolbar = new VBox(12);
        toolbar.getStyleClass().add("card");

        TextField searchField = new TextField();
        searchField.setPromptText("🔍 Search by ID, keyword, or locality...");
        searchField.setPrefWidth(320);
        searchField.textProperty().addListener((o, ov, nv) -> {
            searchQuery = nv != null ? nv.trim().toLowerCase() : "";
            currentPage = 1;
            renderTable();
        });

        HBox statusPills = new HBox(8);
        statusPills.setAlignment(Pos.CENTER_LEFT);
        Label stLbl = new Label("STATUS:");
        stLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
        statusPills.getChildren().add(stLbl);

        for (String st : List.of("All Status", "Pending", "In Progress", "Completed")) {
            Button b = new Button(st);
            b.setOnAction(e -> {
                statusFilter = st;
                currentPage = 1;
                updateFilterButtonStyles();
                renderTable();
            });
            statusButtons.add(b);
            statusPills.getChildren().add(b);
        }

        HBox toolbarTop = new HBox(14, searchField, new Region(), statusPills);
        HBox.setHgrow(toolbarTop.getChildren().get(1), Priority.ALWAYS);
        toolbarTop.setAlignment(Pos.CENTER_LEFT);

        HBox catRow = new HBox(8);
        catRow.setAlignment(Pos.CENTER_LEFT);
        Label catLbl = new Label("CATEGORY:");
        catLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
        catRow.getChildren().add(catLbl);

        for (String cat : List.of("All", "Roads & PWD", "Sanitation & SWM", "Streetlighting", "Water & Drainage")) {
            Button b = new Button(cat);
            b.setOnAction(e -> {
                categoryFilter = cat;
                currentPage = 1;
                updateFilterButtonStyles();
                renderTable();
            });
            categoryButtons.add(b);
            catRow.getChildren().add(b);
        }

        updateFilterButtonStyles();
        toolbar.getChildren().addAll(toolbarTop, catRow);

        rowsContainer = new VBox(12);
        pagerContainer = new HBox(10);
        pagerContainer.setAlignment(Pos.CENTER_LEFT);

        body.getChildren().addAll(new VBox(3, heading, sub), kpiRowContainer, toolbar, rowsContainer, pagerContainer);
        return body;
    }

    private void loadData() {
        nav.runAsync(() -> {
            List<Complaint> list = nav.getComplaintService().getComplaints(null, null, null, null, null);
            CivicModels.AnalyticsReport analytics = nav.getAnalyticsService().getDepartmentAnalytics("all");
            return new Object[]{list, analytics};
        }, res -> {
            @SuppressWarnings("unchecked")
            List<Complaint> list = (List<Complaint>) res[0];
            CivicModels.AnalyticsReport analytics = (CivicModels.AnalyticsReport) res[1];
            this.allComplaints = list;
            if (analytics != null && analytics.getSummary() != null) {
                this.avgSlaDisplay = analytics.getSummary().avgResolutionHours().replaceAll("(?i)\\s*hrs$", "");
            }
            renderKpis();
            renderTable();
        }, null);
    }

    private void renderKpis() {
        int total = allComplaints.size();
        int resolved = (int) allComplaints.stream().filter(Complaint::isResolved).count();
        int inProgress = (int) allComplaints.stream()
                .filter(c -> !c.isResolved() && (c.getStatus() == Complaint.Status.IN_PROGRESS
                        || c.getStatus() == Complaint.Status.ASSIGNED
                        || c.getAssignedWorker() != null))
                .count();
        int pending = Math.max(0, total - resolved - inProgress);

        HBox row = new HBox(14,
                LayoutHelper.createKpiCard("Total Received", total + " tickets",
                        "▲ " + pending + " pending assignment", "📥", "#dee8ff"),
                LayoutHelper.createKpiCard("In Progress", inProgress + " in field",
                        "● Active field work deployed", "🚧", "#fef3c7"),
                LayoutHelper.createKpiCard("Resolved Today", resolved + " closed",
                        "✓ Verified municipal redressal", "✅", "#dcfce7"),
                LayoutHelper.createKpiCard("Avg SLA Response", avgSlaDisplay + " hrs",
                        "Within statutory limit (48h)", "⏱", "#f0f3ff")
        );
        kpiRowContainer.getChildren().setAll(row);
    }

    private void renderTable() {
        List<Complaint> filtered = allComplaints.stream().filter(c -> {
            if (!searchQuery.isEmpty()) {
                String hay = (c.getId() + " " + c.getDescription() + " " + c.getAddress() + " "
                        + c.getComplaintType() + " " + (c.getAssignedWorker() != null ? c.getAssignedWorker().getName() : "")
                        + " " + c.getStatus().getLabel()).toLowerCase();
                if (!hay.contains(searchQuery)) return false;
            }

            boolean resolved = c.isResolved();
            boolean inProg = !resolved && (c.getStatus() == Complaint.Status.IN_PROGRESS
                    || c.getStatus() == Complaint.Status.ASSIGNED
                    || c.getAssignedWorker() != null);
            String effStatus = resolved ? "Resolved" : (inProg ? "In Progress" : "Pending");

            if (!"All Status".equals(statusFilter)) {
                if ("Pending".equals(statusFilter) && !"Pending".equals(effStatus)) return false;
                if ("In Progress".equals(statusFilter) && !"In Progress".equals(effStatus)) return false;
                if ("Completed".equals(statusFilter) && !"Resolved".equals(effStatus)) return false;
            }

            if (!"All".equals(categoryFilter)) {
                String cat = ((c.getDepartment() != null ? c.getDepartment().getName() : "") + " " + c.getComplaintType()).toLowerCase();
                boolean matches = switch (categoryFilter) {
                    case "Roads & PWD" -> cat.contains("road") || cat.contains("pothole") || cat.contains("pwd");
                    case "Sanitation & SWM" -> cat.contains("sanit") || cat.contains("waste") || cat.contains("garbage") || cat.contains("swm");
                    case "Streetlighting" -> cat.contains("street") || cat.contains("electric") || cat.contains("light");
                    case "Water & Drainage" -> cat.contains("water") || cat.contains("drain") || cat.contains("storm");
                    default -> true;
                };
                if (!matches) return false;
            }
            return true;
        }).toList();

        int totalPages = Math.max(1, (int) Math.ceil(filtered.size() / (double) PAGE_SIZE));
        int safePage = Math.min(currentPage, totalPages);
        int fromIdx = (safePage - 1) * PAGE_SIZE;
        int toIdx = Math.min(fromIdx + PAGE_SIZE, filtered.size());
        List<Complaint> pageItems = fromIdx < filtered.size() ? filtered.subList(fromIdx, toIdx) : List.of();

        rowsContainer.getChildren().clear();
        if (pageItems.isEmpty()) {
            Label empty = new Label("No complaints match your search and filters.");
            empty.getStyleClass().add("card");
            empty.setMaxWidth(Double.MAX_VALUE);
            rowsContainer.getChildren().add(empty);
        } else {
            for (Complaint c : pageItems) {
                rowsContainer.getChildren().add(buildComplaintRow(c));
            }
        }

        pagerContainer.getChildren().clear();
        String showingText = filtered.isEmpty()
                ? "Showing 0 of 0 complaints"
                : "Showing " + (fromIdx + 1) + "–" + toIdx + " of " + filtered.size() + " complaints";
        Label showing = new Label(showingText);
        showing.getStyleClass().add("text-body");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button prevBtn = new Button("← Previous");
        prevBtn.getStyleClass().add("btn-outline");
        prevBtn.setDisable(safePage <= 1);
        prevBtn.setOnAction(e -> { currentPage = Math.max(1, safePage - 1); renderTable(); });

        HBox pageNums = new HBox(6);
        for (int p = 1; p <= totalPages; p++) {
            final int pNum = p;
            Button pb = new Button(String.valueOf(pNum));
            pb.getStyleClass().add(pNum == safePage ? "chip-btn-active" : "chip-btn");
            pb.setOnAction(e -> { currentPage = pNum; renderTable(); });
            pageNums.getChildren().add(pb);
        }

        Button nextBtn = new Button("Next →");
        nextBtn.getStyleClass().add("btn-outline");
        nextBtn.setDisable(safePage >= totalPages);
        nextBtn.setOnAction(e -> { currentPage = Math.min(totalPages, safePage + 1); renderTable(); });

        pagerContainer.getChildren().addAll(showing, sp, prevBtn, pageNums, nextBtn);
    }

    private HBox buildComplaintRow(Complaint c) {
        boolean resolved = c.isResolved();
        boolean hasAssigned = !resolved && c.getAssignedWorker() != null;
        boolean inProg = !resolved && (hasAssigned || c.getStatus() == Complaint.Status.IN_PROGRESS || c.getStatus() == Complaint.Status.ASSIGNED);

        String borderLeft = resolved ? "#2e7d32" : (inProg ? "#d97706" : "#ba1a1a");
        String rowBg = resolved ? "#f4fbf4" : (inProg ? "#fffbeb" : "#fff8f8");

        HBox row = new HBox(14);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(14, 16, 14, 16));
        row.setStyle("-fx-background-color: " + rowBg
                + "; -fx-border-color: #dee8ff #dee8ff #dee8ff " + borderLeft
                + "; -fx-border-width: 1 1 1 4; -fx-border-radius: 10; -fx-background-radius: 10;");

        String icon = switch (c.getComplaintType()) {
            case "Streetlight" -> "💡";
            case "Garbage / Waste", "Garbage" -> "🗑️";
            case "Drainage / Water", "Drainage", "Water Supply" -> "💧";
            default -> "🛣️";
        };
        String iconBg = resolved ? "#dcfce7" : (inProg ? "#fef3c7" : "#fee2e2");
        Label iconLbl = new Label(icon);
        iconLbl.setMinSize(42, 42);
        iconLbl.setMaxSize(42, 42);
        iconLbl.setAlignment(Pos.CENTER);
        iconLbl.setStyle("-fx-background-color: " + iconBg + "; -fx-background-radius: 10; -fx-font-size: 18px;");

        String deptLabel = c.getDepartment() != null ? c.getDepartment().getName() : c.getComplaintType();
        if (c.getPriority() == Complaint.Priority.URGENT) {
            deptLabel += " • High Priority";
        }
        Label idLbl = new Label("#" + c.getId());
        idLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045; -fx-font-size: 12px;");
        Label deptBadge = new Label(deptLabel);
        deptBadge.getStyleClass().add(resolved ? "pill-resolved" : (inProg ? "pill-progress" : "pill-pending"));
        Label ageLbl = new Label("🕒 Reported " + AppUtils.formatDisplayDateTime(c.getCreatedAt()));
        ageLbl.getStyleClass().add("text-muted");

        Label titleLbl = new Label(c.getDescription());
        titleLbl.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #111c2d;");
        titleLbl.setWrapText(true);

        String workerTxt = c.getAssignedWorker() != null
                ? c.getAssignedWorker().getName() : "Unassigned (Action Needed)";
        Label detailLbl = new Label("📍 " + c.getAddress() + "   •   "
                + (resolved ? "Executed by: " : "👤 Assigned: ") + workerTxt);
        detailLbl.getStyleClass().add("text-body");
        detailLbl.setWrapText(true);

        VBox center = new VBox(5, new HBox(8, idLbl, deptBadge, ageLbl), titleLbl, detailLbl);
        HBox.setHgrow(center, Priority.ALWAYS);

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Label statusPill = new Label(resolved ? "Resolved" : (inProg ? "In Progress" : "Pending Dispatch"));
        statusPill.getStyleClass().add(resolved ? "pill-resolved" : (inProg ? "pill-progress" : "pill-pending"));
        actions.getChildren().add(statusPill);

        if (!resolved && !inProg) {
            Button assignBtn = new Button("🚚 Assign Crew");
            assignBtn.getStyleClass().add("btn-amber");
            assignBtn.setOnAction(e -> nav.showFieldWorkers(c));
            actions.getChildren().add(assignBtn);
        }

        Button viewBtn = new Button("View Details →");
        viewBtn.getStyleClass().add("btn-secondary");
        viewBtn.setOnAction(e ->
                new DepartmentComplaintDialog(nav.getPrimaryStage(), nav, c.getId(), this::loadData).showAndWait());
        actions.getChildren().add(viewBtn);

        row.getChildren().addAll(iconLbl, center, actions);
        return row;
    }

    private void updateFilterButtonStyles() {
        for (Button b : statusButtons) {
            b.getStyleClass().setAll(b.getText().equals(statusFilter) ? "chip-btn-active" : "chip-btn");
        }
        for (Button b : categoryButtons) {
            b.getStyleClass().setAll(b.getText().equals(categoryFilter) ? "chip-btn-active" : "chip-btn");
        }
    }

    /**
     * Admin detail and resolution modal dialog.
     */
    public static class DepartmentComplaintDialog extends Stage {

        public DepartmentComplaintDialog(Stage owner, NavigationController nav,
                                         String complaintId, Runnable onResolved) {
            initOwner(owner);
            initModality(Modality.APPLICATION_MODAL);
            setTitle("Department Complaint Details — #" + complaintId);

            VBox content = new VBox(14);
            content.setPadding(new Insets(24));
            content.setStyle("-fx-background-color: #ffffff;");
            content.getChildren().add(new Label("Loading complaint details..."));

            ScrollPane scroll = new ScrollPane(content);
            scroll.setFitToWidth(true);
            scroll.setPrefSize(720, 650);

            Scene scene = new Scene(scroll);
            var css = getClass().getResource("/css/styles.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());
            setScene(scene);

            nav.runAsync(() -> {
                try {
                    return nav.getComplaintService().getComplaintById(complaintId);
                } catch (Exception ex) {
                    throw new RuntimeException(ex.getMessage(), ex);
                }
            }, c -> render(content, nav, c, onResolved), err ->
                    content.getChildren().setAll(new Label("Failed to load complaint details.")));
        }

        private void render(VBox content, NavigationController nav, Complaint c, Runnable onResolved) {
            content.getChildren().clear();

            Label eyebrow = new Label("DEPARTMENT COMPLAINT DETAILS");
            eyebrow.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");

            Label title = new Label(c.getDescription());
            title.getStyleClass().add("heading-lg");
            title.setWrapText(true);

            Label idLbl = new Label("#" + c.getId());
            idLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");

            GridPane infoGrid = new GridPane();
            infoGrid.setHgap(16);
            infoGrid.setVgap(10);
            String deptName = c.getDepartment() != null ? c.getDepartment().getName() : c.getComplaintType();
            infoGrid.add(cell("CATEGORY", deptName + " (" + c.getPriority().getLabel() + ")"), 0, 0);
            infoGrid.add(new VBox(4, muted("CURRENT STATUS"), LayoutHelper.createStatusPill(c.getStatus())), 1, 0);
            infoGrid.add(cell("LOCATION", "📍 " + c.getAddress()), 0, 1);
            infoGrid.add(cell("ASSIGNED OFFICER / CREW",
                    c.getAssignedWorker() != null ? c.getAssignedWorker().getName() : "Unassigned (Action Needed)"), 1, 1);

            VBox citizenBox = new VBox(6);
            citizenBox.setPadding(new Insets(12));
            citizenBox.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");
            citizenBox.getChildren().add(muted("CITIZEN / COMPLAINANT DETAILS"));
            User citizen = c.getUser();
            if (citizen != null) {
                GridPane cg = new GridPane();
                cg.setHgap(18);
                cg.setVgap(8);
                cg.add(cell("Full Name", citizen.getName()), 0, 0);
                cg.add(cell("Contact Number", citizen.getPhone() != null ? "📞 " + citizen.getPhone() : "Not provided"), 1, 0);
                cg.add(cell("Email Address", citizen.getEmail()), 0, 1);
                if (citizen.getAddress() != null && !citizen.getAddress().isBlank()) {
                    cg.add(cell("Registered Address", citizen.getAddress()), 1, 1);
                }
                citizenBox.getChildren().add(cg);
            } else {
                citizenBox.getChildren().add(new Label("Citizen profile details unavailable for this grievance."));
            }

            ComplaintsLogView.AttachmentGalleryPane gallery =
                    new ComplaintsLogView.AttachmentGalleryPane(c.getAttachments(), nav.getComplaintService());

            content.getChildren().addAll(eyebrow, title, idLbl, infoGrid, citizenBox, gallery);

            if (c.isResolved() && c.getFeedback() != null) {
                VBox fbBox = new VBox(4);
                fbBox.setPadding(new Insets(12));
                fbBox.setStyle("-fx-background-color: #f1f8f1; -fx-border-color: #81c784; -fx-border-radius: 10; -fx-background-radius: 10;");
                Label fbHdr = new Label("CITIZEN FEEDBACK RATING");
                fbHdr.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #2e7d32;");
                Label fbVal = new Label(c.getFeedback().getStarString() + "  " + c.getFeedback().getRating() + "/5 • "
                        + (c.getFeedback().isResolvedSatisfied() ? "Satisfied with resolution" : "Requested follow-up"));
                fbVal.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
                fbBox.getChildren().addAll(fbHdr, fbVal);
                if (c.getFeedback().getComment() != null && !c.getFeedback().getComment().isBlank()) {
                    Label fbComment = new Label("“" + c.getFeedback().getComment() + "”");
                    fbComment.setWrapText(true);
                    fbBox.getChildren().add(fbComment);
                }
                content.getChildren().add(fbBox);
            }

            VBox actBox = new VBox(4);
            actBox.getChildren().addAll(
                    new Label("Complaint reported: " + AppUtils.formatDisplayDateTime(c.getCreatedAt())),
                    new Label(c.isResolved()
                            ? "Status: Marked as resolved and closed."
                            : (c.getStatus() == Complaint.Status.PENDING_DISPATCH
                            ? "Status: Awaiting crew assignment or resolution."
                            : "Status: Assigned team is actively working on this complaint."))
            );
            content.getChildren().add(actBox);

            TextField noteField = new TextField();
            noteField.setPromptText("e.g. Verified on site and repair completed");

            Label errLbl = new Label();
            errLbl.getStyleClass().add("error-banner");
            errLbl.setVisible(false);
            errLbl.setManaged(false);

            if (!c.isResolved()) {
                content.getChildren().addAll(
                        new VBox(4, muted("RESOLUTION REMARKS (OPTIONAL)"), noteField),
                        errLbl
                );
            }

            HBox footer = new HBox(10);
            footer.setAlignment(Pos.CENTER_RIGHT);
            Label footBrand = new Label("NagrikConnect Municipal Administration Core");
            footBrand.getStyleClass().add("text-muted");
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            footer.getChildren().addAll(footBrand, sp);

            if (!c.isResolved()) {
                Button resolveBtn = new Button("✓ Mark as Resolved");
                resolveBtn.getStyleClass().add("btn-green");
                resolveBtn.setOnAction(e -> {
                    resolveBtn.setDisable(true);
                    resolveBtn.setText("Resolving...");
                    String note = noteField.getText().trim().isEmpty()
                            ? "Work completed and verified by Municipal Administrator."
                            : noteField.getText().trim();
                    User admin = SessionManager.getInstance().getCurrentUser();
                    String author = admin != null ? admin.getName() : "Municipal Administrator";
                    nav.runAsync(() -> {
                        try {
                            return nav.getComplaintService().updateStatus(
                                    c.getId(), Complaint.Status.RESOLVED, note, author);
                        } catch (NagrikException ex) {
                            throw new RuntimeException(ex.getMessage(), ex);
                        }
                    }, updated -> {
                        if (onResolved != null) onResolved.run();
                        close();
                    }, err -> {
                        resolveBtn.setDisable(false);
                        resolveBtn.setText("✓ Mark as Resolved");
                        errLbl.setText("⚠  " + (err.getCause() != null ? err.getCause().getMessage() : err.getMessage()));
                        errLbl.setVisible(true);
                        errLbl.setManaged(true);
                    });
                });
                footer.getChildren().add(resolveBtn);
            }

            Button closeBtn = new Button("Close Details");
            closeBtn.getStyleClass().add("btn-navy");
            closeBtn.setOnAction(e -> close());
            footer.getChildren().add(closeBtn);

            content.getChildren().add(footer);
        }

        private static Label muted(String text) {
            Label l = new Label(text);
            l.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
            return l;
        }

        private static VBox cell(String label, String val) {
            Label v = new Label(val != null ? val : "—");
            v.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #002045;");
            v.setWrapText(true);
            return new VBox(2, muted(label), v);
        }
    }
}
