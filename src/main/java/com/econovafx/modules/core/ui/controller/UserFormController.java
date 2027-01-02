package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.security.PasswordService;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.service.CompanyService;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.security.Permissions;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Form dialog for creating and editing application users.
 */
public class UserFormController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(UserFormController.class);

    private final UserService userService;
    private final CompanyService companyService;
    private final PasswordService passwordService;

    @FXML
    private VBox root;

    @FXML
    private Label titleLabel;

    @FXML
    private TextField usernameField;

    @FXML
    private TextField fullNameField;

    @FXML
    private TextField emailField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private ComboBox<User.UserRole> roleCombo;

    @FXML
    private ComboBox<Company> companyCombo;

    @FXML
    private ComboBox<String> statusCombo;

    @FXML
    private Label errorLabel;

    private User editingUser;
    private User result;

    public UserFormController(UserService userService,
                              CompanyService companyService,
                              PasswordService passwordService) {
        this.userService = userService;
        this.companyService = companyService;
        this.passwordService = passwordService;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        roleCombo.setItems(FXCollections.observableArrayList(User.UserRole.values()));
        statusCombo.setItems(FXCollections.observableArrayList("ACTIVE", "INACTIVE", "SUSPENDED"));
        companyCombo.setItems(FXCollections.observableArrayList(companyService.findAllActive()));
        companyCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Company company) {
                return company == null ? "" : company.getName() + " (" + company.getCode() + ")";
            }

            @Override
            public Company fromString(String value) {
                return null;
            }
        });
        hideError();
    }

    public void setEditingUser(User user) {
        this.editingUser = user;
        this.result = null;
        hideError();

        companyCombo.setItems(FXCollections.observableArrayList(companyService.findAllActive()));

        if (user == null) {
            titleLabel.setText("Nuevo usuario");
            usernameField.clear();
            fullNameField.clear();
            emailField.clear();
            passwordField.clear();
            passwordField.setPromptText("Contraseña (mínimo 6 caracteres)");
            roleCombo.setValue(User.UserRole.USER);
            statusCombo.setValue("ACTIVE");
            companyCombo.setValue(defaultCompany());
            return;
        }

        titleLabel.setText("Editar usuario");
        usernameField.setText(user.getUsername());
        fullNameField.setText(user.getFullName());
        emailField.setText(user.getEmail());
        passwordField.clear();
        passwordField.setPromptText("Dejar en blanco para conservar la contraseña");
        roleCombo.setValue(user.getRole());
        statusCombo.setValue(user.getStatus() != null ? user.getStatus() : "ACTIVE");
        if (user.getCompany() != null) {
            Company userCompany = user.getCompany();
            boolean present = companyCombo.getItems().stream()
                    .anyMatch(company -> company.getId() != null
                            && company.getId().equals(userCompany.getId()));
            if (!present) {
                companyCombo.getItems().add(userCompany);
            }
            companyCombo.setValue(userCompany);
        }
    }

    public User getResult() {
        return result;
    }

    @FXML
    private void save() {
        String required = editingUser == null
                ? Permissions.USER_CREATE.getCode()
                : Permissions.USER_EDIT.getCode();
        if (!SecurityUtil.hasPermission(required)) {
            showError("Solo un administrador puede guardar usuarios.");
            return;
        }

        String username = trim(usernameField.getText());
        String fullName = trim(fullNameField.getText());
        String email = trim(emailField.getText());
        String password = passwordField.getText() == null ? "" : passwordField.getText();
        User.UserRole role = roleCombo.getValue();
        Company company = companyCombo.getValue();
        String status = statusCombo.getValue();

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
            emailField.requestFocus();
            return;
        }
        if (editingUser == null && password.length() < 6) {
            showError("La contraseña debe tener al menos 6 caracteres.");
            passwordField.requestFocus();
            return;
        }
        if (editingUser != null && !password.isEmpty() && password.length() < 6) {
            showError("La nueva contraseña debe tener al menos 6 caracteres.");
            passwordField.requestFocus();
            return;
        }
        if (role == null) {
            showError("Seleccione un rol.");
            return;
        }
        if (company == null) {
            showError("Seleccione una empresa. Cree una empresa antes de crear usuarios.");
            return;
        }
        if (status == null || status.isBlank()) {
            showError("Seleccione un estado.");
            return;
        }

        Optional<User> sameUsername = userService.getUserByUsername(username);
        if (sameUsername.isPresent()
                && (editingUser == null || !sameUsername.get().getId().equals(editingUser.getId()))) {
            showError("Ya existe un usuario con ese nombre de usuario.");
            usernameField.requestFocus();
            return;
        }

        Optional<User> sameEmail = userService.getUserByEmail(email);
        if (sameEmail.isPresent()
                && (editingUser == null || !sameEmail.get().getId().equals(editingUser.getId()))) {
            showError("Ya existe un usuario con ese correo electrónico.");
            emailField.requestFocus();
            return;
        }

        try {
            boolean active = "ACTIVE".equals(status);
            if (editingUser == null) {
                User user = new User(username, email, fullName);
                user.setRole(role);
                user.setCompany(company);
                user.setStatus(status);
                user.setIsActive(active);
                user.getAccessibleCompanies().add(company);
                result = userService.createUser(user, password, SecurityUtil.currentUsername());
            } else {
                editingUser.setUsername(username);
                editingUser.setFullName(fullName);
                editingUser.setEmail(email);
                editingUser.setRole(role);
                editingUser.setCompany(company);
                editingUser.setStatus(status);
                editingUser.setIsActive(active);
                editingUser.getAccessibleCompanies().add(company);
                if (!password.isEmpty()) {
                    editingUser.setPassword(passwordService.hashPassword(password));
                }
                result = userService.updateUser(editingUser, SecurityUtil.currentUsername());
            }
            logger.info("User saved from form: {}", result.getUsername());
            closeDialog();
        } catch (IllegalArgumentException e) {
            showError(e.getMessage());
        } catch (Exception e) {
            logger.error("Error saving user", e);
            showError("No se pudo guardar el usuario: " + e.getMessage());
        }
    }

    @FXML
    private void cancel() {
        result = null;
        closeDialog();
    }

    private Company defaultCompany() {
        User current = SecurityUtil.getCurrentUser();
        if (current != null && current.getCompany() != null) {
            Company currentCompany = current.getCompany();
            boolean present = companyCombo.getItems().stream()
                    .anyMatch(company -> company.getId() != null
                            && company.getId().equals(currentCompany.getId()));
            if (!present) {
                companyCombo.getItems().add(currentCompany);
            }
            return currentCompany;
        }
        return companyCombo.getItems().isEmpty() ? null : companyCombo.getItems().get(0);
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
