package com.econovafx.modules.core.ui.view;

import com.econovafx.core.i18n.I18nManager;
import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.billing.model.ThirdParty;
import com.econovafx.modules.accounting.model.Transaction;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.accounting.service.AccountingPeriodService;
import com.econovafx.modules.core.service.ExportService;
import com.econovafx.modules.billing.service.ThirdPartyService;
import com.econovafx.modules.accounting.service.TransactionService;
import com.econovafx.modules.accounting.controller.AccountClassController;
import com.econovafx.modules.accounting.controller.AccountFormController;
import com.econovafx.modules.accounting.controller.AccountingClosuresController;
import com.econovafx.modules.accounting.controller.AccountingPeriodsController;
import com.econovafx.modules.accounting.controller.AccountsController;
import com.econovafx.modules.accounting.controller.ComprobanteFormController;
import com.econovafx.modules.accounting.controller.ComprobantesController;
import com.econovafx.modules.core.ui.controller.DashboardController;
import com.econovafx.modules.core.ui.controller.CompaniesController;
import com.econovafx.modules.core.ui.controller.CompanyFormController;
import com.econovafx.modules.core.ui.controller.ExchangeRatesController;
import com.econovafx.modules.core.ui.controller.AuditLogsController;
import com.econovafx.modules.core.ui.controller.BackupController;
import com.econovafx.modules.core.ui.controller.HelpController;
import com.econovafx.modules.core.ui.controller.ProfileController;
import com.econovafx.modules.core.ui.controller.SystemSettingsController;
import com.econovafx.modules.core.ui.controller.UserFormController;
import com.econovafx.modules.core.ui.controller.UsersController;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.billing.controller.ThirdPartiesController;
import com.econovafx.modules.billing.controller.ThirdPartyFormController;
import com.econovafx.modules.accounting.controller.TransactionEntryController;
import com.econovafx.modules.accounting.controller.TransactionsController;
import com.econovafx.modules.inventory.controller.InventoryController;
import com.econovafx.modules.inventory.service.InventoryService;
import com.econovafx.modules.core.ui.util.ModernDialog;
import com.econovafx.modules.core.ui.util.StyleSheets;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Optional;

/**
 * Factory for creating UI views and dialogs
 */
public class ViewFactory {
    
    private static final Logger logger = LoggerFactory.getLogger(ViewFactory.class);
    private static final Runnable NO_OP = () -> { };
    
    private final DashboardController dashboardController;
    private final AccountsController accountsController;
    private final TransactionsController transactionsController;
    private final ThirdPartiesController thirdPartiesController;
    private final AccountingPeriodsController accountingPeriodsController;
    private final AccountingClosuresController accountingClosuresController;
    private final AccountClassController accountClassController;
    private final ExchangeRatesController exchangeRatesController;
    private final AccountFormController accountFormController;
    private final ThirdPartyFormController thirdPartyFormController;
    private final TransactionEntryController transactionEntryController;
    private final ComprobantesController comprobantesController;
    private final SystemSettingsController systemSettingsController;
    private final InventoryController inventoryController;
    private final com.econovafx.modules.core.ui.controller.WebViewController webViewController;
    private final com.econovafx.modules.reporting.controller.FinancialReportingViewController financialReportingViewController;
    private final CompaniesController companiesController;
    private final UsersController usersController;
    private final CompanyFormController companyFormController;
    private final UserFormController userFormController;
    private final ProfileController profileController;
    private final AuditLogsController auditLogsController;
    private final BackupController backupController;
    private final HelpController helpController;
    private final AccountService accountService;
    private final ThirdPartyService thirdPartyService;
    private final TransactionService transactionService;
    private final ExportService exportService;
    private final AccountingPeriodService accountingPeriodService;
    private final InventoryService inventoryService;

    /**
     * Navigates the shell to the transactions page. Wired by {@code App} once the
     * main window exists, because the shell controller is created after this
     * factory. Null until then.
     */
    private Runnable transactionsNavigator;

