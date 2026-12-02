package com.nagrikconnect.view;

import com.nagrikconnect.controller.NavigationController;
import com.nagrikconnect.exception.NagrikException;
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

/**
 * Consolidated authentication screens and account modal dialogs:
 * LoginView, RegisterView, EditProfileDialog, and ChangePasswordDialog.
 */
public final class AuthViews {

    private AuthViews() {
    }

    private static VBox labeled(String text, Control control) {
        Label label = new Label(text);
        label.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
        return new VBox(4, label, control);
    }

    /**
     * Role-based sign-in screen (Citizen / User vs Admin / Officer).
     */
    public static class LoginView {

        private final NavigationController nav;
        private User.Role selectedRole = User.Role.CITIZEN;

        private final BorderPane root;
        private TextField emailField;
        private PasswordField passwordField;
        private Button citizenRoleBtn;
        private Button adminRoleBtn;
        private Label errorBanner;
        private Label successBanner;
        private Button submitBtn;

        public LoginView(NavigationController nav, String prefilledEmail, String successMsg) {
            this.nav = nav;
            this.root = buildView(prefilledEmail, successMsg);
        }

        public Parent getRoot() {
            return root;
        }

        private BorderPane buildView(String prefilledEmail, String successMsg) {
            BorderPane pane = new BorderPane();
            pane.getStyleClass().add("page-bg");
            pane.setTop(LayoutHelper.createPublicHeader());
            pane.setBottom(LayoutHelper.createFooter());

            VBox card = new VBox(14);
            card.getStyleClass().add("card");
            card.setMaxWidth(450);
            card.setPrefWidth(450);

            Label title = new Label("Sign in");
            title.getStyleClass().add("heading-xl");
            title.setMaxWidth(Double.MAX_VALUE);
            title.setAlignment(Pos.CENTER);

            Label sub = new Label("Select your role to access grievances and municipal services");
            sub.getStyleClass().add("text-muted");
            sub.setMaxWidth(Double.MAX_VALUE);
            sub.setAlignment(Pos.CENTER);
            sub.setWrapText(true);

            Label roleLabel = new Label("SELECT ACCESS ROLE");
            roleLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #74777f;");

            citizenRoleBtn = new Button("👤  Citizen / User");
            adminRoleBtn = new Button("🛡  Admin / Officer");
            citizenRoleBtn.setMaxWidth(Double.MAX_VALUE);
            adminRoleBtn.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(citizenRoleBtn, Priority.ALWAYS);
            HBox.setHgrow(adminRoleBtn, Priority.ALWAYS);

            HBox roleToggle = new HBox(8, citizenRoleBtn, adminRoleBtn);
            roleToggle.getStyleClass().add("role-toggle");

            successBanner = new Label();
            successBanner.getStyleClass().add("success-banner");
            successBanner.setWrapText(true);
            successBanner.setMaxWidth(Double.MAX_VALUE);
            if (successMsg != null && !successMsg.isBlank()) {
                successBanner.setText("✓  " + successMsg);
                successBanner.setVisible(true);
                successBanner.setManaged(true);
            } else {
                successBanner.setVisible(false);
                successBanner.setManaged(false);
            }

            errorBanner = new Label();
            errorBanner.getStyleClass().add("error-banner");
            errorBanner.setWrapText(true);
            errorBanner.setMaxWidth(Double.MAX_VALUE);
            errorBanner.setVisible(false);
            errorBanner.setManaged(false);

            emailField = new TextField(prefilledEmail != null && !prefilledEmail.isBlank()
                    ? prefilledEmail : "citizen123@gmail.com");
            emailField.setPromptText("citizen123@gmail.com");

            passwordField = new PasswordField();
            passwordField.setText(prefilledEmail != null && !prefilledEmail.isBlank() ? "" : "Citizen@123");
            passwordField.setPromptText("Enter your password");

            CheckBox rememberChk = new CheckBox("Remember my session");
            rememberChk.setSelected(true);
            rememberChk.setStyle("-fx-font-size: 12px; -fx-text-fill: #43474e;");

            submitBtn = new Button("Sign in →");
            submitBtn.getStyleClass().add("btn-navy");
            submitBtn.setMaxWidth(Double.MAX_VALUE);
            submitBtn.setDefaultButton(true);
            submitBtn.setOnAction(e -> handleLogin());

            citizenRoleBtn.setOnAction(e -> switchRole(User.Role.CITIZEN));
            adminRoleBtn.setOnAction(e -> switchRole(User.Role.ADMIN));
            updateRoleButtons();

            Hyperlink registerLink = new Hyperlink("Register here");
            registerLink.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
            registerLink.setOnAction(e -> nav.showRegister());

            HBox regRow = new HBox(4, new Label("Don't have a citizen account?"), registerLink);
            regRow.setAlignment(Pos.CENTER);
            regRow.setPadding(new Insets(8, 0, 0, 0));

            Label demoHint = new Label("Demo: citizen123@gmail.com / Citizen@123  |  admin123@gmail.com / admin@123");
            demoHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #74777f;");
            demoHint.setAlignment(Pos.CENTER);
            demoHint.setMaxWidth(Double.MAX_VALUE);
            demoHint.setWrapText(true);

            card.getChildren().addAll(
                    title, sub, roleLabel, roleToggle,
                    successBanner, errorBanner,
                    labeled("Email or Registered Mobile Number *", emailField),
                    labeled("Password *", passwordField),
                    rememberChk,
                    submitBtn,
                    new Separator(),
                    regRow,
                    demoHint
            );

            StackPane center = new StackPane(card);
            center.setPadding(new Insets(36, 24, 36, 24));
            ScrollPane scroll = new ScrollPane(center);
            scroll.setFitToWidth(true);
            scroll.setFitToHeight(true);
            scroll.setStyle("-fx-background: #f9f9ff; -fx-background-color: #f9f9ff;");
            pane.setCenter(scroll);

            return pane;
        }

