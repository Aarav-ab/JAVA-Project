package com.nagrikconnect.controller;

import com.nagrikconnect.model.Complaint;
import com.nagrikconnect.model.User;
import com.nagrikconnect.model.User.AdminUser;
import com.nagrikconnect.service.*;
import com.nagrikconnect.service.RoutingService.SmartRoutingService;
import com.nagrikconnect.view.*;
import com.nagrikconnect.view.AuthViews.ChangePasswordDialog;
import com.nagrikconnect.view.AuthViews.EditProfileDialog;
import com.nagrikconnect.view.AuthViews.LoginView;
import com.nagrikconnect.view.AuthViews.RegisterView;
import com.nagrikconnect.view.ComplaintWizardViews.ComplaintStep1View;
import com.nagrikconnect.view.ComplaintWizardViews.ComplaintStep2View;
import com.nagrikconnect.view.ComplaintWizardViews.ComplaintStep3View;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Central JavaFX application router & service locator mediating navigation between screens.
 */
public class NavigationController {

    private final Stage primaryStage;
    private final AuthService authService;
    private final ComplaintService complaintService;
    private final CivicAdminService civicAdminService;
    private final AnalyticsService analyticsService;
    private final RoutingService routingService;

    private Scene mainScene;

    public NavigationController(Stage primaryStage) {
        this.primaryStage = primaryStage;
        this.authService = new AuthService();
        this.complaintService = new ComplaintService();
        this.civicAdminService = new CivicAdminService();
        this.analyticsService = new AnalyticsService();
        this.routingService = new SmartRoutingService();
    }

    public void start() {
        showLogin(null, null);
        primaryStage.setTitle("NagrikConnect — Smart Civic Grievance Platform");
        primaryStage.setMinWidth(1040);
        primaryStage.setMinHeight(720);
        primaryStage.show();
    }

    public void showLogin(String prefilledEmail, String successBanner) {
        setRoot(new LoginView(this, prefilledEmail, successBanner).getRoot());
    }

    public void showRegister() {
        setRoot(new RegisterView(this).getRoot());
    }

    public void showHomeForCurrentUser() {
        User user = SessionManager.getInstance().getCurrentUser();
        if (user == null) {
            showLogin(null, null);
        } else if (user.canManageComplaints() || user instanceof AdminUser) {
            showDepartmentPortal();
        } else {
            showCitizenPortal();
        }
    }

    public void showCitizenPortal() {
        setRoot(new CitizenPortalView(this).getRoot());
    }

    public void startNewComplaintWizard() {
        SessionManager.getInstance().getComplaintDraft().reset();
        showComplaintStep1();
    }

    public void startComplaintWithCategory(String category) {
        SessionManager.getInstance().getComplaintDraft().reset();
        SessionManager.getInstance().getComplaintDraft().setComplaintType(category);
        showComplaintStep1();
    }

    public void showComplaintStep1() {
        setRoot(new ComplaintStep1View(this).getRoot());
    }

    public void showComplaintStep2() {
        setRoot(new ComplaintStep2View(this).getRoot());
    }

    public void showComplaintStep3() {
        setRoot(new ComplaintStep3View(this).getRoot());
    }

    public void showComplaintsLog() {
        setRoot(new ComplaintsLogView(this).getRoot());
    }

    public void showDepartmentPortal() {
        setRoot(new DepartmentPortalView(this).getRoot());
    }

    public void showFieldWorkers() {
        showFieldWorkers(null);
    }

    public void showFieldWorkers(Complaint complaintToAssign) {
        setRoot(new FieldWorkersView(this, complaintToAssign).getRoot());
    }

    public void showDepartmentAnalytics() {
        setRoot(new DepartmentAnalyticsView(this).getRoot());
    }

    public void showAdminSchedule() {
        setRoot(new AdminScheduleView(this).getRoot());
    }

    public void openEditProfileDialog(Runnable onUpdated) {
        new EditProfileDialog(primaryStage, this, onUpdated).showAndWait();
    }

    public void openChangePasswordDialog() {
        new ChangePasswordDialog(primaryStage, this).showAndWait();
    }

    public void confirmAndSignOut() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.initOwner(primaryStage);
        alert.setTitle("Sign Out Confirmation");
        alert.setHeaderText("Sign Out of NagrikConnect?");
        alert.setContentText("Are you sure you want to sign out of NagrikConnect? You will need to sign in again to file or track grievances.");
        ButtonType signOutBtn = new ButtonType("Sign Out", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(cancelBtn, signOutBtn);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == signOutBtn) {
            SessionManager.getInstance().clearSession();
            showLogin(null, null);
        }
    }

    public <T> void runAsync(Supplier<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() {
                return work.get();
            }
        };
        task.setOnSucceeded(e -> Platform.runLater(() -> onSuccess.accept(task.getValue())));
        task.setOnFailed(e -> Platform.runLater(() -> {
            if (onError != null) onError.accept(task.getException());
        }));
        Thread t = new Thread(task, "nagrik-async-worker");
        t.setDaemon(true);
        t.start();
    }

    private void setRoot(Parent root) {
        if (mainScene == null) {
            mainScene = new Scene(root, 1260, 820);
            var cssUrl = getClass().getResource("/css/styles.css");
            if (cssUrl != null) mainScene.getStylesheets().add(cssUrl.toExternalForm());
            primaryStage.setScene(mainScene);
        } else {
            mainScene.setRoot(root);
        }
    }

    public Stage getPrimaryStage() { return primaryStage; }
    public AuthService getAuthService() { return authService; }
    public ComplaintService getComplaintService() { return complaintService; }
    public CivicAdminService getCivicAdminService() { return civicAdminService; }
    public AnalyticsService getAnalyticsService() { return analyticsService; }
    public RoutingService getRoutingService() { return routingService; }
}
