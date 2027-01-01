package com.econovafx.modules.core.ui.util;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.controller.MainViewController;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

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
 */
@ExtendWith(TestDatabaseExtension.class)
class PageFitTest extends ApplicationTest {

    /** Every page {@code ViewFactory} drops into the content area. */
    private static final String[] PAGES = {
            "dashboard", "accounts", "transactions", "comprobantes", "third-parties",
            "accounting-periods", "accounting-closures", "inventory", "web-view",
            "financial-reporting", "companies", "users", "profile", "account-class",
            "exchange-rates"
    };

    private static final String[] SCREEN_SHEETS = {
            "/css/main-styles.css",
            "/styles/sidebar.css",
            "/styles/dashboard.css"
    };

    /** A clip under this is the layout's own rounding, not a lost word. */
    private static final double TOLERANCE = 1.0;

    /**
     * Percent-width columns round their widths, and a border adds a pixel on each
     * side, so a child may sit a couple of pixels outside a cell without any of
     * it being clipped. Overflow worth reporting is the kind that hides a column.
     */
    private static final double OVERFLOW_TOLERANCE = 3.0;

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
        for (String page : PAGES) {
            FxToolkit.setupFixture(() -> {
                Parent page_ = showPage(page);
                for (String clip : clippedText(page_)) {
                    offenders.add(page + ": " + clip);
                }
                for (String overflow : overflowingChildren(page_)) {
                    offenders.add(page + ": " + overflow);
                }
            });
        }

        assertTrue(offenders.isEmpty(),
                "these pages cannot fit the workspace at the default window size, so"
                        + " their text is clipped or their content runs past its column:\n  "
                        + String.join("\n  ", offenders));
    }

    // ---------------------------------------------------------------- fixture

    private Parent showPage(String page) {
        try {
            MainViewController shell = new MainViewController(
                    mock(AccountService.class), mock(TransactionService.class), mock(UserService.class));
            FXMLLoader shellLoader = new FXMLLoader(getClass().getResource("/fxml/main-view.fxml"));
            shellLoader.setControllerFactory(type -> shell);
            Parent root = shellLoader.load();

            Scene scene = new Scene(root, 1200, 800);
            StyleSheets.apply(scene, SCREEN_SHEETS);
            stage.setScene(scene);
            stage.show();

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/" + page + ".fxml"));
            loader.setControllerFactory(PageFitTest::controller);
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

    /** Builds a controller by handing every constructor parameter a mock. */
    private static Object controller(Class<?> type) {
        try {
            Constructor<?> constructor = Arrays.stream(type.getDeclaredConstructors())
                    .max(Comparator.comparingInt(Constructor::getParameterCount))
                    .orElseThrow();
            constructor.setAccessible(true);
            Object[] arguments = Arrays.stream(constructor.getParameterTypes())
                    .map(Mockito::mock)
                    .toArray();
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("controller " + type.getSimpleName()
                    + " threw while being built", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot build controller " + type.getSimpleName(), e);
        }
    }

    // ------------------------------------------------------------- assertions

    private static List<String> clippedText(Parent page) {
        List<String> clips = new ArrayList<>();
        forEachNode(page, node -> {
            if (!rendersItsText(node) || !isShowing(node)) {
                return;
            }
            if (node instanceof Label label && label.isWrapText()) {
                // A wrapping label reports the width of its longest line, not the
                // width it needs when it wraps; comparing the two says nothing.
                return;
            }
            Region region = (Region) node;
            double preferred = region.prefWidth(-1);
            if (preferred > 0 && region.getWidth() + TOLERANCE < preferred) {
                clips.add(describe(node) + " is " + round(region.getWidth()) + "px wide but needs "
                        + round(preferred) + "px, so its text is cut");
            }
        });
        return clips;
    }

    private static List<String> overflowingChildren(Parent page) {
        List<String> overflows = new ArrayList<>();
        forEachNode(page, node -> {
            if (!(node instanceof HBox) && !(node instanceof VBox) && !(node instanceof FlowPane)
                    && !(node instanceof TilePane) && !(node instanceof GridPane)) {
                return;
            }
            Region parent = (Region) node;
            for (Node child : ((Pane) node).getChildrenUnmodifiable()) {
                if (!isShowing(child) || child instanceof ScrollPane) {
                    continue;
                }
                // Layout bounds, not boundsInParent: the latter carries the drop
                // shadow's reach, and every card here has a shadow-sm/md that reads
                // as a 4-10px overflow without a pixel of the card being clipped.
                Bounds layout = child.getLayoutBounds();
                double childRight = child.localToParent(
                        new Point2D(layout.getMaxX(), layout.getMinY())).getX();
                if (childRight > parent.getWidth() + OVERFLOW_TOLERANCE) {
                    overflows.add(describe(child) + " is " + round(layout.getWidth())
                            + "px wide in a " + round(parent.getWidth()) + "px "
                            + parent.getClass().getSimpleName() + ", "
                            + round(childRight - parent.getWidth()) + "px past its edge");
                }
            }
        });
        return overflows;
    }

    /**
     * Nodes that show a single run of text a layout can cut. Containers that also
     * carry text - {@code TitledPane}, {@code Tab}, {@code TableColumn} headers -
     * are left out: their title sits next to the arrow or the content, so a
     * two-pixel difference between the node and its preferred width says nothing
     * about the text.
     */
    private static boolean rendersItsText(Node node) {
        return node instanceof Label || node instanceof ButtonBase || node instanceof Hyperlink;
    }

    /** Visible itself and through every ancestor, and attached to the window. */
    private static boolean isShowing(Node node) {
        if (node.getScene() == null) {
            return false;
        }
        for (Node current = node; current != null; current = current.getParent()) {
            if (!current.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static String describe(Node node) {
        String text = node instanceof Labeled labeled && labeled.getText() != null
                ? " '" + labeled.getText() + "'"
                : "";
        String style = node.getStyleClass().isEmpty() ? "" : " ." + node.getStyleClass().get(0);
        return node.getClass().getSimpleName() + style + text;
    }

    private static String round(double value) {
        return String.valueOf(Math.round(value));
    }

    private static void forEachNode(Node node, java.util.function.Consumer<Node> action) {
        action.accept(node);
        if (node instanceof Pane pane) {
            for (Node child : pane.getChildrenUnmodifiable()) {
                forEachNode(child, action);
            }
        } else if (node instanceof ScrollPane scrollPane && scrollPane.getContent() != null) {
            forEachNode(scrollPane.getContent(), action);
        }
    }
}
