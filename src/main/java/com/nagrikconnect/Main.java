package com.nagrikconnect;

import com.nagrikconnect.config.DatabaseManager;
import com.nagrikconnect.controller.NavigationController;
import javafx.application.Application;
import javafx.stage.Stage;

/**
 * Application entry point and JavaFX bootstrap for NagrikConnect.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Application.launch(NagrikConnectApp.class, args);
    }

    public static class NagrikConnectApp extends Application {
        @Override
        public void init() {
            DatabaseManager.initializeDatabase();
        }

        @Override
        public void start(Stage primaryStage) {
            new NavigationController(primaryStage).start();
        }
    }
}
