package com.exortions.database.database.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;
import java.util.Map;

public final class CacheLayer<T> {
    private final Cache<Object, T> cache;

    public CacheLayer(long ttlMinutes, long maxEntries) {
        this.cache = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(ttlMinutes))
            .maximumSize(maxEntries)
            .build();
    }

    public T get(Object key) { return cache.getIfPresent(key); }
    public void put(Object key, T val) { cache.put(key, val); }
    public void invalidate(Object key) { cache.invalidate(key); }

    public Map<Object, T> snapshot() {
        return cache.asMap();
    }

}