package com.econovafx.modules.core.security;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(TestDatabaseExtension.class)
class SecurityUtilAuthorizationTest {

    @BeforeEach
    void clearContext() {
        SecurityUtil.clearCurrentUser();
    }

    @Test
    void permissionChecksRejectMissingUserOrRole() {
        assertFalse(SecurityUtil.hasPermission((User) null, Permissions.TRANSACTION_VIEW.getCode()));

        User withoutRole = user("sin.rol", null);
        assertFalse(SecurityUtil.hasPermission(withoutRole, Permissions.TRANSACTION_VIEW.getCode()));
        assertFalse(SecurityUtil.hasAllPermissions(withoutRole, Permissions.TRANSACTION_VIEW.getCode()));
        assertFalse(SecurityUtil.hasAnyPermission(withoutRole, Permissions.TRANSACTION_VIEW.getCode()));
        assertTrue(SecurityUtil.getUserPermissions(withoutRole).isEmpty());
    }

    @Test
    void permissionChecksFollowTheRoleDefinition() {
        User admin = user("admin", User.UserRole.ADMIN);
        User accountant = user("contador", User.UserRole.ACCOUNTANT);
        User viewer = user("lector", User.UserRole.VIEWER);

        assertTrue(SecurityUtil.hasPermission(admin, Permissions.USER_DELETE.getCode()));
        assertTrue(SecurityUtil.hasPermission(accountant, Permissions.TRANSACTION_POST.getCode()));
        assertFalse(SecurityUtil.hasPermission(accountant, Permissions.USER_CREATE.getCode()));
        assertTrue(SecurityUtil.hasPermission(viewer, Permissions.TRANSACTION_VIEW.getCode()));
        assertFalse(SecurityUtil.hasPermission(viewer, Permissions.TRANSACTION_CREATE.getCode()));

        assertTrue(SecurityUtil.hasAllPermissions(accountant,
                Permissions.TRANSACTION_CREATE.getCode(), Permissions.ACCOUNT_EDIT.getCode()));
        assertFalse(SecurityUtil.hasAllPermissions(accountant,
                Permissions.TRANSACTION_CREATE.getCode(), Permissions.USER_CREATE.getCode()));
        assertTrue(SecurityUtil.hasAnyPermission(viewer,
                Permissions.USER_CREATE.getCode(), Permissions.TRANSACTION_VIEW.getCode()));
        assertFalse(SecurityUtil.hasAnyPermission(viewer,
                Permissions.USER_CREATE.getCode(), Permissions.USER_DELETE.getCode()));
    }

    @Test
    void currentUserPermissionChecksUseTheThreadContext() {
        User admin = user("admin", User.UserRole.ADMIN);
        SecurityUtil.setCurrentUser(admin);

        assertTrue(SecurityUtil.hasPermission(Permissions.TRANSACTION_VIEW.getCode()));
        assertTrue(SecurityUtil.hasAllPermissions(Permissions.TRANSACTION_VIEW.getCode(), Permissions.USER_VIEW.getCode()));
        assertTrue(SecurityUtil.hasAnyPermission(Permissions.USER_DELETE.getCode(), Permissions.TRANSACTION_VIEW.getCode()));
        assertEquals(Permissions.getPermissionsForRole("ADMIN"), SecurityUtil.getCurrentUserPermissions());
    }

    @Test
    void currentUserChecksFailWithoutAuthentication() {
        assertFalse(SecurityUtil.hasPermission(Permissions.TRANSACTION_VIEW.getCode()));
        assertFalse(SecurityUtil.hasAllPermissions(Permissions.TRANSACTION_VIEW.getCode()));
        assertFalse(SecurityUtil.hasAnyPermission(Permissions.TRANSACTION_VIEW.getCode()));
        assertTrue(SecurityUtil.getCurrentUserPermissions().isEmpty());
    }

    @Test
    void requirePermissionSucceedsForAuthorizedUserAndFailsOtherwise() {
        User admin = user("admin", User.UserRole.ADMIN);
        User viewer = user("lector", User.UserRole.VIEWER);

        assertDoesNotThrow(() -> SecurityUtil.requirePermission(admin, Permissions.USER_DELETE.getCode()));
        assertThrows(AuthorizationException.class,
                () -> SecurityUtil.requirePermission(viewer, Permissions.USER_DELETE.getCode()));
        assertThrows(AuthorizationException.class,
                () -> SecurityUtil.requirePermission((User) null, Permissions.TRANSACTION_VIEW.getCode()));
    }

    @Test
    void requireCurrentPermissionRequiresAnAuthenticatedUser() {
        assertThrows(AuthorizationException.class,
                () -> SecurityUtil.requirePermission(Permissions.TRANSACTION_VIEW.getCode()));

        SecurityUtil.setCurrentUser(user("lector", User.UserRole.VIEWER));
        assertThrows(AuthorizationException.class,
                () -> SecurityUtil.requirePermission(Permissions.USER_DELETE.getCode()));
        assertDoesNotThrow(() -> SecurityUtil.requirePermission(Permissions.TRANSACTION_VIEW.getCode()));
    }

