package com.econovafx.modules.accounting.service;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionStatus;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.repository.DocumentSequenceRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import com.econovafx.modules.core.repository.AuditLogRepository;
import com.econovafx.modules.core.service.AuditService;
import io.ebean.DB;
import io.ebean.Database;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * Regression test for the real voucher creation path used by the form:
 * accounts, transaction header, entries, numbering and persistence.
 */
@ExtendWith(TestDatabaseExtension.class)
class VoucherCreationIntegrationTest {

    private AccountRepository accountRepository;
    private TransactionRepository transactionRepository;
    private TransactionService transactionService;

    /** Voucher numbers carry the year the voucher is created in, not the date it covers. */
    private static String number(int sequence) {
        return String.format("TXN-%d-%06d", LocalDate.now().getYear(), sequence);
    }

    @BeforeEach
    void setUp() {
        Database db = DB.getDefault();
        accountRepository = new AccountRepository(db);
        transactionRepository = new TransactionRepository(db);
        transactionService = new TransactionService(
                transactionRepository,
                accountRepository,
                new AuditService(new AuditLogRepository(db)),
                mock(AccountingPeriodService.class),
                null,
                new DocumentSequenceRepository(db));

        db.sqlUpdate("SET REFERENTIAL_INTEGRITY FALSE").execute();
        db.sqlUpdate("DELETE FROM transaction_entries").execute();
        db.sqlUpdate("DELETE FROM transactions").execute();
        db.sqlUpdate("DELETE FROM accounts").execute();
        db.sqlUpdate("DELETE FROM document_sequences").execute();
        db.sqlUpdate("DELETE FROM audit_logs").execute();
        db.sqlUpdate("SET REFERENTIAL_INTEGRITY TRUE").execute();
    }

    @Test
    void createsAPersistedBalancedVoucherWithSequentialNumber() {
        Account cash = accountRepository.save(new Account("1100", "Caja", AccountType.ASSET));
        Account revenue = accountRepository.save(new Account("4000", "Ventas", AccountType.REVENUE));

        Transaction first = transactionService.createTransaction(
                voucher(LocalDate.of(2026, 12, 6), "Venta de contado"),
                List.of(
                        new TransactionService.TransactionEntryData(cash.getId(),
                                new BigDecimal("125.50"), BigDecimal.ZERO, "Debito a caja"),
                        new TransactionService.TransactionEntryData(revenue.getId(),
                                BigDecimal.ZERO, new BigDecimal("125.50"), "Credito a ventas")),
                "tester");

        assertNotNull(first.getId());
        assertTrue(first.getNumber().startsWith("TXN-" + LocalDate.now().getYear() + "-"));
        assertEquals(TransactionStatus.DRAFT, first.getStatus());
        assertFalse(first.getIsPosted());
        assertEquals(0, new BigDecimal("125.50").compareTo(first.getTotalDebit()));
        assertEquals(0, new BigDecimal("125.50").compareTo(first.getTotalCredit()));

        Transaction persisted = transactionRepository.findAll().get(0);
        assertEquals(first.getNumber(), persisted.getNumber());
        assertEquals("Venta de contado", persisted.getDescription());
        assertEquals(2, persisted.getEntries().size());
        assertEquals(cash.getId(), persisted.getEntries().get(0).getAccount().getId());
        assertEquals(revenue.getId(), persisted.getEntries().get(1).getAccount().getId());

        Transaction second = transactionService.createTransaction(
                voucher(LocalDate.of(2026, 12, 7), "Segundo comprobante"),
                List.of(
                        new TransactionService.TransactionEntryData(cash.getId(),
                                new BigDecimal("10.00"), BigDecimal.ZERO, "Debito"),
                        new TransactionService.TransactionEntryData(revenue.getId(),
                                BigDecimal.ZERO, new BigDecimal("10.00"), "Credito")),
                "tester");

        assertEquals(number(2), second.getNumber());
        assertEquals(2, transactionRepository.findAll().size());
    }

    @Test
    void rejectsAnUnbalancedVoucherWithoutPersistingIt() {
        Account cash = accountRepository.save(new Account("1100", "Caja", AccountType.ASSET));
        Account revenue = accountRepository.save(new Account("4000", "Ventas", AccountType.REVENUE));

        assertThrows(RuntimeException.class, () -> transactionService.createTransaction(
                voucher(LocalDate.of(2026, 12, 6), "Desbalanceado"),
                List.of(
                        new TransactionService.TransactionEntryData(cash.getId(),
                                new BigDecimal("100.00"), BigDecimal.ZERO, "Debito"),
                        new TransactionService.TransactionEntryData(revenue.getId(),
                                BigDecimal.ZERO, new BigDecimal("90.00"), "Credito")),
                "tester"));

        assertTrue(transactionRepository.findAll().isEmpty());
    }

    private Transaction voucher(LocalDate date, String description) {
        Transaction transaction = new Transaction();
        transaction.setDate(date);
        transaction.setType("JOURNAL");
        transaction.setDescription(description);
        return transaction;
    }
}
