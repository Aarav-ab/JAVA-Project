package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.model.CivicModels.Announcement;
import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.User;
import com.nagrikconnect.service.SessionManager;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.List;

/**
 * Citizen Hub dashboard: live counts, 3-step grievance launch,
 * core civic service quick-cards, today's schedule advisories, and ward helplines.
 */
public class CitizenPortalView {

    private final NavigationController nav;
    private final BorderPane root;

    public CitizenPortalView(NavigationController nav) {
        this.nav = nav;
        this.root = buildView();
    }

    public Parent getRoot() {
        return root;
    }

    private BorderPane buildView() {
        User user = SessionManager.getInstance().getCurrentUser();
        String fullName = user != null ? user.getName() : "Rajesh Sharma";
        String firstName = fullName.split("\\s+")[0];
        String city = (user != null && user.getCity() != null && !user.getCity().isBlank())
                ? user.getCity() : "Bengaluru";
        String state = (user != null && user.getState() != null && !user.getState().isBlank())
                ? user.getState() : "Karnataka";

        BorderPane pane = new BorderPane();
        pane.getStyleClass().add("page-bg");
        pane.setTop(LayoutHelper.createCitizenHeader(nav, "hub", nav::showCitizenPortal));
        pane.setBottom(LayoutHelper.createFooter());

        VBox container = new VBox(22);
        container.setMaxWidth(1160);
        container.setPadding(new Insets(26, 28, 32, 28));

        // Hero Banner
        HBox hero = new HBox(20);
        hero.setAlignment(Pos.CENTER_LEFT);
        hero.getStyleClass().add("card");
        hero.setStyle("-fx-background-color: linear-gradient(to right, #f0f3ff, #ffffff);");

        VBox heroLeft = new VBox(6);
        HBox badgeRow = new HBox(8);
        badgeRow.setAlignment(Pos.CENTER_LEFT);
        Label badge = new Label("CITIZEN PORTAL ACTIVE");
        badge.setStyle("-fx-background-color: #002045; -fx-text-fill: #ffffff; -fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 8; -fx-background-radius: 4;");
        Label loc = new Label("• " + city + ", " + state);
        loc.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #43474e;");
        badgeRow.getChildren().addAll(badge, loc);

        Label welcome = new Label("Welcome back, " + firstName + "!");
        welcome.getStyleClass().add("heading-xl");
        Label subtitle = new Label(city + ", " + state + " • Citizen Civic Redressal Hub");
        subtitle.getStyleClass().add("text-body");
        heroLeft.getChildren().addAll(badgeRow, welcome, subtitle);
        HBox.setHgrow(heroLeft, Priority.ALWAYS);

        Label inProgressNum = new Label("0");
        inProgressNum.setStyle("-fx-font-size: 26px; -fx-font-weight: bold; -fx-text-fill: #9d4400;");
        Label resolvedNum = new Label("0");
        resolvedNum.setStyle("-fx-font-size: 26px; -fx-font-weight: bold; -fx-text-fill: #2e7d32;");

        VBox statInProg = new VBox(2, inProgressNum, new Label("In Progress"));
        statInProg.setAlignment(Pos.CENTER);
        statInProg.setPadding(new Insets(8, 18, 8, 18));
        statInProg.setStyle("-fx-background-color: #fef3c7; -fx-background-radius: 10;");

        VBox statRes = new VBox(2, resolvedNum, new Label("Resolved"));
        statRes.setAlignment(Pos.CENTER);
        statRes.setPadding(new Insets(8, 18, 8, 18));
        statRes.setStyle("-fx-background-color: #dcfce7; -fx-background-radius: 10;");

        HBox statStrip = new HBox(12, statInProg, statRes);
        hero.getChildren().addAll(heroLeft, statStrip);

        // Action Cards Row
        Label totalBadge = new Label("0 Total Grievances");
        totalBadge.setStyle("-fx-background-color: #e7eeff; -fx-text-fill: #43474e; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 4 10; -fx-background-radius: 999;");

        VBox fileCard = buildActionCard("＋", "#002045", "#ffffff",
                new Label("Quick 3-Step"),
                "Report a New Grievance",
                "File potholes, garbage, streetlights, or water issues with photo upload and geo-tag in 3 simple steps.",
                "File Grievance →", true, nav::startNewComplaintWizard);

        VBox trackCard = buildActionCard("☑", "#dee8ff", "#002045",
                totalBadge,
                "Track Filed Complaints",
                "Check live stage tracking, assigned field technicians, contractor status, and verified resolution photos.",
                "View Grievance Logs →", false, nav::showComplaintsLog);

        HBox actionCards = new HBox(18, fileCard, trackCard);
        HBox.setHgrow(fileCard, Priority.ALWAYS);
        HBox.setHgrow(trackCard, Priority.ALWAYS);

        // Core Civic Services Section
        HBox servicesHeader = new HBox(10);
        servicesHeader.setAlignment(Pos.CENTER_LEFT);
        Label secTitle = new Label("Core Civic Services");
        secTitle.getStyleClass().add("heading-lg");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label secHint = new Label("Tap any category for immediate complaint dispatch");
        secHint.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #74777f;");
        servicesHeader.getChildren().addAll(secTitle, sp, secHint);

        HBox servicesGrid = new HBox(14,
                buildServiceCard("🛣️", "Potholes & Road Repair", "Pothole / Road",
                        "Road craters, broken curb slabs, manhole leveling.", "24h"),
                buildServiceCard("🗑️", "Door-to-Door Waste Collection", "Garbage / Waste",
                        "Missed garbage pickup, litter dumps, bulk disposal.", "2h"),
                buildServiceCard("💡", "Streetlight Outage", "Streetlight",
                        "Flickering light, dark street zones, exposed wiring.", "8h"),
                buildServiceCard("💧", "Water Supply & Leakage", "Drainage / Water",
                        "Low pipeline pressure, dirty supply, tanker booking.", "4h")
        );

        // Bottom Two Columns: Schedule & Helplines
        VBox scheduleListBox = new VBox(10);
        scheduleListBox.getChildren().add(new Label("Loading today's schedule..."));

        VBox scheduleCard = new VBox(12);
        scheduleCard.getStyleClass().add("card");
        HBox.setHgrow(scheduleCard, Priority.ALWAYS);
        scheduleCard.setMaxWidth(Double.MAX_VALUE);
        HBox schedHdr = new HBox(8,
                new Label(city + " Today's Schedule"),
                new Region(),
                new Label("Admin Advisories"));
        ((Label) schedHdr.getChildren().get(0)).getStyleClass().add("heading-md");
        ((Label) schedHdr.getChildren().get(2)).getStyleClass().add("text-muted");
        HBox.setHgrow(schedHdr.getChildren().get(1), Priority.ALWAYS);
        scheduleCard.getChildren().addAll(schedHdr, scheduleListBox);

        VBox helplinesCard = buildHelplinesCard(city);
        HBox.setHgrow(helplinesCard, Priority.ALWAYS);
        helplinesCard.setMaxWidth(Double.MAX_VALUE);

        HBox bottomCols = new HBox(18, scheduleCard, helplinesCard);

        container.getChildren().addAll(hero, actionCards, new VBox(10, servicesHeader, servicesGrid), bottomCols);

        StackPane wrap = new StackPane(container);
        wrap.setAlignment(Pos.TOP_CENTER);
        ScrollPane scroll = new ScrollPane(wrap);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #f9f9ff; -fx-background-color: #f9f9ff;");
        pane.setCenter(scroll);

        // Async load counts & announcements
        String uid = user != null ? user.getId() : null;
        nav.runAsync(() -> nav.getComplaintService().getComplaints(null, null, null, null, uid),
                (List<Complaint> myList) -> {
                    long resolvedCount = myList.stream().filter(Complaint::isResolved).count();
                    long activeCount = myList.size() - resolvedCount;
                    inProgressNum.setText(String.valueOf(activeCount));
                    resolvedNum.setText(String.valueOf(resolvedCount));
                    totalBadge.setText(myList.size() + " Total Grievances");
                }, null);

        nav.runAsync(() -> nav.getCivicAdminService().getAnnouncements(false),
                (List<Announcement> items) -> {
                    scheduleListBox.getChildren().clear();
                    if (items.isEmpty()) {
                        Label empty = new Label("No active advisories or schedule updates posted for today.");
                        empty.getStyleClass().add("text-muted");
                        scheduleListBox.getChildren().add(empty);
                        return;
                    }
                    for (Announcement item : items) {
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
                        c.setStyle("-fx-font-size: 12px;");
                        c.setWrapText(true);
                        txt.getChildren().addAll(t, c);
                        row.getChildren().addAll(ico, txt);
                        scheduleListBox.getChildren().add(row);
                    }
                }, null);

        return pane;
    }

