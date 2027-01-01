package com.econovafx.modules.core.ui.controller;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.model.SystemConfiguration;
import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.core.repository.AuditLogRepository;
import com.econovafx.modules.core.repository.SystemConfigRepository;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.core.service.NotificationService;
import com.econovafx.modules.core.service.SystemConfigService;
import io.ebean.DB;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextInputControl;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards that the settings screen reads and writes the real system configuration.
 *
 * <p>The screen used to paint hardcoded demo values and its "Guardar Cambios"
 * button only raised a banner, so the row the rest of the app reads (payroll
 * rates, receivables accounts, backup scheduling) never changed. These tests
 * drive the controls against a real {@link SystemConfigService}.
 */
@ExtendWith(TestDatabaseExtension.class)
class SystemSettingsPersistenceTest {

    /** Window the screen is mounted in; the scroll pane's skin only exists once shown. */
    private static Stage stage;

    @AfterEach
    void closeStage() {
        if (stage == null) {
            return;
        }
        Stage open = stage;
        stage = null;
        onFxThread(() -> {
            open.close();
            return null;
        });
    }

    private static SystemConfigService newService() {
        return new SystemConfigService(new SystemConfigRepository(DB.getDefault()),
                new AuditService(new AuditLogRepository(DB.getDefault())), new UserContext());
    }

    private static void seed(String entityName) {
        SystemConfigService service = newService();
        SystemConfiguration config = service.getCurrentConfig();
        config.setEntityName(entityName);
        config.setEntityNIF("NIF-778899");
        config.setEntityAddress("Calle 23 #456, Vedado");
        service.saveConfig(config);
    }

    @Test
    void showsThePersistedEntityData() {
        seed("Cooperativa La Palma");

        Parent root = onFxThread(() -> load(newController(newService())));

        assertEquals("Cooperativa La Palma", field(root, "#companyNameField").getText());
        assertEquals("NIF-778899", field(root, "#taxIdField").getText());
        assertEquals("Calle 23 #456, Vedado", field(root, "#addressField").getText());
    }

    @Test
    void savingTheEntityPanelWritesTheEditedValues() {
        seed("Cooperativa La Palma");
        SystemConfigService service = newService();

        onFxThread(() -> {
            Parent root = load(newController(service));
            field(root, "#companyNameField").setText("Empresa Editada S.A.");
            saveButton(root).fire();
            return null;
        });

        assertEquals("Empresa Editada S.A.", service.getCurrentConfig().getEntityName());
    }

    @Test
    void aBlankEntityNameIsRejectedAndNothingIsWritten() {
        seed("Cooperativa La Palma");
        SystemConfigService service = newService();

        onFxThread(() -> {
            Parent root = load(newController(service));
            field(root, "#companyNameField").setText("   ");
            saveButton(root).fire();
            return null;
        });

        assertEquals("Cooperativa La Palma", service.getCurrentConfig().getEntityName());
    }

    @Test
    void theBackupPanelWritesTheSchedulingSettings() {
        seed("Cooperativa La Palma");
        SystemConfigService service = newService();

        onFxThread(() -> {
            Parent root = load(newController(service));
            showCategory(root, "Copias de Seguridad");
            field(root, "#backupPathField").setText("/var/backups/econova");
            saveButton(root).fire();
            return null;
        });

        SystemConfiguration saved = service.getCurrentConfig();
        assertEquals("/var/backups/econova", saved.getBackupPath());
    }

    // ---- helpers ----

    private static SystemSettingsController newController(SystemConfigService service) {
        SystemSettingsController controller = new SystemSettingsController();
        controller.systemConfigService = service;
        controller.notificationService = new NotificationService();
        return controller;
    }

    private static Parent load(SystemSettingsController controller) {
        try {
            FXMLLoader loader = new FXMLLoader(SystemSettingsPersistenceTest.class
                    .getResource("/com/econovafx/ui/view/system-settings.fxml"));
            loader.setControllerFactory(cls -> controller);
            Parent root = loader.load();
            stage = new Stage();
            stage.setScene(new Scene(root, 900, 650));
            stage.show();
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static TextInputControl field(Parent root, String id) {
        Node node = root.lookup(id);
        assertNotNull(node, id + " should be in the settings panel");
        return (TextInputControl) node;
    }

    private static Button saveButton(Parent root) {
        for (Node node : root.lookupAll(".button")) {
            if (node instanceof Button button && "Guardar Cambios".equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("the panel should offer a Guardar Cambios button");
    }

    /** Clicks the sidebar entry for {@code category}. */
    private static void showCategory(Parent root, String category) {
        for (Node node : root.lookupAll(".button")) {
            if (node instanceof Button button && category.equals(button.getText())) {
                button.fire();
                return;
            }
        }
        throw new AssertionError("the sidebar should offer " + category);
    }

    private static <T> T onFxThread(Callable<T> body) {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable task = () -> {
            Platform.setImplicitExit(false);
            try {
                result.set(body.call());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        };

        // Another FX test in the same JVM may already have started the toolkit.
        try {
            Platform.startup(task);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(task);
        }

        assertTrue(await(latch), "the JavaFX task timed out");
        if (failure.get() != null) {
            throw new AssertionError("the JavaFX task failed", failure.get());
        }
        return result.get();
    }

    private static boolean await(CountDownLatch latch) {
        try {
            return latch.await(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
