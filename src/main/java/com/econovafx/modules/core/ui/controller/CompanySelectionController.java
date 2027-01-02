package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.service.CompanyService;
import com.econovafx.modules.core.ui.view.ViewFactory;
import com.econovafx.modules.core.security.Permissions;
import io.avaje.inject.Component;
import jakarta.inject.Inject;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Controller for the company selection dialog.
 * Allows users to select which company (tenant) they want to work with.
 */
@Component
public class CompanySelectionController {
    private static final Logger logger = LoggerFactory.getLogger(CompanySelectionController.class);

    @FXML
    private VBox companySelectionRoot;

    @FXML
    private ListView<Company> companyListView;

    @FXML
    private Button selectButton;

    @FXML
    private Button cancelButton;

    @FXML
    private Button newCompanyButton;

    @FXML
    private ProgressBar progressBar;

    @FXML
    private Label errorLabel;

    @FXML
    private Label emptyStateLabel;

    @FXML
    private VBox selectedCompanyInfo;

    @FXML
    private Label selectedCompanyLabel;

    @FXML
    private TextField searchField;

    private CompanyService companyService;
    private ViewFactory viewFactory;
    private Runnable onCompanySelected;
    private Runnable onCancel;
    private Company selectedCompany;
    private ObservableList<Company> companyObservableList;
    private FilteredList<Company> filteredCompanyList;

    public CompanySelectionController() {
        // Default constructor - services will be injected by Avaje Inject
    }

    @Inject
    public void setCompanyService(CompanyService companyService) {
        this.companyService = companyService;
    }

    public void setViewFactory(ViewFactory viewFactory) {
        this.viewFactory = viewFactory;
    }

