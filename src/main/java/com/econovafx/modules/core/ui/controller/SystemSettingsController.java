package com.econovafx.modules.core.ui.controller;

import com.econovafx.core.i18n.I18nManager;
import com.econovafx.modules.core.model.SystemConfiguration;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.core.service.NotificationService;
import com.econovafx.modules.core.service.SystemConfigService;
import com.econovafx.modules.core.service.backup.BackupSchedulerService;
import com.econovafx.modules.core.ui.util.ModernDialog;
import com.econovafx.modules.core.ui.util.StyleSheets;
import com.econovafx.modules.core.ui.util.ThemeManager;
import com.econovafx.modules.core.ui.view.ViewFactory;
import io.avaje.inject.Component;
import jakarta.inject.Inject;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Controller for the general system settings screen.
 * Layout inspired by preferencesFx, with side navigation.
 */
@Component
public class SystemSettingsController {
    
    private ViewFactory viewFactory;

    /**
     * Handle of the in-app modal that hosts this screen. Null while the screen
     * is not shown, or when a host mounts it some other way.
     */
    private ModernDialog.DialogHandle dialogHandle;

    @Inject
    SystemConfigService systemConfigService;

    @Inject
    NotificationService notificationService;

    @Inject
    AuditService auditService;
    
    @Inject
    BackupSchedulerService backupSchedulerService;

    @FXML
    private VBox sidebarContainer;

    @FXML
    private StackPane contentArea;

    @FXML
    private VBox rootContainer; // Main container for notifications

    // These controls are not declared in the FXML: each category panel is built
    // in code by switchContent(), so the controls are instantiated here.
    private TextField companyNameField;
    private TextField taxIdField;
    private TextArea addressField;
    private TextField phoneField;
    private TextField emailField;
    private ImageView logoPreview;
    private ComboBox<String> fiscalYearStartCombo;
    private ComboBox<String> currencyCombo;
    private ComboBox<String> inventoryMethodCombo;
    private CheckBox autoBackupCheck;
    private TextField backupPathField;
    private Spinner<Integer> backupFrequencySpinner;
    private Spinner<Integer> passwordMinLengthSpinner;
    private Spinner<Integer> passwordExpirySpinner;
    private Spinner<Integer> maxLoginAttemptsSpinner;
    private Spinner<Integer> sessionTimeoutSpinner;
    private CheckBox auditEnabledCheck;
    private Spinner<Integer> auditRetentionSpinner;
    private ComboBox<String> themeCombo;
    private ComboBox<String> languageCombo;

    /** Configuration loaded when the screen opens, written back when the user saves. */
    private SystemConfiguration config;

    private ResourceBundle resources;

    // Combo labels and the model values they stand for.
    private static final String[] FISCAL_MONTH_LABELS = {"1 de Enero", "1 de Abril", "1 de Julio"};
    private static final Integer[] FISCAL_MONTHS = {1, 4, 7};
    private static final String[] VALUATION_LABELS = {"PEPS (FIFO)", "Promedio Ponderado"};
    private static final String[] VALUATION_METHODS = {"PEPS", "PROMEDIO_PONDERADO"};
    private static final String[] LANGUAGE_LABELS = {"Español", "English"};
    private static final String[] LOCALES = {"es_CU", "en_US"};
    private static final String[] THEME_LABELS = {"Claro", "Oscuro"};
    private static final Boolean[] THEME_DARK = {Boolean.FALSE, Boolean.TRUE};

    private static final Logger logger = LoggerFactory.getLogger(SystemSettingsController.class);

    @FXML
    public void initialize() {
        createControls();
        setupSidebar();
        loadCurrentSettings();
        setupListeners();
    }

