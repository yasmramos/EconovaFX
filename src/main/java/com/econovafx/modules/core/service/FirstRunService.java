package com.econovafx.modules.core.service;

import com.econovafx.modules.core.config.DatabaseSeeder;
import com.econovafx.modules.core.model.Company;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.CompanyRepository;
import com.econovafx.modules.core.repository.UserRepository;
import com.econovafx.modules.core.security.PasswordService;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Creates the first company and administrator of a fresh installation.
 * It replaces the old demo company and admin/admin123 defaults.
 */
@Singleton
public class FirstRunService {

    private static final Logger logger = LoggerFactory.getLogger(FirstRunService.class);

    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final CompanyService companyService;
    private final PasswordService passwordService;
    private final DatabaseSeeder databaseSeeder;

    @Inject
    public FirstRunService(CompanyRepository companyRepository,
                           UserRepository userRepository,
                           CompanyService companyService,
                           PasswordService passwordService,
                           DatabaseSeeder databaseSeeder) {
        this.companyRepository = companyRepository;
        this.userRepository = userRepository;
        this.companyService = companyService;
        this.passwordService = passwordService;
        this.databaseSeeder = databaseSeeder;
    }

    /**
     * A fresh database has no companies or no users. Both cases need the
     * first-run assistant because login is impossible without an administrator.
     */
    public boolean needsSetup() {
        return companyRepository.findAll().isEmpty() || userRepository.findAll().isEmpty();
    }

    public List<Company> getCompanies() {
        return companyRepository.findAll();
    }

    public User createInitialSetup(Company company, User admin, String plainPassword) {
        if (company == null) {
            throw new IllegalArgumentException("Seleccione o cree una empresa.");
        }
        if (admin == null) {
            throw new IllegalArgumentException("Los datos del administrador son obligatorios.");
        }
        if (plainPassword == null || plainPassword.length() < 6) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 6 caracteres.");
        }

        validateAdmin(admin);

        Company targetCompany = company;
        if (targetCompany.getId() == null) {
            validateNewCompany(targetCompany);
            Optional<Company> existing = companyRepository.findByCode(targetCompany.getCode());
            if (existing.isPresent()) {
                throw new IllegalArgumentException("Ya existe una empresa con el código " + targetCompany.getCode() + ".");
            }
            targetCompany = companyService.save(targetCompany);
        }

        admin.setCompany(targetCompany);
        admin.setRole(User.UserRole.ADMIN);
        admin.setStatus("ACTIVE");
        admin.setIsActive(true);
        admin.setPassword(passwordService.hashPassword(plainPassword));
        admin.getAccessibleCompanies().add(targetCompany);
        userRepository.save(admin);

        databaseSeeder.seedTenantData(targetCompany);
        logger.info("First-run setup completed for company {} and user {}",
                targetCompany.getCode(), admin.getUsername());
        return admin;
    }

    private void validateNewCompany(Company company) {
        if (company.getName() == null || company.getName().isBlank()) {
            throw new IllegalArgumentException("El nombre de la empresa es obligatorio.");
        }
        if (company.getCode() == null || company.getCode().isBlank()) {
            throw new IllegalArgumentException("El código de la empresa es obligatorio.");
        }
        String code = company.getCode().trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9_-]{2,20}")) {
            throw new IllegalArgumentException(
                    "El código debe tener entre 2 y 20 caracteres: letras, números, guion o guion bajo.");
        }
        company.setCode(code);
        company.setStatus("ACTIVE");
    }

    private void validateAdmin(User admin) {
        if (admin.getUsername() == null || admin.getUsername().isBlank()) {
            throw new IllegalArgumentException("El nombre de usuario es obligatorio.");
        }
        if (admin.getFullName() == null || admin.getFullName().isBlank()) {
            throw new IllegalArgumentException("El nombre completo es obligatorio.");
        }
        if (admin.getEmail() == null || !admin.getEmail().contains("@")) {
            throw new IllegalArgumentException("Introduzca un correo electrónico válido.");
        }
        if (userRepository.existsByUsername(admin.getUsername().trim())) {
            throw new IllegalArgumentException("Ya existe un usuario con ese nombre de usuario.");
        }
        if (userRepository.existsByEmail(admin.getEmail().trim())) {
            throw new IllegalArgumentException("Ya existe un usuario con ese correo electrónico.");
        }
    }
}
