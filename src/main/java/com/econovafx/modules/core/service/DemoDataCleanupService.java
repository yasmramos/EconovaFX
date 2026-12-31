package com.econovafx.modules.core.service;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.BusinessUnitRepository;
import com.econovafx.modules.core.repository.CompanyRepository;
import com.econovafx.modules.core.repository.DemoDataCleanupRepository;
import com.econovafx.modules.core.repository.UserRepository;
import com.econovafx.modules.core.security.PasswordService;
import io.ebean.annotation.Transactional;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/**
 * Removes the old demo company and its default administrator from installations
 * created before the first-run assistant existed.
 *
 * <p>The cleanup is deliberately narrow: it only touches a company whose code
 * or name is the known demo one, only when its administrator still uses one of
 * the two historical demo passwords, and only when no other user belongs to it.
 * A company whose demo password was changed is left untouched.</p>
 */
@Singleton
public class DemoDataCleanupService {

    private static final Logger logger = LoggerFactory.getLogger(DemoDataCleanupService.class);

    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final BusinessUnitRepository businessUnitRepository;
    private final CompanyService companyService;
    private final PasswordService passwordService;
    private final DemoDataCleanupRepository cleanupRepository;

    @Inject
    public DemoDataCleanupService(CompanyRepository companyRepository,
                                  UserRepository userRepository,
                                  BusinessUnitRepository businessUnitRepository,
                                  CompanyService companyService,
                                  PasswordService passwordService,
                                  DemoDataCleanupRepository cleanupRepository) {
        this.companyRepository = companyRepository;
        this.userRepository = userRepository;
        this.businessUnitRepository = businessUnitRepository;
        this.companyService = companyService;
        this.passwordService = passwordService;
        this.cleanupRepository = cleanupRepository;
    }

    @Transactional
    public void cleanupIfNeeded() {
        Optional<Company> demoCompany = findDemoCompany();
        if (demoCompany.isEmpty()) {
            return;
        }

        Company company = demoCompany.get();
        if (company.getId() == null) {
            return;
        }
        List<User> users = userRepository.findAll();
        List<User> companyUsers = users.stream()
                .filter(user -> user.getCompany() != null
                        && company.getId().equals(user.getCompany().getId()))
                .toList();

        if (companyUsers.size() != 1) {
            logger.info("Demo company {} has {} users; leaving it untouched",
                    company.getCode(), companyUsers.size());
            return;
        }

        User admin = companyUsers.get(0);
        if (!isDemoAdmin(admin)) {
            logger.info("Demo company {} has a non-default administrator; leaving it untouched",
                    company.getCode());
            return;
        }

        businessUnitRepository.findAllByCompanyId(company.getId())
                .forEach(unit -> businessUnitRepository.delete(unit.getId()));
        cleanupRepository.detachExchangeRatesCreatedBy(admin.getId());
        cleanupRepository.detachWarehousesManagedBy(admin.getId());
        cleanupRepository.deleteCompanyAccessLinks(admin.getId(), company.getId());
        userRepository.delete(admin);
        companyService.delete(company.getId());
        logger.info("Removed demo company {} and demo user {}", company.getCode(), admin.getUsername());
    }

    private Optional<Company> findDemoCompany() {
        Optional<Company> byCode = companyRepository.findByCode("DEMO");
        if (byCode.isPresent()) {
            return byCode;
        }
        byCode = companyRepository.findByCode("DEMO001");
        if (byCode.isPresent()) {
            return byCode;
        }
        return companyRepository.findAll().stream()
                .filter(company -> "Empresa Demo".equalsIgnoreCase(company.getName())
                        || "Demo Company".equalsIgnoreCase(company.getName()))
                .findFirst();
    }

    private boolean isDemoAdmin(User user) {
        boolean knownLogin = "admin".equalsIgnoreCase(user.getUsername())
                || "admin@econovafx.com".equalsIgnoreCase(user.getEmail());
        if (!knownLogin || user.getPassword() == null) {
            return false;
        }
        return passwordService.checkPassword("admin123", user.getPassword())
                || passwordService.checkPassword("admin", user.getPassword());
    }
}
