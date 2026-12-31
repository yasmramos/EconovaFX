package com.econovafx.modules.core.ui.controller;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProfileSummaryTest {

    @Test
    void mapsEveryProfileFieldForDisplay() {
        Company company = new Company("Econova S.A.", "ECO", "123456789");
        User user = new User("jdoe", "jdoe@example.com", "Jane Doe");
        user.setRole(User.UserRole.ACCOUNTANT);
        user.setCompany(company);
        user.setStatus("ACTIVE");
        user.setLastLogin(LocalDateTime.of(2026, 12, 20, 9, 5));

        ProfileSummary summary = ProfileSummary.from(user);

        assertEquals("jdoe", summary.username());
        assertEquals("jdoe@example.com", summary.email());
        assertEquals("Jane Doe", summary.fullName());
        assertEquals("Contador", summary.role());
        assertEquals("Econova S.A.", summary.company());
        assertEquals("Activo", summary.status());
        assertEquals("20/12/2026 09:05", summary.lastLogin());
    }

    @Test
    void missingOptionalValuesFallBackToADash() {
        User user = new User();
        user.setUsername("jdoe");
        user.setEmail("jdoe@example.com");
        user.setFullName("Jane Doe");
        user.setRole(null);
        user.setCompany(null);
        user.setStatus(null);
        user.setLastLogin(null);

        ProfileSummary summary = ProfileSummary.from(user);

        assertEquals("—", summary.role());
        assertEquals("—", summary.company());
        assertEquals("—", summary.lastLogin());
        assertEquals("Activo", summary.status());
    }

    @Test
    void nullUserYieldsAnEmptySummary() {
        ProfileSummary summary = ProfileSummary.from(null);

        assertEquals(ProfileSummary.empty(), summary);
    }

    @Test
    void inactiveFlagDrivesTheStatusWhenNoStatusTextIsSet() {
        User user = new User("jdoe", "jdoe@example.com", "Jane Doe");
        user.setStatus(null);
        user.setIsActive(false);

        assertEquals("Inactivo", ProfileSummary.statusLabel(user));
    }

    @Test
    void unknownStatusTextIsKeptAsIs() {
        User user = new User("jdoe", "jdoe@example.com", "Jane Doe");
        user.setStatus("ON_LEAVE");

        assertEquals("ON_LEAVE", ProfileSummary.statusLabel(user));
    }
}
