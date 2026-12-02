package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.CivicModels.FieldWorker;
import com.nagrikconnect.model.User;
import com.nagrikconnect.service.SessionManager;
import com.nagrikconnect.view.DepartmentPortalView.DepartmentComplaintDialog;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.List;

/**
 * Field Workers & Crews management dashboard:
 * KPI strip, search, crew cards with Add/Edit/Assign Workload/View Ticket/Free Member/Toggle Duty modals.
 */
public class FieldWorkersView {

    private final NavigationController nav;
    private final Complaint complaintToAssign;
    private final BorderPane root;

    private List<FieldWorker> workers = List.of();
    private String searchQuery = "";
    private VBox kpiContainer;
    private FlowPane crewGrid;

    public FieldWorkersView(NavigationController nav, Complaint complaintToAssign) {
        this.nav = nav;
        this.complaintToAssign = complaintToAssign;
        this.root = LayoutHelper.createAdminShell(nav, "workers", buildBody());
        loadWorkers();
    }

    public Parent getRoot() {
        return root;
    }

    private VBox buildBody() {
        VBox body = new VBox(18);
        body.setPadding(new Insets(24, 28, 32, 28));

        Label heading = new Label("Field Workers & Crews");
        heading.getStyleClass().add("heading-xl");
        Label sub = new Label("Monitor crew availability, current dispatch, and workload across all municipal wards");
        sub.getStyleClass().add("text-body");

        Button addBtn = new Button("+ Add New Crew Member");
        addBtn.getStyleClass().add("btn-navy");
        addBtn.setOnAction(e -> openWorkerFormModal(null));

        HBox hdr = new HBox(16, new VBox(4, heading, sub), new Region(), addBtn);
        HBox.setHgrow(hdr.getChildren().get(1), Priority.ALWAYS);
        hdr.setAlignment(Pos.CENTER_LEFT);

        body.getChildren().add(hdr);

        if (complaintToAssign != null) {
            VBox assignBanner = new VBox(4);
            assignBanner.getStyleClass().add("card");
            assignBanner.setStyle("-fx-border-color: #dee8ff #dee8ff #dee8ff #9d4400; -fx-border-width: 1 1 1 4;");
            Label bTitle = new Label("Assign Crew to Complaint");
            bTitle.getStyleClass().add("heading-md");
            Label bDesc = new Label(complaintToAssign.getDescription());
            bDesc.setStyle("-fx-font-weight: bold;");
            Label bMeta = new Label("#" + complaintToAssign.getId() + " · " + complaintToAssign.getAddress()
                    + " — Choose an available crew below and click '+ Assign Workload'.");
            bMeta.getStyleClass().add("text-body");
            assignBanner.getChildren().addAll(bTitle, bDesc, bMeta);
            body.getChildren().add(assignBanner);
        }

        TextField searchField = new TextField();
        searchField.setPromptText("🔍 Search crew, worker, role, or ticket...");
        searchField.setMaxWidth(380);
        searchField.textProperty().addListener((o, ov, nv) -> {
            searchQuery = nv != null ? nv.trim().toLowerCase() : "";
            renderGrid();
        });

        kpiContainer = new VBox();
        crewGrid = new FlowPane(16, 16);
        crewGrid.setPrefWrapLength(960);

        body.getChildren().addAll(kpiContainer, searchField, crewGrid);
        return body;
    }

    private void loadWorkers() {
        nav.runAsync(() -> nav.getCivicAdminService().getAllWorkers(),
                list -> {
                    this.workers = list;
                    renderKpis();
                    renderGrid();
                }, null);
    }

    private void renderKpis() {
        int total = workers.size();
        int onSite = (int) workers.stream().filter(FieldWorker::isOnSite).count();
        int offDuty = (int) workers.stream().filter(FieldWorker::isOffDuty).count();
        int available = Math.max(0, total - onSite - offDuty);

        HBox row = new HBox(14,
                LayoutHelper.createKpiCard("Total Field Staff", String.valueOf(total), "Across municipal units", "👷", "#dee8ff"),
                LayoutHelper.createKpiCard("On-Site Now", String.valueOf(onSite), "Actively deployed", "🚧", "#fef3c7"),
                LayoutHelper.createKpiCard("Available / On Standby", String.valueOf(available), "Ready for dispatch", "✅", "#dcfce7"),
                LayoutHelper.createKpiCard("On Leave / Off-Duty", String.valueOf(offDuty), "Scheduled rotation", "🛌", "#f0f3ff")
        );
        kpiContainer.getChildren().setAll(row);
    }

