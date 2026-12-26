package org.maintir.engine;

import org.lwjgl.glfw.GLFWVidMode;

// Правильные импорты OpenGL и GLFW для LWJGL 3:
import org.lwjgl.opengl.GL;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryUtil.NULL;
import static org.lwjgl.opengl.GL13.GL_MULTISAMPLE;

public class Window {
    private String title;
    private int width, height;
    private long handle;
    private boolean isFullscreen = false;

    public Window(String title, int width, int height) {
        this.title = title;
        this.width = width;
        this.height = height;
    }

    public void init() {
        if (!glfwInit()) throw new IllegalStateException("Ошибка GLFW");

        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_SAMPLES, 4);

        handle = glfwCreateWindow(width, height, title, NULL, NULL);
        if (handle == NULL) throw new RuntimeException("Не удалось создать окно GLFW");

        glfwMakeContextCurrent(handle);
        glfwSwapInterval(1);
        glfwShowWindow(handle);

        GL.createCapabilities();
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_MULTISAMPLE);

        glfwSetFramebufferSizeCallback(handle, (win, w, h) -> {
            this.width = w;
            this.height = h;
            // glViewport здесь вызывать НЕЛЬЗЯ: этот колбэк приходит в UI-поток,
            // где GL-контекст не текущий. Реальный glViewport ставится в
            // AndroidBridge.swapBuffers на игровом потоке каждый кадр.
        });

        glfwSetScrollCallback(handle, (win, xoff, yoff) -> scrollAccum += yoff);
    }

    public void setVsync(boolean enabled) {
        glfwSwapInterval(enabled ? 1 : 0);
    }

    public void setMsaaSamples(int samples) {
        if (samples > 0) {
            glEnable(GL_MULTISAMPLE);
        } else {
            glDisable(GL_MULTISAMPLE);
        }
    }

    private double scrollAccum = 0;

    /** Возвращает накопленное прокручивание колеса и сбрасывает его. */
    public double consumeScroll() {
        double s = scrollAccum;
        scrollAccum = 0;
        return s;
    }

    public void setResolution(int w, int h) {
        // На Android размер окна задаёт поверхность SurfaceView:
        // менять его из настроек нельзя, иначе поедет вид (viewport/aspect).
        // Значения просто игнорируем, игра всегда рисует в родном разрешении экрана.
    }

    public void toggleFullscreen() {
        // Приложение всегда полноэкранное — переключать нечего.
        isFullscreen = !isFullscreen;
    }

    public boolean shouldClose() { return glfwWindowShouldClose(handle); }
    public void update() { glfwSwapBuffers(handle); glfwPollEvents(); }
    public void cleanup() { glfwDestroyWindow(handle); glfwTerminate(); }

    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public long getHandle() { return handle; }
    public boolean isFullscreen() { return isFullscreen; }
}