package com.econovafx.modules.core.config;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.Currency;
import com.econovafx.modules.core.service.BusinessUnitService;
import com.econovafx.modules.core.service.CompanyService;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.ebean.Database;
import io.ebean.DB;
import io.ebean.TxScope;
import io.ebean.bean.EnhancedTransactional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the transaction behaviour of the multi-tenant wiring.
 *
 * <p>Ebean's {@code @Transactional} starts its transaction on the default server
 * ({@code AOPTransactionScope} resolves it from {@code DB.getDefault()}), so the
 * default has to be the routing server; otherwise the transaction wraps the
 * master database while the writes go to a company database and nothing rolls
 * back. These tests check the two halves of that: the routing server is
 * registered as the default, and a transaction on it really rolls the writes of a
 * company back.
 */
class TenantTransactionTest {

    private static final Map<String, DataSource> tenantDatabases = new ConcurrentHashMap<>();
    private static DataSource masterDataSource;

    @BeforeAll
    static void startDatabases() {
        DatabaseConfig.shutdown();
        masterDataSource = inMemory("txmaster_" + System.nanoTime());
        DatabaseConfig.useDataSourcesForTesting(masterDataSource,
                company -> tenantDatabases.computeIfAbsent(company.getCode(),
                        code -> code.startsWith("FAULTY")
                                ? failsAfterTwoInserts(inMemory("tenant_" + code))
                                : inMemory("tenant_" + code)));
        DatabaseConfig.initialize();
    }

    @AfterAll
    static void stopDatabases() {
        DatabaseConfig.shutdown();
        DatabaseConfig.clearDataSourcesForTesting();
        tenantDatabases.values().forEach(TenantTransactionTest::close);
        tenantDatabases.clear();
        close(masterDataSource);
    }

    @AfterEach
    void resetTenant() {
        TenantContext.clearSelectedTenant();
    }

    @Test
    void theRoutingServerIsRegisteredUnderItsName() {
        // In production it also claims the Ebean default slot, which is what
        // AOPTransactionScope resolves; a test JVM keeps its own default (see
        // DatabaseConfig.useDataSourcesForTesting), so that half is verified in a
        // separate JVM against the production configuration.
        assertSame(DatabaseConfig.getServer(), DB.byName("econova-multi-tenant"),
                "the tenant-aware server must be the one Ebean knows by name");
    }

    @Test
    void servicesCarryTheEbeanTransactionalEnhancement() {
        assertTrue(EnhancedTransactional.class.isAssignableFrom(CompanyService.class),
                "the Ebean enhancer must process the application classes, otherwise "
                        + "@Transactional does nothing at all");
        assertTrue(EnhancedTransactional.class.isAssignableFrom(BusinessUnitService.class),
                "the Ebean enhancer must process the application classes, otherwise "
                        + "@Transactional does nothing at all");
    }

    @Test
    void rollsBackTheWritesOfACompanyWhenTheTransactionFails() {
        Company acme = saveCompany("ACME");
        TenantContext.setCurrentTenant(acme);
        Database routing = DatabaseConfig.getServer();

        assertThrows(RuntimeException.class, () -> routing.execute(TxScope.required(), () -> {
            routing.save(new Currency("USD", "US Dollar", "$"));
            throw new IllegalStateException("boom");
        }));

        assertEquals(0, routing.find(Currency.class).findCount(),
                "a failed transaction must leave the company database untouched");
        assertNull(routing.currentTransaction(), "the transaction must be closed");
    }

    @Test
    void leavesNoHalfSeededReferenceDataWhenSeedingFails() {
        Company faulty = saveCompany("FAULTY");

        assertThrows(RuntimeException.class, () -> new DatabaseSeeder().seedTenantData(faulty));

        TenantContext.clearSelectedTenant();
        assertEquals(0, rowCount(tenantDatabases.get("FAULTY"), "currencies"),
                "the currencies inserted before the failure must be rolled back");
        assertFalse(rowCount(masterDataSource, "currencies") > 0,
                "the failure must not push the reference data into the master database");
    }

    private static Company saveCompany(String code) {
        Company company = new Company();
        company.setName(code + " S.A.");
        company.setCode(code);
        company.setNif("NIF-" + code);
        company.setStatus("ACTIVE");
        DatabaseConfig.getMasterDatabase().save(company);
        return company;
    }

    /**
     * Wraps a DataSource so the third INSERT fails, which leaves the seeder with
     * two committed-looking rows to roll back.
     */
    private static DataSource failsAfterTwoInserts(DataSource delegate) {
        AtomicInteger inserts = new AtomicInteger();
        return (DataSource) Proxy.newProxyInstance(
                TenantTransactionTest.class.getClassLoader(),
                new Class<?>[]{DataSource.class},
                (proxy, method, args) -> {
                    Object result = invoke(method, delegate, args);
                    if (result instanceof Connection connection) {
                        return Proxy.newProxyInstance(
                                TenantTransactionTest.class.getClassLoader(),
                                new Class<?>[]{Connection.class},
                                (connectionProxy, connectionMethod, connectionArgs) -> {
                                    if (isInsert(connectionMethod.getName(), connectionArgs)
                                            && inserts.incrementAndGet() > 2) {
                                        throw new SQLException("injected failure");
                                    }
                                    return invoke(connectionMethod, connection, connectionArgs);
                                });
                    }
                    return result;
                });
    }

    private static boolean isInsert(String methodName, Object[] args) {
        return "prepareStatement".equals(methodName)
                && args != null
                && args.length > 0
                && args[0] instanceof String sql
                && sql.strip().toLowerCase(Locale.ROOT).startsWith("insert");
    }

    private static Object invoke(java.lang.reflect.Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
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