    @Test
    void requireAllAndAnyPermissionValidateTheWholeSet() {
        User accountant = user("contador", User.UserRole.ACCOUNTANT);

        assertDoesNotThrow(() -> SecurityUtil.requireAllPermissions(accountant,
                Permissions.TRANSACTION_CREATE.getCode(), Permissions.ACCOUNT_VIEW.getCode()));
        assertThrows(AuthorizationException.class, () -> SecurityUtil.requireAllPermissions(accountant,
                Permissions.TRANSACTION_CREATE.getCode(), Permissions.USER_CREATE.getCode()));
        assertDoesNotThrow(() -> SecurityUtil.requireAnyPermission(accountant,
                Permissions.USER_CREATE.getCode(), Permissions.TRANSACTION_CREATE.getCode()));
        assertThrows(AuthorizationException.class, () -> SecurityUtil.requireAnyPermission(accountant,
                Permissions.USER_CREATE.getCode(), Permissions.USER_DELETE.getCode()));

        SecurityUtil.setCurrentUser(accountant);
        assertDoesNotThrow(() -> SecurityUtil.requireAllPermissions(
                Permissions.TRANSACTION_VIEW.getCode(), Permissions.ACCOUNT_VIEW.getCode()));
        assertDoesNotThrow(() -> SecurityUtil.requireAnyPermission(
                Permissions.USER_CREATE.getCode(), Permissions.TRANSACTION_VIEW.getCode()));
    }

    @Test
    void currentUserRequireAllAndAnyFailWithoutAuthentication() {
        assertThrows(AuthorizationException.class,
                () -> SecurityUtil.requireAllPermissions(Permissions.TRANSACTION_VIEW.getCode()));
        assertThrows(AuthorizationException.class,
                () -> SecurityUtil.requireAnyPermission(Permissions.TRANSACTION_VIEW.getCode()));
    }

    @Test
    void roleHelpersCheckTheExactRole() {
        User admin = user("admin", User.UserRole.ADMIN);
        User accountant = user("contador", User.UserRole.ACCOUNTANT);

        assertTrue(SecurityUtil.isAdmin(admin));
        assertFalse(SecurityUtil.isAdmin(accountant));
        assertTrue(SecurityUtil.isAccountant(accountant));
        assertFalse(SecurityUtil.isAccountant(admin));
        assertTrue(SecurityUtil.hasRole(admin, "ADMIN"));
        assertFalse(SecurityUtil.hasRole(admin, "VIEWER"));
        assertFalse(SecurityUtil.hasRole((User) null, "ADMIN"));
        assertFalse(SecurityUtil.hasRole(user("sin.rol", null), "ADMIN"));
        assertTrue(SecurityUtil.hasAllRoles(admin, "ADMIN", "ADMIN"));
        assertFalse(SecurityUtil.hasAllRoles(admin, "ADMIN", "VIEWER"));
        assertFalse(SecurityUtil.hasAllRoles(admin, (String[]) null));
        assertTrue(SecurityUtil.hasAnyRole(admin, "VIEWER", "ADMIN"));
        assertFalse(SecurityUtil.hasAnyRole(admin, "VIEWER", "ACCOUNTANT"));
        assertFalse(SecurityUtil.hasAnyRole(admin, (String[]) null));
    }

    @Test
    void currentRoleHelpersUseTheThreadContext() {
        SecurityUtil.setCurrentUser(user("admin", User.UserRole.ADMIN));

        assertTrue(SecurityUtil.isAdmin());
        assertFalse(SecurityUtil.isAccountant());
        assertTrue(SecurityUtil.hasRole("ADMIN"));
        assertTrue(SecurityUtil.hasAllRoles("ADMIN"));
        assertTrue(SecurityUtil.hasAnyRole("VIEWER", "ADMIN"));
        assertDoesNotThrow(() -> SecurityUtil.requireRole("ADMIN"));
        assertThrows(AuthorizationException.class, () -> SecurityUtil.requireRole("VIEWER"));
    }

    @Test
    void requireRoleRejectsWrongOrMissingUser() {
        User admin = user("admin", User.UserRole.ADMIN);

        assertDoesNotThrow(() -> SecurityUtil.requireRole(admin, "ADMIN"));
        assertThrows(AuthorizationException.class, () -> SecurityUtil.requireRole(admin, "VIEWER"));
        assertThrows(AuthorizationException.class, () -> SecurityUtil.requireRole(null, "ADMIN"));
    }

    @Test
    void rolePermissionSetForAdminIsComplete() {
        Set<Permission> permissions = SecurityUtil.getUserPermissions(user("admin", User.UserRole.ADMIN));

        assertEquals(Permissions.getAllPermissions(), permissions);
    }

    private User user(String username, User.UserRole role) {
        User user = new User();
        user.setUsername(username);
        user.setRole(role);
        return user;
    }
}
