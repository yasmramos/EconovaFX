package com.econovafx.modules.core.service;

import com.econovafx.core.i18n.I18nManager;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.accounting.repository.TransactionRepository;
import com.econovafx.modules.accounting.service.AccountingReportService;
import com.econovafx.modules.bank.model.BankReconciliation;
import com.econovafx.modules.bank.model.ReconciliationItem;
import com.econovafx.modules.billing.model.ThirdParty;
import com.econovafx.modules.core.model.Company;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.stream.Collectors;

/**
 * Service for exporting transactions to PDF and Excel formats
 */
@Singleton
public class ExportService {

    private static final Logger logger = LoggerFactory.getLogger(ExportService.class);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // PDFBox 3 removed the static PDType1Font constants; keep the two fonts
    // the exporters use as shared instances.
    private static final PDType1Font HELVETICA =
            new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font HELVETICA_BOLD =
            new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    // Lower bound for cumulative balance queries. LocalDate.MIN overflows the
    // JDBC DATE mapping, so use an early but representable date.
    private static final LocalDate EPOCH = LocalDate.of(1900, 1, 1);

    // Balance de Comprobación de Saldos layout (A4 portrait, 595 x 842 pt).
    private static final float TRIAL_LEFT = 20;
    private static final float TRIAL_RIGHT = 575;
    private static final float TRIAL_CODE_X = 20;
    private static final float TRIAL_DESCRIPTION_X = 130;
    private static final float TRIAL_PERIOD_DEBIT_RIGHT = 330;
    private static final float TRIAL_PERIOD_CREDIT_RIGHT = 405;
    private static final float TRIAL_ACCUMULATED_DEBIT_RIGHT = 480;
    private static final float TRIAL_ACCUMULATED_CREDIT_RIGHT = 575;
    private static final float TRIAL_CODE_BOUNDARY = 125;
    private static final float TRIAL_DESCRIPTION_BOUNDARY = 275;
    private static final float TRIAL_PERIOD_BOUNDARY = 350;
    private static final float TRIAL_ACCUMULATED_BOUNDARY = 430;
    private static final float TRIAL_ACCUMULATED_CREDIT_BOUNDARY = 505;
    private static final float TRIAL_BOTTOM = 80;
    private static final float TRIAL_FOOTER_Y = 45;
    private static final float INCOME_CODE_X = 20;
    private static final float INCOME_DESCRIPTION_X = 150;
    private static final float INCOME_PERIOD_RIGHT = 420;
    private static final float INCOME_ACCUMULATED_RIGHT = 575;
    private static final float INCOME_SUBTOTAL_LABEL_RIGHT = 360;
    private static final float INCOME_RULE_LEFT = 330;

    private final TransactionRepository transactionRepository;

    // Resource bundle for internationalization
    private static ResourceBundle bundle;

    @Inject
    public ExportService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    public ExportService() {
        this(null);
    }

    /**
     * Gets the resource bundle, initializing it if necessary.
     */
    private static ResourceBundle getBundle() {
        if (bundle == null) {
            bundle = I18nManager.getBundle();
        }
        return bundle;
    }

    /**
     * Export a single transaction to PDF
     * @param transaction the transaction to export
     * @return byte array containing the PDF content
     * @throws IOException if an error occurs during PDF generation
     */
    public byte[] exportTransactionToPdf(Transaction transaction) throws IOException {
        ResourceBundle bundle = getBundle();
        
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);

            PDPageContentStream contentStream = new PDPageContentStream(document, page);
            
