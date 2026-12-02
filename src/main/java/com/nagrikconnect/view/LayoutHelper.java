package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.model.Complaint.Status;
import com.nagrikconnect.model.User;
import com.nagrikconnect.model.User.AdminUser;
import com.nagrikconnect.service.SessionManager;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * Shared JavaFX layout builders for Citizen Headers, Admin Sidebars/Topbars, Footers, KPI cards, and Status pills.
 */
public final class LayoutHelper {

    private LayoutHelper() {
    }

    public static HBox createPublicHeader() {
        HBox header = new HBox(12);
        header.getStyleClass().add("site-header");
        header.setAlignment(Pos.CENTER_LEFT);

        HBox brand = buildBrandBox("NagrikConnect", "Civic Grievance & Information Platform", null);
        header.getChildren().add(brand);
        return header;
    }

    public static HBox createCitizenHeader(NavigationController nav, String activeNav, Runnable onProfileChanged) {
        User user = SessionManager.getInstance().getCurrentUser();
        String userName = user != null ? user.getName() : "Citizen";
        String initials = user != null ? user.getInitials() : "NC";
        String locationTag = user != null ? user.getLocationTag() : "WARD 14";
        String roleDisplay = user != null ? user.getRoleDisplayLabel() : "Ward 14 Citizen";

        HBox header = new HBox(16);
        header.getStyleClass().add("site-header");
        header.setAlignment(Pos.CENTER_LEFT);

        HBox brand = buildBrandBox("NagrikConnect", null, locationTag);
        brand.setStyle("-fx-cursor: hand;");
        brand.setOnMouseClicked(e -> nav.showCitizenPortal());

        HBox navBar = new HBox(8);
        navBar.setAlignment(Pos.CENTER);
        Button hubBtn = makeNavButton("Citizen Hub", "hub".equals(activeNav), nav::showCitizenPortal);
        Button fileBtn = makeNavButton("File Complaint", "file".equals(activeNav), nav::startNewComplaintWizard);
        Button trackBtn = makeNavButton("Track Complaint", "track".equals(activeNav), nav::showComplaintsLog);
        navBar.getChildren().addAll(hubBtn, fileBtn, trackBtn);

        Region leftSpacer = new Region();
        Region rightSpacer = new Region();
        HBox.setHgrow(leftSpacer, Priority.ALWAYS);
        HBox.setHgrow(rightSpacer, Priority.ALWAYS);

        HBox userChip = buildUserChip(initials, userName, roleDisplay);
        MenuButton settingsBtn = buildSettingsMenu(nav, onProfileChanged);

        HBox rightBox = new HBox(10, userChip, settingsBtn);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        header.getChildren().addAll(brand, leftSpacer, navBar, rightSpacer, rightBox);
        return header;
    }

    public static BorderPane createAdminShell(NavigationController nav, String activeSection, Node bodyContent) {
        User user = SessionManager.getInstance().getCurrentUser();
        String adminName = user != null ? user.getName() : "Anita Rao (Admin)";
        String adminInitials = user != null ? user.getInitials() : "AR";
        String wardLabel = (user instanceof AdminUser admin)
                ? admin.getWardScopeLabel()
                : "All Wards • Municipal Core";

        // Sidebar
        VBox sidebar = new VBox(18);
        sidebar.getStyleClass().add("admin-sidebar");

        HBox sideBrand = buildBrandBox("NagrikConnect", "ADMINISTRATION CORE", null);
        HBox wardPill = new HBox(8);
        wardPill.setAlignment(Pos.CENTER_LEFT);
        wardPill.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 8 10;");
        Circle greenDot = new Circle(4, Color.web("#61b15f"));
        Label wardLbl = new Label(wardLabel);
        wardLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #002045;");
        wardLbl.setWrapText(true);
        wardPill.getChildren().addAll(greenDot, wardLbl);

        VBox sideNav = new VBox(6);
        sideNav.getChildren().addAll(
                makeAdminNavBtn("All Complaints", "complaints".equals(activeSection), nav::showDepartmentPortal),
                makeAdminNavBtn("Field Workers & Crews", "workers".equals(activeSection), nav::showFieldWorkers),
                makeAdminNavBtn("Department Analytics", "analytics".equals(activeSection), nav::showDepartmentAnalytics),
                makeAdminNavBtn("Citizen Hub Schedule", "schedule".equals(activeSection), nav::showAdminSchedule)
        );
        sidebar.getChildren().addAll(sideBrand, wardPill, sideNav);

        // Topbar
        HBox topbar = new HBox(14);
        topbar.getStyleClass().add("site-header");
        topbar.setAlignment(Pos.CENTER_LEFT);

        Label titleLbl = new Label("NagrikConnect Administration Core");
        titleLbl.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #002045;");

        HBox statusBadge = new HBox(6, new Circle(4, Color.web("#61b15f")), new Label(wardLabel));
        statusBadge.setAlignment(Pos.CENTER_LEFT);
        statusBadge.setStyle("-fx-background-color: #dee8ff; -fx-background-radius: 999; -fx-padding: 5 12; -fx-font-size: 11px; -fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox userChip = buildUserChip(adminInitials, adminName,
                user != null ? user.getRoleDisplayLabel() : "Officer Gr. I");
        MenuButton settingsBtn = buildSettingsMenu(nav, () -> {
            switch (activeSection) {
                case "workers" -> nav.showFieldWorkers();
                case "analytics" -> nav.showDepartmentAnalytics();
                case "schedule" -> nav.showAdminSchedule();
                default -> nav.showDepartmentPortal();
            }
        });
        Button signOutBtn = new Button("Sign Out");
        signOutBtn.getStyleClass().add("btn-signout");
        signOutBtn.setOnAction(e -> nav.confirmAndSignOut());

        topbar.getChildren().addAll(titleLbl, statusBadge, spacer, userChip, settingsBtn, signOutBtn);

        ScrollPane scroll = new ScrollPane(bodyContent);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #f0f3ff; -fx-background-color: #f0f3ff;");

        VBox centerCol = new VBox(topbar, scroll, createFooter());
        VBox.setVgrow(scroll, Priority.ALWAYS);

        BorderPane shell = new BorderPane();
        shell.setLeft(sidebar);
        shell.setCenter(centerCol);
        return shell;
    }

