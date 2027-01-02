package com.econovafx.modules.core.ui.util;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.core.i18n.I18nManager;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.service.AccountService;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.util.WaitForAsyncUtils;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.ArrayList;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static com.econovafx.modules.core.ui.util.LayoutProbe.clippedText;
import static com.econovafx.modules.core.ui.util.LayoutProbe.overflowingChildren;
import static com.econovafx.modules.core.ui.util.LayoutProbe.round;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lays every dialog and form out at the size its host gives it and fails when one
 * of them cannot fit.
 *
 * <p>Dialogs are not laid out by the shell, so {@code PageFitTest} never sees
 * them, and a dialog is the one surface with no escape hatch: it is a fixed
 * {@code Stage} or a card in the middle of the window, with no scroll bar and no
 * resize handle that helps a caption. Two hosts exist and each sizes the content
 * differently:
 *
 * <ul>
 *   <li>its own undecorated {@code Stage}, which takes the content's preferred
 *       size ({@code transaction-entry}, the company/user/account forms, the
 *       first-run and database setup wizards);</li>
 *   <li>{@code ModernDialog}, which floors small content at 550x450 and otherwise
 *       keeps its preferred size (the voucher and third-party forms, the company
 *       and unit pickers, both inventory forms).</li>
 * </ul>
 *
 * <p>{@code system-settings.fxml} takes its services as {@code @Inject} fields
 * rather than constructor arguments, so {@code LayoutProbe} fills those in for
 * the loader; it is the one screen whose own sheet has to be applied here to
 * measure it at the size {@code ModernDialog} gives it.
 */
@ExtendWith(TestDatabaseExtension.class)
class DialogFitTest extends ApplicationTest {

    /** Who hosts the dialog, and therefore how wide the content is drawn. */
    private enum Host {
        OWN_STAGE, MODERN_DIALOG
    }

    /** {@code sheets} are the extra style sheets its host applies to the content. */
    private record Dialog(String resource, String name, Host host, String... sheets) {
    }

    private static final List<Dialog> DIALOGS = List.of(
            new Dialog("/fxml/transaction-entry.fxml", "transaction-entry", Host.OWN_STAGE),
            new Dialog("/fxml/account-form.fxml", "account-form", Host.OWN_STAGE),
            new Dialog("/fxml/company-form.fxml", "company-form", Host.OWN_STAGE),
            new Dialog("/fxml/user-form.fxml", "user-form", Host.OWN_STAGE),
            new Dialog("/fxml/database-setup.fxml", "database-setup", Host.OWN_STAGE),
            new Dialog("/fxml/first-run-setup.fxml", "first-run-setup", Host.OWN_STAGE),
            new Dialog("/fxml/login-view.fxml", "login-view", Host.OWN_STAGE),
            new Dialog("/fxml/comprobante-form.fxml", "comprobante-form", Host.MODERN_DIALOG),
            new Dialog("/fxml/third-party-form.fxml", "third-party-form", Host.MODERN_DIALOG),
            new Dialog("/fxml/company-selection.fxml", "company-selection", Host.MODERN_DIALOG),
            new Dialog("/fxml/unit-selection.fxml", "unit-selection", Host.MODERN_DIALOG),
            new Dialog("/com/econovafx/modules/inventory/ui/inventory-item-form.fxml",
                    "inventory-item-form", Host.MODERN_DIALOG),
            new Dialog("/com/econovafx/modules/inventory/ui/inventory-movement-form.fxml",
                    "inventory-movement-form", Host.MODERN_DIALOG),
            new Dialog("/com/econovafx/ui/view/system-settings.fxml", "system-settings",
                    Host.MODERN_DIALOG, "/com/econovafx/ui/css/system-settings.css"));

    /** {@code ModernDialog.createModalCard} floors content smaller than this. */
    private static final double MODAL_MIN_WIDTH = 550;
    private static final double MODAL_MIN_HEIGHT = 450;

    /** The smallest window {@code App} allows; a dialog taller than it cannot be used. */
    private static final int SCREEN_WIDTH = 1024;
    private static final int SCREEN_HEIGHT = 768;

