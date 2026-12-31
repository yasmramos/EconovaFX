package com.econovafx.modules.core.repository;

import com.econovafx.modules.core.model.ExchangeRate;
import com.econovafx.modules.inventory.model.Warehouse;
import io.avaje.inject.Component;
import io.ebean.Database;
import jakarta.inject.Inject;

/**
 * Database operations used by the legacy demo cleanup to release references to
 * the demo administrator and company before deleting them.
 */
@Component
public class DemoDataCleanupRepository {

    private final Database database;

    @Inject
    public DemoDataCleanupRepository(Database database) {
        this.database = database;
    }

    /**
     * Clears the creator on exchange rates registered by the given user so the
     * historical rates survive while the user can be deleted.
     */
    public int detachExchangeRatesCreatedBy(Long userId) {
        return database.update(ExchangeRate.class)
                .setNull("createdByUser")
                .where()
                .eq("createdByUser.id", userId)
                .update();
    }

    /**
     * Clears the manager on warehouses managed by the given user so the user
     * can be deleted.
     */
    public int detachWarehousesManagedBy(Long userId) {
        return database.update(Warehouse.class)
                .setNull("manager")
                .where()
                .eq("manager.id", userId)
                .update();
    }

    /**
     * Removes company-access rows linked to the given user or company.
     */
    public int deleteCompanyAccessLinks(Long userId, Long companyId) {
        return database.sqlUpdate(
                        "DELETE FROM user_companies WHERE user_id = ? OR company_id = ?")
                .setParameter(userId)
                .setParameter(companyId)
                .execute();
    }
}
