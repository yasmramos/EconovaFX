package com.econovafx.modules.core.service;

import com.econovafx.modules.core.config.DatabaseConfig;
import com.econovafx.modules.core.config.DatabaseSeeder;
import com.econovafx.modules.core.config.TenantContext;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.repository.CompanyRepository;
import com.econovafx.modules.core.security.RequiresPermission;
import io.ebean.annotation.Transactional;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/**
 * Service for managing companies in the multi-tenant system.
 */
@Singleton
public class CompanyService {

    private static final Logger logger = LoggerFactory.getLogger(CompanyService.class);

    private final CompanyRepository companyRepository;
    private final DatabaseSeeder databaseSeeder;

    // Constructor for dependency injection
    @Inject
    public CompanyService(CompanyRepository companyRepository, DatabaseSeeder databaseSeeder) {
        this.companyRepository = companyRepository;
        this.databaseSeeder = databaseSeeder;
    }

    // Constructor for testing, without reference-data seeding
    public CompanyService(CompanyRepository companyRepository) {
        this(companyRepository, null);
    }

    // Default constructor for testing (will be overridden by reflection or mocks)
    protected CompanyService() {
        this.companyRepository = null;
        this.databaseSeeder = null;
    }

    /**
     * Returns every active company.
     */
    public List<Company> findAllActive() {
        return companyRepository.findAllActive();
    }

    /**
     * Returns every company, active or not.
     */
    public List<Company> findAll() {
        return companyRepository.findAll();
    }

    /**
     * Finds a company by id.
     */
    public Optional<Company> findById(Long id) {
        return companyRepository.findById(id);
    }

    /**
     * Finds a company by code.
     */
    public Optional<Company> findByCode(String code) {
        return companyRepository.findByCode(code);
    }

    /**
     * Creates or updates a company. A new company gets its own database URL and
     * its reference data.
     *
     * <p>Deliberately not {@code @Transactional}: the row is written to the master
     * database and the reference data to the company's own one, and a single
     * transaction cannot span both servers. It would cover the master write and
     * leave the seeding - the part that has to be atomic - outside it.
     *
     * <p>Also deliberately without {@code @RequiresPermission}: the first-run
     * assistant creates the first company before any user exists, so a check here
     * would lock a new installation out of its own setup. The company screen is the
     * only caller after that, and it checks {@code COMPANY_CREATE}/
     * {@code COMPANY_EDIT} itself.
     */
    public Company save(Company company) {
        // Generar URL de BD si no existe
        if (company.getDatabaseUrl() == null || company.getDatabaseUrl().isEmpty()) {
            String dbUrl = generateDatabaseUrl(company.getCode());
            company.setDatabaseUrl(dbUrl);
        }

        boolean isNew = company.getId() == null;
        Company saved = companyRepository.save(company);
        logger.info("Company saved: {} ({})", saved.getName(), saved.getCode());

        // A new company gets its own database, so its reference data has to be
        // created with it; otherwise the first screen of the new company is empty.
        if (isNew && databaseSeeder != null) {
            databaseSeeder.seedTenantData(saved);
        }
        return saved;
    }

    /**
     * Deletes a company and closes its database pool.
     *
     * <p>Not {@code @Transactional} for the same reason as {@link #save}: the
     * pool is closed before the row is deleted, and a transaction cannot roll a
     * closed pool back.
     */
    @RequiresPermission("COMPANY_DELETE")
    public void delete(Long companyId) {
        // Close the tenant pool before the row disappears
        DatabaseConfig.closeTenantDataSource(companyId);
        
        // Remove the row from the master database
        companyRepository.deleteById(companyId);
        logger.info("Company deleted: ID {}", companyId);
    }

    /**
     * Changes the status of a company.
     */
    @RequiresPermission("COMPANY_EDIT")
    @Transactional
    public void updateStatus(Long companyId, String status) {
        companyRepository.updateStatus(companyId, status);
        logger.info("Company status changed: ID {} -> {}", companyId, status);
    }

    /**
     * Selects the company the application works for, which points every query at
     * that company's database.
     */
    public void selectTenant(Company company) {
        if (company == null) {
            TenantContext.clearSelectedTenant();
            logger.info("Tenant context cleared");
            return;
        }

        // An inactive company cannot be worked on
        if (!"ACTIVE".equals(company.getStatus())) {
            throw new IllegalStateException("La empresa '" + company.getName() + "' no está activa");
        }

        // Ebean resolves the DataSource through the TenantDataSourceProvider from
        // this context on every operation
        TenantContext.selectTenant(company);
        
        logger.info("Tenant selected: {} ({})", company.getName(), company.getCode());
    }

    /**
     * Returns the company currently selected.
     */
    public Optional<Company> getCurrentTenant() {
        return Optional.ofNullable(TenantContext.getCurrentTenant());
    }

    /**
     * Builds the database URL of a new company.
     */
    private String generateDatabaseUrl(String companyCode) {
        // H2: jdbc:h2:./db/tenants/econova_{code}
        return "jdbc:h2:./db/tenants/econova_" + companyCode.toLowerCase();
    }

    /**
     * Creates a default company when there is none.
     */
    @Transactional
    public void initializeDefaultCompany() {
        List<Company> companies = companyRepository.findAll();
        if (companies.isEmpty()) {
            logger.info("Creating default company...");
            Company defaultCompany = new Company(
                "Empresa Demo",
                "DEMO",
                "000000000"
            );
            defaultCompany.setAddress("Dirección Demo, Ciudad");
            defaultCompany.setPhone("+53 7 1234567");
            defaultCompany.setEmail("demo@econovafx.com");
            defaultCompany.setDatabaseUrl(generateDatabaseUrl("DEMO"));
            
            companyRepository.save(defaultCompany);
            logger.info("Default company created: {}", defaultCompany.getCode());
        }
    }
}
