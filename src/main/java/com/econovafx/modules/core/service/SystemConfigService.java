package com.econovafx.modules.core.service;

import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.core.model.AuditLog;
import com.econovafx.modules.core.model.SystemConfiguration;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.SystemConfigRepository;
import io.avaje.inject.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Servicio para gestión de configuración del sistema.
 * Integra Avaje Config con valores persistentes en base de datos.
 */
@Component
public class SystemConfigService {

    private static final Logger logger = LoggerFactory.getLogger(SystemConfigService.class);

    /** Entity type the configuration changes are audited under. */
    static final String AUDIT_ENTITY = "SystemConfiguration";

    private final SystemConfigRepository repository;
    private final AuditService auditService;
    private final UserContext userContext;

    public SystemConfigService(SystemConfigRepository repository, AuditService auditService,
                               UserContext userContext) {
        this.repository = repository;
        this.auditService = auditService;
        this.userContext = userContext;
    }

    /**
     * Obtiene la configuración actual del sistema.
     * Si no existe, inicializa con valores por defecto.
     */
    public SystemConfiguration getCurrentConfig() {
        Optional<SystemConfiguration> config = repository.getCurrent();
        if (config.isEmpty()) {
            logger.info("Inicializando configuración del sistema con valores por defecto");
            return repository.initializeDefaults();
        }
        return config.get();
    }

    /**
     * Guarda la configuración del sistema.
     * @param config La configuración a guardar
     * @return La configuración guardada
     */
    public SystemConfiguration saveConfig(SystemConfiguration config) {
        logger.info("Guardando configuración del sistema");
        validateConfig(config);
        SystemConfiguration previous = repository.getCurrent().orElse(null);
        SystemConfiguration saved = repository.save(config);
        auditChange(previous, saved, "Cambio de configuración del sistema");
        return saved;
    }

    /**
     * Valida la configuración antes de guardarla.
     * @param config Configuración a validar
     * @throws IllegalArgumentException si la configuración es inválida
     */
    private void validateConfig(SystemConfiguration config) {
        if (config.getEntityName() == null || config.getEntityName().trim().isEmpty()) {
            throw new IllegalArgumentException("El nombre de la entidad es obligatorio");
        }

        if (config.getBaseCurrency() == null || config.getBaseCurrency().trim().isEmpty()) {
            throw new IllegalArgumentException("La moneda base es obligatoria");
        }

        if (config.getFiscalYearStartMonth() < 1 || config.getFiscalYearStartMonth() > 12) {
            throw new IllegalArgumentException("El mes de inicio del ejercicio fiscal debe estar entre 1 y 12");
        }

        if (config.getFiscalYearEndMonth() < 1 || config.getFiscalYearEndMonth() > 12) {
            throw new IllegalArgumentException("El mes de fin del ejercicio fiscal debe estar entre 1 y 12");
        }

        if (config.getFiscalYearStartMonth() >= config.getFiscalYearEndMonth()) {
            logger.warn("El mes de inicio ({}) es mayor o igual al mes de fin ({})", 
                config.getFiscalYearStartMonth(), config.getFiscalYearEndMonth());
        }

        if (config.getPasswordMinLength() < 4) {
            throw new IllegalArgumentException("La longitud mínima de contraseña debe ser al menos 4");
        }

        if (config.getMaxLoginAttempts() < 1) {
            throw new IllegalArgumentException("Los intentos máximos de login deben ser al menos 1");
        }

        if (config.getSessionTimeoutMinutes() < 5) {
            throw new IllegalArgumentException("El timeout de sesión debe ser al menos 5 minutos");
        }

        if (config.getAuditRetentionYears() < 1) {
            throw new IllegalArgumentException("Los años de retención de auditoría deben ser al menos 1");
        }

        if (config.getDecimalPrecision() < 0 || config.getDecimalPrecision() > 10) {
            throw new IllegalArgumentException("La precisión decimal debe estar entre 0 y 10");
        }

        // Validar método de valoración de inventario
        String valuationMethod = config.getInventoryValuationMethod();
        if (!"PEPS".equals(valuationMethod) && !"PROMEDIO_PONDERADO".equals(valuationMethod)) {
            throw new IllegalArgumentException("El método de valoración debe ser PEPS o PROMEDIO_PONDERADO");
        }

        // Validar tipo de régimen
        String regimeType = config.getRegimeType();
        if (!"MONO".equals(regimeType) && !"MULTI".equals(regimeType)) {
            throw new IllegalArgumentException("El tipo de régimen debe ser MONO o MULTI");
        }
    }

    /**
     * Verifica si la configuración ha sido inicializada.
     */
    public boolean isInitialized() {
        return repository.isInitialized();
    }

    /**
     * Obtiene un valor específico de configuración.
     * @param key Clave del valor (usando reflexión para obtener el campo)
     * @return El valor configurado o null si no existe
     */
    public Object getConfigValue(String key) {
        SystemConfiguration config = getCurrentConfig();
        
        // Mapeo manual de claves comunes
        return switch (key) {
            case "entityName" -> config.getEntityName();
            case "entityNIF" -> config.getEntityNIF();
            case "baseCurrency" -> config.getBaseCurrency();
            case "accountingPlan" -> config.getAccountingPlan();
            case "fiscalYearStartMonth" -> config.getFiscalYearStartMonth();
            case "fiscalYearEndMonth" -> config.getFiscalYearEndMonth();
            case "regimeType" -> config.getRegimeType();
            case "passwordMinLength" -> config.getPasswordMinLength();
            case "auditEnabled" -> config.getAuditEnabled();
            case "inventoryValuationMethod" -> config.getInventoryValuationMethod();
            case "decimalPrecision" -> config.getDecimalPrecision();
            case "timeZone" -> config.getTimeZone();
            case "locale" -> config.getLocale();
            default -> null;
        };
    }

