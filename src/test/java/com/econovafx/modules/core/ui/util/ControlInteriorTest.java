package com.econovafx.modules.core.ui.util;

import com.econovafx.TestDatabaseExtension;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Labeled;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxToolkit;
import org.testfx.framework.junit5.ApplicationTest;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks the interior of the composite controls.
 *
 * <p>A {@code ComboBox}, {@code DatePicker} and {@code Spinner} are frames with
 * a display node inside them. When the sheet put the text inset on the frame
 * instead of on that display node, the inset was paid twice and the value was
 * painted into a ten-pixel band - the glyphs showed only their middle stripe.
 * The {@code DatePicker} editor additionally inherited the {@code .text-field}
 * base rule and painted a second rounded border a pixel inside the frame, and
 * the calendar popup opened as Modena's white sheet because the rules named
 * skin parts that do not exist ({@code .date-picker-grid}, {@code .month-label},
 * {@code .year-label}).
 */
@ExtendWith(TestDatabaseExtension.class)
class ControlInteriorTest extends ApplicationTest {

    private static final Color LIGHT_FOREGROUND = Color.web("#09090b");
    private static final Color LIGHT_MUTED_FOREGROUND = Color.web("#6e6e76");
    private static final Color LIGHT_POPOVER = Color.web("#ffffff");
    private static final Color LIGHT_PRIMARY = Color.web("#18181b");
    private static final Color LIGHT_PRIMARY_FOREGROUND = Color.web("#fafafa");
    private static final Color LIGHT_FAINT = Color.web("#71717a");

    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @Test
    void compositeControlsShowTheirTextAndThemedParts() throws Exception {
        FxToolkit.setupFixture(() -> {
            ComboBox<String> combo = new ComboBox<>();
            combo.getItems().addAll("Efectivo", "Transferencia bancaria");
            combo.setValue("Transferencia bancaria");
            combo.setPrefWidth(220);

            Spinner<Integer> spinner = new Spinner<>(1, 100, 12);
            DatePicker picker = new DatePicker(LocalDate.of(2027, 1, 15));

            VBox root = new VBox(8, combo, spinner, picker);
            Scene scene = new Scene(root, 420, 240);
            StyleSheets.apply(scene);
            boolean restoreDark = ThemeManager.isDark();
            if (restoreDark) {
                ThemeManager.toggle(scene);
            }
            stage.setScene(scene);
            stage.show();
            root.applyCss();
            root.layout();

            assertComboShowsItsValue(combo);
            assertEditorSitsInsideTheFrame(picker);
            assertSpinnerEditorSitsInsideTheFrame(spinner);
            assertCalendarUsesTheTheme(picker);

            if (restoreDark) {
                ThemeManager.toggle(scene);
            }
        });
    }

    private static void assertComboShowsItsValue(ComboBox<String> combo) {
        Region cell = (Region) combo.lookup(".list-cell");
        assertNotNull(cell, "the combo box display cell must resolve");
        assertEquals(LIGHT_FOREGROUND, ((Labeled) cell).getTextFill(),
                "the selected value must use the foreground token");

        Text text = (Text) cell.lookup(".text");
        assertNotNull(text, "the display cell must render its text");
        assertTrue(text.getBoundsInParent().getMinY() >= -0.5,
                "the value is clipped at the top of the display cell: " + text.getBoundsInParent());
        assertTrue(text.getBoundsInParent().getMaxY() <= cell.getHeight() + 0.5,
                "the value is clipped at the bottom of the display cell: "
                        + text.getBoundsInParent() + " in a " + cell.getHeight() + "px cell");
    }

