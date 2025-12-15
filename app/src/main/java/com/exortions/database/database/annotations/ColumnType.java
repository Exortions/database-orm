package com.exortions.database.database.annotations;

public enum ColumnType {
    AUTO,          // infer from Java type
    VARCHAR,
    INT,
    BIGINT,
    DOUBLE,
    BOOLEAN,
    JSON,
    BINARY_UUID
}