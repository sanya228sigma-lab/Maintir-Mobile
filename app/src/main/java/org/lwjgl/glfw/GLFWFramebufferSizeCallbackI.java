package org.lwjgl.glfw;

/** Колбэк изменения размера поверхности. */
public interface GLFWFramebufferSizeCallbackI {
    void invoke(long window, int width, int height);
}
