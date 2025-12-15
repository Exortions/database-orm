package com.exortions.database.database.adapters;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TypeAdapterRegistry {

    private static final Map<Class<?>, TypeAdapter<?>> adapters = new ConcurrentHashMap<>();

    private TypeAdapterRegistry() {}

    public static <T> void register(Class<T> clazz, TypeAdapter<T> adapter) {
        adapters.put(clazz, adapter);
    }

    @SuppressWarnings("unchecked")
    public static <T> TypeAdapter<T> get(Class<T> clazz) {
        TypeAdapter<T> adapter = (TypeAdapter<T>) adapters.get(clazz);
        if (adapter != null) return adapter;

        // fallback: check assignable superclasses/interfaces
        for (Map.Entry<Class<?>, TypeAdapter<?>> e : adapters.entrySet()) {
            if (e.getKey().isAssignableFrom(clazz))
                return (TypeAdapter<T>) e.getValue();
        }
        return null;
    }

}