    /**
     * Refreshes the shell header after the signed-in user edits their profile.
     * Wired by {@code App} once the main window exists.
     */
    private Runnable profileUpdatedHandler = NO_OP;

    public ViewFactory(DashboardController dashboardController,
                      AccountsController accountsController,
                      TransactionsController transactionsController,
                      ThirdPartiesController thirdPartiesController,
                      AccountingPeriodsController accountingPeriodsController,
                      AccountingClosuresController accountingClosuresController,
                      AccountClassController accountClassController,
                      ExchangeRatesController exchangeRatesController,
                      AccountFormController accountFormController,
                      ThirdPartyFormController thirdPartyFormController,
                      TransactionEntryController transactionEntryController,
                      ComprobantesController comprobantesController,
                      SystemSettingsController systemSettingsController,
                      InventoryController inventoryController,
                      com.econovafx.modules.core.ui.controller.WebViewController webViewController,
                      com.econovafx.modules.reporting.controller.FinancialReportingViewController financialReportingViewController,
                      CompaniesController companiesController,
                      UsersController usersController,
                      CompanyFormController companyFormController,
                      UserFormController userFormController,
                      ProfileController profileController,
                      AuditLogsController auditLogsController,
                      BackupController backupController,
                      HelpController helpController,
                      AccountService accountService,
                      ThirdPartyService thirdPartyService,
                      TransactionService transactionService,
                      ExportService exportService,
                      AccountingPeriodService accountingPeriodService,
                      InventoryService inventoryService) {
        this.dashboardController = dashboardController;
        this.accountsController = accountsController;
        this.transactionsController = transactionsController;
        this.thirdPartiesController = thirdPartiesController;
        this.accountingPeriodsController = accountingPeriodsController;
        this.accountingClosuresController = accountingClosuresController;
        this.accountClassController = accountClassController;
        this.exchangeRatesController = exchangeRatesController;
        this.accountFormController = accountFormController;
        this.thirdPartyFormController = thirdPartyFormController;
        this.transactionEntryController = transactionEntryController;
        this.comprobantesController = comprobantesController;
        this.systemSettingsController = systemSettingsController;
        this.inventoryController = inventoryController;
        this.webViewController = webViewController;
        this.financialReportingViewController = financialReportingViewController;
        this.companiesController = companiesController;
        this.usersController = usersController;
        this.companyFormController = companyFormController;
        this.userFormController = userFormController;
        this.profileController = profileController;
        this.auditLogsController = auditLogsController;
        this.backupController = backupController;
        this.helpController = helpController;
        this.accountService = accountService;
        this.thirdPartyService = thirdPartyService;
        this.transactionService = transactionService;
        this.exportService = exportService;
        this.accountingPeriodService = accountingPeriodService;
        this.inventoryService = inventoryService;
    }

    public TransactionService getTransactionService() {
        return transactionService;
    }

    public ThirdPartyService getThirdPartyService() {
        return thirdPartyService;
    }

    public ExportService getExportService() {
        return exportService;
    }

    public DashboardController getDashboardController() {
        return dashboardController;
    }
    
