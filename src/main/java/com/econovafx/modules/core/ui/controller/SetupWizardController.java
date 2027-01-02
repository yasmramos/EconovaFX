package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.config.ConfigFileUtil;
import com.econovafx.modules.core.config.DatabaseChoice;
import com.econovafx.modules.core.config.DatabaseSetupSupport;
import com.econovafx.modules.core.config.DatabaseTypes;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.service.FirstRunService;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The configuration assistant, as the first screen of the main window.
 *
 * <p>It replaces the two modal dialogs the application used to open before the
 * shell existed: the database assistant and the first-run company/administrator
 * assistant are now steps of one wizard that owns the window from the start, so the
 * window the user configures is the window the application runs in.
 *
 * <p>The order is not cosmetic. Step 1 writes the external configuration and only
 * then runs {@code databaseBootstrap}, because {@code AppConfig} reads its values in
 * a static initialiser: the database has to be decided before anything creates the
 * injection context.
 */
public class SetupWizardController {

    private static final Logger logger = LoggerFactory.getLogger(SetupWizardController.class);

    /** The steps, in the order they are walked. */
    public enum Step {
        DATABASE, COMPANY, ADMIN, SUMMARY
    }

    @FXML
    private HBox root;

    @FXML
    private HBox stepDatabaseRow;
    @FXML
    private HBox stepCompanyRow;
    @FXML
    private HBox stepAdminRow;
    @FXML
    private HBox stepSummaryRow;
    @FXML
    private Label stepDatabaseHint;
    @FXML
    private Label stepCompanyHint;
    @FXML
    private Label stepAdminHint;

    @FXML
    private Label stepTitle;
    @FXML
    private Label stepSubtitle;

    @FXML
    private VBox databasePane;
    @FXML
    private VBox companyPane;
    @FXML
    private VBox adminPane;
    @FXML
    private VBox summaryPane;

    @FXML
    private ComboBox<String> dbTypeCombo;
    @FXML
    private VBox h2Box;
    @FXML
    private Label h2UrlLabel;
    @FXML
    private VBox postgresBox;
    @FXML
    private TextField pgHostField;
    @FXML
    private TextField pgPortField;
    @FXML
    private TextField pgDatabaseField;
    @FXML
    private TextField pgUserField;
    @FXML
    private PasswordField pgPasswordField;
    @FXML
    private ComboBox<String> pgSslModeCombo;
    @FXML
    private Button testConnectionButton;
    @FXML
    private Label dbStatusLabel;

    @FXML
    private VBox existingCompanyBox;
    @FXML
    private ComboBox<Company> existingCompanyCombo;
    @FXML
    private VBox companyFields;
    @FXML
    private TextField companyNameField;
    @FXML
    private TextField companyCodeField;
    @FXML
    private TextField nifField;
    @FXML
    private TextField addressField;
    @FXML
    private TextField phoneField;
    @FXML
    private TextField companyEmailField;

    @FXML
    private TextField usernameField;
    @FXML
    private TextField fullNameField;
    @FXML
    private TextField adminEmailField;
    @FXML
    private PasswordField passwordField;
    @FXML
    private PasswordField confirmPasswordField;

    @FXML
    private Label summaryDatabase;
    @FXML
    private Label summaryCompany;
    @FXML
    private Label summaryAdmin;

    @FXML
    private Label errorLabel;
    @FXML
    private Label statusLabel;
    @FXML
    private Button backButton;
    @FXML
    private Button nextButton;

    private Step current = Step.DATABASE;
    private Step firstStep = Step.DATABASE;
    private boolean databaseConfigured;
    private String configuredLocation = "";

    private Company company;
    private User admin;
    private String adminPassword = "";

    private Runnable databaseBootstrap;
    private Supplier<FirstRunService> firstRunService;
    private Consumer<User> onFinished;

    @FXML
    public void initialize() {
        dbTypeCombo.setItems(FXCollections.observableArrayList(DatabaseTypes.H2,
                DatabaseTypes.POSTGRES_LABEL));
        dbTypeCombo.setValue(DatabaseTypes.H2);
        dbTypeCombo.valueProperty().addListener((obs, old, value) -> updateDatabaseType());

        pgSslModeCombo.setItems(FXCollections.observableArrayList(DatabaseChoice.SSL_MODES));
        pgSslModeCombo.setValue(DatabaseChoice.DEFAULT_SSL_MODE);

        h2UrlLabel.setText(DatabaseChoice.h2().url());
        pgHostField.setText(DatabaseChoice.DEFAULT_HOST);
        pgPortField.setText(DatabaseChoice.DEFAULT_PORT);
        pgDatabaseField.setText(DatabaseChoice.DEFAULT_DATABASE);
        pgUserField.setText(DatabaseChoice.DEFAULT_POSTGRES_USER);
        pgPasswordField.setPromptText("Contraseña del servidor");

        existingCompanyCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Company value) {
                return value == null ? "" : value.getName() + " (" + value.getCode() + ")";
            }

