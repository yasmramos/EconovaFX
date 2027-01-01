package com.econovafx;

import com.econovafx.modules.core.ui.util.StyleSheets;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The order between the two style layers is what keeps the design system
 * authoritative.
 *
 * <p>TailwindFX paints its palette with fixed hex values; the application's
 * utilities resolve to tokens that flip with the theme. Both define names such as
 * {@code p-4} and {@code text-lg}. At equal specificity the sheet added last
 * wins, so TailwindFX has to come first - otherwise dark mode breaks and the
 * contrast guards, which read the tokens, would be locking values the UI no
 * longer uses.
 */
@ExtendWith(TestDatabaseExtension.class)
class TailwindFxInstallOrderTest {

    @Test
    void tailwindFxIsInstalledBeforeTheDesignSystemSheets() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            Platform.setImplicitExit(false);
            try {
                Scene scene = new Scene(new VBox(), 800, 600);
                StyleSheets.apply(scene);

                int tailwind = indexOf(scene, "tailwindfx");
                int tokens = indexOf(scene, "theme-tokens.css");
                int utilities = indexOf(scene, "utilities.css");

                assertTrue(tailwind >= 0, "the TailwindFX sheet should be installed, got: "
                        + scene.getStylesheets());
                assertTrue(tailwind < tokens,
                        "TailwindFX must come before the tokens, got: " + scene.getStylesheets());
                assertTrue(tailwind < utilities,
                        "TailwindFX must come before utilities.css, got: " + scene.getStylesheets());

                // A utility from the generated sheet is applied by class name.
                Label label = new Label("hola");
                com.econovafx.modules.core.ui.util.TailwindFx.apply(label, "gap-4");
                assertTrue(label.getStyleClass().contains("gap-4"),
                        "applying a TailwindFX utility should add its class, got: "
                                + label.getStyleClass());
                assertNotNull(label.getStyle(), "the node should be usable after styling");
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

        assertTrue(latch.await(60, TimeUnit.SECONDS), "scene setup timed out");
        if (failure.get() != null) {
            throw new AssertionError("TailwindFX is not wired as expected", failure.get());
        }
    }

    private int indexOf(Scene scene, String fragment) {
        for (int i = 0; i < scene.getStylesheets().size(); i++) {
            if (scene.getStylesheets().get(i).contains(fragment)) {
                return i;
            }
        }
        return -1;
    }
}
