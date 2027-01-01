package com.econovafx;

import io.github.yasmramos.tailwindfx.TwCatalog;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every style class an FXML file asks for has to exist somewhere.
 *
 * <p>JavaFX drops an unknown style class without a word, so a typo - or a class
 * that was never written - leaves the node unstyled and no test notices. This
 * happened: the new backup and help pages used {@code font-mono} and
 * {@code text-muted-foreground}, neither of which existed, and both labels fell
 * back to the default ink.
 *
 * <p>A class is legitimate when one of the application's own sheets defines it
 * or when TailwindFX knows it (its generated stylesheet supplies those at
 * runtime). Anything else fails the build.
 */
class UtilityClassDisciplineTest {

    private static final Path RESOURCES = Path.of("src", "main", "resources");
    private static final Pattern STYLE_CLASS =
            Pattern.compile("styleClass=\"([^\"]+)\"");
    private static final Pattern CSS_CLASS =
            Pattern.compile("\\.([a-zA-Z][a-zA-Z0-9_-]*)");

    @Test
    void everyStyleClassUsedInFxmlIsDefined() throws IOException {
        Set<String> defined = classesDefinedInSheets();
        Set<String> known = new LinkedHashSet<>(TwCatalog.allUtilityClasses());

        Map<String, Set<String>> missing = new TreeMap<>();
        for (Map.Entry<String, Set<String>> use : classesUsedInFxml().entrySet()) {
            String styleClass = use.getKey();
            if (defined.contains(styleClass) || known.contains(styleClass)) {
                continue;
            }
            missing.put(styleClass, use.getValue());
        }

        StringBuilder report = new StringBuilder(
                "FXML asks for style classes that no stylesheet defines and TailwindFX "
                        + "does not know. JavaFX ignores them silently, so the node renders "
                        + "unstyled:\n");
        missing.forEach((styleClass, files) -> report
                .append("  .").append(styleClass).append(" -> ").append(files).append('\n'));

        assertTrue(missing.isEmpty(), report.toString());
    }

    private Set<String> classesDefinedInSheets() throws IOException {
        Set<String> defined = new LinkedHashSet<>();
        try (Stream<Path> paths = Files.walk(RESOURCES)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".css")).toList()) {
                Matcher matcher = CSS_CLASS.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    defined.add(matcher.group(1));
                }
            }
        }
        return defined;
    }

    private Map<String, Set<String>> classesUsedInFxml() throws IOException {
        Map<String, Set<String>> used = new LinkedHashMap<>();
        try (Stream<Path> paths = Files.walk(RESOURCES)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".fxml")).toList()) {
                Matcher matcher = STYLE_CLASS.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    for (String token : matcher.group(1).split("[,\\s]+")) {
                        if (!token.isBlank()) {
                            used.computeIfAbsent(token.trim(), key -> new LinkedHashSet<>())
                                    .add(file.getFileName().toString());
                        }
                    }
                }
            }
        }
        return used;
    }
}