    private static void assertEditorSitsInsideTheFrame(DatePicker picker) {
        TextField editor = picker.getEditor();
        Text painted = (Text) editor.lookup(".text");
        assertNotNull(painted, "the date editor must render its text");
        assertEquals(LIGHT_FOREGROUND, painted.getFill(),
                "the date must use the foreground token");
        assertTrue(paintsNoBackground(editor),
                "the date editor must not paint a second surface inside the frame");
        assertTrue(paintsNoBorder(editor),
                "the date editor must not paint a second border inside the frame");
        assertTrue(editor.getBoundsInParent().getMaxY() <= picker.getHeight() + 0.5,
                "the editor overflows its frame: " + editor.getBoundsInParent()
                        + " in a " + picker.getHeight() + "px picker");
    }

    private static void assertSpinnerEditorSitsInsideTheFrame(Spinner<Integer> spinner) {
        TextField editor = spinner.getEditor();
        assertTrue(paintsNoBackground(editor),
                "the spin editor must not paint a second surface inside the frame");
        assertTrue(paintsNoBorder(editor),
                "the spin editor must not paint a second border inside the frame");
    }

    private static void assertCalendarUsesTheTheme(DatePicker picker) {
        picker.show();
        try {
            Region calendar = popupPart(".date-picker-popup");
            assertNotNull(calendar, "the calendar popup content must resolve");
            calendar.applyCss();
            calendar.layout();

            assertEquals(LIGHT_POPOVER, fillOf(calendar),
                    "the calendar must open on the popover surface, not Modena's sheet");
            assertEquals(LIGHT_MUTED_FOREGROUND,
                    ((Labeled) calendar.lookup(".day-name-cell")).getTextFill(),
                    "the weekday header must use the muted foreground token");
            assertEquals(LIGHT_PRIMARY, fillOf(calendar.lookup(".day-cell.selected")),
                    "the selected day must use the primary fill");

            long currentMonth = 0;
            for (Node node : calendar.lookupAll(".day-cell")) {
                Labeled day = (Labeled) node;
                if (day.getStyleClass().contains("selected")) {
                    assertEquals(LIGHT_PRIMARY_FOREGROUND, day.getTextFill(),
                            "the selected day must use the primary foreground token");
                } else if (day.getStyleClass().contains("previous-month")
                        || day.getStyleClass().contains("next-month")) {
                    assertEquals(LIGHT_FAINT, day.getTextFill(),
                            "a day of another month must be the faint token");
                } else {
                    currentMonth++;
                    assertEquals(LIGHT_FOREGROUND, day.getTextFill(),
                            "a day of the shown month must use the foreground token");
                }
            }
            assertTrue(currentMonth > 0, "the calendar must render the days of the month");
        } finally {
            picker.hide();
        }
    }

    private static Region popupPart(String selector) {
        for (Window window : Window.getWindows()) {
            if (window instanceof PopupWindow popup && popup.isShowing()) {
                Parent content = popup.getScene().getRoot();
                Node found = content.lookup(selector);
                if (found instanceof Region region) {
                    return region;
                }
            }
        }
        return null;
    }

    private static Color fillOf(Node node) {
        Region region = (Region) node;
        assertNotNull(region.getBackground(), "the node paints no background: " + node);
        return (Color) region.getBackground().getFills().get(0).getFill();
    }

    private static boolean paintsNoBackground(Region region) {
        if (region.getBackground() == null) {
            return true;
        }
        return region.getBackground().getFills().stream()
                .allMatch(fill -> fill.getFill() instanceof Color color && color.getOpacity() == 0);
    }

    private static boolean paintsNoBorder(Region region) {
        if (region.getBorder() == null) {
            return true;
        }
        return region.getBorder().getStrokes().stream().allMatch(stroke -> {
            BorderWidths widths = stroke.getWidths();
            boolean invisibleWidth = widths.getTop() == 0 && widths.getRight() == 0
                    && widths.getBottom() == 0 && widths.getLeft() == 0;
            Paint paint = stroke.getTopStroke();
            return invisibleWidth || paint == null
                    || (paint instanceof Color color && color.getOpacity() == 0);
        });
    }
}
