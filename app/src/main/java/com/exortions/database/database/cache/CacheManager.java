package com.exortions.database.database.cache;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CacheManager {
    private final long ttl;
    private final long max;
    private final Map<Class<?>, CacheLayer<?>> caches = new ConcurrentHashMap<>();

    public CacheManager(long ttlMinutes, long maxEntries) {
        this.ttl = ttlMinutes;
        this.max = maxEntries;
    }

    @SuppressWarnings("unchecked")
    public <T> CacheLayer<T> of(Class<T> clazz) {
        return (CacheLayer<T>) caches.computeIfAbsent(clazz, k -> new CacheLayer<>(ttl, max));
    }
}