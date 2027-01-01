package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.SystemConfiguration;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.core.service.NotificationService;
import com.econovafx.modules.core.service.SystemConfigService;
import com.econovafx.modules.core.service.backup.BackupSchedulerService;
import com.econovafx.modules.core.ui.util.ModernDialog;
import com.econovafx.modules.core.ui.util.StyleSheets;
import com.econovafx.modules.core.ui.view.ViewFactory;
import io.avaje.inject.Component;
import jakarta.inject.Inject;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import java.io.File;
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
    private Spinner<Integer> stockAlertSpinner;
    private ComboBox<String> themeCombo;
    private ComboBox<String> languageCombo;

    private ResourceBundle resources;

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

        autoBackupCheck = new CheckBox();
        backupPathField = new TextField();

        stockAlertSpinner = new Spinner<>(0, 1000, 10);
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
                panel.getChildren().addAll(
                    createFormLabel("Método de Valoración por Defecto"), inventoryMethodCombo,
                    createFormLabel("Alerta de Stock Mínimo"), stockAlertSpinner
                );
                break;
            case "Seguridad":
                panel.getChildren().addAll(
                    createFormLabel("Política de Contraseñas"), new Label("Complejidad media requerida"),
                    createFormLabel("Tiempo de Sesión"), new Label("30 minutos")
                );
                break;
            case "Copias de Seguridad":
                panel.getChildren().addAll(
                    autoBackupCheck,
                    createFormLabel("Ruta de Copias"), backupPathField,
                    createButton("Seleccionar Carpeta", this::selectBackupPath)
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
        // Load placeholder values (a real build would read them from a settings service)
        companyNameField.setText("EconoNova Demo S.A.");
        taxIdField.setText("B05123456");
        addressField.setText("Calle Principal #123, La Habana");
        phoneField.setText("+53 7 1234567");
        emailField.setText("info@econovafx.cu");
        
        fiscalYearStartCombo.getItems().addAll("1 de Enero", "1 de Abril", "1 de Julio");
        fiscalYearStartCombo.setValue("1 de Enero");
        
        currencyCombo.getItems().addAll("CUP", "USD", "EUR");
        currencyCombo.setValue("CUP");
        
        inventoryMethodCombo.getItems().addAll("PEPS (FIFO)", "Promedio Ponderado", "Identificación Específica");
        inventoryMethodCombo.setValue("Promedio Ponderado");
        
        stockAlertSpinner.getValueFactory().setValue(10);
        
        autoBackupCheck.setSelected(true);
        backupPathField.setText("./backups");
        
        themeCombo.getItems().addAll("Claro", "Oscuro", "Sistema");
        themeCombo.setValue("Sistema");
        
        languageCombo.getItems().addAll("Español", "English");
        languageCombo.setValue("Español");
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
            // The real image would be loaded here
            notificationService.showSuccess(rootContainer, "Logo actualizado correctamente");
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
        // Validation and persistence. A real build would call a SettingsService.
        notificationService.showSuccess(rootContainer, "Configuración de " + category + " guardada exitosamente");
        
        // Simulate a context reload when needed
        if (category.equals("Interfaz")) {
            notificationService.showInfo(rootContainer, "Reinicie la aplicación para aplicar los cambios de tema/idioma");
        }
    }
    
    /**
     * Initialize ViewFactory reference (two-phase initialization pattern)
     */
    public void initializeViewFactory(ViewFactory viewFactory) {
        this.viewFactory = viewFactory;
    }

}
