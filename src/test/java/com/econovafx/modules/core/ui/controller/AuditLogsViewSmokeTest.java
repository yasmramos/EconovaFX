package com.econovafx.modules.core.ui.controller;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.model.AuditLog;
import com.econovafx.modules.core.repository.AuditLogRepository;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.core.service.NotificationService;
import io.ebean.DB;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loads the audit page against the real database.
 *
 * <p>The page was unreachable before this change, so nothing proved that its
 * {@code fx:id}s match the controller or that {@code initialize()} survives a
 * real query. It now seeds one entry and checks the page shows it.
 */
@ExtendWith(TestDatabaseExtension.class)
class AuditLogsViewSmokeTest {

    @Test
    void theAuditPageListsTheStoredEntries() throws Exception {
        String marker = "Auditoría visible " + System.nanoTime();
        AuditService auditService = new AuditService(new AuditLogRepository(DB.getDefault()));
        auditService.logWithValues("yasmirez", AuditLog.OperationType.CONFIG_CHANGE,
                "SystemConfiguration", 1L, marker, "{\"backupPath\":\"/old\"}", "{\"backupPath\":\"/new\"}");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            Platform.setImplicitExit(false);
            try {
                FXMLLoader loader = new FXMLLoader(
                        AuditLogsViewSmokeTest.class.getResource("/fxml/audit-logs.fxml"));
                loader.setControllerFactory(cls -> new AuditLogsController(auditService,
                        new NotificationService()));
                Parent root = loader.load();
                assertNotNull(root, "FXML root should not be null");

                @SuppressWarnings("unchecked")
                TableView<AuditLog> table = (TableView<AuditLog>) root.lookup("#auditLogsTable");
                assertNotNull(table, "the audit table should be in the loaded page");
                assertTrue(table.getItems().stream()
                                .anyMatch(entry -> marker.equals(entry.getDescription())),
                        "the page should list the entry written to the database");

                Label total = (Label) root.lookup("#totalOperationsLabel");
                assertNotNull(total, "the total counter should be in the loaded page");
                assertEquals(String.valueOf(table.getItems().size()), total.getText());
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
            throw new AssertionError("audit-logs.fxml failed to load", failure.get());
        }
    }
}
