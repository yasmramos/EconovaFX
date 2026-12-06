package com.econovafx;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * The company and unit pickers are desktop dialogs, not full pages. They used to
 * be 620px tall with 30px paddings and 40px buttons, which looked like a tablet
 * layout on a 1200x800 window. This guard keeps the shell compact.
 */
@ExtendWith(TestDatabaseExtension.class)
class SelectionDialogCompactnessTest {

    @Test
    void companyDialogFitsADesktopModal() throws Exception {
        assertCompact("/fxml/company-selection.fxml", 440, 460);
    }

    @Test
    void unitDialogFitsADesktopModal() throws Exception {
        assertCompact("/fxml/unit-selection.fxml", 420, 440);
    }

    @Test
    void stylesUseTheCompactControlScale() throws Exception {
        String css = read("/css/selection-dialog-styles.css");
        assertTrue(css.contains("-fx-min-width: 40;"), "badge should be 40px");
        assertTrue(css.contains("-fx-min-height: 32;"), "buttons should be 32px tall");
        assertTrue(css.contains("-fx-font-size: 16px;"), "dialog title should use the 16px step");
        assertTrue(css.contains("-fx-padding: 6 10;"), "list rows should use compact padding");
    }

    private void assertCompact(String resource, double maxWidth, double maxHeight) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            Element root = doc.getDocumentElement();
            double width = Double.parseDouble(root.getAttribute("prefWidth"));
            double height = Double.parseDouble(root.getAttribute("prefHeight"));

            assertTrue(width <= maxWidth, resource + " width " + width + " exceeds " + maxWidth);
            assertTrue(height <= maxHeight, resource + " height " + height + " exceeds " + maxHeight);
            assertFalse(doc.getElementsByTagName("padding").getLength() > 0,
                    resource + " must take its padding from the shared stylesheet");
        }
    }

    private String read(String resource) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