    public static HBox createFooter() {
        HBox footer = new HBox(20);
        footer.getStyleClass().add("site-footer");
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox left = new VBox(3);
        Label brand = new Label("🏛 NagrikConnect");
        brand.setStyle("-fx-text-fill: #ffffff; -fx-font-weight: bold; -fx-font-size: 14px;");
        Label desc = new Label("Smart City Civic Redressal Infrastructure");
        desc.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 11px;");
        left.getChildren().addAll(brand, desc);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        VBox right = new VBox(2);
        right.setAlignment(Pos.CENTER_RIGHT);
        Label hTitle = new Label("Emergency Helplines");
        hTitle.setStyle("-fx-text-fill: #ffffff; -fx-font-weight: bold; -fx-font-size: 12px;");
        Label hDesc = new Label("112 – National Emergency • 101 – Fire • 1916 – Water Supply (24/7)");
        hDesc.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 11px;");
        right.getChildren().addAll(hTitle, hDesc);

        footer.getChildren().addAll(left, spacer, right);
        return footer;
    }

    public static VBox createKpiCard(String label, String value, String note, String iconEmoji, String iconBgHex) {
        VBox card = new VBox(8);
        card.getStyleClass().add("kpi-card");
        HBox.setHgrow(card, Priority.ALWAYS);
        card.setMaxWidth(Double.MAX_VALUE);

        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);
        Label lbl = new Label(label.toUpperCase());
        lbl.getStyleClass().add("kpi-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label icon = new Label(iconEmoji);
        icon.setStyle("-fx-background-color: " + iconBgHex + "; -fx-background-radius: 8; -fx-padding: 6 9; -fx-font-size: 15px;");
        top.getChildren().addAll(lbl, spacer, icon);

        Label valLbl = new Label(value);
        valLbl.getStyleClass().add("kpi-val");

        Label noteLbl = new Label(note);
        noteLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #43474e;");
        noteLbl.setWrapText(true);

        card.getChildren().addAll(top, valLbl, noteLbl);
        return card;
    }

    public static Label createStatusPill(Status status) {
        Label pill = new Label();
        if (status != null && status.isResolvedOrClosed()) {
            pill.setText("✓ Resolved & Closed");
            pill.getStyleClass().add("pill-resolved");
        } else if (status == Status.IN_PROGRESS || status == Status.ASSIGNED) {
            pill.setText("● " + status.getLabel());
            pill.getStyleClass().add("pill-progress");
        } else {
            pill.setText("● Pending Dispatch");
            pill.getStyleClass().add("pill-pending");
        }
        return pill;
    }

    public static HBox createStepper(int activeStep) {
        HBox stepper = new HBox(16);
        stepper.setAlignment(Pos.CENTER);
        stepper.setPadding(new Insets(0, 0, 14, 0));

        stepper.getChildren().addAll(
                makeStepNode(1, "Step 1", "Upload Media", activeStep),
                makeStepDivider(),
                makeStepNode(2, "Step 2", "Location & Ward", activeStep),
                makeStepDivider(),
                makeStepNode(3, "Step 3", "Type & Description", activeStep)
        );
        return stepper;
    }

