package com.econovafx;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the sheets against selectors that name a skin part JavaFX does not
 * create.
 *
 * <p>JavaFX drops a rule whose selector matches nothing without a warning, so a
 * sheet can look like it styles a control while the engine ignores it. The
 * shared sheet had collected several: {@code .date-picker-grid},
 * {@code .month-label} and {@code .year-label} in the calendar popup (the skin
 * builds {@code .calendar-grid} and {@code .spinner-label}), and
 * {@code .increment-button} / {@code .decrement-button} on the spinner (the skin
 * builds {@code .increment-arrow-button} / {@code .decrement-arrow-button}).
 * All five read as working styling, and all five left Modena's default in place.
 */
class StyleSelectorDisciplineTest {

    private static final Path CSS = Path.of("src", "main", "resources", "css");

    /** Class names no JavaFX 21 skin creates at all. */
    private static final Map<String, String> UNKNOWN_CLASSES = new LinkedHashMap<>();

    static {
        UNKNOWN_CLASSES.put("date-picker-grid", "the calendar grid is .calendar-grid");
        UNKNOWN_CLASSES.put("month-label", "the header cell label is .spinner-label");
        UNKNOWN_CLASSES.put("year-label", "the header cell label is .spinner-label");
    }

    /**
     * Class names that exist, but only on another control: {@code .increment-button}
     * is the scroll bar's arrow button, never the spinner's.
     */
    private static final Map<Pattern, String> MISPLACED_CLASSES = Map.of(
            Pattern.compile("(?s)\\.spinner[^,{}]*\\.increment-button(?![-\\w])"),
            "SpinnerSkin builds .increment-arrow-button, not .increment-button",
            Pattern.compile("(?s)\\.spinner[^,{}]*\\.decrement-button(?![-\\w])"),
            "SpinnerSkin builds .decrement-arrow-button, not .decrement-button");

    /** Selectors the fixed controls depend on, so they cannot be renamed away. */
    private static final List<String> REQUIRED_SELECTORS = List.of(
            ".combo-box > .list-cell",
            ".combo-box > .arrow-button > .arrow",
            ".date-picker > .text-field",
            ".date-picker > .arrow-button > .arrow",
            ".spinner > .text-field",
            ".spinner .increment-arrow-button",
            ".date-picker-popup > .calendar-grid",
            ".date-picker-popup .day-name-cell",
            ".date-picker-popup .day-cell.selected");

    @Test
    void noSheetNamesASkinPartThatDoesNotExist() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (Path sheet : sheets()) {
            String css = withoutComments(sheet);
            for (Map.Entry<String, String> unknown : UNKNOWN_CLASSES.entrySet()) {
                Pattern pattern = Pattern.compile("\\." + Pattern.quote(unknown.getKey()) + "(?![-\\w])");
                if (pattern.matcher(css).find()) {
                    offenders.add(sheet.getFileName() + " uses ." + unknown.getKey()
                            + " - " + unknown.getValue());
                }
            }
            for (Map.Entry<Pattern, String> misplaced : MISPLACED_CLASSES.entrySet()) {
                if (misplaced.getKey().matcher(css).find()) {
                    offenders.add(sheet.getFileName() + " - " + misplaced.getValue());
                }
            }
        }
        assertTrue(offenders.isEmpty(), () -> "dead CSS selectors:\n" + String.join("\n", offenders));
    }

    @Test
    void theCompositeControlsStyleTheirRealParts() throws IOException {
        String controls = Files.readString(CSS.resolve("controls.css"));
        List<String> missing = REQUIRED_SELECTORS.stream()
                .filter(selector -> !controls.contains(selector))
                .toList();
        assertTrue(missing.isEmpty(),
                () -> "controls.css no longer styles: " + String.join(", ", missing));
    }

    private static String withoutComments(Path sheet) throws IOException {
        return Files.readString(sheet).replaceAll("(?s)/\\*.*?\\*/", "");
    }

    private static List<Path> sheets() throws IOException {
        try (Stream<Path> files = Files.list(CSS)) {
            return files.filter(file -> file.toString().endsWith(".css")).toList();
        }
    }
}
