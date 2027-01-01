package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.config.TenantContext;
import com.econovafx.modules.core.service.SystemConfigService;
import com.econovafx.modules.core.service.backup.TenantBackupService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * Backup and restore page.
 *
 * <p>It used to be a mock: "Backup Now" only showed an alert, the restore button
 * only asked for confirmation and did nothing, and the history table was never
 * filled - while the injected {@code TenantBackupService} sat unused. The page
 * now runs the same service the scheduler does, into the directory configured in
 * the system settings.
 */
public class BackupController {

    private static final Logger logger = LoggerFactory.getLogger(BackupController.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final TenantBackupService tenantBackupService;
    private final SystemConfigService systemConfigService;

    @FXML
    private Label destinationLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private Button btnBackupNow;

    @FXML
    private Button btnRestoreSelected;

    @FXML
    private Button btnRestoreFile;

    @FXML
    private Button btnRefresh;

    @FXML
    private TableView<BackupRow> backupTable;

    @FXML
    private TableColumn<BackupRow, String> colDate;

    @FXML
    private TableColumn<BackupRow, String> colSize;

    @FXML
    private TableColumn<BackupRow, String> colLocation;

    public BackupController(TenantBackupService tenantBackupService,
                            SystemConfigService systemConfigService) {
        this.tenantBackupService = tenantBackupService;
        this.systemConfigService = systemConfigService;
    }

    /** One row of the history table. */
    public record BackupRow(String date, String size, String path) {
    }

    @FXML
    public void initialize() {
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().date()));
        colSize.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().size()));
        colLocation.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().path()));
        backupTable.setPlaceholder(new Label("Todavía no hay copias de seguridad"));
        btnRestoreSelected.disableProperty()
                .bind(backupTable.getSelectionModel().selectedItemProperty().isNull());
        destinationLabel.setText(backupDirectory().toString());
        loadHistory();
    }

    @FXML
    private void handleBackupNow() {
        try {
            String created = tenantBackupService.backupCurrentTenant(backupDirectory());
            loadHistory();
            select(created);
            statusLabel.setText("Copia creada: " + Paths.get(created).getFileName());
            show(Alert.AlertType.INFORMATION, "Copia de seguridad creada",
                    "Se creó la copia en:\n" + created);
        } catch (Exception e) {
            logger.error("Could not create the backup", e);
            statusLabel.setText("No se pudo crear la copia");
            show(Alert.AlertType.ERROR, "No se pudo crear la copia", message(e));
        }
    }

    @FXML
    private void handleRestoreSelected() {
        BackupRow selected = backupTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            restore(selected.path());
        }
    }

    @FXML
    private void handleRestoreFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Seleccionar copia de seguridad");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Copias de seguridad", "*.sql"));
        chooser.setInitialDirectory(backupDirectory().toFile());
        java.io.File chosen = chooser.showOpenDialog(backupTable.getScene().getWindow());
        if (chosen != null) {
            restore(chosen.getAbsolutePath());
        }
    }

    @FXML
    private void handleRefresh() {
        loadHistory();
    }

    private void restore(String path) {
        if (!confirmed(path)) {
            return;
        }
        try {
            tenantBackupService.restoreCurrentTenant(path);
            loadHistory();
            statusLabel.setText("Copia restaurada: " + Paths.get(path).getFileName());
            show(Alert.AlertType.INFORMATION, "Restauración completada",
                    "Se restauró la copia:\n" + path + "\n\nReinicie la aplicación si algún dato no se refresca.");
        } catch (Exception e) {
            logger.error("Could not restore {}", path, e);
            statusLabel.setText("No se pudo restaurar la copia");
            show(Alert.AlertType.ERROR, "No se pudo restaurar la copia", message(e));
        }
    }

    /**
     * Asks for confirmation with Cancel as the default button: restoring replaces
     * the current data, so a stray Enter must not run it.
     */
    private boolean confirmed(String path) {
        ButtonType restore = new ButtonType("Restaurar", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Confirmar restauración");
        alert.setHeaderText("Se reemplazarán los datos actuales");
        alert.setContentText("Copia a restaurar:\n" + path
                + "\n\nConviene crear una copia de la situación actual antes de continuar.");
        alert.getButtonTypes().setAll(restore, cancel);
        alert.getDialogPane().lookupButton(restore).setDisable(false);
        Button restoreButton = (Button) alert.getDialogPane().lookupButton(restore);
        restoreButton.setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(cancel)).setDefaultButton(true);
        Optional<ButtonType> answer = alert.showAndWait();
        return answer.isPresent() && answer.get() == restore;
    }

    private void loadHistory() {
        Long tenantId = TenantContext.getCurrentTenantId();
        ObservableList<BackupRow> rows = FXCollections.observableArrayList();
        if (tenantId == null) {
            backupTable.setItems(rows);
            statusLabel.setText("No hay una empresa activa: no se pueden listar copias");
            btnBackupNow.disableProperty().unbind();
            btnBackupNow.setDisable(true);
            return;
        }
        btnBackupNow.setDisable(false);
        List<String> backups = tenantBackupService.listBackups(backupDirectory(), tenantId);
        for (String backup : backups) {
            rows.add(toRow(backup));
        }
        backupTable.setItems(rows);
        statusLabel.setText(rows.isEmpty()
                ? "Todavía no hay copias de seguridad"
                : rows.size() + " copias disponibles");
    }

    private BackupRow toRow(String path) {
        Path file = Paths.get(path);
        String date;
        String size;
        try {
            date = STAMP.format(Files.getLastModifiedTime(file).toInstant()
                    .atZone(ZoneId.systemDefault()));
            size = readableSize(Files.size(file));
        } catch (IOException e) {
            logger.warn("Could not read the metadata of {}", path, e);
            date = "-";
            size = "-";
        }
        return new BackupRow(date, size, path);
    }

    private String readableSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private void select(String path) {
        for (BackupRow row : backupTable.getItems()) {
            if (row.path().equals(path)) {
                backupTable.getSelectionModel().select(row);
                return;
            }
        }
    }

    /** The configured directory, or the service default when it is not set. */
    private Path backupDirectory() {
        String configured = null;
        try {
            var config = systemConfigService.getCurrentConfig();
            configured = config != null ? config.getBackupPath() : null;
        } catch (RuntimeException e) {
            logger.warn("Could not read the backup path from the system configuration", e);
        }
        if (configured == null || configured.isBlank()) {
            return tenantBackupService.defaultDirectory();
        }
        return Paths.get(configured.trim());
    }

    private String message(Exception e) {
        String detail = e.getMessage();
        return detail == null || detail.isBlank() ? e.getClass().getSimpleName() : detail;
    }

    private void show(Alert.AlertType type, String title, String content) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
