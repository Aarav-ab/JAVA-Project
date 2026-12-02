package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.model.CivicModels;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.User;
import com.nagrikconnect.service.ComplaintService;
import com.nagrikconnect.service.SessionManager;
import com.nagrikconnect.util.AppUtils;
import com.nagrikconnect.util.AudioRecorderUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.awt.Desktop;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Citizen's My Complaints Log together with ComplaintTimelineDialog,
 * AttachmentGalleryPane, and FeedbackPane.
 */
public class ComplaintsLogView {

    private final NavigationController nav;
    private final BorderPane root;

    private String activeFilter = "All";
    private List<Complaint> cachedMyComplaints = List.of();
    private VBox listBox;
    private Button allTab;
    private Button activeTab;
    private Button resolvedTab;

    public ComplaintsLogView(NavigationController nav) {
        this.nav = nav;
        this.root = buildView();
        loadComplaints();
    }

    public Parent getRoot() {
        return root;
    }

    private BorderPane buildView() {
        BorderPane pane = new BorderPane();
        pane.getStyleClass().add("blue-bg");
        pane.setTop(LayoutHelper.createCitizenHeader(nav, "track", nav::showComplaintsLog));
        pane.setBottom(LayoutHelper.createFooter());

        VBox container = new VBox(18);
        container.setMaxWidth(920);
        container.setPadding(new Insets(26, 24, 32, 24));

        Label heading = new Label("My Complaints Log");
        heading.getStyleClass().add("heading-xl");
        Label sub = new Label("Track, review, and follow up on all your active and past resolved civic complaints");
        sub.getStyleClass().add("text-body");

        VBox mainCard = new VBox(16);
        mainCard.getStyleClass().add("card");

        allTab = new Button("✓ All Complaints (0)");
        activeTab = new Button("🟠 Active / In Progress (0)");
        resolvedTab = new Button("🟢 Resolved (0)");
        allTab.setOnAction(e -> { activeFilter = "All"; renderList(); });
        activeTab.setOnAction(e -> { activeFilter = "In Progress"; renderList(); });
        resolvedTab.setOnAction(e -> { activeFilter = "Resolved"; renderList(); });

        HBox tabs = new HBox(10, allTab, activeTab, resolvedTab);

        listBox = new VBox(14);

        HBox ctaBar = new HBox(14);
        ctaBar.setAlignment(Pos.CENTER_LEFT);
        ctaBar.setPadding(new Insets(16));
        ctaBar.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");
        Label ctaIcon = new Label("📢");
        ctaIcon.setStyle("-fx-font-size: 20px; -fx-background-color: #1a365d; -fx-padding: 8 11; -fx-background-radius: 8;");
        VBox ctaTxt = new VBox(2);
        Label ctaT = new Label("Have a new civic grievance to report?");
        ctaT.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
        Label ctaD = new Label("Submit photos, geo-location, and get automated SLA tracking.");
        ctaD.getStyleClass().add("text-body");
        ctaTxt.getChildren().addAll(ctaT, ctaD);
        HBox.setHgrow(ctaTxt, Priority.ALWAYS);
        Button fileBtn = new Button("+ File New Grievance");
        fileBtn.getStyleClass().add("btn-navy");
        fileBtn.setOnAction(e -> nav.startNewComplaintWizard());
        ctaBar.getChildren().addAll(ctaIcon, ctaTxt, fileBtn);

        mainCard.getChildren().addAll(tabs, listBox, ctaBar);
        container.getChildren().addAll(new VBox(4, heading, sub), mainCard);

        StackPane wrap = new StackPane(container);
        wrap.setAlignment(Pos.TOP_CENTER);
        ScrollPane scroll = new ScrollPane(wrap);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #f0f3ff; -fx-background-color: #f0f3ff;");
        pane.setCenter(scroll);
        return pane;
    }

    private void loadComplaints() {
        User u = SessionManager.getInstance().getCurrentUser();
        String uid = u != null ? u.getId() : null;
        nav.runAsync(() -> nav.getComplaintService().getComplaints(null, null, null, null, uid),
                list -> {
                    this.cachedMyComplaints = list;
                    renderList();
                }, null);
    }

