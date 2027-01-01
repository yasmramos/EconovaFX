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
 * Guards the help page contract.
 *
 * <p>The page used to offer eight hyperlinks - user guide, video tutorials, forum,
 * API reference, bug tracker, a support phone number - and every one of them only
 * opened an alert saying "opening ...". Nothing behind them exists, so this test
 * keeps them from coming back and pins the controls that carry real information.
 */
@ExtendWith(TestDatabaseExtension.class)
class HelpFxmlTest {

    private static final Path HELP = Path.of("src", "main", "resources", "fxml", "help.fxml");

    @Test
    void helpPageExposesTheRealInformationBlocks() throws IOException {
        String source = Files.readString(HELP, StandardCharsets.UTF_8);

        assertContains(source,
                "fx:controller=\"com.econovafx.modules.core.ui.controller.HelpController\"",
                "fx:id=\"appNameLabel\"", "fx:id=\"versionLabel\"", "fx:id=\"runtimeLabel\"",
                "fx:id=\"databaseLabel\"", "fx:id=\"backupLabel\"", "fx:id=\"logsLabel\"",
                "fx:id=\"diagnosticsArea\"", "fx:id=\"statusLabel\"",
                "fx:id=\"btnCopyDiagnostics\"", "onAction=\"#handleCopyDiagnostics\"",
                "fx:id=\"btnCopyPaths\"", "onAction=\"#handleCopyPaths\"",
                "fx:id=\"helpAccordion\"",
                "styleClass=\"page-header\"", "styleClass=\"page-title\"");
    }

    @Test
    void theDeadLinksAreGone() throws IOException {
        String source = Files.readString(HELP, StandardCharsets.UTF_8);

        for (String dead : new String[]{"linkUserGuide", "linkVideoTutorials", "linkFAQ",
                "linkContactSupport", "linkCommunityForum", "linkAPIReference",
                "linkReportBug", "txtSearch", "support@econovafx.com"}) {
            assertFalse(source.contains(dead),
                    "help.fxml should no longer offer the dead entry " + dead);
        }
    }

    private void assertContains(String source, String... expected) {
        for (String needle : expected) {
            assertTrue(source.contains(needle), "help.fxml should declare " + needle);
        }
    }
}
