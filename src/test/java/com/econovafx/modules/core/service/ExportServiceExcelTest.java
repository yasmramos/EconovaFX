package com.econovafx.modules.core.service;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.accounting.model.TransactionStatus;
import com.econovafx.modules.billing.model.ThirdParty;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExportServiceExcelTest {

    private final ExportService exportService = new ExportService();

    @Test
    void exportsTransactionRowsToExcel() throws Exception {
        Transaction transaction = transactionWithEntries();

        byte[] content = exportService.exportTransactionsToExcel(List.of(transaction));

        assertTrue(content.length > 0);
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            Sheet sheet = workbook.getSheet("Transactions");
            assertNotNull(sheet);
            assertEquals("TXN-2026-000001", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("2026-03-15", sheet.getRow(1).getCell(1).getStringCellValue());
            assertEquals("Cliente Uno", sheet.getRow(1).getCell(5).getStringCellValue());
            assertEquals("NIT-123", sheet.getRow(1).getCell(6).getStringCellValue());
            assertEquals("1100", sheet.getRow(1).getCell(7).getStringCellValue());
            assertEquals(100.0, sheet.getRow(1).getCell(9).getNumericCellValue());
            assertEquals("4000", sheet.getRow(2).getCell(7).getStringCellValue());
            assertEquals(100.0, sheet.getRow(2).getCell(10).getNumericCellValue());
        }
    }

    @Test
    void singleTransactionExportDelegatesToTheListExporter() throws Exception {
        byte[] content = exportService.exportTransactionToExcel(transactionWithEntries());

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            assertEquals(3, workbook.getSheet("Transactions").getPhysicalNumberOfRows());
        }
    }

    @Test
    void exportsThirdPartiesToAFile(@TempDir Path tempDir) throws Exception {
        ThirdParty thirdParty = new ThirdParty();
        thirdParty.setName("Cliente Uno");
        thirdParty.setIdentificationNumber("NIT-123");
        thirdParty.setType(ThirdParty.ThirdPartyType.CUSTOMER);
        thirdParty.setEmail("cliente@example.com");
        thirdParty.setPhone("555-0100");
        thirdParty.setAddress("Calle 1");
        thirdParty.setCity("La Habana");
        thirdParty.setCountry("Cuba");
        thirdParty.setTaxId("TAX-1");
        thirdParty.setCreditLimit(new BigDecimal("5000.00"));
        thirdParty.setPaymentDays(15);
        thirdParty.setCurrentBalance(new BigDecimal("125.50"));
        thirdParty.setIsActive(true);

        File file = tempDir.resolve("third-parties.xlsx").toFile();
        exportService.exportThirdPartiesToExcel(List.of(thirdParty), file);

        assertTrue(file.exists());
        assertTrue(file.length() > 0);
        try (Workbook workbook = WorkbookFactory.create(file)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row row = sheet.getRow(1);
            assertEquals("Cliente Uno", row.getCell(0).getStringCellValue());
            assertEquals("NIT-123", row.getCell(1).getStringCellValue());
            assertEquals("CUSTOMER", row.getCell(2).getStringCellValue());
            assertEquals("cliente@example.com", row.getCell(3).getStringCellValue());
            assertEquals(5000.0, row.getCell(9).getNumericCellValue());
            assertEquals(15.0, row.getCell(10).getNumericCellValue());
            assertEquals(125.5, row.getCell(11).getNumericCellValue());
        }
    }

    @Test
    void thirdPartyExportUsesDefaultsForMissingOptionalFields(@TempDir Path tempDir) throws Exception {
        ThirdParty thirdParty = new ThirdParty();
        thirdParty.setName("Proveedor");
        thirdParty.setIdentificationNumber("NIT-999");
        thirdParty.setType(ThirdParty.ThirdPartyType.SUPPLIER);
        thirdParty.setEmail("proveedor@example.com");
        thirdParty.setIsActive(false);

        File file = tempDir.resolve("suppliers.xlsx").toFile();
        exportService.exportThirdPartiesToExcel(List.of(thirdParty), file);

        try (Workbook workbook = WorkbookFactory.create(file)) {
            Row row = workbook.getSheetAt(0).getRow(1);
            assertEquals("proveedor@example.com", row.getCell(3).getStringCellValue());
            assertEquals("", row.getCell(4).getStringCellValue());
            assertEquals("", row.getCell(5).getStringCellValue());
            assertEquals("", row.getCell(6).getStringCellValue());
            assertEquals("Cuba", row.getCell(7).getStringCellValue());
            assertEquals("", row.getCell(8).getStringCellValue());
            assertEquals(0.0, row.getCell(9).getNumericCellValue());
            assertEquals(30.0, row.getCell(10).getNumericCellValue());
            assertEquals(0.0, row.getCell(11).getNumericCellValue());
        }
    }

    private Transaction transactionWithEntries() {
        ThirdParty thirdParty = new ThirdParty();
        thirdParty.setName("Cliente Uno");
        thirdParty.setIdentificationNumber("NIT-123");
        thirdParty.setType(ThirdParty.ThirdPartyType.CUSTOMER);

        Account cash = new Account("1100", "Caja", AccountType.ASSET);
        cash.setId(1L);
        Account revenue = new Account("4000", "Ventas", AccountType.REVENUE);
        revenue.setId(2L);

        Transaction transaction = new Transaction();
        transaction.setNumber("TXN-2026-000001");
        transaction.setDate(LocalDate.of(2026, 3, 15));
        transaction.setType("INCOME");
        transaction.setDescription("Venta de prueba");
        transaction.setStatus(TransactionStatus.POSTED);
        transaction.setThirdParty(thirdParty);
        transaction.addEntry(new TransactionEntry(transaction, cash, new BigDecimal("100.00"), BigDecimal.ZERO));
        transaction.addEntry(new TransactionEntry(transaction, revenue, BigDecimal.ZERO, new BigDecimal("100.00")));
        transaction.recalculateTotals();
        return transaction;
    }
}
