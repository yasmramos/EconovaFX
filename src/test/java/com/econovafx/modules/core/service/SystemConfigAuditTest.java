package com.econovafx.modules.core.service;

import com.econovafx.TestDatabaseExtension;
import com.econovafx.modules.core.config.UserContext;
import com.econovafx.modules.core.model.AuditLog;
import com.econovafx.modules.core.model.SystemConfiguration;
import com.econovafx.modules.core.model.User;
import com.econovafx.modules.core.repository.AuditLogRepository;
import com.econovafx.modules.core.repository.SystemConfigRepository;
import io.ebean.DB;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the audit trail of the system configuration, and the reset the trail
 * exposed.
 *
 * <p>{@code AuditLog.OperationType.CONFIG_CHANGE} existed and nothing ever wrote
 * it, so changing the entity data, the backup destination or the session policy
 * left no trace - which is what Resolution 340 asks a system to keep. Writing the
 * trail also showed that "reset to defaults" was a no-op: it delegated to
 * {@code initializeDefaults()}, which returns the stored row untouched.
 */
@ExtendWith(TestDatabaseExtension.class)
class SystemConfigAuditTest {

    private final AuditService auditService =
            new AuditService(new AuditLogRepository(DB.getDefault()));

    private SystemConfigService serviceSignedInAs(String username) {
        UserContext userContext = new UserContext();
        if (username != null) {
            User user = new User();
            user.setUsername(username);
            userContext.setCurrentUser(user);
        }
        return new SystemConfigService(new SystemConfigRepository(DB.getDefault()), auditService,
                userContext);
    }

    /** Saves a valid baseline, so the next save has something to diff against. */
    private void seed(SystemConfigService service, String entityName) {
        SystemConfiguration config = service.getCurrentConfig();
        config.setEntityName(entityName);
        config.setBackupPath("/var/backups/baseline");
        service.saveConfig(config);
    }

    private List<AuditLog> configChanges() {
        return auditService.getAuditLogsByEntityType(SystemConfigService.AUDIT_ENTITY);
    }

    /** Latest entry which mentions {@code marker} in the new values. */
    private AuditLog lastNewValueMentioning(String marker) {
        return configChanges().stream()
                .filter(entry -> entry.getNewValues() != null && entry.getNewValues().contains(marker))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new AssertionError("no audit entry records " + marker));
    }

    @Test
    void savingAChangedSettingRecordsWhoChangedWhat() {
        String marker = "/var/backups/changed-" + System.nanoTime();
        SystemConfigService service = serviceSignedInAs("yasmirez");
        seed(service, "Cooperativa La Palma");

        SystemConfiguration config = service.getCurrentConfig();
        config.setBackupPath(marker);
        service.saveConfig(config);

        AuditLog entry = lastNewValueMentioning(marker);
        assertEquals(AuditLog.OperationType.CONFIG_CHANGE, entry.getOperationType());
        assertEquals("yasmirez", entry.getUsername());
        assertNotNull(entry.getEntityId(), "the entry should point at the configuration row");
        assertEquals("{\"backupPath\":\"/var/backups/baseline\"}", entry.getOldValues());
        assertEquals("{\"backupPath\":\"" + marker + "\"}", entry.getNewValues());
        assertFalse(entry.getNewValues().contains("entityName"),
                "the trail should carry the fields that changed, not the whole row");
    }

    @Test
    void aSaveThatChangesNothingRecordsNothing() {
        SystemConfigService service = serviceSignedInAs("yasmirez");
        seed(service, "Cooperativa La Palma");
        int before = configChanges().size();

        service.saveConfig(service.getCurrentConfig());

        assertEquals(before, configChanges().size(),
                "the screen saves the whole row, so an untouched panel must not pad the trail");
    }

    @Test
    void aSaveWithoutALoggedInUserIsAttributedToTheSystem() {
        String marker = "/var/backups/anonymous-" + System.nanoTime();
        SystemConfigService service = serviceSignedInAs(null);
        seed(service, "Cooperativa La Palma");

        SystemConfiguration config = service.getCurrentConfig();
        config.setBackupPath(marker);
        service.saveConfig(config);

        assertEquals("system", lastNewValueMentioning(marker).getUsername());
    }

    @Test
    void resettingToDefaultsIsAuditedAndReplacesTheRow() {
        String marker = "Reset Marker " + System.nanoTime();
        SystemConfigService service = serviceSignedInAs("yasmirez");
        seed(service, marker);

        service.resetToDefaults();

        assertEquals("Entidad Demo", service.getCurrentConfig().getEntityName());
        assertEquals(1, DB.getDefault().find(SystemConfiguration.class).findCount(),
                "a reset must overwrite the single configuration row, not add another");
        AuditLog entry = configChanges().stream()
                .filter(log -> log.getOldValues() != null && log.getOldValues().contains(marker))
                .reduce((first, second) -> second)
                .orElseThrow(() -> new AssertionError("the reset should be in the audit trail"));
        assertEquals(AuditLog.OperationType.CONFIG_CHANGE, entry.getOperationType());
        assertTrue(entry.getDescription().contains("reiniciada"));
    }

    @Test
    void aBrokenAuditTrailDoesNotReportTheSavedConfigurationAsFailed() {
        AuditService exploding = new AuditService(new AuditLogRepository(DB.getDefault())) {
            @Override
            public void logWithValues(String username, AuditLog.OperationType operationType,
                                      String entityType, Long entityId, String description,
                                      String oldValues, String newValues) {
                throw new IllegalStateException("audit storage is down");
            }
        };
        SystemConfigService service = new SystemConfigService(
                new SystemConfigRepository(DB.getDefault()), exploding, new UserContext());
        seed(service, "Cooperativa La Palma");

        SystemConfiguration config = service.getCurrentConfig();
        config.setSessionTimeoutMinutes(45);

        assertNotNull(service.saveConfig(config), "the row was stored, so the save did not fail");
        assertEquals(45, service.getCurrentConfig().getSessionTimeoutMinutes());
    }
}
