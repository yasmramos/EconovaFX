package com.econovafx.modules.core.config;

import com.econovafx.modules.accounting.model.Account;
import com.econovafx.modules.accounting.model.AccountType;
import com.econovafx.modules.core.model.Company;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.ebean.Database;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the tenant routing of {@link DatabaseConfig} end to end: one master
 * database for companies and users, one database per company, and a routing
 * Ebean server that picks the right one from {@link TenantContext}.
 *
 * <p>The databases are in-memory H2 instances supplied through the configuration's
 * test seam, so the assertions cover the production code path (sentinel tenant,
 * per-tenant schema creation, isolation) without touching the file system.
 */
class TenantRoutingIsolationTest {

    private static final Map<String, DataSource> tenantDatabases = new ConcurrentHashMap<>();

    private static DataSource masterDataSource;

    @BeforeAll
    static void startDatabases() {
        DatabaseConfig.shutdown();
        masterDataSource = inMemory("master_" + System.nanoTime());
        DatabaseConfig.useDataSourcesForTesting(masterDataSource,
                company -> tenantDatabases.computeIfAbsent(company.getCode(),
                        code -> inMemory("tenant_" + code + "_" + System.nanoTime())));
        DatabaseConfig.initialize();
    }

    @AfterAll
    static void stopDatabases() {
        DatabaseConfig.shutdown();
        DatabaseConfig.clearDataSourcesForTesting();
        tenantDatabases.values().forEach(TenantRoutingIsolationTest::close);
        tenantDatabases.clear();
        close(masterDataSource);
    }

    @AfterEach
    void resetTenant() {
        TenantContext.clearSelectedTenant();
    }

    @Test
    void repositoriesUseTheRoutingServerNotTheMasterDatabase() {
        assertSame(DatabaseConfig.getTenantDatabase(), DatabaseConfig.getServer(),
                "repositories must be wired to the tenant-aware server");
    }

    @Test
    void keepsTheDataOfEachCompanyInItsOwnDatabase() {
        Database master = DatabaseConfig.getMasterDatabase();
        Company acme = saveCompany(master, "ACME");
        Company globex = saveCompany(master, "GLOBEX");
        Database routing = DatabaseConfig.getServer();

        TenantContext.setCurrentTenant(acme);
        routing.save(account("1100-ACME"));

        TenantContext.setCurrentTenant(globex);
        routing.save(account("1100-GLOBEX"));
        assertEquals(List.of("1100-GLOBEX"), accountCodes(routing),
                "a company must only see the accounts of its own database");

        TenantContext.setCurrentTenant(acme);
        assertEquals(List.of("1100-ACME"), accountCodes(routing),
                "the first company must still see its own account only");

        // The rows really live in two different databases.
        assertEquals(1, countAccounts(tenantDatabases.get("ACME")));
        assertEquals(1, countAccounts(tenantDatabases.get("GLOBEX")));
    }

    @Test
    void createsTheSchemaOfATenantDatabaseOnFirstUse() {
        Database master = DatabaseConfig.getMasterDatabase();
        Company initech = saveCompany(master, "INITECH");

        TenantContext.setCurrentTenant(initech);
        assertTrue(accountCodes(DatabaseConfig.getServer()).isEmpty());

        DataSource tenantDataSource = tenantDatabases.get("INITECH");
        assertTrue(tableExists(tenantDataSource, "ACCOUNTS"),
                "the tenant database must be given the entity schema before it is queried");
    }

    @Test
    void fallsBackToTheMasterDatabaseWhenNoCompanyIsSelected() {
        Database master = DatabaseConfig.getMasterDatabase();
        saveCompany(master, "UMBRELLA");

        TenantContext.clearSelectedTenant();

        assertTrue(DatabaseConfig.getServer().find(Company.class).findCount() > 0,
                "work done before a company is selected must reach the master database");
    }

    @Test
    void seedsTheReferenceDataOfANewCompanyIntoItsOwnDatabase() {
        Database master = DatabaseConfig.getMasterDatabase();
        Company stark = saveCompany(master, "STARK");

        new DatabaseSeeder().seedTenantData(stark);
        TenantContext.clearSelectedTenant();

        DataSource tenantDataSource = tenantDatabases.get("STARK");
        assertTrue(rowCount(tenantDataSource, "currencies") > 0,
                "a new company needs its own currencies");
        assertTrue(rowCount(tenantDataSource, "business_units") > 0,
                "a new company needs its own business units");
        assertEquals(0, rowCount(masterDataSource, "currencies"),
                "reference data belongs to the tenant database, not to the master one");
    }

    @Test
    void reportsWhetherATenantDataSourceWasClosed() {
        Database master = DatabaseConfig.getMasterDatabase();
        Company hooli = saveCompany(master, "HOOLI");
        TenantContext.setCurrentTenant(hooli);
        DatabaseConfig.getServer().find(Account.class).findCount();

        DatabaseConfig.closeTenantDataSource(hooli.getId());

        assertTrue(DatabaseConfig.closeTenantDataSourceCalled);
        assertEquals(hooli.getId(), DatabaseConfig.lastClosedTenantId);
    }

    private static Company saveCompany(Database master, String code) {
        Company company = new Company();
        company.setName(code + " S.A.");
        company.setCode(code);
        company.setNif("NIF-" + code);
        company.setStatus("ACTIVE");
        master.save(company);
        return company;
    }

    private static Account account(String code) {
        Account account = new Account();
        account.setCode(code);
        account.setName("Account " + code);
        account.setType(AccountType.ASSET);
        return account;
    }

    private static List<String> accountCodes(Database database) {
        List<String> codes = new ArrayList<>();
        database.find(Account.class).orderBy().asc("code").findList()
                .forEach(account -> codes.add(account.getCode()));
        return codes;
    }

    private static long countAccounts(DataSource dataSource) {
        return rowCount(dataSource, "accounts");
    }

    private static long rowCount(DataSource dataSource, String table) {
        try (Connection connection = dataSource.getConnection();
             ResultSet rows = connection.createStatement().executeQuery("select count(*) from " + table)) {
            rows.next();
            return rows.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not count the rows of " + table, e);
        }
    }

    private static boolean tableExists(DataSource dataSource, String table) {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            try (ResultSet tables = metaData.getTables(null, null, table, null)) {
                return tables.next();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not inspect the tenant schema", e);
        }
    }

    private static HikariDataSource inMemory(String name) {
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        hikari.setDriverClassName("org.h2.Driver");
        hikari.setUsername("sa");
        hikari.setPassword("");
        hikari.setMinimumIdle(1);
        hikari.setMaximumPoolSize(4);
        hikari.setPoolName(name);
        return new HikariDataSource(hikari);
    }

    private static void close(DataSource dataSource) {
        if (dataSource instanceof HikariDataSource hikari) {
            hikari.close();
        }
    }
}
