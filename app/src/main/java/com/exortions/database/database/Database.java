package com.exortions.database.database;

import com.exortions.database.database.cache.CacheLayer;
import com.exortions.database.database.schema.EntityMapper;
import com.exortions.database.database.schema.SchemaRegistry;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public interface Database extends AutoCloseable {
    <T> CompletableFuture<Optional<T>> find(Class<T> clazz, Object id);
    <T> CompletableFuture<Optional<T>> findFresh(Class<T> clazz, Object id);
    <T> CompletableFuture<Void> save(T entity);
    <T> CompletableFuture<Void> delete(Class<T> clazz, Object id);
    <T> CacheLayer<T> cache(Class<T> clazz);
    @Override void close();
    CompletableFuture<Void> flushAll();

    Connection getConnection() throws SQLException;
    DbExecutor getExecutor();
    SchemaRegistry getRegistry();
    EntityMapper getMapper();
    <T> QueryBuilder<T> query(Class<T> type);

}