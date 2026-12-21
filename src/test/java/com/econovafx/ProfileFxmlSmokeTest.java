package com.econovafx;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.UserRepository;
import com.econovafx.modules.core.security.PasswordService;
import com.econovafx.modules.core.security.SecurityUtil;
import com.econovafx.modules.core.service.AuditService;
import com.econovafx.modules.core.service.UserService;
import com.econovafx.modules.core.ui.controller.ProfileController;
import io.ebean.DB;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * Smoke test: profile.fxml loads through its controller and paints the
 * signed-in user's data. The page used to be unreachable and showed hard-coded
 * administrator values.
 */
@ExtendWith(TestDatabaseExtension.class)
class ProfileFxmlSmokeTest {

    @AfterEach
    void tearDown() {
        DB.deleteAll(User.class, null);
        DB.deleteAll(Company.class, null);
    }

    @Test
    void profileFxmlShowsTheSignedInUser() throws Exception {
        User user = persistedUser();
        UserService userService = new UserService(new UserRepository(DB.getDefault()),
                mock(AuditService.class), new PasswordService());

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Runnable body = () -> {
            try {
                // Keep the toolkit alive after this test so later GUI tests can reuse it.
                Platform.setImplicitExit(false);
                SecurityUtil.setCurrentUser(user);

                FXMLLoader loader = new FXMLLoader(
                        ProfileFxmlSmokeTest.class.getResource("/fxml/profile.fxml"));
                ProfileController controller = new ProfileController(userService);
                loader.setControllerFactory(cls -> controller);
                Parent root = loader.load();

                assertNotNull(root, "profile.fxml root should not be null");
                Stage stage = new Stage();
                stage.setScene(new Scene(root, 1000, 800));
                stage.show();

                assertEquals("Jane Doe", label(root, "#lblFullName").getText());
                assertEquals("jdoe@example.com", label(root, "#lblEmail").getText());
                assertEquals("Contador", label(root, "#lblRole").getText());
                assertEquals("Econova S.A.", label(root, "#lblCompany").getText());
                assertEquals("Activo", label(root, "#lblStatus").getText());

                stage.close();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                SecurityUtil.clearCurrentUser();
                latch.countDown();
            }
        };

        try {
            Platform.startup(body);
        } catch (IllegalStateException alreadyRunning) {
            Platform.runLater(body);
        }

        assertTrue(latch.await(60, TimeUnit.SECONDS), "profile.fxml load timed out");
        if (failure.get() != null) {
            throw new AssertionError("profile.fxml failed to load", failure.get());
        }
    }

    private static Label label(Parent root, String selector) {
        Label label = (Label) root.lookup(selector);
        assertNotNull(label, selector + " should exist in profile.fxml");
        return label;
    }

    private static User persistedUser() {
        Company company = new Company("Econova S.A.", "ECO", "123456789");
        DB.save(company);

        User user = new User("jdoe", "jdoe@example.com", "Jane Doe");
        user.setPassword(new PasswordService().hashPassword("password123"));
        user.setRole(User.UserRole.ACCOUNTANT);
        user.setCompany(company);
        DB.save(user);
        return user;
    }
}
