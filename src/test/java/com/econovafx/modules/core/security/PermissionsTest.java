package com.econovafx.modules.core.security;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PermissionsTest {

    @Test
    void allPermissionsAreUniqueAndComplete() {
        Set<Permission> permissions = Permissions.getAllPermissions();

        assertFalse(permissions.isEmpty());
        assertEquals(permissions.size(), (int) permissions.stream().map(Permission::getCode).distinct().count());
        assertTrue(permissions.contains(Permissions.COMPANY_VIEW));
        assertTrue(permissions.contains(Permissions.SYSTEM_CONFIG_EDIT));
        assertEquals("COMPANY_VIEW", Permissions.COMPANY_VIEW.getCode());
        assertEquals("COMPANY", Permissions.COMPANY_VIEW.getModule());
    }

    @Test
    void adminRoleReceivesEveryPermission() {
        Set<Permission> admin = Permissions.getPermissionsForRole("ADMIN");

        assertEquals(Permissions.getAllPermissions(), admin);
        assertTrue(Permissions.hasPermission("admin", "TRANSACTION_POST"));
        assertTrue(Permissions.hasPermission("ADMIN", "USER_DELETE"));
    }

    @Test
    void accountantRoleHasAccountingButNotAdministrationPermissions() {
        Set<Permission> accountant = Permissions.getPermissionsForRole("accountant");

        assertTrue(accountant.contains(Permissions.TRANSACTION_CREATE));
        assertTrue(accountant.contains(Permissions.ACCOUNT_EDIT));
        assertTrue(accountant.contains(Permissions.REPORT_EXPORT));
        assertFalse(accountant.contains(Permissions.USER_CREATE));
        assertFalse(accountant.contains(Permissions.COMPANY_DELETE));
        assertFalse(Permissions.hasPermission("ACCOUNTANT", "USER_CREATE"));
    }

    @Test
    void userRoleHasOnlyBasicReadAndCreatePermissions() {
        Set<Permission> user = Permissions.getPermissionsForRole("USER");

        assertTrue(user.contains(Permissions.TRANSACTION_CREATE));
        assertTrue(user.contains(Permissions.REPORT_VIEW));
        assertFalse(user.contains(Permissions.TRANSACTION_DELETE));
        assertFalse(user.contains(Permissions.ACCOUNT_CREATE));
    }

    @Test
    void viewerRoleIsReadOnly() {
        Set<Permission> viewer = Permissions.getPermissionsForRole("VIEWER");

        assertTrue(viewer.contains(Permissions.TRANSACTION_VIEW));
        assertFalse(viewer.contains(Permissions.TRANSACTION_CREATE));
        assertFalse(viewer.contains(Permissions.TRANSACTION_EDIT));
    }

    @Test
    void unknownRoleFallsBackToViewer() {
        assertEquals(Permissions.getPermissionsForRole("VIEWER"), Permissions.getPermissionsForRole("UNKNOWN_ROLE"));
        assertFalse(Permissions.hasPermission("UNKNOWN_ROLE", "TRANSACTION_CREATE"));
    }

    @Test
    void permissionsByModuleFiltersAndUppercasesModule() {
        List<Permission> inventory = Permissions.getPermissionsByModule("inventory");

        assertFalse(inventory.isEmpty());
        assertTrue(inventory.stream().allMatch(permission -> "INVENTORY".equals(permission.getModule())));
        assertTrue(inventory.contains(Permissions.INVENTORY_MOVEMENT));
        assertFalse(inventory.contains(Permissions.TRANSACTION_VIEW));
        assertTrue(Permissions.getPermissionsByModule("does-not-exist").isEmpty());
    }

    @Test
    void rolePermissionSetsAreUnmodifiable() {
        Set<Permission> viewer = Permissions.getPermissionsForRole("VIEWER");

        assertThrows(UnsupportedOperationException.class, () -> viewer.add(Permissions.USER_CREATE));
    }
}
