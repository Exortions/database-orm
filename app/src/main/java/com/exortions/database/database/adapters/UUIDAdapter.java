package com.exortions.database.database.adapters;

import com.google.gson.JsonSyntaxException;

import java.util.UUID;

public final class UUIDAdapter implements TypeAdapter<UUID> {

    @Override
    public String toJson(UUID value) {
        return value == null ? null : value.toString();
    }

    @Override
    public UUID fromJson(String json) {
        if (json == null || json.isEmpty()) return null;
        try {
            return UUID.fromString(json.replace("\"", ""));
        } catch (IllegalArgumentException | JsonSyntaxException e) {
            throw new RuntimeException("Invalid UUID: " + json, e);
        }
    }
}