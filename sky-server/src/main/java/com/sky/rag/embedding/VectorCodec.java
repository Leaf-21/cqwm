package com.sky.rag.embedding;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 向量与 BLOB 字节互转：float32 小端序
 */
public final class VectorCodec {

    private VectorCodec() {
    }

    public static byte[] encode(float[] vector) {
        if (vector == null) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.allocate(vector.length * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        buffer.asFloatBuffer().put(vector);
        return buffer.array();
    }

    public static float[] decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length % Float.BYTES != 0) {
            throw new IllegalArgumentException("非法的向量字节长度：" + (bytes == null ? 0 : bytes.length));
        }
        float[] vector = new float[bytes.length / Float.BYTES];
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        buffer.asFloatBuffer().get(vector);
        return vector;
    }
}
