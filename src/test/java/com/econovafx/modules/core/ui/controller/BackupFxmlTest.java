package com.econovafx.modules.core.ui.controller;

import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the backup page contract.
 *
 * <p>The page used to be a mock - "Backup Now" only showed an alert and the
 * history table was never filled - so nothing tied the markup to the service.
 * The FXML binds fields and handlers by name; this checks that contract without
 * starting the JavaFX toolkit.
 */
@ExtendWith(TestDatabaseExtension.class)
class BackupFxmlTest {

    private static final Path FXML_ROOT = Path.of("src", "main", "resources", "fxml");

    @Test
    void backupPageExposesTheExpectedControls() throws IOException {
        String source = read("backup.fxml");
        assertContains(source, "backup.fxml",
                "fx:controller=\"com.econovafx.modules.core.ui.controller.BackupController\"",
                "fx:id=\"destinationLabel\"", "fx:id=\"statusLabel\"",
                "fx:id=\"backupTable\"", "fx:id=\"colDate\"", "fx:id=\"colSize\"",
                "fx:id=\"colLocation\"",
                "fx:id=\"btnBackupNow\"", "onAction=\"#handleBackupNow\"",
                "fx:id=\"btnRestoreSelected\"", "onAction=\"#handleRestoreSelected\"",
                "fx:id=\"btnRestoreFile\"", "onAction=\"#handleRestoreFile\"",
                "fx:id=\"btnRefresh\"", "onAction=\"#handleRefresh\"",
                "styleClass=\"page-header\"", "styleClass=\"page-title\"");
        // The service writes a plain SQL dump: there is no log/compression switch
        // to offer, and the mock's two checkboxes pretended there was.
        assertFalse(source.contains("chkIncludeLogs"), "backup.fxml should not offer a log switch");
        assertFalse(source.contains("chkCompress"), "backup.fxml should not offer a compression switch");
    }

    private String read(String fxml) throws IOException {
        Path file = FXML_ROOT.resolve(fxml);
        assertTrue(Files.exists(file), "missing FXML: " + file);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private void assertContains(String source, String fxml, String... expected) {
        for (String needle : expected) {
            assertTrue(source.contains(needle), fxml + " should declare " + needle);
        }
    }
}
