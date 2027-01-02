package com.econovafx.modules.core.ui.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loads the setup wizard so a renamed fx:id or handler fails in CI, and pins the
 * state it must open in.
 *
 * <p>The default suite excludes this test because it starts the JavaFX toolkit.
 */
class SetupWizardFxmlSmokeTest {

    @Test
    void loadsTheSetupWizard() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<Parent> root = new AtomicReference<>();
        AtomicReference<SetupWizardController> controller = new AtomicReference<>();

        runOnFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/fxml/setup-wizard.fxml"));
                root.set(loader.load());
                controller.set(loader.getController());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(20, TimeUnit.SECONDS), "FXML load timed out");
        assertNull(failure.get(), () -> "FXML load failed: " + failure.get());
        assertNotNull(root.get());
        assertNotNull(controller.get());
    }

    @Test
    void opensOnTheDatabaseStepWithTheLocalDefault() throws Exception {
        AtomicReference<Map<String, Object>> named = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        runOnFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/fxml/setup-wizard.fxml"));
                loader.load();
                named.set(loader.getNamespace());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(20, TimeUnit.SECONDS), "FXML load timed out");
        assertNull(failure.get(), () -> "FXML load failed: " + failure.get());

        Map<String, Object> scene = named.get();
        ComboBox<?> type = (ComboBox<?>) scene.get("dbTypeCombo");
        assertNotNull(type, "the database step needs its type selector");
        assertEquals("h2", type.getValue(), "a fresh installation starts on the embedded database");

        VBox h2Box = (VBox) scene.get("h2Box");
        VBox postgresBox = (VBox) scene.get("postgresBox");
        assertTrue(h2Box.isVisible(), "the local database fields must be the ones shown");
        assertFalse(postgresBox.isVisible(), "the PostgreSQL fields start hidden");

        Button back = (Button) scene.get("backButton");
        Button next = (Button) scene.get("nextButton");
        assertTrue(back.isDisabled(), "there is nothing before the first step");
        assertEquals("Siguiente", next.getText());

        // The company and administrator steps are present but not shown yet.
        for (String id : new String[]{"companyNameField", "companyCodeField", "nifField",
                "usernameField", "fullNameField", "passwordField", "confirmPasswordField"}) {
            assertNotNull(scene.get(id), "missing control " + id);
        }
        VBox adminPane = (VBox) scene.get("adminPane");
        assertFalse(adminPane.isVisible(), "the administrator step waits its turn");

        assertNotNull((TextField) scene.get("pgHostField"));
        assertNotNull((PasswordField) scene.get("pgPasswordField"));
        assertNotNull((Label) scene.get("statusLabel"));
    }

    /**
     * Another FX test in the same JVM may already have started the toolkit;
     * {@code Platform.startup} then throws, so reuse it instead.
     */
    private static void runOnFx(Runnable body) {
        try {
            Platform.startup(body);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }
    }
}
