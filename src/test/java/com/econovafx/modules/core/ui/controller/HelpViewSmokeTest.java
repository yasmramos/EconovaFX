package com.econovafx.modules.core.ui.controller;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.config.AppConfig;
import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.core.repository.AuditLogRepository;
import com.econovafx.modules.core.repository.SystemConfigRepository;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.core.service.SystemConfigService;
import com.econovafx.modules.core.service.backup.TenantBackupService;
import io.ebean.DB;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loads the help page and checks it reports the real environment.
 *
 * <p>The page shows the version, the platform, where the database, the backups and
 * the logs live. Those values come from the running application, so a smoke test is
 * the only thing that can prove the labels are filled and not left blank.
 */
@ExtendWith(TestDatabaseExtension.class)
class HelpViewSmokeTest {

    @Test
    void thePageReportsTheRunningEnvironment() throws Exception {
        SystemConfigService configService = new SystemConfigService(
                new SystemConfigRepository(DB.getDefault()),
                new AuditService(new AuditLogRepository(DB.getDefault())),
                new UserContext());
        TenantBackupService backupService = new TenantBackupService();

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            Platform.setImplicitExit(false);
            try {
                FXMLLoader loader = new FXMLLoader(
                        HelpViewSmokeTest.class.getResource("/fxml/help.fxml"));
                loader.setControllerFactory(cls -> new HelpController(backupService, configService));
                Parent root = loader.load();
                assertNotNull(root, "FXML root should not be null");

                Label version = (Label) root.lookup("#versionLabel");
                assertTrue(version.getText().contains(AppConfig.APP_VERSION),
                        "the version label should carry the application version, was: "
                                + version.getText());

                Label database = (Label) root.lookup("#databaseLabel");
                assertTrue(database.getText().contains(AppConfig.DB_PATH),
                        "the database label should carry the configured path, was: "
                                + database.getText());

                Label logs = (Label) root.lookup("#logsLabel");
                assertTrue(logs.getText().endsWith(".econovafx" + java.io.File.separator + "logs"),
                        "the log directory should be reported, was: " + logs.getText());

                Label backup = (Label) root.lookup("#backupLabel");
                assertFalse(backup.getText().isBlank(), "the backup directory should be reported");

                TextArea diagnostics = (TextArea) root.lookup("#diagnosticsArea");
                String text = diagnostics.getText();
                assertTrue(text.contains(AppConfig.APP_NAME), "diagnostics should name the app");
                assertTrue(text.contains("Java "), "diagnostics should report the runtime");
                assertTrue(text.contains(AppConfig.DB_PATH), "diagnostics should report the database");
                assertTrue(text.contains(".econovafx"), "diagnostics should report the log directory");

                Button copy = (Button) root.lookup("#btnCopyDiagnostics");
                copy.fire();
                Label status = (Label) root.lookup("#statusLabel");
                assertFalse(status.getText().isBlank(),
                        "copying should report success or failure instead of staying silent");
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        };

        try {
            Platform.startup(body);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        assertTrue(latch.await(60, TimeUnit.SECONDS), "FXML load timed out");
        if (failure.get() != null) {
            throw new AssertionError("help.fxml failed to load", failure.get());
        }
    }
}
