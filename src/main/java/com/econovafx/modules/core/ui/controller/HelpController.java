package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.config.AppConfig;
import com.econovafx.modules.core.service.SystemConfigService;
import com.econovafx.modules.core.service.backup.TenantBackupService;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Help page.
 *
 * <p>It used to be a wall of dead hyperlinks - user guide, video tutorials, forum,
 * API reference, bug tracker, a support phone number - where every one of them
 * opened an alert saying "opening ...". Nothing behind them exists, so the page now
 * answers the questions a user actually asks of an installed accounting app: which
 * version is this, where is my data, where are the logs, and what does each module
 * do. The diagnostic block can be copied in one click for support.
 */
public class HelpController {

    private static final Logger logger = LoggerFactory.getLogger(HelpController.class);
    private static final Path LOGS_DIRECTORY =
            Paths.get(System.getProperty("user.home"), ".econovafx", "logs");

    private final TenantBackupService tenantBackupService;
    private final SystemConfigService systemConfigService;

    @FXML
    private Label appNameLabel;

    @FXML
    private Label versionLabel;

    @FXML
    private Label runtimeLabel;

    @FXML
    private Label databaseLabel;

    @FXML
    private Label backupLabel;

    @FXML
    private Label logsLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private TextArea diagnosticsArea;

    public HelpController(TenantBackupService tenantBackupService,
                          SystemConfigService systemConfigService) {
        this.tenantBackupService = tenantBackupService;
        this.systemConfigService = systemConfigService;
    }

    @FXML
    public void initialize() {
        appNameLabel.setText(AppConfig.APP_NAME);
        versionLabel.setText("Versión " + AppConfig.APP_VERSION);
        runtimeLabel.setText(String.format("Java %s · %s %s",
                System.getProperty("java.version"),
                System.getProperty("os.name"),
                System.getProperty("os.arch")));
        databaseLabel.setText(String.format("%s · %s", AppConfig.DB_TYPE, databaseLocation()));
        backupLabel.setText(backupDirectory().toString());
        logsLabel.setText(LOGS_DIRECTORY.toString());
        diagnosticsArea.setText(diagnostics());
        statusLabel.setText("");
    }

    @FXML
    private void handleCopyDiagnostics() {
        copy(diagnostics(), "Diagnóstico copiado al portapapeles");
    }

    @FXML
    private void handleCopyPaths() {
        String paths = "Base de datos: " + databaseLocation() + System.lineSeparator()
                + "Copias de seguridad: " + backupDirectory() + System.lineSeparator()
                + "Registros: " + LOGS_DIRECTORY;
        copy(paths, "Rutas copiadas al portapapeles");
    }

    private void copy(String text, String done) {
        try {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
            statusLabel.setText(done);
        } catch (RuntimeException e) {
            logger.warn("Could not reach the clipboard", e);
            statusLabel.setText("No se pudo copiar al portapapeles");
        }
    }

    /** The block a support request needs: versions, platform and where the data lives. */
    private String diagnostics() {
        StringBuilder text = new StringBuilder()
                .append(AppConfig.APP_NAME).append(' ').append(AppConfig.APP_VERSION)
                .append(System.lineSeparator())
                .append("Java ").append(System.getProperty("java.version"))
                .append(" (").append(System.getProperty("java.vendor")).append(')')
                .append(System.lineSeparator())
                .append("Sistema ").append(System.getProperty("os.name")).append(' ')
                .append(System.getProperty("os.version")).append(' ')
                .append(System.getProperty("os.arch"))
                .append(System.lineSeparator())
                .append("Base de datos ").append(AppConfig.DB_TYPE)
                .append(" (").append(databaseLocation()).append(')')
                .append(System.lineSeparator())
                .append("Copias de seguridad ").append(backupDirectory())
                .append(System.lineSeparator())
                .append("Registros ").append(LOGS_DIRECTORY);
        Path crashLog = LOGS_DIRECTORY.resolve("startup-crash.log");
        if (Files.exists(crashLog)) {
            text.append(System.lineSeparator())
                    .append("Último fallo de arranque ").append(crashLog);
        }
        return text.toString();
    }

    /**
     * What to show as "where the data lives": the master URL on PostgreSQL, and the
     * data directory on the embedded H2. The path was shown in both cases, so a
     * PostgreSQL installation displayed {@code ./db/master}, a local file it does
     * not use.
     */
    private static String databaseLocation() {
        return AppConfig.isPostgres() ? AppConfig.MASTER_DB_URL : AppConfig.DB_PATH;
    }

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
}
