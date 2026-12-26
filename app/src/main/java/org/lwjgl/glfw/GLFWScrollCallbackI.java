package org.lwjgl.glfw;

/** Колбэк прокрутки колеса (на телефоне эмулируется кнопками слота). */
public interface GLFWScrollCallbackI {
    void invoke(long window, double xoffset, double yoffset);
}
