package com.econovafx.modules.accounting.service;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.accounting.model.TransactionStatus;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import io.ebean.Database;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Integration tests for AccountingReportService against a real H2 database.
 * Verifies the Resolution 340/2004 reports (Trial Balance, General Ledger,
 * Voucher History) compute from posted transactions and real account codes.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(TestDatabaseExtension.class)
class AccountingReportServiceTest {

    private Database db;
    private AccountRepository accountRepository;
    private TransactionRepository transactionRepository;
    private AccountingReportService service;

    private Account cash;
    private Account bank;
    private Account revenue;

    @BeforeAll
    void setUpAll() {
        db = io.ebean.DB.getDefault();
        accountRepository = new AccountRepository(db);
        transactionRepository = new TransactionRepository(db);
        service = new AccountingReportService(accountRepository, transactionRepository);
    }

    @BeforeEach
    void setUp() {
        try {
            db.sqlUpdate("SET REFERENTIAL_INTEGRITY FALSE").execute();
        } catch (Exception ignored) {
        }
        try { db.sqlUpdate("DELETE FROM transaction_entries").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM transactions").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM accounts").execute(); } catch (Exception ignored) {}
        try {
            db.sqlUpdate("SET REFERENTIAL_INTEGRITY TRUE").execute();
        } catch (Exception ignored) {
        }

