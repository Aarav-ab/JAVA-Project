package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.exception.NagrikException;
import com.nagrikconnect.model.CivicModels.Announcement;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.List;

/**
 * Admin Citizen Hub Schedule & Advisories manager:
 * Manage Schedule Entries (Add, Edit, Toggle Visible/Hidden, Delete) + Live Citizen Hub Preview.
 */
public class AdminScheduleView {

    private final NavigationController nav;
    private final BorderPane root;

    private List<Announcement> items = List.of();
    private VBox entriesListBox;
    private VBox previewListBox;
    private Label countHeader;
    private Label liveCountLabel;
    private Label successBanner;

    public AdminScheduleView(NavigationController nav) {
        this.nav = nav;
        this.root = LayoutHelper.createAdminShell(nav, "schedule", buildBody());
        loadAnnouncements();
    }

    public Parent getRoot() {
        return root;
    }

    private VBox buildBody() {
        VBox body = new VBox(18);
        body.setPadding(new Insets(24, 28, 32, 28));

        Label heading = new Label("Citizen Hub — Today's Schedule & Advisories");
        heading.getStyleClass().add("heading-xl");
        Label sub = new Label("Create, edit, or toggle daily civic advisories, utility maintenance timings, and collection schedules displayed on Citizen Hub");
        sub.getStyleClass().add("text-body");
        sub.setWrapText(true);

        Button addBtn = new Button("+ Add Schedule Item");
        addBtn.getStyleClass().add("btn-navy");
        addBtn.setOnAction(e -> openScheduleModal(null));

        HBox hdr = new HBox(16, new VBox(4, heading, sub), new Region(), addBtn);
        HBox.setHgrow(hdr.getChildren().get(1), Priority.ALWAYS);
        hdr.setAlignment(Pos.CENTER_LEFT);

        successBanner = new Label();
        successBanner.getStyleClass().add("success-banner");
        successBanner.setMaxWidth(Double.MAX_VALUE);
        successBanner.setVisible(false);
        successBanner.setManaged(false);

        // Left: Manage Entries
        VBox manageCard = new VBox(12);
        manageCard.getStyleClass().add("card");
        HBox.setHgrow(manageCard, Priority.ALWAYS);
        manageCard.setMaxWidth(Double.MAX_VALUE);

        countHeader = new Label("Manage Schedule Entries (0)");
        countHeader.getStyleClass().add("heading-md");
        liveCountLabel = new Label("0 Live on Citizen Hub");
        liveCountLabel.getStyleClass().add("text-muted");
        HBox mTop = new HBox(8, countHeader, new Region(), liveCountLabel);
        HBox.setHgrow(mTop.getChildren().get(1), Priority.ALWAYS);

        entriesListBox = new VBox(10);
        manageCard.getChildren().addAll(mTop, entriesListBox);

        // Right: Live Preview
        VBox previewCard = new VBox(12);
        previewCard.getStyleClass().add("card");
        HBox.setHgrow(previewCard, Priority.ALWAYS);
        previewCard.setMaxWidth(Double.MAX_VALUE);

        Label pTitle = new Label("Live Citizen Hub Preview");
        pTitle.getStyleClass().add("heading-md");
        Label pSub = new Label("This is how \"Today's Schedule\" currently appears to citizens on Citizen Hub.");
        pSub.getStyleClass().add("text-muted");
        pSub.setWrapText(true);
        previewListBox = new VBox(10);
        previewCard.getChildren().addAll(pTitle, pSub, previewListBox);

        HBox twoCol = new HBox(18, manageCard, previewCard);
        body.getChildren().addAll(hdr, successBanner, twoCol);
        return body;
    }

    private void loadAnnouncements() {
        nav.runAsync(() -> nav.getCivicAdminService().getAnnouncements(true),
                list -> {
                    this.items = list;
                    renderAll();
                }, null);
    }

