package com.econovafx;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * The voucher form is hosted by ModernDialog inside the main scene, which does
 * not load dialog-styles.css. Without applying that sheet at the form root the
 * dialog is transparent. This guard also keeps the form from growing back to
 * the old 1000x700 tablet-sized shell.
 */
@ExtendWith(TestDatabaseExtension.class)
class ComprobanteFormLayoutTest {

    @Test
    void voucherFormFitsADesktopModal() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/fxml/comprobante-form.fxml")) {
            assertNotNull(in, "comprobante-form.fxml");
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            Element root = doc.getDocumentElement();
            double width = Double.parseDouble(root.getAttribute("prefWidth"));
            double height = Double.parseDouble(root.getAttribute("prefHeight"));

            assertTrue(width <= 880, "voucher dialog width " + width + " exceeds 880");
            assertTrue(height <= 760, "voucher dialog height " + height + " exceeds 760");
            assertTrue(root.getAttribute("styleClass").contains("dialog-container"),
                    "the voucher root must keep the dialog-container surface");
        }
    }

    @Test
    void voucherFormFitsTenRowsOfEntries() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/fxml/comprobante-form.fxml")) {
            assertNotNull(in, "comprobante-form.fxml");
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            Element table = findById(doc.getDocumentElement(), "entriesTable");
            assertNotNull(table, "entriesTable must exist in comprobante-form.fxml");
            double minHeight = Double.parseDouble(table.getAttribute("minHeight"));
            // 26px header + 10 rows of 24px + 2px border = 268px.
            assertTrue(minHeight >= 268, "entries table must reserve room for 10 rows, was " + minHeight);
        }
    }

    private static Element findById(Element parent, String id) {
        for (org.w3c.dom.Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e) {
                if (id.equals(e.getAttribute("fx:id"))) {
                    return e;
                }
                Element found = findById(e, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    void voucherDialogAppliesItsStylesheet() throws Exception {
        String source = Files.readString(Path.of("src", "main", "java", "com", "econovafx",
                "modules", "core", "ui", "view", "ViewFactory.java"));
        assertTrue(source.contains("StyleSheets.apply(root, \"/css/dialog-styles.css\")"),
                "showComprobanteFormDialog must apply dialog-styles.css to its root");
    }

    @Test
    void voucherSurfaceAndTableUseTheCompactScale() throws Exception {
        String css = Files.readString(Path.of("src", "main", "resources", "css", "dialog-styles.css"));
        assertTrue(css.contains("-fx-background-color: -popover;"),
                "the dialog surface must be opaque");
        assertTrue(css.contains("-fx-fixed-cell-size: 24;"),
                "voucher rows must have an exact 24px height so ten fit in the viewport");
        assertTrue(css.contains("-fx-cell-size: 24;"),
                "voucher rows should use the compact 24px height");
        assertTrue(css.contains("-fx-font-size: 10px;"),
                "table headers should use the 10px step");
    }
}
