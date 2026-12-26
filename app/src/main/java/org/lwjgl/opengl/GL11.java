package org.lwjgl.opengl;

import android.opengl.GLES30;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Android-совместимая замена OpenGL 1.1–3.0 из LWJGL.
 * Все вызовы прозрачно уходят в OpenGL ES 3.0 (android.opengl.GLES30).
 *
 * Статические методы наследуются классами GL12/GL13/GL15/GL20/GL30,
 * поэтому игру не пришлось переписывать под другие пакеты.
 */
public class GL11 {

    protected GL11() {}

    // ---- Константы (значения совпадают с GL/GLES) ----
    public static final int GL_FALSE = 0;
    public static final int GL_TRUE = 1;

    public static final int GL_POINTS = 0x0000;
    public static final int GL_LINES = 0x0001;
    public static final int GL_LINE_STRIP = 0x0003;
    public static final int GL_TRIANGLES = 0x0004;
    public static final int GL_TRIANGLE_STRIP = 0x0005;
    public static final int GL_TRIANGLE_FAN = 0x0006;

    public static final int GL_DEPTH_BUFFER_BIT = 0x00000100;
    public static final int GL_STENCIL_BUFFER_BIT = 0x00000400;
    public static final int GL_COLOR_BUFFER_BIT = 0x00004000;

    public static final int GL_NEVER = 0x0200;
    public static final int GL_LESS = 0x0201;
    public static final int GL_EQUAL = 0x0202;
    public static final int GL_LEQUAL = 0x0203;
    public static final int GL_GREATER = 0x0204;
    public static final int GL_ALWAYS = 0x0207;

    public static final int GL_ZERO = 0;
    public static final int GL_ONE = 1;
    public static final int GL_SRC_ALPHA = 0x0302;
    public static final int GL_ONE_MINUS_SRC_ALPHA = 0x0303;

    public static final int GL_FRONT = 0x0404;
    public static final int GL_BACK = 0x0405;
    public static final int GL_CULL_FACE = 0x0B44;
    public static final int GL_DEPTH_TEST = 0x0B71;
    public static final int GL_STENCIL_TEST = 0x0B90;
    public static final int GL_BLEND = 0x0BE2;
    public static final int GL_SCISSOR_TEST = 0x0C11;
    public static final int GL_POLYGON_OFFSET_FILL = 0x8037;
    public static final int GL_MULTISAMPLE = 0x809D;
    public static final int GL_SAMPLE_ALPHA_TO_COVERAGE = 0x809E;
    public static final int GL_SAMPLE_COVERAGE = 0x80A0;

    public static final int GL_TEXTURE_2D = 0x0DE1;
    public static final int GL_TEXTURE_3D = 0x806F;
    public static final int GL_TEXTURE_2D_ARRAY = 0x8C1A;
    public static final int GL_TEXTURE0 = 0x84C0;

    public static final int GL_UNSIGNED_BYTE = 0x1401;
    public static final int GL_UNSIGNED_SHORT = 0x1403;
    public static final int GL_UNSIGNED_INT = 0x1405;
    public static final int GL_FLOAT = 0x1406;

    public static final int GL_RED = 0x1903;
    public static final int GL_RG = 0x8227;
    public static final int GL_RGB = 0x1907;
    public static final int GL_RGBA = 0x1908;
    public static final int GL_R8 = 0x8229;
    public static final int GL_RG8 = 0x822B;
    public static final int GL_RGB8 = 0x8051;
    public static final int GL_RGBA8 = 0x8058;

    public static final int GL_NEAREST = 0x2600;
    public static final int GL_LINEAR = 0x2601;
    public static final int GL_NEAREST_MIPMAP_NEAREST = 0x2700;
    public static final int GL_LINEAR_MIPMAP_NEAREST = 0x2701;
    public static final int GL_NEAREST_MIPMAP_LINEAR = 0x2702;
    public static final int GL_LINEAR_MIPMAP_LINEAR = 0x2703;

    public static final int GL_TEXTURE_MAG_FILTER = 0x2800;
    public static final int GL_TEXTURE_MIN_FILTER = 0x2801;
    public static final int GL_TEXTURE_WRAP_S = 0x2802;
    public static final int GL_TEXTURE_WRAP_T = 0x2803;
    public static final int GL_TEXTURE_WRAP_R = 0x8072;
    public static final int GL_REPEAT = 0x2901;
    public static final int GL_CLAMP_TO_EDGE = 0x812F;

    public static final int GL_ARRAY_BUFFER = 0x8892;
    public static final int GL_ELEMENT_ARRAY_BUFFER = 0x8893;
    public static final int GL_STREAM_DRAW = 0x88E0;
    public static final int GL_STATIC_DRAW = 0x88E4;
    public static final int GL_DYNAMIC_DRAW = 0x88E8;

