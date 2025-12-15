package com.exortions.database.database;

import java.nio.ByteBuffer;
import java.util.UUID;

public final class SqlUtil {
    private SqlUtil() {}

    public static byte[] uuidToBytes(UUID u) {
        ByteBuffer bb = ByteBuffer.allocate(16);
        bb.putLong(u.getMostSignificantBits());
        bb.putLong(u.getLeastSignificantBits());
        return bb.array();
    }

    public static UUID bytesToUuid(byte[] b) {
        ByteBuffer bb = ByteBuffer.wrap(b);
        long msb = bb.getLong();
        long lsb = bb.getLong();
        return new UUID(msb, lsb);
    }
}