package com.econovafx.modules.core.service.backup;

import io.ebean.DB;
import io.ebean.Database;
import io.ebean.Transaction;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

import com.econovafx.modules.core.config.TenantContext;
import com.econovafx.modules.core.config.DatabaseConfig;

/**
 * Internal service that backs up and restores the data of one tenant.
 * It exposes no REST endpoint and no CLI command; the system calls it directly.
 */
@Singleton
public class TenantBackupService {

    private static final Logger log = LoggerFactory.getLogger(TenantBackupService.class);
    private static final String BACKUP_DIR = System.getProperty("user.home") + "/econova_backups";

    /**
     * Writes a full backup of the tenant in context as a SQL script with one
     * INSERT per row of every tenant table.
     * 
     * @return absolute path of the generated backup file
     * @throws IOException when the file cannot be written
     * @throws SQLException when the database cannot be read
     */
    public String backupCurrentTenant() throws IOException, SQLException {
        return backupCurrentTenant(Paths.get(BACKUP_DIR));
    }

    /**
     * Writes a full backup of the tenant in context into the given
     * directorio indicado, creandolo si no existe.
     *
     * @param directory directorio de destino (por ejemplo, la ruta configurada
     *                  (the system settings)
     * @return absolute path of the generated backup file
     */
    public String backupCurrentTenant(Path directory) throws IOException, SQLException {
        Long tenantId = getCurrentTenantId();
        if (tenantId == null) {
            throw new IllegalStateException("No hay tenant activo en el contexto para realizar backup");
        }

        Path backupPath = directory;
        if (!Files.exists(backupPath)) {
            Files.createDirectories(backupPath);
        }

        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String fileName = "backup_" + tenantId + "_" + timestamp + ".sql";
        Path fullPath = backupPath.resolve(fileName);

        log.info("Iniciando backup del tenant: {} en {}", tenantId, fullPath);

        // DataSource of the tenant in context
        DataSource ds = DatabaseConfig.getTenantDataSource(tenantId);
        
        try (BufferedWriter writer = Files.newBufferedWriter(fullPath)) {
            writeHeader(writer, tenantId.toString());
            
            try (Connection conn = ds.getConnection()) {
                // List the tables (adjust per PostgreSQL/MySQL)
                List<String> tables = getTenantTables(conn);
                
                for (String table : tables) {
                    log.debug("Exportando tabla: {}", table);
                    exportTableData(conn, writer, table);
                }
            }
        }

        log.info("Backup completado exitosamente: {}", fullPath);
        return fullPath.toString();
    }

    /**
     * Restaura datos desde un archivo de backup al tenant actual en contexto.
     * Runs the SQL script inside one transaction.
     * 
     * @param backupFilePath SQL file to restore
     * @throws IOException si no se encuentra el archivo
     * @throws SQLException when the script fails
     */
    public void restoreCurrentTenant(String backupFilePath) throws IOException, SQLException {
        Long tenantId = getCurrentTenantId();
        if (tenantId == null) {
            throw new IllegalStateException("No hay tenant activo en el contexto para realizar restore");
        }

        Path filePath = Paths.get(backupFilePath);
        if (!Files.exists(filePath)) {
            throw new FileNotFoundException("Archivo de backup no encontrado: " + backupFilePath);
        }

        log.warn("Iniciando RESTAURE del tenant: {} desde {}", tenantId, backupFilePath);
        log.warn("ADVERTENCIA: Esta operación puede sobreescribir datos existentes");

        // DataSource of the tenant in context
        Database db = DatabaseConfig.getTenantDatabase();
        DataSource ds = db.dataSource();
        
        // One single large transaction
        try (Transaction transaction = db.beginTransaction()) {
            try (Connection conn = ds.getConnection()) {
                // Deshabilitar temporalmente constraints si es necesario
                disableConstraints(conn);
                
                try (BufferedReader reader = Files.newBufferedReader(filePath)) {
                    String line;
                    StringBuilder sqlBuffer = new StringBuilder();
                    
                    while ((line = reader.readLine()) != null) {
                        // Skip comments and blank lines
                        if (line.trim().isEmpty() || line.trim().startsWith("--")) {
                            continue;
                        }
                        
                        sqlBuffer.append(line).append("\n");
                        
                        // Ejecutar cuando encontramos punto y coma (fin de statement)
                        if (line.trim().endsWith(";")) {
                            String sql = sqlBuffer.toString().trim();
                            if (!sql.isEmpty()) {
                                try (var stmt = conn.createStatement()) {
                                    stmt.execute(sql);
                                } catch (SQLException e) {
                                    log.error("Error ejecutando SQL: {}", sql, e);
                                    throw e;
                                }
                            }
                            sqlBuffer.setLength(0);
                        }
                    }
                }
                
                // Restaurar constraints
                enableConstraints(conn);
            }
            transaction.commit();
        }

        log.info("Restore completado exitosamente para tenant: {}", tenantId);
    }

    /**
     * Lists the backups available for one tenant.
     * 
     * @param tenantId tenant id
     * @return Lista de rutas absolutas a archivos de backup
     */
    public List<String> listBackupsForTenant(Long tenantId) {
        return listBackups(Paths.get(BACKUP_DIR), tenantId);
    }