    private void renderList() {
        long resolvedCount = cachedMyComplaints.stream().filter(Complaint::isResolved).count();
        long activeCount = cachedMyComplaints.size() - resolvedCount;

        allTab.setText("✓ All Complaints (" + cachedMyComplaints.size() + ")");
        activeTab.setText("🟠 Active / In Progress (" + activeCount + ")");
        resolvedTab.setText("🟢 Resolved (" + resolvedCount + ")");

        allTab.getStyleClass().setAll("All".equals(activeFilter) ? "chip-btn-active" : "chip-btn");
        activeTab.getStyleClass().setAll("In Progress".equals(activeFilter) ? "chip-btn-active" : "chip-btn");
        resolvedTab.getStyleClass().setAll("Resolved".equals(activeFilter) ? "chip-btn-active" : "chip-btn");

        List<Complaint> filtered = cachedMyComplaints.stream().filter(c -> {
            if ("All".equals(activeFilter)) return true;
            if ("In Progress".equals(activeFilter)) return !c.isResolved();
            return c.isResolved();
        }).toList();

        listBox.getChildren().clear();
        if (filtered.isEmpty()) {
            Label empty = new Label("No complaints match the selected filters.");
            empty.getStyleClass().add("text-muted");
            listBox.getChildren().add(empty);
            return;
        }

        for (Complaint c : filtered) {
            listBox.getChildren().add(buildComplaintCard(c));
        }
    }

    private VBox buildComplaintCard(Complaint c) {
        boolean resolved = c.isResolved();
        int step = c.getEffectiveStep();

        VBox card = new VBox(12);
        card.setPadding(new Insets(16));
        card.setStyle("-fx-background-color: #ffffff; -fx-border-color: "
                + (step == 3 ? "#fe8439" : "#dee8ff")
                + "; -fx-border-width: " + (step == 3 ? "1.5" : "1")
                + "; -fx-border-radius: 10; -fx-background-radius: 10;");

        String deptName = c.getDepartment() != null ? c.getDepartment().getName() : c.getComplaintType();
        Label idLbl = new Label("#" + c.getId());
        idLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #002045;");
        Label dateLbl = new Label("🗓 Filed " + AppUtils.formatDisplayDate(c.getCreatedAt()));
        dateLbl.getStyleClass().add("text-muted");
        Label catBadge = new Label(deptName);
        catBadge.getStyleClass().add("pill-info");

        Label titleLbl = new Label(c.getDescription());
        titleLbl.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #002045;");
        titleLbl.setWrapText(true);
        Label locLbl = new Label("📍 " + c.getAddress());
        locLbl.getStyleClass().add("text-body");

        VBox topLeft = new VBox(4, new HBox(10, idLbl, dateLbl, catBadge), titleLbl, locLbl);
        HBox.setHgrow(topLeft, Priority.ALWAYS);

        Label statusPill = LayoutHelper.createStatusPill(c.getStatus());
        HBox topRow = new HBox(12, topLeft, statusPill);
        topRow.setAlignment(Pos.TOP_LEFT);

        String progressSummary = buildProgressSummary(c, step, deptName);
        HBox progBox = new HBox(12);
        progBox.setAlignment(Pos.CENTER_LEFT);
        progBox.setPadding(new Insets(10, 14, 10, 14));
        progBox.setStyle("-fx-background-color: #f0f3ff; -fx-border-radius: 8; -fx-background-radius: 8;");

        String icon = resolved ? "✓" : step == 3 ? "🛠" : step == 2 ? "🚛" : "📋";
        String badgeColor = resolved ? "#61b15f" : step == 3 ? "#fe8439" : "#1a365d";
        Label pIcon = new Label(icon);
        pIcon.setMinSize(32, 32);
        pIcon.setMaxSize(32, 32);
        pIcon.setAlignment(Pos.CENTER);
        pIcon.setStyle("-fx-background-color: " + badgeColor + "; -fx-text-fill: white; -fx-background-radius: 16; -fx-font-weight: bold;");

        Label pStage = new Label(resolved ? "REDRESSAL SUMMARY" : "RESOLUTION PROGRESS: STEP " + step + " OF 4");
        pStage.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + badgeColor + ";");
        Label pMsg = new Label(progressSummary);
        pMsg.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #111c2d;");
        pMsg.setWrapText(true);
        VBox pCol = new VBox(2, pStage, pMsg);
        HBox.setHgrow(pCol, Priority.ALWAYS);