        private void switchRole(User.Role role) {
            this.selectedRole = role;
            errorBanner.setVisible(false);
            errorBanner.setManaged(false);
            successBanner.setVisible(false);
            successBanner.setManaged(false);
            if (role == User.Role.CITIZEN) {
                emailField.setText("citizen123@gmail.com");
                passwordField.setText("Citizen@123");
            } else {
                emailField.setText("admin123@gmail.com");
                passwordField.setText("admin@123");
            }
            updateRoleButtons();
        }

        private void updateRoleButtons() {
            citizenRoleBtn.getStyleClass().setAll(selectedRole == User.Role.CITIZEN ? "role-btn-active" : "role-btn");
            adminRoleBtn.getStyleClass().setAll(selectedRole == User.Role.ADMIN ? "role-btn-active" : "role-btn");
        }

        private void handleLogin() {
            errorBanner.setVisible(false);
            errorBanner.setManaged(false);
            submitBtn.setDisable(true);
            submitBtn.setText("Signing in...");

            String identifier = emailField.getText();
            String password = passwordField.getText();
            User.Role role = selectedRole;

            nav.runAsync(() -> {
                try {
                    return nav.getAuthService().login(identifier, password, role);
                } catch (NagrikException ex) {
                    throw new RuntimeException(ex.getMessage(), ex);
                }
            }, (User loggedIn) -> {
                submitBtn.setDisable(false);
                submitBtn.setText("Sign in →");
                nav.showHomeForCurrentUser();
            }, (Throwable err) -> {
                submitBtn.setDisable(false);
                submitBtn.setText("Sign in →");
                String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                errorBanner.setText("⚠  " + msg);
                errorBanner.setVisible(true);
                errorBanner.setManaged(true);
            });
        }
    }

    /**
     * Citizen registration screen with live email, phone, and password complexity feedback.
     */
    public static class RegisterView {

        private final NavigationController nav;
        private final BorderPane root;

        public RegisterView(NavigationController nav) {
            this.nav = nav;
            this.root = buildView();
        }

        public Parent getRoot() {
            return root;
        }

