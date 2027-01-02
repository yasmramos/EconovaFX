package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.util.ToastNotifier;
import com.econovafx.modules.core.ui.view.ViewFactory;
import com.econovafx.modules.core.security.Permissions;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * User management page: lists users and opens the create/edit form.
 */
public class UsersController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(UsersController.class);

    private final UserService userService;
    private ViewFactory viewFactory;

    @FXML
    private TableView<User> usersTable;

    @FXML
    private TableColumn<User, String> colUsername;

    @FXML
    private TableColumn<User, String> colFullName;

    @FXML
    private TableColumn<User, String> colEmail;

    @FXML
    private TableColumn<User, String> colRole;

    @FXML
    private TableColumn<User, String> colCompany;

    @FXML
    private TableColumn<User, String> colStatus;

    @FXML
    private Button newButton;

    @FXML
    private Button editButton;

    @FXML
    private Button deleteButton;

    public UsersController(UserService userService) {
        this.userService = userService;
    }

    public void initializeViewFactory(ViewFactory viewFactory) {
        this.viewFactory = viewFactory;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        colUsername.setCellValueFactory(new PropertyValueFactory<>("username"));
        colFullName.setCellValueFactory(new PropertyValueFactory<>("fullName"));
        colEmail.setCellValueFactory(new PropertyValueFactory<>("email"));
        colRole.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getRole() != null ? data.getValue().getRole().name() : ""));
        colCompany.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getCompany() != null ? data.getValue().getCompany().getName() : ""));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));

        newButton.setDisable(!SecurityUtil.hasPermission(Permissions.USER_CREATE.getCode()));
        editButton.setDisable(!SecurityUtil.hasPermission(Permissions.USER_EDIT.getCode()));
        deleteButton.setDisable(!SecurityUtil.hasPermission(Permissions.USER_DELETE.getCode()));

        loadUsers();
    }

    private void loadUsers() {
        usersTable.setItems(FXCollections.observableArrayList(userService.getAllUsers()));
    }

    @FXML
    private void newUser() {
        if (!requireViewFactory()) {
            return;
        }
        Optional<User> result = viewFactory.showUserFormDialog(null);
        result.ifPresent(user -> {
            loadUsers();
            ToastNotifier.showSuccess(getStage(), "Usuario creado: " + user.getUsername());
        });
    }

    @FXML
    private void editUser() {
        User selected = usersTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showWarning("Seleccione un usuario para editar.");
            return;
        }
        if (!requireViewFactory()) {
            return;
        }
        Optional<User> result = viewFactory.showUserFormDialog(selected);
        result.ifPresent(user -> {
            loadUsers();
            ToastNotifier.showSuccess(getStage(), "Usuario actualizado: " + user.getUsername());
        });
    }

    @FXML
    private void deleteUser() {
        User selected = usersTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showWarning("Seleccione un usuario para eliminar.");
            return;
        }

        User current = SecurityUtil.getCurrentUser();
        if (current != null && current.getId().equals(selected.getId())) {
            showWarning("No puede eliminar el usuario con el que está conectado.");
            return;
        }
        if (selected.getRole() == User.UserRole.ADMIN) {
            long adminCount = userService.getAllUsers().stream()
                    .filter(user -> user.getRole() == User.UserRole.ADMIN)
                    .count();
            if (adminCount <= 1) {
                showWarning("No puede eliminar el último administrador.");
                return;
            }
        }

        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Eliminar usuario");
        confirmation.setHeaderText("¿Eliminar el usuario " + selected.getUsername() + "?");
        confirmation.setContentText("Esta acción no se puede deshacer.");
        Optional<ButtonType> answer = confirmation.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }

        try {
            userService.deleteUser(selected.getId(), SecurityUtil.currentUsername());
            loadUsers();
            ToastNotifier.showSuccess(getStage(), "Usuario eliminado: " + selected.getUsername());
        } catch (Exception e) {
            logger.error("Error deleting user {}", selected.getUsername(), e);
            ToastNotifier.showError(getStage(), "No se pudo eliminar el usuario: " + e.getMessage());
        }
    }

    private boolean requireViewFactory() {
        if (viewFactory == null) {
            ToastNotifier.showError(getStage(), "La ventana de usuarios no está disponible.");
            return false;
        }
        return true;
    }

    private void showWarning(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Usuarios");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private Stage getStage() {
        return (Stage) usersTable.getScene().getWindow();
    }
}
