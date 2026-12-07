package com.econovafx.modules.core.service;

import com.econovafx.modules.core.config.DatabaseSeeder;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.CompanyRepository;
import com.econovafx.modules.core.repository.UserRepository;
import com.econovafx.modules.core.security.PasswordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FirstRunServiceTest {

    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CompanyService companyService;
    @Mock
    private PasswordService passwordService;
    @Mock
    private DatabaseSeeder databaseSeeder;

    private FirstRunService service;

    @BeforeEach
    void setUp() {
        service = new FirstRunService(companyRepository, userRepository, companyService,
                passwordService, databaseSeeder);
    }

    @Test
    void needsSetupWhenThereAreNoCompanies() {
        when(companyRepository.findAll()).thenReturn(List.of());

        assertTrue(service.needsSetup());
    }

    @Test
    void needsSetupWhenThereAreCompaniesButNoUsers() {
        when(companyRepository.findAll()).thenReturn(List.of(new Company()));
        when(userRepository.findAll()).thenReturn(List.of());

        assertTrue(service.needsSetup());
    }

    @Test
    void doesNotNeedSetupWhenCompanyAndUserExist() {
        when(companyRepository.findAll()).thenReturn(List.of(new Company()));
        when(userRepository.findAll()).thenReturn(List.of(new User()));

        assertFalse(service.needsSetup());
    }

    @Test
    void createsCompanyAdminAndSeedsReferenceData() {
        Company company = new Company();
        company.setName("Acme");
        company.setCode("ACME");

        Company savedCompany = new Company();
        savedCompany.setId(7L);
        savedCompany.setName("Acme");
        savedCompany.setCode("ACME");

        User admin = new User("admin", "admin@acme.test", "Admin Acme");

        when(companyRepository.findByCode("ACME")).thenReturn(java.util.Optional.empty());
        when(companyService.save(company)).thenReturn(savedCompany);
        when(userRepository.existsByUsername("admin")).thenReturn(false);
        when(userRepository.existsByEmail("admin@acme.test")).thenReturn(false);
        when(passwordService.hashPassword("secret1")).thenReturn("hashed");

        service.createInitialSetup(company, admin, "secret1");

        assertEquals("hashed", admin.getPassword());
        assertEquals(User.UserRole.ADMIN, admin.getRole());
        assertEquals("ACTIVE", admin.getStatus());
        assertTrue(admin.getIsActive());
        assertEquals(savedCompany, admin.getCompany());
        assertTrue(admin.getAccessibleCompanies().contains(savedCompany));
        verify(userRepository).save(admin);
        verify(databaseSeeder).seedTenantData(savedCompany);
    }

    @Test
    void rejectsDuplicateUsername() {
        Company company = new Company();
        company.setId(1L);
        User admin = new User("admin", "admin@acme.test", "Admin Acme");
        when(userRepository.existsByUsername("admin")).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> service.createInitialSetup(company, admin, "secret1"));
        verify(companyService, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void rejectsShortPassword() {
        Company company = new Company();
        company.setId(1L);
        User admin = new User("admin", "admin@acme.test", "Admin Acme");

        assertThrows(IllegalArgumentException.class,
                () -> service.createInitialSetup(company, admin, "123"));
        verify(userRepository, never()).save(any());
    }
}
