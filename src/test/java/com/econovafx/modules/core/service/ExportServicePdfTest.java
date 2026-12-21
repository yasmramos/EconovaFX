package com.econovafx.modules.core.service;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.accounting.model.TransactionStatus;
import com.econovafx.modules.accounting.repository.AccountRepository;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import com.econovafx.modules.accounting.service.AccountingReportService;
import com.econovafx.modules.bank.model.BankReconciliation;
import com.econovafx.modules.core.model.Company;
import io.ebean.Database;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockitoAnnotations;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Test class for ExportService PDF generation.
 * Generated PDFs are exported to the export_pdf/ directory for visual verification.
 */
@ExtendWith(TestDatabaseExtension.class)
public class ExportServicePdfTest {

    private ExportService exportService;

    private static final String EXPORT_DIR = "export_pdf";

    @BeforeEach
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        exportService = new ExportService();
        
        // Create export directory if it doesn't exist
        File dir = new File(EXPORT_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }

    @Test
    public void testExportTransactionToPdf_GeneratesValidPdf() throws IOException {
        // Arrange: Create a sample transaction
        Transaction transaction = createSampleTransaction();
        
        // Act: Generate PDF
        byte[] pdfContent = exportService.exportTransactionToPdf(transaction);
        
        // Assert: PDF is not null and has content
        assertNotNull(pdfContent);
        assertTrue(pdfContent.length > 0, "PDF should have content");
        
        // Export PDF to file for visual verification
        String fileName = EXPORT_DIR + "/transaction_voucher_" + transaction.getNumber() + ".pdf";
        savePdfToFile(pdfContent, fileName);
        
        // Verify file was created
        File pdfFile = new File(fileName);
        assertTrue(pdfFile.exists(), "PDF file should be created in " + EXPORT_DIR);
        assertTrue(pdfFile.length() > 0, "PDF file should not be empty");
        
        System.out.println("Transaction voucher PDF generated: " + pdfFile.getAbsolutePath());
    }

    @Test
    public void testExportBankReconciliationToPdf_GeneratesValidPdf() throws IOException {
        // Arrange: Create a sample bank reconciliation
        BankReconciliation reconciliation = createSampleBankReconciliation();
        
        // Act: Generate PDF
        byte[] pdfContent = exportService.exportBankReconciliationToPdf(reconciliation);
        
        // Assert: PDF is not null and has content
        assertNotNull(pdfContent);
        assertTrue(pdfContent.length > 0, "PDF should have content");
        
        // Export PDF to file for visual verification
        String fileName = EXPORT_DIR + "/bank_reconciliation_" + reconciliation.getId() + ".pdf";
        savePdfToFile(pdfContent, fileName);
        
        // Verify file was created
        File pdfFile = new File(fileName);
        assertTrue(pdfFile.exists(), "PDF file should be created in " + EXPORT_DIR);
        assertTrue(pdfFile.length() > 0, "PDF file should not be empty");
        
        System.out.println("Bank reconciliation PDF generated: " + pdfFile.getAbsolutePath());
    }

    @Test
    public void testExportBalanceSheetToPdf_GeneratesValidPdf() throws IOException {
        // Arrange: Create sample accounts
        List<Account> accounts = createSampleAccountsForFinancialStatements();
        LocalDate startDate = LocalDate.now().withDayOfMonth(1);
        LocalDate endDate = LocalDate.now();
        
        // Act: Generate PDF
        byte[] pdfContent = exportService.exportBalanceSheetToPdf(accounts, startDate, endDate);
        
        // Assert: PDF is not null and has content
        assertNotNull(pdfContent);
        assertTrue(pdfContent.length > 0, "PDF should have content");
        
        // Export PDF to file for visual verification
        String fileName = EXPORT_DIR + "/balance_sheet.pdf";
        savePdfToFile(pdfContent, fileName);
        
        // Verify file was created
        File pdfFile = new File(fileName);
        assertTrue(pdfFile.exists(), "PDF file should be created in " + EXPORT_DIR);
        assertTrue(pdfFile.length() > 0, "PDF file should not be empty");
        
        System.out.println("Balance Sheet PDF generated: " + pdfFile.getAbsolutePath());
    }

