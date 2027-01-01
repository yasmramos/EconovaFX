package com.econovafx.modules.core.ui.controller;

import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the shell's navigation rail against handlers that do not exist.
 *
 * <p>{@code main-view.fxml} binds every button to a method by name
 * ({@code onAction="#showX"}). A rename on either side throws
 * {@code LoadException} the moment the main window opens - after login, with no
 * test covering it. This walks the markup and checks each handler against
 * {@code MainViewController}.
 */
@ExtendWith(TestDatabaseExtension.class)
class MainViewActionsTest {

    private static final Path MAIN_VIEW = Path.of("src", "main", "resources", "fxml", "main-view.fxml");
    private static final Pattern ON_ACTION = Pattern.compile("onAction=\"#(\\w+)\"");

    @Test
    void everySidebarActionResolvesToAControllerMethod() throws IOException {
        String source = Files.readString(MAIN_VIEW, StandardCharsets.UTF_8);
        Set<String> handlers = new LinkedHashSet<>();
        Matcher matcher = ON_ACTION.matcher(source);
        while (matcher.find()) {
            handlers.add(matcher.group(1));
        }

        assertFalse(handlers.isEmpty(), "no onAction handlers found; the scan is broken");

        List<String> missing = new ArrayList<>();
        for (String handler : handlers) {
            Method method = findHandler(handler);
            if (method == null) {
                missing.add(handler);
            }
        }

        assertTrue(missing.isEmpty(),
                "main-view.fxml binds actions MainViewController does not declare: " + missing);
    }

    private Method findHandler(String name) {
        for (Class<?> type = MainViewController.class; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals(name) && method.getParameterCount() == 0) {
                    return method;
                }
            }
        }
        return null;
    }
}
