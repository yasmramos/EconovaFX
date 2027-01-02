package com.econovafx.modules.core.config;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.accounting.service.AccountService;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.security.AuthorizationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the {@code @RequiresTenant} guard.
 *
 * <p>The annotation, its interceptor and the interceptor bean all existed, but
 * the annotation was not an Avaje {@code @Aspect}, so no proxy was created for
 * the services carrying it and every tenant-scoped method ran unguarded - a
 * service called with no company selected silently read and wrote the master
 * database.
 */
@ExtendWith(TestDatabaseExtension.class)
class TenantGuardTest {

    @BeforeEach
    void setUp() {
        AppContext.reset();
        TenantContext.clearSelectedTenant();
    }

    @AfterEach
    void tearDown() {
        AppContext.reset();
        TenantContext.clearSelectedTenant();
    }

    @Test
    void tenantScopedServicesAreProxied() {
        AccountService accounts = AppContext.getInstance().getAccountService();

        assertTrue(accounts.getClass().getName().endsWith("$Proxy"),
                "@RequiresTenant must be intercepted; got " + accounts.getClass().getName());
    }

    @Test
    void refusesToRunATenantScopedMethodWithoutACompany() {
        AccountService accounts = AppContext.getInstance().getAccountService();

        AuthorizationException error = assertThrows(AuthorizationException.class, accounts::getAllAccounts);

        assertTrue(error.getMessage().contains("No active tenant"),
                "the guard must say why it refused: " + error.getMessage());
    }

    @Test
    void letsTheCallThroughOnceACompanyIsSelected() {
        AccountService accounts = AppContext.getInstance().getAccountService();
        Company company = new Company();
        company.setId(987654L);
        company.setCode("GHOST");
        TenantContext.selectTenant(company);

        RuntimeException error = assertThrows(RuntimeException.class, accounts::getAllAccounts);

        assertFalse(error instanceof AuthorizationException,
                "a selected company must satisfy the guard, whatever the database says: " + error);
    }
}
