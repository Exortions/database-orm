package com.exortions.database.database;

import com.exortions.database.database.adapters.TypeAdapter;
import com.exortions.database.database.adapters.TypeAdapterRegistry;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class JsonConverter {

    private static final Gson gson = new GsonBuilder()
            .serializeNulls()
            .disableHtmlEscaping()
            .create();

    private JsonConverter() {}

    public static String toJson(Object value) {
        if (value == null) return null;

        // Check for custom adapter first
        @SuppressWarnings("unchecked")
        TypeAdapter<Object> adapter = (TypeAdapter<Object>) TypeAdapterRegistry.get(value.getClass());
        if (adapter != null) {
            return adapter.toJson(value);
        }

        return gson.toJson(value);
    }

    @SuppressWarnings("unchecked")
    public static <T> T fromJson(String json, Type type) {
        if (json == null || json.isEmpty()) return null;

        if (type instanceof Class<?> clazz) {
            TypeAdapter<T> adapter = (TypeAdapter<T>) TypeAdapterRegistry.get(clazz);
            if (adapter != null) {
                return adapter.fromJson(json);
            }
        }

        T parsed = gson.fromJson(json, type);
        if (parsed == null) return null;

        if (parsed instanceof Map<?, ?> map && type instanceof ParameterizedType pType) {
            Type keyType = pType.getActualTypeArguments()[0];
            if (keyType instanceof Class<?> keyClass && keyClass.isEnum() && !(parsed instanceof EnumMap)) {
                Map enumMap = new EnumMap(keyClass.asSubclass(Enum.class));
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    Object key = entry.getKey();
                    Object value = entry.getValue();

                    if (key instanceof String s) {
                        try {
                            Object enumKey = Enum.valueOf((Class) keyClass, s);
                            enumMap.put(enumKey, value);
                        } catch (IllegalArgumentException ignored) {
                            // invalid enum key
                        }
                    }
                }
            }
        }

        if (parsed instanceof Set<?> set && type instanceof ParameterizedType pType) {
            Type elementType = pType.getActualTypeArguments()[0];
            if (elementType instanceof Class<?> elementClass && elementClass.isEnum() && !(parsed instanceof EnumSet)) {
                Set<?> enumSet = createEnumSet(elementClass, set);
                return (T) enumSet;
            }
        }

        return parsed;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static <E extends Enum<E>> EnumSet<E> createEnumSet(Class<?> elementClass, Set<?> source) {
        Class<? extends Enum> enumClass = (Class<? extends Enum>) elementClass.asSubclass(Enum.class);
        EnumSet<E> set = EnumSet.noneOf(enumClass);
        for (Object o : source) {
            if (o instanceof String s) {
                try {
                    set.add((E) Enum.valueOf((Class) enumClass, s));
                } catch (IllegalArgumentException ignored) {} // ignore invalid enum names
            } else if (enumClass.isInstance(o)) {
                set.add((E) o);
            }
        }
        return set;
    }

    public static Gson gson() {
        return gson;
    }
}