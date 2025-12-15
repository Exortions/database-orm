package com.exortions.database.database.schema;

import com.exortions.database.database.annotations.Column;
import com.exortions.database.database.annotations.ColumnType;
import com.exortions.database.database.annotations.Id;
import com.exortions.database.database.annotations.Table;
import lombok.AllArgsConstructor;

import java.lang.reflect.Field;
import java.util.*;

public class SchemaRegistry {

    @AllArgsConstructor
    public static final class ColumnMeta {
        public final String name;
        public final ColumnType type;
        public final boolean nullable;
        public final boolean unique;
        public final int length;
        public final String defaultValue;
        public final boolean id;
    }

    @AllArgsConstructor
    public static final class TableMeta {
        public final String tableName;
        public final Class<?> clazz;
        public final Field idField;
        public final Map<String, ColumnMeta> columnsByName;
        public final Map<String, Field> fieldsByColumn;
    }

    private final Map<Class<?>, TableMeta> metaByClass = new HashMap<>();
    private final Map<String, TableMeta> metaByTable = new HashMap<>();

    public SchemaRegistry(List<Class<?>> entities) {
        for (Class<?> c : entities) {
            Table t = c.getAnnotation(Table.class);
            if (t == null) throw new IllegalArgumentException("Missing @Table on " + c.getName());
            String table = t.name();

            Field idField = null;
            Map<String, ColumnMeta> cols = new LinkedHashMap<>();
            Map<String, Field> fieldMap = new HashMap<>();

            for (Field f : c.getDeclaredFields()) {
                if (f.getAnnotation(Id.class) != null) {
                    if (idField != null) throw new IllegalArgumentException("Multiple @Id fields on " + c.getName());
                    idField = f;
                }

                Column col = f.getAnnotation(Column.class);
                if (col == null && f.getAnnotation(Id.class) == null) continue;

                String colName = (col != null && !col.name().isBlank()) ? col.name() : f.getName();
                ColumnType type = (col == null || col.type() == ColumnType.AUTO)
                        ? inferColumnType(f.getType())
                        : col.type();

                boolean nullable = col == null || col.nullable();
                boolean unique = col != null && col.unique();
                int length = (col != null) ? col.length() : 255;
                String def = (col != null) ? col.defaultValue() : "";

                ColumnMeta cm = new ColumnMeta(colName, type, nullable, unique, length, def, f.getAnnotation(Id.class) != null);
                cols.put(colName, cm);
                f.setAccessible(true);
                fieldMap.put(colName, f);
            }
            if (idField == null) throw new IllegalArgumentException("Missing @Id field on " + c.getName());

            TableMeta meta = new TableMeta(table, c, idField, cols, fieldMap);
            metaByClass.put(c, meta);
            metaByTable.put(table, meta);
        }
    }

    public Collection<TableMeta> allTables() { return metaByClass.values(); }
    public TableMeta meta(Class<?> c) { return metaByClass.get(c); }

    private static ColumnType inferColumnType(Class<?> t) {
        if (t == String.class) return ColumnType.VARCHAR;
        if (t == int.class || t == Integer.class) return ColumnType.INT;
        if (t == long.class || t == Long.class) return ColumnType.BIGINT;
        if (t == double.class || t == Double.class || t == float.class || t == Float.class) return ColumnType.DOUBLE;
        if (t == boolean.class || t == Boolean.class) return ColumnType.BOOLEAN;
        if (t.getName().equals("java.util.UUID")) return ColumnType.BINARY_UUID;
        // default to JSON for “blob-like” strings? safer: VARCHAR
        return ColumnType.VARCHAR;
    }

    public String getTableName(Class<?> type) {
        TableMeta meta = meta(type);
        return meta != null ? meta.tableName : null;
    }

    public TableMeta metaByTableName(String tableName) {
        if (tableName == null) return null;
        TableMeta meta = metaByTable.get(tableName);
        if (meta != null) return meta;

        // fallback for case differences
        for (String key : metaByTable.keySet()) {
            if (key.equalsIgnoreCase(tableName)) return metaByTable.get(key);
        }
        return null;
    }

}
