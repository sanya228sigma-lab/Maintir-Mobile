package org.lwjgl.glfw;

/** Параметры «монитора» (экрана телефона) для GLFW-заглушки. */
public class GLFWVidMode {
    private final int width, height, refreshRate;

    public GLFWVidMode(int width, int height, int refreshRate) {
        this.width = width;
        this.height = height;
        this.refreshRate = refreshRate;
    }

    public int width() { return width; }
    public int height() { return height; }
    public int refreshRate() { return refreshRate; }
}