    @FXML
    public void initialize() {
        logger.info("Initializing company selection controller");
        
        // Initialize UI state
        progressBar.setVisible(false);
        progressBar.setManaged(false);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        emptyStateLabel.setVisible(false);
        emptyStateLabel.setManaged(false);
        selectedCompanyInfo.setVisible(false);
        selectedCompanyInfo.setManaged(false);
        searchField.setVisible(false);
        searchField.setManaged(false);

        boolean canCreate = SecurityUtil.hasPermission(Permissions.COMPANY_CREATE.getCode());
        if (newCompanyButton != null) {
            newCompanyButton.setVisible(canCreate);
            newCompanyButton.setManaged(canCreate);
        }
        
        // Setup search field filtering
        searchField.textProperty().addListener((obs, oldText, newText) -> {
            if (filteredCompanyList != null) {
                filteredCompanyList.setPredicate(company -> {
                    if (newText == null || newText.isEmpty()) {
                        return true;
                    }
                    String lowerCaseFilter = newText.toLowerCase();
                    return company.getName().toLowerCase().contains(lowerCaseFilter)
                            || company.getCode().toLowerCase().contains(lowerCaseFilter)
                            || (company.getNif() != null && company.getNif().toLowerCase().contains(lowerCaseFilter));
                });
            }
        });
        
        // Configure ListView with enriched cells
        companyListView.setCellFactory(param -> new ListCell<Company>() {
            private final HBox hbox = new HBox(8);
            private final Circle avatar = new Circle(14);
            private final StackPane avatarPane = new StackPane();
            private final Text initials = new Text();
            private final VBox textVBox = new VBox(2);
            private final Text nameText = new Text();
            private final Text codeText = new Text();
            
            {
                // All visuals come from style classes (see
                // selection-dialog-styles.css); no inline colours or fonts.
                avatar.getStyleClass().add("company-avatar");
                initials.getStyleClass().add("company-avatar-initials");
                nameText.getStyleClass().add("company-name");
                codeText.getStyleClass().add("company-code");

                textVBox.getChildren().addAll(nameText, codeText);
                avatarPane.getChildren().addAll(avatar, initials);
                hbox.getChildren().addAll(avatarPane, textVBox);
                hbox.getStyleClass().add("company-cell");
                hbox.setMaxWidth(Double.MAX_VALUE);
            }
            
            @Override
            protected void updateItem(Company company, boolean empty) {
                super.updateItem(company, empty);
                if (empty || company == null) {
                    setGraphic(null);
                    setText(null);
                    getStyleClass().remove("previously-selected");
                } else {
                    // Set initials
                    String companyName = company.getName();
                    String initialChars = companyName.length() > 0 ? 
                            companyName.substring(0, Math.min(2, companyName.length())).toUpperCase() : "EC";
                    initials.setText(initialChars);
                    
                    // Set texts
                    nameText.setText(companyName);
                    String codeDisplay = company.getNif() != null && !company.getNif().isEmpty() 
                            ? "NIF: " + company.getNif() 
                            : "Cód: " + company.getCode();
                    codeText.setText(codeDisplay);
                    
                    setGraphic(hbox);
                    setText(null);
                    
                    // Apply selected style via CSS class instead of inline style
                    getStyleClass().remove("previously-selected");
                    if (selectedCompany != null && selectedCompany.getId().equals(company.getId())) {
                        getStyleClass().add("previously-selected");
                    } else {
                        getStyleClass().remove("previously-selected");
                    }
                }
            }
        });
        
        // Handle selection
        companyListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                selectedCompany = newVal;
                String nif = selectedCompany.getNif();
                selectedCompanyLabel.setText(selectedCompany.getName()
                        + (nif != null && !nif.isEmpty() ? " - NIF: " + nif : " - Cód: " + selectedCompany.getCode()));
                selectedCompanyInfo.setVisible(true);
                selectedCompanyInfo.setManaged(true);
                selectButton.setDisable(false);
            } else {
                selectedCompany = null;
                selectedCompanyInfo.setVisible(false);
                selectedCompanyInfo.setManaged(false);
                selectButton.setDisable(true);
            }
        });
        
        // Load companies
        loadCompanies();
    }

    public void setOnCompanySelected(Runnable onCompanySelected) {
        this.onCompanySelected = onCompanySelected;
    }

    public void setOnCancel(Runnable onCancel) {
        this.onCancel = onCancel;
    }

    private void loadCompanies() {
        setLoading(true);
        
        new Thread(() -> {
            try {
                Thread.sleep(300); // Simulate loading
                
                List<Company> companies = companyService.findAllActive();
                
                javafx.application.Platform.runLater(() -> {
                    setLoading(false);
                    
                    if (companies.isEmpty()) {
                        emptyStateLabel.setVisible(true);
                        emptyStateLabel.setManaged(true);
                        selectButton.setDisable(true);
                        searchField.setVisible(false);
                        searchField.setManaged(false);
                        logger.warn("No active companies found");
                    } else {
                        companyObservableList = FXCollections.observableArrayList(companies);
                        filteredCompanyList = new FilteredList<>(companyObservableList, p -> true);
                        companyListView.setItems(filteredCompanyList);
                        
                        // Show search field if more than 5 companies
                        if (companies.size() > 5) {
                            searchField.setVisible(true);
                            searchField.setManaged(true);
                        }
                        
                        logger.info("Loaded {} companies", companies.size());
                        
                        // Auto-select if only one company
                        if (companies.size() == 1) {
                            companyListView.getSelectionModel().select(0);
                        }
                    }
                });
            } catch (Exception e) {
                logger.error("Error loading companies", e);
                javafx.application.Platform.runLater(() -> {
                    setLoading(false);
                    errorLabel.setText("Error al cargar las empresas: " + e.getMessage());
                    errorLabel.setVisible(true);
                    errorLabel.setManaged(true);
                    selectButton.setDisable(true);
                });
            }
        }).start();
    }

    @FXML
    private void handleNewCompany() {
        if (viewFactory == null) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Nueva empresa");
            alert.setHeaderText(null);
            alert.setContentText("La ventana de creación de empresas no está disponible.");
            alert.showAndWait();
            return;
        }

        viewFactory.showCompanyFormDialog(null).ifPresent(company -> {
            logger.info("Empresa creada desde la selección: {} ({})", company.getName(), company.getCode());
            loadCompanies();
        });
    }

    @FXML
    private void handleSelect() {
        if (selectedCompany == null) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Advertencia");
            alert.setHeaderText(null);
            alert.setContentText("Por favor, selecciona una empresa para continuar.");
            alert.showAndWait();
            return;
        }
        
        logger.info("Empresa seleccionada: {} ({})", selectedCompany.getName(), selectedCompany.getCode());
        
        // Set as active tenant
        companyService.selectTenant(selectedCompany);
        
        if (onCompanySelected != null) {
            onCompanySelected.run();
        }
    }

    @FXML
    private void handleCancel() {
        logger.info("Selección de empresa cancelada");
        if (onCancel != null) {
            onCancel.run();
        }
    }

    private void setLoading(boolean loading) {
        progressBar.setVisible(loading);
        progressBar.setManaged(loading);
        companyListView.setDisable(loading);
        selectButton.setDisable(loading || selectedCompany == null);
        cancelButton.setDisable(loading);
        
        if (loading) {
            progressBar.setProgress(-1); // Indeterminate
        }
    }
}
