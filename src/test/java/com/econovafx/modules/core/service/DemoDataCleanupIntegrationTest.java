package com.econovafx.modules.core.service;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.Currency;
import com.econovafx.modules.core.model.ExchangeRate;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.BusinessUnitRepository;
import com.econovafx.modules.core.repository.CompanyRepository;
import com.econovafx.modules.core.repository.DemoDataCleanupRepository;
import com.econovafx.modules.core.repository.UserRepository;
import com.econovafx.modules.core.security.PasswordService;
import com.econovafx.modules.inventory.model.Warehouse;
import io.ebean.DB;
import io.ebean.Database;
import io.ebean.SqlRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies the legacy demo cleanup releases every foreign key that references
 * the demo administrator before deleting the user and its company.
 */
@ExtendWith(TestDatabaseExtension.class)
class DemoDataCleanupIntegrationTest {

    private Database database;
    private DemoDataCleanupService service;

    private Long userId;
    private Long companyId;
    private Long rateId;
    private Long warehouseId;
    private Long currencyId;

    @BeforeEach
    void setUp() {
        database = DB.getDefault();
        CompanyRepository companyRepository = new CompanyRepository(database);
        UserRepository userRepository = new UserRepository(database);
        BusinessUnitRepository businessUnitRepository = new BusinessUnitRepository(database);
        CompanyService companyService = new CompanyService(companyRepository);
        PasswordService passwordService = new PasswordService();
        DemoDataCleanupRepository cleanupRepository = new DemoDataCleanupRepository(database);
        service = new DemoDataCleanupService(companyRepository, userRepository,
                businessUnitRepository, companyService, passwordService, cleanupRepository);
    }

    @AfterEach
    void tearDown() {
        if (userId != null) {
            database.sqlUpdate("DELETE FROM user_companies WHERE user_id = ? OR company_id = ?")
                    .setParameter(userId)
                    .setParameter(companyId)
                    .execute();
            database.update(ExchangeRate.class)
                    .setNull("createdByUserId")
                    .where()
                    .eq("createdByUserId", userId)
                    .update();
            database.update(Warehouse.class)
                    .setNull("managerId")
                    .where()
                    .eq("managerId", userId)
                    .update();
            if (database.find(User.class, userId) != null) {
                database.delete(User.class, userId);
            }
        }
        if (companyId != null && database.find(Company.class, companyId) != null) {
            database.delete(Company.class, companyId);
        }
        if (rateId != null && database.find(ExchangeRate.class, rateId) != null) {
            database.delete(ExchangeRate.class, rateId);
        }
        if (warehouseId != null && database.find(Warehouse.class, warehouseId) != null) {
            database.delete(Warehouse.class, warehouseId);
        }
        if (currencyId != null && database.find(Currency.class, currencyId) != null) {
            database.delete(Currency.class, currencyId);
        }
    }

    @Test
    void deletesDemoAdminAfterDetachingExchangeRatesWarehousesAndAccessLinks() {
        Currency currency = new Currency("TST", "Test Currency", "$");
        database.save(currency);
        currencyId = currency.getId();

        Company demo = new Company("Empresa Demo", "DEMO", "000000000");
        demo.setStatus("ACTIVE");
        database.save(demo);
        companyId = demo.getId();

        User admin = new User("demo_cleanup_admin", "admin@econovafx.com", "Demo Administrator");
        admin.setCompany(demo);
        admin.setPassword(new PasswordService().hashPassword("admin123"));
        database.save(admin);
        userId = admin.getId();

        database.sqlUpdate("INSERT INTO user_companies (user_id, company_id) VALUES (?, ?)")
                .setParameter(userId)
                .setParameter(companyId)
                .execute();

        ExchangeRate rate = new ExchangeRate(currency, currency, BigDecimal.ONE, LocalDateTime.now());
        rate.setCreatedByUserId(admin.getId());
        database.save(rate);
        rateId = rate.getId();

        Warehouse warehouse = new Warehouse();
        warehouse.setCode("DEMO-WH");
        warehouse.setName("Demo Warehouse");
        warehouse.setManagerId(admin.getId());
        database.save(warehouse);
        warehouseId = warehouse.getId();

        service.cleanupIfNeeded();

        assertNull(database.find(User.class, userId));
        assertNull(database.find(Company.class, companyId));

        ExchangeRate remainingRate = database.find(ExchangeRate.class, rateId);
        assertNotNull(remainingRate);
        assertNull(remainingRate.getCreatedByUserId());

        Warehouse remainingWarehouse = database.find(Warehouse.class, warehouseId);
        assertNotNull(remainingWarehouse);
        assertNull(remainingWarehouse.getManagerId());

        SqlRow linkCount = database.sqlQuery(
                        "SELECT COUNT(*) AS cnt FROM user_companies WHERE user_id = ? OR company_id = ?")
                .setParameter(userId)
                .setParameter(companyId)
                .findOne();
        assertEquals(0L, linkCount.getLong("cnt"));
    }
}
