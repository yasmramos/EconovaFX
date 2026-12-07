package com.econovafx.modules.reporting.controller;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.FinancialStatementModel;
import com.econovafx.modules.accounting.model.IntercompanyElimination;
import com.econovafx.modules.accounting.repository.FinancialStatementModelRepository;
import com.econovafx.modules.accounting.service.AccountingReportService;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.service.CompanyService;
import com.econovafx.modules.core.service.ExportService;
import com.econovafx.modules.reporting.model.FinancialReport;
import com.econovafx.modules.reporting.model.ReportLine;
import com.econovafx.modules.reporting.service.consolidation.ConsolidatedRow;
import com.econovafx.modules.reporting.service.consolidation.ConsolidatedStatementResult;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.time.LocalDate;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.BiFunction;

/**
 * View controller for financial statements and the accounting reports required
 * by Resolution 340/2004: Balance Sheet, Income Statement, Cash Flow, Statement
 * of Changes in Equity, Trial Balance, General Ledger and Voucher History.
 */
public class FinancialReportingViewController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(FinancialReportingViewController.class);

    private final FinancialReportingController reportingController;
    private final AccountingReportService accountingReportService;
    private final AccountService accountService;
    private final ExportService exportService;
    private final CompanyService companyService;
    private final FinancialStatementModelRepository modelRepository;

    @FXML private ComboBox<ReportKind> reportTypeCombo;
    @FXML private DatePicker statementStartDate;
    @FXML private DatePicker statementEndDate;
    @FXML private Spinner<Integer> fiscalYearSpinner;
    @FXML private Button btnGenerateStatement;
    @FXML private Button btnFinalizeStatement;
    @FXML private Button btnExportStatement;
    @FXML private Label statementStatusLabel;
    @FXML private TableView<ReportLine> statementTable;
    @FXML private TableColumn<ReportLine, String> colStmtCode;
    @FXML private TableColumn<ReportLine, String> colStmtDescription;
    @FXML private TableColumn<ReportLine, String> colStmtDebit;
    @FXML private TableColumn<ReportLine, String> colStmtCredit;
    @FXML private TableColumn<ReportLine, String> colStmtBalance;

    @FXML private DatePicker trialStartDate;
    @FXML private DatePicker trialEndDate;
    @FXML private CheckBox includeSubAccountsCheck;
    @FXML private Button btnGenerateTrialBalance;
    @FXML private Label trialStatusLabel;
    @FXML private TableView<AccountingReportService.TrialBalanceRow> trialBalanceTable;
    @FXML private TableColumn<AccountingReportService.TrialBalanceRow, String> colTbCode;
    @FXML private TableColumn<AccountingReportService.TrialBalanceRow, String> colTbName;
    @FXML private TableColumn<AccountingReportService.TrialBalanceRow, String> colTbType;
    @FXML private TableColumn<AccountingReportService.TrialBalanceRow, String> colTbDebit;
    @FXML private TableColumn<AccountingReportService.TrialBalanceRow, String> colTbCredit;
    @FXML private TableColumn<AccountingReportService.TrialBalanceRow, String> colTbBalance;

    @FXML private ComboBox<Account> ledgerAccountCombo;
    @FXML private DatePicker ledgerStartDate;
    @FXML private DatePicker ledgerEndDate;
    @FXML private Button btnGenerateLedger;
    @FXML private Label ledgerOpeningLabel;
    @FXML private Label ledgerClosingLabel;
    @FXML private TableView<AccountingReportService.LedgerLine> ledgerTable;
    @FXML private TableColumn<AccountingReportService.LedgerLine, String> colLedgerDate;
    @FXML private TableColumn<AccountingReportService.LedgerLine, String> colLedgerVoucher;
    @FXML private TableColumn<AccountingReportService.LedgerLine, String> colLedgerDescription;
    @FXML private TableColumn<AccountingReportService.LedgerLine, String> colLedgerDebit;
    @FXML private TableColumn<AccountingReportService.LedgerLine, String> colLedgerCredit;
    @FXML private TableColumn<AccountingReportService.LedgerLine, String> colLedgerRunning;

    @FXML private DatePicker historyStartDate;
    @FXML private DatePicker historyEndDate;
    @FXML private TextField historyAccountFilter;
    @FXML private Button btnGenerateHistory;
    @FXML private Label historyStatusLabel;
    @FXML private TableView<VoucherHistoryRow> voucherHistoryTable;
    @FXML private TableColumn<VoucherHistoryRow, String> colHistVoucher;
    @FXML private TableColumn<VoucherHistoryRow, String> colHistDate;
    @FXML private TableColumn<VoucherHistoryRow, String> colHistAccount;
    @FXML private TableColumn<VoucherHistoryRow, String> colHistDescription;
    @FXML private TableColumn<VoucherHistoryRow, String> colHistDebit;
    @FXML private TableColumn<VoucherHistoryRow, String> colHistCredit;

    @FXML private ComboBox<FinancialStatementModel> consolidationModelCombo;
    @FXML private DatePicker consolidationStartDate;
    @FXML private DatePicker consolidationEndDate;
    @FXML private CheckBox applyEliminationsCheck;
    @FXML private Button btnConsolidate;
    @FXML private ListView<Company> consolidationCompaniesList;
    @FXML private TableView<ConsolidatedRowDisplay> consolidationTable;
    @FXML private TableColumn<ConsolidatedRowDisplay, String> colConsRow;
    @FXML private TableColumn<ConsolidatedRowDisplay, String> colConsConcept;
    @FXML private TableColumn<ConsolidatedRowDisplay, String> colConsValue;
    @FXML private Label consolidationStatusLabel;
    @FXML private TableView<EliminationRow> eliminationsTable;
    @FXML private TableColumn<EliminationRow, String> colElimType;
    @FXML private TableColumn<EliminationRow, String> colElimDescription;
    @FXML private TableColumn<EliminationRow, String> colElimAccount;
    @FXML private TableColumn<EliminationRow, String> colElimCounter;
    @FXML private TableColumn<EliminationRow, String> colElimAmount;

    private Long lastStatementReportId;

    public FinancialReportingViewController(FinancialReportingController reportingController,
                                            AccountingReportService accountingReportService,
                                            AccountService accountService,
                                            ExportService exportService,
                                            CompanyService companyService,
                                            FinancialStatementModelRepository modelRepository) {
        this.reportingController = reportingController;
        this.accountingReportService = accountingReportService;
        this.accountService = accountService;
        this.exportService = exportService;
        this.companyService = companyService;
        this.modelRepository = modelRepository;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        logger.info("FinancialReportingViewController initialized");
        setupDefaults();
        setupStatementTable();
        setupTrialBalanceTable();
        setupLedgerTable();
        setupHistoryTable();
        setupConsolidationTables();
        loadAccounts();
        loadConsolidationInputs();
    }

    private void setupDefaults() {
        reportTypeCombo.setItems(FXCollections.observableArrayList(ReportKind.values()));
        reportTypeCombo.getSelectionModel().selectFirst();

        LocalDate firstOfYear = LocalDate.now().withDayOfMonth(1).withMonth(1);
        statementStartDate.setValue(firstOfYear);
        statementEndDate.setValue(LocalDate.now());
        trialStartDate.setValue(firstOfYear);
        trialEndDate.setValue(LocalDate.now());
        ledgerStartDate.setValue(firstOfYear);
        ledgerEndDate.setValue(LocalDate.now());
        historyStartDate.setValue(firstOfYear);
        historyEndDate.setValue(LocalDate.now());
        consolidationStartDate.setValue(firstOfYear);
        consolidationEndDate.setValue(LocalDate.now());
        consolidationCompaniesList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        fiscalYearSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(2000, 2100, LocalDate.now().getYear()));
    }

    private void setupStatementTable() {
        colStmtCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getAccountCode()));
        colStmtDescription.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDescription()));
        colStmtDebit.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().getDebitAmount())));
        colStmtCredit.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().getCreditAmount())));
        colStmtBalance.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().getBalance())));
    }

    private void setupTrialBalanceTable() {
        colTbCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().accountCode()));
        colTbName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().accountName()));
        colTbType.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().accountType() != null ? d.getValue().accountType().getDisplayName() : ""));
        colTbDebit.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().totalDebit())));
        colTbCredit.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().totalCredit())));
        colTbBalance.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().netBalance())));
    }

    private void setupLedgerTable() {
        colLedgerDate.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().date())));
        colLedgerVoucher.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().voucherNumber()));
        colLedgerDescription.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().description()));
        colLedgerDebit.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().debit())));
        colLedgerCredit.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().credit())));
        colLedgerRunning.setCellValueFactory(d -> new SimpleStringProperty(format(d.getValue().runningBalance())));
    }

    private void setupHistoryTable() {
        colHistVoucher.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().voucherNumber()));
        colHistDate.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().date()));
        colHistAccount.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().account()));
        colHistDescription.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().description()));
        colHistDebit.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().debit()));
        colHistCredit.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().credit()));
    }

    private void setupConsolidationTables() {
        colConsRow.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().rowNumber()));
        colConsConcept.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().label()));
        colConsValue.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().value()));

        colElimType.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().type()));
        colElimDescription.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().description()));
        colElimAccount.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().accountCode()));
        colElimCounter.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().counterAccountCode()));
        colElimAmount.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().amount()));
    }

    private void loadConsolidationInputs() {
        consolidationCompaniesList.setItems(FXCollections.observableArrayList(companyService.findAllActive()));
        consolidationCompaniesList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Company company, boolean empty) {
                super.updateItem(company, empty);
                setText(empty || company == null ? null : company.getCode() + " - " + company.getName());
            }
        });

        consolidationModelCombo.setItems(FXCollections.observableArrayList(modelRepository.findAll()));
        consolidationModelCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(FinancialStatementModel model) {
                return model == null ? "" : model.getCode() + " - " + model.getName();
            }

            @Override
            public FinancialStatementModel fromString(String string) {
                return null;
            }
        });
        if (!consolidationModelCombo.getItems().isEmpty()) {
            consolidationModelCombo.getSelectionModel().selectFirst();
        }
    }

    private void loadAccounts() {
        List<Account> accounts = accountService.getAllAccounts();
        ledgerAccountCombo.setItems(FXCollections.observableArrayList(accounts));
        ledgerAccountCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Account account) {
                return account == null ? "" : account.getCode() + " - " + account.getName();
            }

            @Override
            public Account fromString(String string) {
                return null;
            }
        });
        if (!accounts.isEmpty()) {
            ledgerAccountCombo.getSelectionModel().selectFirst();
        }
    }

    @FXML
    private void onGenerateStatement() {
        try {
            ReportKind kind = reportTypeCombo.getValue();
            LocalDate start = statementStartDate.getValue();
            LocalDate end = statementEndDate.getValue();
            Integer year = fiscalYearSpinner.getValue();

            if (kind == null || start == null || end == null) {
                setStatus(statementStatusLabel, "Complete el tipo y el rango de fechas.", true);
                return;
            }

            FinancialReport report = kind.generate.apply(reportingController, new StatementRequest(start, end, year));
            lastStatementReportId = report.getId();
            statementTable.setItems(FXCollections.observableArrayList(report.getLines()));
            btnFinalizeStatement.setDisable(false);

            long movementLines = report.getLines().stream()
                    .filter(line -> line.getAccountCode() != null && !line.getAccountCode().isBlank())
                    .count();
            boolean accountBased = kind == ReportKind.BALANCE_SHEET
                    || kind == ReportKind.INCOME_STATEMENT
                    || kind == ReportKind.TRIAL_BALANCE;
            if (accountBased && movementLines == 0) {
                setStatus(statementStatusLabel,
                        kind.label + " sin movimientos. Publique los comprobantes y verifique que las fechas incluyan sus transacciones.",
                        true);
            } else {
                setStatus(statementStatusLabel, kind.label + " generado (informe #" + report.getId() + ").", false);
            }
        } catch (RuntimeException e) {
            logger.error("Error generating financial statement", e);
            setStatus(statementStatusLabel, "Error al generar: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onFinalizeStatement() {
        if (lastStatementReportId == null) {
            setStatus(statementStatusLabel, "Genere un informe antes de finalizarlo.", true);
            return;
        }
        try {
            reportingController.finalizeReport(lastStatementReportId);
            btnFinalizeStatement.setDisable(true);
            setStatus(statementStatusLabel, "Informe #" + lastStatementReportId + " finalizado.", false);
        } catch (RuntimeException e) {
            logger.error("Error finalizing financial statement", e);
            setStatus(statementStatusLabel, "Error al finalizar: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onExportStatement() {
        ReportKind kind = reportTypeCombo.getValue();
        if (kind != ReportKind.BALANCE_SHEET && kind != ReportKind.INCOME_STATEMENT) {
            setStatus(statementStatusLabel, "Solo el Balance de Situación y el Estado de Resultados se exportan a PDF.", true);
            return;
        }
        LocalDate start = statementStartDate.getValue();
        LocalDate end = statementEndDate.getValue();
        if (start == null || end == null) {
            setStatus(statementStatusLabel, "Complete el rango de fechas.", true);
            return;
        }
        try {
            List<Account> accounts = accountService.getAllAccounts();
            byte[] pdf = kind == ReportKind.BALANCE_SHEET
                    ? exportService.exportBalanceSheetToPdf(accounts, start, end)
                    : exportService.exportIncomeStatementToPdf(accounts, start, end);

            java.io.File dir = new java.io.File(System.getProperty("user.home"), "Downloads");
            dir.mkdirs();
            java.io.File file = new java.io.File(dir, kind.fileName(start, end));
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(file)) {
                fos.write(pdf);
            }
            logger.info("Exported {} to {}", kind.label, file.getAbsolutePath());
            setStatus(statementStatusLabel, "Exportado a " + file.getAbsolutePath(), false);
        } catch (java.io.IOException e) {
            logger.error("Error exporting statement to PDF", e);
            setStatus(statementStatusLabel, "Error al exportar: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onGenerateTrialBalance() {
        try {
            LocalDate start = trialStartDate.getValue();
            LocalDate end = trialEndDate.getValue();
            if (start == null || end == null) {
                setStatus(trialStatusLabel, "Complete el rango de fechas.", true);
                return;
            }
            boolean includeSubAccounts = includeSubAccountsCheck.isSelected();
            List<AccountingReportService.TrialBalanceRow> rows =
                    accountingReportService.generateTrialBalance(start, end, includeSubAccounts);
            trialBalanceTable.setItems(FXCollections.observableArrayList(rows));
            if (rows.isEmpty()) {
                setStatus(trialStatusLabel,
                        "Sin movimientos. Publique los comprobantes y verifique el rango de fechas.", true);
            } else {
                setStatus(trialStatusLabel, rows.size() + " cuentas con movimientos.", false);
            }
        } catch (RuntimeException e) {
            logger.error("Error generating trial balance", e);
            setStatus(trialStatusLabel, "Error al generar: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onGenerateLedger() {
        try {
            Account account = ledgerAccountCombo.getValue();
            LocalDate start = ledgerStartDate.getValue();
            LocalDate end = ledgerEndDate.getValue();
            if (account == null || start == null || end == null) {
                ledgerOpeningLabel.setText("Seleccione una cuenta y un rango de fechas.");
                return;
            }
            AccountingReportService.GeneralLedger ledger =
                    accountingReportService.generateGeneralLedger(account.getId(), start, end);
            ledgerTable.setItems(FXCollections.observableArrayList(ledger.lines()));
            ledgerOpeningLabel.setText("Saldo inicial: " + format(ledger.openingBalance()));
            ledgerClosingLabel.setText("Saldo final: " + format(ledger.closingBalance()));
            if (ledger.lines().isEmpty()) {
                ledgerOpeningLabel.setText("Sin movimientos publicados en el rango seleccionado.");
            }
        } catch (RuntimeException e) {
            logger.error("Error generating general ledger", e);
            ledgerOpeningLabel.setText("Error al generar: " + e.getMessage());
        }
    }

    @FXML
    private void onGenerateVoucherHistory() {
        try {
            LocalDate start = historyStartDate.getValue();
            LocalDate end = historyEndDate.getValue();
            if (start == null || end == null) {
                setStatus(historyStatusLabel, "Complete el rango de fechas.", true);
                return;
            }
            List<AccountingReportService.VoucherRecord> records =
                    accountingReportService.generateVoucherHistory(start, end, historyAccountFilter.getText());
            voucherHistoryTable.setItems(FXCollections.observableArrayList(flatten(records)));
            if (records.isEmpty()) {
                setStatus(historyStatusLabel,
                        "Sin comprobantes publicados. Publique los comprobantes y verifique el rango de fechas.", true);
            } else {
                setStatus(historyStatusLabel, records.size() + " comprobantes en el período.", false);
            }
        } catch (RuntimeException e) {
            logger.error("Error generating voucher history", e);
            setStatus(historyStatusLabel, "Error al generar: " + e.getMessage(), true);
        }
    }

    private List<VoucherHistoryRow> flatten(List<AccountingReportService.VoucherRecord> records) {
        return records.stream()
                .flatMap(record -> record.entries().stream()
                        .map(entry -> new VoucherHistoryRow(
                                record.voucherNumber(),
                                String.valueOf(record.date()),
                                entry.accountCode() + " - " + entry.accountName(),
                                record.description(),
                                format(entry.debit()),
                                format(entry.credit()))))
                .toList();
    }

    @FXML
    private void onConsolidate() {
        FinancialStatementModel model = consolidationModelCombo.getValue();
        List<Company> selected = consolidationCompaniesList.getSelectionModel().getSelectedItems();
        LocalDate start = consolidationStartDate.getValue();
        LocalDate end = consolidationEndDate.getValue();

        if (model == null || start == null || end == null) {
            setStatus(consolidationStatusLabel, "Seleccione un modelo y un rango de fechas.", true);
            return;
        }
        if (selected == null || selected.isEmpty()) {
            setStatus(consolidationStatusLabel, "Seleccione al menos una empresa.", true);
            return;
        }
        if (start.isAfter(end)) {
            setStatus(consolidationStatusLabel, "La fecha inicial no puede ser posterior a la final.", true);
            return;
        }

        List<Long> companyIds = selected.stream().map(Company::getId).toList();
        boolean applyEliminations = applyEliminationsCheck.isSelected();

        btnConsolidate.setDisable(true);
        try {
            ConsolidatedStatementResult result = reportingController.consolidate(
                    companyIds, model.getId(), start, end, applyEliminations);

            consolidationTable.setItems(FXCollections.observableArrayList(
                    result.getConsolidatedRows().stream()
                            .map(ConsolidatedRowDisplay::of)
                            .toList()));

            List<IntercompanyElimination> eliminations = result.getAppliedEliminations();
            eliminationsTable.setItems(FXCollections.observableArrayList(
                    eliminations == null ? List.<EliminationRow>of()
                            : eliminations.stream().map(EliminationRow::of).toList()));

            setStatus(consolidationStatusLabel, describeConsolidation(result, eliminations), false);
        } catch (RuntimeException e) {
            logger.error("Error consolidating financial statements", e);
            consolidationTable.getItems().clear();
            eliminationsTable.getItems().clear();
            setStatus(consolidationStatusLabel, "Error al consolidar: " + e.getMessage(), true);
        } finally {
            btnConsolidate.setDisable(false);
        }
    }

    private String describeConsolidation(ConsolidatedStatementResult result,
                                         List<IntercompanyElimination> eliminations) {
        int companies = result.getIncludedCompanies() == null ? 0 : result.getIncludedCompanies().size();
        int rows = result.getConsolidatedRows() == null ? 0 : result.getConsolidatedRows().size();
        String base = companies + " empresas consolidadas, " + rows + " filas.";
        if (!result.isEliminationsApplied()) {
            return base + " Sin eliminaciones intercompañía.";
        }
        return base + " " + eliminations.size() + " eliminaciones intercompañía aplicadas.";
    }

    private void setStatus(Label label, String message, boolean error) {
        label.setText(message);
        label.getStyleClass().removeAll("value-negative", "value-positive");
        label.getStyleClass().add(error ? "value-negative" : "value-positive");
    }

    private static String format(BigDecimal value) {
        if (value == null) {
            return "0.00";
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** Flat row model for the voucher history table. */
    public record VoucherHistoryRow(String voucherNumber, String date, String account,
                                    String description, String debit, String credit) {
    }

    /** Display row for a consolidated statement line. */
    public record ConsolidatedRowDisplay(String rowNumber, String label, String value) {
        static ConsolidatedRowDisplay of(ConsolidatedRow row) {
            return new ConsolidatedRowDisplay(
                    String.valueOf(row.getRowNumber()), row.getLabel(), format(row.getConsolidatedValue()));
        }
    }

    /** Display row for an applied intercompany elimination. */
    public record EliminationRow(String type, String description, String accountCode,
                                 String counterAccountCode, String amount) {
        static EliminationRow of(IntercompanyElimination elimination) {
            return new EliminationRow(
                    elimination.getType() == null ? "" : elimination.getType().getDisplayName(),
                    elimination.getDescription(),
                    elimination.getAccountCode(),
                    elimination.getCounterAccountCode(),
                    format(elimination.getAmount()));
        }
    }


    private record StatementRequest(LocalDate start, LocalDate end, Integer year) {
    }

    /**
     * Report types offered by the statement generator, each paired with the
     * call that produces it.
     */
    private enum ReportKind {
        BALANCE_SHEET("Balance de Situación",
                (controller, req) -> controller.generateBalanceSheet(req.start(), req.end(), req.year())),
        INCOME_STATEMENT("Estado de Resultados",
                (controller, req) -> controller.generateIncomeStatement(req.start(), req.end(), req.year())),
        CASH_FLOW("Estado de Flujo de Efectivo",
                (controller, req) -> controller.generateCashFlowStatement(req.start(), req.end(), req.year())),
        CHANGES_IN_EQUITY("Estado de Cambios en el Patrimonio",
                (controller, req) -> controller.generateChangesInEquityStatement(req.start(), req.end(), req.year())),
        TRIAL_BALANCE("Balance de Comprobación",
                (controller, req) -> controller.generateTrialBalance(req.end(), req.year()));

        private final String label;
        private final BiFunction<FinancialReportingController, StatementRequest, FinancialReport> generate;

        ReportKind(String label,
                   BiFunction<FinancialReportingController, StatementRequest, FinancialReport> generate) {
            this.label = label;
            this.generate = generate;
        }

        String fileName(LocalDate start, LocalDate end) {
            return name().toLowerCase() + "_" + start + "_" + end + ".pdf";
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