    /**
     * Instantiates the form controls. The FXML declares only the shell (header,
     * sidebar and content area); each category's panel is assembled in code.
     */
    private void createControls() {
        companyNameField = new TextField();
        taxIdField = new TextField();
        addressField = new TextArea();
        addressField.setPrefRowCount(3);
        phoneField = new TextField();
        emailField = new TextField();

        logoPreview = new ImageView();
        logoPreview.setFitWidth(120);
        logoPreview.setFitHeight(120);
        logoPreview.setPreserveRatio(true);

        fiscalYearStartCombo = new ComboBox<>();
        currencyCombo = new ComboBox<>();
        inventoryMethodCombo = new ComboBox<>();
        themeCombo = new ComboBox<>();
        languageCombo = new ComboBox<>();

        autoBackupCheck = new CheckBox("Activar copias automáticas");
        backupPathField = new TextField();
        backupFrequencySpinner = new Spinner<>(1, 365, 7);

        passwordMinLengthSpinner = new Spinner<>(4, 32, 6);
        passwordExpirySpinner = new Spinner<>(0, 365, 90);
        maxLoginAttemptsSpinner = new Spinner<>(1, 20, 5);
        sessionTimeoutSpinner = new Spinner<>(1, 480, 30);
        auditEnabledCheck = new CheckBox("Registrar trazas de auditoría");
        auditRetentionSpinner = new Spinner<>(1, 30, 5);

        // The panels are assembled in code, so the controls need ids for the
        // dialog tests (and any automation) to reach them.
        companyNameField.setId("companyNameField");
        taxIdField.setId("taxIdField");
        addressField.setId("addressField");
        phoneField.setId("phoneField");
        emailField.setId("emailField");
        fiscalYearStartCombo.setId("fiscalYearStartCombo");
        currencyCombo.setId("currencyCombo");
        inventoryMethodCombo.setId("inventoryMethodCombo");
        autoBackupCheck.setId("autoBackupCheck");
        backupPathField.setId("backupPathField");
        backupFrequencySpinner.setId("backupFrequencySpinner");
        passwordMinLengthSpinner.setId("passwordMinLengthSpinner");
        passwordExpirySpinner.setId("passwordExpirySpinner");
        maxLoginAttemptsSpinner.setId("maxLoginAttemptsSpinner");
        sessionTimeoutSpinner.setId("sessionTimeoutSpinner");
        auditEnabledCheck.setId("auditEnabledCheck");
        auditRetentionSpinner.setId("auditRetentionSpinner");
        themeCombo.setId("themeCombo");
        languageCombo.setId("languageCombo");
    }

    /**
     * Closes the settings screen (the header's "Cerrar" action).
     */
    @FXML
    private void closeWindow() {
        if (dialogHandle != null) {
            dialogHandle.close();
            dialogHandle = null;
            return;
        }
        // No modal handle: the screen was mounted in its own window, so hide it.
        if (rootContainer != null && rootContainer.getScene() != null
                && rootContainer.getScene().getWindow() != null) {
            rootContainer.getScene().getWindow().hide();
        }
    }

    /**
     * Hands this screen the handle of the modal that hosts it, so its header
     * closes that overlay instead of looking for a window.
     */
    public void setDialogHandle(ModernDialog.DialogHandle dialogHandle) {
        this.dialogHandle = dialogHandle;
    }

    private void setupSidebar() {
        sidebarContainer.getChildren().clear();
        
        String[] categories = {
            "Empresa",
            "Contabilidad",
            "Inventario",
            "Seguridad",
            "Copias de Seguridad",
            "Interfaz",
            "Base de Datos"
        };

        for (String category : categories) {
            Button btn = new Button(category);
            btn.getStyleClass().add("sidebar-button");
            btn.setMaxWidth(Double.MAX_VALUE);
            btn.setOnAction(e -> switchContent(category));
            sidebarContainer.getChildren().add(btn);
        }
        
        // Select the first category by default
        if (!sidebarContainer.getChildren().isEmpty()) {
            switchContent("Empresa");
        }
    }