        cash = saveAccount("1100", "Caja", AccountType.ASSET, null);
        bank = saveAccount("1200", "Banco", AccountType.ASSET, null);
        revenue = saveAccount("4000", "Ingresos", AccountType.REVENUE, null);
    }

    @AfterEach
    void tearDown() {
        try {
            db.sqlUpdate("SET REFERENTIAL_INTEGRITY FALSE").execute();
        } catch (Exception ignored) {
        }
        try { db.sqlUpdate("DELETE FROM transaction_entries").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM transactions").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM accounts").execute(); } catch (Exception ignored) {}
        try {
            db.sqlUpdate("SET REFERENTIAL_INTEGRITY TRUE").execute();
        } catch (Exception ignored) {
        }
    }

    @Test
    @DisplayName("Trial balance aggregates debit and credit per account from posted transactions")
    void trialBalanceAggregatesPostedMovements() {
        post("TXN-2026-000001", LocalDate.of(2026, 3, 1), cash, BigDecimal.valueOf(1000), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(1000));
        post("TXN-2026-000002", LocalDate.of(2026, 3, 5), cash, BigDecimal.valueOf(500), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(500));

        List<AccountingReportService.TrialBalanceRow> rows = service.generateTrialBalance(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), false);

        AccountingReportService.TrialBalanceRow cashRow = rows.stream()
                .filter(r -> r.accountCode().equals("1100")).findFirst().orElseThrow();
        assertEquals(0, cashRow.totalDebit().compareTo(BigDecimal.valueOf(1500)));
        assertEquals(0, cashRow.netBalance().compareTo(BigDecimal.valueOf(1500)));

        AccountingReportService.TrialBalanceRow revenueRow = rows.stream()
                .filter(r -> r.accountCode().equals("4000")).findFirst().orElseThrow();
        assertEquals(0, revenueRow.totalCredit().compareTo(BigDecimal.valueOf(1500)));
        assertEquals(0, revenueRow.netBalance().compareTo(BigDecimal.valueOf(1500)));
    }

    @Test
    @DisplayName("Trial balance ignores draft transactions")
    void trialBalanceIgnoresDraftTransactions() {
        post("TXN-2026-000003", LocalDate.of(2026, 3, 2), cash, BigDecimal.valueOf(700), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(700));
        saveDraft("TXN-2026-000004", LocalDate.of(2026, 3, 3), cash, BigDecimal.valueOf(9999), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(9999));

        List<AccountingReportService.TrialBalanceRow> rows = service.generateTrialBalance(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), false);

        AccountingReportService.TrialBalanceRow cashRow = rows.stream()
                .filter(r -> r.accountCode().equals("1100")).findFirst().orElseThrow();
        assertEquals(0, cashRow.totalDebit().compareTo(BigDecimal.valueOf(700)));
    }

    @Test
    @DisplayName("Trial balance rolls child accounts into the parent when sub-accounts are excluded")
    void trialBalanceRollsUpSubAccounts() {
        Account assets = saveAccount("1000", "Activos", AccountType.ASSET, null);
        Account cashChild = saveAccount("1101", "Caja Chica", AccountType.ASSET, assets);

        post("TXN-2026-000005", LocalDate.of(2026, 3, 4), cashChild, BigDecimal.valueOf(250), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(250));

        List<AccountingReportService.TrialBalanceRow> rolledUp = service.generateTrialBalance(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), false);
        assertTrue(rolledUp.stream().anyMatch(r -> r.accountCode().equals("1000")
                && r.totalDebit().compareTo(BigDecimal.valueOf(250)) == 0));
        assertTrue(rolledUp.stream().noneMatch(r -> r.accountCode().equals("1101")));

        List<AccountingReportService.TrialBalanceRow> detailed = service.generateTrialBalance(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), true);
        assertTrue(detailed.stream().anyMatch(r -> r.accountCode().equals("1101")
                && r.totalDebit().compareTo(BigDecimal.valueOf(250)) == 0));
    }

    @Test
    @DisplayName("Official trial balance shows net period movement and accumulated balance")
    void officialTrialBalanceShowsPeriodAndAccumulated() {
        Account equity = saveAccount("3000", "Patrimonio", AccountType.EQUITY, null);
        Account expense = saveAccount("5000", "Gastos", AccountType.EXPENSE, null);

        post("OPEN-2025-000001", LocalDate.of(2025, 12, 31),
                cash, BigDecimal.valueOf(1000), BigDecimal.ZERO,
                equity, BigDecimal.ZERO, BigDecimal.valueOf(1000));
        post("TXN-2026-000020", LocalDate.of(2026, 1, 15),
                cash, BigDecimal.valueOf(200), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(200));
        post("TXN-2026-000021", LocalDate.of(2026, 1, 20),
                expense, BigDecimal.valueOf(50), BigDecimal.ZERO,
                cash, BigDecimal.ZERO, BigDecimal.valueOf(50));

        AccountingReportService.TrialBalanceReport report = service.generateTrialBalanceReport(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), false);

        AccountingReportService.TrialBalanceLine cashLine = trialLine(report, "1100");
        assertEquals(0, cashLine.periodDebit().compareTo(BigDecimal.valueOf(150)));
        assertEquals(0, cashLine.periodCredit().compareTo(BigDecimal.ZERO));
        assertEquals(0, cashLine.accumulatedDebit().compareTo(BigDecimal.valueOf(1150)));
        assertEquals(0, cashLine.accumulatedCredit().compareTo(BigDecimal.ZERO));

        AccountingReportService.TrialBalanceLine equityLine = trialLine(report, "3000");
        assertEquals(0, equityLine.periodDebit().compareTo(BigDecimal.ZERO));
        assertEquals(0, equityLine.periodCredit().compareTo(BigDecimal.ZERO));
        assertEquals(0, equityLine.accumulatedDebit().compareTo(BigDecimal.ZERO));
        assertEquals(0, equityLine.accumulatedCredit().compareTo(BigDecimal.valueOf(1000)));

        AccountingReportService.TrialBalanceLine revenueLine = trialLine(report, "4000");
        assertEquals(0, revenueLine.periodCredit().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, revenueLine.accumulatedCredit().compareTo(BigDecimal.valueOf(200)));

        AccountingReportService.TrialBalanceLine expenseLine = trialLine(report, "5000");
        assertEquals(0, expenseLine.periodDebit().compareTo(BigDecimal.valueOf(50)));
        assertEquals(0, expenseLine.accumulatedDebit().compareTo(BigDecimal.valueOf(50)));

        assertEquals(0, report.totalPeriodDebit().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, report.totalPeriodCredit().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, report.totalAccumulatedDebit().compareTo(BigDecimal.valueOf(1200)));
        assertEquals(0, report.totalAccumulatedCredit().compareTo(BigDecimal.valueOf(1200)));
    }

    @Test
    @DisplayName("Official trial balance includes a future-dated OPENING voucher as opening balance")
    void officialTrialBalanceTreatsOpeningVoucherAsOpeningBalance() {
        Account equity = saveAccount("3000", "Patrimonio", AccountType.EQUITY, null);

        postOpening("OPEN-2026-000001", LocalDate.of(2026, 12, 20), "OPENING-2026",
                cash, BigDecimal.valueOf(1000), equity, BigDecimal.valueOf(1000));
        post("TXN-2026-000030", LocalDate.of(2026, 1, 15),
                cash, BigDecimal.valueOf(200), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(200));

        AccountingReportService.TrialBalanceReport report = service.generateTrialBalanceReport(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), false);

        AccountingReportService.TrialBalanceLine cashLine = trialLine(report, "1100");
        assertEquals(0, cashLine.periodDebit().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, cashLine.accumulatedDebit().compareTo(BigDecimal.valueOf(1200)));

        AccountingReportService.TrialBalanceLine equityLine = trialLine(report, "3000");
        assertEquals(0, equityLine.periodCredit().compareTo(BigDecimal.ZERO));
        assertEquals(0, equityLine.accumulatedCredit().compareTo(BigDecimal.valueOf(1000)));

        assertEquals(0, report.totalPeriodDebit().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, report.totalPeriodCredit().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, report.totalAccumulatedDebit().compareTo(BigDecimal.valueOf(1200)));
        assertEquals(0, report.totalAccumulatedCredit().compareTo(BigDecimal.valueOf(1200)));
    }

    @Test
    @DisplayName("Official detail lists each account's own movements; summary rolls children into roots")
    void officialTrialBalanceDetailAndSummary() {
        Account assets = saveAccount("1000", "Activos", AccountType.ASSET, null);
        Account cashChild = saveAccount("1101", "Caja Chica", AccountType.ASSET, assets);
        Account bankChild = saveAccount("1102", "Banco", AccountType.ASSET, assets);
        Account equity = saveAccount("3000", "Patrimonio", AccountType.EQUITY, null);

        post("TXN-2026-000022", LocalDate.of(2026, 1, 10),
                cashChild, BigDecimal.valueOf(100), BigDecimal.ZERO,
                equity, BigDecimal.ZERO, BigDecimal.valueOf(100));
        post("TXN-2026-000023", LocalDate.of(2026, 1, 11),
                bankChild, BigDecimal.valueOf(50), BigDecimal.ZERO,
                equity, BigDecimal.ZERO, BigDecimal.valueOf(50));

        AccountingReportService.TrialBalanceReport detailed = service.generateTrialBalanceReport(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), true);

        assertTrue(detailed.lines().stream().noneMatch(l -> l.accountCode().equals("1000")));
        assertEquals(0, trialLine(detailed, "1101").periodDebit().compareTo(BigDecimal.valueOf(100)));
        assertEquals(0, trialLine(detailed, "1102").periodDebit().compareTo(BigDecimal.valueOf(50)));
        assertEquals(0, detailed.totalPeriodDebit().compareTo(BigDecimal.valueOf(150)));
        assertEquals(0, detailed.totalPeriodCredit().compareTo(BigDecimal.valueOf(150)));

        AccountingReportService.TrialBalanceReport rolledUp = service.generateTrialBalanceReport(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), false);
        assertTrue(rolledUp.lines().stream().noneMatch(l -> l.accountCode().equals("1101")));
        assertEquals(0, trialLine(rolledUp, "1000").periodDebit().compareTo(BigDecimal.valueOf(150)));
        assertEquals(0, rolledUp.totalPeriodDebit().compareTo(BigDecimal.valueOf(150)));
    }

    @Test
    @DisplayName("Official income statement separates period from accumulated and excludes opening vouchers")
    void officialIncomeStatementPeriodAndAccumulated() {
        Account expense = saveAccount("5000", "Gastos", AccountType.EXPENSE, null);

        post("TXN-2026-000030", LocalDate.of(2026, 1, 10),
                cash, BigDecimal.valueOf(1000), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(1000));
        post("TXN-2026-000031", LocalDate.of(2026, 1, 12),
                expense, BigDecimal.valueOf(400), BigDecimal.ZERO,
                cash, BigDecimal.ZERO, BigDecimal.valueOf(400));
        post("TXN-2026-000032", LocalDate.of(2026, 2, 10),
                cash, BigDecimal.valueOf(500), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(500));
        post("TXN-2026-000033", LocalDate.of(2026, 2, 12),
                expense, BigDecimal.valueOf(100), BigDecimal.ZERO,
                cash, BigDecimal.ZERO, BigDecimal.valueOf(100));
        post("TXN-2026-000034", LocalDate.of(2026, 3, 10),
                cash, BigDecimal.valueOf(200), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(200));
        postOpening("OPEN-2026-000001", LocalDate.of(2026, 1, 1), "OPENING-2026",
                cash, BigDecimal.valueOf(9999), revenue, BigDecimal.valueOf(9999));

        AccountingReportService.IncomeStatementReport report =
                service.generateIncomeStatementReport(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

        AccountingReportService.IncomeStatementLine revenueLine = report.revenueLines().stream()
                .filter(line -> line.accountCode().equals("4000"))
                .findFirst().orElseThrow();
        assertEquals(0, revenueLine.periodAmount().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, revenueLine.accumulatedAmount().compareTo(BigDecimal.valueOf(1700)));

        AccountingReportService.IncomeStatementLine expenseLine = report.expenseLines().stream()
                .filter(line -> line.accountCode().equals("5000"))
                .findFirst().orElseThrow();
        assertEquals(0, expenseLine.periodAmount().compareTo(BigDecimal.ZERO));
        assertEquals(0, expenseLine.accumulatedAmount().compareTo(BigDecimal.valueOf(500)));

        assertEquals(0, report.totalRevenuePeriod().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, report.totalRevenueAccumulated().compareTo(BigDecimal.valueOf(1700)));
        assertEquals(0, report.totalExpensePeriod().compareTo(BigDecimal.ZERO));
        assertEquals(0, report.totalExpenseAccumulated().compareTo(BigDecimal.valueOf(500)));
        assertEquals(0, report.resultPeriod().compareTo(BigDecimal.valueOf(200)));
        assertEquals(0, report.resultAccumulated().compareTo(BigDecimal.valueOf(1200)));

        assertThrows(IllegalArgumentException.class, () -> service.generateIncomeStatementReport(
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 3, 31)));
    }

    @Test
    @DisplayName("General ledger carries opening balance and running balance")
    void generalLedgerOpeningAndRunningBalance() {
        post("TXN-2026-000006", LocalDate.of(2026, 1, 15), cash, BigDecimal.valueOf(300), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(300));
        post("TXN-2026-000007", LocalDate.of(2026, 3, 10), cash, BigDecimal.valueOf(200), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(200));
        post("TXN-2026-000008", LocalDate.of(2026, 3, 20), revenue, BigDecimal.valueOf(50), BigDecimal.ZERO,
                cash, BigDecimal.ZERO, BigDecimal.valueOf(50));

        AccountingReportService.GeneralLedger ledger = service.generateGeneralLedger(
                cash.getId(), LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

        assertEquals(0, ledger.openingBalance().compareTo(BigDecimal.valueOf(300)));
        assertEquals(2, ledger.lines().size());
        assertEquals(0, ledger.lines().get(0).runningBalance().compareTo(BigDecimal.valueOf(500)));
        assertEquals(0, ledger.lines().get(1).runningBalance().compareTo(BigDecimal.valueOf(450)));
        assertEquals(0, ledger.closingBalance().compareTo(BigDecimal.valueOf(450)));
    }

    @Test
    @DisplayName("Voucher history groups entries by transaction and filters by account code")
    void voucherHistoryGroupsAndFilters() {
        post("TXN-2026-000009", LocalDate.of(2026, 3, 6), cash, BigDecimal.valueOf(400), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(400));
        post("TXN-2026-000010", LocalDate.of(2026, 3, 7), bank, BigDecimal.valueOf(100), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(100));

        List<AccountingReportService.VoucherRecord> all = service.generateVoucherHistory(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), null);
        assertEquals(2, all.size());
        AccountingReportService.VoucherRecord first = all.get(0);
        assertEquals(2, first.entries().size());
        assertEquals(0, first.totalDebit().compareTo(BigDecimal.valueOf(400)));
        assertEquals(0, first.totalCredit().compareTo(BigDecimal.valueOf(400)));

        List<AccountingReportService.VoucherRecord> filtered = service.generateVoucherHistory(
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), "1200");
        assertEquals(1, filtered.size());
        assertEquals("TXN-2026-000010", filtered.get(0).voucherNumber());
    }

    @Test
    @DisplayName("Voucher balance validation detects balanced and unbalanced transactions")
    void validateVoucherBalance() {
        Transaction balanced = post("TXN-2026-000011", LocalDate.of(2026, 3, 8),
                cash, BigDecimal.valueOf(100), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(100));
        assertTrue(service.validateVoucherBalance(balanced.getId()));

        Transaction unbalanced = saveDraft("TXN-2026-000012", LocalDate.of(2026, 3, 9),
                cash, BigDecimal.valueOf(100), BigDecimal.ZERO,
                revenue, BigDecimal.ZERO, BigDecimal.valueOf(90));
        assertFalse(service.validateVoucherBalance(unbalanced.getId()));
    }

    private AccountingReportService.TrialBalanceLine trialLine(
            AccountingReportService.TrialBalanceReport report, String code) {
        return report.lines().stream()
                .filter(line -> line.accountCode().equals(code))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing trial balance line for " + code));
    }

    private Account saveAccount(String code, String name, AccountType type, Account parent) {
        Account account = new Account(code, name, type);
        account.setBalance(BigDecimal.ZERO);
        account.setParentAccount(parent);
        accountRepository.save(account);
        return account;
    }

    private Transaction post(String number, LocalDate date,
                             Account debitAccount, BigDecimal debitAmount, BigDecimal debitCredit,
                             Account creditAccount, BigDecimal creditDebit, BigDecimal creditAmount) {
        Transaction transaction = saveDraft(number, date, debitAccount, debitAmount, debitCredit,
                creditAccount, creditDebit, creditAmount);
        transaction.setStatus(TransactionStatus.POSTED);
        transactionRepository.update(transaction);
        return transaction;
    }

    private Transaction postOpening(String number, LocalDate date, String reference,
                                    Account debitAccount, BigDecimal debitAmount,
                                    Account creditAccount, BigDecimal creditAmount) {
        Transaction transaction = new Transaction();
        transaction.setNumber(number);
        transaction.setDate(date);
        transaction.setType("OPENING");
        transaction.setDescription("Opening balances");
        transaction.setReference(reference);
        transaction.setStatus(TransactionStatus.DRAFT);
        transaction.setTotalDebit(debitAmount);
        transaction.setTotalCredit(creditAmount);
        transaction.addEntry(new TransactionEntry(transaction, debitAccount, debitAmount, BigDecimal.ZERO));
        transaction.addEntry(new TransactionEntry(transaction, creditAccount, BigDecimal.ZERO, creditAmount));
        transactionRepository.save(transaction);
        transaction.setStatus(TransactionStatus.POSTED);
        transactionRepository.update(transaction);
        return transaction;
    }

    private Transaction saveDraft(String number, LocalDate date,
                                  Account debitAccount, BigDecimal debitAmount, BigDecimal debitCredit,
                                  Account creditAccount, BigDecimal creditDebit, BigDecimal creditAmount) {
        Transaction transaction = new Transaction();
        transaction.setNumber(number);
        transaction.setDate(date);
        transaction.setType("INCOME");
        transaction.setDescription("Test " + number);
        transaction.setReference("REF-" + number);
        transaction.setStatus(TransactionStatus.DRAFT);
        transaction.setTotalDebit(debitAmount);
        transaction.setTotalCredit(creditAmount);
        transaction.addEntry(new TransactionEntry(transaction, debitAccount, debitAmount, debitCredit));
        transaction.addEntry(new TransactionEntry(transaction, creditAccount, creditDebit, creditAmount));
        transactionRepository.save(transaction);
        return transaction;
    }
}
