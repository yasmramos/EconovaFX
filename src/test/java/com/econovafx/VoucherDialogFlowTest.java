package com.econovafx;

import com.econovafx.modules.accounting.controller.AccountClassController;
import com.econovafx.modules.accounting.controller.AccountFormController;
import com.econovafx.modules.accounting.controller.AccountingClosuresController;
import com.econovafx.modules.accounting.controller.AccountingPeriodsController;
import com.econovafx.modules.accounting.controller.AccountsController;
import com.econovafx.modules.accounting.controller.ComprobantesController;
import com.econovafx.modules.accounting.controller.TransactionEntryController;
import com.econovafx.modules.accounting.controller.TransactionsController;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.AccountingPeriodService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.billing.controller.ThirdPartiesController;
import com.econovafx.modules.billing.controller.ThirdPartyFormController;
import com.econovafx.modules.billing.service.ThirdPartyService;
import com.econovafx.modules.core.service.ExportService;
import com.econovafx.modules.core.ui.controller.DashboardController;
import com.econovafx.modules.core.ui.controller.CompaniesController;
import com.econovafx.modules.core.ui.controller.CompanyFormController;
import com.econovafx.modules.core.ui.controller.ExchangeRatesController;
import com.econovafx.modules.core.ui.controller.AuditLogsController;
import com.econovafx.modules.core.ui.controller.BackupController;
import com.econovafx.modules.core.ui.controller.HelpController;
import com.econovafx.modules.core.ui.controller.ProfileController;
import com.econovafx.modules.core.ui.controller.SystemSettingsController;
import com.econovafx.modules.core.ui.controller.UserFormController;
import com.econovafx.modules.core.ui.controller.UsersController;
import com.econovafx.modules.core.ui.controller.WebViewController;
import com.econovafx.modules.core.ui.util.ModernDialog;
import com.econovafx.modules.core.ui.view.ViewFactory;
import com.econovafx.modules.inventory.controller.InventoryController;
import com.econovafx.modules.inventory.service.InventoryService;
import com.econovafx.modules.reporting.controller.FinancialReportingViewController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * End-to-end headless test for the "New Voucher" button path: loading the
 * comprobantes page, opening the real dialog through ViewFactory, and closing
 * it again.
 *
 * <p>It guards two regressions: the form's missing {@code thirdPartyComboBox}
 * fx:id (the dialog failed to load) and the dialog's close signal, which used
 * to set an {@code ObjectProperty<Void>} from null to null. JavaFX fires no
 * change event for that, so the nested event loop never exited and
 * {@code showComprobanteFormDialog} never returned.
 */
@ExtendWith(TestDatabaseExtension.class)
class VoucherDialogFlowTest {

    @Test
    void newVoucherDialogOpensAndReturnsAfterClose() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicBoolean dialogSeen = new AtomicBoolean(false);

        AccountService accountService = mock(AccountService.class);
        TransactionService transactionService = mock(TransactionService.class);
        ThirdPartyService thirdPartyService = mock(ThirdPartyService.class);
        ExportService exportService = mock(ExportService.class);

        Account account = new Account("1", "Cash", AccountType.ASSET);
        account.setId(1L);
        when(accountService.getAllAccounts()).thenReturn(List.of(account));
        when(thirdPartyService.getAllThirdParties()).thenReturn(List.of());
        when(transactionService.getTransactionsByDateRange(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        Runnable body = () -> {
            try {
                // Keep the toolkit alive after this test so later GUI tests can reuse it.
                Platform.setImplicitExit(false);
                ComprobantesController comprobantes =
                        new ComprobantesController(transactionService, accountService, exportService);

                FXMLLoader loader = new FXMLLoader(
                        VoucherDialogFlowTest.class.getResource("/fxml/comprobantes.fxml"));
                loader.setControllerFactory(cls -> comprobantes);
                Parent page = loader.load();

                StackPane mainRoot = new StackPane(page);
                Stage stage = new Stage();
                stage.setScene(new Scene(mainRoot, 1200, 800));
                stage.show();

                ViewFactory factory = new ViewFactory(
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
                        comprobantes,
                        mock(SystemSettingsController.class),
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
                        accountService,
                        thirdPartyService,
                        transactionService,
                        exportService,
                        mock(AccountingPeriodService.class),
                        mock(InventoryService.class));
                comprobantes.initializeViewFactory(factory);

                // Runs inside the dialog's nested event loop, once the overlay exists.
                Platform.runLater(() -> {
                    try {
                        Node overlay = mainRoot.lookup(".modern-overlay");
                        dialogSeen.set(overlay != null);
                        if (overlay != null) {
                            mainRoot.applyCss();
                            mainRoot.layout();
                            Node card = mainRoot.lookup(".modern-modal-card");
                            assertNotNull(card, "the dialog card should exist");
                            assertTrue(card.getLayoutBounds().getWidth() <= 880.5,
                                    "the card must keep its preferred width, not cover the window");
                            assertTrue(card.getLayoutBounds().getHeight() <= 760.5,
                                    "the card must keep its preferred height, not cover the window");
                            assertNull(mainRoot.lookup(".modern-modal-title"),
                                    "the form paints its own header; ModernDialog must not add a second title");

                            Region formRoot = (Region) mainRoot.lookup(".dialog-container");
                            assertNotNull(formRoot, "the voucher form should keep its dialog-container root");
                            assertNotNull(formRoot.getBackground(),
                                    "the voucher form must paint its own surface, not the scrim");
                            assertNotEquals(Color.TRANSPARENT,
                                    formRoot.getBackground().getFills().get(0).getFill(),
                                    "the voucher form must not be transparent");
                        }
                    } catch (Throwable t) {
                        failure.set(t);
                    } finally {
                        Node overlay = mainRoot.lookup(".modern-overlay");
                        if (overlay != null) {
                            Object handle = overlay.getProperties().get("dialogHandle");
                            if (handle instanceof ModernDialog.DialogHandle dialogHandle) {
                                dialogHandle.close();
                            }
                        }
                    }
                });

                Optional<Transaction> result = factory.showComprobanteFormDialog(null);

                assertNotNull(result, "showComprobanteFormDialog must return after the dialog closes");
                assertTrue(dialogSeen.get(), "the voucher dialog should have been displayed");

                stage.close();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        };

        try {
            Platform.startup(body);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        boolean returned = latch.await(20, TimeUnit.SECONDS);
        if (!returned) {
            // Release a stuck nested event loop so the test JVM can terminate.
            Platform.exit();
        }
        assertTrue(returned, "showComprobanteFormDialog did not return after closing the dialog");
        if (failure.get() != null) {
            throw new AssertionError("the new-voucher dialog flow failed", failure.get());
        }
    }
}
