package com.econovafx;

import com.econovafx.modules.core.ui.util.StyleSheets;
import io.github.yasmramos.tailwindfx.layout.TwFlexPane;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Flexbox is a pane in TailwindFX ({@link TwFlexPane}), not a generated utility
 * class: the CSS scanner knows nothing about {@code flex}, so the layout part of
 * the library is used from code.
 *
 * <p>This pins the two things the call sites rely on, on the JavaFX version the
 * app actually ships (the library is built against 17): a row lays its children
 * out left to right with {@code gap} honoured, and {@code justify(END)} pushes
 * them to the right edge without a hand-inserted growing spacer.
 */
@ExtendWith(TestDatabaseExtension.class)
class TwFlexPaneLayoutTest {

    private static final double WIDTH = 400;

    @Test
    void aRowWithJustifyEndPushesItsChildrenToTheRightEdge() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            Platform.setImplicitExit(false);
            try {
                Button cancel = new Button("Cancelar");
                Button save = new Button("Guardar");
                TwFlexPane row = TwFlexPane.row()
                        .justify(TwFlexPane.Justify.END)
                        .gap(10);
                row.getChildren().addAll(cancel, save);

                StackPane root = new StackPane(row);
                Scene scene = new Scene(root, WIDTH, 120);
                StyleSheets.apply(scene);
                root.applyCss();
                root.layout();

                double rowWidth = row.getLayoutBounds().getWidth();
                double cancelX = cancel.getBoundsInParent().getMinX();
                double saveX = save.getBoundsInParent().getMinX();
                double saveRight = save.getBoundsInParent().getMaxX();

                assertTrue(rowWidth > 0, "the flex row should be laid out inside the scene");
                assertTrue(cancelX > 0,
                        "justify(END) should push both buttons right, cancel sits at " + cancelX);
                assertTrue(Math.abs(saveX - (cancelX + cancel.getWidth() + 10)) < 1,
                        "gap(10) should separate the buttons, got " + cancelX + " -> " + saveX);
                assertTrue(Math.abs(saveRight - rowWidth) < 1,
                        "the last button should end at the row edge, got " + saveRight
                                + " of " + rowWidth);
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

        assertTrue(latch.await(60, TimeUnit.SECONDS), "layout timed out");
        if (failure.get() != null) {
            throw new AssertionError("TwFlexPane did not lay out as flexbox", failure.get());
        }
    }
}
