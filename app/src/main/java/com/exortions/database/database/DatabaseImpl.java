package com.exortions.database.database;

import com.exortions.database.database.cache.CacheLayer;
import com.exortions.database.database.cache.CacheManager;
import com.exortions.database.database.schema.EntityMapper;
import com.exortions.database.database.schema.SchemaRegistry;
import com.exortions.database.utils.Logger;
import lombok.Getter;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public final class DatabaseImpl implements Database {
    private final DataSource ds;
    @Getter
    private final DbExecutor executor;
    @Getter
    private final SchemaRegistry registry;
    private final CacheManager caches;
    @Getter
    private final EntityMapper mapper;

    public DatabaseImpl(DataSource ds, DbExecutor executor, SchemaRegistry registry, DatabaseConfig cfg) {
        this.ds = ds;
        this.executor = executor;
        this.registry = registry;
        this.caches = new CacheManager(cfg.cacheTtlMinutes(), cfg.cacheMaxEntries());
        this.mapper = new EntityMapper();

        Logger.info("Database", "Database initialized with caching (TTL: " + cfg.cacheTtlMinutes() + " mins, Max Entries: " + cfg.cacheMaxEntries() + ")");
    }

    public Connection getConnection() throws SQLException {
        return ds.getConnection();
    }

    @Override
    public <T> CompletableFuture<Optional<T>> find(Class<T> clazz, Object id) {
        CacheLayer<T> cache = caches.of(clazz);
        T cached = cache.get(id);
        if (cached != null) return CompletableFuture.completedFuture(Optional.of(cached));

        String sql = mapper.buildSelectById(clazz);
        return executor.supply(() -> {
            try (Connection c = ds.getConnection();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                mapper.bindId(ps, clazz, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();
                    T entity = mapper.mapRow(clazz, rs);
                    cache.put(id, entity);
                    return Optional.of(entity);
                }
            }
        });
    }

    @Override
    public <T> CompletableFuture<Optional<T>> findFresh(Class<T> clazz, Object id) {
        CacheLayer<T> cache = caches.of(clazz);
        String sql = mapper.buildSelectById(clazz);

        return executor.supply(() -> {
            try (Connection c = ds.getConnection();
                 PreparedStatement ps = c.prepareStatement(sql)) {

                mapper.bindId(ps, clazz, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) return Optional.empty();

                    T entity = mapper.mapRow(clazz, rs);
                    cache.put(id, entity); // refresh cache
                    return Optional.of(entity);
                }

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Override
    public <T> QueryBuilder<T> query(Class<T> type) {
        String table = registry.getTableName(type);
        if (table == null)
            throw new IllegalArgumentException("Unknown entity: " + type.getSimpleName());
        return new QueryBuilder<>(this, type, table);
    }

    @Override
    public <T> CompletableFuture<Void> save(T entity) {
        String sql = mapper.buildUpsert(entity.getClass());
        // Determine id value to refresh cache key on success
        Object idVal = extractIdValue(entity);

        return executor.run(() -> {
            try (Connection c = ds.getConnection();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                mapper.bindAllForUpsert(ps, entity);
                ps.executeUpdate();
                @SuppressWarnings("unchecked")
                CacheLayer<T> cache = caches.of((Class<T>) entity.getClass());
                cache.put(idVal, entity);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Override
    public <T> CompletableFuture<Void> delete(Class<T> clazz, Object id) {
        String sql = mapper.buildDeleteById(clazz);
        return executor.run(() -> {
            try (Connection c = ds.getConnection();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                mapper.bindId(ps, clazz, id);
                ps.executeUpdate();
                CacheLayer<T> cache = caches.of(clazz);
                cache.invalidate(id);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    @Override
    public <T> CacheLayer<T> cache(Class<T> clazz) {
        return caches.of(clazz);
    }

    @Override
    public void close() { /* nothing special here */ }

    private Object extractIdValue(Object entity) {
        SchemaRegistry.TableMeta tm = registry.meta(entity.getClass());
        try {
            return tm.idField.get(entity);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    public CompletableFuture<Void> flushAll() {
        List<CompletableFuture<Void>> futures = new ArrayList<>();

        for (Class<?> clazz : registry.allTables().stream().map(m -> m.clazz).toList()) {
            CacheLayer<?> cache = caches.of(clazz);
            for (Object entity : cache.snapshot().values()) {
                futures.add(save(entity));
            }
        }

        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

}