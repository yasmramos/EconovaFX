package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.util.ModernDialog;
import com.econovafx.modules.core.ui.util.ToastNotifier;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.Objects;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Profile Controller - shows the signed-in user's account data and lets them
 * update their name/email or change their password.
 */
public class ProfileController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(ProfileController.class);
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final Runnable NO_OP = () -> { };

    private final UserService userService;
    private Runnable profileUpdatedHandler = NO_OP;

    @FXML
    private VBox contentArea;

    @FXML
    private Label lblUserName;

    @FXML
    private Label lblUserEmail;

    @FXML
    private Label lblUserRole;

    @FXML
    private Label lblFullName;

    @FXML
    private Label lblEmail;

    @FXML
    private Label lblRole;

    @FXML
    private Label lblCompany;

    @FXML
    private Label lblStatus;

    @FXML
    private Label lblLastLogin;

    @FXML
    private Button btnEditProfile;

    @FXML
    private Button btnChangePassword;

    public ProfileController(UserService userService) {
        this.userService = userService;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        logger.info("ProfileController initialized");
        refreshProfile();
    }

    /**
     * Lets the shell refresh the header after the user edits their name.
     */
    public void setProfileUpdatedHandler(Runnable handler) {
        this.profileUpdatedHandler = handler != null ? handler : NO_OP;
    }

    /**
     * Reloads the signed-in user from the database and repaints the labels.
     */
    public void refreshProfile() {
        ProfileSummary summary = currentSummary();
        lblUserName.setText(summary.username());
        lblUserEmail.setText(summary.email());
        lblUserRole.setText(summary.role());
        lblFullName.setText(summary.fullName());
        lblEmail.setText(summary.email());
        lblRole.setText(summary.role());
        lblCompany.setText(summary.company());
        lblStatus.setText(summary.status());
        lblLastLogin.setText(summary.lastLogin());
    }

    private ProfileSummary currentSummary() {
        return ProfileSummary.from(reloadCurrentUser());
    }

    /**
     * Reads the signed-in user back from the database so the page never shows a
     * snapshot taken at login time.
     */
    private User reloadCurrentUser() {
        User session = SecurityUtil.getCurrentUser();
        if (session == null) {
            return null;
        }
        return session.getId() == null
                ? session
                : userService.getUserById(session.getId()).orElse(session);
    }

    @FXML
    private void handleEditProfile() {
        User current = reloadCurrentUser();
        Stage owner = getStage();
        if (current == null || current.getId() == null || owner == null) {
            ToastNotifier.showError(owner, "No hay un usuario autenticado.");
            return;
        }

        TextField fullNameField = new TextField(current.getFullName());
        TextField emailField = new TextField(current.getEmail());
        Label errorLabel = errorLabel();

        HBox actions = actionRow();
        Button cancel = secondaryButton("Cancelar");
        Button save = primaryButton("Guardar");
        actions.getChildren().addAll(cancel, save);

        VBox form = dialogForm(
                fieldLabel("Nombre completo"), fullNameField,
                fieldLabel("Correo electrónico"), emailField,
                errorLabel, actions);
        form.setPrefWidth(440);

        ModernDialog.DialogHandle handle = ModernDialog.showModal(owner, form, "Editar perfil");
        cancel.setOnAction(event -> handle.close());
        save.setOnAction(event -> {
            String fullName = trim(fullNameField.getText());
            String email = trim(emailField.getText());

            if (fullName.isEmpty()) {
                showError(errorLabel, "El nombre completo es obligatorio.");
                fullNameField.requestFocus();
                return;
            }
            if (email.isEmpty() || !email.contains("@")) {
                showError(errorLabel, "Introduzca un correo electrónico válido.");
                emailField.requestFocus();
                return;
            }
            Optional<User> sameEmail = userService.getUserByEmail(email);
            if (sameEmail.isPresent()
                    && !Objects.equals(sameEmail.get().getId(), current.getId())) {
                showError(errorLabel, "Ya existe un usuario con ese correo electrónico.");
                emailField.requestFocus();
                return;
            }

            try {
                User fresh = userService.getUserById(current.getId()).orElse(current);
                fresh.setFullName(fullName);
                fresh.setEmail(email);
                User saved = userService.updateUser(fresh, SecurityUtil.currentUsername());
                SecurityUtil.setCurrentUser(saved);
                refreshProfile();
                profileUpdatedHandler.run();
                handle.close();
                ToastNotifier.showSuccess(owner, "Perfil actualizado.");
            } catch (IllegalArgumentException e) {
                logger.warn("Profile update rejected for {}: {}", current.getUsername(), e.getMessage());
                showError(errorLabel, "No se pudo actualizar el perfil. Verifique los datos introducidos.");
            } catch (Exception e) {
                logger.error("Error updating profile for {}", current.getUsername(), e);
                showError(errorLabel, "No se pudo actualizar el perfil.");
            }
        });
    }

    @FXML
    private void handleChangePassword() {
        User current = reloadCurrentUser();
        Stage owner = getStage();
        if (current == null || current.getId() == null || owner == null) {
            ToastNotifier.showError(owner, "No hay un usuario autenticado.");
            return;
        }

        PasswordField currentPasswordField = new PasswordField();
        PasswordField newPasswordField = new PasswordField();
        PasswordField confirmPasswordField = new PasswordField();
        Label errorLabel = errorLabel();

        HBox actions = actionRow();
        Button cancel = secondaryButton("Cancelar");
        Button save = primaryButton("Cambiar contraseña");
        actions.getChildren().addAll(cancel, save);

        VBox form = dialogForm(
                fieldLabel("Contraseña actual"), currentPasswordField,
                fieldLabel("Nueva contraseña"), newPasswordField,
                fieldLabel("Confirmar nueva contraseña"), confirmPasswordField,
                errorLabel, actions);
        form.setPrefWidth(440);

        ModernDialog.DialogHandle handle = ModernDialog.showModal(owner, form, "Cambiar contraseña");
        cancel.setOnAction(event -> handle.close());
        save.setOnAction(event -> {
            String currentPassword = currentPasswordField.getText();
            String newPassword = newPasswordField.getText();
            String confirmation = confirmPasswordField.getText();

            if (currentPassword == null || currentPassword.isEmpty()) {
                showError(errorLabel, "Introduzca su contraseña actual.");
                currentPasswordField.requestFocus();
                return;
            }
            if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH) {
                showError(errorLabel, "La nueva contraseña debe tener al menos "
                        + MIN_PASSWORD_LENGTH + " caracteres.");
                newPasswordField.requestFocus();
                return;
            }
            if (!newPassword.equals(confirmation)) {
                showError(errorLabel, "La confirmación no coincide con la nueva contraseña.");
                confirmPasswordField.requestFocus();
                return;
            }

            try {
                userService.changePassword(current.getId(), currentPassword, newPassword,
                        SecurityUtil.currentUsername());
                handle.close();
                ToastNotifier.showSuccess(owner, "Contraseña actualizada.");
            } catch (IllegalArgumentException e) {
                logger.warn("Password change rejected for {}: {}", current.getUsername(), e.getMessage());
                showError(errorLabel, "No se pudo cambiar la contraseña. Verifique la contraseña actual.");
            } catch (Exception e) {
                logger.error("Error changing password for {}", current.getUsername(), e);
                showError(errorLabel, "No se pudo cambiar la contraseña.");
            }
        });
    }

    private VBox dialogForm(Node... children) {
        VBox form = new VBox(8, children);
        form.getStyleClass().addAll("card", "p-5");
        return form;
    }

    private HBox actionRow() {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_RIGHT);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        row.getChildren().add(spacer);
        return row;
    }

    private Label fieldLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("form-label");
        return label;
    }

    private Label errorLabel() {
        Label label = new Label();
        label.getStyleClass().add("text-danger");
        label.setWrapText(true);
        label.setVisible(false);
        label.setManaged(false);
        return label;
    }

    private Button primaryButton(String text) {
        Button button = new Button(text);
        button.getStyleClass().addAll("btn", "btn-primary");
        return button;
    }

    private Button secondaryButton(String text) {
        Button button = new Button(text);
        button.getStyleClass().addAll("btn", "btn-secondary");
        return button;
    }

    private void showError(Label label, String message) {
        label.setText(message);
        label.setVisible(true);
        label.setManaged(true);
    }

    private Stage getStage() {
        return contentArea != null && contentArea.getScene() != null
                ? (Stage) contentArea.getScene().getWindow()
                : null;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