    private void renderAll() {
        List<Announcement> activeItems = items.stream().filter(Announcement::isActive).toList();
        countHeader.setText("Manage Schedule Entries (" + items.size() + ")");
        liveCountLabel.setText(activeItems.size() + " Live on Citizen Hub");

        entriesListBox.getChildren().clear();
        if (items.isEmpty()) {
            entriesListBox.getChildren().add(new Label("No schedule items configured yet."));
        } else {
            for (Announcement item : items) {
                entriesListBox.getChildren().add(buildManageCard(item));
            }
        }

        previewListBox.getChildren().clear();
        if (activeItems.isEmpty()) {
            previewListBox.getChildren().add(new Label("No active schedule items visible to citizens."));
        } else {
            for (Announcement item : activeItems) {
                HBox row = new HBox(10);
                row.setPadding(new Insets(10));
                row.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8;");
                Label ico = new Label(item.getResolvedIcon());
                ico.setStyle("-fx-font-size: 18px;");
                VBox txt = new VBox(2);
                Label t = new Label(item.getTitle());
                t.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #002045;");
                t.setWrapText(true);
                Label c = new Label(item.getContent());
                c.getStyleClass().add("text-body");
                c.setWrapText(true);
                txt.getChildren().addAll(t, c);
                row.getChildren().addAll(ico, txt);
                previewListBox.getChildren().add(row);
            }
        }
    }

