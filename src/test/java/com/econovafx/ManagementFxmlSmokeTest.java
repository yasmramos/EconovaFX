package com.econovafx;

import com.econovafx.modules.core.security.PasswordService;
import com.econovafx.modules.core.service.CompanyService;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.controller.CompaniesController;
import com.econovafx.modules.core.ui.controller.CompanyFormController;
import com.econovafx.modules.core.ui.controller.UserFormController;
import com.econovafx.modules.core.ui.controller.UsersController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Smoke test for the company/user management pages and their dialogs.
 *
 * <p>It loads each FXML with the real controller instance and runs initialize(),
 * which is where a missing fx:id surfaces as a NullPointerException. The default
 * surefire run excludes it because it starts the JavaFX toolkit.
 */
@ExtendWith(TestDatabaseExtension.class)
class ManagementFxmlSmokeTest {

    @Test
    void managementPagesAndFormsLoadWithoutErrors() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            try {
                CompanyService companyService = mock(CompanyService.class);
                when(companyService.findAll()).thenReturn(List.of());
                when(companyService.findAllActive()).thenReturn(List.of());
                UserService userService = mock(UserService.class);
                when(userService.getAllUsers()).thenReturn(List.of());

                load("/fxml/companies.fxml", new CompaniesController(companyService));
                load("/fxml/users.fxml", new UsersController(userService));

                CompanyFormController companyForm = new CompanyFormController(companyService);
                assertNotNull(load("/fxml/company-form.fxml", companyForm),
                        "company-form.fxml root should not be null");
                companyForm.setEditingCompany(null);

                UserFormController userForm = new UserFormController(
                        userService, companyService, mock(PasswordService.class));
                assertNotNull(load("/fxml/user-form.fxml", userForm),
                        "user-form.fxml root should not be null");
                userForm.setEditingUser(null);
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        };

        boolean startedHere = false;
        try {
            Platform.startup(body);
            startedHere = true;
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        assertTrue(latch.await(60, TimeUnit.SECONDS), "management FXML load timed out");
        if (failure.get() != null) {
            throw new AssertionError("management FXML failed to load", failure.get());
        }
        if (startedHere) {
            Platform.exit();
        }
    }

    private static Parent load(String resource, Object controller) throws Exception {
        FXMLLoader loader = new FXMLLoader(ManagementFxmlSmokeTest.class.getResource(resource));
        loader.setControllerFactory(cls -> controller);
        return loader.load();
    }
}
