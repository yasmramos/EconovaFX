package com.econovafx;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Locks the desktop density of the shared controls: a 30px base height and
 * 13px type. The previous 36/38/44px values read as mobile-sized on a desktop.
 */
class ControlDensityTest {

    private static final Path CSS = Path.of("src", "main", "resources", "css");

    @Test
    void buttonsUseDesktopHeight() throws IOException {
        String controls = read("controls.css");
        assertTrue(controls.contains("-fx-min-height: 30;"), "base button height");
        assertTrue(controls.contains("-fx-font-size: 13px;"), "base button type");
        assertTrue(controls.contains("-fx-min-height: 26;"), "small button height");
        assertTrue(controls.contains("-fx-min-height: 34;"), "large button height");
        assertFalse(controls.contains("-fx-min-height: 36;"), "no 36px controls left");
    }

    @Test
    void inputsAndTablesUseDesktopDensity() throws IOException {
        String controls = read("controls.css");
        assertTrue(controls.contains("-fx-pref-height: 30;"), "input height");
        assertTrue(controls.contains("-fx-cell-size: 30;"), "table row height");
        assertTrue(controls.contains("-fx-tab-min-height: 30;"), "tab height");
    }

    @Test
    void screenSpecificControlsFollowTheSameScale() throws IOException {
        assertTrue(read("login-styles.css").contains("-fx-min-height: 34;"), "login button");
        assertTrue(read("database-setup.css").contains("-fx-min-height: 30;"), "database fields");
        assertTrue(read("utilities.css").contains("-fx-min-height: 30;"), "search field");
    }

    private static String read(String file) throws IOException {
        return Files.readString(CSS.resolve(file));
    }
}