            // Title - Comprobante Contable
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 16);
            contentStream.newLineAtOffset(50, 750);
            String voucherTitle = String.format(bundle.getString("report.voucher.title"), transaction.getNumber());
            contentStream.showText(voucherTitle);
            contentStream.endText();

            // Transaction details
            contentStream.beginText();
            contentStream.setFont(HELVETICA, 12);
            contentStream.newLineAtOffset(50, 700);
            contentStream.showText(bundle.getString("report.voucher.date") + ": " + transaction.getDate().format(DATE_FORMATTER));
            contentStream.newLineAtOffset(0, -20);
            contentStream.showText(bundle.getString("report.voucher.type") + ": " + transaction.getType());
            contentStream.newLineAtOffset(0, -20);
            String status = transaction.getIsPosted() ? bundle.getString("report.voucher.status.posted") : bundle.getString("report.voucher.status.draft");
            contentStream.showText(bundle.getString("report.voucher.status") + ": " + status);
            contentStream.newLineAtOffset(0, -20);
            contentStream.showText(bundle.getString("report.voucher.description") + ": " + transaction.getDescription());
            
            // Third party info if exists
            if (transaction.getThirdParty() != null) {
                ThirdParty tp = transaction.getThirdParty();
                contentStream.newLineAtOffset(0, -30);
                contentStream.showText(bundle.getString("report.voucher.third.party") + ": " + tp.getName() + " (" + tp.getIdentificationNumber() + ")");
                contentStream.newLineAtOffset(0, -20);
                contentStream.showText(bundle.getString("report.voucher.third.party.type") + ": " + tp.getType());
            }
            
            contentStream.endText();

            // Table header
            float yPosition = 550;
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 11);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.voucher.account.code"));
            contentStream.newLineAtOffset(150, 0);
            contentStream.showText(bundle.getString("report.voucher.account.name"));
            contentStream.newLineAtOffset(200, 0);
            contentStream.showText(bundle.getString("report.voucher.debit"));
            contentStream.newLineAtOffset(100, 0);
            contentStream.showText(bundle.getString("report.voucher.credit"));
            contentStream.endText();

            // Table lines
            contentStream.moveTo(50, yPosition - 5);
            contentStream.lineTo(550, yPosition - 5);
            contentStream.stroke();

            yPosition -= 25;
            contentStream.setFont(HELVETICA, 10);

            for (TransactionEntry entry : transaction.getEntries()) {
                contentStream.beginText();
                contentStream.newLineAtOffset(50, yPosition);
                contentStream.showText(entry.getAccount().getCode());
                contentStream.newLineAtOffset(150, 0);
                
                String accountName = entry.getAccount().getName();
                if (accountName.length() > 25) {
                    accountName = accountName.substring(0, 22) + "...";
                }
                contentStream.showText(accountName);
                
                contentStream.newLineAtOffset(200, 0);
                contentStream.showText(entry.getDebitAmount().compareTo(BigDecimal.ZERO) > 0 
                    ? entry.getDebitAmount().toPlainString() : "-");
                
                contentStream.newLineAtOffset(100, 0);
                contentStream.showText(entry.getCreditAmount().compareTo(BigDecimal.ZERO) > 0 
                    ? entry.getCreditAmount().toPlainString() : "-");
                
                contentStream.endText();
                yPosition -= 20;
            }

            // Total
            yPosition -= 30;
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.voucher.total.debit") + ": " + transaction.getTotalDebit().toPlainString());
            contentStream.newLineAtOffset(200, 0);
            contentStream.showText(bundle.getString("report.voucher.total.credit") + ": " + transaction.getTotalCredit().toPlainString());
            contentStream.endText();

            contentStream.close();
            
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    /**
     * Export multiple transactions to Excel
     * @param transactions list of transactions to export
     * @return byte array containing the Excel workbook content
     * @throws IOException if an error occurs during Excel generation
     */
    public byte[] exportTransactionsToExcel(List<Transaction> transactions) throws IOException {
        ResourceBundle bundle = getBundle();
        
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Transactions");

            // Create header row
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                bundle.getString("report.voucher.type"),
                bundle.getString("report.voucher.date"),
                bundle.getString("report.voucher.type"),
                bundle.getString("report.voucher.status"),
                bundle.getString("report.voucher.description"), 
                bundle.getString("report.voucher.third.party"),
                bundle.getString("report.thirdparty.id.number"),
                bundle.getString("report.voucher.account.code"), 
                bundle.getString("report.voucher.account.name"),
                bundle.getString("report.voucher.debit"),
                bundle.getString("report.voucher.credit")
            };
            
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // Data rows
            int rowNum = 1;
            for (Transaction transaction : transactions) {
                for (TransactionEntry entry : transaction.getEntries()) {
                    Row row = sheet.createRow(rowNum++);
                    
                    row.createCell(0).setCellValue(transaction.getNumber());
                    row.createCell(1).setCellValue(transaction.getDate().format(DATE_FORMATTER));
                    row.createCell(2).setCellValue(transaction.getType());
                    String status = transaction.getIsPosted() ? bundle.getString("report.voucher.status.posted") : bundle.getString("report.voucher.status.draft");
                    row.createCell(3).setCellValue(status);
                    row.createCell(4).setCellValue(transaction.getDescription());
                    
                    // Third party info
                    if (transaction.getThirdParty() != null) {
                        row.createCell(5).setCellValue(transaction.getThirdParty().getName());
                        row.createCell(6).setCellValue(transaction.getThirdParty().getIdentificationNumber());
                    } else {
                        row.createCell(5).setCellValue("");
                        row.createCell(6).setCellValue("");
                    }
                    
                    row.createCell(7).setCellValue(entry.getAccount().getCode());
                    row.createCell(8).setCellValue(entry.getAccount().getName());
                    row.createCell(9).setCellValue(entry.getDebitAmount().doubleValue());
                    row.createCell(10).setCellValue(entry.getCreditAmount().doubleValue());
                }
            }

            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            return outputStream.toByteArray();
        }
    }

    /**
     * Export a single transaction to Excel
     * @param transaction the transaction to export
     * @return byte array containing the Excel workbook content
     * @throws IOException if an error occurs during Excel generation
     */
    public byte[] exportTransactionToExcel(Transaction transaction) throws IOException {
        return exportTransactionsToExcel(List.of(transaction));
    }
    
    /**
     * Export third parties to Excel file
     * @param thirdParties list of third parties to export
     * @param file the file to write to
     * @throws IOException if an error occurs during Excel generation
     */
    public void exportThirdPartiesToExcel(List<ThirdParty> thirdParties, java.io.File file) throws IOException {
        ResourceBundle bundle = getBundle();
        
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(bundle.getString("report.thirdparty.title"));

            // Create header row
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                bundle.getString("report.thirdparty.name"),
                bundle.getString("report.thirdparty.id.number"),
                bundle.getString("report.thirdparty.type"),
                bundle.getString("report.thirdparty.email"),
                bundle.getString("report.thirdparty.phone"),
                bundle.getString("report.thirdparty.address"), 
                bundle.getString("report.thirdparty.city"),
                bundle.getString("report.thirdparty.country"),
                bundle.getString("report.thirdparty.tax.id"),
                bundle.getString("report.thirdparty.credit.limit"),
                bundle.getString("report.thirdparty.payment.days"), 
                bundle.getString("report.thirdparty.balance"),
                bundle.getString("report.thirdparty.active")
            };
            
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // Data rows
            int rowNum = 1;
            for (ThirdParty tp : thirdParties) {
                Row row = sheet.createRow(rowNum++);
                
                row.createCell(0).setCellValue(tp.getName());
                row.createCell(1).setCellValue(tp.getIdentificationNumber());
                row.createCell(2).setCellValue(tp.getType().toString());
                row.createCell(3).setCellValue(tp.getEmail() != null ? tp.getEmail() : "");
                row.createCell(4).setCellValue(tp.getPhone() != null ? tp.getPhone() : "");
                row.createCell(5).setCellValue(tp.getAddress() != null ? tp.getAddress() : "");
                row.createCell(6).setCellValue(tp.getCity() != null ? tp.getCity() : "");
                row.createCell(7).setCellValue(tp.getCountry() != null ? tp.getCountry() : "");
                row.createCell(8).setCellValue(tp.getTaxId() != null ? tp.getTaxId() : "");
                row.createCell(9).setCellValue(tp.getCreditLimit() != null ? tp.getCreditLimit().doubleValue() : 0.0);
                row.createCell(10).setCellValue(tp.getPaymentDays() != null ? tp.getPaymentDays() : 30);
                row.createCell(11).setCellValue(tp.getCurrentBalance() != null ? tp.getCurrentBalance().doubleValue() : 0.0);
                row.createCell(12).setCellValue(tp.getIsActive() != null && tp.getIsActive() 
                    ? bundle.getString("report.thirdparty.active") 
                    : bundle.getString("report.thirdparty.inactive"));
            }

            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(file)) {
                workbook.write(fos);
            }
            
            logger.info("Exported {} third parties to Excel: {}", thirdParties.size(), file.getAbsolutePath());
        }
    }

    /**
     * Exports third party transactions to an Excel file.
     *
     * @param thirdParty the third party whose transactions are being exported
     * @param transactions the list of transactions to export
     * @param stage the parent stage for the file chooser dialog
     * @throws IOException if an error occurs during Excel generation
     */
    public void exportThirdPartyTransactionsToExcel(ThirdParty thirdParty, List<Transaction> transactions, Stage stage) throws IOException {
        ResourceBundle bundle = getBundle();
        
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(bundle.getString("report.transaction.save.title"));
        fileChooser.setInitialFileName("transactions_" + thirdParty.getIdentificationNumber() + "_" + 
            java.time.LocalDate.now().toString() + ".xlsx");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel Files", "*.xlsx"));
        
        java.io.File file = fileChooser.showSaveDialog(stage);
        if (file == null) {
            return; // User cancelled
        }
        
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Transactions");
            
            // Create header row
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                bundle.getString("report.transaction.date"),
                bundle.getString("report.transaction.voucher.type"),
                bundle.getString("report.transaction.voucher.number"),
                bundle.getString("report.voucher.description"),
                bundle.getString("report.voucher.debit"),
                bundle.getString("report.voucher.credit"),
                bundle.getString("report.transaction.balance")
            };
            
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }
            
            // Add third party info as a comment
            CreationHelper createHelper = workbook.getCreationHelper();
            ClientAnchor anchor = createHelper.createClientAnchor();
            anchor.setCol1(0);
            anchor.setRow1(0);
            anchor.setCol2(3);
            anchor.setRow2(3);
            Drawing<?> drawing = sheet.createDrawingPatriarch();
            RichTextString richText = createHelper.createRichTextString(
                bundle.getString("report.voucher.third.party") + ": " + thirdParty.getName() + 
                "\n" + bundle.getString("report.thirdparty.id.number") + ": " + thirdParty.getIdentificationNumber() + 
                "\n" + bundle.getString("report.voucher.third.party.type") + ": " + thirdParty.getType());
            Comment comment = drawing.createCellComment(anchor);
            comment.setString(richText);
            comment.setAuthor("EconovaFX");
            
            // Data rows with running balance
            int rowNum = 1;
            BigDecimal runningBalance = BigDecimal.ZERO;
            java.time.format.DateTimeFormatter dateFormatter = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd");
            
            for (Transaction transaction : transactions) {
                Row row = sheet.createRow(rowNum++);
                
                row.createCell(0).setCellValue(transaction.getDate().format(dateFormatter));
                row.createCell(1).setCellValue(transaction.getType());
                row.createCell(2).setCellValue(transaction.getNumber());
                row.createCell(3).setCellValue(transaction.getDescription() != null ? transaction.getDescription() : "");
                
                BigDecimal debit = transaction.getTotalDebit() != null ? transaction.getTotalDebit() : BigDecimal.ZERO;
                BigDecimal credit = transaction.getTotalCredit() != null ? transaction.getTotalCredit() : BigDecimal.ZERO;
                
                row.createCell(4).setCellValue(debit.doubleValue());
                row.createCell(5).setCellValue(credit.doubleValue());
                
                runningBalance = runningBalance.add(debit).subtract(credit);
                row.createCell(6).setCellValue(runningBalance.doubleValue());
            }
            
            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(file)) {
                workbook.write(fos);
            }
            
            logger.info("Exported {} transactions to Excel for third party {}: {}", 
                transactions.size(), thirdParty.getName(), file.getAbsolutePath());
        }
    }

    /**
     * Export bank reconciliation to PDF format.
     * @param reconciliation the bank reconciliation to export
     * @return byte array containing the PDF content
     * @throws IOException if an error occurs during PDF generation
     */
    public byte[] exportBankReconciliationToPdf(BankReconciliation reconciliation) throws IOException {
        ResourceBundle bundle = getBundle();
        
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);

            PDPageContentStream contentStream = new PDPageContentStream(document, page);
            
            // Title - Informe de Conciliación Bancaria
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 16);
            contentStream.newLineAtOffset(50, 750);
            contentStream.showText(bundle.getString("report.reconciliation.title"));
            contentStream.endText();

            // Reconciliation details
            contentStream.beginText();
            contentStream.setFont(HELVETICA, 12);
            contentStream.newLineAtOffset(50, 710);
            contentStream.showText(bundle.getString("report.reconciliation.number") + ": " + reconciliation.getReconciliationNumber());
            contentStream.newLineAtOffset(0, -20);
            contentStream.showText(bundle.getString("report.reconciliation.bank.account.id") + ": " + reconciliation.getBankAccountId());
            contentStream.newLineAtOffset(0, -20);
            contentStream.showText(bundle.getString("report.reconciliation.statement.date") + ": " + reconciliation.getStatementDate().format(DATE_FORMATTER));
            contentStream.newLineAtOffset(0, -20);
            contentStream.showText(bundle.getString("report.reconciliation.status") + ": " + reconciliation.getStatus());
            contentStream.newLineAtOffset(0, -20);
            if (reconciliation.getCompletedBy() != null) {
                contentStream.showText(bundle.getString("report.reconciliation.completed.by") + ": " + reconciliation.getCompletedBy());
                contentStream.newLineAtOffset(0, -20);
            }
            if (reconciliation.getCompletedAt() != null) {
                contentStream.showText(bundle.getString("report.reconciliation.completed.at") + ": " + reconciliation.getCompletedAt().format(DATETIME_FORMATTER));
                contentStream.newLineAtOffset(0, -30);
            } else {
                contentStream.newLineAtOffset(0, -30);
            }

            // Balances summary
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.showText(bundle.getString("report.reconciliation.balance.summary"));
            
            contentStream.setFont(HELVETICA, 10);
            contentStream.newLineAtOffset(0, -20);
            contentStream.showText(bundle.getString("report.reconciliation.system.balance") + ": " + reconciliation.getSystemBalance().toPlainString());
            contentStream.newLineAtOffset(0, -15);
            contentStream.showText(bundle.getString("report.reconciliation.bank.balance") + ": " + reconciliation.getBankBalance().toPlainString());
            contentStream.newLineAtOffset(0, -15);
            if (reconciliation.getReconciledBalance() != null) {
                contentStream.showText(bundle.getString("report.reconciliation.reconciled.balance") + ": " + reconciliation.getReconciledBalance().toPlainString());
            }
            contentStream.endText();

            // System Items Table Header
            float yPosition = 450;
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 11);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.reconciliation.system.items"));
            contentStream.endText();
            
            yPosition -= 25;
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 9);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.voucher.date"));
            contentStream.newLineAtOffset(80, 0);
            contentStream.showText(bundle.getString("report.voucher.description"));
            contentStream.newLineAtOffset(200, 0);
            contentStream.showText(bundle.getString("report.transaction.balance"));
            contentStream.newLineAtOffset(80, 0);
            contentStream.showText(bundle.getString("report.reconciliation.reconciled"));
            contentStream.endText();
            
            yPosition -= 20;
            contentStream.setFont(HELVETICA, 9);
            
            for (ReconciliationItem item : reconciliation.getSystemItems()) {
                if (yPosition < 250) {
                    // Add new page if needed
                    page = new PDPage();
                    document.addPage(page);
                    contentStream.close();
                    contentStream = new PDPageContentStream(document, page);
                    yPosition = 700;
                }
                
                contentStream.beginText();
                contentStream.newLineAtOffset(50, yPosition);
                contentStream.showText(item.getDate().format(DATE_FORMATTER));
                contentStream.newLineAtOffset(80, 0);
                String desc = item.getDescription() != null ? item.getDescription() : "";
                if (desc.length() > 25) {
                    desc = desc.substring(0, 22) + "...";
                }
                contentStream.showText(desc);
                contentStream.newLineAtOffset(200, 0);
                contentStream.showText(item.getAmount().toPlainString());
                contentStream.newLineAtOffset(80, 0);
                contentStream.showText(item.getReconciled() ? bundle.getString("report.reconciliation.yes") : bundle.getString("report.reconciliation.no"));
                contentStream.endText();
                
                yPosition -= 15;
            }

            // Bank Items Table Header
            yPosition -= 30;
            if (yPosition < 200) {
                page = new PDPage();
                document.addPage(page);
                contentStream.close();
                contentStream = new PDPageContentStream(document, page);
                yPosition = 700;
            }
            
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 11);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.reconciliation.bank.items"));
            contentStream.endText();
            
            yPosition -= 25;
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 9);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.voucher.date"));
            contentStream.newLineAtOffset(80, 0);
            contentStream.showText(bundle.getString("report.reconciliation.reference"));
            contentStream.newLineAtOffset(100, 0);
            contentStream.showText(bundle.getString("report.voucher.description"));
            contentStream.newLineAtOffset(150, 0);
            contentStream.showText(bundle.getString("report.transaction.balance"));
            contentStream.newLineAtOffset(80, 0);
            contentStream.showText(bundle.getString("report.reconciliation.reconciled"));
            contentStream.endText();
            
            yPosition -= 20;
            contentStream.setFont(HELVETICA, 9);
            
            for (ReconciliationItem item : reconciliation.getBankItems()) {
                if (yPosition < 250) {
                    // Add new page if needed
                    page = new PDPage();
                    document.addPage(page);
                    contentStream.close();
                    contentStream = new PDPageContentStream(document, page);
                    yPosition = 700;
                }
                
                contentStream.beginText();
                contentStream.newLineAtOffset(50, yPosition);
                contentStream.showText(item.getDate().format(DATE_FORMATTER));
                contentStream.newLineAtOffset(80, 0);
                String ref = item.getBankReference() != null ? item.getBankReference() : "";
                contentStream.showText(ref);
                contentStream.newLineAtOffset(100, 0);
                String desc = item.getDescription() != null ? item.getDescription() : "";
                if (desc.length() > 18) {
                    desc = desc.substring(0, 15) + "...";
                }
                contentStream.showText(desc);
                contentStream.newLineAtOffset(150, 0);
                contentStream.showText(item.getAmount().toPlainString());
                contentStream.newLineAtOffset(80, 0);
                contentStream.showText(item.getReconciled() ? bundle.getString("report.reconciliation.yes") : bundle.getString("report.reconciliation.no"));
                contentStream.endText();
                
                yPosition -= 15;
            }

            contentStream.close();
            
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            
            logger.info("Exported bank reconciliation {} to PDF", reconciliation.getReconciliationNumber());
            return baos.toByteArray();
        }
    }

    /**
     * Export Balance Sheet (Balance General) to PDF
     * @param accounts list of all accounts
     * @param startDate start date of the period
     * @param endDate end date of the period
     * @return byte array containing the PDF content
     * @throws IOException if an error occurs during PDF generation
     */
    public byte[] exportBalanceSheetToPdf(List<Account> accounts, LocalDate startDate, LocalDate endDate) throws IOException {
        ResourceBundle bundle = getBundle();
        
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);

            PDPageContentStream contentStream = new PDPageContentStream(document, page);
            
            // Title - Balance General
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 16);
            contentStream.newLineAtOffset(50, 750);
            contentStream.showText(bundle.getString("report.balance_sheet.title"));
            contentStream.endText();
            
            // Date range
            contentStream.beginText();
            contentStream.setFont(HELVETICA, 12);
            contentStream.newLineAtOffset(50, 720);
            String dateRange = String.format(bundle.getString("report.period"), 
                startDate.format(DATE_FORMATTER), endDate.format(DATE_FORMATTER));
            contentStream.showText(dateRange);
            contentStream.endText();
            
            float yPosition = 680;
            
            // Calculate balances by account type
            BigDecimal totalAssets = BigDecimal.ZERO;
            BigDecimal totalLiabilities = BigDecimal.ZERO;
            BigDecimal totalEquity = BigDecimal.ZERO;
            
            // Assets section
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 14);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("account.type.ASSET"));
            contentStream.endText();
            yPosition -= 25;
            
            List<Account> assetAccounts = accounts.stream()
                .filter(a -> a.getType() == AccountType.ASSET)
                .collect(Collectors.toList());
            
            for (Account account : assetAccounts) {
                BigDecimal balance = calculateAccountBalance(account, startDate, endDate);
                if (balance.compareTo(BigDecimal.ZERO) != 0) {
                    contentStream.beginText();
                    contentStream.setFont(HELVETICA, 11);
                    contentStream.newLineAtOffset(60, yPosition);
                    contentStream.showText(account.getCode() + " - " + account.getName());
                    contentStream.newLineAtOffset(350, 0);
                    contentStream.showText(balance.setScale(2, RoundingMode.HALF_UP).toPlainString());
                    contentStream.endText();
                    yPosition -= 18;
                    totalAssets = totalAssets.add(balance);
                }
            }
            
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.newLineAtOffset(60, yPosition);
            contentStream.showText(bundle.getString("report.balance_sheet.total_assets"));
            contentStream.newLineAtOffset(350, 0);
            contentStream.showText(totalAssets.setScale(2, RoundingMode.HALF_UP).toPlainString());
            contentStream.endText();
            yPosition -= 30;
            
            // Liabilities section
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 14);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("account.type.LIABILITY"));
            contentStream.endText();
            yPosition -= 25;
            
            List<Account> liabilityAccounts = accounts.stream()
                .filter(a -> a.getType() == AccountType.LIABILITY)
                .collect(Collectors.toList());
            
            for (Account account : liabilityAccounts) {
                BigDecimal balance = calculateAccountBalance(account, startDate, endDate);
                if (balance.compareTo(BigDecimal.ZERO) != 0) {
                    contentStream.beginText();
                    contentStream.setFont(HELVETICA, 11);
                    contentStream.newLineAtOffset(60, yPosition);
                    contentStream.showText(account.getCode() + " - " + account.getName());
                    contentStream.newLineAtOffset(350, 0);
                    contentStream.showText(balance.setScale(2, RoundingMode.HALF_UP).toPlainString());
                    contentStream.endText();
                    yPosition -= 18;
                    totalLiabilities = totalLiabilities.add(balance);
                }
            }
            
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.newLineAtOffset(60, yPosition);
            contentStream.showText(bundle.getString("report.balance_sheet.total_liabilities"));
            contentStream.newLineAtOffset(350, 0);
            contentStream.showText(totalLiabilities.setScale(2, RoundingMode.HALF_UP).toPlainString());
            contentStream.endText();
            yPosition -= 30;
            
            // Equity section
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 14);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("account.type.EQUITY"));
            contentStream.endText();
            yPosition -= 25;
            
            List<Account> equityAccounts = accounts.stream()
                .filter(a -> a.getType() == AccountType.EQUITY)
                .collect(Collectors.toList());
            
            for (Account account : equityAccounts) {
                BigDecimal balance = calculateAccountBalance(account, startDate, endDate);
                if (balance.compareTo(BigDecimal.ZERO) != 0) {
                    contentStream.beginText();
                    contentStream.setFont(HELVETICA, 11);
                    contentStream.newLineAtOffset(60, yPosition);
                    contentStream.showText(account.getCode() + " - " + account.getName());
                    contentStream.newLineAtOffset(350, 0);
                    contentStream.showText(balance.setScale(2, RoundingMode.HALF_UP).toPlainString());
                    contentStream.endText();
                    yPosition -= 18;
                    totalEquity = totalEquity.add(balance);
                }
            }
            
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.newLineAtOffset(60, yPosition);
            contentStream.showText(bundle.getString("report.balance_sheet.total_equity"));
            contentStream.newLineAtOffset(350, 0);
            contentStream.showText(totalEquity.setScale(2, RoundingMode.HALF_UP).toPlainString());
            contentStream.endText();
            yPosition -= 30;
            
            // Accounting equation verification
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.balance_sheet.equation_check"));
            contentStream.newLineAtOffset(200, 0);
            BigDecimal liabilitiesAndEquity = totalLiabilities.add(totalEquity);
            String equationStatus = totalAssets.compareTo(liabilitiesAndEquity) == 0 ? 
                bundle.getString("report.balance_sheet.balanced") : bundle.getString("report.balance_sheet.not_balanced");
            contentStream.showText(equationStatus);
            contentStream.endText();
            
            contentStream.close();
            
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            
            logger.info("Exported Balance Sheet to PDF for period {} to {}", startDate, endDate);
            return baos.toByteArray();
        }
    }

    /**
     * Export Income Statement (Estado de Resultados) to PDF
     * @param accounts list of all accounts
     * @param startDate start date of the period
     * @param endDate end date of the period
     * @return byte array containing the PDF content
     * @throws IOException if an error occurs during PDF generation
     */
    public byte[] exportIncomeStatementToPdf(List<Account> accounts, LocalDate startDate, LocalDate endDate) throws IOException {
        ResourceBundle bundle = getBundle();
        
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);

            PDPageContentStream contentStream = new PDPageContentStream(document, page);
            
            // Title - Estado de Resultados
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 16);
            contentStream.newLineAtOffset(50, 750);
            contentStream.showText(bundle.getString("report.income_statement.title"));
            contentStream.endText();
            
            // Date range
            contentStream.beginText();
            contentStream.setFont(HELVETICA, 12);
            contentStream.newLineAtOffset(50, 720);
            String dateRange = String.format(bundle.getString("report.period"), 
                startDate.format(DATE_FORMATTER), endDate.format(DATE_FORMATTER));
            contentStream.showText(dateRange);
            contentStream.endText();
            
            float yPosition = 680;
            
            // Calculate balances
            BigDecimal totalRevenue = BigDecimal.ZERO;
            BigDecimal totalExpenses = BigDecimal.ZERO;
            
            // Revenue section
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 14);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("account.type.REVENUE"));
            contentStream.endText();
            yPosition -= 25;
            
            List<Account> revenueAccounts = accounts.stream()
                .filter(a -> a.getType() == AccountType.REVENUE)
                .collect(Collectors.toList());
            
            for (Account account : revenueAccounts) {
                BigDecimal balance = calculateAccountBalance(account, startDate, endDate);
                if (balance.compareTo(BigDecimal.ZERO) != 0) {
                    contentStream.beginText();
                    contentStream.setFont(HELVETICA, 11);
                    contentStream.newLineAtOffset(60, yPosition);
                    contentStream.showText(account.getCode() + " - " + account.getName());
                    contentStream.newLineAtOffset(350, 0);
                    contentStream.showText(balance.setScale(2, RoundingMode.HALF_UP).toPlainString());
                    contentStream.endText();
                    yPosition -= 18;
                    totalRevenue = totalRevenue.add(balance);
                }
            }
            
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.newLineAtOffset(60, yPosition);
            contentStream.showText(bundle.getString("report.income_statement.total_revenue"));
            contentStream.newLineAtOffset(350, 0);
            contentStream.showText(totalRevenue.setScale(2, RoundingMode.HALF_UP).toPlainString());
            contentStream.endText();
            yPosition -= 30;
            
            // Expenses section
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 14);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("account.type.EXPENSE"));
            contentStream.endText();
            yPosition -= 25;
            
            List<Account> expenseAccounts = accounts.stream()
                .filter(a -> a.getType() == AccountType.EXPENSE)
                .collect(Collectors.toList());
            
            for (Account account : expenseAccounts) {
                BigDecimal balance = calculateAccountBalance(account, startDate, endDate);
                if (balance.compareTo(BigDecimal.ZERO) != 0) {
                    contentStream.beginText();
                    contentStream.setFont(HELVETICA, 11);
                    contentStream.newLineAtOffset(60, yPosition);
                    contentStream.showText(account.getCode() + " - " + account.getName());
                    contentStream.newLineAtOffset(350, 0);
                    contentStream.showText(balance.setScale(2, RoundingMode.HALF_UP).toPlainString());
                    contentStream.endText();
                    yPosition -= 18;
                    totalExpenses = totalExpenses.add(balance);
                }
            }
            
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 12);
            contentStream.newLineAtOffset(60, yPosition);
            contentStream.showText(bundle.getString("report.income_statement.total_expenses"));
            contentStream.newLineAtOffset(350, 0);
            contentStream.showText(totalExpenses.setScale(2, RoundingMode.HALF_UP).toPlainString());
            contentStream.endText();
            yPosition -= 30;
            
            // Net Income/Loss
            BigDecimal netIncome = totalRevenue.subtract(totalExpenses);
            contentStream.beginText();
            contentStream.setFont(HELVETICA_BOLD, 14);
            contentStream.newLineAtOffset(50, yPosition);
            contentStream.showText(bundle.getString("report.income_statement.net_income"));
            contentStream.newLineAtOffset(350, 0);
            String resultText = netIncome.compareTo(BigDecimal.ZERO) >= 0 ? 
                bundle.getString("report.income_statement.profit") : bundle.getString("report.income_statement.loss");
            contentStream.showText(resultText + ": " + netIncome.abs().setScale(2, RoundingMode.HALF_UP).toPlainString());
            contentStream.endText();
            
            contentStream.close();
            
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            
            logger.info("Exported Income Statement to PDF for period {} to {}", startDate, endDate);
            return baos.toByteArray();
        }
    }

    /**
     * Exports the official Balance de Comprobación de Saldos to PDF.
     *
     * <p>The layout follows the Resolution 340/2004 printout: company and
     * period metadata in the header, account code and description, net period
     * debit/credit columns, accumulated debit/credit columns, balanced totals
     * and the accountant/director signature lines.
     *
     * @param report        report data
     * @param company       company printed in the header (may be {@code null})
     * @param periodLabel   period label, for example {@code 2024-Enero}
     * @param currencyLabel currency label, for example {@code MONEDA NACIONAL}
     * @param userName      user that generated the report
     * @param accountantName accountant name, or blank for a signature line
     * @param directorName  director name, or blank for a signature line
     * @return PDF bytes
     * @throws IOException if PDF generation fails
     */
    public byte[] exportTrialBalanceToPdf(AccountingReportService.TrialBalanceReport report,
                                          Company company, String periodLabel, String currencyLabel,
                                          String userName, String accountantName,
                                          String directorName) throws IOException {
        try (PDDocument document = new PDDocument()) {
            int pageNumber = 1;
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDPageContentStream content = new PDPageContentStream(document, page);
            float y = drawTrialBalanceHeader(content, company, periodLabel, currencyLabel,
                    userName, pageNumber);

            for (AccountingReportService.TrialBalanceLine line : report.lines()) {
                List<String> description = wrapTrialText(line.accountName(), 33);
                float rowHeight = 14 + Math.max(0, description.size() - 1) * 10;
                if (y - rowHeight < TRIAL_BOTTOM) {
                    drawTrialBalanceFooter(content, accountantName, directorName);
                    content.close();
                    pageNumber++;
                    page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    content = new PDPageContentStream(document, page);
                    y = drawTrialBalanceHeader(content, company, periodLabel, currencyLabel,
                            userName, pageNumber);
                }
                y = drawTrialBalanceRow(content, y, line, description);
            }

            if (y - 50 < TRIAL_BOTTOM) {
                drawTrialBalanceFooter(content, accountantName, directorName);
                content.close();
                pageNumber++;
                page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                content = new PDPageContentStream(document, page);
                y = drawTrialBalanceHeader(content, company, periodLabel, currencyLabel,
                        userName, pageNumber);
            }
            drawTrialBalanceTotals(content, y, report);
            drawTrialBalanceFooter(content, accountantName, directorName);
            content.close();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            logger.info("Exported Trial Balance to PDF for period {} to {}",
                    report.periodStart(), report.periodEnd());
            return baos.toByteArray();
        }
    }

    /**
     * Exports the official Estado de Rendimiento Financiero to PDF.
     *
     * <p>The layout follows the Resolution 340/2004 printout: company and
     * period metadata in the header, a Conceptos column with the account code
     * and description, Período and Acumulado amount columns, revenue and
     * expense subtotals, the period result and the accountant/director
     * signature lines.
     *
     * @param report         report data
     * @param company        company printed in the header (may be {@code null})
     * @param periodLabel    period label, for example {@code 2024-Enero}
     * @param currencyLabel  currency label, for example {@code MONEDA NACIONAL}
     * @param userName       user that generated the report
     * @param accountantName accountant name, or blank for a signature line
     * @param directorName   director name, or blank for a signature line
     * @return PDF bytes
     * @throws IOException if PDF generation fails
     */
    public byte[] exportIncomeStatementReportToPdf(AccountingReportService.IncomeStatementReport report,
                                                   Company company, String periodLabel,
                                                   String currencyLabel, String userName,
                                                   String accountantName, String directorName)
            throws IOException {
        try (PDDocument document = new PDDocument()) {
            int pageNumber = 1;
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDPageContentStream content = new PDPageContentStream(document, page);
            float y = drawIncomeStatementHeader(content, company, periodLabel, currencyLabel,
                    userName, pageNumber);

            y = drawIncomeStatementSection(content, y, "INGRESOS");
            for (AccountingReportService.IncomeStatementLine line : report.revenueLines()) {
                if (y - 20 < TRIAL_BOTTOM) {
                    drawTrialBalanceFooter(content, accountantName, directorName);
                    content.close();
                    pageNumber++;
                    page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    content = new PDPageContentStream(document, page);
                    y = drawIncomeStatementHeader(content, company, periodLabel, currencyLabel,
                            userName, pageNumber);
                }
                y = drawIncomeStatementAccount(content, y, line);
            }
            if (y - 30 < TRIAL_BOTTOM) {
                drawTrialBalanceFooter(content, accountantName, directorName);
                content.close();
                pageNumber++;
                page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                content = new PDPageContentStream(document, page);
                y = drawIncomeStatementHeader(content, company, periodLabel, currencyLabel,
                        userName, pageNumber);
            }
            y = drawIncomeStatementSubtotal(content, y, "SubTotal",
                    report.totalRevenuePeriod(), report.totalRevenueAccumulated());

            y = drawIncomeStatementSection(content, y, "EGRESOS");
            for (AccountingReportService.IncomeStatementLine line : report.expenseLines()) {
                if (y - 20 < TRIAL_BOTTOM) {
                    drawTrialBalanceFooter(content, accountantName, directorName);
                    content.close();
                    pageNumber++;
                    page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    content = new PDPageContentStream(document, page);
                    y = drawIncomeStatementHeader(content, company, periodLabel, currencyLabel,
                            userName, pageNumber);
                }
                y = drawIncomeStatementAccount(content, y, line);
            }
            if (y - 50 < TRIAL_BOTTOM) {
                drawTrialBalanceFooter(content, accountantName, directorName);
                content.close();
                pageNumber++;
                page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                content = new PDPageContentStream(document, page);
                y = drawIncomeStatementHeader(content, company, periodLabel, currencyLabel,
                        userName, pageNumber);
            }
            y = drawIncomeStatementSubtotal(content, y, "SubTotal",
                    report.totalExpensePeriod(), report.totalExpenseAccumulated());
            drawIncomeStatementResult(content, y, report.resultPeriod(), report.resultAccumulated());

            drawTrialBalanceFooter(content, accountantName, directorName);
            content.close();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            logger.info("Exported Income Statement to PDF for period {} to {}",
                    report.periodStart(), report.periodEnd());
            return baos.toByteArray();
        }
    }

    private float drawIncomeStatementHeader(PDPageContentStream content, Company company,
                                            String periodLabel, String currencyLabel,
                                            String userName, int pageNumber) throws IOException {
        float y = 800;
        String nif = company != null ? trialText(company.getNif()) : "";
        String name = company != null ? trialText(company.getName()) : "";
        String code = company != null ? trialText(company.getCode()) : "";

        writeTrialText(content, HELVETICA_BOLD, 9, TRIAL_LEFT, y, "EconovaFX");
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y,
                "Fecha : " + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yy")));
        y -= 14;
        writeTrialText(content, HELVETICA, 9, TRIAL_LEFT, y, (nif + " " + name).trim());
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y, "Página : " + pageNumber);
        y -= 14;
        writeTrialText(content, HELVETICA, 9, TRIAL_LEFT, y, (code + "-" + name).trim());
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y,
                "Período : " + trialText(periodLabel));
        y -= 14;
        writeTrialText(content, HELVETICA, 9, TRIAL_LEFT, y, "Moneda: " + trialText(currencyLabel));
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y,
                "Usuario : " + trialText(userName));
        y -= 24;
        writeTrialCenteredText(content, HELVETICA_BOLD, 13, (TRIAL_LEFT + TRIAL_RIGHT) / 2, y,
                "Estado de Rendimiento Financiero");
        y -= 14;
        drawIncomeStatementRule(content, TRIAL_LEFT, TRIAL_RIGHT, y);
        y -= 14;
        writeTrialText(content, HELVETICA_BOLD, 8, TRIAL_LEFT + 30, y, "Conceptos");
        writeTrialRightText(content, HELVETICA_BOLD, 8, INCOME_PERIOD_RIGHT, y, "Período");
        writeTrialRightText(content, HELVETICA_BOLD, 8, INCOME_ACCUMULATED_RIGHT, y, "Acumulado");
        y -= 6;
        drawIncomeStatementRule(content, TRIAL_LEFT, TRIAL_RIGHT, y);
        return y - 14;
    }

    private float drawIncomeStatementSection(PDPageContentStream content, float y, String title)
            throws IOException {
        y -= 4;
        writeTrialText(content, HELVETICA_BOLD, 9, TRIAL_LEFT + 25, y, title);
        return y - 14;
    }

    private float drawIncomeStatementAccount(PDPageContentStream content, float y,
                                             AccountingReportService.IncomeStatementLine line)
            throws IOException {
        List<String> description = wrapTrialText(line.accountName(), 38);
        writeTrialText(content, HELVETICA, 8, INCOME_CODE_X, y, trialText(line.accountCode()));
        for (int i = 0; i < description.size(); i++) {
            writeTrialText(content, HELVETICA, 8, INCOME_DESCRIPTION_X, y - i * 10,
                    description.get(i));
        }
        writeTrialRightText(content, HELVETICA, 8, INCOME_PERIOD_RIGHT, y,
                formatTrialAmount(line.periodAmount()));
        writeTrialRightText(content, HELVETICA, 8, INCOME_ACCUMULATED_RIGHT, y,
                formatTrialAmount(line.accumulatedAmount()));
        return y - (14 + Math.max(0, description.size() - 1) * 10);
    }

    private float drawIncomeStatementSubtotal(PDPageContentStream content, float y, String label,
                                              BigDecimal period, BigDecimal accumulated)
            throws IOException {
        y -= 2;
        drawIncomeStatementRule(content, INCOME_RULE_LEFT, TRIAL_RIGHT, y + 2);
        y -= 10;
        writeTrialRightText(content, HELVETICA_BOLD, 8, INCOME_SUBTOTAL_LABEL_RIGHT, y, label);
        writeTrialRightText(content, HELVETICA_BOLD, 8, INCOME_PERIOD_RIGHT, y,
                formatTrialAmount(period));
        writeTrialRightText(content, HELVETICA_BOLD, 8, INCOME_ACCUMULATED_RIGHT, y,
                formatTrialAmount(accumulated));
        return y - 16;
    }

    private float drawIncomeStatementResult(PDPageContentStream content, float y,
                                            BigDecimal period, BigDecimal accumulated)
            throws IOException {
        drawIncomeStatementRule(content, INCOME_RULE_LEFT, TRIAL_RIGHT, y + 2);
        y -= 12;
        writeTrialRightText(content, HELVETICA_BOLD, 9, INCOME_SUBTOTAL_LABEL_RIGHT, y,
                "Resultado");
        writeTrialRightText(content, HELVETICA_BOLD, 9, INCOME_PERIOD_RIGHT, y,
                formatTrialAmount(period));
        writeTrialRightText(content, HELVETICA_BOLD, 9, INCOME_ACCUMULATED_RIGHT, y,
                formatTrialAmount(accumulated));
        return y - 16;
    }

    private static void drawIncomeStatementRule(PDPageContentStream content, float x1, float x2,
                                                float y) throws IOException {
        content.setLineWidth(0.8f);
        content.moveTo(x1, y);
        content.lineTo(x2, y);
        content.stroke();
    }

    private float drawTrialBalanceHeader(PDPageContentStream content, Company company,
                                         String periodLabel, String currencyLabel,
                                         String userName, int pageNumber) throws IOException {
        float y = 800;
        String nif = company != null ? trialText(company.getNif()) : "";
        String name = company != null ? trialText(company.getName()) : "";
        String code = company != null ? trialText(company.getCode()) : "";

        writeTrialText(content, HELVETICA_BOLD, 9, TRIAL_LEFT, y, "EconovaFX");
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y,
                "Fecha : " + LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yy")));
        y -= 14;
        writeTrialText(content, HELVETICA, 9, TRIAL_LEFT, y, (nif + " " + name).trim());
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y, "Página : " + pageNumber);
        y -= 14;
        writeTrialText(content, HELVETICA, 9, TRIAL_LEFT, y, (code + "-" + name).trim());
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y,
                "Período : " + trialText(periodLabel));
        y -= 14;
        writeTrialText(content, HELVETICA, 9, TRIAL_LEFT, y, "Moneda: " + trialText(currencyLabel));
        writeTrialRightText(content, HELVETICA, 9, TRIAL_RIGHT, y,
                "Usuario : " + trialText(userName));
        y -= 24;
        writeTrialCenteredText(content, HELVETICA_BOLD, 13, (TRIAL_LEFT + TRIAL_RIGHT) / 2, y,
                "Balance de Comprobación de Saldos");
        y -= 20;
        float groupY = y;
        writeTrialCenteredText(content, HELVETICA_BOLD, 8,
                (TRIAL_DESCRIPTION_BOUNDARY + TRIAL_ACCUMULATED_BOUNDARY) / 2, y, "Período");
        writeTrialCenteredText(content, HELVETICA_BOLD, 8,
                (TRIAL_ACCUMULATED_BOUNDARY + TRIAL_RIGHT) / 2, y, "Acumulado");
        y -= 13;
        float columnY = y;
        writeTrialText(content, HELVETICA_BOLD, 7, TRIAL_CODE_X, y, "CTA.SCTA.ANA.Ana.CT");
        writeTrialText(content, HELVETICA_BOLD, 7, TRIAL_DESCRIPTION_X, y, "Descripción");
        writeTrialRightText(content, HELVETICA_BOLD, 7, TRIAL_PERIOD_DEBIT_RIGHT, y, "Débitos");
        writeTrialRightText(content, HELVETICA_BOLD, 7, TRIAL_PERIOD_CREDIT_RIGHT, y, "Créditos");
        writeTrialRightText(content, HELVETICA_BOLD, 7, TRIAL_ACCUMULATED_DEBIT_RIGHT, y, "Débitos");
        writeTrialRightText(content, HELVETICA_BOLD, 7, TRIAL_ACCUMULATED_CREDIT_RIGHT, y, "Créditos");

        float top = groupY + 10;
        float middle = groupY - 4;
        float bottom = columnY - 4;
        drawTrialBalanceRule(content, TRIAL_LEFT, TRIAL_RIGHT, top);
        drawTrialBalanceRule(content, TRIAL_DESCRIPTION_BOUNDARY, TRIAL_RIGHT, middle);
        drawTrialBalanceRule(content, TRIAL_LEFT, TRIAL_RIGHT, bottom);
        for (float x : new float[]{TRIAL_LEFT, TRIAL_CODE_BOUNDARY, TRIAL_DESCRIPTION_BOUNDARY,
                TRIAL_ACCUMULATED_BOUNDARY, TRIAL_RIGHT}) {
            drawTrialBalanceVerticalRule(content, x, top, bottom);
        }
        for (float x : new float[]{TRIAL_PERIOD_BOUNDARY, TRIAL_ACCUMULATED_CREDIT_BOUNDARY}) {
            drawTrialBalanceVerticalRule(content, x, middle, bottom);
        }
        return bottom - 10;
    }

    private float drawTrialBalanceRow(PDPageContentStream content, float y,
                                      AccountingReportService.TrialBalanceLine line,
                                      List<String> description) throws IOException {
        writeTrialText(content, HELVETICA, 8, TRIAL_CODE_X, y, trialText(line.accountCode()));
        for (int i = 0; i < description.size(); i++) {
            writeTrialText(content, HELVETICA, 8, TRIAL_DESCRIPTION_X, y - i * 10, description.get(i));
        }

        boolean zeroPeriod = line.periodDebit().signum() == 0 && line.periodCredit().signum() == 0;
        if (zeroPeriod) {
            writeTrialRightText(content, HELVETICA, 8, TRIAL_PERIOD_DEBIT_RIGHT, y,
                    formatTrialAmount(BigDecimal.ZERO));
            writeTrialRightText(content, HELVETICA, 8, TRIAL_PERIOD_CREDIT_RIGHT, y,
                    formatTrialAmount(BigDecimal.ZERO));
        } else {
            if (line.periodDebit().signum() > 0) {
                writeTrialRightText(content, HELVETICA, 8, TRIAL_PERIOD_DEBIT_RIGHT, y,
                        formatTrialAmount(line.periodDebit()));
            }
            if (line.periodCredit().signum() > 0) {
                writeTrialRightText(content, HELVETICA, 8, TRIAL_PERIOD_CREDIT_RIGHT, y,
                        formatTrialAmount(line.periodCredit()));
            }
        }
        if (line.accumulatedDebit().signum() > 0) {
            writeTrialRightText(content, HELVETICA, 8, TRIAL_ACCUMULATED_DEBIT_RIGHT, y,
                    formatTrialAmount(line.accumulatedDebit()));
        }
        if (line.accumulatedCredit().signum() > 0) {
            writeTrialRightText(content, HELVETICA, 8, TRIAL_ACCUMULATED_CREDIT_RIGHT, y,
                    formatTrialAmount(line.accumulatedCredit()));
        }
        return y - 14 - Math.max(0, description.size() - 1) * 10;
    }

    private void drawTrialBalanceTotals(PDPageContentStream content, float y,
                                        AccountingReportService.TrialBalanceReport report)
            throws IOException {
        y -= 4;
        writeTrialRightText(content, HELVETICA_BOLD, 8, TRIAL_DESCRIPTION_BOUNDARY - 5, y,
                "Total Período :");
        String periodDebit = formatTrialAmount(report.totalPeriodDebit());
        String periodCredit = formatTrialAmount(report.totalPeriodCredit());
        writeTrialRightText(content, HELVETICA_BOLD, 8, TRIAL_PERIOD_DEBIT_RIGHT, y, periodDebit);
        writeTrialRightText(content, HELVETICA_BOLD, 8, TRIAL_PERIOD_CREDIT_RIGHT, y, periodCredit);
        drawTrialBalanceAmountUnderline(content, HELVETICA_BOLD, 8, TRIAL_PERIOD_DEBIT_RIGHT, y, periodDebit);
        drawTrialBalanceAmountUnderline(content, HELVETICA_BOLD, 8, TRIAL_PERIOD_CREDIT_RIGHT, y, periodCredit);
        y -= 16;
        writeTrialRightText(content, HELVETICA_BOLD, 8, TRIAL_DESCRIPTION_BOUNDARY - 5, y,
                "Total Acumulado :");
        String accumulatedDebit = formatTrialAmount(report.totalAccumulatedDebit());
        String accumulatedCredit = formatTrialAmount(report.totalAccumulatedCredit());
        writeTrialRightText(content, HELVETICA_BOLD, 8, TRIAL_ACCUMULATED_DEBIT_RIGHT, y,
                accumulatedDebit);
        writeTrialRightText(content, HELVETICA_BOLD, 8, TRIAL_ACCUMULATED_CREDIT_RIGHT, y,
                accumulatedCredit);
        drawTrialBalanceAmountUnderline(content, HELVETICA_BOLD, 8, TRIAL_ACCUMULATED_DEBIT_RIGHT, y,
                accumulatedDebit);
        drawTrialBalanceAmountUnderline(content, HELVETICA_BOLD, 8, TRIAL_ACCUMULATED_CREDIT_RIGHT, y,
                accumulatedCredit);
    }

    private static void drawTrialBalanceRule(PDPageContentStream content, float x1, float x2,
                                             float y) throws IOException {
        content.setLineWidth(0.6f);
        content.moveTo(x1, y);
        content.lineTo(x2, y);
        content.stroke();
    }

    private static void drawTrialBalanceVerticalRule(PDPageContentStream content, float x,
                                                     float top, float bottom) throws IOException {
        content.setLineWidth(0.6f);
        content.moveTo(x, top);
        content.lineTo(x, bottom);
        content.stroke();
    }

    private static void drawTrialBalanceAmountUnderline(PDPageContentStream content,
                                                        PDType1Font font, float size,
                                                        float rightX, float y, String text)
            throws IOException {
        if (text == null || text.isEmpty()) {
            return;
        }
        float width = font.getStringWidth(text) / 1000f * size;
        float left = rightX - width - 2;
        float right = rightX + 2;
        content.setLineWidth(0.6f);
        content.moveTo(left, y - 2);
        content.lineTo(right, y - 2);
        content.stroke();
        content.moveTo(left, y - 5);
        content.lineTo(right, y - 5);
        content.stroke();
    }

    private void drawTrialBalanceFooter(PDPageContentStream content, String accountantName,
                                        String directorName) throws IOException {
        writeTrialText(content, HELVETICA, 9, 40, TRIAL_FOOTER_Y,
                "Contador: " + trialSignature(accountantName));
        writeTrialText(content, HELVETICA, 9, 320, TRIAL_FOOTER_Y,
                "Director: " + trialSignature(directorName));
    }

    private static String trialSignature(String name) {
        return name == null || name.isBlank() ? "______________________________" : trialText(name);
    }

    private static void writeTrialText(PDPageContentStream content, PDType1Font font, float size,
                                       float x, float y, String text) throws IOException {
        if (text == null || text.isEmpty()) {
            return;
        }
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(text);
        content.endText();
    }

    private static void writeTrialRightText(PDPageContentStream content, PDType1Font font, float size,
                                            float rightX, float y, String text) throws IOException {
        if (text == null || text.isEmpty()) {
            return;
        }
        float width = font.getStringWidth(text) / 1000f * size;
        writeTrialText(content, font, size, rightX - width, y, text);
    }

    private static void writeTrialCenteredText(PDPageContentStream content, PDType1Font font,
                                               float size, float centerX, float y, String text)
            throws IOException {
        if (text == null || text.isEmpty()) {
            return;
        }
        float width = font.getStringWidth(text) / 1000f * size;
        writeTrialText(content, font, size, centerX - width / 2f, y, text);
    }

    private static String formatTrialAmount(BigDecimal value) {
        DecimalFormat format = new DecimalFormat("$#,##0.00",
                DecimalFormatSymbols.getInstance(Locale.US));
        return format.format(value == null ? BigDecimal.ZERO : value);
    }

    private static List<String> wrapTrialText(String text, int maxChars) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) {
            lines.add("");
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            while (word.length() > maxChars) {
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                lines.add(word.substring(0, maxChars));
                word = word.substring(maxChars);
            }
            if (current.length() > 0 && current.length() + 1 + word.length() > maxChars) {
                lines.add(current.toString());
                current.setLength(0);
            }
            if (current.length() > 0) {
                current.append(' ');
            }
            current.append(word);
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    private static String trialText(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace('\n', ' ')
                .replace('\r', ' ')
                .replace('\t', ' ')
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .replace('\u2018', '\'')
                .replace('\u2019', '\'')
                .replace('\u201c', '"')
                .replace('\u201d', '"')
                .replace('\u2026', '.')
                .trim();
    }

    /**
     * Balance of an account for the financial statements.
     *
     * <p>Balance-sheet accounts (asset, liability, equity) report their
     * cumulative balance as of {@code endDate}. Income-statement accounts
     * (revenue, expense) report the movement within {@code startDate..endDate}.
     * Only posted transactions are considered, so the figures match the
     * statements produced by {@code FinancialReportingService}.
     *
     * @param account   account to compute
     * @param startDate period start (used for revenue and expense accounts)
     * @param endDate   period end
     * @return the account balance, or zero when no repository is available
     */
    private BigDecimal calculateAccountBalance(Account account, LocalDate startDate, LocalDate endDate) {
        if (transactionRepository == null) {
            return BigDecimal.ZERO;
        }
        AccountType type = account.getType();
        boolean periodBased = type == AccountType.REVENUE || type == AccountType.EXPENSE;
        LocalDate from = periodBased ? startDate : EPOCH;

        BigDecimal balance = BigDecimal.ZERO;
        for (Transaction transaction : transactionRepository.findPostedByDateRange(from, endDate)) {
            for (TransactionEntry entry : transaction.getEntries()) {
                if (entry.getAccount() == null || entry.getAccount().getId() == null
                        || !entry.getAccount().getId().equals(account.getId())) {
                    continue;
                }
                BigDecimal debit = entry.getDebitAmount() == null ? BigDecimal.ZERO : entry.getDebitAmount();
                BigDecimal credit = entry.getCreditAmount() == null ? BigDecimal.ZERO : entry.getCreditAmount();
                balance = balance.add(signedAmount(type, debit, credit));
            }
        }
        return balance;
    }

    private BigDecimal signedAmount(AccountType type, BigDecimal debit, BigDecimal credit) {
        return switch (type) {
            case ASSET, EXPENSE -> debit.subtract(credit);
            case LIABILITY, EQUITY, REVENUE -> credit.subtract(debit);
        };
    }
}
