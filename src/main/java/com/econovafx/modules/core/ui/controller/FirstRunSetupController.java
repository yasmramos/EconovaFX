package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.service.FirstRunService;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;

/**
 * First-run assistant: creates the first company and administrator when the
 * database has no users or no companies. It never relies on demo credentials.
 */
public class FirstRunSetupController {

    private static final Logger logger = LoggerFactory.getLogger(FirstRunSetupController.class);

    @FXML
    private VBox root;

    @FXML
    private Label titleLabel;

    @FXML
    private Label introLabel;

    @FXML
    private VBox companyFields;

    @FXML
    private VBox existingCompanyBox;

    @FXML
    private ComboBox<Company> existingCompanyCombo;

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
    private Label errorLabel;

    @FXML
    private Button saveButton;

    private FirstRunService firstRunService;
    private Stage dialogStage;
    private boolean saved;

    @FXML
    public void initialize() {
        existingCompanyCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Company company) {
                return company == null ? "" : company.getName() + " (" + company.getCode() + ")";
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
        hideError();
    }

    public void setFirstRunService(FirstRunService firstRunService) {
        this.firstRunService = firstRunService;
        loadCompanies();
    }

    public void setDialogStage(Stage dialogStage) {
        this.dialogStage = dialogStage;
    }

    public boolean isSaved() {
        return saved;
    }

    private void loadCompanies() {
        if (firstRunService == null) {
            return;
        }
        List<Company> companies = firstRunService.getCompanies();
        if (companies.isEmpty()) {
            titleLabel.setText("Cree la primera empresa");
            introLabel.setText("No hay empresas ni usuarios registrados. "
                    + "Cree la empresa y el administrador que usará para entrar por primera vez.");
            existingCompanyBox.setVisible(false);
            existingCompanyBox.setManaged(false);
            companyFields.setVisible(true);
            companyFields.setManaged(true);
            saveButton.setText("Crear empresa y administrador");
        } else {
            titleLabel.setText("Cree el administrador");
            introLabel.setText("No hay usuarios registrados. Seleccione la empresa existente "
                    + "y cree su administrador.");
            existingCompanyCombo.setItems(FXCollections.observableArrayList(companies));
            existingCompanyCombo.getSelectionModel().selectFirst();
            existingCompanyBox.setVisible(true);
            existingCompanyBox.setManaged(true);
            companyFields.setVisible(false);
            companyFields.setManaged(false);
            saveButton.setText("Crear administrador");
        }
    }

    @FXML
    private void save() {
        hideError();
        if (firstRunService == null) {
            showError("La configuración inicial no está disponible.");
            return;
        }

        Company company = existingCompanyBox.isVisible()
                ? existingCompanyCombo.getValue()
                : buildCompany();
        if (company == null) {
            showError(existingCompanyBox.isVisible()
                    ? "Seleccione una empresa."
                    : "Complete los datos de la empresa.");
            return;
        }

        String username = trim(usernameField.getText());
        String fullName = trim(fullNameField.getText());
        String email = trim(adminEmailField.getText());
        String password = passwordField.getText() == null ? "" : passwordField.getText();
        String confirm = confirmPasswordField.getText() == null ? "" : confirmPasswordField.getText();

        if (username.isEmpty()) {
            showError("El nombre de usuario es obligatorio.");
            usernameField.requestFocus();
            return;
        }
        if (fullName.isEmpty()) {
            showError("El nombre completo es obligatorio.");
            fullNameField.requestFocus();
            return;
        }
        if (email.isEmpty() || !email.contains("@")) {
            showError("Introduzca un correo electrónico válido.");
            adminEmailField.requestFocus();
            return;
        }
        if (password.length() < 6) {
            showError("La contraseña debe tener al menos 6 caracteres.");
            passwordField.requestFocus();
            return;
        }
        if (!password.equals(confirm)) {
            showError("Las contraseñas no coinciden.");
            confirmPasswordField.requestFocus();
            return;
        }

        try {
            saveButton.setDisable(true);
            User admin = new User(username, email, fullName);
            firstRunService.createInitialSetup(company, admin, password);
            saved = true;
            closeDialog();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        } catch (Exception e) {
            logger.error("Error creating first-run setup", e);
            showError("No se pudo completar la configuración: " + e.getMessage());
        } finally {
            saveButton.setDisable(false);
        }
    }

    private Company buildCompany() {
        String name = trim(companyNameField.getText());
        String code = trim(companyCodeField.getText()).toUpperCase(Locale.ROOT);
        if (name.isEmpty() || code.isEmpty()) {
            return null;
        }
        Company company = new Company();
        company.setName(name);
        company.setCode(code);
        company.setNif(trim(nifField.getText()));
        company.setAddress(trim(addressField.getText()));
        company.setPhone(trim(phoneField.getText()));
        company.setEmail(trim(companyEmailField.getText()));
        company.setStatus("ACTIVE");
        return company;
    }

    @FXML
    private void cancel() {
        saved = false;
        closeDialog();
    }

    private void closeDialog() {
        if (dialogStage != null) {
            dialogStage.close();
        }
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        errorLabel.setText("");
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
