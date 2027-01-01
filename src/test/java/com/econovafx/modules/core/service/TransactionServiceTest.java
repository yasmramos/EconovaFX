package com.econovafx.modules.core.service;

import com.econovafx.modules.core.model.*;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.billing.model.ThirdParty;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.core.repository.AuditLogRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.accounting.service.AccountingPeriodService;
import com.econovafx.modules.accounting.repository.ClosingEntryRepository;
import com.econovafx.modules.core.exception.EntityNotFoundException;
import com.econovafx.modules.core.exception.BusinessException;
import com.econovafx.modules.core.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Unit tests for TransactionService with manual stub mocks
 */
@ExtendWith(TestDatabaseExtension.class)
class TransactionServiceTest {

    private StubTransactionRepository transactionRepository;
    private StubAccountRepositoryForTransaction accountRepository;
    private StubAuditLogRepositoryForTransaction auditLogRepository;
    private AuditService auditService;
    private AccountingPeriodService accountingPeriodService;
    private ClosingEntryRepository closingEntryRepository;
    private TransactionService transactionService;

    /** Voucher numbers carry the year the voucher is created in, not the date it covers. */
    private static String number(int sequence) {
        return String.format("TXN-%d-%06d", LocalDate.now().getYear(), sequence);
    }

    @BeforeEach
    void setUp() {
        transactionRepository = new StubTransactionRepository();
        accountRepository = new StubAccountRepositoryForTransaction();
        auditLogRepository = new StubAuditLogRepositoryForTransaction();
        auditService = new AuditService(auditLogRepository);
        accountingPeriodService = new StubAccountingPeriodService();
        closingEntryRepository = new StubClosingEntryRepository();
        transactionService = new TransactionService(transactionRepository, accountRepository, auditService, accountingPeriodService, closingEntryRepository, new StubDocumentSequenceRepository());
    }

    @Test
    void testCreateTransactionSuccess() {
        Account debitAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account creditAccount = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");
        transaction.setDescription("Test transaction");

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(debitAccount.getId(), new BigDecimal("1000.00"), BigDecimal.ZERO, "Debit cash"),
            new TransactionService.TransactionEntryData(creditAccount.getId(), BigDecimal.ZERO, new BigDecimal("1000.00"), "Credit sales")
        );

        Transaction result = transactionService.createTransaction(transaction, entries);

