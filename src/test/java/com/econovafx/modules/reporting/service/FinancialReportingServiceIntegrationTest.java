package com.econovafx.modules.reporting.service;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.accounting.model.TransactionStatus;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import com.econovafx.modules.reporting.model.FinancialReport;
import com.econovafx.modules.reporting.model.ReportLine;
import com.econovafx.modules.reporting.repository.FinancialReportRepository;
import io.ebean.DB;
import io.ebean.Database;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(TestDatabaseExtension.class)
class FinancialReportingServiceIntegrationTest {

    private Database db;
    private AccountRepository accountRepository;
    private TransactionRepository transactionRepository;
    private FinancialReportingService service;

    @BeforeEach
    void setUp() {
        db = DB.getDefault();
        accountRepository = new AccountRepository(db);
        transactionRepository = new TransactionRepository(db);
        service = new FinancialReportingService(new FinancialReportRepository(db),
                accountRepository, transactionRepository);

        db.sqlUpdate("SET REFERENTIAL_INTEGRITY FALSE").execute();
        db.sqlUpdate("DELETE FROM transaction_entries").execute();
        db.sqlUpdate("DELETE FROM transactions").execute();
        db.sqlUpdate("DELETE FROM accounts").execute();
        db.sqlUpdate("DELETE FROM financial_reports").execute();
        db.sqlUpdate("SET REFERENTIAL_INTEGRITY TRUE").execute();
    }

    @Test
    void balanceSheetContainsPostedAccountMovements() {
        Account cash = accountRepository.save(new Account("1100", "Caja", AccountType.ASSET));
        Account capital = accountRepository.save(new Account("3000", "Capital", AccountType.EQUITY));

        Transaction transaction = new Transaction();
        transaction.setNumber("TXN-2026-000001");
        transaction.setDate(LocalDate.of(2026, 3, 1));
        transaction.setType("INCOME");
        transaction.setDescription("Aporte de capital");
        transaction.setStatus(TransactionStatus.POSTED);
        transaction.setTotalDebit(BigDecimal.valueOf(1000));
        transaction.setTotalCredit(BigDecimal.valueOf(1000));
        transaction.addEntry(new TransactionEntry(transaction, cash, BigDecimal.valueOf(1000), BigDecimal.ZERO));
        transaction.addEntry(new TransactionEntry(transaction, capital, BigDecimal.ZERO, BigDecimal.valueOf(1000)));
        transactionRepository.save(transaction);

        FinancialReport report = service.generateBalanceSheet(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 2026);

        assertTrue(report.getLines().stream()
                        .anyMatch(line -> "1100".equals(line.getAccountCode())),
                "Balance sheet should contain the cash movement: " + report.getLines());
    }

    @Test
    void incomeStatementReportsRevenueExpensesAndNetIncome() {
        createRevenueAndExpenseMovements();

        FinancialReport report = service.generateIncomeStatement(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 2026);

        assertEquals(FinancialReport.ReportType.INCOME_STATEMENT, report.getReportType());
        assertLine(report, "TOTAL REVENUE", "0", "1000.00", "-1000.00");
        assertLine(report, "TOTAL EXPENSES", "400.00", "0", "400.00");
        assertLine(report, "NET INCOME/(LOSS)", "0", "600.00", "600.00");
    }

    @Test
    void trialBalanceAddsDebitsAndCredits() {
        createTrialBalanceMovements();

        FinancialReport report = service.generateTrialBalance(LocalDate.of(2026, 12, 31), 2026);

        assertEquals(FinancialReport.ReportType.TRIAL_BALANCE, report.getReportType());
        assertLine(report, "TOTALS", "1000.00", "1000.00", "0");
        assertTrue(report.getGeneratedData().contains("Debits: 1000.00"));
        assertTrue(report.getGeneratedData().contains("Credits: 1000.00"));
    }

    @Test
    void cashFlowStatementClassifiesTransactionsByDescription() {
        createCashFlowTransaction("Operating inflow", "100.00");
        createCashFlowTransaction("Investing sale", "50.00");
        createCashFlowTransaction("Financing loan", "25.00");
        createCashFlowTransaction("Other movement", "999.00");

        FinancialReport report = service.generateCashFlowStatement(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 2026);

        assertLine(report, "Cash Flow from Operating Activities", "100.00", "0", "100.00");
        assertLine(report, "Cash Flow from Investing Activities", "50.00", "0", "50.00");
        assertLine(report, "Cash Flow from Financing Activities", "25.00", "0", "25.00");
        assertLine(report, "NET CASH FLOW", "175.00", "0", "175.00");
    }

