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
import com.econovafx.modules.reporting.repository.FinancialReportRepository;
import io.ebean.DB;
import io.ebean.Database;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
