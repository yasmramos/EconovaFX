package com.econovafx.modules.accounting.controller;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.model.TransactionEntry;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.ui.util.ErrorState;
import com.econovafx.modules.core.ui.util.ModernDialog;
import com.econovafx.modules.core.ui.util.ToastNotifier;
import io.avaje.inject.Component;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.net.URL;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

/**
 * Controller for Comprobante Form Dialog
 */
public class ComprobanteFormController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(ComprobanteFormController.class);

    /** The form exposes one combo per level: CTA, SBCTA, SCTRO, ANAL, EPIG. */
    private static final int MAX_ACCOUNT_LEVELS = 5;

    private final AccountService accountService;
    private final TransactionService transactionService;

    // Reference to dialog handle for proper closure
    private ModernDialog.DialogHandle dialogHandle;

    /**
     * Sets the dialog handle for this controller.
     * Call this after loading the FXML to enable proper dialog closure.
     * @param handle The dialog handle
     */
    public void setDialogHandle(ModernDialog.DialogHandle handle) {
        this.dialogHandle = handle;
    }

    // Header fields
    @FXML
    private Label titleLabel;
    @FXML
    private Label numberLabel;
    @FXML
    private DatePicker datePicker;
    @FXML
    private TextField descriptionField;

    // Entries table
    @FXML
    private TableView<EntryRow> entriesTable;
    @FXML
    private TableColumn<EntryRow, Account> colCta;
    @FXML
    private TableColumn<EntryRow, Account> colSbcta;
    @FXML
    private TableColumn<EntryRow, Account> colSctro;
    @FXML
    private TableColumn<EntryRow, Account> colAnal;
    @FXML
    private TableColumn<EntryRow, Account> colEpig;
    @FXML
    private TableColumn<EntryRow, String> colDebit;
    @FXML
    private TableColumn<EntryRow, String> colCredit;

    // Totals
    @FXML
    private Label totalDebitLabel;
    @FXML
    private Label totalCreditLabel;
    @FXML
    private Label differenceLabel;
    @FXML
    private Label validationLabel;

    private final ObservableList<EntryRow> entriesData = FXCollections.observableArrayList();
    private List<Account> allAccounts;

    private Transaction editingTransaction;
    private boolean saved = false;

    public ComprobanteFormController(AccountService accountService, 
                                     TransactionService transactionService) {
        this.accountService = accountService;
        this.transactionService = transactionService;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        logger.info("ComprobanteFormController initialized");
        setupTableColumns();
        Label emptyTable = new Label("Sin líneas. Use «Agregar línea» para comenzar.");
        emptyTable.getStyleClass().add("text-muted-foreground");
        entriesTable.setPlaceholder(emptyTable);
        loadAccounts();
        
        // Set default date to today
        datePicker.setValue(LocalDate.now());
        
        // Add listeners for real-time validation
        entriesData.addListener((javafx.collections.ListChangeListener.Change<? extends EntryRow> c) -> updateTotals());
    }

    private void setupTableColumns() {
        // CTA column - root accounts only
        colCta.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getCtaAccount()));
        colCta.setCellFactory(column -> createAccountComboBoxCell(
                row -> row.getCtaAccount(),
                row -> account -> {
                    row.setCtaAccount(account);
                    // Reset all child accounts when parent changes
                    row.setSbctaAccount(null);
                    row.setSctroAccount(null);
                    row.setAnalAccount(null);
                    row.setEpigAccount(null);
                    // Refresh table to re-render the child columns
                    entriesTable.refresh();
                },
                null
        ));

        // SBCTA/SCTRO/ANAL/EPIG columns stay visible even when there are no
        // child accounts; the cell itself renders read-only (no combo box) in
        // that case.
        colSbcta.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getSbctaAccount()));
        colSbcta.setCellFactory(column -> createAccountComboBoxCell(
                row -> row.getSbctaAccount(),
                row -> account -> {
                    row.setSbctaAccount(account);
                    // Reset all child accounts
                    row.setSctroAccount(null);
                    row.setAnalAccount(null);
                    row.setEpigAccount(null);
                    entriesTable.refresh();
                },
                row -> row.getCtaAccount()
        ));

        colSctro.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getSctroAccount()));
        colSctro.setCellFactory(column -> createAccountComboBoxCell(
                row -> row.getSctroAccount(),
                row -> account -> {
                    row.setSctroAccount(account);
                    row.setAnalAccount(null);
                    row.setEpigAccount(null);
                    entriesTable.refresh();
                },
                row -> row.getSbctaAccount()
        ));

        colAnal.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getAnalAccount()));
        colAnal.setCellFactory(column -> createAccountComboBoxCell(
                row -> row.getAnalAccount(),
                row -> account -> {
                    row.setAnalAccount(account);
                    row.setEpigAccount(null);
                    entriesTable.refresh();
                },
                row -> row.getSctroAccount()
        ));

        colEpig.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getEpigAccount()));
        colEpig.setCellFactory(column -> createAccountComboBoxCell(
                row -> row.getEpigAccount(),
                row -> account -> row.setEpigAccount(account),
                row -> row.getAnalAccount()
        ));

        // Debit column: zero amounts stay blank in the grid.
        colDebit.setCellValueFactory(cellData -> cellData.getValue().debitProperty());
        colDebit.setCellFactory(column -> createAmountCell(false));
        colDebit.setOnEditCommit(event -> {
            EntryRow row = event.getRowValue();
            try {
                row.setDebit(normalizeAmount(event.getNewValue()));
                row.setCredit("");
                updateTotals();
            } catch (NumberFormatException e) {
                showAlert(Alert.AlertType.ERROR, "Error", "Formato de monto inválido");
                entriesTable.refresh();
            }
        });

        // Credit column: Enter on the last row appends a fresh line.
        colCredit.setCellValueFactory(cellData -> cellData.getValue().creditProperty());
        colCredit.setCellFactory(column -> createAmountCell(true));
        colCredit.setOnEditCommit(event -> {
            EntryRow row = event.getRowValue();
            try {
                row.setCredit(normalizeAmount(event.getNewValue()));
                row.setDebit("");
                updateTotals();
            } catch (NumberFormatException e) {
                showAlert(Alert.AlertType.ERROR, "Error", "Formato de monto inválido");
                entriesTable.refresh();
            }
        });

        entriesTable.setItems(entriesData);
        entriesTable.setEditable(true);
    }

    /**
     * Amount cell used by the Débito/Crédito columns. It hides zero amounts and,
     * when {@code addRowOnEnter} is set, appends a new line after Enter is
     * pressed on the last row (the grid-style quick entry flow).
     */
    private TableCell<EntryRow, String> createAmountCell(boolean addRowOnEnter) {
        return new TableCell<>() {
            private TextField editor;

            private TextField editor() {
                if (editor == null) {
                    editor = new TextField();
                    editor.setOnAction(e -> {
                        String text = editor.getText();
                        boolean wasLastRow = getIndex() == getTableView().getItems().size() - 1;
                        commitEdit(text);
                        if (addRowOnEnter && wasLastRow && canParseAmount(text)) {
                            entriesData.add(new EntryRow("", ""));
                            entriesTable.scrollTo(entriesData.size() - 1);
                            updateTotals();
                        }
                    });
                    editor.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                        if (e.getCode() == KeyCode.ESCAPE) {
                            cancelEdit();
                            e.consume();
                        }
                    });
                    editor.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                        if (wasFocused && !isFocused && isEditing()) {
                            commitEdit(editor.getText());
                        }
                    });
                }
                return editor;
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                    setGraphic(null);
                } else if (isEditing()) {
                    TextField field = editor();
                    field.setText(visibleAmount(item));
                    setText(null);
                    setGraphic(field);
                } else {
                    setText(visibleAmount(item));
                    setGraphic(null);
                }
            }

            @Override
            public void startEdit() {
                if (!isEditable() || !getTableColumn().isEditable() || !getTableView().isEditable()) {
                    return;
                }
                super.startEdit();
                TextField field = editor();
                field.setText(visibleAmount(getItem()));
                setText(null);
                setGraphic(field);
                field.requestFocus();
                field.selectAll();
            }

            @Override
            public void cancelEdit() {
                super.cancelEdit();
                setText(visibleAmount(getItem()));
                setGraphic(null);
            }

            @Override
            public void commitEdit(String newValue) {
                super.commitEdit(newValue);
                setText(visibleAmount(getItem()));
                setGraphic(null);
            }
        };
    }

    /** Text shown in an amount cell: zero amounts render as an empty cell. */
    static String visibleAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        try {
            BigDecimal amount = new BigDecimal(raw.trim().replace(",", ""));
            return amount.compareTo(BigDecimal.ZERO) == 0 ? "" : raw;
        } catch (NumberFormatException e) {
            return raw;
        }
    }

    /** Cleans user input; zero amounts collapse to an empty cell. */
    static String normalizeAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.trim().replace(",", "");
        BigDecimal amount = new BigDecimal(value);
        return amount.compareTo(BigDecimal.ZERO) == 0 ? "" : value;
    }

    private static boolean canParseAmount(String raw) {
        try {
            normalizeAmount(raw);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static BigDecimal parseAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(raw.trim().replace(",", ""));
    }

    /**
     * Create ComboBox cell factory for accounts with parent filtering
     */
    private TableCell<EntryRow, Account> createAccountComboBoxCell(
            java.util.function.Function<EntryRow, Account> getter,
            java.util.function.Function<EntryRow, java.util.function.Consumer<Account>> setterFactory,
            java.util.function.Function<EntryRow, Account> parentGetter) {
        
        return new TableCell<>() {
            private final ComboBox<Account> comboBox = new ComboBox<>();
            private final javafx.scene.layout.StackPane emptyCell = new javafx.scene.layout.StackPane();
            private final Tooltip accountTooltip = new Tooltip();
            /** True while the cell feeds the row value into the combo; those
             *  programmatic value changes must not fire the row setters. */
            private boolean syncingValue;
            
            {
                // The cell (button area) shows only the account number; the popup
                // list keeps "code - name" so the account can still be identified.
                comboBox.setButtonCell(new ListCell<>() {
                    @Override
                    protected void updateItem(Account account, boolean empty) {
                        super.updateItem(account, empty);
                        setText(empty || account == null ? null : account.getCode());
                    }
                });
                comboBox.setConverter(new StringConverter<>() {
                    @Override
                    public String toString(Account account) {
                        return account != null ? account.getCode() + " - " + account.getName() : "";
                    }

                    @Override
                    public Account fromString(String string) {
                        return null;
                    }
                });
                // The hierarchy columns are narrow; show the full code and name on hover.
                comboBox.setTooltip(accountTooltip);
                comboBox.valueProperty().addListener((obs, oldValue, newValue) -> {
                    if (newValue == null) {
                        accountTooltip.setText("");
                    } else {
                        accountTooltip.setText(newValue.getCode() + " - " + newValue.getName());
                    }
                });
                
                comboBox.setOnAction(e -> {
                    if (syncingValue || isEmpty()) {
                        return;
                    }
                    EntryRow row = getTableView().getItems().get(getIndex());
                    Account selected = comboBox.getValue();
                    if (java.util.Objects.equals(selected, getter.apply(row))) {
                        return;
                    }
                    java.util.function.Consumer<Account> setter = setterFactory.apply(row);
                    setter.accept(selected);
                });
                
                emptyCell.getStyleClass().add("table-empty-cell");
            }

            @Override
            protected void updateItem(Account item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                EntryRow row = getTableView().getItems().get(getIndex());
                List<Account> options;

                // If this column requires a parent and parent is not selected, show empty cell
                if (parentGetter != null) {
                    Account parent = parentGetter.apply(row);
                    if (parent == null) {
                        // Parent not selected, show empty gray cell
                        setGraphic(emptyCell);
                        return;
                    }

                    // Filter accounts based on parent
                    options = allAccounts.stream()
                            .filter(a -> a.getParentAccount() != null &&
                                         a.getParentAccount().getId().equals(parent.getId()))
                            .toList();
                } else {
                    // Root level - show all accounts with no parent
                    options = allAccounts.stream()
                            .filter(a -> a.getParentAccount() == null)
                            .toList();
                }

                if (options.isEmpty()) {
                    // No child accounts available, show empty cell
                    setGraphic(emptyCell);
                    return;
                }

                syncingValue = true;
                try {
                    comboBox.setItems(FXCollections.observableArrayList(options));
                    comboBox.setValue(item);
                } finally {
                    syncingValue = false;
                }
                setGraphic(comboBox);
            }
        };
    }

    private void loadAccounts() {
        allAccounts = accountService.getAllAccounts();
        if (allAccounts.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Advertencia", 
                    "No hay cuentas configuradas. Cree cuentas primero.");
        }
    }
    
    public void setEditingTransaction(Transaction transaction) {
        this.editingTransaction = transaction;
        if (transaction != null) {
            // Edit mode
            titleLabel.setText("Editar comprobante");
            numberLabel.setText(transaction.getNumber());
            datePicker.setValue(transaction.getDate());
            descriptionField.setText(transaction.getDescription());
            
            // Load entries
            entriesData.clear();
            for (TransactionEntry entry : transaction.getEntries()) {
                EntryRow row = new EntryRow(
                        normalizeAmount(entry.getDebitAmount().toPlainString()),
                        normalizeAmount(entry.getCreditAmount().toPlainString())
                );
                applyAccountHierarchy(row, entry.getAccount());
                entriesData.add(row);
            }
            entriesTable.refresh();
            updateTotals();
        } else {
            // New mode
            titleLabel.setText("Nuevo comprobante");
            numberLabel.setText("(Automático)");
        }
    }

    public Transaction getResult() {
        return saved ? editingTransaction : null;
    }

    /**
     * Expands an entry's account back into the CTA/SBCTA/SCTRO/ANAL/EPIG
     * columns by walking up its parents. Each column maps to one hierarchy
     * level, so a loaded entry must fill every ancestor: assigning it only to
     * its own level leaves the parent combo empty and the cell renders blank.
     */
    static void applyAccountHierarchy(EntryRow row, Account account) {
        List<Account> chain = new ArrayList<>();
        Account current = account;
        while (current != null && chain.size() < MAX_ACCOUNT_LEVELS && !chain.contains(current)) {
            chain.add(0, current);
            current = current.getParentAccount();
        }
        row.setCtaAccount(accountAt(chain, 0));
        row.setSbctaAccount(accountAt(chain, 1));
        row.setSctroAccount(accountAt(chain, 2));
        row.setAnalAccount(accountAt(chain, 3));
        row.setEpigAccount(accountAt(chain, 4));
    }

    private static Account accountAt(List<Account> chain, int index) {
        return index < chain.size() ? chain.get(index) : null;
    }

    @FXML
    private void addEntry() {
        entriesData.add(new EntryRow("", ""));
        updateTotals();
    }

    @FXML
    private void removeEntry() {
        EntryRow selected = entriesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Eliminar", "Seleccione una línea para eliminar");
            return;
        }
        entriesData.remove(selected);
        updateTotals();
    }

    @FXML
    private void save() {
        try {
            // Validate required fields
            LocalDate date = datePicker.getValue();
            String description = descriptionField.getText().trim();

            ErrorState.setError(datePicker, date == null);
            ErrorState.setError(descriptionField, description.isEmpty());

            if (date == null) {
                showAlert(Alert.AlertType.ERROR, "Validación", "La fecha es obligatoria");
                return;
            }
            if (description.isEmpty()) {
                showAlert(Alert.AlertType.ERROR, "Validación", "La descripción es obligatoria");
                return;
            }

            // Validate entries
            if (entriesData.isEmpty()) {
                showAlert(Alert.AlertType.ERROR, "Validación", "Debe agregar al menos una línea contable");
                return;
            }

            if (entriesData.size() < 2) {
                showAlert(Alert.AlertType.ERROR, "Validación", 
                        "Debe haber al menos 2 líneas (partida doble)");
                return;
            }

            // Validate all accounts are selected
            for (EntryRow row : entriesData) {
                if (row.getFinalAccount() == null) {
                    showAlert(Alert.AlertType.ERROR, "Validación", 
                            "Todas las líneas deben tener una cuenta seleccionada en CTA/SBCTA/SCTRO/ANAL/EPIG");
                    return;
                }
            }

            // Validate balanced
            BigDecimal totalDebit = BigDecimal.ZERO;
            BigDecimal totalCredit = BigDecimal.ZERO;
            List<TransactionService.TransactionEntryData> entryDataList = new ArrayList<>();

            for (EntryRow row : entriesData) {
                BigDecimal debit = parseAmount(row.getDebit());
                BigDecimal credit = parseAmount(row.getCredit());

                if (debit.compareTo(BigDecimal.ZERO) > 0 && credit.compareTo(BigDecimal.ZERO) > 0) {
                    showAlert(Alert.AlertType.ERROR, "Validación", 
                            "Cada línea debe tener solo Débito o Crédito, no ambos");
                    return;
                }

                totalDebit = totalDebit.add(debit);
                totalCredit = totalCredit.add(credit);

                entryDataList.add(new TransactionService.TransactionEntryData(
                        row.getFinalAccount().getId(),
                        debit,
                        credit,
                        "Asiento contable"
                ));
            }

            if (totalDebit.compareTo(totalCredit) != 0) {
                validationLabel.setVisible(true);
                validationLabel.setManaged(true);
                showAlert(Alert.AlertType.ERROR, "Validación", 
                        "El comprobante no está balanceado.\nDébito: " + totalDebit + 
                        "\nCrédito: " + totalCredit);
                return;
            }

            validationLabel.setVisible(false);
            validationLabel.setManaged(false);

            // Create or update transaction. The voucher form no longer edits a
            // third party; an existing one on the transaction is preserved.
            Transaction result;
            if (editingTransaction == null) {
                Transaction transaction = new Transaction();
                transaction.setDate(date);
                transaction.setType("JOURNAL");
                transaction.setDescription(description);
                transaction.setIsPosted(false);

                result = transactionService.createTransaction(transaction, entryDataList);
            } else {
                result = transactionService.updateTransaction(
                        editingTransaction.getId(),
                        date,
                        description,
                        editingTransaction.getThirdParty(),
                        entryDataList,
                        SecurityUtil.currentUsername());
            }

            editingTransaction = result;
            saved = true;
            closeDialog();

        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.ERROR, "Error", "Formato numérico inválido en montos");
        } catch (Exception e) {
            logger.error("Error saving comprobante", e);
            showAlert(Alert.AlertType.ERROR, "Error", "Error al guardar: " + e.getMessage());
        }
    }

    @FXML
    private void cancel() {
        saved = false;
        closeDialog();
    }

    private void updateTotals() {
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;

        for (EntryRow row : entriesData) {
            try {
                totalDebit = totalDebit.add(parseAmount(row.getDebit()));
            } catch (NumberFormatException e) {
                // Ignore invalid numbers during editing
            }
            try {
                totalCredit = totalCredit.add(parseAmount(row.getCredit()));
            } catch (NumberFormatException e) {
                // Ignore invalid numbers during editing
            }
        }

        totalDebitLabel.setText(totalDebit.toPlainString());
        totalCreditLabel.setText(totalCredit.toPlainString());
        
        BigDecimal difference = totalDebit.subtract(totalCredit);
        differenceLabel.setText(difference.toPlainString());
        
        if (difference.compareTo(BigDecimal.ZERO) == 0) {
            differenceLabel.getStyleClass().removeAll("value-warning", "value-negative");
            differenceLabel.getStyleClass().add("value-positive");
            validationLabel.setVisible(false);
            validationLabel.setManaged(false);
        } else {
            differenceLabel.getStyleClass().removeAll("value-positive", "value-negative");
            differenceLabel.getStyleClass().add("value-warning");
        }
    }

    private void closeDialog() {
        if (dialogHandle != null) {
            dialogHandle.close();
        } else {
            // Fallback to old method if handle not set
            Stage stage = (Stage) titleLabel.getScene().getWindow();
            stage.close();
        }
    }

    private void showAlert(Alert.AlertType alertType, String title, String message) {
        Alert alert = new Alert(alertType);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    /**
     * Data model for entry rows
     */
    public static class EntryRow {
        private Account ctaAccount;
        private Account sbctaAccount;
        private Account sctroAccount;
        private Account analAccount;
        private Account epigAccount;
        private final SimpleStringProperty debit;
        private final SimpleStringProperty credit;

        public EntryRow(String debit, String credit) {
            this.ctaAccount = null;
            this.sbctaAccount = null;
            this.sctroAccount = null;
            this.analAccount = null;
            this.epigAccount = null;
            this.debit = new SimpleStringProperty(debit);
            this.credit = new SimpleStringProperty(credit);
        }

        public Account getCtaAccount() { return ctaAccount; }
        public void setCtaAccount(Account account) { this.ctaAccount = account; }

        public Account getSbctaAccount() { return sbctaAccount; }
        public void setSbctaAccount(Account account) { this.sbctaAccount = account; }

        public Account getSctroAccount() { return sctroAccount; }
        public void setSctroAccount(Account account) { this.sctroAccount = account; }

        public Account getAnalAccount() { return analAccount; }
        public void setAnalAccount(Account account) { this.analAccount = account; }

        public Account getEpigAccount() { return epigAccount; }
        public void setEpigAccount(Account account) { this.epigAccount = account; }

        public Account getFinalAccount() {
            // Return the most specific account selected
            if (epigAccount != null) return epigAccount;
            if (analAccount != null) return analAccount;
            if (sctroAccount != null) return sctroAccount;
            if (sbctaAccount != null) return sbctaAccount;
            return ctaAccount;
        }

        public String getDebit() { return debit.get(); }
        public void setDebit(String debit) { this.debit.set(debit); }
        public SimpleStringProperty debitProperty() { return debit; }

        public String getCredit() { return credit.get(); }
        public void setCredit(String credit) { this.credit.set(credit); }
        public SimpleStringProperty creditProperty() { return credit; }
    }
}
