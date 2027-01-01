package com.econovafx.modules.core.ui.util;

import io.github.yasmramos.tailwindfx.TwInstall;
import io.github.yasmramos.tailwindfx.TwStyle;
import javafx.scene.Node;
import javafx.scene.Scene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bridge to TailwindFX, the utility-first layer.
 *
 * <p>The application keeps two style layers, and the order between them is the
 * whole point:
 *
 * <ol>
 *   <li><b>TailwindFX</b> goes in <em>first</em>. It brings the utilities the
 *       design system does not have - {@code gap-*}, {@code opacity-*},
 *       {@code h-*}, {@code ring-*} - compiled from the source scan at build
 *       time.</li>
 *   <li><b>The design system</b> goes in after it ({@code theme-tokens} ->
 *       {@code controls} -> screen sheets -> {@code utilities}). At equal
 *       specificity the sheet added last wins, so the app's own classes keep
 *       authority over the names both layers define - and they must, because
 *       TailwindFX paints its palette with fixed hex values while the app's
 *       utilities resolve to tokens that flip with the theme.</li>
 * </ol>
 *
 * <p>So: colours, radii and type sizes stay in {@code utilities.css}; the
 * geometric utilities that it lacks may come from here.
 */
public final class TailwindFx {

    private static final Logger logger = LoggerFactory.getLogger(TailwindFx.class);

    /** Written by the tailwindfx-maven-plugin into target/generated-resources. */
    static final String GENERATED_SHEET = "css/tailwindfx-generated.css";

    private TailwindFx() {
    }

    /**
     * Installs the utility layer on a scene. Call it before the design-system
     * sheets are added, or its base palette will override them.
     *
     * @param scene target scene
     */
    public static void install(Scene scene) {
        if (scene == null) {
            return;
        }
        try {
            if (generatedSheetAvailable()) {
                TwInstall.installGenerated(scene, GENERATED_SHEET);
            } else {
                // A run without the build plugin (an IDE launch of a stale target)
                // still gets the palette and the JIT fallback.
                TwInstall.installBase(scene);
                logger.debug("TailwindFX generated sheet is missing; installed the base palette only");
            }
        } catch (RuntimeException e) {
            logger.warn("TailwindFX could not be installed; the design system still applies", e);
        }
    }

    /** Applies utilities to a node that is built in code rather than in FXML. */
    public static void apply(Node node, String... utilities) {
        TwStyle.apply(node, utilities);
    }

    static boolean generatedSheetAvailable() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader != null && loader.getResource(GENERATED_SHEET) != null) {
            return true;
        }
        return TailwindFx.class.getClassLoader().getResource(GENERATED_SHEET) != null;
    }
}
