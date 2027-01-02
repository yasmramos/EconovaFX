package com.econovafx.modules.core.ui.util;

import com.econovafx.modules.core.model.SystemConfiguration;
import com.econovafx.modules.core.service.SystemConfigService;
import com.econovafx.modules.core.service.backup.TenantBackupService;
import jakarta.inject.Inject;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.mockito.Mockito;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Measures a laid-out scene graph for the two ways a layout loses content.
 *
 * <p>A row that needs more width than it is given does not overflow: {@code HBox}
 * hands each child part of the deficit, so labels are cut to an ellipsis and
 * buttons lose the end of their text. Nothing throws and nothing scrolls, which
 * is why those screens ship looking broken. A {@code TableView} wider than its
 * card does overflow instead, and the last column is cut off at the window edge.
 * Both are checked here.
 */
final class LayoutProbe {

    /** A clip under this is the layout's own rounding, not a lost word. */
    static final double TOLERANCE = 1.0;

    /**
     * Percent-width columns round their widths, and a border adds a pixel on each
     * side, so a child may sit a couple of pixels outside a cell without any of it
     * being clipped. Overflow worth reporting is the kind that hides a column.
     */
    static final double OVERFLOW_TOLERANCE = 3.0;

    private LayoutProbe() {
    }

    /** Builds a controller by handing every constructor parameter a mock. */
    static Object controller(Class<?> type) {
        return controller(type, LayoutProbe::collaborator);
    }

    /**
     * A mock that answers the way the real service always does.
     *
     * <p>A bare mock returns {@code null} where production never does, and the
     * controller then dereferences it while it initializes: the help page prints
     * the backup directory, so it needs one.
     */
    private static Object collaborator(Class<?> type) {
        Object mock = Mockito.mock(type);
        if (mock instanceof TenantBackupService backup) {
            Mockito.when(backup.defaultDirectory())
                    .thenReturn(Path.of(System.getProperty("java.io.tmpdir"), "econovafx-backups"));
        }
        if (mock instanceof SystemConfigService config) {
            Mockito.when(config.getCurrentConfig()).thenReturn(new SystemConfiguration());
        }
        return mock;
    }

    /**
     * Builds a controller from mocks the caller shaped first.
     *
     * <p>Some controllers ask their services for data while they initialize and
     * react to an empty answer in a way a test cannot get past: the voucher form
     * opens a modal warning when no account exists, and a modal blocks the FX
     * thread until someone dismisses it.
     */
    static Object controller(Class<?> type, Function<Class<?>, Object> collaborators) {
        try {
            Constructor<?> constructor = Arrays.stream(type.getDeclaredConstructors())
                    .max(Comparator.comparingInt(Constructor::getParameterCount))
                    .orElseThrow();
            constructor.setAccessible(true);
            Object[] arguments = Arrays.stream(constructor.getParameterTypes())
                    .map(collaborators)
                    .toArray();
            return injectFields(constructor.newInstance(arguments));
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("controller " + type.getSimpleName()
                    + " threw while being built", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot build controller " + type.getSimpleName(), e);
        }
    }

    /** Text-bearing nodes narrower than the width their own text needs. */
    static List<String> clippedText(Parent root) {
        List<String> clips = new ArrayList<>();
        forEachNode(root, node -> {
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


    /**
     * Table headers whose caption does not fit its column.
     *
     * <p>A {@code TableColumnHeader} sizes its label to the column, so the label's
     * own preferred width already matches the space it was given and the
     * {@link #clippedText} check cannot see the ellipsis. Compare the caption's
     * text width with the room the label actually has instead. A constrained
     * table keeps the <em>proportions</em> of its columns' prefWidths, so a table
     * whose columns sum past the card shrinks every one of them and the longest
     * headers go first.
     */
    static List<String> clippedTableHeaders(Parent root) {
        List<String> clips = new ArrayList<>();
        for (Node node : root.lookupAll(".column-header")) {
            if (!(node instanceof TableColumnHeader header) || !isShowing(header)) {
                continue;
            }
            String caption = header.getTableColumn() == null
                    ? null
                    : header.getTableColumn().getText();
            if (caption == null || caption.isBlank()) {
                continue;
            }
            if (!(header.lookup(".label") instanceof Label label)) {
                continue;
            }
            Text measured = new Text(caption);
            measured.setFont(label.getFont());
            double insets = label.getInsets().getLeft() + label.getInsets().getRight();
            double needed = measured.getLayoutBounds().getWidth() + insets;
            double available = label.getWidth();
            if (needed > available + TOLERANCE) {
                clips.add("table header '" + caption + "' has " + round(available)
                        + "px of column but needs " + round(needed) + "px, so its text is cut");
            }
        }
        return clips;
    }

    /** Children of a layout pane that reach past the pane's right edge. */
    static List<String> overflowingChildren(Parent root) {
        List<String> overflows = new ArrayList<>();
        forEachNode(root, node -> {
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

    static void forEachNode(Node node, Consumer<Node> action) {
        action.accept(node);
        if (node instanceof Pane pane) {
            for (Node child : pane.getChildrenUnmodifiable()) {
                forEachNode(child, action);
            }
        } else if (node instanceof ScrollPane scrollPane && scrollPane.getContent() != null) {
            forEachNode(scrollPane.getContent(), action);
        }
    }

    /**
     * Fills the {@code @Inject} fields the constructor leaves null.
     *
     * <p>Most controllers take their collaborators as constructor arguments, but a
     * few of the FXML-mounted ones (the system settings screen) declare them as
     * injected fields and are built with the implicit no-arg constructor. The
     * loader has nothing to inject there, so a bare load leaves them null and the
     * controller fails inside {@code initialize}, before any layout exists to
     * measure.
     */
    private static Object injectFields(Object controller) {
        for (Class<?> type = controller.getClass(); type != null && type != Object.class;
                type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!field.isAnnotationPresent(Inject.class) || Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    if (field.get(controller) == null) {
                        field.set(controller, collaborator(field.getType()));
                    }
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("cannot inject " + field.getName()
                            + " into " + controller.getClass().getSimpleName(), e);
                }
            }
        }
        return controller;
    }

    /**
     * Nodes that show a single run of text a layout can cut. Containers that also
     * carry text - {@code TitledPane}, {@code Tab}, {@code TableColumn} headers -
     * are left out: their title sits next to the arrow or the content, so a
     * two-pixel difference between the node and its preferred width says nothing
     * about the text.
     */
    static boolean rendersItsText(Node node) {
        return node instanceof Label || node instanceof ButtonBase || node instanceof Hyperlink;
    }

    /** Visible itself and through every ancestor, and attached to the window. */
    static boolean isShowing(Node node) {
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

    static String describe(Node node) {
        String text = node instanceof Labeled labeled && labeled.getText() != null
                ? " '" + labeled.getText() + "'"
                : "";
        String style = node.getStyleClass().isEmpty() ? "" : " ." + node.getStyleClass().get(0);
        return node.getClass().getSimpleName() + style + text;
    }

    static String round(double value) {
        return String.valueOf(Math.round(value));
    }
}
