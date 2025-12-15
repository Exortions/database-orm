package com.exortions.database.database;

public record DatabaseConfig(
        String host,
        int port,
        String database,
        String user,
        String password,
        int poolSize,
        long cacheTtlMinutes,
        long cacheMaxEntries
) {
    public String jdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useSSL=false&allowPublicKeyRetrieval=true"
                + "&serverTimezone=UTC&characterEncoding=utf8";
    }
}