        String slaLabel = resolved ? "Resolved & Closed" : "SLA Target: " + c.getPriority().getSlaHours() + " hrs";
        Label targetLbl = new Label(slaLabel);
        targetLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #43474e;");
        progBox.getChildren().addAll(pIcon, pCol, targetLbl);

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_LEFT);
        if (resolved) {
            if (c.getFeedback() != null) {
                Label rated = new Label(c.getFeedback().getStarString() + " Rated " + c.getFeedback().getRating() + "/5 Stars");
                rated.setStyle("-fx-font-weight: bold; -fx-text-fill: #d97706;");
                actions.getChildren().add(rated);
            } else {
                Button rateBtn = new Button("★ Rate Resolution");
                rateBtn.getStyleClass().add("btn-amber");
                rateBtn.setOnAction(e -> openTimelineModal(c.getId()));
                actions.getChildren().add(rateBtn);
            }
        }

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button timelineBtn = new Button("🕒 View Timeline");
        timelineBtn.getStyleClass().add("btn-outline");
        timelineBtn.setOnAction(e -> openTimelineModal(c.getId()));

        Button delBtn = new Button("🗑 Delete");
        delBtn.getStyleClass().add("btn-danger");
        delBtn.setOnAction(e -> confirmDelete(c));

        actions.getChildren().addAll(sp, timelineBtn, delBtn);

        card.getChildren().addAll(topRow, progBox, actions);
        return card;
    }

    private String buildProgressSummary(Complaint c, int step, String deptName) {
        if (c.getTimeline() != null && !c.getTimeline().isEmpty()) {
            for (int i = c.getTimeline().size() - 1; i >= 0; i--) {
                var ev = c.getTimeline().get(i);
                if (ev.getStep() <= step && ev.getComment() != null && !ev.getComment().isBlank()) {
                    return ev.getComment();
                }
            }
        }
        if (c.isResolved()) {
            return "Work completed and verified on site. Verified via municipal site inspection.";
        }
        String workerName = c.getAssignedWorker() != null ? c.getAssignedWorker().getName() : "Field Crew";
        if (step == 3) {
            return "On-site crew deployed • " + workerName + " on site.";
        }
        if (step == 2) {
            return "Assigned to " + workerName + " • Site inspection scheduled.";
        }
        return "Complaint received by " + deptName + ". Awaiting crew assignment.";
    }

    private void openTimelineModal(String complaintId) {
        new ComplaintTimelineDialog(nav.getPrimaryStage(), nav, complaintId, this::loadComplaints).showAndWait();
    }

    private void confirmDelete(Complaint c) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(nav.getPrimaryStage());
        confirm.setTitle("Delete Complaint");
        confirm.setHeaderText("Delete complaint #" + c.getId() + "?");
        confirm.setContentText("This action cannot be undone.");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) {
                nav.runAsync(() -> {
                    try {
                        return nav.getComplaintService().deleteComplaint(c.getId());
                    } catch (Exception ex) {
                        throw new RuntimeException(ex.getMessage(), ex);
                    }
                }, ok -> loadComplaints(), null);
            }
        });
    }

    /**
     * 4-step complaint history modal showing full details, assigned staff details,
     * evidence gallery, citizen feedback widget, and progress audit trail.
     */
    public static class ComplaintTimelineDialog extends Stage {

        public ComplaintTimelineDialog(Stage owner, NavigationController nav,
                                       String complaintId, Runnable onChanged) {
            initOwner(owner);
            initModality(Modality.APPLICATION_MODAL);
            setTitle("Complaint Timeline — #" + complaintId);

            VBox content = new VBox(16);
            content.setPadding(new Insets(24));
            content.setStyle("-fx-background-color: #ffffff;");
            content.getChildren().add(new Label("Loading complaint timeline..."));

            ScrollPane scroll = new ScrollPane(content);
            scroll.setFitToWidth(true);
            scroll.setPrefSize(760, 680);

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
            }, (Complaint c) -> renderComplaint(content, nav, c, onChanged), err ->
                    content.getChildren().setAll(new Label("Could not load complaint details.")));
        }

        private void renderComplaint(VBox content, NavigationController nav, Complaint c, Runnable onChanged) {
            content.getChildren().clear();

            Label eyebrow = new Label("CITIZEN COMPLAINT HISTORY");
            eyebrow.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
            Label h2 = new Label("Complaint Timeline");
            h2.getStyleClass().add("heading-xl");
            Label idLbl = new Label("#" + c.getId());
            idLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");

            String deptName = c.getDepartment() != null ? c.getDepartment().getName() : c.getComplaintType();
            HBox statusRow = new HBox(10, LayoutHelper.createStatusPill(c.getStatus()), new Label(deptName));
            ((Label) statusRow.getChildren().get(1)).getStyleClass().add("pill-info");

            VBox details = new VBox(8);
            details.setPadding(new Insets(14));
            details.setStyle("-fx-background-color: #f9f9ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");
            Label dHdr = new Label("Complaint Details");
            dHdr.getStyleClass().add("heading-md");

            details.getChildren().addAll(
                    dHdr,
                    detailRow("Description", c.getDescription()),
                    detailRow("Location", c.getAddress()),
                    detailRow("Date Filed", AppUtils.formatDisplayDate(c.getCreatedAt())),
                    detailRow("Priority", c.getPriority().getLabel()),
                    detailRow("Assigned Officer", c.getAssignedWorker() != null
                            ? c.getAssignedWorker().getName() : "Pending Crew Assignment")
            );

            VBox staffBox = new VBox(6);
            staffBox.setPadding(new Insets(12));
            staffBox.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");
            Label staffHdr = new Label("ASSIGNED STAFF MEMBER DETAILS");
            staffHdr.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
            staffBox.getChildren().add(staffHdr);

            CivicModels.FieldWorker fw = c.getAssignedWorker();
            if (fw != null) {
                GridPane sg = new GridPane();
                sg.setHgap(18);
                sg.setVgap(8);
                sg.add(staffCell("Staff Name", fw.getName()), 0, 0);
                sg.add(staffCell("Role / Designation", fw.getRole()), 1, 0);
                sg.add(staffCell("Department", fw.getDepartment() != null ? fw.getDepartment().getName() : deptName), 0, 1);
                sg.add(staffCell("Contact Number", fw.getPhone() != null ? "📞 " + fw.getPhone() : "Not available"), 1, 1);
                staffBox.getChildren().add(sg);
            } else {
                Label noStaff = new Label("No staff member has been assigned yet. Staff name, designation, and contact number will appear here once dispatched.");
                noStaff.getStyleClass().add("text-muted");
                noStaff.setWrapText(true);
                staffBox.getChildren().add(noStaff);
            }

            AttachmentGalleryPane gallery = new AttachmentGalleryPane(c.getAttachments(), nav.getComplaintService());
            content.getChildren().addAll(eyebrow, h2, idLbl, statusRow, details, staffBox, gallery);

            if (c.isResolved()) {
                FeedbackPane fbPane = new FeedbackPane(nav, c.getId(), c.getFeedback(), saved -> {
                    if (onChanged != null) onChanged.run();
                });
                content.getChildren().add(fbPane);
            }

            Label histHdr = new Label("Progress History");
            histHdr.getStyleClass().add("heading-md");
            VBox timelineBox = new VBox(10);
            int effectiveStep = c.getEffectiveStep();
            boolean resolved = c.isResolved();
            List<Complaint.TimelineEvent> events = c.getTimeline();

            String[] stepTitles = {
                    "Complaint Registered",
                    "Department Assigned",
                    "Work in Progress",
                    "Resolution & Verification"
            };

            for (int i = 0; i < 4; i++) {
                final int stepNum = i + 1;
                Complaint.TimelineEvent matched = events.stream()
                        .filter(ev -> ev.getStep() == stepNum)
                        .reduce((first, second) -> second)
                        .orElse(null);

                boolean completed = resolved || stepNum < effectiveStep;
                boolean current = !resolved && stepNum == effectiveStep;

                String markerBg = completed ? "#61b15f" : (current ? "#002045" : "#dee8ff");
                String markerFg = (completed || current) ? "#ffffff" : "#43474e";
                Label marker = new Label(completed ? "✓" : String.valueOf(stepNum));
                marker.setMinSize(28, 28);
                marker.setMaxSize(28, 28);
                marker.setAlignment(Pos.CENTER);
                marker.setStyle("-fx-background-color: " + markerBg + "; -fx-text-fill: " + markerFg
                        + "; -fx-background-radius: 14; -fx-font-weight: bold;");

                String evDate = matched != null
                        ? AppUtils.formatDisplayDate(matched.getCreatedAt())
                        : (completed || current ? AppUtils.formatDisplayDate(c.getCreatedAt()) : "Pending");
                String evDesc = matched != null
                        ? matched.getDescription()
                        : defaultStepDesc(stepNum, deptName, completed || current);

                HBox evTop = new HBox(8, new Label(stepTitles[i]), new Region(), new Label(evDate));
                ((Label) evTop.getChildren().get(0)).setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
                ((Label) evTop.getChildren().get(2)).getStyleClass().add("text-muted");
                HBox.setHgrow(evTop.getChildren().get(1), Priority.ALWAYS);

                VBox evBody = new VBox(4, evTop, new Label(evDesc));
                ((Label) evBody.getChildren().get(1)).setWrapText(true);
                ((Label) evBody.getChildren().get(1)).getStyleClass().add("text-body");
                HBox.setHgrow(evBody, Priority.ALWAYS);

                if (matched != null && matched.getComment() != null && !matched.getComment().isBlank()) {
                    VBox commentBox = new VBox(2);
                    commentBox.setPadding(new Insets(8, 10, 8, 10));
                    commentBox.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 6; -fx-background-radius: 6;");
                    Label authorLbl = new Label("💬 Staff Update"
                            + (matched.getAuthor() != null ? " • " + matched.getAuthor() : ""));
                    authorLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #002045;");
                    Label cText = new Label(matched.getComment());
                    cText.setWrapText(true);
                    cText.setStyle("-fx-font-size: 12px;");
                    commentBox.getChildren().addAll(authorLbl, cText);
                    evBody.getChildren().add(commentBox);
                }

                HBox row = new HBox(12, marker, evBody);
                row.setAlignment(Pos.TOP_LEFT);
                timelineBox.getChildren().add(row);
            }

            Button closeBtn = new Button("Close Timeline");
            closeBtn.getStyleClass().add("btn-navy");
            closeBtn.setOnAction(e -> close());
            HBox foot = new HBox(closeBtn);
            foot.setAlignment(Pos.CENTER_RIGHT);

            Label auditNote = new Label("✓ Verified 4-step municipal resolution audit trail recorded in NagrikConnect Core.");
            auditNote.getStyleClass().add("text-muted");

            content.getChildren().addAll(histHdr, timelineBox, auditNote, foot);
        }

        private static String defaultStepDesc(int step, String dept, boolean active) {
            return switch (step) {
                case 1 -> "Grievance registered under " + dept + ".";
                case 2 -> active ? "Forwarded to " + dept + "." : "Awaiting crew assignment by department administrator.";
                case 3 -> active ? "On-site field team deployed for inspection and repair." : "Field team deployment scheduled following department dispatch.";
                default -> active ? "Grievance remediation completed and verified on site." : "Completion and verification will be recorded after physical work is executed.";
            };
        }

        private static HBox detailRow(String label, String value) {
            Label l = new Label(label + ":");
            l.setMinWidth(130);
            l.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: #43474e;");
            Label v = new Label(value != null ? value : "—");
            v.setWrapText(true);
            v.setStyle("-fx-font-size: 12px; -fx-text-fill: #111c2d;");
            return new HBox(8, l, v);
        }

        private static VBox staffCell(String label, String value) {
            Label l = new Label(label);
            l.setStyle("-fx-font-size: 11px; -fx-text-fill: #74777f;");
            Label v = new Label(value != null ? value : "—");
            v.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #002045;");
            return new VBox(2, l, v);
        }
    }

    /**
     * Displays complaint image, video, and audio attachments with thumbnail preview and playback/open support.
     */
    public static class AttachmentGalleryPane extends VBox {

        public AttachmentGalleryPane(List<Complaint.Attachment> attachments, ComplaintService complaintService) {
            setSpacing(8);
            setPadding(new Insets(12));
            setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");

            int count = attachments != null ? attachments.size() : 0;
            Label header = new Label("ATTACHED EVIDENCE (" + count + ")");
            header.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
            getChildren().add(header);

            if (count == 0) {
                Label empty = new Label("No photo, video, or audio evidence attached to this grievance.");
                empty.getStyleClass().add("text-muted");
                getChildren().add(empty);
                return;
            }

            FlowPane grid = new FlowPane(10, 10);
            AudioRecorderUtil audioPlayer = new AudioRecorderUtil();

            for (Complaint.Attachment att : attachments) {
                VBox card = new VBox(6);
                card.setPrefWidth(165);
                card.setPadding(new Insets(8));
                card.setStyle("-fx-background-color: #ffffff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8;");

                Path localPath = complaintService.resolveAttachmentFile(att);

                if (att.isImage() && localPath != null && Files.exists(localPath)) {
                    Image img = new Image(localPath.toUri().toString(), 148, 105, true, true);
                    ImageView iv = new ImageView(img);
                    iv.setFitWidth(148);
                    iv.setFitHeight(105);
                    iv.setPreserveRatio(true);
                    iv.setStyle("-fx-cursor: hand;");
                    iv.setOnMouseClicked(e -> openFullImage(localPath, att.getOriginalName()));
                    StackPane imgWrap = new StackPane(iv);
                    imgWrap.setPrefHeight(105);
                    imgWrap.setStyle("-fx-background-color: #f0f3ff; -fx-background-radius: 6;");
                    card.getChildren().add(imgWrap);
                } else if (att.isAudio()) {
                    Label badge = new Label("🎙 Voice Note");
                    badge.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
                    Button playBtn = new Button("▶ Play Audio");
                    playBtn.getStyleClass().add("btn-outline");
                    playBtn.setOnAction(e -> {
                        if (localPath != null && att.getFilename().endsWith(".wav")) {
                            try {
                                audioPlayer.playWav(localPath.toFile(), null);
                            } catch (Exception ex) {
                                openExternally(localPath);
                            }
                        } else if (localPath != null) {
                            openExternally(localPath);
                        }
                    });
                    card.getChildren().addAll(badge, playBtn);
                } else {
                    Label badge = new Label(att.isVideo() ? "🎥 Video Evidence" : "📄 Document");
                    badge.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
                    Button openBtn = new Button("Open File");
                    openBtn.getStyleClass().add("btn-outline");
                    openBtn.setOnAction(e -> {
                        if (localPath != null) openExternally(localPath);
                    });
                    card.getChildren().addAll(badge, openBtn);
                }

                Label nameLbl = new Label(att.getOriginalName());
                nameLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #002045;");
                nameLbl.setMaxWidth(145);
                Label sizeLbl = new Label(att.getFormattedSize());
                sizeLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #74777f;");
                HBox meta = new HBox(6, nameLbl, sizeLbl);
                meta.setAlignment(Pos.CENTER_LEFT);
                card.getChildren().add(meta);

                grid.getChildren().add(card);
            }

            getChildren().add(grid);
        }

        private void openFullImage(Path imagePath, String title) {
            Stage preview = new Stage();
            preview.setTitle(title);
            ImageView iv = new ImageView(new Image(imagePath.toUri().toString(), 900, 680, true, true));
            StackPane sp = new StackPane(iv);
            sp.setPadding(new Insets(12));
            sp.setStyle("-fx-background-color: #111c2d;");
            preview.setScene(new Scene(sp));
            preview.show();
        }

        private void openExternally(Path path) {
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(path.toFile());
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Interactive 1-5 star post-resolution citizen rating and review widget.
     */
    public static class FeedbackPane extends VBox {

        private final NavigationController nav;
        private final String complaintId;
        private final Consumer<Complaint.Feedback> onSubmitted;

        private Complaint.Feedback currentFeedback;
        private boolean editing;
        private int selectedRating;
        private boolean satisfied;

        public FeedbackPane(NavigationController nav, String complaintId,
                            Complaint.Feedback existingFeedback, Consumer<Complaint.Feedback> onSubmitted) {
            this.nav = nav;
            this.complaintId = complaintId;
            this.currentFeedback = existingFeedback;
            this.onSubmitted = onSubmitted;
            this.editing = (existingFeedback == null);
            this.selectedRating = existingFeedback != null ? existingFeedback.getRating() : 0;
            this.satisfied = existingFeedback == null || existingFeedback.isResolvedSatisfied();
            render();
        }

        private void render() {
            getChildren().clear();
            setSpacing(10);
            setPadding(new Insets(14));

            if (currentFeedback != null && !editing) {
                setStyle("-fx-background-color: #f1f8f1; -fx-border-color: #81c784; -fx-border-radius: 10; -fx-background-radius: 10;");

                Label hdr = new Label("CITIZEN RESOLUTION RATING");
                hdr.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #2e7d32;");

                Label stars = new Label(currentFeedback.getStarString());
                stars.setStyle("-fx-font-size: 18px; -fx-text-fill: #d97706;");

                Label score = new Label(currentFeedback.getRating() + "/5 (" + currentFeedback.getRatingLabel() + ")");
                score.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");

                Label satLbl = new Label("• " + (currentFeedback.isResolvedSatisfied()
                        ? "Satisfied with resolution" : "Needs follow-up"));
                satLbl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: "
                        + (currentFeedback.isResolvedSatisfied() ? "#2e7d32" : "#ba1a1a") + ";");

                Button editBtn = new Button("✎ Update Rating");
                editBtn.getStyleClass().add("btn-outline");
                editBtn.setOnAction(e -> {
                    editing = true;
                    render();
                });

                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                HBox topRow = new HBox(8, new VBox(4, hdr, new HBox(8, stars, score, satLbl)), spacer, editBtn);
                topRow.setAlignment(Pos.CENTER_LEFT);
                getChildren().add(topRow);

                if (currentFeedback.getComment() != null && !currentFeedback.getComment().isBlank()) {
                    Label quote = new Label("“" + currentFeedback.getComment() + "”");
                    quote.setWrapText(true);
                    quote.setStyle("-fx-background-color: #ffffff; -fx-border-color: #dee8ff; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 8 10; -fx-font-size: 12px;");
                    getChildren().add(quote);
                }
                return;
            }

            setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");

            Label hdr = new Label("RATE THIS RESOLUTION");
            hdr.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");

            Label ratingReadout = new Label();
            ratingReadout.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #002045;");

            HBox starRow = new HBox(6);
            List<Button> starButtons = new ArrayList<>();
            Runnable refreshStars = () -> {
                for (int i = 0; i < 5; i++) {
                    boolean active = (i + 1) <= selectedRating;
                    Button b = starButtons.get(i);
                    b.setStyle("-fx-font-size: 20px; -fx-padding: 4 10; -fx-background-radius: 6; -fx-cursor: hand; "
                            + (active
                            ? "-fx-background-color: #fef3c7; -fx-text-fill: #d97706; -fx-border-color: #fcd34d; -fx-border-radius: 6;"
                            : "-fx-background-color: #ffffff; -fx-text-fill: #cbd5e1; -fx-border-color: #dee8ff; -fx-border-radius: 6;"));
                }
                if (selectedRating > 0) {
                    Complaint.Feedback tmp = new Complaint.Feedback();
                    tmp.setRating(selectedRating);
                    ratingReadout.setText(selectedRating + "/5 — " + tmp.getRatingLabel());
                } else {
                    ratingReadout.setText("");
                }
            };

            for (int star = 1; star <= 5; star++) {
                final int val = star;
                Button sb = new Button("★");
                sb.setOnAction(e -> {
                    selectedRating = val;
                    refreshStars.run();
                });
                starButtons.add(sb);
                starRow.getChildren().add(sb);
            }
            refreshStars.run();

            Button yesBtn = new Button("✓ Yes, Resolved");
            Button noBtn = new Button("✕ Not Satisfied");
            Runnable refreshSat = () -> {
                yesBtn.setStyle(satisfied
                        ? "-fx-background-color: #dcfce7; -fx-text-fill: #166534; -fx-border-color: #86efac; -fx-border-radius: 999; -fx-background-radius: 999; -fx-font-weight: bold; -fx-font-size: 12px; -fx-padding: 4 12;"
                        : "-fx-background-color: #ffffff; -fx-text-fill: #43474e; -fx-border-color: #dee8ff; -fx-border-radius: 999; -fx-background-radius: 999; -fx-font-size: 12px; -fx-padding: 4 12;");
                noBtn.setStyle(!satisfied
                        ? "-fx-background-color: #ffdad6; -fx-text-fill: #ba1a1a; -fx-border-color: #fca5a5; -fx-border-radius: 999; -fx-background-radius: 999; -fx-font-weight: bold; -fx-font-size: 12px; -fx-padding: 4 12;"
                        : "-fx-background-color: #ffffff; -fx-text-fill: #43474e; -fx-border-color: #dee8ff; -fx-border-radius: 999; -fx-background-radius: 999; -fx-font-size: 12px; -fx-padding: 4 12;");
            };
            yesBtn.setOnAction(e -> { satisfied = true; refreshSat.run(); });
            noBtn.setOnAction(e -> { satisfied = false; refreshSat.run(); });
            refreshSat.run();

            HBox satRow = new HBox(8, new Label("Issue resolved satisfactorily?"), yesBtn, noBtn);
            satRow.setAlignment(Pos.CENTER_LEFT);

            TextArea commentArea = new TextArea(currentFeedback != null && currentFeedback.getComment() != null
                    ? currentFeedback.getComment() : "");
            commentArea.setPromptText("Share optional feedback on work quality or response speed...");
            commentArea.setPrefRowCount(2);
            commentArea.setWrapText(true);

            Label errLbl = new Label();
            errLbl.getStyleClass().add("error-banner");
            errLbl.setVisible(false);
            errLbl.setManaged(false);

            Button submitBtn = new Button(currentFeedback != null ? "Update Feedback" : "Submit Feedback");
            submitBtn.getStyleClass().add("btn-navy");
            submitBtn.setOnAction(e -> {
                errLbl.setVisible(false);
                errLbl.setManaged(false);
                if (selectedRating < 1 || selectedRating > 5) {
                    errLbl.setText("⚠  Please select a rating from 1 to 5 stars.");
                    errLbl.setVisible(true);
                    errLbl.setManaged(true);
                    return;
                }
                submitBtn.setDisable(true);
                User actor = SessionManager.getInstance().getCurrentUser();
                nav.runAsync(() -> {
                    try {
                        return nav.getComplaintService().submitFeedback(
                                complaintId, selectedRating, commentArea.getText(), satisfied, actor);
                    } catch (NagrikException ex) {
                        throw new RuntimeException(ex.getMessage(), ex);
                    }
                }, saved -> {
                    submitBtn.setDisable(false);
                    currentFeedback = saved;
                    editing = false;
                    render();
                    if (onSubmitted != null) onSubmitted.accept(saved);
                }, err -> {
                    submitBtn.setDisable(false);
                    String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                    errLbl.setText("⚠  " + msg);
                    errLbl.setVisible(true);
                    errLbl.setManaged(true);
                });
            });

            HBox actions = new HBox(8);
            actions.setAlignment(Pos.CENTER_RIGHT);
            if (currentFeedback != null) {
                Button cancelBtn = new Button("Cancel");
                cancelBtn.getStyleClass().add("btn-secondary");
                cancelBtn.setOnAction(e -> {
                    editing = false;
                    render();
                });
                actions.getChildren().add(cancelBtn);
            }
            actions.getChildren().add(submitBtn);

            HBox topHdr = new HBox(8, hdr, new Region(), ratingReadout);
            HBox.setHgrow(topHdr.getChildren().get(1), Priority.ALWAYS);

            getChildren().addAll(topHdr, starRow, satRow, commentArea, errLbl, actions);
        }
    }
}
