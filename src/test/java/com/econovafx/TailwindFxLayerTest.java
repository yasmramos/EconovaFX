package com.econovafx;

import io.github.yasmramos.tailwindfx.TwCatalog;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the utility layer is really in the build.
 *
 * <p>TailwindFX is wired twice: the Maven plugin scans the sources and writes
 * {@code css/tailwindfx-generated.css}, and the app installs that sheet before
 * its own. If either half breaks - the plugin not running, the resource not
 * copied, a class used in FXML missing from the scan - the utilities the pages
 * ask for simply do nothing, and nothing else in the suite would notice.
 */
class TailwindFxLayerTest {

    private static final String SHEET = "/css/tailwindfx-generated.css";

    @Test
    void theGeneratedSheetIsOnTheClasspath() throws IOException {
        String css = sheet();
        assertTrue(css.contains(".gap-4"),
                "the generated sheet should define the gap utilities the pages use");
        assertTrue(css.contains("-fx-hgap: 16px"), ".gap-4 should map to a 16px grid gap");
        assertTrue(css.contains("-fx-vgap: 16px"), ".gap-4 should map to a 16px grid gap");
    }

    @Test
    void theGapUtilitiesThePagesUseAreKnownToTailwindFx() {
        var catalog = TwCatalog.allUtilityClasses();
        for (String utility : new String[]{"gap-3", "gap-4", "gap-5"}) {
            assertTrue(catalog.contains(utility),
                    "TailwindFX should know " + utility + "; the pages rely on it");
        }
    }

    private String sheet() throws IOException {
        try (InputStream in = getClass().getResourceAsStream(SHEET)) {
            assertNotNull(in, "missing " + SHEET
                    + " - the tailwindfx-maven-plugin should have generated it");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
