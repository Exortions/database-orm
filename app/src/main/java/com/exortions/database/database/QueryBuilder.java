package com.exortions.database.database;

import com.exortions.database.utils.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public class QueryBuilder<T> {

    private final DatabaseImpl db;
    private final Class<T> entityType;
    private final String tableName;

    private final List<String> conditions = new ArrayList<>();
    private final List<Object> params = new ArrayList<>();
    private final List<String> updates = new ArrayList<>();

    private String orderBy = "";
    private int limit = -1;

    public QueryBuilder(DatabaseImpl db, Class<T> entityType, String tableName) {
        this.db = db;
        this.entityType = entityType;
        this.tableName = tableName;
    }

    // --- Clauses ---
    public QueryBuilder<T> where(String clause, Object... values) {
        conditions.add(clause);
        Collections.addAll(params, values);
        return this;
    }

    public QueryBuilder<T> and(String clause, Object... values) {
        return where(clause, values);
    }

    public QueryBuilder<T> or(String clause, Object... values) {
        if (!conditions.isEmpty()) conditions.add("OR " + clause);
        else conditions.add(clause);
        Collections.addAll(params, values);
        return this;
    }

    public QueryBuilder<T> orderBy(String order) {
        this.orderBy = order;
        return this;
    }

    public QueryBuilder<T> limit(int limit) {
        this.limit = limit;
        return this;
    }

    public QueryBuilder<T> set(String column, Object value) {
        updates.add(column + " = ?");
        params.add(value);
        return this;
    }

    public CompletableFuture<List<T>> fetchAsync() {
        return CompletableFuture.supplyAsync(this::fetch, db.getExecutor().getPool());
    }

    public List<T> fetch() {
        String sql = buildSelectSql();
        long start = System.nanoTime();

        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            bindParams(ps);
            ResultSet rs = ps.executeQuery();

            List<T> results = db.getMapper().mapResultSet(entityType, rs);
            Logger.debug("QueryBuilder",
                    "Fetched " + results.size() + " " + entityType.getSimpleName() +
                            " in " + formatMs(start) + "ms");
            return results;

        } catch (Exception ex) {
            Logger.error("QueryBuilder", "Failed to fetch " + entityType.getSimpleName(), ex);
            return Collections.emptyList();
        }
    }

    public CompletableFuture<Optional<T>> firstAsync() {
        return CompletableFuture.supplyAsync(this::first, db.getExecutor().getPool());
    }

    public Optional<T> first() {
        this.limit = 1;
        List<T> list = fetch();
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }

    public CompletableFuture<Integer> updateAsync() {
        return CompletableFuture.supplyAsync(this::update, db.getExecutor().getPool());
    }

    public int update() {
        String sql = buildUpdateSql();
        long start = System.nanoTime();

        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            bindParams(ps);
            int rows = ps.executeUpdate();

            Logger.debug("QueryBuilder",
                    "Updated " + rows + " rows in " + formatMs(start) + "ms");
            return rows;

        } catch (Exception ex) {
            Logger.error("QueryBuilder", "Failed to update " + entityType.getSimpleName(), ex);
            return 0;
        }
    }

    // --- Internals ---
    private String buildSelectSql() {
        StringBuilder sb = new StringBuilder("SELECT * FROM ").append(tableName);
        if (!conditions.isEmpty())
            sb.append(" WHERE ").append(String.join(" AND ", conditions));
        if (!orderBy.isEmpty())
            sb.append(" ORDER BY ").append(orderBy);
        if (limit > 0)
            sb.append(" LIMIT ").append(limit);
        return sb.toString();
    }

    private String buildUpdateSql() {
        if (updates.isEmpty()) throw new IllegalStateException("No columns to update!");
        StringBuilder sb = new StringBuilder("UPDATE ").append(tableName)
                .append(" SET ").append(String.join(", ", updates));
        if (!conditions.isEmpty())
            sb.append(" WHERE ").append(String.join(" AND ", conditions));
        return sb.toString();
    }

    private void bindParams(PreparedStatement ps) throws SQLException {
        int index = 1;
        for (Object value : params)
            ps.setObject(index++, value);
    }

    private String formatMs(long start) {
        return String.format("%.2f", (System.nanoTime() - start) / 1_000_000.0);
    }
}