    /**
     * Reinicia la configuración a valores por defecto.
     * @return La configuración reinicializada
     */
    public SystemConfiguration resetToDefaults() {
        logger.warn("Reiniciando configuración del sistema a valores por defecto");
        SystemConfiguration previous = repository.getCurrent().orElse(null);
        SystemConfiguration defaults = repository.resetToDefaults();
        auditChange(previous, defaults, "Configuración del sistema reiniciada a valores por defecto");
        return defaults;
    }

    /**
     * Records the fields the save actually changed in the audit trail. The entity
     * data, the backup destination and the session policy leave no other trace,
     * and Resolution 340 asks for a history of who changed them.
     */
    private void auditChange(SystemConfiguration before, SystemConfiguration after, String description) {
        Map<String, Object> oldValues = new LinkedHashMap<>();
        Map<String, Object> newValues = new LinkedHashMap<>();

        change(oldValues, newValues, "entityName",
                before == null ? null : before.getEntityName(), after.getEntityName());
        change(oldValues, newValues, "entityNIF",
                before == null ? null : before.getEntityNIF(), after.getEntityNIF());
        change(oldValues, newValues, "baseCurrency",
                before == null ? null : before.getBaseCurrency(), after.getBaseCurrency());
        change(oldValues, newValues, "fiscalYearStartMonth",
                before == null ? null : before.getFiscalYearStartMonth(), after.getFiscalYearStartMonth());
        change(oldValues, newValues, "fiscalYearEndMonth",
                before == null ? null : before.getFiscalYearEndMonth(), after.getFiscalYearEndMonth());
        change(oldValues, newValues, "regimeType",
                before == null ? null : before.getRegimeType(), after.getRegimeType());
        change(oldValues, newValues, "inventoryValuationMethod",
                before == null ? null : before.getInventoryValuationMethod(),
                after.getInventoryValuationMethod());
        change(oldValues, newValues, "allowNegativeInventory",
                before == null ? null : before.getAllowNegativeInventory(), after.getAllowNegativeInventory());
        change(oldValues, newValues, "autoBackupEnabled",
                before == null ? null : before.getAutoBackupEnabled(), after.getAutoBackupEnabled());
        change(oldValues, newValues, "backupPath",
                before == null ? null : before.getBackupPath(), after.getBackupPath());
        change(oldValues, newValues, "backupFrequencyDays",
                before == null ? null : before.getBackupFrequencyDays(), after.getBackupFrequencyDays());
        change(oldValues, newValues, "passwordMinLength",
                before == null ? null : before.getPasswordMinLength(), after.getPasswordMinLength());
        change(oldValues, newValues, "passwordExpirationDays",
                before == null ? null : before.getPasswordExpirationDays(), after.getPasswordExpirationDays());
        change(oldValues, newValues, "maxLoginAttempts",
                before == null ? null : before.getMaxLoginAttempts(), after.getMaxLoginAttempts());
        change(oldValues, newValues, "sessionTimeoutMinutes",
                before == null ? null : before.getSessionTimeoutMinutes(), after.getSessionTimeoutMinutes());
        change(oldValues, newValues, "auditEnabled",
                before == null ? null : before.getAuditEnabled(), after.getAuditEnabled());
        change(oldValues, newValues, "auditRetentionYears",
                before == null ? null : before.getAuditRetentionYears(), after.getAuditRetentionYears());
        change(oldValues, newValues, "locale",
                before == null ? null : before.getLocale(), after.getLocale());
        change(oldValues, newValues, "timeZone",
                before == null ? null : before.getTimeZone(), after.getTimeZone());

        if (newValues.isEmpty()) {
            return;
        }

        try {
            auditService.logWithValues(username(), AuditLog.OperationType.CONFIG_CHANGE, AUDIT_ENTITY,
                    after.getId(), description, toJson(oldValues), toJson(newValues));
        } catch (RuntimeException failure) {
            // The row is already stored. A broken audit trail is a problem worth
            // logging, but it must not report the saved configuration as failed.
            logger.error("No se pudo registrar el cambio de configuración en auditoría", failure);
        }
    }

    private static void change(Map<String, Object> oldValues, Map<String, Object> newValues,
                               String field, Object before, Object after) {
        if (Objects.equals(before, after)) {
            return;
        }
        oldValues.put(field, before);
        newValues.put(field, after);
    }

    private static String toJson(Map<String, Object> values) {
        StringBuilder json = new StringBuilder("{");
        values.forEach((field, value) -> {
            if (json.length() > 1) {
                json.append(',');
            }
            json.append('"').append(field).append("\":");
            if (value == null) {
                json.append("null");
            } else if (value instanceof Number || value instanceof Boolean) {
                json.append(value);
            } else {
                json.append('"')
                        .append(String.valueOf(value).replace("\\", "\\\\").replace("\"", "\\\""))
                        .append('"');
            }
        });
        return json.append('}').toString();
    }

    private String username() {
        User user = userContext.getCurrentUser();
        return user == null ? "system" : user.getUsername();
    }
}