        assertNotNull(result);
        assertTrue(transactionRepository.saveCalled);
    }

    @Test
    void createTransactionWithoutUsernameUsesSessionUserInAuditLog() {
        Account debitAccount = accountRepository.save(new Account("1002", "Cash", AccountType.ASSET));
        Account creditAccount = accountRepository.save(new Account("4002", "Sales", AccountType.REVENUE));

        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");
        transaction.setDescription("Session user transaction");

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(debitAccount.getId(), new BigDecimal("100.00"), BigDecimal.ZERO, "Debit cash"),
            new TransactionService.TransactionEntryData(creditAccount.getId(), BigDecimal.ZERO, new BigDecimal("100.00"), "Credit sales")
        );

        User user = new User();
        user.setUsername("ana.lopez");
        com.econovafx.modules.core.security.SecurityUtil.setCurrentUser(user);
        try {
            transactionService.createTransaction(transaction, entries);
            assertNotNull(auditLogRepository.lastSaved, "an audit entry must be written");
            assertEquals("ana.lopez", auditLogRepository.lastSaved.getUsername(),
                    "the audit log must record the session user, not the literal 'system'");
        } finally {
            com.econovafx.modules.core.security.SecurityUtil.clearCurrentUser();
        }
    }

    @Test
    void testCreateTransactionGeneratesNumber() {
        accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(1L, new BigDecimal("500.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(2L, BigDecimal.ZERO, new BigDecimal("500.00"), "Credit")
        );

        Transaction result = transactionService.createTransaction(transaction, entries);

        assertNotNull(result.getNumber());
        assertTrue(result.getNumber().startsWith("TXN-" + LocalDate.now().getYear() + "-"));
    }

    @Test
    void testCreateTransactionNumberNeverReusesDeletedNumber() {
        Account debitAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account creditAccount = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(debitAccount.getId(), new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(creditAccount.getId(), BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        );

        Transaction first = transactionService.createTransaction(newTransaction(), entries);
        String firstNumber = first.getNumber();

        // Remove the issued transaction: a row count would now hand out the same number again.
        transactionService.deleteTransaction(first.getId());

        Transaction second = transactionService.createTransaction(newTransaction(), entries);

        assertNotEquals(firstNumber, second.getNumber(),
            "A deleted voucher number must never be reused (Resolution 340/2004)");
        assertTrue(second.getNumber().compareTo(firstNumber) > 0,
            "Next number must follow the highest already issued");
    }

    @Test
    void testCreateTransactionNumberFollowsHighestIssued() {
        Account debitAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account creditAccount = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(debitAccount.getId(), new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(creditAccount.getId(), BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        );

        Transaction first = transactionService.createTransaction(newTransaction(), entries);
        Transaction second = transactionService.createTransaction(newTransaction(), entries);

        assertEquals(number(1), first.getNumber());
        assertEquals(number(2), second.getNumber());
    }

    @Test
    void testUpdateTransactionReplacesEntriesAndHeader() {
        Account cash = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account sales = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));
        Account expense = accountRepository.save(new Account("5001", "Expense", AccountType.EXPENSE));

        Transaction original = newTransaction();
        List<TransactionService.TransactionEntryData> originalEntries = List.of(
            new TransactionService.TransactionEntryData(cash.getId(), new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(sales.getId(), BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        );
        Transaction created = transactionService.createTransaction(original, originalEntries);

        List<TransactionService.TransactionEntryData> newEntries = List.of(
            new TransactionService.TransactionEntryData(expense.getId(), new BigDecimal("250.00"), BigDecimal.ZERO, "New debit"),
            new TransactionService.TransactionEntryData(cash.getId(), BigDecimal.ZERO, new BigDecimal("250.00"), "New credit")
        );

        Transaction updated = transactionService.updateTransaction(
            created.getId(), LocalDate.now(), "Updated description", null, newEntries, "tester");

        assertEquals("Updated description", updated.getDescription());
        assertEquals(2, updated.getEntries().size());
        assertEquals(0, new BigDecimal("250.00").compareTo(updated.getTotalDebit()));
        assertEquals(0, new BigDecimal("250.00").compareTo(updated.getTotalCredit()));
        assertEquals(expense.getId(), updated.getEntries().get(0).getAccount().getId());
        assertTrue(transactionRepository.updateCalled);
    }

    @Test
    void testUpdateTransactionRejectsPostedTransaction() {
        Account cash = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account sales = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        Transaction posted = new Transaction();
        posted.setId(1L);
        posted.setNumber("TXN-2026-000001");
        posted.setStatus(com.econovafx.modules.accounting.model.TransactionStatus.POSTED);
        transactionRepository.save(posted);

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(cash.getId(), new BigDecimal("10.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(sales.getId(), BigDecimal.ZERO, new BigDecimal("10.00"), "Credit")
        );

        ValidationException exception = assertThrows(ValidationException.class,
            () -> transactionService.updateTransaction(1L, LocalDate.now(), "desc", null, entries, "tester"));

        assertTrue(exception.getMessage().contains("Cannot delete posted transaction"));
    }

    @Test
    void testUpdateTransactionRejectsUnbalancedEntries() {
        Account cash = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account sales = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        Transaction draft = transactionService.createTransaction(newTransaction(), List.of(
            new TransactionService.TransactionEntryData(cash.getId(), new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(sales.getId(), BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        ));

        List<TransactionService.TransactionEntryData> unbalanced = List.of(
            new TransactionService.TransactionEntryData(cash.getId(), new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(sales.getId(), BigDecimal.ZERO, new BigDecimal("90.00"), "Credit")
        );

        assertThrows(BusinessException.class,
            () -> transactionService.updateTransaction(draft.getId(), LocalDate.now(), "desc", null, unbalanced, "tester"));
    }

    @Test
    void closeNominalAccountsCreatesRevenueExpenseAndResultEntries() {
        Account revenue = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));
        revenue.setBalance(new BigDecimal("1000.00"));
        Account expense = accountRepository.save(new Account("5001", "Expenses", AccountType.EXPENSE));
        expense.setBalance(new BigDecimal("400.00"));

        List<com.econovafx.modules.accounting.model.ClosingEntry> entries =
            transactionService.closeNominalAccounts(2026, "tester");

        assertEquals(3, entries.size());
        assertEquals(List.of(
            com.econovafx.modules.accounting.model.ClosingEntry.ClosingType.INCOME,
            com.econovafx.modules.accounting.model.ClosingEntry.ClosingType.EXPENSE,
            com.econovafx.modules.accounting.model.ClosingEntry.ClosingType.RESULT),
            entries.stream().map(com.econovafx.modules.accounting.model.ClosingEntry::getClosingType).toList());

        Account incomeSummary = accountRepository.findByCode("4.99").orElseThrow();
        Account retainedEarnings = accountRepository.findByCode("3.1").orElseThrow();
        assertEquals(0, incomeSummary.getBalance().compareTo(BigDecimal.ZERO));
        assertEquals(0, retainedEarnings.getBalance().compareTo(new BigDecimal("600.00")));
        assertEquals(0, revenue.getBalance().compareTo(BigDecimal.ZERO));
        assertEquals(0, expense.getBalance().compareTo(BigDecimal.ZERO));
    }

    @Test
    void closeNominalAccountsPostsANetLossToRetainedEarnings() {
        Account revenue = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));
        revenue.setBalance(new BigDecimal("100.00"));
        Account expense = accountRepository.save(new Account("5001", "Expenses", AccountType.EXPENSE));
        expense.setBalance(new BigDecimal("250.00"));

        List<com.econovafx.modules.accounting.model.ClosingEntry> entries =
            transactionService.closeNominalAccounts(2026, "tester");

        assertEquals(3, entries.size());
        Account retainedEarnings = accountRepository.findByCode("3.1").orElseThrow();
        assertEquals(0, retainedEarnings.getBalance().compareTo(new BigDecimal("-150.00")));
        Account incomeSummary = accountRepository.findByCode("4.99").orElseThrow();
        assertEquals(0, incomeSummary.getBalance().compareTo(BigDecimal.ZERO));
    }

    @Test
    void closeNominalAccountsWithNoBalancesCreatesNoClosingEntries() {
        Account revenue = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));
        revenue.setBalance(BigDecimal.ZERO);
        Account expense = accountRepository.save(new Account("5001", "Expenses", AccountType.EXPENSE));
        expense.setBalance(BigDecimal.ZERO);

        List<com.econovafx.modules.accounting.model.ClosingEntry> entries =
            transactionService.closeNominalAccounts(2026, "tester");

        assertTrue(entries.isEmpty());
        assertTrue(accountRepository.findByCode("4.99").isPresent());
        assertTrue(accountRepository.findByCode("3.1").isEmpty());
    }

    private Transaction newTransaction() {
        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");
        transaction.setDescription("Test transaction");
        return transaction;
    }

    @Test
    void testCreateTransactionFailsWhenNotBalanced() {
        accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(1L, new BigDecimal("1000.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(2L, BigDecimal.ZERO, new BigDecimal("800.00"), "Credit")
        );

        BusinessException exception = assertThrows(
            BusinessException.class,
            () -> transactionService.createTransaction(transaction, entries)
        );

        assertTrue(exception.getMessage().contains("not balanced"));
        assertFalse(transactionRepository.saveCalled);
    }

    @Test
    void testCreateTransactionFailsWithNullDate() {
        Transaction transaction = new Transaction();
        transaction.setType("JOURNAL");

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(1L, new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(2L, BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        );

        ValidationException exception = assertThrows(
            ValidationException.class,
            () -> transactionService.createTransaction(transaction, entries)
        );

        assertTrue(exception.getMessage().contains("date"));
        assertTrue(exception.getMessage().contains("null"));
    }

    @Test
    void testCreateTransactionFailsWithNullType() {
        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(1L, new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(2L, BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        );

        ValidationException exception = assertThrows(
            ValidationException.class,
            () -> transactionService.createTransaction(transaction, entries)
        );

        assertTrue(exception.getMessage().contains("type"));
        assertTrue(exception.getMessage().contains("null"));
    }

    @Test
    void testCreateTransactionFailsWithLessThanTwoEntries() {
        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(1L, new BigDecimal("100.00"), BigDecimal.ZERO, "Debit")
        );

        ValidationException exception = assertThrows(
            ValidationException.class,
            () -> transactionService.createTransaction(transaction, entries)
        );

        assertTrue(exception.getMessage().contains("2 entries"));
    }

    @Test
    void testCreateTransactionFailsWhenAccountNotFound() {
        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");

        List<TransactionService.TransactionEntryData> entries = List.of(
            new TransactionService.TransactionEntryData(999L, new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(2L, BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        );

        EntityNotFoundException exception = assertThrows(
            EntityNotFoundException.class,
            () -> transactionService.createTransaction(transaction, entries)
        );

        assertTrue(exception.getMessage().contains("Account not found"));
        assertTrue(exception.getMessage().contains("999"));
    }

    @Test
    void testPostTransactionSuccess() {
        Account debitAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        debitAccount.setBalance(new BigDecimal("5000.00"));
        
        Account creditAccount = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));
        creditAccount.setBalance(new BigDecimal("10000.00"));

        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setNumber("TXN-2026-000001");
        transaction.setIsPosted(false);
        transaction.setTotalDebit(new BigDecimal("1000.00"));
        transaction.setTotalCredit(new BigDecimal("1000.00"));

        TransactionEntry debitEntry = new TransactionEntry(transaction, debitAccount,
                                                           new BigDecimal("1000.00"), BigDecimal.ZERO);
        TransactionEntry creditEntry = new TransactionEntry(transaction, creditAccount,
                                                            BigDecimal.ZERO, new BigDecimal("1000.00"));
        transaction.setEntries(List.of(debitEntry, creditEntry));
        
        transactionRepository.save(transaction);

        Transaction result = transactionService.postTransaction(1L);

        assertTrue(result.getIsPosted());
        assertEquals(2, accountRepository.updateCallCount);
        assertTrue(transactionRepository.updateCalled);
    }

    @Test
    void testPostTransactionFailsWhenAlreadyPosted() {
        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setIsPosted(true);
        transactionRepository.save(transaction);

        ValidationException exception = assertThrows(
            ValidationException.class,
            () -> transactionService.postTransaction(1L)
        );

        assertTrue(exception.getMessage().contains("already posted"));
    }

    @Test
    void testPostTransactionFailsWhenNotBalanced() {
        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setIsPosted(false);
        transaction.setTotalDebit(new BigDecimal("1000.00"));
        transaction.setTotalCredit(new BigDecimal("800.00"));
        transactionRepository.save(transaction);

        ValidationException exception = assertThrows(
            ValidationException.class,
            () -> transactionService.postTransaction(1L)
        );

        assertTrue(exception.getMessage().contains("not balanced"));
    }

    @Test
    void testPostTransactionFailsWhenNotFound() {
        EntityNotFoundException exception = assertThrows(
            EntityNotFoundException.class,
            () -> transactionService.postTransaction(999L)
        );

        assertTrue(exception.getMessage().contains("Transaction not found"));
        assertTrue(exception.getMessage().contains("999"));
    }

    @Test
    void testPostTransactionUpdatesAssetAccountCorrectly() {
        Account assetAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        assetAccount.setBalance(new BigDecimal("5000.00"));
        
        Account revenueAccount = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));
        revenueAccount.setBalance(new BigDecimal("10000.00"));

        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setIsPosted(false);
        transaction.setTotalDebit(new BigDecimal("500.00"));
        transaction.setTotalCredit(new BigDecimal("500.00"));

        TransactionEntry debitEntry = new TransactionEntry(transaction, assetAccount,
                                                           new BigDecimal("500.00"), BigDecimal.ZERO);
        TransactionEntry creditEntry = new TransactionEntry(transaction, revenueAccount,
                                                            BigDecimal.ZERO, new BigDecimal("500.00"));
        transaction.setEntries(List.of(debitEntry, creditEntry));
        
        transactionRepository.save(transaction);

        transactionService.postTransaction(1L);

        // Asset account should increase with debit
        assertEquals(new BigDecimal("5500.00"), assetAccount.getBalance());
        // Revenue account should increase with credit
        assertEquals(new BigDecimal("10500.00"), revenueAccount.getBalance());
    }

    @Test
    void testPostTransactionUpdatesExpenseAccountCorrectly() {
        Account expenseAccount = accountRepository.save(new Account("5001", "Rent Expense", AccountType.EXPENSE));
        expenseAccount.setBalance(new BigDecimal("2000.00"));
        
        Account assetAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        assetAccount.setBalance(new BigDecimal("5000.00"));

        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setIsPosted(false);
        transaction.setTotalDebit(new BigDecimal("300.00"));
        transaction.setTotalCredit(new BigDecimal("300.00"));

        TransactionEntry debitEntry = new TransactionEntry(transaction, expenseAccount,
                                                           new BigDecimal("300.00"), BigDecimal.ZERO);
        TransactionEntry creditEntry = new TransactionEntry(transaction, assetAccount,
                                                            BigDecimal.ZERO, new BigDecimal("300.00"));
        transaction.setEntries(List.of(debitEntry, creditEntry));
        
        transactionRepository.save(transaction);

        transactionService.postTransaction(1L);

        // Expense account should increase with debit
        assertEquals(new BigDecimal("2300.00"), expenseAccount.getBalance());
        // Asset account should decrease with credit
        assertEquals(new BigDecimal("4700.00"), assetAccount.getBalance());
    }

    @Test
    void testPostTransactionUpdatesLiabilityAccountCorrectly() {
        Account assetAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        assetAccount.setBalance(new BigDecimal("5000.00"));
        
        Account liabilityAccount = accountRepository.save(new Account("2001", "Loan Payable", AccountType.LIABILITY));
        liabilityAccount.setBalance(new BigDecimal("10000.00"));

        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setIsPosted(false);
        transaction.setTotalDebit(new BigDecimal("1000.00"));
        transaction.setTotalCredit(new BigDecimal("1000.00"));

        TransactionEntry debitEntry = new TransactionEntry(transaction, assetAccount,
                                                           new BigDecimal("1000.00"), BigDecimal.ZERO);
        TransactionEntry creditEntry = new TransactionEntry(transaction, liabilityAccount,
                                                            BigDecimal.ZERO, new BigDecimal("1000.00"));
        transaction.setEntries(List.of(debitEntry, creditEntry));
        
        transactionRepository.save(transaction);

        transactionService.postTransaction(1L);

        // Asset account should increase with debit
        assertEquals(new BigDecimal("6000.00"), assetAccount.getBalance());
        // Liability account should increase with credit
        assertEquals(new BigDecimal("11000.00"), liabilityAccount.getBalance());
    }

    @Test
    void testReverseTransactionSuccess() {
        Account debitAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account creditAccount = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));

        Transaction original = new Transaction();
        original.setId(1L);
        original.setNumber("TXN-2026-000001");
        original.setIsPosted(true);
        original.setDate(LocalDate.now().minusDays(5));
        original.setType("JOURNAL");
        original.setDescription("Original transaction");

        TransactionEntry debitEntry = new TransactionEntry(original, debitAccount,
                                                           new BigDecimal("500.00"), BigDecimal.ZERO);
        debitEntry.setDescription("Debit entry");
        TransactionEntry creditEntry = new TransactionEntry(original, creditAccount,
                                                            BigDecimal.ZERO, new BigDecimal("500.00"));
        creditEntry.setDescription("Credit entry");
        original.setEntries(List.of(debitEntry, creditEntry));
        
        transactionRepository.save(original);

        Transaction result = transactionService.reverseTransaction(1L, "Error in original");

        assertNotNull(result);
        assertEquals(2, transactionRepository.saveCount); // Original + reversal
    }

    @Test
    void testReverseTransactionFailsWhenNotPosted() {
        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setIsPosted(false);
        transactionRepository.save(transaction);

        ValidationException exception = assertThrows(
            ValidationException.class,
            () -> transactionService.reverseTransaction(1L, "Test reason")
        );

        assertEquals("Cannot reverse unposted transaction", exception.getMessage());
    }

    @Test
    void testReverseTransactionFailsWhenNotFound() {
        EntityNotFoundException exception = assertThrows(
            EntityNotFoundException.class,
            () -> transactionService.reverseTransaction(999L, "Test reason")
        );

        assertTrue(exception.getMessage().contains("Transaction not found"));
        assertTrue(exception.getMessage().contains("999"));
    }

    @Test
    void testDeleteTransactionSuccess() {
        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setNumber("TXN-2026-000001");
        transaction.setIsPosted(false);
        transactionRepository.save(transaction);

        transactionService.deleteTransaction(1L);

        assertTrue(transactionRepository.deleteCalled);
        assertEquals(0, transactionRepository.count());
    }

    @Test
    void testDeleteTransactionFailsWhenPosted() {
        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setIsPosted(true);
        transactionRepository.save(transaction);

        ValidationException exception = assertThrows(
            ValidationException.class,
            () -> transactionService.deleteTransaction(1L)
        );

        assertEquals("Cannot delete posted transaction. Please reverse it.", exception.getMessage());
        assertFalse(transactionRepository.deleteCalled);
    }

    @Test
    void testDeleteTransactionFailsWhenNotFound() {
        EntityNotFoundException exception = assertThrows(
            EntityNotFoundException.class,
            () -> transactionService.deleteTransaction(999L)
        );

        assertTrue(exception.getMessage().contains("Transaction not found"));
        assertTrue(exception.getMessage().contains("999"));
    }

    @Test
    void testGetTransactionById() {
        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setNumber("TXN-2026-000001");
        transactionRepository.save(transaction);

        Optional<Transaction> result = transactionService.getTransactionById(1L);

        assertTrue(result.isPresent());
        assertEquals("TXN-2026-000001", result.get().getNumber());
    }

    @Test
    void testGetTransactionByNumber() {
        Transaction transaction = new Transaction();
        transaction.setNumber("TXN-2026-000001");
        transactionRepository.save(transaction);

        Optional<Transaction> result = transactionService.getTransactionByNumber("TXN-2026-000001");

        assertTrue(result.isPresent());
    }

    @Test
    void testGetAllTransactions() {
        transactionService.createTransaction(
            createTransactionData(),
            createBalancedEntries()
        );
        transactionService.createTransaction(
            createTransactionData(),
            createBalancedEntries()
        );

        List<Transaction> result = transactionService.getAllTransactions();

        assertEquals(2, result.size());
    }

    @Test
    void testGetTransactionsByDateRange() {
        transactionService.createTransaction(createTransactionData(), createBalancedEntries());

        List<Transaction> result = transactionService.getTransactionsByDateRange(
            LocalDate.now().minusDays(30), LocalDate.now().plusDays(1)
        );

        assertEquals(1, result.size());
    }

    @Test
    void testGetPostedTransactions() {
        Transaction txn = transactionService.createTransaction(createTransactionData(), createBalancedEntries());
        transactionService.postTransaction(txn.getId());

        List<Transaction> result = transactionService.getPostedTransactions();

        assertEquals(1, result.size());
    }

    @Test
    void testGetUnpostedTransactions() {
        transactionService.createTransaction(createTransactionData(), createBalancedEntries());

        List<Transaction> result = transactionService.getUnpostedTransactions();

        assertEquals(1, result.size());
    }

    @Test
    void testSearchTransactions() {
        Transaction transaction = new Transaction();
        transaction.setDescription("Payment for services");
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");
        transactionRepository.save(transaction);

        List<Transaction> result = transactionService.searchTransactions("Payment");

        assertEquals(1, result.size());
    }

    @Test
    void testGetTransactionsCount() {
        transactionService.createTransaction(createTransactionData(), createBalancedEntries());
        transactionService.createTransaction(createTransactionData(), createBalancedEntries());

        long count = transactionService.getTransactionsCount();

        assertEquals(2, count);
    }

    // Helper methods
    private Transaction createTransactionData() {
        Transaction transaction = new Transaction();
        transaction.setDate(LocalDate.now());
        transaction.setType("JOURNAL");
        transaction.setDescription("Test transaction");
        return transaction;
    }

    private List<TransactionService.TransactionEntryData> createBalancedEntries() {
        Account debitAccount = accountRepository.save(new Account("1001", "Cash", AccountType.ASSET));
        Account creditAccount = accountRepository.save(new Account("4001", "Sales", AccountType.REVENUE));
        
        return List.of(
            new TransactionService.TransactionEntryData(debitAccount.getId(), new BigDecimal("100.00"), BigDecimal.ZERO, "Debit"),
            new TransactionService.TransactionEntryData(creditAccount.getId(), BigDecimal.ZERO, new BigDecimal("100.00"), "Credit")
        );
    }

    // Stub implementations
    private static class StubTransactionRepository extends TransactionRepository {
        boolean saveCalled = false;
        boolean updateCalled = false;
        boolean deleteCalled = false;
        int saveCount = 0;
        private List<Transaction> transactions = new ArrayList<>();
        private Long nextId = 1L;

        public StubTransactionRepository() {
            super(null);
        }

        @Override
        public Optional<Transaction> findById(Long id) {
            return transactions.stream()
                .filter(t -> t.getId() != null && t.getId().equals(id))
                .findFirst();
        }

        @Override
        public Optional<Transaction> findByNumber(String number) {
            return transactions.stream()
                .filter(t -> number.equals(t.getNumber()))
                .findFirst();
        }

        @Override
        public List<Transaction> findAll() {
            return new ArrayList<>(transactions);
        }

        @Override
        public List<Transaction> findByDateRange(LocalDate startDate, LocalDate endDate) {
            return transactions.stream()
                .filter(t -> !t.getDate().isBefore(startDate) && !t.getDate().isAfter(endDate))
                .toList();
        }

        @Override
        public List<Transaction> findPostedTransactions() {
            return transactions.stream()
                .filter(t -> Boolean.TRUE.equals(t.getIsPosted()))
                .toList();
        }

        @Override
        public List<Transaction> findUnpostedTransactions() {
            return transactions.stream()
                .filter(t -> !Boolean.TRUE.equals(t.getIsPosted()))
                .toList();
        }

        @Override
        public List<Transaction> searchByDescription(String searchTerm) {
            return transactions.stream()
                .filter(t -> t.getDescription() != null && 
                           t.getDescription().toLowerCase().contains(searchTerm.toLowerCase()))
                .toList();
        }

        @Override
        public Transaction save(Transaction transaction) {
            if (transaction.getId() == null) {
                transaction.setId(nextId++);
            }
            transactions.add(transaction);
            saveCalled = true;
            saveCount++;
            return transaction;
        }

        @Override
        public void update(Transaction transaction) {
            updateCalled = true;
        }

        @Override
        public void delete(Transaction transaction) {
            transactions.removeIf(t -> t.getId().equals(transaction.getId()));
            deleteCalled = true;
        }

        @Override
        public long count() {
            return transactions.size();
        }

        @Override
        public String findMaxNumberByPrefix(String prefix) {
            return transactions.stream()
                .map(Transaction::getNumber)
                .filter(n -> n != null && n.startsWith(prefix))
                .max(String::compareTo)
                .orElse(null);
        }

        @Override
        public boolean existsByNumber(String number) {
            return transactions.stream()
                .anyMatch(t -> number.equals(t.getNumber()));
        }
    }

    private static class StubAccountRepositoryForTransaction extends AccountRepository {
        private List<Account> accounts = new ArrayList<>();
        private Long nextId = 1L;
        int updateCallCount = 0;

        public StubAccountRepositoryForTransaction() {
            super(null);
        }

        @Override
        public Optional<Account> findById(Long id) {
            return accounts.stream()
                .filter(a -> a.getId() != null && a.getId().equals(id))
                .findFirst();
        }

        @Override
        public Optional<Account> findByCode(String code) {
            return accounts.stream()
                .filter(a -> code.equals(a.getCode()))
                .findFirst();
        }

        @Override
        public List<Account> findByType(AccountType type) {
            return accounts.stream()
                .filter(a -> type == a.getType())
                .toList();
        }

        @Override
        public Account save(Account account) {
            if (account.getId() == null) {
                account.setId(nextId++);
            }
            accounts.add(account);
            return account;
        }

        @Override
        public void update(Account account) {
            updateCallCount++;
        }
    }

    private static class StubAuditLogRepositoryForTransaction extends AuditLogRepository {
        public StubAuditLogRepositoryForTransaction() {
            super(null);
        }

        @Override
        public Optional<AuditLog> findById(Long id) {
            return Optional.empty();
        }

        @Override
        public List<AuditLog> findAll() {
            return new ArrayList<>();
        }

        @Override
        public List<AuditLog> findByUsername(String username) {
            return new ArrayList<>();
        }

        @Override
        public List<AuditLog> findByOperationType(AuditLog.OperationType operationType) {
            return new ArrayList<>();
        }

        @Override
        public List<AuditLog> findByEntityType(String entityType) {
            return new ArrayList<>();
        }

        public List<AuditLog> findByEntityId(Long entityId) {
            return new ArrayList<>();
        }

        public List<AuditLog> findByDateRange(java.time.Instant startDate, java.time.Instant endDate) {
            return new ArrayList<>();
        }

        public List<AuditLog> findFailedOperations() {
            return new ArrayList<>();
        }

        AuditLog lastSaved;

        public AuditLog save(AuditLog log) {
            this.lastSaved = log;
            return log;
        }

        @Override
        public long count() {
            return 0;
        }

        @Override
        public long countByUser(String username) {
            return 0;
        }
    }

    /**
     * Stub implementation of AccountingPeriodService for testing
     */
    private static class StubAccountingPeriodService extends com.econovafx.modules.accounting.service.AccountingPeriodService {
        public StubAccountingPeriodService() {
            super();
        }

        @Override
        public boolean isValidTransactionDate(java.time.LocalDate date) {
            return true;
        }

        @Override
        public void validatePeriodOpenForPosting(LocalDate date) {
            // No-op: period is always valid/open for testing
        }

        @Override
        public Optional<com.econovafx.modules.accounting.model.AccountingPeriod> getPeriodByDate(LocalDate date) {
            // Return a mock open period for testing
            var period = new com.econovafx.modules.accounting.model.AccountingPeriod(
                "Test Period",
                date.withDayOfMonth(1),
                date.withDayOfMonth(1).plusMonths(1).minusDays(1),
                com.econovafx.modules.accounting.model.AccountingPeriod.PeriodType.MONTHLY
            );
            period.setId(1L);
            period.setStatus(com.econovafx.modules.accounting.model.AccountingPeriod.PeriodStatus.OPEN);
            return Optional.of(period);
        }
    }

    /**
     * Stub implementation of ClosingEntryRepository for testing
     */
    private static class StubClosingEntryRepository extends com.econovafx.modules.accounting.repository.ClosingEntryRepository {
        public StubClosingEntryRepository() {
            super();
        }

        @Override
        public com.econovafx.modules.accounting.model.ClosingEntry findById(Long id) {
            return null;
        }

        @Override
        public List<com.econovafx.modules.accounting.model.ClosingEntry> findAll() {
            return new ArrayList<>();
        }

        @Override
        public List<com.econovafx.modules.accounting.model.ClosingEntry> findByFiscalYear(Integer fiscalYear) {
            return new ArrayList<>();
        }

        @Override
        public void save(com.econovafx.modules.accounting.model.ClosingEntry closingEntry) {
            // No-op for testing
        }
    }

    private static class StubDocumentSequenceRepository extends com.econovafx.modules.accounting.repository.DocumentSequenceRepository {
        private final java.util.Map<String, com.econovafx.modules.accounting.model.DocumentSequence> store = new java.util.HashMap<>();

        public StubDocumentSequenceRepository() {
            super(null);
        }

        @Override
        public com.econovafx.modules.accounting.model.DocumentSequence findByKey(String sequenceKey) {
            return store.get(sequenceKey);
        }

        @Override
        public com.econovafx.modules.accounting.model.DocumentSequence save(com.econovafx.modules.accounting.model.DocumentSequence sequence) {
            store.put(sequence.getSequenceKey(), sequence);
            return sequence;
        }

        @Override
        public void update(com.econovafx.modules.accounting.model.DocumentSequence sequence) {
            store.put(sequence.getSequenceKey(), sequence);
        }
    }
}