    /**
     * Lists the backups of one tenant inside the given directory.
     *
     * @param directory directorio a inspeccionar
     * @param tenantId  tenant id
     * @return Lista de rutas absolutas a archivos de backup, ordenadas de la mas
     *         reciente a la mas antigua
     */
    public List<String> listBackups(Path directory, Long tenantId) {
        List<String> backups = new ArrayList<>();
        Path backupDir = directory;

        if (tenantId == null || !Files.exists(backupDir)) {
            return backups;
        }

        try (var stream = Files.list(backupDir)) {
            stream.filter(path -> path.getFileName().toString().startsWith("backup_" + tenantId + "_"))
                  .filter(path -> path.getFileName().toString().endsWith(".sql"))
                  .forEach(path -> backups.add(path.toString()));
        } catch (IOException e) {
            log.error("Error listando backups para tenant: {}", tenantId, e);
        }

        // The file name carries a yyyyMMdd_HHmmss stamp, so reverse
        // lexicographic order leaves the newest copy first.
        backups.sort(java.util.Comparator.reverseOrder());
        return backups;
    }

    /**
     * Default directory the service writes the copies to.
     */
    public Path defaultDirectory() {
        return Paths.get(BACKUP_DIR);
    }

    // Private helpers

    private Long getCurrentTenantId() {
        // Direct call to the static TenantContext accessor, no reflection
        return TenantContext.getCurrentTenantId();
    }

    private void writeHeader(BufferedWriter writer, String tenantId) throws IOException {
        writer.write("-- Backup generado por EconovaFX\n");
        writer.write("-- Tenant: " + tenantId + "\n");
        writer.write("-- Fecha: " + LocalDateTime.now() + "\n");
        writer.write("-- ===========================================\n\n");
    }

    private List<String> getTenantTables(Connection conn) throws SQLException {
        List<String> tables = new ArrayList<>();
        var metadata = conn.getMetaData();
        
        // Every table of the current catalog
        try (var rs = metadata.getTables(null, null, "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                String tableName = rs.getString("TABLE_NAME");
                // Skip system and migration tables
                if (!tableName.startsWith("flyway_") && !tableName.equals("db_migration")) {
                    tables.add(tableName);
                }
            }
        }
        
        return tables;
    }

    private void exportTableData(Connection conn, BufferedWriter writer, String tableName) 
            throws SQLException, IOException {
        
        // Build the SELECT that reads every row of the table
        // TenantMode.DB has no tenant_id column: every tenant owns its database
        String selectSql = "SELECT * FROM " + tableName;
        
        try (var stmt = conn.prepareStatement(selectSql)) {
            try (var rs = stmt.executeQuery()) {
                var rsmd = rs.getMetaData();
                int columnCount = rsmd.getColumnCount();
                
                // Write the table name as a comment
                writer.write("-- Datos de la tabla: " + tableName + "\n");
                
                while (rs.next()) {
                    StringBuilder insertSql = new StringBuilder();
                    insertSql.append("INSERT INTO ").append(tableName).append(" (");
                    
                    // Nombres de columnas
                    for (int i = 1; i <= columnCount; i++) {
                        if (i > 1) insertSql.append(", ");
                        insertSql.append(rsmd.getColumnName(i));
                    }
                    
                    insertSql.append(") VALUES (");
                    
                    // Valores
                    for (int i = 1; i <= columnCount; i++) {
                        if (i > 1) insertSql.append(", ");
                        
                        Object value = rs.getObject(i);
                        if (value == null) {
                            insertSql.append("NULL");
                        } else if (value instanceof String || 
                                   value instanceof java.sql.Date || 
                                   value instanceof java.sql.Timestamp) {
                            // Escape single quotes in strings
                            String escaped = value.toString().replace("'", "''");
                            insertSql.append("'").append(escaped).append("'");
                        } else if (value instanceof Boolean) {
                            insertSql.append(value.toString());
                        } else {
                            insertSql.append(value.toString());
                        }
                    }
                    
                    insertSql.append(");\n");
                    writer.write(insertSql.toString());
                }
                
                writer.write("\n");
            }
        }
    }

    private void disableConstraints(Connection conn) throws SQLException {
        // H2 implementation (the default engine)
        // H2 no soporta SET CONSTRAINTS ALL DEFERRED como PostgreSQL
        // Syntax compatible with H2
        try (var stmt = conn.createStatement()) {
            // H2 can disable constraints only with different syntax, so the
            // restore tolerates failures instead.
            stmt.execute("SET REFERENTIAL_INTEGRITY FALSE");
        } catch (SQLException e) {
            log.debug("No se pudieron deshabilitar constraints (puede ser normal): {}", e.getMessage());
        }
    }

    private void enableConstraints(Connection conn) throws SQLException {
        try (var stmt = conn.createStatement()) {
            stmt.execute("SET REFERENTIAL_INTEGRITY TRUE");
        } catch (SQLException e) {
            log.debug("No se pudieron habilitar constraints: {}", e.getMessage());
        }
    }
}
