package com.econovafx.modules.core.repository;

import com.econovafx.modules.core.model.SystemConfiguration;
import io.avaje.inject.Component;
import io.ebean.Database;
import io.ebean.ExpressionList;

import java.util.Optional;

/**
 * Repositorio para gestión de configuración del sistema.
 */
@Component
public class SystemConfigRepository {

    private final Database database;

    public SystemConfigRepository(Database database) {
        this.database = database;
    }

    /**
     * Obtiene la configuración actual del sistema.
     * Solo debe existir un registro de configuración.
     */
    public Optional<SystemConfiguration> getCurrent() {
        return database.find(SystemConfiguration.class).findOneOrEmpty();
    }

    /**
     * Guarda o actualiza la configuración del sistema.
     */
    public SystemConfiguration save(SystemConfiguration config) {
        if (config.getId() == null) {
            // Verificar si ya existe una configuración
            Optional<SystemConfiguration> existing = getCurrent();
            if (existing.isPresent()) {
                // Actualizar la existente
                config.setId(existing.get().getId());
            }
        }
        database.save(config);
        return config;
    }

    /**
     * Returns the stored configuration, creating it with the defaults when absent.
     */
    public SystemConfiguration initializeDefaults() {
        return getCurrent().orElseGet(() -> save(buildDefaults()));
    }

    /**
     * Overwrites the stored configuration with the defaults, keeping the single
     * row. It used to delegate to {@link #initializeDefaults()}, which returns
     * the existing row untouched, so a reset silently did nothing.
     */
    public SystemConfiguration resetToDefaults() {
        SystemConfiguration defaults = buildDefaults();
        Optional<SystemConfiguration> existing = getCurrent();
        if (existing.isEmpty()) {
            return save(defaults);
        }
        // Carry the row identity and its optimistic-lock version and force an
        // UPDATE: a freshly built bean is "new" to Ebean even with an id, so
        // save() would insert a duplicate row and hit the primary key.
        defaults.setId(existing.get().getId());
        defaults.setVersion(existing.get().getVersion());
        database.update(defaults);
        return defaults;
    }

    /**
     * Configuration a fresh installation starts with.
     */
    private SystemConfiguration buildDefaults() {
        SystemConfiguration defaults = new SystemConfiguration();
        defaults.setEntityName("Entidad Demo");
        defaults.setBaseCurrency("CUP");
        defaults.setAccountingPlan("Normalizado");
        defaults.setFiscalYearStartMonth(1);
        defaults.setFiscalYearEndMonth(12);
        defaults.setRegimeType("MONO");
        defaults.setPasswordMinLength(6);
        defaults.setPasswordRequireUppercase(false);
        defaults.setPasswordRequireNumbers(false);
        defaults.setPasswordExpirationDays(90);
        defaults.setMaxLoginAttempts(5);
        defaults.setSessionTimeoutMinutes(30);
        defaults.setAuditEnabled(true);
        defaults.setAuditRetentionYears(5);
        defaults.setAuditLogChanges(true);
        defaults.setIncludeEntityLogo(true);
        defaults.setAutoBackupEnabled(false);
        defaults.setBackupFrequencyDays(7);
        defaults.setAllowNegativeInventory(false);
        defaults.setInventoryValuationMethod("PROMEDIO_PONDERADO");
        defaults.setDecimalPrecision(2);
        defaults.setTimeZone("America/Havana");
        defaults.setLocale("es_CU");
        
        // Configuración de diferencias cambiarias
        defaults.setExchangeGainAccountCode("499-001");
        defaults.setExchangeLossAccountCode("599-001");
        defaults.setExchangeReceivableAccountCode("106-001");
        defaults.setExchangePayableAccountCode("201-001");

        return defaults;
    }

    /**
     * Verifica si la configuración ha sido inicializada.
     */
    public boolean isInitialized() {
        return getCurrent().isPresent();
    }
}