    public static final int GL_FRAGMENT_SHADER = 0x8B30;
    public static final int GL_VERTEX_SHADER = 0x8B31;
    public static final int GL_COMPILE_STATUS = 0x8B81;
    public static final int GL_LINK_STATUS = 0x8B82;
    public static final int GL_INFO_LOG_LENGTH = 0x8B84;

    public static final int GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FF;
    public static final int GL_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FE;

    public static final int GL_DEPTH_WRITEMASK = 0x0B72;
    public static final int GL_DEPTH_TEST_ENABLED = GL_DEPTH_TEST;

    // ---------------- Состояние ----------------

    public static void glEnable(int cap) {
        if (cap == GL_MULTISAMPLE) return; // в GLES мультисэмплинг настраивается EGL-конфигом
        GLES30.glEnable(cap);
    }

    public static void glDisable(int cap) {
        if (cap == GL_MULTISAMPLE) return;
        GLES30.glDisable(cap);
    }

    public static boolean glIsEnabled(int cap) {
        if (cap == GL_MULTISAMPLE) return false;
        return GLES30.glIsEnabled(cap);
    }

    public static void glClear(int mask) { GLES30.glClear(mask); }
    public static void glClearColor(float r, float g, float b, float a) {
        GLES30.glClearColor(r, g, b, a);
    }
    public static void glViewport(int x, int y, int w, int h) { GLES30.glViewport(x, y, w, h); }
    public static void glDepthFunc(int func) { GLES30.glDepthFunc(func); }
    public static void glDepthMask(boolean flag) { GLES30.glDepthMask(flag); }
    public static void glBlendFunc(int sfactor, int dfactor) {
        GLES30.glBlendFunc(sfactor, dfactor);
    }
    public static void glLineWidth(float width) { GLES30.glLineWidth(width); }

    // ---------------- Буферы ----------------

    public static int glGenBuffers() {
        int[] id = new int[1];
        GLES30.glGenBuffers(1, id, 0);
        return id[0];
    }

    public static void glDeleteBuffers(int buffer) {
        GLES30.glDeleteBuffers(1, new int[]{buffer}, 0);
    }

    public static void glBindBuffer(int target, int buffer) {
        GLES30.glBindBuffer(target, buffer);
    }

    public static void glBufferData(int target, long size, int usage) {
        GLES30.glBufferData(target, (int) size, null, usage);
    }

    public static void glBufferData(int target, FloatBuffer data, int usage) {
        GLES30.glBufferData(target, data.remaining() * 4, data, usage);
    }

    public static void glBufferData(int target, ByteBuffer data, int usage) {
        GLES30.glBufferData(target, data.remaining(), data, usage);
    }

    public static void glBufferSubData(int target, long offset, FloatBuffer data) {
        GLES30.glBufferSubData(target, (int) offset, data.remaining() * 4, data);
    }

    public static void glBufferSubData(int target, long offset, ByteBuffer data) {
        GLES30.glBufferSubData(target, (int) offset, data.remaining(), data);
    }

    /** Удобная перегрузка для массивов float (в LWJGL её нет, но код её использует). */
    public static void glBufferData(int target, float[] data, int usage) {
        FloatBuffer buf = org.lwjgl.BufferUtils.createFloatBuffer(data.length);
        buf.put(data).flip();
        GLES30.glBufferData(target, data.length * 4, buf, usage);
    }

    // ---------------- Текстуры ----------------

    public static int glGenTextures() {
        int[] id = new int[1];
        GLES30.glGenTextures(1, id, 0);
        return id[0];
    }

    public static void glDeleteTextures(int texture) {
        GLES30.glDeleteTextures(1, new int[]{texture}, 0);
    }

    public static void glBindTexture(int target, int texture) {
        GLES30.glBindTexture(target, texture);
    }

    public static void glActiveTexture(int texture) { GLES30.glActiveTexture(texture); }

    public static void glTexParameteri(int target, int pname, int param) {
        GLES30.glTexParameteri(target, pname, param);
    }

    public static void glTexParameterf(int target, int pname, float param) {
        GLES30.glTexParameterf(target, pname, param);
    }

    /** GL_RED/GL_RGBA (нетипизированные) переводим в размерные форматы ES 3.0. */
    private static int sizedInternalFormat(int internalFormat) {
        if (internalFormat == GL_RED) return GL_R8;
        if (internalFormat == GL_RGBA) return GL_RGBA8;
        if (internalFormat == GL_RGB) return GL_RGB8;
        if (internalFormat == GL_RG) return GL_RG8;
        return internalFormat;
    }

