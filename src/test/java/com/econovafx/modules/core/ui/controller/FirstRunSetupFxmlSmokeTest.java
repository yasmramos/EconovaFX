package com.econovafx.modules.core.ui.controller;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loads the first-run dialog so a renamed fx:id or handler fails in CI.
 * The default suite excludes this test because it starts the JavaFX toolkit.
 */
class FirstRunSetupFxmlSmokeTest {

    @Test
    void loadsTheFirstRunDialog() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<Parent> root = new AtomicReference<>();

        Runnable body = () -> {
            try {
                FXMLLoader loader = new FXMLLoader(
                        getClass().getResource("/fxml/first-run-setup.fxml"));
                root.set(loader.load());
                assertNotNull(loader.getController());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        };

        // Another FX test in the same JVM may already have started the toolkit;
        // Platform.startup then throws IllegalStateException, so reuse it instead.
        try {
            Platform.startup(body);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        assertTrue(latch.await(20, TimeUnit.SECONDS), "FXML load timed out");
        assertNull(failure.get(), () -> "FXML load failed: " + failure.get());
        assertNotNull(root.get());
    }
}
