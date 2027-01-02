package com.econovafx.modules.core.ui.controller;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Guards the FXML wiring of the company and user management screens.
 *
 * <p>The fields and handlers are matched by name at load time, so a rename in
 * the controller or the FXML fails only when the dialog is opened. This test
 * checks the contract without starting the JavaFX toolkit.
 */
@ExtendWith(TestDatabaseExtension.class)
class ManagementUiFxmlTest {

    private static final Path FXML_ROOT = Path.of("src", "main", "resources", "fxml");

    @Test
    void companiesPageAndFormExposeTheExpectedControls() throws IOException {
        assertContains("companies.fxml",
                "fx:controller=\"com.econovafx.modules.core.ui.controller.CompaniesController\"",
                "fx:id=\"companiesTable\"",
                "fx:id=\"newButton\"", "onAction=\"#newCompany\"",
                "fx:id=\"editButton\"", "onAction=\"#editCompany\"",
                "fx:id=\"deleteButton\"", "onAction=\"#deleteCompany\"",
                "styleClass=\"page-header\"", "styleClass=\"page-title\"");

        assertContains("company-form.fxml",
                "fx:controller=\"com.econovafx.modules.core.ui.controller.CompanyFormController\"",
                "fx:id=\"nameField\"", "fx:id=\"codeField\"", "fx:id=\"nifField\"",
                "fx:id=\"addressField\"", "fx:id=\"phoneField\"", "fx:id=\"emailField\"",
                "fx:id=\"statusCombo\"", "fx:id=\"errorLabel\"",
                "onAction=\"#save\"", "onAction=\"#cancel\"");
    }

    @Test
    void usersPageAndFormExposeTheExpectedControls() throws IOException {
        assertContains("users.fxml",
                "fx:controller=\"com.econovafx.modules.core.ui.controller.UsersController\"",
                "fx:id=\"usersTable\"",
                "fx:id=\"newButton\"", "onAction=\"#newUser\"",
                "fx:id=\"editButton\"", "onAction=\"#editUser\"",
                "fx:id=\"deleteButton\"", "onAction=\"#deleteUser\"",
                "styleClass=\"page-header\"", "styleClass=\"page-title\"");

        assertContains("user-form.fxml",
                "fx:controller=\"com.econovafx.modules.core.ui.controller.UserFormController\"",
                "fx:id=\"usernameField\"", "fx:id=\"fullNameField\"", "fx:id=\"emailField\"",
                "fx:id=\"passwordField\"", "fx:id=\"roleCombo\"", "fx:id=\"companyCombo\"",
                "fx:id=\"statusCombo\"", "fx:id=\"errorLabel\"",
                "onAction=\"#save\"", "onAction=\"#cancel\"");
    }

    @Test
    void setupWizardExposesTheDatabaseCompanyAndAdministratorControls() throws IOException {
        assertContains("setup-wizard.fxml",
                "fx:controller=\"com.econovafx.modules.core.ui.controller.SetupWizardController\"",
                "fx:id=\"dbTypeCombo\"", "fx:id=\"pgHostField\"", "fx:id=\"pgPortField\"",
                "fx:id=\"pgDatabaseField\"", "fx:id=\"pgUserField\"",
                "fx:id=\"pgPasswordField\"", "fx:id=\"pgSslModeCombo\"",
                "fx:id=\"testConnectionButton\"",
                "fx:id=\"companyNameField\"", "fx:id=\"companyCodeField\"",
                "fx:id=\"nifField\"", "fx:id=\"addressField\"", "fx:id=\"phoneField\"",
                "fx:id=\"companyEmailField\"", "fx:id=\"existingCompanyCombo\"",
                "fx:id=\"usernameField\"", "fx:id=\"fullNameField\"",
                "fx:id=\"adminEmailField\"", "fx:id=\"passwordField\"",
                "fx:id=\"confirmPasswordField\"", "fx:id=\"errorLabel\"",
                "onAction=\"#next\"", "onAction=\"#back\"");
    }

    @Test
    void shellAndSelectionExposeTheManagementEntryPoints() throws IOException {
        assertContains("main-view.fxml",
                "fx:id=\"btnCompanies\"", "onAction=\"#showCompanies\"",
                "fx:id=\"btnUsers\"", "onAction=\"#showUsers\"");

        assertContains("company-selection.fxml",
                "fx:id=\"newCompanyButton\"", "onAction=\"#handleNewCompany\"");
    }

    private static void assertContains(String fxml, String... needles) throws IOException {
        String source = Files.readString(FXML_ROOT.resolve(fxml), StandardCharsets.UTF_8);
        for (String needle : needles) {
            assertTrue(source.contains(needle),
                    fxml + " is missing the wiring contract: " + needle);
        }
    }
}
