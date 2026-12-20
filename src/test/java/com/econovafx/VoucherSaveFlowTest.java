package com.econovafx;

import com.econovafx.modules.accounting.controller.ComprobanteFormController;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.ui.util.StyleSheets;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Exercises the real voucher form: add two lines, pick accounts, balance them
 * and press save. The service call is the contract the rest of the module
 * depends on.
 */
@ExtendWith(TestDatabaseExtension.class)
class VoucherSaveFlowTest {

    private static Account account(long id, String code) {
        Account account = new Account(code, "Account " + code, AccountType.ASSET);
        account.setId(id);
        return account;
    }

    @Test
    void savingBalancedLinesCreatesTheTransaction() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Platform.startup(() -> {
            try {
                Platform.setImplicitExit(false);
                Account debit = account(1L, "1");
                Account credit = account(2L, "2");

                AccountService accounts = mock(AccountService.class);
                TransactionService transactions = mock(TransactionService.class);
                when(accounts.getAllAccounts()).thenReturn(List.of(debit, credit));
                when(transactions.createTransaction(any(Transaction.class), anyList()))
                        .thenReturn(new Transaction());

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/comprobante-form.fxml"));
                loader.setControllerFactory(cls ->
                        new ComprobanteFormController(accounts, transactions));
                Parent root = loader.load();
                StyleSheets.apply(root, "/css/dialog-styles.css");

                Stage stage = new Stage();
                stage.setScene(new Scene(root));
                stage.show();
                root.applyCss();
                root.layout();

                Button add = (Button) root.lookup(".btn-success");
                Button save = (Button) root.lookup(".btn-primary");
                assertNotNull(add, "the add-line button should exist");
                assertNotNull(save, "the save button should exist");
                @SuppressWarnings("unchecked")
                TableView<ComprobanteFormController.EntryRow> table =
                        (TableView<ComprobanteFormController.EntryRow>) root.lookup("#entriesTable");
                assertTrue(table.getItems().isEmpty(),
                        "the form must not pre-populate blank rows; it only reserves their space");
                add.fire();
                add.fire();

                assertEquals(2, table.getItems().size(), "two lines should have been added");
                assertEquals("", table.getItems().get(0).getCredit(),
                        "an untouched credit next to a debit must stay blank");
                assertEquals("", table.getItems().get(1).getDebit(),
                        "an untouched debit next to a credit must stay blank");
                assertTrue(table.getColumns().stream().allMatch(column -> column.isVisible()),
                        "SBCTA/SCTRO/ANAL/EPIG must stay visible even without child accounts");
                table.getItems().get(0).setCtaAccount(debit);
                table.getItems().get(0).setDebit("100.00");
                table.getItems().get(1).setCtaAccount(credit);
                table.getItems().get(1).setCredit("100.00");

                ((DatePicker) root.lookup("#datePicker")).setValue(LocalDate.of(2026, 12, 6));
                ((TextField) root.lookup("#descriptionField")).setText("Prueba");

                save.fire();

                ArgumentCaptor<Transaction> transaction = ArgumentCaptor.forClass(Transaction.class);
                @SuppressWarnings("unchecked")
                ArgumentCaptor<List<TransactionService.TransactionEntryData>> entries =
                        ArgumentCaptor.forClass(List.class);
                verify(transactions).createTransaction(transaction.capture(), entries.capture());
                assertEquals("Prueba", transaction.getValue().getDescription());
                assertEquals(LocalDate.of(2026, 12, 6), transaction.getValue().getDate());
                assertEquals("JOURNAL", transaction.getValue().getType());
                assertFalse(transaction.getValue().getIsPosted());
                assertEquals(2, entries.getValue().size());
                assertEquals(debit.getId(), entries.getValue().get(0).getAccountId());
                assertEquals(new BigDecimal("100.00"), entries.getValue().get(0).getDebitAmount());
                assertEquals(credit.getId(), entries.getValue().get(1).getAccountId());
                assertEquals(new BigDecimal("100.00"), entries.getValue().get(1).getCreditAmount());
                assertFalse(entries.getValue().get(0).getDescription().isBlank());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });

        assertTrue(done.await(30, TimeUnit.SECONDS), "the FX flow did not finish");
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
        Platform.exit();
    }
}
