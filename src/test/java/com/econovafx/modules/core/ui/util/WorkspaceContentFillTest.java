package com.econovafx.modules.core.ui.util;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.accounting.controller.ComprobantesController;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.service.ExportService;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.controller.MainViewController;
import javafx.fxml.FXMLLoader;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Regression guard for the height of the workspace.
 *
 * <p>{@code contentScrollPane} lays its content out at the content's
 * <em>preferred</em> height, so a page whose content is shorter than the window
 * stopped at that height: the vouchers table ended above the status bar and the
 * bottom of the canvas stayed empty. Every table screen had the same gap, because
 * they grow their table with {@code VBox.vgrow="ALWAYS"} - which only has extra
 * space to hand out once the page itself is as tall as the viewport.
 *
 * <p>{@code MainViewController} therefore binds the content's minimum height to
 * the viewport height. A page taller than the window must keep its own height and
 * still scroll, so the binding must not cap it; both directions are checked here.
 */
@ExtendWith(TestDatabaseExtension.class)
class WorkspaceContentFillTest extends ApplicationTest {

    private static final String[] SCREEN_SHEETS = {
            "/css/main-styles.css",
            "/styles/sidebar.css",
            "/styles/dashboard.css"
    };

    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void disableMotion() {
        // The shell fades and rises every page it shows; a running translation
        // would move the table out from under the scene-coordinate assertions.
        UiMotion.setReducedMotion(true);
    }

    @Test
    void voucherTableFillsTheSpaceBelowTheSummaryCards() throws Exception {
        Snapshot snapshot = snapshotOfVouchersPage();

        assertEquals(snapshot.viewportHeight(), snapshot.contentMinHeight(), 1.0,
                "the content area must be at least as tall as the viewport");
        assertEquals(snapshot.viewportHeight() - snapshot.gutterHeight(), snapshot.pageHeight(), 1.0,
                "the voucher page must fill the content area instead of stopping at its preferred height");
        assertTrue(snapshot.tableHeight() > snapshot.tablePrefHeight(),
                "the vouchers table must take the space its page gained, not keep its "
                        + snapshot.tablePrefHeight() + "px preferred height");
        assertEquals(snapshot.cardContentBottom(), snapshot.tableBottom(), 1.5,
                "the vouchers table must end at the bottom of its card; it stops "
                        + Math.round(snapshot.cardContentBottom() - snapshot.tableBottom()) + "px short");
    }

    @Test
    void tallContentStillScrolls() throws Exception {
        Snapshot snapshot = snapshotOfTallPage();

        assertEquals(3000, snapshot.pageHeight(), 1.0,
                "a page taller than the window must keep its own height");
        assertTrue(snapshot.contentHeight() >= 3000,
                "the content area must grow with a tall page instead of being capped at the viewport");
    }

    // ---------------------------------------------------------------- fixture

    /** Scene-coordinate measurements, all taken after the tree has been laid out. */
    private record Snapshot(
            double viewportHeight,
            double contentHeight,
            double contentMinHeight,
            double gutterHeight,
            double pageHeight,
            double tableHeight,
            double tablePrefHeight,
            double tableBottom,
            double cardContentBottom) {
    }

