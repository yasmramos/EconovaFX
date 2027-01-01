package com.econovafx.modules.core.config;

import com.econovafx.modules.core.model.Company;

/**
 * Holds the company (tenant) the application is currently working for.
 *
 * <p>The active company is process-wide: the desktop app serves one company at a
 * time, selected on the company-selection screen and by login. It is stored in a
 * {@code volatile} field so worker threads created ad hoc (table loaders, the
 * exchange-rate scheduler, backups) see the same company as the JavaFX thread. A
 * plain {@code ThreadLocal} left those threads without a tenant, and every query
 * they ran fell back to the master database.
 *
 * <p>A per-thread override sits on top of the process-wide value for the few
 * places that must read another company temporarily (consolidation, intercompany
 * elimination). {@link #clear()} drops that override, so the thread goes back to
 * the selected company.
 */
public final class TenantContext {

    private static final ThreadLocal<Company> THREAD_TENANT = new ThreadLocal<>();

    private static volatile Company activeTenant;

    private TenantContext() {
    }

    /**
     * Selects the company for the whole application. Called when a user logs in
     * and when a company is chosen on the company-selection screen.
     *
     * @param company the company to work for, or {@code null} to clear it
     */
    public static void selectTenant(Company company) {
        activeTenant = company;
        THREAD_TENANT.remove();
    }

    /**
     * Overrides the company for the calling thread only. Used for a temporary
     * switch to another tenant's database.
     *
     * @param company the company to use for this thread
     */
    public static void setCurrentTenant(Company company) {
        THREAD_TENANT.set(company);
    }

    /**
     * The company in effect for the calling thread: its own override, otherwise
     * the company selected for the application.
     *
     * @return the active company, or {@code null} when none is selected
     */
    public static Company getCurrentTenant() {
        Company override = THREAD_TENANT.get();
        return override != null ? override : activeTenant;
    }

    /**
     * @return the id of the active company, or {@code null} when none is selected
     */
    public static Long getCurrentTenantId() {
        Company company = getCurrentTenant();
        return company != null ? company.getId() : null;
    }

    /**
     * Drops the calling thread's override, falling back to the selected company.
     */
    public static void clear() {
        THREAD_TENANT.remove();
    }

    /**
     * Forgets the selected company for the whole application. Called on logout.
     */
    public static void clearSelectedTenant() {
        activeTenant = null;
        THREAD_TENANT.remove();
    }

    /**
     * @return true when a company is in effect for the calling thread
     */
    public static boolean hasTenant() {
        return getCurrentTenant() != null;
    }
}