    @Test
    public void testExportIncomeStatementToPdf_GeneratesValidPdf() throws IOException {
        // Arrange: Create sample accounts
        List<Account> accounts = createSampleAccountsForFinancialStatements();
        LocalDate startDate = LocalDate.now().withDayOfMonth(1);
        LocalDate endDate = LocalDate.now();
        
        // Act: Generate PDF
        byte[] pdfContent = exportService.exportIncomeStatementToPdf(accounts, startDate, endDate);
        
        // Assert: PDF is not null and has content
        assertNotNull(pdfContent);
        assertTrue(pdfContent.length > 0, "PDF should have content");
        
        // Export PDF to file for visual verification
        String fileName = EXPORT_DIR + "/income_statement.pdf";
        savePdfToFile(pdfContent, fileName);
        
        // Verify file was created
        File pdfFile = new File(fileName);
        assertTrue(pdfFile.exists(), "PDF file should be created in " + EXPORT_DIR);
        assertTrue(pdfFile.length() > 0, "PDF file should not be empty");
        
        System.out.println("Income Statement PDF generated: " + pdfFile.getAbsolutePath());
    }

    @Test
    public void testBalanceSheetPdf_UsesRealPostedBalances() throws IOException {
        Database db = io.ebean.DB.getDefault();
        TransactionRepository transactionRepository = new TransactionRepository(db);
        AccountRepository accountRepository = new AccountRepository(db);
        ExportService service = new ExportService(transactionRepository);

        try {
            db.sqlUpdate("SET REFERENTIAL_INTEGRITY FALSE").execute();
        } catch (Exception ignored) {
        }
        try { db.sqlUpdate("DELETE FROM transaction_entries").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM transactions").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM accounts").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("SET REFERENTIAL_INTEGRITY TRUE").execute(); } catch (Exception ignored) {}

        Account cash = persistAccount(accountRepository, "1100", "Caja", AccountType.ASSET);
        Account revenue = persistAccount(accountRepository, "4000", "Ventas", AccountType.REVENUE);
        postTransaction(transactionRepository, "TXN-2026-000101", LocalDate.now(),
                cash, new BigDecimal("1234.56"), revenue, new BigDecimal("1234.56"));

        List<Account> accounts = List.of(cash, revenue);
        byte[] pdf = service.exportBalanceSheetToPdf(accounts, LocalDate.now().minusDays(1), LocalDate.now());
        String text = extractText(pdf);