    private Snapshot snapshotOfVouchersPage() throws Exception {
        AtomicReference<Snapshot> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        FxToolkit.setupFixture(() -> {
            try {
                StackPane contentArea = showShell();
                contentArea.getChildren().setAll(loadVouchersPage());

                Region page = (Region) contentArea.getChildren().get(0);
                // The controller veils the page while it queries; the settled
                // screen has the veil unmanaged, so that is the state to measure.
                StackPane veil = (StackPane) page.lookup("#loadingOverlay");
                assertNotNull(veil, "comprobantes.fxml must keep its loading veil");
                veil.setVisible(false);
                veil.setManaged(false);

                TableView<?> table = (TableView<?>) page.lookup("#comprobantesTable");
                assertNotNull(table, "comprobantes.fxml must keep its vouchers table");
                Region card = (Region) table.getParent();

                layoutNow(contentArea);
                ScrollPane scrollPane = scrollPaneOf(contentArea);
                result.set(new Snapshot(
                        scrollPane.getViewportBounds().getHeight(),
                        contentArea.getHeight(),
                        contentArea.getMinHeight(),
                        contentArea.getInsets().getTop() + contentArea.getInsets().getBottom(),
                        page.getHeight(),
                        table.getHeight(),
                        table.prefHeight(-1),
                        layoutRectInScene(table).getMaxY(),
                        layoutRectInScene(card).getMaxY() - card.getInsets().getBottom()));
            } catch (Throwable t) {
                failure.set(t);
            }
        });

        return verified(result.get(), failure.get());
    }

    private Snapshot snapshotOfTallPage() throws Exception {
        AtomicReference<Snapshot> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        FxToolkit.setupFixture(() -> {
            try {
                StackPane contentArea = showShell();

                Region block = new Region();
                block.setMinHeight(3000);
                VBox page = new VBox(block);
                contentArea.getChildren().setAll(page);

                layoutNow(contentArea);

                result.set(new Snapshot(
                        scrollPaneOf(contentArea).getViewportBounds().getHeight(),
                        contentArea.getHeight(),
                        contentArea.getMinHeight(),
                        contentArea.getInsets().getTop() + contentArea.getInsets().getBottom(),
                        page.getHeight(),
                        Double.NaN, Double.NaN, Double.NaN, Double.NaN));
            } catch (Throwable t) {
                failure.set(t);
            }
        });

        return verified(result.get(), failure.get());
    }

    private Snapshot verified(Snapshot snapshot, Throwable failure) {
        if (failure != null) {
            throw new AssertionError("the fixture failed: " + failure, failure);
        }
        assertNotNull(snapshot, "the fixture never ran on the JavaFX thread");
        return snapshot;
    }

    /**
     * Loads the real shell (main-view.fxml driven by MainViewController) into a
     * desktop-sized window and returns its content area.
     */
    private StackPane showShell() throws Exception {
        MainViewController shell = new MainViewController(
                mock(AccountService.class),
                mock(TransactionService.class),
                mock(UserService.class));

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/main-view.fxml"));
        loader.setControllerFactory(type -> shell);
        Parent root = loader.load();

        Scene scene = new Scene(root, 1200, 800);
        StyleSheets.apply(scene, SCREEN_SHEETS);
        stage.setScene(scene);
        stage.show();
        root.applyCss();
        root.layout();

        StackPane contentArea = (StackPane) root.lookup("#contentArea");
        assertNotNull(contentArea, "main-view.fxml must keep its content area");
        return contentArea;
    }

    private Parent loadVouchersPage() throws Exception {
        ComprobantesController pageController = new ComprobantesController(
                mock(TransactionService.class),
                mock(AccountService.class),
                mock(ExportService.class));

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/comprobantes.fxml"));
        loader.setControllerFactory(type -> pageController);
        return loader.load();
    }

    /**
     * The card carries a drop shadow and {@code boundsInLocal} is inflated by it;
     * the layout rectangle is the area the table has to fill.
     */
    private static Bounds layoutRectInScene(Region region) {
        return region.localToScene(new BoundingBox(0, 0, region.getWidth(), region.getHeight()));
    }

    /** The content area lives inside the scroll pane's skin, so it is looked up, not walked to. */
    private ScrollPane scrollPaneOf(StackPane contentArea) {
        ScrollPane scrollPane = (ScrollPane) contentArea.getScene().getRoot().lookup("#contentScrollPane");
        assertNotNull(scrollPane, "main-view.fxml must keep its content scroll pane");
        return scrollPane;
    }

    private void layoutNow(StackPane contentArea) {
        Parent root = contentArea.getScene().getRoot();
        root.applyCss();
        root.layout();
    }
}