    private void switchContent(String category) {
        contentArea.getChildren().clear();
        VBox panel = new VBox(15);
        panel.getStyleClass().add("settings-panel");
        panel.setPadding(new javafx.geometry.Insets(20));

        Label title = new Label("Configuración de " + category);
        title.getStyleClass().add("settings-title");

        switch (category) {
            case "Empresa":
                panel.getChildren().addAll(
                    createFormLabel("Nombre de la Empresa"), companyNameField,
                    createFormLabel("NIF / CIF"), taxIdField,
                    createFormLabel("Dirección"), addressField,
                    createFormLabel("Teléfono"), phoneField,
                    createFormLabel("Email"), emailField,
                    createButton("Cambiar Logo", this::changeLogo),
                    logoPreview
                );
                break;
            case "Contabilidad":
                panel.getChildren().addAll(
                    createFormLabel("Inicio del Ejercicio Fiscal"), fiscalYearStartCombo,
                    createFormLabel("Moneda Base"), currencyCombo
                );
                break;
            case "Inventario":
                Label stockHint = new Label(
                    "El stock mínimo se define por ítem, en el diálogo de cada artículo del inventario.");
                stockHint.getStyleClass().add("form-hint");
                stockHint.setWrapText(true);
                panel.getChildren().addAll(
                    createFormLabel("Método de Valoración por Defecto"), inventoryMethodCombo,
                    stockHint
                );
                break;
            case "Seguridad":
                panel.getChildren().addAll(
                    createFormLabel("Longitud Mínima de Contraseña"), passwordMinLengthSpinner,
                    createFormLabel("Expiración de Contraseña (días, 0 = nunca)"), passwordExpirySpinner,
                    createFormLabel("Intentos Fallidos Permitidos"), maxLoginAttemptsSpinner,
                    createFormLabel("Tiempo de Sesión (minutos)"), sessionTimeoutSpinner,
                    createFormLabel("Auditoría"), auditEnabledCheck,
                    createFormLabel("Conservación de Trazas (años)"), auditRetentionSpinner
                );
                break;
            case "Copias de Seguridad":
                panel.getChildren().addAll(
                    autoBackupCheck,
                    createFormLabel("Ruta de Copias"), backupPathField,
                    createButton("Seleccionar Carpeta", this::selectBackupPath),
                    createFormLabel("Frecuencia (días)"), backupFrequencySpinner
                );
                break;
            case "Interfaz":
                panel.getChildren().addAll(
                    createFormLabel("Tema"), themeCombo,
                    createFormLabel("Idioma"), languageCombo
                );
                break;
            case "Base de Datos":
                Button openDbBtn = createButton("Reconfigurar Base de Datos", ev -> openDatabaseSetup());
                Label note = new Label("Cambiar la configuración de la base de datos requiere reiniciar la aplicación.");
                note.setWrapText(true);
                panel.getChildren().addAll(createFormLabel("Base de Datos"), note, openDbBtn);
                break;
        }

        Button saveBtn = new Button("Guardar Cambios");
        saveBtn.getStyleClass().add("primary-button");
        saveBtn.setOnAction(e -> saveSettings(category));
        
        panel.getChildren().add(saveBtn);
        contentArea.getChildren().add(panel);
    }

    private void openDatabaseSetup() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/database-setup.fxml"));
            loader.setResources(com.econovafx.core.i18n.I18nManager.getBundle());
            VBox root = loader.load();
            Scene scene = new Scene(root);
            StyleSheets.apply(scene, "/css/dialog-styles.css", "/css/database-setup.css");

            Stage dialog = new Stage();
            dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            dialog.initStyle(javafx.stage.StageStyle.UNDECORATED);
            dialog.setScene(scene);
            dialog.centerOnScreen();

            com.econovafx.modules.core.ui.controller.DatabaseSetupController controller = loader.getController();
            controller.setDialogStage(dialog);
            dialog.showAndWait();

