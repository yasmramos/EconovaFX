package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.config.DatabaseConfig;
import com.econovafx.modules.core.config.TenantContext;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.service.CompanyService;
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
 * Company management page: lists companies and opens the create/edit form.
 */
public class CompaniesController implements Initializable {

    private static final Logger logger = LoggerFactory.getLogger(CompaniesController.class);

    private final CompanyService companyService;
    private ViewFactory viewFactory;

    @FXML
    private TableView<Company> companiesTable;

    @FXML
    private TableColumn<Company, String> colCode;

    @FXML
    private TableColumn<Company, String> colName;

    @FXML
    private TableColumn<Company, String> colNif;

    @FXML
    private TableColumn<Company, String> colStatus;

    @FXML
    private TableColumn<Company, String> colDatabaseUrl;

    @FXML
    private Button newButton;

    @FXML
    private Button editButton;

    @FXML
    private Button deleteButton;

    public CompaniesController(CompanyService companyService) {
        this.companyService = companyService;
    }

    public void initializeViewFactory(ViewFactory viewFactory) {
        this.viewFactory = viewFactory;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        colCode.setCellValueFactory(new PropertyValueFactory<>("code"));
        colName.setCellValueFactory(new PropertyValueFactory<>("name"));
        colNif.setCellValueFactory(new PropertyValueFactory<>("nif"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));
        colDatabaseUrl.setCellValueFactory(data -> new SimpleStringProperty(
                DatabaseConfig.effectiveTenantUrl(data.getValue().getDatabaseUrl(),
                        data.getValue().getCode())));

        newButton.setDisable(!SecurityUtil.hasPermission(Permissions.COMPANY_CREATE.getCode()));
        editButton.setDisable(!SecurityUtil.hasPermission(Permissions.COMPANY_EDIT.getCode()));
        deleteButton.setDisable(!SecurityUtil.hasPermission(Permissions.COMPANY_DELETE.getCode()));

        loadCompanies();
    }

    private void loadCompanies() {
        companiesTable.setItems(FXCollections.observableArrayList(companyService.findAll()));
    }

    @FXML
    private void newCompany() {
        if (!requireViewFactory()) {
            return;
        }
        Optional<Company> result = viewFactory.showCompanyFormDialog(null);
        result.ifPresent(company -> {
            loadCompanies();
            ToastNotifier.showSuccess(getStage(), "Empresa creada: " + company.getName());
        });
    }

    @FXML
    private void editCompany() {
        Company selected = companiesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showWarning("Seleccione una empresa para editar.");
            return;
        }
        if (!requireViewFactory()) {
            return;
        }
        Optional<Company> result = viewFactory.showCompanyFormDialog(selected);
        result.ifPresent(company -> {
            loadCompanies();
            ToastNotifier.showSuccess(getStage(), "Empresa actualizada: " + company.getName());
        });
    }

    @FXML
    private void deleteCompany() {
        Company selected = companiesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showWarning("Seleccione una empresa para eliminar.");
            return;
        }

        Company currentTenant = TenantContext.getCurrentTenant();
        if (currentTenant != null && currentTenant.getId().equals(selected.getId())) {
            showWarning("No puede eliminar la empresa con la que está trabajando.");
            return;
        }

        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Eliminar empresa");
        confirmation.setHeaderText("¿Eliminar la empresa " + selected.getName() + "?");
        confirmation.setContentText("Esta acción no se puede deshacer.");
        Optional<ButtonType> answer = confirmation.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }

        try {
            companyService.delete(selected.getId());
            loadCompanies();
            ToastNotifier.showSuccess(getStage(), "Empresa eliminada: " + selected.getName());
        } catch (Exception e) {
            logger.error("Error deleting company {}", selected.getCode(), e);
            ToastNotifier.showError(getStage(), "No se pudo eliminar la empresa: " + e.getMessage());
        }
    }

    private boolean requireViewFactory() {
        if (viewFactory == null) {
            ToastNotifier.showError(getStage(), "La ventana de empresas no está disponible.");
            return false;
        }
        return true;
    }

    private void showWarning(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Empresas");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private Stage getStage() {
        return (Stage) companiesTable.getScene().getWindow();
    }
}