    public Node createDashboardView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/dashboard.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> dashboardController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading dashboard view", e);
            throw new RuntimeException("Failed to load dashboard view", e);
        }
    }
    
    public Node createAccountsView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/accounts.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> accountsController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading accounts view", e);
            throw new RuntimeException("Failed to load accounts view", e);
        }
    }

    public Node loadFXML(String url , Class<?> clazz){
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(url));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> clazz);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading view", e);
            throw new RuntimeException("Failed to load view", e);
        }
    }
    
    public Node createTransactionsView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/transactions.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> transactionsController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading transactions view", e);
            throw new RuntimeException("Failed to load transactions view", e);
        }
    }

    public Node createComprobantesView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/comprobantes.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> comprobantesController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading comprobantes view", e);
            throw new RuntimeException("Failed to load comprobantes view", e);
        }
    }
    
    public Node createThirdPartiesView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/third-parties.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> thirdPartiesController);
            Node view = loader.load();
            // Store reference for dialog owner lookup
            this.currentThirdPartiesView = view;
            return view;
        } catch (IOException e) {
            logger.error("Error loading third parties view", e);
            throw new RuntimeException("Failed to load third parties view", e);
        }
    }
    
    private Node currentThirdPartiesView;
    
    public Node createAccountingPeriodsView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/accounting-periods.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> accountingPeriodsController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading accounting periods view", e);
            throw new RuntimeException("Failed to load accounting periods view", e);
        }
    }
    
    public Node createAccountingClosuresView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/accounting-closures.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> accountingClosuresController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading accounting closures view", e);
            throw new RuntimeException("Failed to load accounting closures view", e);
        }
    }
    
    public Node createInventoryView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/inventory.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> inventoryController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading inventory view", e);
            throw new RuntimeException("Failed to load inventory view", e);
        }
    }
    
    /**
     * Create the Web UI view for SvelteKit application.
     * @return The WebView node containing the web interface
     */
    public Node createWebView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/web-view.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> webViewController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading web view", e);
            throw new RuntimeException("Failed to load web view", e);
        }
    }

    public Node createFinancialReportingView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/financial-reporting.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> financialReportingViewController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading financial reporting view", e);
            throw new RuntimeException("Failed to load financial reporting view", e);
        }
    }

    public Node createCompaniesView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/companies.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> companiesController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading companies view", e);
            throw new RuntimeException("Failed to load companies view", e);
        }
    }

    public Node createUsersView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/users.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> usersController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading users view", e);
            throw new RuntimeException("Failed to load users view", e);
        }
    }

    public Node createAuditLogsView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/audit-logs.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> auditLogsController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading audit logs view", e);
            throw new RuntimeException("Failed to load audit logs view", e);
        }
    }

    public Node createBackupView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/backup.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> backupController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading backup view", e);
            throw new RuntimeException("Failed to load backup view", e);
        }
    }

    public Node createHelpView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/help.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> helpController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading help view", e);
            throw new RuntimeException("Failed to load help view", e);
        }
    }

    public Node createProfileView() {
        try {
            profileController.setProfileUpdatedHandler(this::notifyProfileUpdated);
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/profile.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> profileController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading profile view", e);
            throw new RuntimeException("Failed to load profile view", e);
        }
    }

    public Optional<Company> showCompanyFormDialog(Company company) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/company-form.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> companyFormController);
            Parent root = loader.load();

            companyFormController.setEditingCompany(company);

            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle(company == null ? "Nueva empresa" : "Editar empresa");

            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);
            StyleSheets.apply(scene, "/css/dialog-styles.css");

            stage.setScene(scene);
            stage.setResizable(false);
            setupDraggable(stage, root);

            stage.showAndWait();

            return Optional.ofNullable(companyFormController.getResult());
        } catch (IOException e) {
            logger.error("Error showing company form dialog", e);
            return Optional.empty();
        }
    }

    public Optional<User> showUserFormDialog(User user) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/user-form.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> userFormController);
            Parent root = loader.load();

            userFormController.setEditingUser(user);

            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle(user == null ? "Nuevo usuario" : "Editar usuario");

            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);
            StyleSheets.apply(scene, "/css/dialog-styles.css");

            stage.setScene(scene);
            stage.setResizable(false);
            setupDraggable(stage, root);

            stage.showAndWait();

            return Optional.ofNullable(userFormController.getResult());
        } catch (IOException e) {
            logger.error("Error showing user form dialog", e);
            return Optional.empty();
        }
    }
    
    public Optional<Account> showAccountFormDialog(Account account) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/account-form.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> accountFormController);
            Parent root = loader.load();

            accountFormController.setEditingAccount(account);

            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle(account == null ? "Nueva Cuenta" : "Editar Cuenta");
            
            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);

            // These forms live in their own UNDECORATED stage, so they need the
            // full design system, not just the dialog sheet.
            StyleSheets.apply(scene, "/css/dialog-styles.css");
            
            stage.setScene(scene);
            stage.setResizable(false);
            
            // Make dialog draggable via FXML
            setupDraggable(stage, root);
            
            stage.showAndWait();

            return Optional.ofNullable(accountFormController.getResult());

        } catch (IOException e) {
            logger.error("Error showing account form dialog", e);
            return Optional.empty();
        }
    }
    
    public Optional<Transaction> showTransactionEntryDialog(Transaction transaction) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/transaction-entry.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> transactionEntryController);
            Parent root = loader.load();

            Stage stage = new Stage(StageStyle.UNDECORATED);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Nueva Transacción");
            
            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);

            // These forms live in their own UNDECORATED stage, so they need the
            // full design system, not just the dialog sheet.
            StyleSheets.apply(scene, "/css/dialog-styles.css");
            
            stage.setScene(scene);
            stage.setResizable(true);
            
            // Make dialog draggable
            setupDraggable(stage, root);
            
            stage.showAndWait();

            return Optional.ofNullable(transactionEntryController.getResult());

        } catch (IOException e) {
            logger.error("Error showing transaction entry dialog", e);
            return Optional.empty();
        }
    }

    public Optional<Transaction> showComprobanteFormDialog(Transaction transaction) {
        try {
            ComprobanteFormController controller = new ComprobanteFormController(accountService, transactionService);
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/comprobante-form.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> controller);
            Parent root = loader.load();

            // This dialog is hosted by ModernDialog inside the main scene, whose
            // stylesheets do not include dialog-styles.css. Apply it at the root
            // or .dialog-container stays transparent and every form control loses
            // its surface, border and spacing.
            StyleSheets.apply(root, "/css/dialog-styles.css");

            controller.setEditingTransaction(transaction);

            // Use ModernDialog for web-style modal with backdrop blur
            Stage ownerStage = comprobantesController != null && comprobantesController.getRootNode() != null ? 
                (Stage) comprobantesController.getRootNode().getScene().getWindow() : null;
            if (ownerStage == null) {
                logger.warn("Could not determine owner stage for comprobante dialog");
                return Optional.empty();
            }
            
            // Show dialog using showModal to get handle, then set it on controller
            // The form paints its own header, so do not add a second title bar.
            ModernDialog.DialogHandle handle = ModernDialog.showModal(ownerStage, root, null);
            controller.setDialogHandle(handle);
            
            // Wait for closure using showAndWait which uses nested event loop internally
            // We need to wait on the handle's closeProperty
            Object nestedLoopKey = new Object();
            handle.closeProperty().addListener((obs, wasClosed, isClosed) -> {
                if (isClosed) {
                    Platform.exitNestedEventLoop(nestedLoopKey, null);
                }
            });
            Platform.enterNestedEventLoop(nestedLoopKey);

            return Optional.ofNullable(controller.getResult());

        } catch (IOException e) {
            logger.error("Error showing comprobante form dialog", e);
            return Optional.empty();
        }
    }
    
    public Optional<ThirdParty> showThirdPartyFormDialog(ThirdParty thirdParty) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/third-party-form.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> thirdPartyFormController);
            Parent root = loader.load();

            thirdPartyFormController.setEditingThirdParty(thirdParty);

            // Use ModernDialog for web-style modal with backdrop blur
            Stage ownerStage = currentThirdPartiesView != null ? 
                (Stage) currentThirdPartiesView.getScene().getWindow() : null;
            if (ownerStage == null) {
                logger.warn("Could not determine owner stage for dialog");
                return Optional.empty();
            }
            
            // Show dialog using showModal to get handle, then set it on controller
            ModernDialog.DialogHandle handle = ModernDialog.showModal(ownerStage, root, thirdParty == null ? "New Third Party" : "Edit Third Party");
            thirdPartyFormController.setDialogHandle(handle);
            
            // Wait for closure using showAndWait which uses nested event loop internally
            Object nestedLoopKey = new Object();
            handle.closeProperty().addListener((obs, wasClosed, isClosed) -> {
                if (isClosed) {
                    Platform.exitNestedEventLoop(nestedLoopKey, null);
                }
            });
            Platform.enterNestedEventLoop(nestedLoopKey);

            return Optional.ofNullable(thirdPartyFormController.getResult());

        } catch (IOException e) {
            logger.error("Error showing third party form dialog", e);
            return Optional.empty();
        }
    }

    /**
     * Setup draggable window for undecorated stages
     */
    private void setupDraggable(Stage stage, Parent root) {
        final double[] xOffset = new double[1];
        final double[] yOffset = new double[1];

        root.setOnMousePressed(event -> {
            xOffset[0] = event.getSceneX();
            yOffset[0] = event.getSceneY();
        });

        root.setOnMouseDragged(event -> {
            stage.setX(event.getScreenX() - xOffset[0]);
            stage.setY(event.getScreenY() - yOffset[0]);
        });
    }

    /**
     * Opens the System Settings screen as an in-app modal over the shell.
     *
     * <p>The screen paints its own header, so no modal title is passed: a second
     * one would duplicate it and add height.
     *
     * @param ownerStage window the dialog is scrimmed over; must own a scene
     */
    public void loadSystemSettings(Stage ownerStage) {
        if (ownerStage == null || ownerStage.getScene() == null) {
            logger.warn("Cannot open system settings: no owner window to host the modal");
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/econovafx/ui/view/system-settings.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> systemSettingsController);
            Parent root = loader.load();

            // The overlay lives inside the main scene, whose stylesheets do not
            // carry this screen, so both sheets are applied at the root:
            // dialog-styles.css holds the modal card's shadow, and the settings
            // sheet has to come after it so its own rules win.
            StyleSheets.apply(root, "/css/dialog-styles.css",
                    "/com/econovafx/ui/css/system-settings.css");

            ModernDialog.DialogHandle handle = ModernDialog.showModal(ownerStage, root, null);
            systemSettingsController.setDialogHandle(handle);
        } catch (IOException e) {
            logger.error("Error loading system settings view", e);
            throw new RuntimeException("Failed to load system settings view", e);
        }
    }

    /**
     * Create Account Classification view
     */
    public Node createAccountClassView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/account-class.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> accountClassController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading account classification view", e);
            throw new RuntimeException("Failed to load account classification view", e);
        }
    }

    /**
     * Create Exchange Rates view
     */
    public Node createExchangeRatesView() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/exchange-rates.fxml"));
            loader.setResources(I18nManager.getBundle());
            loader.setControllerFactory(cls -> exchangeRatesController);
            return loader.load();
        } catch (IOException e) {
            logger.error("Error loading exchange rates view", e);
            throw new RuntimeException("Failed to load exchange rates view", e);
        }
    }

    /**
     * Registers the shell action that opens the transactions page. Called by
     * {@code App} after the main window is built.
     */
    public void setTransactionsNavigator(Runnable transactionsNavigator) {
        this.transactionsNavigator = transactionsNavigator;
    }

    /**
     * Registers the shell action that refreshes the header after a profile edit.
     * Called by {@code App} after the main window is built.
     */
    public void setProfileUpdatedHandler(Runnable profileUpdatedHandler) {
        this.profileUpdatedHandler = profileUpdatedHandler != null ? profileUpdatedHandler : NO_OP;
    }

    private void notifyProfileUpdated() {
        profileUpdatedHandler.run();
    }

    /**
     * Navigate to the transactions page via the main shell.
     */
    public void showTransactions() {
        if (transactionsNavigator != null) {
            transactionsNavigator.run();
        } else {
            logger.warn("Transactions navigator is not configured, cannot switch to transactions view");
        }
    }
}
