package com.exortions.database.database.schema;

import com.exortions.database.database.annotations.ColumnType;
import com.exortions.database.utils.Logger;
import lombok.AllArgsConstructor;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

@AllArgsConstructor
public final class SchemaMigrator {

    private final DataSource ds;
    private final SchemaRegistry registry;

    public void migrate() {
        Logger.info("Schema Migrator", "Starting schema migration...");

        boolean autoDropTables = false;

        for (SchemaRegistry.TableMeta tm : registry.allTables()) {
            if (autoDropTables) {
                try (Connection conn = ds.getConnection(); Statement stmt = conn.createStatement()) {
                    stmt.executeUpdate("DROP TABLE IF EXISTS " + tm.tableName);
                    Logger.warn("Schema Migrator", "Dropped table: " + tm.tableName + " (dev mode)");
                } catch (SQLException ex) {
                    Logger.error("Schema Migrator", "Failed to drop table " + tm.tableName, ex);
                }
            }

            ensureTable(tm);
            ensureColumns(tm);
        }

        Logger.info("Schema Migrator", "Schema migration completed.");
    }

    private void ensureTable(SchemaRegistry.TableMeta tm) {
        try (Connection c = ds.getConnection()) {
            if (!tableExists(c, tm.tableName)) {
                String create = buildCreateTableSQL(tm);
                try (Statement st = c.createStatement()) {
                    st.execute(create);
                }
            }
        } catch (SQLException ex) {
            Logger.error("Schema Migrator", "Schema migration failed (table): " + tm.tableName, ex);
        }
    }

    private void ensureColumns(SchemaRegistry.TableMeta tm) {
        try (Connection c = ds.getConnection()) {
            Map<String, DbColumn> existing = readExistingColumns(c, tm.tableName);

            Set<String> existingLower = new HashSet<>();
            for (String key : existing.keySet()) {
                existingLower.add(key.toLowerCase(Locale.ROOT));
            }

            for (SchemaRegistry.ColumnMeta cm : tm.columnsByName.values()) {
                if (!existingLower.contains(cm.name.toLowerCase(Locale.ROOT))) {
                    String alter = "ALTER TABLE `" + tm.tableName + "` ADD COLUMN " + columnDDL(cm) + ";";
                    try (Statement st = c.createStatement()) {
                        st.execute(alter);
                        Logger.info("Schema Migrator", "Added missing column " + cm.name + " to " + tm.tableName);
                    } catch (SQLException ex) {
                        Logger.error("Schema Migrator", "Failed to add column " + cm.name + " to " + tm.tableName, ex);
                    }
                } else {
                    // Optional future: compare data types and ALTER if mismatched
                }
            }

            for (SchemaRegistry.ColumnMeta cm : tm.columnsByName.values()) {
                if (cm.unique && !isUniqueIndexPresent(c, tm.tableName, cm.name)) {
                    String idx = "ALTER TABLE `" + tm.tableName + "` ADD UNIQUE INDEX `ux_" +
                            tm.tableName + "_" + cm.name + "`(`" + cm.name + "`);";
                    try (Statement st = c.createStatement()) {
                        st.execute(idx);
                        Logger.info("Schema Migrator", "Added unique index on " + tm.tableName + "." + cm.name);
                    } catch (SQLException ex) {
                        Logger.error("Schema Migrator", "Failed to add unique index on " + tm.tableName + "." + cm.name, ex);
                    }
                }
            }
        } catch (SQLException ex) {
            Logger.error("Schema Migrator", "Schema migration failed (columns): " + tm.tableName, ex);
        }
    }

    private boolean tableExists(Connection c, String table) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?")) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    private Map<String, DbColumn> readExistingColumns(Connection c, String table) throws SQLException {
        Map<String, DbColumn> map = new HashMap<>();

        String sql = """
        SELECT COLUMN_NAME, DATA_TYPE, IS_NULLABLE
        FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
    """;

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String name = rs.getString("COLUMN_NAME");
                    String type = rs.getString("DATA_TYPE");
                    boolean nullable = "YES".equalsIgnoreCase(rs.getString("IS_NULLABLE"));

                    // normalize case for safer comparison
                    map.put(name.toLowerCase(Locale.ROOT), new DbColumn(name, type, nullable));
                }
            }
        }

        Logger.debug("Schema Migrator",
                "Found " + map.size() + " existing columns in table " + table + ": " + map.keySet());

        return map;
    }

    private boolean isUniqueIndexPresent(Connection c, String table, String col) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SHOW INDEX FROM `" + table + "` WHERE Column_name = ? AND Non_unique = 0")) {
            ps.setString(1, col);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    private String buildCreateTableSQL(SchemaRegistry.TableMeta tm) {
        StringBuilder sb = new StringBuilder("CREATE TABLE IF NOT EXISTS `").append(tm.tableName).append("` (");
        List<String> parts = new ArrayList<>();
        String pk = null;

        for (SchemaRegistry.ColumnMeta cm : tm.columnsByName.values()) {
            parts.add(columnDDL(cm));
            if (cm.id) pk = cm.name;
        }
        if (pk == null) throw new IllegalStateException("No @Id in " + tm.tableName);
        parts.add("PRIMARY KEY (`" + pk + "`)");

        sb.append(String.join(", ", parts)).append(") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;");
        return sb.toString();
    }

    private String columnDDL(SchemaRegistry.ColumnMeta cm) {
        String baseType = switch (cm.type) {
            case VARCHAR, AUTO -> "VARCHAR(" + cm.length + ")";
            case INT -> "INT";
            case BIGINT -> "BIGINT";
            case DOUBLE -> "DOUBLE";
            case BOOLEAN -> "TINYINT(1)";
            case JSON -> "JSON";
            case BINARY_UUID -> "BINARY(16)";
        };
        StringBuilder sb = new StringBuilder("`").append(cm.name).append("` ").append(baseType);
        if (cm.id) {
            sb.append(" NOT NULL");
        } else {
            sb.append(cm.nullable ? " NULL" : " NOT NULL");
        }
        if (!cm.defaultValue.isBlank() && cm.type != ColumnType.JSON) {
            sb.append(" DEFAULT ").append(defaultLiteral(cm));
        }
        return sb.toString();
    }

    private String defaultLiteral(SchemaRegistry.ColumnMeta cm) {
        return switch (cm.type) {
            case INT, BIGINT, DOUBLE, BOOLEAN -> cm.defaultValue;
            default -> "'" + cm.defaultValue.replace("'", "''") + "'";
        };
    }

    private record DbColumn(String name, String dataType, boolean nullable) { }


}
