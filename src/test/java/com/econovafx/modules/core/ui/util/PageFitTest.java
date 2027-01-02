package com.econovafx.modules.core.ui.util;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.controller.MainViewController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.ArrayList;
import java.util.List;

import static com.econovafx.modules.core.ui.util.LayoutProbe.OVERFLOW_TOLERANCE;
import static com.econovafx.modules.core.ui.util.LayoutProbe.clippedTableHeaders;
import static com.econovafx.modules.core.ui.util.LayoutProbe.clippedText;
import static com.econovafx.modules.core.ui.util.LayoutProbe.overflowingChildren;
import static com.econovafx.modules.core.ui.util.LayoutProbe.round;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Lays every page out inside the real shell and fails when one of them cannot fit.
 *
 * <p>The workspace gives a page 882px at the default 1200px window. A row that
 * needs more than that - a filter bar with a date range, a status picker, a
 * search box and two buttons; a page header carrying a title, a search field and
 * three actions - does not overflow: {@code HBox} hands each child part of the
 * deficit, so labels are cut to an ellipsis and buttons lose the end of their
 * text. Nothing throws and nothing scrolls, which is why these pages shipped
 * looking broken ("Total A...", "Nueva Clasifica...", a "Tipos de Cuenta"
 * heading squeezed into 60px).
 *
 * <p>Two symptoms are checked here, because a layout can fail either way:
 *
 * <ul>
 *   <li>a text-bearing node narrower than its preferred width - a clipped label
 *       or button caption;</li>
 *   <li>a child of a layout pane reaching past the right edge of that pane - a
 *       table or a button row wider than the column it lives in, which is what
 *       cut the last column off at the window edge on the accounts page.</li>
 * </ul>
 *
 * <p>Pages are loaded with mock collaborators: the checks are about layout, and a
 * controller whose services return nothing still builds the same scene graph.
 *
 * <p>Every page is measured at the default 1200x800 window and at the 1024x768
 * minimum {@code App} allows. The minimum is the size that hurts: the workspace
 * drops from 882px to 716px, and the pages that put a title, a date range and
 * four actions on one row lost their captions there while the default size
 * looked fine.
 */
@ExtendWith(TestDatabaseExtension.class)
class PageFitTest extends ApplicationTest {

    /** Every page {@code ViewFactory} drops into the content area. */
    private static final String[] PAGES = {
            "dashboard", "accounts", "transactions", "comprobantes", "third-parties",
            "accounting-periods", "accounting-closures", "inventory", "web-view",
            "financial-reporting", "companies", "users", "profile", "account-class",
            "exchange-rates", "help", "audit-logs", "backup"
    };

    private static final String[] SCREEN_SHEETS = {
            "/css/main-styles.css",
            "/styles/sidebar.css",
            "/styles/dashboard.css"
    };

    /** The default window, and the smallest one {@code App} allows (1024x768). */
    private static final int[][] WINDOWS = {{1200, 800}, {1024, 768}};

    /** {@code main-view.fxml} keeps the rail at a fixed 260px. */
    private static final double SIDEBAR_WIDTH = 260;

    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void disableMotion() {
        // Pages fade and rise when shown; a running translation moves the nodes
        // out from under the measurements below.
        UiMotion.setReducedMotion(true);
    }

    @Test
    void everyPageFitsTheWorkspaceWithoutClippingItsText() throws Exception {
        List<String> offenders = new ArrayList<>();
        for (int[] window : WINDOWS) {
            for (String page : PAGES) {
                FxToolkit.setupFixture(() -> {
                    Parent page_ = showPage(page, window[0], window[1]);
                    String where = page + " at " + window[0] + "x" + window[1] + ": ";
                    for (String clip : clippedText(page_)) {
                        offenders.add(where + clip);
                    }
                    for (String overflow : overflowingChildren(page_)) {
                        offenders.add(where + overflow);
                    }
                    for (String header : clippedTableHeaders(page_)) {
                        offenders.add(where + header);
                    }
                    String wider = shellWiderThanTheWindow(page_, window[0], window[1]);
                    if (wider != null) {
                        offenders.add(where + wider);
                    }
                });
            }
        }

        assertTrue(offenders.isEmpty(),
                "these pages cannot fit the workspace at the default window size, so"
                        + " their text is clipped or their content runs past its column:\n  "
                        + String.join("\n  ", offenders));
    }

    /**
     * The page cannot force the shell past the window edge.
     *
     * <p>A page that cannot shrink below the workspace width makes the whole
     * shell wider than the window: the sidebar stays put and the right-hand end
     * of every row - a page action, the last chart card - is drawn outside the
     * window, where no scroll bar reaches it. The dashboard asked for 766px of
     * chart row, which is exactly the workspace at the 1024 minimum window, so
     * the shell needed 1074px and the app's own minimum cut 50px off it.
     */
    private String shellWiderThanTheWindow(Parent page, int width, int height) {
        Region workspace = (Region) page.getParent();
        double shellWidth = workspace.getWidth() + SIDEBAR_WIDTH;
        if (shellWidth > width + OVERFLOW_TOLERANCE) {
            return "the page needs " + round(workspace.minWidth(-1))
                    + "px of workspace, so the shell is " + round(shellWidth)
                    + "px wide in a " + width + "px window";
        }
        return null;
    }

    // ---------------------------------------------------------------- fixture

    private Parent showPage(String page, int width, int height) {
        try {
            MainViewController shell = new MainViewController(
                    mock(AccountService.class), mock(TransactionService.class), mock(UserService.class));
            FXMLLoader shellLoader = new FXMLLoader(getClass().getResource("/fxml/main-view.fxml"));
            shellLoader.setControllerFactory(type -> shell);
            Parent root = shellLoader.load();

            Scene scene = new Scene(root, width, height);
            StyleSheets.apply(scene, SCREEN_SHEETS);
            stage.setScene(scene);
            stage.show();

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/" + page + ".fxml"));
            loader.setControllerFactory(LayoutProbe::controller);
            Parent node = loader.load();

            StackPane contentArea = (StackPane) root.lookup("#contentArea");
            contentArea.getChildren().setAll(node);

            // The veil the controller drops once the data is in place: it stays up
            // here because the mocked services return nothing, and it covers the
            // page it would otherwise be measured through.
            Node veil = node.lookup("#loadingOverlay");
            if (veil != null) {
                veil.setVisible(false);
                veil.setManaged(false);
            }

            root.applyCss();
            root.layout();
            root.applyCss();
            root.layout();
            return node;
        } catch (Exception e) {
            throw new IllegalStateException("cannot lay out page " + page, e);
        }
    }
}
