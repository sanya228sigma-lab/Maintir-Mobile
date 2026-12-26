package org.lwjgl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Android-совместимая замена org.lwjgl.BufferUtils.
 * Создаёт прямые (direct) буферы с нативным порядком байт — как в LWJGL.
 */
public final class BufferUtils {

    private BufferUtils() {}

    public static ByteBuffer createByteBuffer(int size) {
        return ByteBuffer.allocateDirect(Math.max(size, 1)).order(ByteOrder.nativeOrder());
    }

    public static FloatBuffer createFloatBuffer(int size) {
        return ByteBuffer.allocateDirect(Math.max(size, 1) * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    public static IntBuffer createIntBuffer(int size) {
        return ByteBuffer.allocateDirect(Math.max(size, 1) * 4)
                .order(ByteOrder.nativeOrder()).asIntBuffer();
    }
}
