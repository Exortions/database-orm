package com.exortions.database.database;

import com.exortions.database.database.adapters.TypeAdapterService;
import com.exortions.database.database.schema.SchemaLoader;
import com.exortions.database.database.schema.SchemaMigrator;
import com.exortions.database.database.schema.SchemaRegistry;
import com.exortions.database.utils.Logger;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import javax.sql.DataSource;
import java.io.Closeable;

@Getter
@RequiredArgsConstructor
public class DatabaseManager implements Closeable {

    private final DatabaseConfig cfg;
    private HikariDataSource ds;
    private DbExecutor executor;
    private SchemaRegistry registry;
    private SchemaMigrator migrator;
    private DatabaseImpl database;

    public void enable() {
        Logger.info("Database Manager", "Initializing database manager...");

        TypeAdapterService.discoverAndRegister();

        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(cfg.jdbcUrl());
        hc.setUsername(cfg.user());
        hc.setPassword(cfg.password());
        hc.setMaximumPoolSize(cfg.poolSize());
        hc.setMinimumIdle(Math.min(2, cfg.poolSize()));
        hc.setConnectionTimeout(3000);
        hc.setPoolName("Skyblock-Hikari");

        this.ds = new HikariDataSource(hc);
        this.executor = new DbExecutor(Math.max(8, Runtime.getRuntime().availableProcessors()));
        this.registry = new SchemaRegistry(SchemaLoader.findEntities("com.exortions.skyblock.core.models"));
        this.migrator = new SchemaMigrator(ds, registry);
        this.database = new DatabaseImpl(ds, executor, registry, cfg);

        Logger.info("Database Manager", "Initialized");
        this.initAndMigrate();
    }

    public void disable() {
        this.close();
    }

    public void initAndMigrate() {
        migrator.migrate();
    }

    public Database getDatabase() {
        return database;
    }

    public DataSource dataSource() { return ds; }

    @Override
    public void close() {
        try {
            if (database != null) {
                try {
                    database.flushAll().join();
                    Logger.info("Database Manager", "All cached data saved");
                } catch (Exception ex) {
                    Logger.error("Database Manager", "Failed to flush data", ex);
                }
            }

            executor.shutdown();
            ds.close();
        } catch (Exception ex) {
            Logger.error("Database Manager", "Failed to close database manager", ex);
        }
    }

}
