package com.econovafx;

import com.econovafx.modules.accounting.controller.ComprobanteFormController;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.billing.service.ThirdPartyService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Smoke test for comprobante-form.fxml.
 *
 * <p>initialize() touches every injected field, so an fx:id that exists in the
 * controller but not in the FXML surfaces as a NullPointerException the first
 * time the dialog is opened. {@code thirdPartyComboBox} was in that state: the
 * controller declared it, the FXML did not, and "New Voucher" failed to load.
 */
@ExtendWith(TestDatabaseExtension.class)
class ComprobanteFormFxmlSmokeTest {

    @Test
    void comprobanteFormFxmlLoadsWithoutErrors() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        AccountService accountService = mock(AccountService.class);
        TransactionService transactionService = mock(TransactionService.class);
        ThirdPartyService thirdPartyService = mock(ThirdPartyService.class);

        Account account = new Account("1", "Cash", AccountType.ASSET);
        account.setId(1L);
        when(accountService.getAllAccounts()).thenReturn(List.of(account));
        when(thirdPartyService.getAllThirdParties()).thenReturn(List.of());

        Runnable body = () -> {
            try {
                // Keep the toolkit alive after this test so later GUI tests can reuse it.
                Platform.setImplicitExit(false);
                FXMLLoader loader = new FXMLLoader(
                        ComprobanteFormFxmlSmokeTest.class.getResource("/fxml/comprobante-form.fxml"));
                loader.setControllerFactory(cls ->
                        new ComprobanteFormController(accountService, transactionService, thirdPartyService));
                Parent root = loader.load();

                assertNotNull(root, "FXML root should not be null");
                ComprobanteFormController controller = loader.getController();
                controller.setEditingTransaction(null);

                Stage stage = new Stage();
                stage.setScene(new Scene(root, 900, 700));
                stage.show();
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

        assertTrue(latch.await(30, TimeUnit.SECONDS), "the form should load within 30s");
        if (failure.get() != null) {
            throw new AssertionError("comprobante-form.fxml failed to load", failure.get());
        }
    }
}
