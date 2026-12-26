package org.lwjgl.system;

/** Android-заглушка: в LWJGL здесь NULL-указатель, на Android он не нужен. */
public final class MemoryUtil {
    public static final long NULL = 0L;
    private MemoryUtil() {}
}
