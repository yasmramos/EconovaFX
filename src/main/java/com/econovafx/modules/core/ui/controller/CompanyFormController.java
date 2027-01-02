package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.service.CompanyService;
import com.econovafx.modules.core.security.Permissions;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Form dialog for creating and editing companies.
 */
public class CompanyFormController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(CompanyFormController.class);

    private final CompanyService companyService;

    @FXML
    private VBox root;

    @FXML
    private Label titleLabel;

    @FXML
    private TextField nameField;

    @FXML
    private TextField codeField;

    @FXML
    private TextField nifField;

    @FXML
    private TextField addressField;

    @FXML
    private TextField phoneField;

    @FXML
    private TextField emailField;

    @FXML
    private ComboBox<String> statusCombo;

    @FXML
    private Label errorLabel;

    private Company editingCompany;
    private Company result;

    public CompanyFormController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        statusCombo.setItems(FXCollections.observableArrayList("ACTIVE", "INACTIVE", "SUSPENDED"));
        statusCombo.setValue("ACTIVE");
        codeField.textProperty().addListener((obs, oldValue, newValue) -> {
            String upper = newValue == null ? "" : newValue.toUpperCase(Locale.ROOT);
            if (!upper.equals(newValue)) {
                codeField.setText(upper);
            }
        });
        hideError();
    }

    public void setEditingCompany(Company company) {
        this.editingCompany = company;
        this.result = null;
        hideError();

        if (company == null) {
            titleLabel.setText("Nueva empresa");
            nameField.clear();
            codeField.clear();
            nifField.clear();
            addressField.clear();
            phoneField.clear();
            emailField.clear();
            codeField.setDisable(false);
            statusCombo.setValue("ACTIVE");
            return;
        }

        titleLabel.setText("Editar empresa");
        nameField.setText(company.getName());
        codeField.setText(company.getCode());
        nifField.setText(company.getNif());
        addressField.setText(company.getAddress());
        phoneField.setText(company.getPhone());
        emailField.setText(company.getEmail());
        codeField.setDisable(true);
        statusCombo.setValue(company.getStatus() != null ? company.getStatus() : "ACTIVE");
    }

    public Company getResult() {
        return result;
    }

    @FXML
    private void save() {
        String required = editingCompany == null
                ? Permissions.COMPANY_CREATE.getCode()
                : Permissions.COMPANY_EDIT.getCode();
        if (!SecurityUtil.hasPermission(required)) {
            showError("Solo un administrador puede guardar empresas.");
            return;
        }

        String name = trim(nameField.getText());
        String code = trim(codeField.getText()).toUpperCase(Locale.ROOT);
        String nif = trim(nifField.getText());
        String address = trim(addressField.getText());
        String phone = trim(phoneField.getText());
        String email = trim(emailField.getText());
        String status = statusCombo.getValue();

        if (name.isEmpty()) {
            showError("El nombre de la empresa es obligatorio.");
            nameField.requestFocus();
            return;
        }
        if (code.isEmpty()) {
            showError("El código de la empresa es obligatorio.");
            codeField.requestFocus();
            return;
        }
        if (!code.matches("[A-Z0-9_-]{2,20}")) {
            showError("El código debe tener entre 2 y 20 caracteres: letras, números, guion o guion bajo.");
            codeField.requestFocus();
            return;
        }
        if (status == null || status.isBlank()) {
            showError("Seleccione un estado para la empresa.");
            return;
        }

        Optional<Company> existing = companyService.findByCode(code);
        if (existing.isPresent()
                && (editingCompany == null || !existing.get().getId().equals(editingCompany.getId()))) {
            showError("Ya existe una empresa con el código " + code + ".");
            codeField.requestFocus();
            return;
        }

        try {
            Company company = editingCompany != null ? editingCompany : new Company();

            company.setName(name);
            company.setCode(code);
            company.setNif(nif);
            company.setAddress(address);
            company.setPhone(phone);
            company.setEmail(email);
            company.setStatus(status);

            result = companyService.save(company);
            logger.info("Company saved from form: {} ({})", result.getName(), result.getCode());
            closeDialog();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        } catch (Exception e) {
            logger.error("Error saving company", e);
            showError("No se pudo guardar la empresa: " + e.getMessage());
        }
    }

    @FXML
    private void cancel() {
        result = null;
        closeDialog();
    }

    private void closeDialog() {
        Stage stage = (Stage) root.getScene().getWindow();
        stage.close();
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