    private void renderGrid() {
        crewGrid.getChildren().clear();
        List<FieldWorker> filtered = workers.stream().filter(w -> {
            if (searchQuery.isEmpty()) return true;
            String hay = (w.getName() + " " + w.getRole() + " " + w.getEffectiveStatus()
                    + " " + (w.getActiveTicketTag() != null ? w.getActiveTicketTag() : "")).toLowerCase();
            return hay.contains(searchQuery);
        }).toList();

        for (FieldWorker w : filtered) {
            crewGrid.getChildren().add(buildWorkerCard(w));
        }
    }

    private VBox buildWorkerCard(FieldWorker w) {
        VBox card = new VBox(10);
        card.getStyleClass().add("card");
        card.setPrefWidth(305);
        card.setMinWidth(290);

        Label avatar = new Label(w.getInitials());
        avatar.setMinSize(42, 42);
        avatar.setMaxSize(42, 42);
        avatar.setAlignment(Pos.CENTER);
        avatar.setStyle("-fx-background-color: " + w.getAvatarColorHex()
                + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-background-radius: 21; -fx-font-size: 14px;");

        Label nameLbl = new Label(w.getName());
        nameLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #002045;");
        Label roleLbl = new Label(w.getRole());
        roleLbl.getStyleClass().add("text-muted");
        roleLbl.setWrapText(true);

        HBox statusLine = new HBox(6,
                new Circle(4, Color.web(w.getEffectiveDotColor())),
                new Label(w.getEffectiveStatus()));
        statusLine.setAlignment(Pos.CENTER_LEFT);
        ((Label) statusLine.getChildren().get(1)).setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

        VBox infoCol = new VBox(2, nameLbl, roleLbl, statusLine);
        HBox.setHgrow(infoCol, Priority.ALWAYS);

        Button editBtn = new Button("✏ Edit");
        editBtn.getStyleClass().add("btn-outline");
        editBtn.setOnAction(e -> openWorkerFormModal(w));

        HBox top = new HBox(10, avatar, infoCol, editBtn);
        top.setAlignment(Pos.TOP_LEFT);

        String metricLabel = w.getRole() != null && w.getRole().contains("QC")
                ? "Audits Completed" : "Tickets Closed / Resolved";
        String assignmentTag = w.getActiveTicketTag() != null ? w.getActiveTicketTag() : "—";

        card.getChildren().addAll(
                top,
                new Separator(),
                statRow("Contact Number", w.getPhone() != null ? w.getPhone() : "Not provided"),
                statRow("Active Assignment", assignmentTag),
                statRow(metricLabel, String.valueOf(w.getTicketsClosedMonth()))
        );

        if (w.isOnSite()) {
            Button viewBtn = new Button("View Ticket →");
            viewBtn.getStyleClass().add("btn-secondary");
            viewBtn.setMaxWidth(Double.MAX_VALUE);
            viewBtn.setOnAction(e -> {
                if (w.getActiveComplaintId() != null) {
                    new DepartmentComplaintDialog(nav.getPrimaryStage(), nav,
                            w.getActiveComplaintId(), this::loadWorkers).showAndWait();
                }
            });

            Button freeBtn = new Button("✓ Free Member");
            freeBtn.getStyleClass().add("btn-green");
            freeBtn.setMaxWidth(Double.MAX_VALUE);
            freeBtn.setOnAction(e -> nav.runAsync(() -> {
                try {
                    return nav.getCivicAdminService().freeWorker(w.getId());
                } catch (NagrikException ex) {
                    throw new RuntimeException(ex.getMessage(), ex);
                }
            }, ids -> loadWorkers(), null));

            HBox btns = new HBox(8, viewBtn, freeBtn);
            HBox.setHgrow(viewBtn, Priority.ALWAYS);
            HBox.setHgrow(freeBtn, Priority.ALWAYS);
            card.getChildren().add(btns);
        } else if (w.isOffDuty()) {
            Button onDutyBtn = new Button("Put On-Duty (Available)");
            onDutyBtn.getStyleClass().add("btn-secondary");
            onDutyBtn.setMaxWidth(Double.MAX_VALUE);
            onDutyBtn.setOnAction(e -> toggleDuty(w, "Available Now", "#61b15f"));
            card.getChildren().add(onDutyBtn);
        } else {
            Button assignBtn = new Button("+ Assign Workload");
            assignBtn.getStyleClass().add("btn-navy");
            assignBtn.setMaxWidth(Double.MAX_VALUE);
            assignBtn.setOnAction(e -> {
                if (complaintToAssign != null) {
                    assignToComplaint(w, complaintToAssign.getId(), true);
                } else {
                    openAssignWorkloadModal(w);
                }
            });

            Button offDutyBtn = new Button("Off-Duty");
            offDutyBtn.getStyleClass().add("btn-secondary");
            offDutyBtn.setOnAction(e -> toggleDuty(w, "Off-Duty (Rotation)", "#c4c6cf"));

            HBox btns = new HBox(8, assignBtn, offDutyBtn);
            HBox.setHgrow(assignBtn, Priority.ALWAYS);
            card.getChildren().add(btns);
        }

        return card;
    }

    private void toggleDuty(FieldWorker w, String status, String dotColor) {
        nav.runAsync(() -> {
            try {
                return nav.getCivicAdminService().updateWorkerStatus(w.getId(), status, dotColor);
            } catch (NagrikException ex) {
                throw new RuntimeException(ex.getMessage(), ex);
            }
        }, updated -> loadWorkers(), null);
    }

    private void assignToComplaint(FieldWorker w, String complaintId, boolean returnToComplaints) {
        User admin = SessionManager.getInstance().getCurrentUser();
        String author = admin != null ? admin.getName() : "Municipal Administrator";
        nav.runAsync(() -> {
            try {
                return nav.getComplaintService().assignWorker(complaintId, w.getId(), null, author);
            } catch (NagrikException ex) {
                throw new RuntimeException(ex.getMessage(), ex);
            }
        }, updated -> {
            if (returnToComplaints) {
                nav.showDepartmentPortal();
            } else {
                loadWorkers();
            }
        }, null);
    }

    private void openAssignWorkloadModal(FieldWorker worker) {
        Stage modal = new Stage();
        modal.initOwner(nav.getPrimaryStage());
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle("Assign Workload — " + worker.getName());

        VBox box = new VBox(12);
        box.setPadding(new Insets(22));
        box.setPrefWidth(520);
        box.setStyle("-fx-background-color: #ffffff;");

        Label hdr = new Label("Assign Workload to " + worker.getName());
        hdr.getStyleClass().add("heading-lg");

        List<Complaint> open = nav.getComplaintService().getComplaints(null, null, null, null, null)
                .stream().filter(c -> !c.isResolved()).toList();

        ComboBox<Complaint> complaintCombo = new ComboBox<>();
        complaintCombo.getItems().addAll(open);
        complaintCombo.setMaxWidth(Double.MAX_VALUE);
        complaintCombo.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Complaint item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : "#" + item.getId() + " — " + item.getDescription());
            }
        });
        complaintCombo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Complaint item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "Select an open complaint..." : "#" + item.getId() + " — " + item.getDescription());
            }
        });
        if (!open.isEmpty()) complaintCombo.getSelectionModel().selectFirst();

        TextField customTaskField = new TextField();
        customTaskField.setPromptText("Or enter custom ticket / task reference (e.g. Site Inspection)");

        Button cancelBtn = new Button("Cancel");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setOnAction(e -> modal.close());

        Button confirmBtn = new Button("Confirm Dispatch →");
        confirmBtn.getStyleClass().add("btn-navy");
        confirmBtn.setOnAction(e -> {
            Complaint selected = complaintCombo.getValue();
            String custom = customTaskField.getText().trim();
            if (selected != null && custom.isEmpty()) {
                modal.close();
                assignToComplaint(worker, selected.getId(), false);
            } else if (!custom.isEmpty()) {
                String tag = custom.startsWith("#") ? custom : "#" + custom;
                modal.close();
                toggleDuty(worker, "On-Site: Ticket " + tag, "#9d4400");
            }
        });

        HBox actions = new HBox(10, cancelBtn, confirmBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        box.getChildren().addAll(
                hdr,
                new Label("Select Open Grievance:"),
                complaintCombo,
                new Label("Or Custom Task Reference:"),
                customTaskField,
                actions
        );

        Scene scene = new Scene(box);
        var css = getClass().getResource("/css/styles.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        modal.setScene(scene);
        modal.showAndWait();
    }

    private void openWorkerFormModal(FieldWorker existing) {
        boolean isEdit = existing != null;
        Stage modal = new Stage();
        modal.initOwner(nav.getPrimaryStage());
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle(isEdit ? "Edit Staff Member Details" : "+ Add New Crew Member");

        VBox box = new VBox(12);
        box.setPadding(new Insets(22));
        box.setPrefWidth(460);
        box.setStyle("-fx-background-color: #ffffff;");

        Label hdr = new Label(isEdit ? "Edit Staff Member Details" : "+ Add New Crew Member");
        hdr.getStyleClass().add("heading-lg");

        Label errLbl = new Label();
        errLbl.getStyleClass().add("error-banner");
        errLbl.setWrapText(true);
        errLbl.setVisible(false);
        errLbl.setManaged(false);

        TextField nameField = new TextField(isEdit ? existing.getName() : "");
        nameField.setPromptText("e.g. Ramesh Kumar");
        TextField roleField = new TextField(isEdit ? existing.getRole() : "");
        roleField.setPromptText("e.g. Junior Engineer • Roads & PWD");

        ComboBox<String> deptBox = new ComboBox<>();
        deptBox.getItems().addAll(
                "Roads & Public Works (PWD)",
                "Electrical & Streetlighting",
                "Sanitation (SWM)",
                "Water Supply & Drainage"
        );
        deptBox.setMaxWidth(Double.MAX_VALUE);
        deptBox.setValue(isEdit && existing.getDepartment() != null
                ? existing.getDepartment().getName()
                : "Roads & Public Works (PWD)");

        TextField phoneField = new TextField(isEdit && existing.getPhone() != null ? existing.getPhone() : "");
        phoneField.setPromptText("+91 98765 00000");

        ComboBox<String> statusBox = new ComboBox<>();
        statusBox.getItems().addAll("Available Now", "Off-Duty (Rotation)");
        statusBox.setMaxWidth(Double.MAX_VALUE);
        statusBox.setValue("Available Now");

        Button cancelBtn = new Button("Cancel");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setOnAction(e -> modal.close());

        Button saveBtn = new Button(isEdit ? "Save Details" : "Add Crew Member →");
        saveBtn.getStyleClass().add("btn-navy");
        saveBtn.setOnAction(e -> {
            errLbl.setVisible(false);
            errLbl.setManaged(false);
            nav.runAsync(() -> {
                try {
                    if (isEdit) {
                        return nav.getCivicAdminService().updateWorker(
                                existing.getId(), nameField.getText(), roleField.getText(),
                                deptBox.getValue(), phoneField.getText());
                    } else {
                        return nav.getCivicAdminService().createWorker(
                                nameField.getText(), roleField.getText(),
                                deptBox.getValue(), phoneField.getText(), statusBox.getValue());
                    }
                } catch (NagrikException ex) {
                    throw new RuntimeException(ex.getMessage(), ex);
                }
            }, saved -> {
                modal.close();
                loadWorkers();
            }, err -> {
                String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                errLbl.setText("⚠  " + msg);
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            });
        });

        HBox actions = new HBox(10, cancelBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        box.getChildren().addAll(
                hdr, errLbl,
                labeled("Full Name *", nameField),
                labeled("Role & Designation *", roleField),
                labeled("Department *", deptBox),
                labeled("Contact Number *", phoneField)
        );
        if (!isEdit) {
            box.getChildren().add(labeled("Initial Availability", statusBox));
        }
        box.getChildren().add(actions);

        Scene scene = new Scene(box);
        var css = getClass().getResource("/css/styles.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        modal.setScene(scene);
        modal.showAndWait();
    }

    private static HBox statRow(String label, String val) {
        Label l = new Label(label);
        l.getStyleClass().add("text-body");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label v = new Label(val);
        v.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #002045;");
        return new HBox(8, l, sp, v);
    }

    private static VBox labeled(String text, Control c) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
        return new VBox(4, l, c);
    }
}