    public static void glTexImage2D(int target, int level, int internalFormat,
                                    int width, int height, int border,
                                    int format, int type, ByteBuffer pixels) {
        GLES30.glTexImage2D(target, level, sizedInternalFormat(internalFormat),
                width, height, border, format, type, pixels);
    }

    public static void glTexImage3D(int target, int level, int internalFormat,
                                    int width, int height, int depth, int border,
                                    int format, int type, ByteBuffer pixels) {
        GLES30.glTexImage3D(target, level, sizedInternalFormat(internalFormat),
                width, height, depth, border, format, type, pixels);
    }

    public static void glTexSubImage3D(int target, int level, int xoffset, int yoffset,
                                       int zoffset, int width, int height, int depth,
                                       int format, int type, ByteBuffer pixels) {
        GLES30.glTexSubImage3D(target, level, xoffset, yoffset, zoffset,
                width, height, depth, format, type, pixels);
    }

    public static void glGenerateMipmap(int target) { GLES30.glGenerateMipmap(target); }

    public static float glGetFloat(int pname) {
        float[] v = new float[1];
        GLES30.glGetFloatv(pname, v, 0);
        return v[0];
    }

    // ---------------- Шейдеры ----------------

    public static int glCreateShader(int type) { return GLES30.glCreateShader(type); }
    public static void glShaderSource(int shader, CharSequence source) {
        GLES30.glShaderSource(shader, source.toString());
    }
    public static void glCompileShader(int shader) { GLES30.glCompileShader(shader); }
    public static void glDeleteShader(int shader) { GLES30.glDeleteShader(shader); }

    public static int glGetShaderi(int shader, int pname) {
        int[] v = new int[1];
        GLES30.glGetShaderiv(shader, pname, v, 0);
        return v[0];
    }

    public static String glGetShaderInfoLog(int shader) {
        return GLES30.glGetShaderInfoLog(shader);
    }

    public static int glCreateProgram() { return GLES30.glCreateProgram(); }
    public static void glAttachShader(int program, int shader) {
        GLES30.glAttachShader(program, shader);
    }
    public static void glLinkProgram(int program) { GLES30.glLinkProgram(program); }
    public static void glDeleteProgram(int program) { GLES30.glDeleteProgram(program); }
    public static void glUseProgram(int program) { GLES30.glUseProgram(program); }

    public static int glGetUniformLocation(int program, CharSequence name) {
        return GLES30.glGetUniformLocation(program, name.toString());
    }

    public static void glUniform1f(int location, float v0) {
        GLES30.glUniform1f(location, v0);
    }
    public static void glUniform1i(int location, int v0) {
        GLES30.glUniform1i(location, v0);
    }
    public static void glUniform2f(int location, float v0, float v1) {
        GLES30.glUniform2f(location, v0, v1);
    }
    public static void glUniform3f(int location, float v0, float v1, float v2) {
        GLES30.glUniform3f(location, v0, v1, v2);
    }
    public static void glUniform4f(int location, float v0, float v1, float v2, float v3) {
        GLES30.glUniform4f(location, v0, v1, v2, v3);
    }
    public static void glUniformMatrix4fv(int location, boolean transpose, FloatBuffer value) {
        GLES30.glUniformMatrix4fv(location, 1, transpose, value);
    }

    // ---------------- Вершинные атрибуты / отрисовка ----------------

    public static int glGenVertexArrays() {
        int[] id = new int[1];
        GLES30.glGenVertexArrays(1, id, 0);
        return id[0];
    }

    public static void glDeleteVertexArrays(int array) {
        GLES30.glDeleteVertexArrays(1, new int[]{array}, 0);
    }

    public static void glBindVertexArray(int array) { GLES30.glBindVertexArray(array); }

    public static void glEnableVertexAttribArray(int index) {
        GLES30.glEnableVertexAttribArray(index);
    }

    public static void glVertexAttribPointer(int index, int size, int type,
                                             boolean normalized, int stride, long offset) {
        GLES30.glVertexAttribPointer(index, size, type, normalized, stride, (int) offset);
    }

    public static void glDrawArrays(int mode, int first, int count) {
        GLES30.glDrawArrays(mode, first, count);
    }

    // Заглушки на случай вызовов, которых нет в игре, но есть в LWJGL-примерах.
    public static void glDeleteBuffers(IntBuffer buffers) {
        GLES30.glDeleteBuffers(buffers.remaining(), buffers);
    }

    public static void glGenBuffers(IntBuffer buffers) {
        GLES30.glGenBuffers(buffers.remaining(), buffers);
    }
}
