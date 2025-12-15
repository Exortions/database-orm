package com.exortions.database.database.schema;

import com.exortions.database.database.JsonConverter;
import com.exortions.database.database.annotations.Column;
import com.exortions.database.database.annotations.Id;
import com.exortions.database.database.annotations.Table;

import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles mapping between SQL rows and Java entity classes.
 */
public final class EntityMapper {

    private final Map<Class<?>, List<Field>> cachedFields = new ConcurrentHashMap<>();

    /**
     * Creates a new instance of the given entity type from a ResultSet row.
     */
    public <T> T mapRow(Class<T> clazz, ResultSet rs) throws Exception {
        T instance = clazz.getDeclaredConstructor().newInstance();
        for (Field field : getPersistentFields(clazz)) {
            field.setAccessible(true);
            Column column = field.getAnnotation(Column.class);
            String colName = column.name().isEmpty() ? field.getName() : column.name();
            Object raw = safeGet(rs, colName);
            if (raw == null) continue;

            switch (column.type()) {
                case JSON -> {
                    Type type = field.getGenericType();
                    Object parsed = JsonConverter.fromJson(raw.toString(), type);
                    field.set(instance, parsed);
                }
                case BINARY_UUID -> {
                    UUID uuid = fromBytes((byte[]) raw);
                    field.set(instance, uuid);
                }
                default -> field.set(instance, convertBasicType(field.getType(), raw));
            }
        }
        return instance;
    }

    /**
     * Binds entity fields into a PreparedStatement for an INSERT/UPDATE operation.
     * Returns the number of bound parameters (for reuse in multi-table joins if needed).
     */
    public int bindParameters(PreparedStatement ps, Object entity) throws Exception {
        Class<?> clazz = entity.getClass();
        int paramIndex = 1;

        for (Field field : getPersistentFields(clazz)) {
            field.setAccessible(true);
            Column column = field.getAnnotation(Column.class);
            Object value = field.get(entity);

            if (value == null) {
                ps.setObject(paramIndex++, null);
                continue;
            }

            switch (column.type()) {
                case JSON -> ps.setString(paramIndex++, JsonConverter.toJson(value));
                case BINARY_UUID -> ps.setBytes(paramIndex++, toBytes((UUID) value));
                default -> ps.setObject(paramIndex++, value);
            }
        }
        return paramIndex - 1;
    }

    /**
     * Builds the INSERT ... ON DUPLICATE KEY UPDATE SQL string for this entity type.
     */
    public String buildUpsertSql(Class<?> clazz) {
        Table table = clazz.getAnnotation(Table.class);
        if (table == null)
            throw new IllegalArgumentException("Missing @Table annotation on " + clazz.getName());

        List<Field> fields = getPersistentFields(clazz);

        List<String> columns = new ArrayList<>();
        List<String> placeholders = new ArrayList<>();
        List<String> updates = new ArrayList<>();

        for (Field field : fields) {
            Column col = field.getAnnotation(Column.class);
            String name = col.name().isEmpty() ? field.getName() : col.name();
            columns.add(name);
            placeholders.add("?");

            if (!field.isAnnotationPresent(Id.class)) {
                updates.add(name + " = VALUES(" + name + ")");
            }
        }

        if (updates.isEmpty()) {
            // No non-ID fields? Just do a no-op assignment
            Field idField = getIdField(clazz);
            Column idCol = idField.getAnnotation(Column.class);
            String idName = idCol.name().isEmpty() ? idField.getName() : idCol.name();
            updates.add(idName + " = " + idName);
        }

        return String.format(
                "INSERT INTO %s (%s) VALUES (%s) ON DUPLICATE KEY UPDATE %s",
                table.name(),
                String.join(",", columns),
                String.join(",", placeholders),
                String.join(",", updates)
        );
    }

    /**
     * Returns the SELECT ... WHERE id=? SQL string.
     */
    public String buildSelectByIdSql(Class<?> clazz) {
        Table table = clazz.getAnnotation(Table.class);
        if (table == null) throw new IllegalArgumentException("Missing @Table annotation on " + clazz.getName());
        Field idField = getIdField(clazz);
        Column idCol = idField.getAnnotation(Column.class);
        String idName = idCol.name().isEmpty() ? idField.getName() : idCol.name();
        return "SELECT * FROM " + table.name() + " WHERE " + idName + " = ?";
    }