        private BorderPane buildView() {
            BorderPane pane = new BorderPane();
            pane.getStyleClass().add("page-bg");
            pane.setTop(LayoutHelper.createPublicHeader());
            pane.setBottom(LayoutHelper.createFooter());

            VBox card = new VBox(12);
            card.getStyleClass().add("card");
            card.setMaxWidth(540);
            card.setPrefWidth(540);

            Label title = new Label("Citizen Registration");
            title.getStyleClass().add("heading-xl");
            title.setMaxWidth(Double.MAX_VALUE);
            title.setAlignment(Pos.CENTER);

            Label sub = new Label("Create an account to report civic issues and track resolutions in real time");
            sub.getStyleClass().add("text-muted");
            sub.setMaxWidth(Double.MAX_VALUE);
            sub.setAlignment(Pos.CENTER);
            sub.setWrapText(true);

            Label errorBanner = new Label();
            errorBanner.getStyleClass().add("error-banner");
            errorBanner.setWrapText(true);
            errorBanner.setMaxWidth(Double.MAX_VALUE);
            errorBanner.setVisible(false);
            errorBanner.setManaged(false);

            TextField nameField = new TextField();
            nameField.setPromptText("e.g. Rajesh Sharma");

            TextField emailField = new TextField();
            emailField.setPromptText("name@example.com");
            Label emailHint = new Label();
            emailHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #d32f2f;");
            emailHint.setVisible(false);
            emailHint.setManaged(false);

            emailField.textProperty().addListener((obs, o, n) -> {
                boolean show = !n.trim().isEmpty() && !AppUtils.isValidEmail(n);
                emailHint.setText("Please enter a valid email format (e.g. name@example.com)");
                emailHint.setVisible(show);
                emailHint.setManaged(show);
            });

            TextField phoneField = new TextField();
            phoneField.setPromptText("e.g. +91 98765 43210");
            Label phoneHint = new Label();
            phoneHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #d32f2f;");
            phoneHint.setVisible(false);
            phoneHint.setManaged(false);
            phoneField.textProperty().addListener((obs, o, n) -> {
                boolean show = !n.trim().isEmpty() && !AppUtils.isValidPhone(n);
                phoneHint.setText("Contact number must contain at least 10 digits");
                phoneHint.setVisible(show);
                phoneHint.setManaged(show);
            });

            TextField addr1Field = new TextField();
            addr1Field.setPromptText("Flat, House no., Building, Street (e.g. #32, Nabha Road)");

            TextField addr2Field = new TextField();
            addr2Field.setPromptText("Area, Landmark, Sector (optional)");

            TextField cityField = new TextField();
            cityField.setPromptText("e.g. Patiala");
            TextField stateField = new TextField();
            stateField.setPromptText("e.g. Punjab");

            HBox cityStateRow = new HBox(12,
                    labeled("City *", cityField),
                    labeled("State *", stateField));
            HBox.setHgrow(cityStateRow.getChildren().get(0), Priority.ALWAYS);
            HBox.setHgrow(cityStateRow.getChildren().get(1), Priority.ALWAYS);

            TextField pincodeField = new TextField();
            pincodeField.setPromptText("e.g. 147001");
            pincodeField.textProperty().addListener((obs, o, n) -> {
                String digits = n.replaceAll("\\D", "");
                if (digits.length() > 6) digits = digits.substring(0, 6);
                if (!digits.equals(n)) pincodeField.setText(digits);
            });

            PasswordField passField = new PasswordField();
            passField.setPromptText("Min. 8 chars, 1 uppercase, 1 number, 1 symbol");

            Label lenCheck = new Label("○ Min. 8 characters");
            Label upperCheck = new Label("○ 1 capital letter (A-Z)");
            Label numCheck = new Label("○ 1 number (0-9)");
            Label specCheck = new Label("○ 1 special char (!@#$...)");
            GridPane strengthGrid = new GridPane();
            strengthGrid.setHgap(16);
            strengthGrid.setVgap(4);
            strengthGrid.add(lenCheck, 0, 0);
            strengthGrid.add(upperCheck, 1, 0);
            strengthGrid.add(numCheck, 0, 1);
            strengthGrid.add(specCheck, 1, 1);

            VBox strengthBox = new VBox(4, new Label("Password requirements:"), strengthGrid);
            strengthBox.setStyle("-fx-background-color: #f0f3ff; -fx-border-color: #dee8ff; -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 8 12; -fx-font-size: 11px;");
            strengthBox.setVisible(false);
            strengthBox.setManaged(false);

            passField.textProperty().addListener((obs, o, n) -> {
                boolean hasText = !n.isEmpty();
                strengthBox.setVisible(hasText);
                strengthBox.setManaged(hasText);
                AppUtils.PasswordCheck chk = AppUtils.checkPasswordStrength(n);
                updateRuleLabel(lenCheck, chk.hasMinLength(), "Min. 8 characters");
                updateRuleLabel(upperCheck, chk.hasUpperCase(), "1 capital letter (A-Z)");
                updateRuleLabel(numCheck, chk.hasNumber(), "1 number (0-9)");
                updateRuleLabel(specCheck, chk.hasSpecialChar(), "1 special char (!@#$...)");
            });

            PasswordField confirmField = new PasswordField();
            confirmField.setPromptText("Re-enter password");
            Label confirmHint = new Label();
            confirmHint.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
            confirmHint.setVisible(false);
            confirmHint.setManaged(false);

            confirmField.textProperty().addListener((obs, o, n) -> {
                boolean has = !n.isEmpty();
                confirmHint.setVisible(has);
                confirmHint.setManaged(has);
                boolean match = !passField.getText().isEmpty() && passField.getText().equals(n);
                confirmHint.setText(match ? "✓ Passwords match" : "✕ Passwords do not match");
                confirmHint.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + (match ? "#2e7d32" : "#d32f2f") + ";");
            });