    private VBox buildActionCard(String icon, String iconBg, String iconFg, Label badge,
                                 String title, String desc, String btnText, boolean primary, Runnable action) {
        VBox card = new VBox(12);
        card.getStyleClass().add("card");
        card.setMaxWidth(Double.MAX_VALUE);

        Label iconLbl = new Label(icon);
        iconLbl.setMinSize(40, 40);
        iconLbl.setMaxSize(40, 40);
        iconLbl.setAlignment(Pos.CENTER);
        iconLbl.setStyle("-fx-background-color: " + iconBg + "; -fx-text-fill: " + iconFg
                + "; -fx-background-radius: 10; -fx-font-size: 18px; -fx-font-weight: bold;");

        if (badge.getStyle().isEmpty()) {
            badge.setStyle("-fx-background-color: rgba(254,132,57,0.2); -fx-text-fill: #9d4400; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 4 10; -fx-background-radius: 999;");
        }

        HBox top = new HBox(10, iconLbl, new Region(), badge);
        HBox.setHgrow(top.getChildren().get(1), Priority.ALWAYS);
        top.setAlignment(Pos.CENTER_LEFT);

        Label h3 = new Label(title);
        h3.getStyleClass().add("heading-md");

        Label p = new Label(desc);
        p.getStyleClass().add("text-body");
        p.setWrapText(true);
        VBox.setVgrow(p, Priority.ALWAYS);

        Button btn = new Button(btnText);
        btn.getStyleClass().add(primary ? "btn-navy" : "btn-secondary");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setOnAction(e -> action.run());

        card.getChildren().addAll(top, h3, p, btn);
        return card;
    }