    /** {@code waitForAsyncFx} takes milliseconds. */
    private static final int TIMEOUT_MILLIS = 120_000;

    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
    }

    @BeforeEach
    void disableMotion() {
        UiMotion.setReducedMotion(true);
    }

    @Test
    void everyDialogFitsItsHostWithoutClippingItsText() throws Exception {
        List<String> offenders = new ArrayList<>();
        for (Dialog dialog : DIALOGS) {
            // Measured on the FX thread directly: a dialog takes a couple of
            // seconds to style and lay out, and the fixture helper gives up after
            // thirty.
            offenders.addAll(WaitForAsyncUtils.waitForAsyncFx(TIMEOUT_MILLIS,
                    () -> measure(dialog)));
        }

        assertTrue(offenders.isEmpty(),
                "these dialogs cannot show their own content at the size their host gives"
                        + " them, so their captions are cut or their form runs off the screen:\n  "
                        + String.join("\n  ", offenders));
    }

    /**
     * The voucher form warns with a modal alert when the account list is empty,
     * and a modal blocks the FX thread until it is dismissed.
     */
    private static Object controller(Class<?> type) {
        return LayoutProbe.controller(type, parameter -> {
            Object collaborator = mock(parameter);
            if (collaborator instanceof AccountService accounts) {
                when(accounts.getAllAccounts()).thenReturn(List.of(
                        new Account("1", "Activos", AccountType.ASSET),
                        new Account("2", "Pasivos", AccountType.LIABILITY)));
            }
            return collaborator;
        });
    }

    /** What the dialog gets wrong, or an empty list when it fits. */
    private List<String> measure(Dialog dialog) {
        Parent root = show(dialog);
        String where = dialog.name() + ": ";
        List<String> offenders = new ArrayList<>();
        for (String clip : clippedText(root)) {
            offenders.add(where + clip);
        }
        for (String overflow : overflowingChildren(root)) {
            offenders.add(where + overflow);
        }
        Region region = (Region) root;
        if (region.getWidth() > SCREEN_WIDTH) {
            offenders.add(where + "the dialog is " + round(region.getWidth())
                    + "px wide, more than the " + SCREEN_WIDTH + "px window it opens in");
        }
        if (region.getHeight() > SCREEN_HEIGHT) {
            offenders.add(where + "the dialog is " + round(region.getHeight())
                    + "px tall, more than the " + SCREEN_HEIGHT
                    + "px screen it opens on, so its last row is unreachable");
        }
        return offenders;
    }

    /** The dialog sheet every host applies, then whatever the screen brings itself. */
    private static String[] sheetsOf(Dialog dialog) {
        String[] sheets = new String[dialog.sheets().length + 1];
        sheets[0] = "/css/dialog-styles.css";
        System.arraycopy(dialog.sheets(), 0, sheets, 1, dialog.sheets().length);
        return sheets;
    }

    /** Loads a dialog and lays it out the way its host does. */
    private Parent show(Dialog dialog) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(dialog.resource()));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(DialogFitTest::controller);
            Parent root = loader.load();

            if (dialog.host() == Host.MODERN_DIALOG) {
                // Same floors as ModernDialog.createModalCard, applied before the
                // scene measures the content.
                Region region = (Region) root;
                if (region.prefWidth(-1) < MODAL_MIN_WIDTH) {
                    region.setPrefWidth(MODAL_MIN_WIDTH);
                }
                if (region.prefHeight(-1) < MODAL_MIN_HEIGHT) {
                    region.setPrefHeight(MODAL_MIN_HEIGHT);
                }
            }

            Scene scene = new Scene(root);
            StyleSheets.apply(scene, sheetsOf(dialog));
            stage.setScene(scene);
            stage.show();
            // The host sizes the window to the content with the sheets already in
            // place; measuring the pre-stylesheet size squeezes every dialog.
            stage.sizeToScene();

            root.applyCss();
            root.layout();
            root.applyCss();
            root.layout();
            return root;
        } catch (Exception e) {
            throw new IllegalStateException("cannot lay out dialog " + dialog.name(), e);
        }
    }
}
