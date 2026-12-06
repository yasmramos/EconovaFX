package com.econovafx.modules.core.ui.controller;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(TestDatabaseExtension.class)
class DashboardFxmlTest {

    @Test
    void quickTransactionFormIsWired() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/fxml/dashboard.fxml")) {
            assertNotNull(in, "dashboard.fxml must be on the classpath");
            String fxml = new String(in.readAllBytes(), StandardCharsets.UTF_8);

            assertTrue(fxml.contains("fx:id=\"quickTransactionType\""),
                    "the quick transaction type combo must exist");
            assertTrue(fxml.contains("fx:id=\"quickDescription\""),
                    "the quick transaction description field must exist");
            assertTrue(fxml.contains("fx:id=\"quickAmount\""),
                    "the quick transaction amount field must exist");
            assertTrue(fxml.contains("fx:id=\"quickAccountSelect\""),
                    "the quick account combo must exist");
            assertTrue(fxml.contains("onAction=\"#createQuickTransaction\""),
                    "the quick transaction button must call the controller");
        }
    }
}