    private VBox buildManageCard(Announcement item) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: " + (item.isActive() ? "#ffffff" : "#f8fafc")
                + "; -fx-border-color: #dee8ff; -fx-border-radius: 10; -fx-background-radius: 10;");

        Label ico = new Label(item.getResolvedIcon());
        ico.setStyle("-fx-font-size: 18px;");
        Label title = new Label(item.getTitle());
        title.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
        title.setWrapText(true);

        Label catBadge = new Label(item.getCategory());
        catBadge.getStyleClass().add("pill-info");
        Label visBadge = new Label(item.isActive() ? "Visible" : "Hidden");
        visBadge.getStyleClass().add(item.isActive() ? "pill-resolved" : "pill-pending");

        HBox top = new HBox(8, ico, title, catBadge, visBadge);
        top.setAlignment(Pos.CENTER_LEFT);

        Label content = new Label(item.getContent());
        content.getStyleClass().add("text-body");
        content.setWrapText(true);

        Button editBtn = new Button("✏ Edit");
        editBtn.getStyleClass().add("btn-secondary");
        editBtn.setOnAction(e -> openScheduleModal(item));

        Button toggleBtn = new Button(item.isActive() ? "Hide" : "Show");
        toggleBtn.getStyleClass().add("btn-outline");
        toggleBtn.setOnAction(e -> nav.runAsync(() -> {
            try {
                return nav.getCivicAdminService().updateAnnouncement(
                        item.getId(), null, null, null, null, !item.isActive());
            } catch (NagrikException ex) {
                throw new RuntimeException(ex.getMessage(), ex);
            }
        }, updated -> {
            showSuccess(updated.isActive()
                    ? "✓ Schedule item is now visible on Citizen Hub."
                    : "Schedule item hidden from Citizen Hub.");
            loadAnnouncements();
        }, null));

        Button delBtn = new Button("🗑 Delete");
        delBtn.getStyleClass().add("btn-danger");
        delBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "Delete \"" + item.getTitle() + "\" from Today's Schedule?");
            confirm.initOwner(nav.getPrimaryStage());
            confirm.showAndWait().ifPresent(btn -> {
                if (btn == ButtonType.OK) {
                    nav.runAsync(() -> {
                        try {
                            nav.getCivicAdminService().deleteAnnouncement(item.getId());
                            return true;
                        } catch (NagrikException ex) {
                            throw new RuntimeException(ex.getMessage(), ex);
                        }
                    }, ok -> {
                        showSuccess("✓ Schedule item deleted.");
                        loadAnnouncements();
                    }, null);
                }
            });
        });

        HBox actions = new HBox(8, editBtn, toggleBtn, delBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        box.getChildren().addAll(top, content, new Separator(), actions);
        return box;
    }

    private void openScheduleModal(Announcement existing) {
        boolean isEdit = existing != null;
        Stage modal = new Stage();
        modal.initOwner(nav.getPrimaryStage());
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle(isEdit ? "Edit Schedule Item" : "+ Add Schedule Item");

        VBox box = new VBox(12);
        box.setPadding(new Insets(22));
        box.setPrefWidth(480);
        box.setStyle("-fx-background-color: #ffffff;");

        Label hdr = new Label(isEdit ? "Edit Schedule Item" : "+ Add Schedule Item");
        hdr.getStyleClass().add("heading-lg");

        Label errLbl = new Label();
        errLbl.getStyleClass().add("error-banner");
        errLbl.setVisible(false);
        errLbl.setManaged(false);

        TextField titleField = new TextField(isEdit ? existing.getTitle() : "");
        titleField.setPromptText("e.g. Scheduled Power Maintenance Cut");

        ComboBox<String> catBox = new ComboBox<>();
        catBox.getItems().addAll("Power", "Water", "Waste", "Roads", "Maintenance", "Advisory", "Emergency");
        catBox.setValue(isEdit ? existing.getCategory() : "Advisory");
        catBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> iconBox = new ComboBox<>();
        iconBox.getItems().addAll("⚡ Power", "💧 Water", "🚛 Waste", "🚧 Roads", "🌧️ Drainage", "🔧 Maintenance", "📢 Advisory", "🛡️ Safety");
        iconBox.setMaxWidth(Double.MAX_VALUE);
        iconBox.setValue(isEdit ? iconBox.getItems().stream()
                .filter(s -> s.startsWith(existing.getResolvedIcon()))
                .findFirst().orElse("📢 Advisory") : "📢 Advisory");

        TextArea contentArea = new TextArea(isEdit ? existing.getContent() : "");
        contentArea.setPromptText("e.g. Feeder inspection scheduled 11:00 AM – 01:30 PM today.");
        contentArea.setPrefRowCount(3);
        contentArea.setWrapText(true);

        CheckBox activeChk = new CheckBox("Visible on Citizen Hub");
        activeChk.setSelected(!isEdit || existing.isActive());

        Button cancelBtn = new Button("Cancel");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setOnAction(e -> modal.close());

        Button saveBtn = new Button(isEdit ? "Save Changes" : "Publish to Citizen Hub →");
        saveBtn.getStyleClass().add("btn-navy");
        saveBtn.setOnAction(e -> {
            String selectedIcon = iconBox.getValue().split(" ")[0];
            nav.runAsync(() -> {
                try {
                    if (isEdit) {
                        return nav.getCivicAdminService().updateAnnouncement(
                                existing.getId(), titleField.getText(), contentArea.getText(),
                                catBox.getValue(), selectedIcon, activeChk.isSelected());
                    } else {
                        return nav.getCivicAdminService().createAnnouncement(
                                titleField.getText(), contentArea.getText(),
                                catBox.getValue(), selectedIcon, activeChk.isSelected());
                    }
                } catch (NagrikException ex) {
                    throw new RuntimeException(ex.getMessage(), ex);
                }
            }, saved -> {
                modal.close();
                showSuccess(isEdit
                        ? "✓ Today's Schedule item updated on Citizen Hub."
                        : "✓ New schedule item published to Citizen Hub.");
                loadAnnouncements();
            }, err -> {
                String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                errLbl.setText("⚠  " + msg);
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            });
        });

        HBox row = new HBox(12,
                labeled("Category", catBox),
                labeled("Icon", iconBox));
        HBox.setHgrow(row.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(row.getChildren().get(1), Priority.ALWAYS);

        HBox actions = new HBox(10, cancelBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        box.getChildren().addAll(
                hdr, errLbl,
                labeled("Schedule Title *", titleField),
                row,
                labeled("Description & Timings *", contentArea),
                activeChk,
                actions
        );

        Scene scene = new Scene(box);
        var css = getClass().getResource("/css/styles.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        modal.setScene(scene);
        modal.showAndWait();
    }

    private void showSuccess(String msg) {
        successBanner.setText(msg);
        successBanner.setVisible(true);
        successBanner.setManaged(true);
    }

    private static VBox labeled(String text, Control c) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
        return new VBox(4, l, c);
    }
}
