package com.econovafx.modules.reporting.controller;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.FinancialStatementModel;
import com.econovafx.modules.accounting.model.IntercompanyElimination;
import com.econovafx.modules.accounting.repository.FinancialStatementModelRepository;
import com.econovafx.modules.accounting.service.AccountingReportService;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.security.SecurityUtil;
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
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.BiFunction;

/**
 * View controller for financial statements and the accounting reports required
 * by Resolution 340/2004: Balance Sheet, Income Statement, Cash Flow, Statement
 * of Changes in Equity, Trial Balance, General Ledger and Voucher History.
 */
public class FinancialReportingViewController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(FinancialReportingViewController.class);
    private static final String CURRENCY_LABEL = "MONEDA NACIONAL";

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
    @FXML private Button btnExportTrialBalance;
    @FXML private Label trialCompanyLabel;
    @FXML private Label trialPeriodLabel;
    @FXML private Label trialStatusLabel;
    @FXML private Label trialTotalsLabel;
    @FXML private TableView<AccountingReportService.TrialBalanceLine> trialBalanceTable;
    @FXML private TableColumn<AccountingReportService.TrialBalanceLine, String> colTbCode;
    @FXML private TableColumn<AccountingReportService.TrialBalanceLine, String> colTbName;
    @FXML private TableColumn<AccountingReportService.TrialBalanceLine, String> colTbPeriodDebit;
    @FXML private TableColumn<AccountingReportService.TrialBalanceLine, String> colTbPeriodCredit;
    @FXML private TableColumn<AccountingReportService.TrialBalanceLine, String> colTbAccumulatedDebit;
    @FXML private TableColumn<AccountingReportService.TrialBalanceLine, String> colTbAccumulatedCredit;

    @FXML private DatePicker incomeStartDate;
    @FXML private DatePicker incomeEndDate;
    @FXML private Button btnGenerateIncomeStatement;
    @FXML private Button btnFinalizeIncomeStatement;
    @FXML private Button btnExportIncomeStatement;
    @FXML private Label incomeCompanyLabel;
    @FXML private Label incomePeriodLabel;
    @FXML private Label incomeStatusLabel;
    @FXML private Label incomeTotalsLabel;
    @FXML private TableView<IncomeStatementRow> incomeStatementTable;
    @FXML private TableColumn<IncomeStatementRow, String> colIsCode;
    @FXML private TableColumn<IncomeStatementRow, String> colIsConcept;
    @FXML private TableColumn<IncomeStatementRow, String> colIsPeriod;
    @FXML private TableColumn<IncomeStatementRow, String> colIsAccumulated;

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
    private AccountingReportService.TrialBalanceReport lastTrialBalanceReport;
    private AccountingReportService.IncomeStatementReport lastIncomeStatementReport;
    private Long lastIncomeStatementReportId;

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
        setupIncomeStatementTable();
        setupLedgerTable();
        setupHistoryTable();
        setupConsolidationTables();
        loadAccounts();
        loadConsolidationInputs();
    }

    private void setupDefaults() {
        // The official trial balance and income statement have their own tabs
        // with the period/accumulated columns and the printable PDF; keep the
        // statement combo for the remaining financial statements only.
        reportTypeCombo.setItems(FXCollections.observableArrayList(
                ReportKind.BALANCE_SHEET, ReportKind.CASH_FLOW,
                ReportKind.CHANGES_IN_EQUITY));
        reportTypeCombo.getSelectionModel().selectFirst();

        LocalDate firstOfYear = LocalDate.now().withDayOfMonth(1).withMonth(1);
        statementStartDate.setValue(firstOfYear);
        statementEndDate.setValue(LocalDate.now());
        trialStartDate.setValue(firstOfYear);
        trialEndDate.setValue(LocalDate.now());
        trialStartDate.valueProperty().addListener((obs, old, value) -> invalidateTrialBalance());
        trialEndDate.valueProperty().addListener((obs, old, value) -> invalidateTrialBalance());
        includeSubAccountsCheck.selectedProperty().addListener((obs, old, value) -> invalidateTrialBalance());
        btnExportTrialBalance.setDisable(true);
        incomeStartDate.setValue(firstOfYear);
        incomeEndDate.setValue(LocalDate.now());
        incomeStartDate.valueProperty().addListener((obs, old, value) -> invalidateIncomeStatement());
        incomeEndDate.valueProperty().addListener((obs, old, value) -> invalidateIncomeStatement());
        btnExportIncomeStatement.setDisable(true);
        btnFinalizeIncomeStatement.setDisable(true);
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
        colTbPeriodDebit.setCellValueFactory(d -> new SimpleStringProperty(
                netSideAmount(d.getValue().periodDebit(), d.getValue().periodCredit(), true)));
        colTbPeriodCredit.setCellValueFactory(d -> new SimpleStringProperty(
                netSideAmount(d.getValue().periodDebit(), d.getValue().periodCredit(), false)));
        colTbAccumulatedDebit.setCellValueFactory(d -> new SimpleStringProperty(
                netSideAmount(d.getValue().accumulatedDebit(), d.getValue().accumulatedCredit(), true)));
        colTbAccumulatedCredit.setCellValueFactory(d -> new SimpleStringProperty(
                netSideAmount(d.getValue().accumulatedDebit(), d.getValue().accumulatedCredit(), false)));

        alignRight(colTbPeriodDebit);
        alignRight(colTbPeriodCredit);
        alignRight(colTbAccumulatedDebit);
        alignRight(colTbAccumulatedCredit);
    }

    private void setupIncomeStatementTable() {
        colIsCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().code()));
        colIsConcept.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().concept()));
        colIsPeriod.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().period()));
        colIsAccumulated.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().accumulated()));

        colIsConcept.setCellFactory(col -> incomeCell(true));
        colIsPeriod.setCellFactory(col -> incomeCell(false));
        colIsAccumulated.setCellFactory(col -> incomeCell(false));
    }

    private static TableCell<IncomeStatementRow, String> incomeCell(boolean concept) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("font-bold", "text-slate-500", "text-slate-700");
                setText(empty ? null : item);
                if (!concept) {
                    setAlignment(Pos.CENTER_RIGHT);
                }
                IncomeStatementRow row = getTableRow() == null ? null : getTableRow().getItem();
                if (empty || row == null) {
                    return;
                }
                if (row.kind() == IncomeStatementRow.RowKind.SECTION) {
                    getStyleClass().addAll("font-bold", "text-slate-500");
                } else if (row.kind() == IncomeStatementRow.RowKind.SUBTOTAL
                        || row.kind() == IncomeStatementRow.RowKind.RESULT) {
                    getStyleClass().addAll("font-bold", "text-slate-700");
                }
            }
        };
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
            boolean accountBased = kind == ReportKind.BALANCE_SHEET;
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
        if (kind != ReportKind.BALANCE_SHEET) {
            setStatus(statementStatusLabel,
                    "Solo el Balance de Situación se exporta desde esta pestaña. "
                            + "El Estado de Rendimiento Financiero tiene su propia pestaña.", true);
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
            byte[] pdf = exportService.exportBalanceSheetToPdf(accounts, start, end);

            File dir = new File(System.getProperty("user.home"), "Downloads");
            dir.mkdirs();
            File file = new File(dir, kind.fileName(start, end));
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(pdf);
            }
            logger.info("Exported {} to {}", kind.label, file.getAbsolutePath());
            setStatus(statementStatusLabel, "Exportado a " + file.getAbsolutePath(), false);
        } catch (IOException e) {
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
            if (start.isAfter(end)) {
                setStatus(trialStatusLabel,
                        "La fecha inicial no puede ser posterior a la fecha final.", true);
                return;
            }
            boolean includeSubAccounts = includeSubAccountsCheck.isSelected();
            AccountingReportService.TrialBalanceReport report =
                    accountingReportService.generateTrialBalanceReport(start, end, includeSubAccounts);
            lastTrialBalanceReport = report;
            trialBalanceTable.setItems(FXCollections.observableArrayList(report.lines()));
            updateTrialBalanceHeader(report);
            updateTrialBalanceTotals(report);
            btnExportTrialBalance.setDisable(report.lines().isEmpty());
            if (report.lines().isEmpty()) {
                setStatus(trialStatusLabel,
                        "Sin movimientos. Publique los comprobantes y verifique el rango de fechas.", true);
            } else {
                boolean balanced = report.totalPeriodDebit().compareTo(report.totalPeriodCredit()) == 0
                        && report.totalAccumulatedDebit().compareTo(report.totalAccumulatedCredit()) == 0;
                String message = report.lines().size() + " cuentas con movimientos.";
                if (!balanced) {
                    message += " El balance no cuadra.";
                }
                setStatus(trialStatusLabel, message, !balanced);
            }
        } catch (RuntimeException e) {
            logger.error("Error generating trial balance", e);
            lastTrialBalanceReport = null;
            btnExportTrialBalance.setDisable(true);
            setStatus(trialStatusLabel, "Error al generar: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onExportTrialBalance() {
        if (lastTrialBalanceReport == null) {
            setStatus(trialStatusLabel, "Genere el balance antes de exportarlo.", true);
            return;
        }
        try {
            Company company = currentCompany();
            String period = periodLabel(lastTrialBalanceReport.periodStart(),
                    lastTrialBalanceReport.periodEnd());
            String user = currentUserName();
            byte[] pdf = exportService.exportTrialBalanceToPdf(lastTrialBalanceReport, company,
                    period, CURRENCY_LABEL, user, "", "");

            File dir = new File(System.getProperty("user.home"), "Downloads");
            dir.mkdirs();
            File file = new File(dir, "balance_comprobacion_"
                    + lastTrialBalanceReport.periodEnd() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(pdf);
            }
            logger.info("Exported trial balance to {}", file.getAbsolutePath());
            setStatus(trialStatusLabel, "Exportado a " + file.getAbsolutePath(), false);
        } catch (IOException e) {
            logger.error("Error exporting trial balance to PDF", e);
            setStatus(trialStatusLabel, "Error al exportar: " + e.getMessage(), true);
        }
    }

    private void invalidateTrialBalance() {
        lastTrialBalanceReport = null;
        btnExportTrialBalance.setDisable(true);
    }

    private void updateTrialBalanceHeader(AccountingReportService.TrialBalanceReport report) {
        Company company = currentCompany();
        if (company == null) {
            trialCompanyLabel.setText("—");
        } else {
            String nif = company.getNif() != null ? company.getNif() : "";
            String code = company.getCode() != null ? company.getCode() : "";
            String name = company.getName() != null ? company.getName() : "";
            trialCompanyLabel.setText((nif + " " + name).trim() + "\n" + (code + "-" + name).trim());
        }
        trialPeriodLabel.setText("Período: " + periodLabel(report.periodStart(), report.periodEnd())
                + "   |   Moneda: " + CURRENCY_LABEL
                + "   |   Usuario: " + currentUserName());
    }

    private void updateTrialBalanceTotals(AccountingReportService.TrialBalanceReport report) {
        trialTotalsLabel.setText("Total Período: " + currencyAmount(report.totalPeriodDebit())
                + " / " + currencyAmount(report.totalPeriodCredit())
                + "      Total Acumulado: " + currencyAmount(report.totalAccumulatedDebit())
                + " / " + currencyAmount(report.totalAccumulatedCredit()));
    }

    @FXML
    private void onGenerateIncomeStatement() {
        LocalDate start = incomeStartDate.getValue();
        LocalDate end = incomeEndDate.getValue();
        if (start == null || end == null) {
            setStatus(incomeStatusLabel, "Complete el rango de fechas.", true);
            return;
        }
        if (start.isAfter(end)) {
            setStatus(incomeStatusLabel,
                    "La fecha inicial no puede ser posterior a la fecha final.", true);
            return;
        }
        try {
            AccountingReportService.IncomeStatementReport report =
                    accountingReportService.generateIncomeStatementReport(start, end);
            lastIncomeStatementReport = report;
            incomeStatementTable.setItems(FXCollections.observableArrayList(toIncomeStatementRows(report)));
            updateIncomeStatementHeader(report);
            updateIncomeStatementTotals(report);

            boolean hasMovements = !report.revenueLines().isEmpty() || !report.expenseLines().isEmpty();
            btnExportIncomeStatement.setDisable(!hasMovements);

            // The official printout and the formal report used by period
            // finalization share the same period, so create the latter here.
            FinancialReport formal = reportingController.generateIncomeStatement(start, end, end.getYear());
            lastIncomeStatementReportId = formal.getId();
            btnFinalizeIncomeStatement.setDisable(false);

            if (hasMovements) {
                setStatus(incomeStatusLabel,
                        report.revenueLines().size() + " cuentas de ingresos y "
                                + report.expenseLines().size() + " de egresos.", false);
            } else {
                setStatus(incomeStatusLabel,
                        "Sin movimientos. Publique los comprobantes y verifique el rango de fechas.", true);
            }
        } catch (RuntimeException e) {
            logger.error("Error generating income statement", e);
            lastIncomeStatementReport = null;
            lastIncomeStatementReportId = null;
            btnExportIncomeStatement.setDisable(true);
            btnFinalizeIncomeStatement.setDisable(true);
            setStatus(incomeStatusLabel, "Error al generar: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onFinalizeIncomeStatement() {
        if (lastIncomeStatementReportId == null) {
            setStatus(incomeStatusLabel, "Genere el estado antes de finalizarlo.", true);
            return;
        }
        try {
            reportingController.finalizeReport(lastIncomeStatementReportId);
            btnFinalizeIncomeStatement.setDisable(true);
            setStatus(incomeStatusLabel, "Informe #" + lastIncomeStatementReportId + " finalizado.", false);
        } catch (RuntimeException e) {
            logger.error("Error finalizing income statement", e);
            setStatus(incomeStatusLabel, "Error al finalizar: " + e.getMessage(), true);
        }
    }

    @FXML
    private void onExportIncomeStatement() {
        if (lastIncomeStatementReport == null) {
            setStatus(incomeStatusLabel, "Genere el estado antes de exportarlo.", true);
            return;
        }
        try {
            Company company = currentCompany();
            String period = periodLabel(lastIncomeStatementReport.periodStart(),
                    lastIncomeStatementReport.periodEnd());
            byte[] pdf = exportService.exportIncomeStatementReportToPdf(lastIncomeStatementReport,
                    company, period, CURRENCY_LABEL, currentUserName(), "", "");

            File dir = new File(System.getProperty("user.home"), "Downloads");
            dir.mkdirs();
            File file = new File(dir, "estado_rendimiento_"
                    + lastIncomeStatementReport.periodEnd() + ".pdf");
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(pdf);
            }
            logger.info("Exported income statement to {}", file.getAbsolutePath());
            setStatus(incomeStatusLabel, "Exportado a " + file.getAbsolutePath(), false);
        } catch (IOException e) {
            logger.error("Error exporting income statement to PDF", e);
            setStatus(incomeStatusLabel, "Error al exportar: " + e.getMessage(), true);
        }
    }

    private void invalidateIncomeStatement() {
        lastIncomeStatementReport = null;
        lastIncomeStatementReportId = null;
        btnExportIncomeStatement.setDisable(true);
        btnFinalizeIncomeStatement.setDisable(true);
    }

    private void updateIncomeStatementHeader(AccountingReportService.IncomeStatementReport report) {
        Company company = currentCompany();
        if (company == null) {
            incomeCompanyLabel.setText("—");
        } else {
            String nif = company.getNif() != null ? company.getNif() : "";
            String code = company.getCode() != null ? company.getCode() : "";
            String name = company.getName() != null ? company.getName() : "";
            incomeCompanyLabel.setText((nif + " " + name).trim() + "\n" + (code + "-" + name).trim());
        }
        incomePeriodLabel.setText("Período: " + periodLabel(report.periodStart(), report.periodEnd())
                + "   |   Moneda: " + CURRENCY_LABEL
                + "   |   Usuario: " + currentUserName());
    }

    private void updateIncomeStatementTotals(AccountingReportService.IncomeStatementReport report) {
        incomeTotalsLabel.setText("Ingresos: " + currencyAmount(report.totalRevenuePeriod())
                + " / " + currencyAmount(report.totalRevenueAccumulated())
                + "      Egresos: " + currencyAmount(report.totalExpensePeriod())
                + " / " + currencyAmount(report.totalExpenseAccumulated())
                + "      Resultado: " + currencyAmount(report.resultPeriod())
                + " / " + currencyAmount(report.resultAccumulated()));
    }

    private static List<IncomeStatementRow> toIncomeStatementRows(
            AccountingReportService.IncomeStatementReport report) {
        List<IncomeStatementRow> rows = new ArrayList<>();
        rows.add(IncomeStatementRow.section("INGRESOS"));
        for (AccountingReportService.IncomeStatementLine line : report.revenueLines()) {
            rows.add(IncomeStatementRow.account(line));
        }
        rows.add(IncomeStatementRow.subtotal(report.totalRevenuePeriod(),
                report.totalRevenueAccumulated()));
        rows.add(IncomeStatementRow.section("EGRESOS"));
        for (AccountingReportService.IncomeStatementLine line : report.expenseLines()) {
            rows.add(IncomeStatementRow.account(line));
        }
        rows.add(IncomeStatementRow.subtotal(report.totalExpensePeriod(),
                report.totalExpenseAccumulated()));
        rows.add(IncomeStatementRow.result(report.resultPeriod(), report.resultAccumulated()));
        return rows;
    }

    private Company currentCompany() {
        var current = companyService.getCurrentTenant();
        if (current != null && current.isPresent()) {
            return current.get();
        }
        var user = SecurityUtil.getCurrentUser();
        return user != null ? user.getCompany() : null;
    }

    private static String currentUserName() {
        var user = SecurityUtil.getCurrentUser();
        if (user == null) {
            return "—";
        }
        String name = user.getFullName();
        return name != null && !name.isBlank() ? name : user.getUsername();
    }

    private static String periodLabel(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            return "—";
        }
        if (start.getYear() == end.getYear() && start.getMonth() == end.getMonth()) {
            return monthLabel(end);
        }
        return monthLabel(start) + " a " + monthLabel(end);
    }

    private static String monthLabel(LocalDate date) {
        String[] months = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
                "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};
        return date.getYear() + "-" + months[date.getMonthValue() - 1];
    }

    private static String netSideAmount(BigDecimal debit, BigDecimal credit, boolean debitColumn) {
        BigDecimal debitValue = debit == null ? BigDecimal.ZERO : debit;
        BigDecimal creditValue = credit == null ? BigDecimal.ZERO : credit;
        if (debitValue.signum() == 0 && creditValue.signum() == 0) {
            return currencyAmount(BigDecimal.ZERO);
        }
        return debitColumn ? sideAmount(debitValue) : sideAmount(creditValue);
    }

    private static String sideAmount(BigDecimal value) {
        return value.signum() > 0 ? currencyAmount(value) : "";
    }

    private static String currencyAmount(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        return "$" + String.format(Locale.US, "%,.2f",
                amount.setScale(2, RoundingMode.HALF_UP));
    }

    private static <S> void alignRight(TableColumn<S, String> column) {
        column.setCellFactory(col -> new TableCell<S, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setAlignment(Pos.CENTER_RIGHT);
            }
        });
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

    private record IncomeStatementRow(RowKind kind, String code, String concept,
                                      String period, String accumulated) {
        private enum RowKind { SECTION, ACCOUNT, SUBTOTAL, RESULT }

        private static IncomeStatementRow section(String title) {
            return new IncomeStatementRow(RowKind.SECTION, "", "\u00A0\u00A0" + title, "", "");
        }

        private static IncomeStatementRow account(AccountingReportService.IncomeStatementLine line) {
            return new IncomeStatementRow(RowKind.ACCOUNT, line.accountCode(), line.accountName(),
                    currencyAmount(line.periodAmount()), currencyAmount(line.accumulatedAmount()));
        }

        private static IncomeStatementRow subtotal(BigDecimal period, BigDecimal accumulated) {
            return new IncomeStatementRow(RowKind.SUBTOTAL, "", "SubTotal",
                    currencyAmount(period), currencyAmount(accumulated));
        }

        private static IncomeStatementRow result(BigDecimal period, BigDecimal accumulated) {
            return new IncomeStatementRow(RowKind.RESULT, "", "Resultado",
                    currencyAmount(period), currencyAmount(accumulated));
        }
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
                (controller, req) -> controller.generateChangesInEquityStatement(req.start(), req.end(), req.year()));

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
