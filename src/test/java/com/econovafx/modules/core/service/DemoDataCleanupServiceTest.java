package com.econovafx.modules.core.service;

import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.BusinessUnitRepository;
import com.econovafx.modules.core.repository.CompanyRepository;
import com.econovafx.modules.core.repository.DemoDataCleanupRepository;
import com.econovafx.modules.core.repository.UserRepository;
import com.econovafx.modules.core.security.PasswordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemoDataCleanupServiceTest {

    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BusinessUnitRepository businessUnitRepository;
    @Mock
    private CompanyService companyService;
    @Mock
    private PasswordService passwordService;
    @Mock
    private DemoDataCleanupRepository cleanupRepository;

    private DemoDataCleanupService service;

    @BeforeEach
    void setUp() {
        service = new DemoDataCleanupService(companyRepository, userRepository,
                businessUnitRepository, companyService, passwordService, cleanupRepository);
    }

    @Test
    void removesDemoCompanyAndDefaultAdmin() {
        Company demo = company(1L, "DEMO");
        User admin = admin(demo, "admin", "admin@econovafx.com");
        when(companyRepository.findByCode("DEMO")).thenReturn(Optional.of(demo));
        when(userRepository.findAll()).thenReturn(List.of(admin));
        when(passwordService.checkPassword("admin123", "hash")).thenReturn(true);

        service.cleanupIfNeeded();

        verify(cleanupRepository).detachExchangeRatesCreatedBy(admin.getId());
        verify(cleanupRepository).detachWarehousesManagedBy(admin.getId());
        verify(cleanupRepository).deleteCompanyAccessLinks(admin.getId(), 1L);
        verify(userRepository).delete(admin);
        verify(companyService).delete(1L);
    }

    @Test
    void leavesCompanyWhenAdminPasswordWasChanged() {
        Company demo = company(1L, "DEMO");
        User admin = admin(demo, "admin", "admin@econovafx.com");
        when(companyRepository.findByCode("DEMO")).thenReturn(Optional.of(demo));
        when(userRepository.findAll()).thenReturn(List.of(admin));
        when(passwordService.checkPassword("admin123", "hash")).thenReturn(false);
        when(passwordService.checkPassword("admin", "hash")).thenReturn(false);

        service.cleanupIfNeeded();

        verify(cleanupRepository, never()).deleteCompanyAccessLinks(admin.getId(), 1L);
        verify(userRepository, never()).delete(admin);
        verify(companyService, never()).delete(1L);
    }

    @Test
    void leavesCompanyWithMoreThanOneUser() {
        Company demo = company(1L, "DEMO");
        User admin = admin(demo, "admin", "admin@econovafx.com");
        User other = admin(demo, "other", "other@example.com");
        when(companyRepository.findByCode("DEMO")).thenReturn(Optional.of(demo));
        when(userRepository.findAll()).thenReturn(List.of(admin, other));

        service.cleanupIfNeeded();

        verify(cleanupRepository, never()).deleteCompanyAccessLinks(admin.getId(), 1L);
        verify(userRepository, never()).delete(admin);
        verify(companyService, never()).delete(1L);
    }

    private static Company company(Long id, String code) {
        Company company = new Company();
        company.setId(id);
        company.setCode(code);
        company.setName("Empresa Demo");
        return company;
    }

    private static User admin(Company company, String username, String email) {
        User user = new User(username, email, "Administrator");
        user.setId(10L);
        user.setCompany(company);
        user.setPassword("hash");
        return user;
    }
}
