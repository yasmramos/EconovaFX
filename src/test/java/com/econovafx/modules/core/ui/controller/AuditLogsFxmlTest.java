package com.econovafx.modules.core.ui.controller;

import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the wiring of the audit screen.
 *
 * <p>{@code audit-logs.fxml} and {@code AuditLogsController} were complete but
 * nothing loaded them: no {@code ViewFactory} method, no sidebar button. The
 * audit trail the application writes was therefore unreadable from the UI. The
 * FXML names its fields and handlers by string, so a rename only fails when the
 * page is opened; this test checks the contract without starting the toolkit.
 */
@ExtendWith(TestDatabaseExtension.class)
class AuditLogsFxmlTest {

    private static final Path FXML_ROOT = Path.of("src", "main", "resources", "fxml");

    @Test
    void auditLogsPageExposesTheExpectedControls() throws IOException {
        assertContains("audit-logs.fxml",
                "fx:controller=\"com.econovafx.modules.core.ui.controller.AuditLogsController\"",
                "fx:id=\"userFilter\"", "fx:id=\"operationTypeFilter\"",
                "fx:id=\"startDatePicker\"", "fx:id=\"endDatePicker\"",
                "onAction=\"#handleFilter\"", "onAction=\"#handleClearFilters\"",
                "onAction=\"#handleExport\"",
                "fx:id=\"totalOperationsLabel\"", "fx:id=\"successfulOperationsLabel\"",
                "fx:id=\"failedOperationsLabel\"", "fx:id=\"activeUsersLabel\"",
                "fx:id=\"auditLogsTable\"",
                "fx:id=\"idColumn\"", "fx:id=\"timestampColumn\"", "fx:id=\"usernameColumn\"",
                "fx:id=\"operationTypeColumn\"", "fx:id=\"entityTypeColumn\"",
                "fx:id=\"entityIdColumn\"", "fx:id=\"descriptionColumn\"",
                "fx:id=\"successColumn\"", "fx:id=\"actionsColumn\"",
                "fx:id=\"statusLabel\"", "fx:id=\"lastUpdateLabel\"",
                "styleClass=\"page-header\"", "styleClass=\"page-title\"");
    }

    @Test
    void theSidebarOffersTheAuditPage() throws IOException {
        assertContains("main-view.fxml",
                "fx:id=\"btnAuditoria\"", "onAction=\"#showAuditoria\"");
    }

    private void assertContains(String fxml, String... expected) throws IOException {
        Path file = FXML_ROOT.resolve(fxml);
        assertTrue(Files.exists(file), "missing FXML: " + file);
        String source = Files.readString(file, StandardCharsets.UTF_8);
        for (String needle : expected) {
            assertTrue(source.contains(needle), fxml + " should declare " + needle);
        }
    }
}