            Button submitBtn = new Button("Create Citizen Account →");
            submitBtn.getStyleClass().add("btn-navy");
            submitBtn.setMaxWidth(Double.MAX_VALUE);

            submitBtn.setOnAction(e -> {
                errorBanner.setVisible(false);
                errorBanner.setManaged(false);
                submitBtn.setDisable(true);
                submitBtn.setText("Registering Account...");

                nav.runAsync(() -> {
                    try {
                        return nav.getAuthService().register(
                                nameField.getText(),
                                emailField.getText(),
                                phoneField.getText(),
                                addr1Field.getText(),
                                addr2Field.getText(),
                                cityField.getText(),
                                stateField.getText(),
                                pincodeField.getText(),
                                passField.getText(),
                                confirmField.getText()
                        );
                    } catch (NagrikException ex) {
                        throw new RuntimeException(ex.getMessage(), ex);
                    }
                }, (User created) -> {
                    submitBtn.setDisable(false);
                    submitBtn.setText("Create Citizen Account →");
                    nav.showLogin(created.getEmail(),
                            "Account registered successfully! You can now sign in with your email and password.");
                }, (Throwable err) -> {
                    submitBtn.setDisable(false);
                    submitBtn.setText("Create Citizen Account →");
                    String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                    errorBanner.setText("⚠  " + msg);
                    errorBanner.setVisible(true);
                    errorBanner.setManaged(true);
                });
            });

            Hyperlink loginLink = new Hyperlink("Sign in here");
            loginLink.setStyle("-fx-font-weight: bold; -fx-text-fill: #002045;");
            loginLink.setOnAction(e -> nav.showLogin(null, null));
            HBox loginRow = new HBox(4, new Label("Already have a citizen account?"), loginLink);
            loginRow.setAlignment(Pos.CENTER);

            card.getChildren().addAll(
                    title, sub, errorBanner,
                    labeled("Full Name *", nameField),
                    new VBox(3, labeled("Email Address *", emailField), emailHint),
                    new VBox(3, labeled("Contact Number *", phoneField), phoneHint),
                    labeled("Address Line 1 *", addr1Field),
                    labeled("Address Line 2 (Optional)", addr2Field),
                    cityStateRow,
                    labeled("Pincode *", pincodeField),
                    new VBox(4, labeled("Password *", passField), strengthBox),
                    new VBox(3, labeled("Confirm Password *", confirmField), confirmHint),
                    submitBtn,
                    new Separator(),
                    loginRow
            );

            StackPane center = new StackPane(card);
            center.setPadding(new Insets(28, 24, 28, 24));
            ScrollPane scroll = new ScrollPane(center);
            scroll.setFitToWidth(true);
            scroll.setStyle("-fx-background: #f9f9ff; -fx-background-color: #f9f9ff;");
            pane.setCenter(scroll);
            return pane;
        }

