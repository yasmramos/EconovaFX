package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.config.AppConfig;
import com.econovafx.modules.core.config.DatabaseChoice;
import com.econovafx.modules.core.config.DatabaseSetupSupport;
import com.econovafx.modules.core.config.DatabaseTypes;
import com.econovafx.modules.core.ui.util.ErrorState;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import javafx.scene.input.MouseEvent;

/**
 * The database assistant opened from Settings, to change the database of a running
 * installation.
 *
 * <p>First run uses the wizard in the main window instead; both build the
 * configuration through {@link DatabaseChoice} so they cannot write different files.
 */
public class DatabaseSetupController {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseSetupController.class);

    @FXML
    private VBox root;

    @FXML
    private ComboBox<String> dbTypeCombo;

    // PostgreSQL fields
    @FXML
    private TextField pgHostField;
    @FXML
    private TextField pgPortField;
    @FXML
    private TextField pgDatabaseField;
    @FXML
    private TextField pgUserField;
    @FXML
    private PasswordField pgPasswordField;
    @FXML
    private ComboBox<String> pgSslModeCombo;

    @FXML
    private Button testButton;
    @FXML
    private Button saveButton;
    @FXML
    private Button cancelButton;

    @FXML
    private Label statusLabel;

    private Stage dialogStage;
    private boolean saved = false;
    private Path savedConfigPath;
    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    public void initialize() {
        dbTypeCombo.getItems().addAll("h2", "postgresql");
        pgSslModeCombo.getItems().addAll("disable", "allow", "prefer", "require", "verify-ca", "verify-full");

        // Show what the application is running on, not a hard-coded default: the
        // assistant used to open on "h2" and the H2 fields even on an installation
        // already connected to PostgreSQL, so saving it again silently moved the
        // data back to a local file.
        dbTypeCombo.setValue(AppConfig.isPostgres() ? "postgresql" : "h2");
        pgHostField.setText(AppConfig.POSTGRES_HOST);
        pgPortField.setText(String.valueOf(AppConfig.POSTGRES_PORT));
        pgDatabaseField.setText(AppConfig.POSTGRES_DATABASE);
        pgUserField.setText(AppConfig.POSTGRES_USERNAME);
        pgSslModeCombo.setValue(AppConfig.POSTGRES_SSLMODE);
        pgPasswordField.setPromptText("sin cambios");
        statusLabel.setText("En uso: " + AppConfig.DB_TYPE + " · " + AppConfig.MASTER_DB_URL);

        // Toggle visibility based on DB type
        dbTypeCombo.setOnAction(e -> updateFieldsVisibility());
        updateFieldsVisibility();

        testButton.setOnAction(e -> testConnection());
        saveButton.setOnAction(e -> saveAndClose());
        cancelButton.setOnAction(e -> { saved = false; dialogStage.close(); });

        root.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if (dialogStage != null) {
                dragOffsetX = event.getScreenX() - dialogStage.getX();
                dragOffsetY = event.getScreenY() - dialogStage.getY();
            }
        });
        root.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> {
            if (dialogStage != null) {
                dialogStage.setX(event.getScreenX() - dragOffsetX);
                dialogStage.setY(event.getScreenY() - dragOffsetY);
            }
        });
    }

    private void updateFieldsVisibility() {
        boolean isPg = "postgresql".equalsIgnoreCase(dbTypeCombo.getValue());
        pgHostField.setDisable(!isPg);
        pgPortField.setDisable(!isPg);
        pgDatabaseField.setDisable(!isPg);
        pgUserField.setDisable(!isPg);
        pgPasswordField.setDisable(!isPg);
        pgSslModeCombo.setDisable(!isPg);
    }

    public void setDialogStage(Stage stage) {
        this.dialogStage = stage;
    }

    public boolean isSaved() {
        return saved;
    }

    public Path getSavedConfigPath() {
        return savedConfigPath;
    }

    private void testConnection() {
        statusLabel.setText("Probando conexión...");
        ErrorState.setError(statusLabel, false);
        ErrorState.setWarning(statusLabel, false);
        DatabaseChoice choice;
        try {
            choice = currentChoice().validated();
        } catch (IllegalArgumentException ex) {
            statusLabel.setText(ex.getMessage());
            ErrorState.setWarning(statusLabel, true);
            return;
        }
        try {
            DatabaseSetupSupport.testConnection(choice);
            statusLabel.setText(choice.isPostgres()
                    ? "Conexión exitosa a PostgreSQL"
                    : "Conexión exitosa a H2");
        } catch (Exception ex) {
            logger.warn("Connection test failed", ex);
            statusLabel.setText("Error: " + ex.getMessage());
            ErrorState.setError(statusLabel, true);
        }
    }

    private void saveAndClose() {
        statusLabel.setText("Validando y guardando configuración...");
        ErrorState.setError(statusLabel, false);
        ErrorState.setWarning(statusLabel, false);
        try {
            DatabaseChoice choice = currentChoice();
            savedConfigPath = DatabaseSetupSupport.save(choice);
            this.saved = true;
            statusLabel.setText("Configuración guardada exitosamente");
            dialogStage.close();
        } catch (IllegalArgumentException ex) {
            logger.warn("Invalid database configuration: {}", ex.getMessage());
            statusLabel.setText(ex.getMessage());
            ErrorState.setWarning(statusLabel, true);
        } catch (Exception ex) {
            logger.error("Failed to save configuration", ex);
            statusLabel.setText("Error al guardar: " + ex.getMessage());
            ErrorState.setError(statusLabel, true);
        }
    }

    @FXML
    private void cancel() {
        saved = false;
        dialogStage.close();
    }

    /**
     * The dialog is opened from Settings, where the application is already running:
     * an empty password field keeps the configured one instead of erasing it.
     */
    private DatabaseChoice currentChoice() {
        if (!DatabaseTypes.isPostgres(dbTypeCombo.getValue())) {
            return DatabaseChoice.h2();
        }
        String password = pgPasswordField.getText() == null || pgPasswordField.getText().isBlank()
                ? AppConfig.POSTGRES_PASSWORD
                : pgPasswordField.getText();
        return DatabaseChoice.postgres(pgHostField.getText(), pgPortField.getText(),
                pgDatabaseField.getText(), pgUserField.getText(), password,
                pgSslModeCombo.getValue());
    }
}