        assertTrue(text.contains("1234.56"),
                "Balance Sheet PDF must show the posted balance, not zeros. Got:\n" + text);
    }

    @Test
    public void testIncomeStatementPdf_UsesRealPeriodBalances() throws IOException {
        Database db = io.ebean.DB.getDefault();
        TransactionRepository transactionRepository = new TransactionRepository(db);
        AccountRepository accountRepository = new AccountRepository(db);
        ExportService service = new ExportService(transactionRepository);

        try {
            db.sqlUpdate("SET REFERENTIAL_INTEGRITY FALSE").execute();
        } catch (Exception ignored) {
        }
        try { db.sqlUpdate("DELETE FROM transaction_entries").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM transactions").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("DELETE FROM accounts").execute(); } catch (Exception ignored) {}
        try { db.sqlUpdate("SET REFERENTIAL_INTEGRITY TRUE").execute(); } catch (Exception ignored) {}

        Account cash = persistAccount(accountRepository, "1100", "Caja", AccountType.ASSET);
        Account revenue = persistAccount(accountRepository, "4000", "Ventas", AccountType.REVENUE);
        postTransaction(transactionRepository, "TXN-2026-000102", LocalDate.now(),
                cash, new BigDecimal("987.65"), revenue, new BigDecimal("987.65"));

        List<Account> accounts = List.of(cash, revenue);
        byte[] pdf = service.exportIncomeStatementToPdf(accounts, LocalDate.now().minusDays(1), LocalDate.now());
        String text = extractText(pdf);

        assertTrue(text.contains("987.65"),
                "Income Statement PDF must show the posted balance, not zeros. Got:\n" + text);
    }

    @Test
    public void testExportTrialBalanceToPdf_MatchesOfficialLayout() throws IOException {
        AccountingReportService.TrialBalanceReport report =
                new AccountingReportService.TrialBalanceReport(
                        LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 31),
                        LocalDate.of(2024, 1, 1),
                        List.of(
                                new AccountingReportService.TrialBalanceLine(
                                        "101", "Efectivo en caja MN", AccountType.ASSET,
                                        new BigDecimal("6625.00"), BigDecimal.ZERO,
                                        new BigDecimal("82735.68"), BigDecimal.ZERO,
                                        new BigDecimal("6625.00"), new BigDecimal("82735.68")),
                                new AccountingReportService.TrialBalanceLine(
                                        "101.20", "Efectivo para cambios", AccountType.ASSET,
                                        BigDecimal.ZERO, BigDecimal.ZERO,
                                        new BigDecimal("2200.00"), BigDecimal.ZERO,
                                        BigDecimal.ZERO, new BigDecimal("2200.00")),
                                new AccountingReportService.TrialBalanceLine(
                                        "409", "Cuentas por Pagar a Corto Plazo Otros Suministradores",
                                        AccountType.LIABILITY,
                                        BigDecimal.ZERO, new BigDecimal("6625.00"),
                                        BigDecimal.ZERO, new BigDecimal("84935.68"),
                                        new BigDecimal("-6625.00"), new BigDecimal("-84935.68"))),
                        new BigDecimal("6625.00"), new BigDecimal("6625.00"),
                        new BigDecimal("84935.68"), new BigDecimal("84935.68"));

        Company company = new Company("CNA CIRCULO SOCIAL EL ASIENTO", "01", "318570275");

        byte[] pdf = exportService.exportTrialBalanceToPdf(report, company, "2024-Enero",
                "MONEDA NACIONAL", "Emilio", "DALGYS ZURITA JAIME", "DANY LOPEZ JAIME");

        assertNotNull(pdf);
        assertTrue(pdf.length > 0, "Trial balance PDF should have content");

        String text = extractText(pdf);
        assertTrue(text.contains("Balance de Comprobación de Saldos"), text);
        assertTrue(text.contains("318570275"), text);
        assertTrue(text.contains("2024-Enero"), text);
        assertTrue(text.contains("MONEDA NACIONAL"), text);
        assertTrue(text.contains("101.20"), text);
        assertTrue(text.contains("$82,735.68"), text);
        assertTrue(text.contains("$6,625.00"), text);
        assertTrue(text.contains("$0.00"), text);
        assertTrue(text.contains("Total Período"), text);
        assertTrue(text.contains("Total Acumulado"), text);
        assertTrue(text.contains("Contador:"), text);
        assertTrue(text.contains("Director:"), text);

        savePdfToFile(pdf, EXPORT_DIR + "/trial_balance.pdf");
        File pdfFile = new File(EXPORT_DIR + "/trial_balance.pdf");
        assertTrue(pdfFile.exists(), "Trial balance PDF should be written to " + EXPORT_DIR);
    }

    @Test
    public void testExportIncomeStatementReportToPdf_MatchesOfficialLayout() throws IOException {
        AccountingReportService.IncomeStatementReport report =
                new AccountingReportService.IncomeStatementReport(
                        LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 31),
                        LocalDate.of(2024, 1, 1),
                        List.of(
                                new AccountingReportService.IncomeStatementLine(
                                        "903", "Ventas de Mercancias p/ Elaborar MN",
                                        AccountType.REVENUE,
                                        new BigDecimal("9422.00"), new BigDecimal("9422.00")),
                                new AccountingReportService.IncomeStatementLine(
                                        "905", "Venta Minorista  Merc. Listo  p/ Venta OEE MN",
                                        AccountType.REVENUE,
                                        new BigDecimal("1086067.00"), new BigDecimal("1086067.00"))),
                        List.of(
                                new AccountingReportService.IncomeStatementLine(
                                        "805", "Impuesto de la mercancia para la venta",
                                        AccountType.EXPENSE,
                                        new BigDecimal("95929.40"), new BigDecimal("95929.40")),
                                new AccountingReportService.IncomeStatementLine(
                                        "814", "Costo Venta Comercio Alimimento MN",
                                        AccountType.EXPENSE,
                                        new BigDecimal("4500.00"), new BigDecimal("4500.00")),
                                new AccountingReportService.IncomeStatementLine(
                                        "816", "Costo de Venta Gastronomia",
                                        AccountType.EXPENSE,
                                        new BigDecimal("817670.67"), new BigDecimal("817670.67")),
                                new AccountingReportService.IncomeStatementLine(
                                        "826", "Gasto de operaciones MN",
                                        AccountType.EXPENSE,
                                        new BigDecimal("34528.26"), new BigDecimal("34528.26")),
                                new AccountingReportService.IncomeStatementLine(
                                        "835", "Gastos financiero MN",
                                        AccountType.EXPENSE,
                                        new BigDecimal("110.00"), new BigDecimal("110.00")),
                                new AccountingReportService.IncomeStatementLine(
                                        "836", "Gastos Financieros",
                                        AccountType.EXPENSE,
                                        new BigDecimal("9592.94"), new BigDecimal("9592.94"))),
                        new BigDecimal("1095489.00"), new BigDecimal("1095489.00"),
                        new BigDecimal("962331.27"), new BigDecimal("962331.27"),
                        new BigDecimal("133157.73"), new BigDecimal("133157.73"));

        Company company = new Company("CNA CIRCULO SOCIAL EL ASIENTO", "01", "318570275");

        byte[] pdf = exportService.exportIncomeStatementReportToPdf(report, company, "2024-Enero",
                "MONEDA NACIONAL", "Emilio", "DALGYS ZURITA JAIME", "DANY LOPEZ JAIME");

        assertNotNull(pdf);
        assertTrue(pdf.length > 0, "Income statement PDF should have content");

        String text = extractText(pdf);
        assertTrue(text.contains("Estado de Rendimiento Financiero"), text);
        assertTrue(text.contains("318570275"), text);
        assertTrue(text.contains("2024-Enero"), text);
        assertTrue(text.contains("MONEDA NACIONAL"), text);
        assertTrue(text.contains("INGRESOS"), text);
        assertTrue(text.contains("EGRESOS"), text);
        assertTrue(text.contains("SubTotal"), text);
        assertTrue(text.contains("Resultado"), text);
        assertTrue(text.contains("$1,095,489.00"), text);
        assertTrue(text.contains("$962,331.27"), text);
        assertTrue(text.contains("$133,157.73"), text);
        assertTrue(text.contains("Contador:"), text);
        assertTrue(text.contains("Director:"), text);

        savePdfToFile(pdf, EXPORT_DIR + "/income_statement_official.pdf");
        File pdfFile = new File(EXPORT_DIR + "/income_statement_official.pdf");
        assertTrue(pdfFile.exists(), "Income statement PDF should be written to " + EXPORT_DIR);
    }

    @Test
    public void testExportTrialBalanceToPdf_PaginatesLongReports() throws IOException {
        List<AccountingReportService.TrialBalanceLine> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 1; i <= 60; i++) {
            BigDecimal amount = BigDecimal.valueOf(i);
            total = total.add(amount);
            lines.add(new AccountingReportService.TrialBalanceLine(
                    String.valueOf(i), "Cuenta de prueba " + i, AccountType.ASSET,
                    amount, BigDecimal.ZERO, amount, BigDecimal.ZERO, amount, amount));
        }
        AccountingReportService.TrialBalanceReport report =
                new AccountingReportService.TrialBalanceReport(
                        LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 31),
                        LocalDate.of(2024, 1, 1), lines,
                        total, BigDecimal.ZERO, total, BigDecimal.ZERO);

        byte[] pdf = exportService.exportTrialBalanceToPdf(report,
                new Company("Empresa de prueba", "01", "123456789"),
                "2024-Enero", "MONEDA NACIONAL", "Emilio", "", "");

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertTrue(document.getNumberOfPages() > 1,
                    "A 60-line trial balance must continue on a second page");
        }
    }

    private Account persistAccount(AccountRepository repository, String code, String name, AccountType type) {
        Account account = new Account(code, name, type);
        account.setBalance(BigDecimal.ZERO);
        repository.save(account);
        return account;
    }

    private void postTransaction(TransactionRepository repository, String number, LocalDate date,
                                 Account debitAccount, BigDecimal amount,
                                 Account creditAccount, BigDecimal creditAmount) {
        Transaction transaction = new Transaction();
        transaction.setNumber(number);
        transaction.setDate(date);
        transaction.setType("INCOME");
        transaction.setDescription("Export test " + number);
        transaction.setReference("REF-" + number);
        transaction.setStatus(TransactionStatus.POSTED);
        transaction.setTotalDebit(amount);
        transaction.setTotalCredit(creditAmount);
        transaction.addEntry(new TransactionEntry(transaction, debitAccount, amount, BigDecimal.ZERO));
        transaction.addEntry(new TransactionEntry(transaction, creditAccount, BigDecimal.ZERO, creditAmount));
        repository.save(transaction);
    }

    private String extractText(byte[] pdfContent) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdfContent)) {
            return new PDFTextStripper().getText(document);
        }
    }

    /**
     * Helper method to save PDF content to a file
     */
    private void savePdfToFile(byte[] pdfContent, String fileName) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(fileName)) {
            fos.write(pdfContent);
            fos.flush();
        }
    }

    /**
     * Creates a sample transaction for testing
     */
    private Transaction createSampleTransaction() {
        return createSampleTransactionWithNumber("VC-000001");
    }

    /**
     * Creates a sample transaction with a specific number
     */
    private Transaction createSampleTransactionWithNumber(String number) {
        Transaction transaction = new Transaction();
        transaction.setId(1L);
        transaction.setNumber(number);
        transaction.setDate(LocalDate.now());
        transaction.setType("VC");
        transaction.setDescription("Test transaction for PDF export");
        transaction.setIsPosted(true);
        
        // Create accounts for entries
        Account account1 = new Account();
        account1.setId(1L);
        account1.setCode("101.001");
        account1.setName("Caja - Moneda Nacional");
        
        Account account2 = new Account();
        account2.setId(2L);
        account2.setCode("401.001");
        account2.setName("Ventas");
        
        // Add transaction entries
        List<TransactionEntry> entries = new ArrayList<>();
        
        TransactionEntry entry1 = new TransactionEntry();
        entry1.setId(1L);
        entry1.setAccount(account1);
        entry1.setDebitAmount(new BigDecimal("1000.00"));
        entry1.setCreditAmount(BigDecimal.ZERO);
        entry1.setDescription("Debit entry");
        entries.add(entry1);
        
        TransactionEntry entry2 = new TransactionEntry();
        entry2.setId(2L);
        entry2.setAccount(account2);
        entry2.setDebitAmount(BigDecimal.ZERO);
        entry2.setCreditAmount(new BigDecimal("1000.00"));
        entry2.setDescription("Credit entry");
        entries.add(entry2);
        
        transaction.setEntries(entries);
        
        return transaction;
    }

    /**
     * Creates a sample bank reconciliation for testing
     */
    private BankReconciliation createSampleBankReconciliation() {
        BankReconciliation reconciliation = new BankReconciliation();
        reconciliation.setId(1L);
        reconciliation.setBankAccountId(1L);
        reconciliation.setReconciliationNumber("RC-000001");
        reconciliation.setStatementDate(LocalDate.now());
        reconciliation.setBankBalance(new BigDecimal("50000.00"));
        reconciliation.setSystemBalance(new BigDecimal("49500.00"));
        reconciliation.setReconciledBalance(new BigDecimal("50500.00"));
        reconciliation.setStatus(BankReconciliation.Status.COMPLETED);
        
        // Add bank items
        List<com.econovafx.modules.bank.model.ReconciliationItem> bankItems = new ArrayList<>();
        
        com.econovafx.modules.bank.model.ReconciliationItem item1 = 
            new com.econovafx.modules.bank.model.ReconciliationItem();
        item1.setId(1L);
        item1.setDate(LocalDate.now().minusDays(5));
        item1.setDescription("Check #1234");
        item1.setAmount(new BigDecimal("500.00"));
        item1.setOriginType(com.econovafx.modules.bank.model.ReconciliationItem.OriginType.BANK);
        item1.setReconciled(false);
        bankItems.add(item1);
        
        com.econovafx.modules.bank.model.ReconciliationItem item2 = 
            new com.econovafx.modules.bank.model.ReconciliationItem();
        item2.setId(2L);
        item2.setDate(LocalDate.now().minusDays(3));
        item2.setDescription("Deposit #5678");
        item2.setAmount(new BigDecimal("2000.00"));
        item2.setOriginType(com.econovafx.modules.bank.model.ReconciliationItem.OriginType.BANK);
        item2.setReconciled(false);
        bankItems.add(item2);
        
        reconciliation.setBankItems(bankItems);
        
        return reconciliation;
    }

    /**
     * Creates sample accounts for financial statement tests
     */
    private List<Account> createSampleAccountsForFinancialStatements() {
        List<Account> accounts = new ArrayList<>();
        
        // Asset account
        Account assetAccount = new Account();
        assetAccount.setId(1L);
        assetAccount.setCode("101.001");
        assetAccount.setName("Caja - Moneda Nacional");
        assetAccount.setType(com.econovafx.modules.accounting.model.AccountType.ASSET);
        accounts.add(assetAccount);
        
        // Liability account
        Account liabilityAccount = new Account();
        liabilityAccount.setId(2L);
        liabilityAccount.setCode("201.001");
        liabilityAccount.setName("Cuentas por Pagar");
        liabilityAccount.setType(com.econovafx.modules.accounting.model.AccountType.LIABILITY);
        accounts.add(liabilityAccount);
        
        // Equity account
        Account equityAccount = new Account();
        equityAccount.setId(3L);
        equityAccount.setCode("301.001");
        equityAccount.setName("Capital Social");
        equityAccount.setType(com.econovafx.modules.accounting.model.AccountType.EQUITY);
        accounts.add(equityAccount);
        
        // Revenue account
        Account revenueAccount = new Account();
        revenueAccount.setId(4L);
        revenueAccount.setCode("401.001");
        revenueAccount.setName("Ventas de Mercancías");
        revenueAccount.setType(com.econovafx.modules.accounting.model.AccountType.REVENUE);
        accounts.add(revenueAccount);
        
        // Expense account
        Account expenseAccount = new Account();
        expenseAccount.setId(5L);
        expenseAccount.setCode("501.001");
        expenseAccount.setName("Gastos de Personal");
        expenseAccount.setType(com.econovafx.modules.accounting.model.AccountType.EXPENSE);
        accounts.add(expenseAccount);
        
        return accounts;
    }
}