        private static void updateRuleLabel(Label lbl, boolean passed, String text) {
            lbl.setText((passed ? "✓ " : "○ ") + text);
            lbl.setStyle("-fx-font-size: 11px; -fx-font-weight: " + (passed ? "bold" : "normal")
                    + "; -fx-text-fill: " + (passed ? "#2e7d32" : "#74777f") + ";");
        }
    }

    /**
     * Modal dialog allowing authenticated users to update their name, phone, and address details.
     */
    public static class EditProfileDialog extends Stage {

        public EditProfileDialog(Stage owner, NavigationController nav, Runnable onUpdated) {
            initOwner(owner);
            initModality(Modality.APPLICATION_MODAL);
            setTitle("Edit Profile Details");

            User user = SessionManager.getInstance().getCurrentUser();
            VBox root = new VBox(12);
            root.setPadding(new Insets(24));
            root.setPrefWidth(460);
            root.setStyle("-fx-background-color: #ffffff;");

            Label title = new Label("Edit Profile Details");
            title.getStyleClass().add("heading-lg");
            Label sub = new Label("Update your name and residential address");
            sub.getStyleClass().add("text-muted");

            Label statusBanner = new Label();
            statusBanner.setWrapText(true);
            statusBanner.setMaxWidth(Double.MAX_VALUE);
            statusBanner.setVisible(false);
            statusBanner.setManaged(false);

            TextField nameField = new TextField(user != null && user.getName() != null ? user.getName() : "");
            TextField phoneField = new TextField(user != null && user.getPhone() != null ? user.getPhone() : "");
            TextField addr1Field = new TextField(user != null && user.getAddressLine1() != null
                    ? user.getAddressLine1()
                    : (user != null && user.getAddress() != null ? user.getAddress() : ""));
            TextField addr2Field = new TextField(user != null && user.getAddressLine2() != null ? user.getAddressLine2() : "");
            TextField cityField = new TextField(user != null && user.getCity() != null ? user.getCity() : "");
            TextField stateField = new TextField(user != null && user.getState() != null ? user.getState() : "");
            TextField pinField = new TextField(user != null && user.getPincode() != null ? user.getPincode() : "");
            pinField.textProperty().addListener((o, ov, nv) -> {
                String d = nv.replaceAll("\\D", "");
                if (d.length() > 6) d = d.substring(0, 6);
                if (!d.equals(nv)) pinField.setText(d);
            });

            HBox cityState = new HBox(10,
                    labeled("City", cityField),
                    labeled("State", stateField));
            HBox.setHgrow(cityState.getChildren().get(0), Priority.ALWAYS);
            HBox.setHgrow(cityState.getChildren().get(1), Priority.ALWAYS);

            Button cancelBtn = new Button("Cancel");
            cancelBtn.getStyleClass().add("btn-secondary");
            cancelBtn.setOnAction(e -> close());

            Button saveBtn = new Button("Save Changes");
            saveBtn.getStyleClass().add("btn-navy");
            saveBtn.setOnAction(e -> {
                if (user == null) return;
                statusBanner.setVisible(false);
                statusBanner.setManaged(false);
                saveBtn.setDisable(true);
                nav.runAsync(() -> {
                    try {
                        return nav.getAuthService().updateProfile(
                                user.getId(),
                                nameField.getText(),
                                phoneField.getText(),
                                addr1Field.getText(),
                                addr2Field.getText(),
                                cityField.getText(),
                                stateField.getText(),
                                pinField.getText()
                        );
                    } catch (NagrikException ex) {
                        throw new RuntimeException(ex.getMessage(), ex);
                    }
                }, updated -> {
                    saveBtn.setDisable(false);
                    if (onUpdated != null) onUpdated.run();
                    close();
                }, err -> {
                    saveBtn.setDisable(false);
                    String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                    statusBanner.getStyleClass().setAll("error-banner");
                    statusBanner.setText("⚠  " + msg);
                    statusBanner.setVisible(true);
                    statusBanner.setManaged(true);
                });
            });

            HBox actions = new HBox(10, cancelBtn, saveBtn);
            HBox.setHgrow(cancelBtn, Priority.ALWAYS);
            HBox.setHgrow(saveBtn, Priority.ALWAYS);
            cancelBtn.setMaxWidth(Double.MAX_VALUE);
            saveBtn.setMaxWidth(Double.MAX_VALUE);

            root.getChildren().addAll(
                    title, sub, statusBanner,
                    labeled("Full Name *", nameField),
                    labeled("Contact Number", phoneField),
                    labeled("Address Line 1 / Street", addr1Field),
                    labeled("Address Line 2 / Locality", addr2Field),
                    cityState,
                    labeled("PIN Code", pinField),
                    actions
            );

            Scene scene = new Scene(root);
            var css = getClass().getResource("/css/styles.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());
            setScene(scene);
        }
    }

    /**
     * Modal dialog to verify current password and update password with live complexity rules.
     */
    public static class ChangePasswordDialog extends Stage {

        public ChangePasswordDialog(Stage owner, NavigationController nav) {
            initOwner(owner);
            initModality(Modality.APPLICATION_MODAL);
            setTitle("Change Password");

            User user = SessionManager.getInstance().getCurrentUser();
            VBox root = new VBox(12);
            root.setPadding(new Insets(24));
            root.setPrefWidth(430);
            root.setStyle("-fx-background-color: #ffffff;");

            Label title = new Label("Change Password");
            title.getStyleClass().add("heading-lg");
            Label sub = new Label("Update your account password securely");
            sub.getStyleClass().add("text-muted");

            Label banner = new Label();
            banner.setWrapText(true);
            banner.setMaxWidth(Double.MAX_VALUE);
            banner.setVisible(false);
            banner.setManaged(false);

            PasswordField oldField = new PasswordField();
            oldField.setPromptText("Enter your current password");

            PasswordField newField = new PasswordField();
            newField.setPromptText("Min. 8 chars, 1 uppercase, 1 number, 1 symbol");

            PasswordField confirmField = new PasswordField();
            confirmField.setPromptText("Re-enter new password");

            Label ruleHint = new Label();
            ruleHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #43474e;");
            newField.textProperty().addListener((o, ov, nv) -> {
                AppUtils.PasswordCheck c = AppUtils.checkPasswordStrength(nv);
                ruleHint.setText((c.hasMinLength() ? "✓ 8+ chars  " : "○ 8+ chars  ")
                        + (c.hasUpperCase() ? "✓ Uppercase  " : "○ Uppercase  ")
                        + (c.hasNumber() ? "✓ Number  " : "○ Number  ")
                        + (c.hasSpecialChar() ? "✓ Symbol" : "○ Symbol"));
            });

            Button updateBtn = new Button("Update Password →");
            updateBtn.getStyleClass().add("btn-navy");
            updateBtn.setMaxWidth(Double.MAX_VALUE);

            Button cancelBtn = new Button("Cancel");
            cancelBtn.getStyleClass().add("btn-secondary");
            cancelBtn.setMaxWidth(Double.MAX_VALUE);
            cancelBtn.setOnAction(e -> close());

            updateBtn.setOnAction(e -> {
                if (user == null) return;
                banner.setVisible(false);
                banner.setManaged(false);

                if (!newField.getText().equals(confirmField.getText())) {
                    banner.getStyleClass().setAll("error-banner");
                    banner.setText("⚠  New passwords do not match.");
                    banner.setVisible(true);
                    banner.setManaged(true);
                    return;
                }

                updateBtn.setDisable(true);
                nav.runAsync(() -> {
                    try {
                        nav.getAuthService().changePassword(user.getId(), oldField.getText(), newField.getText());
                        return true;
                    } catch (NagrikException ex) {
                        throw new RuntimeException(ex.getMessage(), ex);
                    }
                }, ok -> {
                    updateBtn.setDisable(false);
                    banner.getStyleClass().setAll("success-banner");
                    banner.setText("✓  Password updated successfully!");
                    banner.setVisible(true);
                    banner.setManaged(true);
                    oldField.clear();
                    newField.clear();
                    confirmField.clear();
                }, err -> {
                    updateBtn.setDisable(false);
                    String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                    banner.getStyleClass().setAll("error-banner");
                    banner.setText("⚠  " + msg);
                    banner.setVisible(true);
                    banner.setManaged(true);
                });
            });

            root.getChildren().addAll(
                    title, sub, banner,
                    labeled("Current Password *", oldField),
                    new VBox(4, labeled("New Password *", newField), ruleHint),
                    labeled("Confirm New Password *", confirmField),
                    updateBtn,
                    cancelBtn
            );

            Scene scene = new Scene(root);
            var css = getClass().getResource("/css/styles.css");
            if (css != null) scene.getStylesheets().add(css.toExternalForm());
            setScene(scene);
        }
    }
}
