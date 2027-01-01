package com.econovafx;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the height of the tables the pages put on screen.
 *
 * <p>Every page is dropped into the shell's content area, which is as tall as the
 * window. A table that keeps its preferred height - a bare {@code <TableView>}
 * defaults to 400px - stops there and leaves the rest of its card empty, which is
 * what the vouchers, payroll, inventory, costs, assets, closures and backup
 * screens all did. {@code VBox.vgrow="ALWAYS"} is the declaration that hands the
 * leftover space to the table, and the shell only has leftover space to give
 * because {@code MainViewController} keeps the page as tall as the viewport.
 */
class TableFillDisciplineTest {

    private static final Path FXML_ROOT = Path.of("src", "main", "resources");

    @Test
    void everyTableGrowsWithItsPage() throws Exception {
        List<String> offenders = new ArrayList<>();
        int checked = 0;

        try (Stream<Path> files = Files.walk(FXML_ROOT)) {
            for (Path fxml : files.filter(path -> path.toString().endsWith(".fxml")).toList()) {
                for (Element table : tablesIn(fxml)) {
                    checked++;
                    if (table.getAttribute("VBox.vgrow").isEmpty()
                            && table.getAttribute("HBox.vgrow").isEmpty()) {
                        offenders.add(FXML_ROOT.relativize(fxml) + ": <TableView fx:id=\""
                                + table.getAttribute("fx:id") + "\"> keeps its preferred height;"
                                + " give it VBox.vgrow=\"ALWAYS\" so it fills the page");
                    }
                }
            }
        }

        assertTrue(checked > 10, "found only " + checked + " tables; the scan is broken");
        assertTrue(offenders.isEmpty(), String.join(System.lineSeparator(), offenders));
    }

    private static List<Element> tablesIn(Path fxml) throws Exception {
        try (InputStream in = Files.newInputStream(fxml)) {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            NodeList tables = doc.getElementsByTagName("TableView");
            List<Element> found = new ArrayList<>();
            for (int i = 0; i < tables.getLength(); i++) {
                Element table = (Element) tables.item(i);
                // <TableView fx:constant="CONSTRAINED_RESIZE_POLICY"/> sets a column
                // policy, it is not a table.
                Node parent = table.getParentNode();
                if (parent instanceof Element element && "columnResizePolicy".equals(element.getTagName())) {
                    continue;
                }
                found.add(table);
            }
            return found;
        }
    }
}
