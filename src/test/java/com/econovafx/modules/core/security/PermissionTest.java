package com.econovafx.modules.core.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PermissionTest {

    @Test
    void equalityUsesThePermissionCode() {
        Permission first = new Permission("ACCOUNT_VIEW", "Ver cuentas", "Descripcion", "ACCOUNT");
        Permission sameCode = new Permission("ACCOUNT_VIEW", "Otro nombre", "Otra descripcion", "OTHER");
        Permission otherCode = new Permission("ACCOUNT_EDIT", "Editar cuentas", "Descripcion", "ACCOUNT");

        assertEquals(first, first);
        assertEquals(first, sameCode);
        assertEquals(first.hashCode(), sameCode.hashCode());
        assertNotEquals(first, otherCode);
        assertNotEquals(first, null);
        assertNotEquals(first, "ACCOUNT_VIEW");
    }

    @Test
    void exposesAllFieldsAndReadableToString() {
        Permission permission = new Permission("REPORT_VIEW", "Ver reportes", "Puede ver reportes", "REPORT");

        assertEquals("REPORT_VIEW", permission.getCode());
        assertEquals("Ver reportes", permission.getName());
        assertEquals("Puede ver reportes", permission.getDescription());
        assertEquals("REPORT", permission.getModule());
        assertTrue(permission.toString().contains("REPORT_VIEW"));
        assertTrue(permission.toString().contains("REPORT"));
    }
}