            @Override
            public Company fromString(String value) {
                return null;
            }
        });
        companyCodeField.textProperty().addListener((obs, oldValue, newValue) -> {
            String upper = newValue == null ? "" : newValue.toUpperCase(Locale.ROOT);
            if (!upper.equals(newValue)) {
                companyCodeField.setText(upper);
            }
        });

        updateDatabaseType();
        hideError();
        showStep(Step.DATABASE);
    }

    /**
     * The database step's work, supplied by the window owner: it creates the
     * database and the injection context once the configuration is written.
     *
     * @param databaseBootstrap the bootstrap
     */
    public void setDatabaseBootstrap(Runnable databaseBootstrap) {
        this.databaseBootstrap = databaseBootstrap;
    }

    /**
     * @param firstRunService supplier of the service that creates the company and
     *                        administrator; it returns {@code null} until the
     *                        context exists
     */
    public void setFirstRunService(Supplier<FirstRunService> firstRunService) {
        this.firstRunService = firstRunService;
        loadCompanies();
    }

    /**
     * @param onFinished called with the created administrator when the wizard is done
     */
    public void setOnFinished(Consumer<User> onFinished) {
        this.onFinished = onFinished;
    }

    /**
     * Starts at a later step, for an installation whose database is already
     * configured: the window goes straight to the company/administrator steps.
     *
     * @param step     the first step to show
     * @param type     the configured database type, for the rail and the summary
     * @param location the configured database location, without the password
     */
    public void startFrom(Step step, String type, String location) {
        Step start = step == null ? Step.DATABASE : step;
        databaseConfigured = start != Step.DATABASE;
        firstStep = start;
        configuredLocation = location == null ? "" : location;
        if (databaseConfigured) {
            stepDatabaseHint.setText((type == null ? "" : type + " · ") + configuredLocation);
            dbStatusLabel.setText("En uso: " + configuredLocation);
            testConnectionButton.setDisable(true);
            dbTypeCombo.setDisable(true);
        }
        showStep(start);
    }

    /** Navigation. */

    @FXML
    private void next() {
        hideError();
        switch (current) {
            case DATABASE -> applyDatabase();
            case COMPANY -> {
                if (captureCompany()) {
                    showStep(Step.ADMIN);
                }
            }
            case ADMIN -> {
                if (captureAdmin()) {
                    showStep(Step.SUMMARY);
                }
            }
            case SUMMARY -> finish();
        }
    }

    @FXML
    private void back() {
        hideError();
        switch (current) {
            case COMPANY -> showStep(Step.DATABASE);
            case ADMIN -> showStep(Step.COMPANY);
            case SUMMARY -> showStep(Step.ADMIN);
            default -> {
                // Nothing before the first step.
            }
        }
    }

    @FXML
    private void testConnection() {
        hideError();
        DatabaseChoice choice;
        try {
            choice = currentChoice().validated();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
            return;
        }
        testConnectionButton.setDisable(true);
        dbStatusLabel.setText("Probando la conexión...");
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                DatabaseSetupSupport.testConnection(choice);
                return null;
            }
        };
        task.setOnSucceeded(e -> {
            testConnectionButton.setDisable(databaseConfigured);
            dbStatusLabel.setText("Conexión correcta con " + choice.description());
        });
        task.setOnFailed(e -> {
            testConnectionButton.setDisable(false);
            dbStatusLabel.setText("Sin conexión");
            showError("No se pudo conectar: " + message(task.getException()));
        });
        runInBackground(task, "setup-wizard-test");
    }

    /**
     * Step 1: prove the connection, persist the configuration and create the
     * database before the injection context exists.
     */
    private void applyDatabase() {
        if (databaseConfigured) {
            showStep(Step.COMPANY);
            return;
        }
        DatabaseChoice choice;
        try {
            choice = currentChoice().validated();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
            return;
        }

        setBusy(true, "Preparando la base de datos...");
        dbStatusLabel.setText("Preparando " + choice.description());
        Task<Path> task = new Task<>() {
            @Override
            protected Path call() throws Exception {
                updateMessage("Probando la conexión...");
                DatabaseSetupSupport.testConnection(choice);
                updateMessage("Guardando la configuración...");
                Path file = ConfigFileUtil.saveProperties(choice.properties());
                // Before AppConfig reads it: its values are fixed at class-load time.
                DatabaseSetupSupport.activate(file);
                updateMessage("Creando la base de datos...");
                if (databaseBootstrap != null) {
                    databaseBootstrap.run();
                }
                return file;
            }
        };
        statusLabel.textProperty().bind(task.messageProperty());
        task.setOnSucceeded(e -> {
            statusLabel.textProperty().unbind();
            setBusy(false, "Base de datos lista");
            databaseConfigured = true;
            configuredLocation = choice.description();
            stepDatabaseHint.setText(DatabaseTypes.normalize(choice.type()) + " · " + configuredLocation);
            dbStatusLabel.setText("En uso: " + configuredLocation);
            testConnectionButton.setDisable(true);
            dbTypeCombo.setDisable(true);
            loadCompanies();
            showStep(Step.COMPANY);
        });
        task.setOnFailed(e -> {
            statusLabel.textProperty().unbind();
            setBusy(false, "");
            dbStatusLabel.setText("Sin conexión");
            showError("No se pudo preparar la base de datos: " + message(task.getException()));
        });
        runInBackground(task, "setup-wizard-database");
    }

    /** Step 2: the existing company, or a new one. */
    private boolean captureCompany() {
        if (existingCompanyBox.isVisible()) {
            Company selected = existingCompanyCombo.getValue();
            if (selected == null) {
                showError("Seleccione una empresa.");
                return false;
            }
            company = selected;
            return true;
        }
        String name = trim(companyNameField.getText());
        String code = trim(companyCodeField.getText()).toUpperCase(Locale.ROOT);
        if (name.isEmpty()) {
            showError("El nombre de la empresa es obligatorio.");
            companyNameField.requestFocus();
            return false;
        }
        if (!code.matches("[A-Z0-9_-]{2,20}")) {
            showError("El código debe tener entre 2 y 20 caracteres: letras, números, guion o guion bajo.");
            companyCodeField.requestFocus();
            return false;
        }
        Company created = new Company();
        created.setName(name);
        created.setCode(code);
        created.setNif(trim(nifField.getText()));
        created.setAddress(trim(addressField.getText()));
        created.setPhone(trim(phoneField.getText()));
        created.setEmail(trim(companyEmailField.getText()));
        created.setStatus("ACTIVE");
        company = created;
        return true;
    }

    /** Step 3: the administrator of that company. */
    private boolean captureAdmin() {
        String username = trim(usernameField.getText());
        String fullName = trim(fullNameField.getText());
        String email = trim(adminEmailField.getText());
        String password = passwordField.getText() == null ? "" : passwordField.getText();
        String confirm = confirmPasswordField.getText() == null ? "" : confirmPasswordField.getText();

        if (username.isEmpty()) {
            showError("El nombre de usuario es obligatorio.");
            usernameField.requestFocus();
            return false;
        }
        if (fullName.isEmpty()) {
            showError("El nombre completo es obligatorio.");
            fullNameField.requestFocus();
            return false;
        }
        if (!email.contains("@")) {
            showError("Introduzca un correo electrónico válido.");
            adminEmailField.requestFocus();
            return false;
        }
        if (password.length() < 6) {
            showError("La contraseña debe tener al menos 6 caracteres.");
            passwordField.requestFocus();
            return false;
        }
        if (!password.equals(confirm)) {
            showError("Las contraseñas no coinciden.");
            confirmPasswordField.requestFocus();
            return false;
        }
        admin = new User(username, email, fullName);
        adminPassword = password;
        return true;
    }

    /** Step 4: create the company, its reference data and the administrator. */
    private void finish() {
        if (company == null || admin == null) {
            showError("Faltan datos de la configuración.");
            return;
        }
        FirstRunService service = firstRunService == null ? null : firstRunService.get();
        if (service == null) {
            showError("La configuración inicial no está disponible.");
            return;
        }
        setBusy(true, "Creando la empresa y el administrador...");
        try {
            User created = service.createInitialSetup(company, admin, adminPassword);
            statusLabel.setText("Configuración completada");
            if (onFinished != null) {
                onFinished.accept(created);
            }
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        } catch (RuntimeException e) {
            logger.error("Could not complete the initial setup", e);
            showError("No se pudo completar la configuración: " + e.getMessage());
        } finally {
            setBusy(false, statusLabel.getText());
        }
    }

    /** Screen state. */

    private void showStep(Step step) {
        current = step;
        setActive(databasePane, step == Step.DATABASE);
        setActive(companyPane, step == Step.COMPANY);
        setActive(adminPane, step == Step.ADMIN);
        setActive(summaryPane, step == Step.SUMMARY);

        switch (step) {
            case DATABASE -> {
                stepTitle.setText("Base de datos");
                stepSubtitle.setText(databaseConfigured
                        ? "Esta instalación ya está conectada. Puede probar la conexión o continuar."
                        : "Elija dónde guardar los datos. H2 es un fichero local, sin servidor; "
                                + "PostgreSQL es la opción para varios puestos.");
            }
            case COMPANY -> {
                stepTitle.setText("Empresa");
                stepSubtitle.setText(existingCompanyBox.isVisible()
                        ? "Seleccione la empresa a la que pertenecerá el administrador."
                        : "Datos de la empresa con la que va a trabajar.");
            }
            case ADMIN -> {
                stepTitle.setText("Administrador");
                stepSubtitle.setText("La cuenta con la que entrará por primera vez. "
                        + "Después podrá crear el resto desde Usuarios.");
            }
            case SUMMARY -> {
                stepTitle.setText("Resumen");
                stepSubtitle.setText("Revise los datos. Al finalizar se crean la empresa, sus datos "
                        + "de referencia y el administrador.");
                updateSummary();
            }
        }

        updateRail(step);
        backButton.setDisable(step == firstStep);
        nextButton.setText(step == Step.SUMMARY ? "Finalizar" : "Siguiente");
    }

    private void updateRail(Step step) {
        List<Step> order = List.of(Step.DATABASE, Step.COMPANY, Step.ADMIN, Step.SUMMARY);
        List<HBox> rows = List.of(stepDatabaseRow, stepCompanyRow, stepAdminRow, stepSummaryRow);
        int currentIndex = order.indexOf(step);
        for (int i = 0; i < rows.size(); i++) {
            HBox row = rows.get(i);
            row.getStyleClass().removeAll("setup-step-active", "setup-step-done");
            if (i == currentIndex) {
                row.getStyleClass().add("setup-step-active");
            } else if (i < currentIndex) {
                row.getStyleClass().add("setup-step-done");
            }
        }
        stepCompanyHint.setText(company == null
                ? "Empresa y datos fiscales"
                : company.getName() + " (" + company.getCode() + ")");
        stepAdminHint.setText(admin == null ? "Usuario inicial" : admin.getUsername());
    }

    private void updateSummary() {
        summaryDatabase.setText(configuredLocation.isEmpty() ? "Sin configurar" : configuredLocation);
        summaryCompany.setText(company == null
                ? "Sin datos"
                : company.getName() + " (" + company.getCode() + ")");
        summaryAdmin.setText(admin == null
                ? "Sin datos"
                : admin.getFullName() + " · " + admin.getUsername() + " · " + admin.getEmail());
    }

    private void updateDatabaseType() {
        boolean postgres = DatabaseTypes.isPostgres(dbTypeCombo.getValue());
        setActive(h2Box, !postgres);
        setActive(postgresBox, postgres);
        if (!databaseConfigured) {
            dbStatusLabel.setText(postgres
                    ? "Se comprobará la conexión antes de guardar."
                    : "Se creará un fichero local en la carpeta de la aplicación.");
        }
    }

    private void loadCompanies() {
        FirstRunService service = firstRunService == null ? null : firstRunService.get();
        if (service == null) {
            return;
        }
        List<Company> companies = service.getCompanies();
        boolean hasCompanies = !companies.isEmpty();
        existingCompanyCombo.setItems(FXCollections.observableArrayList(companies));
        if (hasCompanies) {
            existingCompanyCombo.getSelectionModel().selectFirst();
        }
        setActive(existingCompanyBox, hasCompanies);
        setActive(companyFields, !hasCompanies);
    }

    private DatabaseChoice currentChoice() {
        if (DatabaseTypes.isPostgres(dbTypeCombo.getValue())) {
            return DatabaseChoice.postgres(pgHostField.getText(), pgPortField.getText(),
                    pgDatabaseField.getText(), pgUserField.getText(),
                    pgPasswordField.getText(), pgSslModeCombo.getValue());
        }
        return DatabaseChoice.h2();
    }

    private void setBusy(boolean busy, String status) {
        nextButton.setDisable(busy);
        backButton.setDisable(busy || current == firstStep);
        dbTypeCombo.setDisable(busy || databaseConfigured);
        if (status != null) {
            statusLabel.setText(status);
        }
    }

    private static void setActive(Node node, boolean active) {
        node.setVisible(active);
        node.setManaged(active);
    }

    private static void runInBackground(Task<?> task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    private static String message(Throwable error) {
        if (error == null) {
            return "error desconocido";
        }
        String text = error.getMessage();
        return text == null || text.isBlank() ? error.getClass().getSimpleName() : text;
    }

    private void showError(String message) {
        errorLabel.setText(message);
        setActive(errorLabel, true);
    }

    private void hideError() {
        errorLabel.setText("");
        setActive(errorLabel, false);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