    private VBox buildServiceCard(String emoji, String title, String categoryType, String desc, String sla) {
        VBox card = new VBox(8);
        card.getStyleClass().add("service-card");
        HBox.setHgrow(card, Priority.ALWAYS);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setPrefWidth(260);

        Label ico = new Label(emoji);
        ico.setStyle("-fx-font-size: 20px; -fx-background-color: #f0f3ff; -fx-padding: 6 10; -fx-background-radius: 8;");

        Label t = new Label(title);
        t.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #002045;");
        t.setWrapText(true);

        Label d = new Label(desc);
        d.setStyle("-fx-font-size: 12px; -fx-text-fill: #43474e;");
        d.setWrapText(true);
        VBox.setVgrow(d, Priority.ALWAYS);

        Separator sep = new Separator();
        HBox foot = new HBox(8,
                new Label("SLA: " + sla),
                new Region(),
                new Label("→"));
        ((Label) foot.getChildren().get(0)).setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #002045;");
        ((Label) foot.getChildren().get(2)).setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #002045;");
        HBox.setHgrow(foot.getChildren().get(1), Priority.ALWAYS);

        card.getChildren().addAll(ico, t, d, sep, foot);
        card.setOnMouseClicked(e -> nav.startComplaintWithCategory(categoryType));
        return card;
    }

    private VBox buildHelplinesCard(String city) {
        VBox card = new VBox(12);
        card.getStyleClass().add("card");

        HBox hdr = new HBox(8,
                new Label("Quick Help & Ward Helplines"),
                new Region(),
                new Label("Dedicated Contacts"));
        ((Label) hdr.getChildren().get(0)).getStyleClass().add("heading-md");
        ((Label) hdr.getChildren().get(2)).getStyleClass().add("text-muted");
        HBox.setHgrow(hdr.getChildren().get(1), Priority.ALWAYS);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        ColumnConstraints cc = new ColumnConstraints();
        cc.setPercentWidth(50);
        grid.getColumnConstraints().addAll(cc, cc);

        grid.add(helplineTile(city + " Helpdesk", "1800-425-0014", "Mon–Sat (9 AM – 6 PM)", "#002045"), 0, 0);
        grid.add(helplineTile("Central Emergency", "112", "24/7 Police / Fire / Medical", "#ba1a1a"), 1, 0);
        grid.add(helplineTile("Water Board (BWSSB)", "1916", "24/7 Contamination & Tankers", "#002045"), 0, 1);
        grid.add(helplineTile("Women Safety Cell", "1090", "Rapid Action Transit Safety", "#9d4400"), 1, 1);

        card.getChildren().addAll(hdr, grid);
        return card;
    }

    private VBox helplineTile(String title, String number, String hours, String colorHex) {
        VBox box = new VBox(3);
        box.setPadding(new Insets(10));
        box.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 8; -fx-background-radius: 8;");
        Label t = new Label(title);
        t.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #43474e;");
        Label n = new Label(number);
        n.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: " + colorHex + ";");
        Label h = new Label(hours);
        h.setStyle("-fx-font-size: 11px; -fx-text-fill: #74777f;");
        box.getChildren().addAll(t, n, h);
        return box;
    }
}
