package com.econovafx.modules.core.security;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.config.AppContext;
import com.econovafx.modules.core.config.TenantContext;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.service.CompanyService;
import com.econovafx.modules.core.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pins the authorization of the privileged service operations.
 *
 * <p>User and company administration used to be gated by an {@code isAdmin()}
 * check inside two forms, so any other caller - a future screen, the web layer,
 * a scheduler - could create or delete users and companies unguarded. The rule
 * now lives on the service methods as {@code @RequiresPermission}, which is what
 * this test exercises: no user, a viewer and an admin, against the beans the
 * application actually wires.
 */
@ExtendWith(TestDatabaseExtension.class)
class ServiceAuthorizationTest {

    private UserService userService;
    private CompanyService companyService;

    @BeforeEach
    void setUp() {
        AppContext.reset();
        TenantContext.clearSelectedTenant();
        SecurityUtil.clearCurrentUser();

        AppContext context = AppContext.getInstance();
        userService = context.getUserService();
        companyService = context.getBeanScope().get(CompanyService.class);
    }

    @AfterEach
    void tearDown() {
        SecurityUtil.clearCurrentUser();
        TenantContext.clearSelectedTenant();
        AppContext.reset();
    }

    @Test
    void creatingAUserNeedsAnAuthenticatedAdministrator() {
        SecurityUtil.clearCurrentUser();
        assertThrows(AuthorizationException.class,
                () -> userService.createUser(user("nuevo"), "password123", "tester"));

        SecurityUtil.setCurrentUser(userWithRole("lector", User.UserRole.VIEWER));
        assertThrows(AuthorizationException.class,
                () -> userService.createUser(user("nuevo"), "password123", "lector"));
    }

    @Test
    void deletingAUserNeedsTheDeletePermission() {
        SecurityUtil.setCurrentUser(userWithRole("contador", User.UserRole.ACCOUNTANT));
        assertThrows(AuthorizationException.class, () -> userService.deleteUser(1L, "contador"));

        SecurityUtil.setCurrentUser(userWithRole("root", User.UserRole.ADMIN));
        RuntimeException error = assertThrows(RuntimeException.class,
                () -> userService.deleteUser(987654L, "root"));
        assertFalse(error instanceof AuthorizationException,
                "an administrator must get past the guard: " + error);
    }

    @Test
    void editingAnotherUserIsAdministrativeWork() {
        SecurityUtil.setCurrentUser(userWithRole("contador", User.UserRole.ACCOUNTANT));

        assertThrows(AuthorizationException.class,
                () -> userService.updateUser(withId(user("otro"), 2L), "contador"));
    }

    @Test
    void aUserMayOnlyEditTheirOwnProfile() {
        User self = withId(userWithRole("contador", User.UserRole.ACCOUNTANT), 1L);
        SecurityUtil.setCurrentUser(self);

        assertThrows(AuthorizationException.class,
                () -> userService.updateOwnProfile(withId(user("otro"), 2L), "contador"));

        RuntimeException error = assertThrows(RuntimeException.class,
                () -> userService.updateOwnProfile(withId(user("contador"), 1L), "contador"));
        assertFalse(error instanceof AuthorizationException,
                "a user must get past the guard for their own profile: " + error);
    }

    @Test
    void deletingACompanyNeedsTheDeletePermission() {
        SecurityUtil.setCurrentUser(userWithRole("lector", User.UserRole.VIEWER));
        assertThrows(AuthorizationException.class, () -> companyService.delete(987654L));

        SecurityUtil.setCurrentUser(userWithRole("root", User.UserRole.ADMIN));
        companyService.delete(987654L);
    }

    private static User user(String username) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.com");
        user.setFullName("Usuario " + username);
        return user;
    }

    private static User userWithRole(String username, User.UserRole role) {
        User user = user(username);
        user.setRole(role);
        return user;
    }

    private static User withId(User user, Long id) {
        user.setId(id);
        return user;
    }
}
