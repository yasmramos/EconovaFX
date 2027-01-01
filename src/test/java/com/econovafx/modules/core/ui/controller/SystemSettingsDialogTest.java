package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.accounting.controller.AccountClassController;
import com.econovafx.modules.accounting.controller.AccountFormController;
import com.econovafx.modules.accounting.controller.AccountingClosuresController;
import com.econovafx.modules.accounting.controller.AccountingPeriodsController;
import com.econovafx.modules.accounting.controller.AccountsController;
import com.econovafx.modules.accounting.controller.ComprobantesController;
import com.econovafx.modules.accounting.controller.TransactionEntryController;
import com.econovafx.modules.accounting.controller.TransactionsController;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.AccountingPeriodService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.billing.controller.ThirdPartiesController;
import com.econovafx.modules.billing.controller.ThirdPartyFormController;
import com.econovafx.modules.billing.service.ThirdPartyService;
import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.core.repository.AuditLogRepository;
import com.econovafx.modules.core.repository.SystemConfigRepository;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.core.service.ExportService;
import com.econovafx.modules.core.service.NotificationService;
import com.econovafx.modules.core.service.SystemConfigService;
import io.ebean.DB;
import com.econovafx.modules.core.ui.controller.CompaniesController;
import com.econovafx.modules.core.ui.controller.CompanyFormController;
import com.econovafx.modules.core.ui.controller.DashboardController;
import com.econovafx.modules.core.ui.controller.ExchangeRatesController;
import com.econovafx.modules.core.ui.controller.AuditLogsController;
import com.econovafx.modules.core.ui.controller.BackupController;
import com.econovafx.modules.core.ui.controller.HelpController;
import com.econovafx.modules.core.ui.controller.ProfileController;
import com.econovafx.modules.core.ui.controller.UserFormController;
import com.econovafx.modules.core.ui.controller.UsersController;
import com.econovafx.modules.core.ui.controller.WebViewController;
import com.econovafx.modules.core.ui.view.ViewFactory;
import com.econovafx.modules.inventory.controller.InventoryController;
import com.econovafx.modules.inventory.service.InventoryService;
import com.econovafx.modules.reporting.controller.FinancialReportingViewController;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Guards how the System Settings screen is opened.
 *
 * <p>It used to build a decorated {@link Stage} of its own, so it floated
 * outside the app, survived the shell and added a window title above the
 * header the screen already paints. It is now an in-app modal over the shell,
 * and its header closes that modal instead of hiding a window.
 */
@ExtendWith(TestDatabaseExtension.class)
class SystemSettingsDialogTest {

    @Test
    void settingsOpenInTheShellModalAndCloseThroughIt() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            Stage stage = null;
            try {
                SystemSettingsController settings = new SystemSettingsController();
                settings.systemConfigService = new SystemConfigService(
                        new SystemConfigRepository(DB.getDefault()),
                        new AuditService(new AuditLogRepository(DB.getDefault())),
                        new UserContext());
                settings.notificationService = new NotificationService();
                ViewFactory factory = newFactory(settings);

                // Mirror the shell: main-view.fxml's root is the StackPane the
                // modal overlay is added to.
                StackPane shellRoot = new StackPane();
                shellRoot.getStyleClass().add("web-shell");
                stage = new Stage();
                stage.setScene(new Scene(shellRoot, 1200, 800));
                stage.show();

                factory.loadSystemSettings(stage);

                // Sizes are only known after a layout pass; the modal is
                // non-blocking, so nothing has measured it yet.
                shellRoot.applyCss();
                shellRoot.layout();

                Node overlay = shellRoot.getChildrenUnmodifiable().stream()
                        .filter(node -> node.getStyleClass().contains("modern-overlay"))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError(
                                "system settings must open as an in-app overlay, not a new window"));
                assertTrue(overlay.isVisible(), "the overlay should be showing after opening the screen");

                // The content area is empty until a category is picked, so a
                // content-sized card would collapse; the screen declares its
                // size and the card has to honour it.
                Region card = (Region) ((javafx.scene.Parent) overlay).getChildrenUnmodifiable().get(0);
                assertTrue(card.getWidth() >= 800 && card.getHeight() >= 600,
                        "the settings card must keep a usable size, was "
                                + card.getWidth() + "x" + card.getHeight());

                Button close = (Button) overlay.lookup(".close-button");
                assertNotNull(close, "the settings header should be inside the overlay");
                close.fire();

                assertFalse(overlay.isVisible(), "the header close action must dismiss the overlay");
                assertTrue(stage.isShowing(), "closing the settings dialog must not close the main window");
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                if (stage != null) {
                    stage.close();
                }
                latch.countDown();
            }
        };

        // Another FX test in the same JVM may already have started the toolkit;
        // Platform.startup then throws IllegalStateException, so reuse it instead.
        boolean startedHere = false;
        try {
            Platform.startup(body);
            startedHere = true;
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        assertTrue(latch.await(60, TimeUnit.SECONDS), "settings dialog timed out");
        if (failure.get() != null) {
            throw new AssertionError("system settings dialog did not behave", failure.get());
        }
        if (startedHere) {
            // Leave the toolkit running: another FX test class in this JVM may
            // still need it, and the forked JVM is torn down by surefire.
            Platform.setImplicitExit(false);
        }
    }

    private ViewFactory newFactory(SystemSettingsController systemSettingsController) {
        return new ViewFactory(
                mock(DashboardController.class),
                mock(AccountsController.class),
                mock(TransactionsController.class),
                mock(ThirdPartiesController.class),
                mock(AccountingPeriodsController.class),
                mock(AccountingClosuresController.class),
                mock(AccountClassController.class),
                mock(ExchangeRatesController.class),
                mock(AccountFormController.class),
                mock(ThirdPartyFormController.class),
                mock(TransactionEntryController.class),
                mock(ComprobantesController.class),
                systemSettingsController,
                mock(InventoryController.class),
                mock(WebViewController.class),
                mock(FinancialReportingViewController.class),
                mock(CompaniesController.class),
                mock(UsersController.class),
                mock(CompanyFormController.class),
                mock(UserFormController.class),
                mock(ProfileController.class),
                mock(AuditLogsController.class),
                mock(BackupController.class),
                mock(HelpController.class),
                mock(AccountService.class),
                mock(ThirdPartyService.class),
                mock(TransactionService.class),
                mock(ExportService.class),
                mock(AccountingPeriodService.class),
                mock(InventoryService.class));
    }
}
