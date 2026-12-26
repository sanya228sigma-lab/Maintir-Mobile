package org.lwjgl.stb;

/**
 * Замена stbtt_bakedchar: метрики одного запечённого глифа.
 * Поля и геттеры повторяют LWJGL-структуру, чтобы игровой код не менялся.
 */
public class STBTTBakedChar {

    public short x0, y0, x1, y1;
    public float xadvance, xoff, yoff, xoff2, yoff2;

    public int x0() { return x0 & 0xFFFF; }
    public int y0() { return y0 & 0xFFFF; }
    public int x1() { return x1 & 0xFFFF; }
    public int y1() { return y1 & 0xFFFF; }
    public float xadvance() { return xadvance; }
    public float xoff() { return xoff; }
    public float yoff() { return yoff; }
    public float xoff2() { return xoff2; }
    public float yoff2() { return yoff2; }

    public static Buffer create(int capacity) {
        return new Buffer(capacity);
    }

    /** Аналог STBTTBakedChar.Buffer из LWJGL. */
    public static class Buffer {
        private final STBTTBakedChar[] chars;

        Buffer(int capacity) {
            chars = new STBTTBakedChar[Math.max(capacity, 1)];
            for (int i = 0; i < chars.length; i++) chars[i] = new STBTTBakedChar();
        }

        public int capacity() { return chars.length; }
        public STBTTBakedChar get(int index) { return chars[index]; }
        public void put(int index, STBTTBakedChar value) { chars[index] = value; }
        public void free() {}
    }
}