    @Test
    void reportsCanBeRetrievedAndFinalizedOnlyOnce() {
        FinancialReport report = service.generateBalanceSheet(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 2026);
        assertFalse(report.isFinal());
        assertNotNull(report.getId());

        assertTrue(service.getAllReports().stream().anyMatch(candidate -> report.getId().equals(candidate.getId())));
        assertTrue(service.getReportById(report.getId()).isPresent());

        FinancialReport finalized = service.finalizeReport(report.getId());
        assertTrue(finalized.isFinal());
        assertThrows(IllegalStateException.class, () -> service.finalizeReport(report.getId()));
        assertThrows(RuntimeException.class, () -> service.finalizeReport(999999L));
    }

    private void createRevenueAndExpenseMovements() {
        Account cash = accountRepository.save(new Account("1100", "Caja", AccountType.ASSET));
        Account revenue = accountRepository.save(new Account("4000", "Ventas", AccountType.REVENUE));
        Account expense = accountRepository.save(new Account("5000", "Gastos", AccountType.EXPENSE));

        Transaction transaction = new Transaction();
        transaction.setNumber("TXN-2026-000010");
        transaction.setDate(LocalDate.of(2026, 3, 1));
        transaction.setType("JOURNAL");
        transaction.setDescription("Revenue and expense");
        transaction.setStatus(TransactionStatus.POSTED);
        transaction.addEntry(new TransactionEntry(transaction, cash, new BigDecimal("1000.00"), BigDecimal.ZERO));
        transaction.addEntry(new TransactionEntry(transaction, revenue, BigDecimal.ZERO, new BigDecimal("1000.00")));
        transaction.addEntry(new TransactionEntry(transaction, expense, new BigDecimal("400.00"), BigDecimal.ZERO));
        transaction.addEntry(new TransactionEntry(transaction, cash, BigDecimal.ZERO, new BigDecimal("400.00")));
        transaction.recalculateTotals();
        transactionRepository.save(transaction);
    }

    private void createTrialBalanceMovements() {
        Account cash = accountRepository.save(new Account("1100", "Caja", AccountType.ASSET));
        Account accumulated = accountRepository.save(new Account("1200", "Depreciacion acumulada", AccountType.ASSET));

        Transaction transaction = new Transaction();
        transaction.setNumber("TXN-2026-000020");
        transaction.setDate(LocalDate.of(2026, 3, 1));
        transaction.setType("JOURNAL");
        transaction.setDescription("Trial balance movement");
        transaction.setStatus(TransactionStatus.POSTED);
        transaction.addEntry(new TransactionEntry(transaction, cash, new BigDecimal("1000.00"), BigDecimal.ZERO));
        transaction.addEntry(new TransactionEntry(transaction, accumulated, BigDecimal.ZERO, new BigDecimal("1000.00")));
        transaction.recalculateTotals();
        transactionRepository.save(transaction);
    }

    private void createCashFlowTransaction(String description, String amount) {
        Account cash = accountRepository.findByCode("1100")
                .orElseGet(() -> accountRepository.save(new Account("1100", "Caja", AccountType.ASSET)));
        Transaction transaction = new Transaction();
        transaction.setNumber("TXN-2026-" + Math.abs(description.hashCode()));
        transaction.setDate(LocalDate.of(2026, 4, 1));
        transaction.setType("JOURNAL");
        transaction.setDescription(description);
        transaction.setStatus(TransactionStatus.POSTED);
        transaction.addEntry(new TransactionEntry(transaction, cash, new BigDecimal(amount), BigDecimal.ZERO));
        transaction.recalculateTotals();
        transactionRepository.save(transaction);
    }

    private void assertLine(FinancialReport report, String description,
                            String debit, String credit, String balance) {
        ReportLine line = report.getLines().stream()
                .filter(candidate -> description.equals(candidate.getDescription()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing line " + description + " in " + report.getLines()));
        assertEquals(0, new BigDecimal(debit).compareTo(line.getDebitAmount()), description + " debit");
        assertEquals(0, new BigDecimal(credit).compareTo(line.getCreditAmount()), description + " credit");
        assertEquals(0, new BigDecimal(balance).compareTo(line.getBalance()), description + " balance");
    }
}