            if (controller.isSaved()) {
                // Inform user that a restart is required
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("Reiniciar requerido");
                alert.setHeaderText("Cambios aplicados");
                alert.setContentText("La configuración de la base de datos ha sido guardada. Reinicie la aplicación para aplicar los cambios.");
                alert.showAndWait();
            }

        } catch (Exception ex) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Error");
            alert.setHeaderText("No se pudo abrir el asistente de base de datos");
            alert.setContentText(ex.getMessage());
            alert.showAndWait();
        }
    }

    private Label createFormLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("form-label");
        return label;
    }

    private Button createButton(String text, javafx.event.EventHandler<javafx.scene.input.MouseEvent> action) {
        Button btn = new Button(text);
        btn.getStyleClass().add("secondary-button");
        btn.setOnMouseClicked(action);
        return btn;
    }

    private void loadCurrentSettings() {
        config = systemConfigService.getCurrentConfig();

        companyNameField.setText(text(config.getEntityName()));
        taxIdField.setText(text(config.getEntityNIF()));
        addressField.setText(text(config.getEntityAddress()));
        phoneField.setText(text(config.getEntityPhone()));
        emailField.setText(text(config.getEntityEmail()));
        showLogo(config.getLogoPath());

        fiscalYearStartCombo.getItems().setAll(FISCAL_MONTH_LABELS);
        fiscalYearStartCombo.setValue(
            labelOf(FISCAL_MONTH_LABELS, FISCAL_MONTHS, config.getFiscalYearStartMonth()));

        currencyCombo.getItems().setAll("CUP", "USD", "EUR");
        currencyCombo.setValue(text(config.getBaseCurrency()).isEmpty() ? "CUP" : config.getBaseCurrency());

        inventoryMethodCombo.getItems().setAll(VALUATION_LABELS);
        inventoryMethodCombo.setValue(
            labelOf(VALUATION_LABELS, VALUATION_METHODS, config.getInventoryValuationMethod()));

        autoBackupCheck.setSelected(Boolean.TRUE.equals(config.getAutoBackupEnabled()));
        backupPathField.setText(text(config.getBackupPath()));
        backupFrequencySpinner.getValueFactory().setValue(number(config.getBackupFrequencyDays(), 7));

        passwordMinLengthSpinner.getValueFactory().setValue(number(config.getPasswordMinLength(), 6));
        passwordExpirySpinner.getValueFactory().setValue(number(config.getPasswordExpirationDays(), 90));
        maxLoginAttemptsSpinner.getValueFactory().setValue(number(config.getMaxLoginAttempts(), 5));
        sessionTimeoutSpinner.getValueFactory().setValue(number(config.getSessionTimeoutMinutes(), 30));
        auditEnabledCheck.setSelected(!Boolean.FALSE.equals(config.getAuditEnabled()));
        auditRetentionSpinner.getValueFactory().setValue(number(config.getAuditRetentionYears(), 5));

        themeCombo.getItems().setAll(THEME_LABELS);
        themeCombo.setValue(ThemeManager.isDark() ? THEME_LABELS[1] : THEME_LABELS[0]);

        languageCombo.getItems().setAll(LANGUAGE_LABELS);
        languageCombo.setValue(labelOf(LANGUAGE_LABELS, LOCALES, config.getLocale()));
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static int number(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    /** Label of the entry whose model value is {@code value}, or the first label. */
    private static <T> String labelOf(String[] labels, T[] values, T value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) {
                return labels[i];
            }
        }
        return labels[0];
    }

    /** Model value the combo's {@code label} stands for, or the first value. */
    private static <T> T valueOf(String[] labels, T[] values, String label) {
        for (int i = 0; i < labels.length; i++) {
            if (labels[i].equals(label)) {
                return values[i];
            }
        }
        return values[0];
    }
    private void setupListeners() {
        // Reconfigure the scheduler when the backup settings change. A simple
        // debounce keeps a burst of changes from firing it repeatedly.
        java.util.concurrent.atomic.AtomicBoolean isProcessing = new java.util.concurrent.atomic.AtomicBoolean(false);
        
        autoBackupCheck.selectedProperty().addListener((obs, wasSelected, isNowSelected) -> {
            if (isProcessing.compareAndSet(false, true)) {
                try {
                    if (backupSchedulerService != null) {
                        backupSchedulerService.reconfigureScheduler();
                    }
                } finally {
                    // Reset after a short delay to prevent rapid re-triggering
                    javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(
                        javafx.util.Duration.millis(500));
                    delay.setOnFinished(e -> isProcessing.set(false));
                    delay.play();
                }
            }
        });
        
        backupPathField.textProperty().addListener((obs, oldVal, newVal) -> {
            // Only trigger on significant changes (avoid firing on every keystroke)
            if (backupSchedulerService != null && autoBackupCheck.isSelected() 
                && !isProcessing.get()) {
                // Schedule reconfiguration after user stops typing for 1 second
                javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(
                    javafx.util.Duration.seconds(1));
                delay.setOnFinished(e -> {
                    if (!isProcessing.get()) {
                        backupSchedulerService.reconfigureScheduler();
                    }
                });
                delay.play();
            }
        });
    }

    private void changeLogo(javafx.scene.input.MouseEvent event) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imágenes", "*.png", "*.jpg", "*.jpeg"));
        Stage stage = (Stage) ((javafx.scene.Node) event.getSource()).getScene().getWindow();
        File file = fileChooser.showOpenDialog(stage);
        if (file != null) {
            config.setLogoPath(file.getAbsolutePath());
            showLogo(config.getLogoPath());
            notificationService.showInfo(rootContainer,
                "Logo seleccionado. Pulse Guardar Cambios para aplicarlo.");
        }
    }

    private void selectBackupPath(javafx.scene.input.MouseEvent event) {
        DirectoryChooser dirChooser = new DirectoryChooser();
        Stage stage = (Stage) ((javafx.scene.Node) event.getSource()).getScene().getWindow();
        File dir = dirChooser.showDialog(stage);
        if (dir != null) {
            backupPathField.setText(dir.getAbsolutePath());
        }
    }

    private void saveSettings(String category) {
        try {
            applySettings(category);
            config = systemConfigService.saveConfig(config);
            notificationService.showSuccess(rootContainer, "Configuración de " + category + " guardada");
            if ("Copias de Seguridad".equals(category) && backupSchedulerService != null) {
                backupSchedulerService.reconfigureScheduler();
            }
            if ("Interfaz".equals(category)) {
                notificationService.showInfo(rootContainer,
                    "El tema se aplica al instante; el idioma se completa al reiniciar.");
            }
        } catch (IllegalArgumentException invalid) {
            // The service rejects an incomplete or inconsistent configuration.
            notificationService.showError(rootContainer, invalid.getMessage());
        } catch (RuntimeException failure) {
            logger.error("Could not save the {} settings", category, failure);
            notificationService.showError(rootContainer,
                "No se pudo guardar la configuración: " + failure.getMessage());
        }
    }

    /** Copies the controls of {@code category} into the loaded configuration. */
    private void applySettings(String category) {
        switch (category) {
            case "Empresa" -> {
                config.setEntityName(companyNameField.getText().trim());
                config.setEntityNIF(taxIdField.getText().trim());
                config.setEntityAddress(addressField.getText().trim());
                config.setEntityPhone(phoneField.getText().trim());
                config.setEntityEmail(emailField.getText().trim());
            }
            case "Contabilidad" -> {
                config.setFiscalYearStartMonth(
                    valueOf(FISCAL_MONTH_LABELS, FISCAL_MONTHS, fiscalYearStartCombo.getValue()));
                config.setBaseCurrency(currencyCombo.getValue());
            }
            case "Inventario" -> config.setInventoryValuationMethod(
                valueOf(VALUATION_LABELS, VALUATION_METHODS, inventoryMethodCombo.getValue()));
            case "Seguridad" -> {
                config.setPasswordMinLength(passwordMinLengthSpinner.getValue());
                config.setPasswordExpirationDays(passwordExpirySpinner.getValue());
                config.setMaxLoginAttempts(maxLoginAttemptsSpinner.getValue());
                config.setSessionTimeoutMinutes(sessionTimeoutSpinner.getValue());
                config.setAuditEnabled(auditEnabledCheck.isSelected());
                config.setAuditRetentionYears(auditRetentionSpinner.getValue());
            }
            case "Copias de Seguridad" -> {
                config.setAutoBackupEnabled(autoBackupCheck.isSelected());
                config.setBackupPath(backupPathField.getText().trim());
                config.setBackupFrequencyDays(backupFrequencySpinner.getValue());
            }
            case "Interfaz" -> {
                config.setLocale(valueOf(LANGUAGE_LABELS, LOCALES, languageCombo.getValue()));
                applyTheme(valueOf(THEME_LABELS, THEME_DARK, themeCombo.getValue()));
                I18nManager.setLocale(Locale.forLanguageTag(config.getLocale().replace('_', '-')));
            }
            default -> {
                // "Base de Datos" edits its own file through the setup wizard.
            }
        }
    }

    private void applyTheme(boolean dark) {
        if (ThemeManager.isDark() == dark) {
            return;
        }
        Scene scene = rootContainer == null ? null : rootContainer.getScene();
        ThemeManager.setDark(dark, scene);
    }

    /** Shows the configured logo, when the file is still there. */
    private void showLogo(String path) {
        logoPreview.setImage(null);
        if (path == null || path.isBlank()) {
            return;
        }
        File file = new File(path);
        if (file.isFile()) {
            logoPreview.setImage(new Image(file.toURI().toString(), true));
        }
    }
    /**
     * Initialize ViewFactory reference (two-phase initialization pattern)
     */
    public void initializeViewFactory(ViewFactory viewFactory) {
        this.viewFactory = viewFactory;
    }

}
