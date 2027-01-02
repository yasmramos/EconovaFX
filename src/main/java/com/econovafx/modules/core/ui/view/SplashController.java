package com.econovafx.modules.core.ui.view;

import com.econovafx.modules.core.config.DatabaseConfig;
import com.econovafx.modules.core.config.DatabaseSeeder;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.StackPane;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class SplashController {

    private static final Logger logger = LoggerFactory.getLogger(SplashController.class);

    @FXML
    private StackPane rootPane;

    @FXML
    private ProgressBar progressBar;

    @FXML
    private Label statusLabel;

    @FXML
    private Label versionLabel;

    private Runnable onInitializationComplete;

    public void setOnInitializationComplete(Runnable callback) {
        this.onInitializationComplete = callback;
    }

    @FXML
    public void initialize() {
        versionLabel.setText("EconovaFX v1.0.0");
        progressBar.setProgress(0);
        statusLabel.setText("Iniciando aplicación...");
        
        // Iniciar inicialización en segundo plano
        startInitialization();
    }

    private void startInitialization() {
        // Create a CompletableFuture with timeout support
        CompletableFuture<Void> initializationFuture = CompletableFuture.runAsync(() -> {
            try {
                updateProgress(0.1, "Loading database configuration...");
                logger.info("Starting database initialization...");
                DatabaseConfig.initialize();
                logger.info("Database initialization completed");
                
                updateProgress(0.3, "Verifying database connection...");
                io.ebean.DB.getDefault();
                logger.info("Database connection verified");
                
                updateProgress(0.5, "Seeding reference data...");
                // Seed the reference data of existing companies. A fresh database
                // has no company yet; App shows the first-run assistant after this.
                // NOTE: this controller is created by FXMLLoader before the Avaje Inject
                // scope (AppContext) exists, so an injected seeder would always be
                // null here. The no-arg constructor reads the companies from the
                // master database and writes each company's data to its own one.
                new DatabaseSeeder().seed();
                logger.info("Reference data seeding completed");
                
                updateProgress(0.7, "Loading core modules...");
                Thread.sleep(500); // Small pause to allow rendering
                
                updateProgress(0.9, "Preparing user interface...");
                Thread.sleep(300);
                
                updateProgress(1.0, "Application ready!");
                
                // Small pause before showing the main window
                Thread.sleep(500);
                
                // Hand control back to App, which dissolves the splash window into
                // the login window (see App#showLoginScreen). The dissolve fades the
                // Stage itself, so the gradient is never replaced by the white scene
                // fill the way a fade of the root node used to do.
                javafx.application.Platform.runLater(() -> {
                    try {
                        if (onInitializationComplete != null) {
                            logger.info("Executing initialization complete callback...");
                            onInitializationComplete.run();
                        } else {
                            logger.error("ERROR: onInitializationComplete is null!");
                        }
                    } catch (Exception ex) {
                        logger.error("Error executing callback: " + ex.getMessage(), ex);
                    }
                });
                
            } catch (Exception e) {
                logger.error("Error during initialization: " + e.getMessage(), e);
                logger.error("Full stack trace:", e);
                if (e.getCause() != null) {
                    logger.error("Root cause:", e.getCause());
                }
                // Re-throw so the exceptionally() handler below presents the dialog.
                // Previously the dialog was shown here AND from exceptionally(), so any
                // initialization failure popped up two stacked error dialogs.
                throw new CompletionException(e);
            }
        });
        
        // Add timeout handling (30 seconds max for initialization)
        initializationFuture.orTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .exceptionally(throwable -> {
                Throwable cause = unwrap(throwable);
                logger.error("Initialization timeout or error: " + cause.getMessage(), cause);
                if (cause.getCause() != null) {
                    logger.error("Root cause:", cause.getCause());
                }
                final Exception reported = cause instanceof Exception ex ? ex : new Exception(cause);
                javafx.application.Platform.runLater(() -> {
                    statusLabel.setText("Error: " + reported.getMessage());
                    statusLabel.getStyleClass().add("value-negative");
                    showInitializationErrorDialog(reported);
                });
                return null;
            });
    }

    /** Unwraps CompletionException/ExecutionException so the dialog shows the real cause. */
    private static Throwable unwrap(Throwable t) {
        Throwable cur = t;
        while ((cur instanceof CompletionException || cur instanceof java.util.concurrent.ExecutionException)
                && cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur;
    }
    
    /**
     * Shows an error dialog when initialization fails, offering options to exit or retry.
     * @param ex The exception that caused the failure
     */
    private void showInitializationErrorDialog(Exception ex) {
        try {
            javafx.application.Platform.runLater(() -> {
                try {
                    javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR);
                    alert.setTitle("Initialization Error");
                    alert.setHeaderText("Failed to initialize application");
                    
                    // Include full stack trace in content
                    StringBuilder sb = new StringBuilder();
                    sb.append(ex.getMessage()).append("\n\n");
                    sb.append("Please check your database configuration and try again.\n\n");
                    sb.append("Technical details:\n");
                    for (StackTraceElement element : ex.getStackTrace()) {
                        sb.append("  at ").append(element.toString()).append("\n");
                    }
                    
                    javafx.scene.control.TextArea textArea = new javafx.scene.control.TextArea(sb.toString());
                    textArea.setEditable(false);
                    textArea.setWrapText(true);
                    textArea.setMaxWidth(Double.MAX_VALUE);
                    textArea.setMaxHeight(Double.MAX_VALUE);
                    alert.getDialogPane().setContent(textArea);
                    
                    // Add Exit and Retry buttons
                    javafx.scene.control.ButtonType retryButton = new javafx.scene.control.ButtonType("Retry");
                    javafx.scene.control.ButtonType exitButton = new javafx.scene.control.ButtonType("Exit", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
                    alert.getButtonTypes().setAll(retryButton, exitButton);
                    
                    alert.showAndWait().ifPresent(response -> {
                        if (response == exitButton) {
                            logger.info("User chose to exit after initialization error");
                            javafx.application.Platform.exit();
                        } else if (response == retryButton) {
                            logger.info("User chose to retry initialization");
                            updateProgress(0, "Retrying initialization...");
                            statusLabel.getStyleClass().remove("value-negative");
                            statusLabel.getStyleClass().add("status-label");
                            startInitialization();
                        }
                    });
                } catch (Exception e) {
                    logger.error("Error showing error dialog: " + e.getMessage(), e);
                    // Fallback: just exit
                    javafx.application.Platform.exit();
                }
            });
        } catch (Exception e) {
            logger.error("Failed to show error dialog: " + e.getMessage(), e);
            // Ultimate fallback
            System.exit(1);
        }
    }

    private void updateProgress(double progress, String message) {
        javafx.application.Platform.runLater(() -> {
            progressBar.setProgress(progress);
            statusLabel.setText(message);
        });
    }
}
