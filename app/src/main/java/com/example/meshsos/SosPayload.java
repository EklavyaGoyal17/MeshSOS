package com.example.meshsos;
import java.nio.ByteBuffer;

public class SosPayload {
    public int userId;
    public float latitude;
    public float longitude;
    public int timestamp;
    public byte statusCode;

    public SosPayload(int userId, float latitude, float longitude, int timestamp, byte statusCode) {
        this.userId = userId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.timestamp = timestamp;
        this.statusCode = statusCode;
    }

    public byte[] toBytes() {
        ByteBuffer buffer = ByteBuffer.allocate(17);
        buffer.putInt(userId);
        buffer.putFloat(latitude);
        buffer.putFloat(longitude);
        buffer.putInt(timestamp);
        buffer.put(statusCode);
        return buffer.array();
    }

    public static SosPayload fromBytes(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new SosPayload(buffer.getInt(), buffer.getFloat(), buffer.getFloat(), buffer.getInt(), buffer.get());
    }
}