    /**
     * Binds only the @Id field to a PreparedStatement (for SELECT/DELETE).
     */
    public void bindId(PreparedStatement ps, Object id, Class<?> clazz) throws Exception {
        Field idField = getIdField(clazz);
        Column idCol = idField.getAnnotation(Column.class);
        switch (idCol.type()) {
            case BINARY_UUID -> ps.setBytes(1, toBytes((UUID) id));
            default -> ps.setObject(1, id);
        }
    }

    /**
     * Retrieves the @Id field of a class.
     */
    public Field getIdField(Class<?> clazz) {
        for (Field f : getPersistentFields(clazz))
            if (f.isAnnotationPresent(Id.class))
                return f;
        throw new IllegalStateException("No @Id field found in " + clazz.getName());
    }

    private List<Field> getPersistentFields(Class<?> clazz) {
        return cachedFields.computeIfAbsent(clazz, c -> {
            List<Field> list = new ArrayList<>();
            for (Field f : c.getDeclaredFields())
                if (f.isAnnotationPresent(Column.class)) list.add(f);
            return list;
        });
    }

    private Object safeGet(ResultSet rs, String columnName) {
        try {
            Object value = rs.getObject(columnName);
            if (rs.wasNull()) return null;
            return value;
        } catch (SQLException e) {
            return null;
        }
    }

    private Object convertBasicType(Class<?> targetType, Object raw) {
        if (targetType.isAssignableFrom(raw.getClass())) return raw;
        if (targetType == int.class || targetType == Integer.class) return ((Number) raw).intValue();
        if (targetType == long.class || targetType == Long.class) return ((Number) raw).longValue();
        if (targetType == double.class || targetType == Double.class) return ((Number) raw).doubleValue();
        if (targetType == float.class || targetType == Float.class) return ((Number) raw).floatValue();
        if (targetType == boolean.class || targetType == Boolean.class)
            return raw instanceof Boolean b ? b : Integer.parseInt(raw.toString()) != 0;
        return raw.toString();
    }

    private static byte[] toBytes(UUID uuid) {
        if (uuid == null) return null;
        long msb = uuid.getMostSignificantBits();
        long lsb = uuid.getLeastSignificantBits();
        byte[] buffer = new byte[16];
        for (int i = 0; i < 8; i++) buffer[i] = (byte) (msb >>> 8 * (7 - i));
        for (int i = 8; i < 16; i++) buffer[i] = (byte) (lsb >>> 8 * (15 - i));
        return buffer;
    }

    private static UUID fromBytes(byte[] bytes) {
        if (bytes == null || bytes.length != 16) return null;
        long msb = 0, lsb = 0;
        for (int i = 0; i < 8; i++) msb = (msb << 8) | (bytes[i] & 0xff);
        for (int i = 8; i < 16; i++) lsb = (lsb << 8) | (bytes[i] & 0xff);
        return new UUID(msb, lsb);
    }

    public <T> List<T> mapResultSet(Class<T> type, ResultSet rs) throws Exception {
        List<T> list = new ArrayList<>();
        while (rs.next()) list.add(mapRow(type, rs));
        return list;
    }

    public String buildSelectById(Class<?> clazz) {
        return buildSelectByIdSql(clazz);
    }

    public String buildUpsert(Class<?> clazz) {
        return buildUpsertSql(clazz);
    }

    public void bindAllForUpsert(PreparedStatement ps, Object entity) throws Exception {
        bindParameters(ps, entity);
    }

    public void bindId(PreparedStatement ps, Class<?> clazz, Object id) throws Exception {
        bindId(ps, id, clazz);
    }

    public String buildDeleteById(Class<?> clazz) {
        Table table = clazz.getAnnotation(Table.class);
        if (table == null)
            throw new IllegalArgumentException("Missing @Table annotation on " + clazz.getName());

        Field idField = getIdField(clazz);
        Column idCol = idField.getAnnotation(Column.class);
        String idName = idCol.name().isEmpty() ? idField.getName() : idCol.name();

        return "DELETE FROM " + table.name() + " WHERE " + idName + " = ?";
    }

}