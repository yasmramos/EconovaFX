package com.econovafx.modules.core.config;

import com.econovafx.modules.core.model.Company;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * The selected company has to reach the worker threads the UI spawns to load
 * tables, run schedulers and write backups; only a per-thread override may
 * differ from it.
 */
class TenantContextTest {

    @AfterEach
    void reset() {
        TenantContext.clearSelectedTenant();
    }

    @Test
    void selectedCompanyIsVisibleFromOtherThreads() throws Exception {
        Company acme = company(1L, "ACME");
        TenantContext.selectTenant(acme);

        AtomicReference<Company> seenByWorker = new AtomicReference<>();
        Thread worker = new Thread(() -> seenByWorker.set(TenantContext.getCurrentTenant()));
        worker.start();
        worker.join();

        assertSame(acme, seenByWorker.get(), "a background thread must work for the selected company");
        assertEquals(1L, TenantContext.getCurrentTenantId());
    }

    @Test
    void perThreadOverrideDoesNotChangeTheSelectedCompany() throws Exception {
        Company acme = company(1L, "ACME");
        Company globex = company(2L, "GLOBEX");
        TenantContext.selectTenant(acme);
        TenantContext.setCurrentTenant(globex);

        assertSame(globex, TenantContext.getCurrentTenant());

        AtomicReference<Company> seenByWorker = new AtomicReference<>();
        Thread worker = new Thread(() -> seenByWorker.set(TenantContext.getCurrentTenant()));
        worker.start();
        worker.join();

        assertSame(acme, seenByWorker.get(), "the override must stay on the calling thread");
    }

    @Test
    void clearDropsTheOverrideAndFallsBackToTheSelectedCompany() {
        Company acme = company(1L, "ACME");
        TenantContext.selectTenant(acme);
        TenantContext.setCurrentTenant(company(2L, "GLOBEX"));

        TenantContext.clear();

        assertSame(acme, TenantContext.getCurrentTenant());
    }

    @Test
    void logoutLeavesNoCompany() {
        TenantContext.selectTenant(company(1L, "ACME"));

        TenantContext.clearSelectedTenant();

        assertNull(TenantContext.getCurrentTenant());
        assertNull(TenantContext.getCurrentTenantId());
        assertFalse(TenantContext.hasTenant());
        assertNull(TenantContext.getCurrentTenantId());
    }

    private static Company company(Long id, String code) {
        Company company = new Company();
        company.setId(id);
        company.setCode(code);
        company.setName(code + " S.A.");
        return company;
    }
}