    private static HBox makeStepNode(int stepNum, String label, String sub, int activeStep) {
        boolean done = stepNum < activeStep;
        boolean current = stepNum == activeStep;

        HBox box = new HBox(8);
        box.setAlignment(Pos.CENTER_LEFT);
        Label circle = new Label(done ? "✓" : String.valueOf(stepNum));
        circle.setMinSize(28, 28);
        circle.setMaxSize(28, 28);
        circle.setAlignment(Pos.CENTER);
        String bg = done ? "#61b15f" : (current ? "#002045" : "#dee8ff");
        String fg = (done || current) ? "#ffffff" : "#43474e";
        circle.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: " + fg
                + "; -fx-background-radius: 14; -fx-font-weight: bold; -fx-font-size: 12px;");

        VBox text = new VBox(1);
        Label l1 = new Label(label);
        l1.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + (current ? "#002045" : "#74777f") + ";");
        Label l2 = new Label(sub);
        l2.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: " + (current ? "#002045" : "#43474e") + ";");
        text.getChildren().addAll(l1, l2);

        box.getChildren().addAll(circle, text);
        return box;
    }

    private static Region makeStepDivider() {
        Region line = new Region();
        line.setPrefWidth(48);
        line.setMaxHeight(2);
        line.setStyle("-fx-background-color: #d8e3fb;");
        return line;
    }

    private static HBox buildBrandBox(String name, String subtitle, String tag) {
        HBox brand = new HBox(10);
        brand.setAlignment(Pos.CENTER_LEFT);

        Label mark = new Label("🏛");
        mark.getStyleClass().add("brand-mark");
        mark.setStyle("-fx-background-color: #1a365d; -fx-background-radius: 8; -fx-text-fill: white; -fx-font-size: 17px; -fx-min-width: 38; -fx-min-height: 38; -fx-alignment: center;");

        VBox textCol = new VBox(1);
        HBox nameRow = new HBox(6);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        Label nameLbl = new Label(name);
        nameLbl.getStyleClass().add("brand-name");
        nameRow.getChildren().add(nameLbl);
        if (tag != null && !tag.isBlank()) {
            Label tagLbl = new Label(tag);
            tagLbl.getStyleClass().add("brand-tag");
            nameRow.getChildren().add(tagLbl);
        }
        textCol.getChildren().add(nameRow);
        if (subtitle != null && !subtitle.isBlank()) {
            Label subLbl = new Label(subtitle);
            subLbl.getStyleClass().add("brand-sub");
            textCol.getChildren().add(subLbl);
        }
        brand.getChildren().addAll(mark, textCol);
        return brand;
    }

    private static HBox buildUserChip(String initials, String name, String role) {
        HBox chip = new HBox(8);
        chip.getStyleClass().add("user-chip");
        chip.setAlignment(Pos.CENTER_LEFT);

        Label av = new Label(initials);
        av.getStyleClass().add("user-avatar");

        VBox info = new VBox(0);
        Label nLbl = new Label(name);
        nLbl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #002045;");
        Label rLbl = new Label(role);
        rLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #74777f;");
        info.getChildren().addAll(nLbl, rLbl);

        chip.getChildren().addAll(av, info);
        return chip;
    }

    private static MenuButton buildSettingsMenu(NavigationController nav, Runnable onProfileChanged) {
        MenuButton btn = new MenuButton("⚙");
        btn.setStyle("-fx-background-color: #ffffff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8; -fx-font-size: 14px; -fx-cursor: hand;");
        MenuItem editProfile = new MenuItem("👤 Edit Profile Details");
        editProfile.setOnAction(e -> nav.openEditProfileDialog(onProfileChanged));
        MenuItem changePass = new MenuItem("🔑 Change Password");
        changePass.setOnAction(e -> nav.openChangePasswordDialog());
        MenuItem signOut = new MenuItem("🚪 Sign Out");
        signOut.setOnAction(e -> nav.confirmAndSignOut());
        btn.getItems().addAll(editProfile, changePass, new SeparatorMenuItem(), signOut);
        return btn;
    }

    private static Button makeNavButton(String title, boolean active, Runnable action) {
        Button b = new Button(title);
        b.getStyleClass().add(active ? "nav-btn-active" : "nav-btn");
        b.setOnAction(e -> action.run());
        return b;
    }

    private static Button makeAdminNavBtn(String title, boolean active, Runnable action) {
        Button b = new Button(title);
        b.setMaxWidth(Double.MAX_VALUE);
        b.getStyleClass().add(active ? "admin-nav-btn-active" : "admin-nav-btn");
        b.setOnAction(e -> action.run());
        return b;
    }
}
