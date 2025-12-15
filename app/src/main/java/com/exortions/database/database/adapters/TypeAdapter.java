package com.exortions.database.database.adapters;

public interface TypeAdapter<T> {
    String toJson(T value);
    T fromJson(String json);
}
