package com.econovafx.modules.core.ui.controller;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.config.TenantContext;
import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.core.model.Company;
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
import javafx.scene.control.TableView;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loads the backup page against a temporary directory.
 *
 * <p>{@link TenantBackupService#backupCurrentTenant} needs the multi-tenant
 * database wiring that only exists in a running application, so the page is
 * driven through a subclass that keeps the real file handling and swaps only the
 * dump step. That is enough to prove the page lists what is on disk, refreshes
 * after a backup and reports the count.
 */
@ExtendWith(TestDatabaseExtension.class)
class BackupViewSmokeTest {

    private static final long TENANT_ID = 7L;

    @Test
    void thePageListsTheCopiesOnDiskAndRefreshesAfterABackup() throws Exception {
        Path directory = Files.createTempDirectory("econovafx-backup-test");
        Files.writeString(directory.resolve("backup_" + TENANT_ID + "_20260101_090000.sql"), "-- old");
        Files.writeString(directory.resolve("backup_" + TENANT_ID + "_20260102_090000.sql"), "-- newer");
        Files.writeString(directory.resolve("backup_99_20260103_090000.sql"), "-- other tenant");
        Files.writeString(directory.resolve("notas.txt"), "ignore me");

        SystemConfigService configService = new SystemConfigService(
                new SystemConfigRepository(DB.getDefault()),
                new AuditService(new AuditLogRepository(DB.getDefault())),
                new UserContext());
        var config = configService.getCurrentConfig();
        String originalBackupPath = config.getBackupPath();
        config.setBackupPath(directory.toString());
        configService.saveConfig(config);

        TenantBackupService service = new DirectoryBackupService(directory);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            Platform.setImplicitExit(false);
            Company company = new Company();
            company.setId(TENANT_ID);
            company.setName("Empresa de prueba");
            // TenantContext is a ThreadLocal and the page resolves the active
            // company on the FX thread, so it has to be set here.
            TenantContext.setCurrentTenant(company);
            try {
                FXMLLoader loader = new FXMLLoader(
                        BackupViewSmokeTest.class.getResource("/fxml/backup.fxml"));
                loader.setControllerFactory(cls -> new BackupController(service, configService));
                Parent root = loader.load();
                assertNotNull(root, "FXML root should not be null");

                @SuppressWarnings("unchecked")
                TableView<BackupController.BackupRow> table =
                        (TableView<BackupController.BackupRow>) root.lookup("#backupTable");
                assertNotNull(table, "the history table should be in the loaded page");
                assertEquals(2, table.getItems().size(),
                        "only the active tenant's .sql copies belong in the table");
                assertTrue(table.getItems().get(0).path().endsWith("20260102_090000.sql"),
                        "the newest copy should be listed first");
                assertTrue(table.getItems().get(0).size().endsWith("B"),
                        "the size column should be filled in");

                Label status = (Label) root.lookup("#statusLabel");
                assertTrue(status.getText().contains("2 copias"),
                        "the status line should count the copies, was: " + status.getText());

                // The button reports through a modal alert, so the check and the
                // dismissal have to run inside that alert's nested event loop.
                Button backupNow = (Button) root.lookup("#btnBackupNow");
                AtomicInteger rowsAfterBackup = new AtomicInteger(-1);
                Platform.runLater(() -> {
                    rowsAfterBackup.set(table.getItems().size());
                    for (Window window : new ArrayList<>(Window.getWindows())) {
                        if (window.isShowing()) {
                            window.hide();
                        }
                    }
                });
                backupNow.fire();
                assertEquals(3, rowsAfterBackup.get(), "a new copy should appear in the table");
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                TenantContext.clear();
                latch.countDown();
            }
        };

        try {
            Platform.startup(body);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        try {
            assertTrue(latch.await(60, TimeUnit.SECONDS), "FXML load timed out");
            if (failure.get() != null) {
                throw new AssertionError("backup.fxml failed to load", failure.get());
            }
        } finally {
            TenantContext.clear();
            deleteTree(directory);
            // The test JVM shares one database, so leave the configuration as it was.
            var restore = configService.getCurrentConfig();
            restore.setBackupPath(originalBackupPath);
            configService.saveConfig(restore);
        }
    }

    /** Real listing, no database dump. */
    private static final class DirectoryBackupService extends TenantBackupService {

        private final Path directory;

        private DirectoryBackupService(Path directory) {
            this.directory = directory;
        }

        @Override
        public Path defaultDirectory() {
            return directory;
        }

        @Override
        public String backupCurrentTenant(Path target) throws IOException, SQLException {
            String name = "backup_" + TENANT_ID + "_20260104_090000.sql";
            Files.writeString(target.resolve(name), "-- fresh copy");
            return target.resolve(name).toAbsolutePath().toString();
        }
    }

    private static void deleteTree(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            List<Path> all = new ArrayList<>(paths.toList());
            all.sort(Comparator.reverseOrder());
            for (Path path : all) {
                Files.deleteIfExists(path);
            }
        }
    }
}
