package org.maintir.android;

import android.app.Activity;
import android.content.res.AssetManager;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.view.Surface;

import org.lwjgl.glfw.GLFWFramebufferSizeCallbackI;
import org.lwjgl.glfw.GLFWScrollCallbackI;

import java.io.File;
import java.util.concurrent.atomic.AtomicIntegerArray;

/**
 * Мост между Android и игрой: EGL-контекст, поверхность, ввод с сенсора,
 * системное время и пути к данным. Заменяет собой GLFW-окружение.
 */
public final class AndroidBridge {

    private AndroidBridge() {}

    private static volatile Activity activity;
    private static volatile AssetManager assetManager;
    private static volatile File filesDir;
    private static volatile File cacheDir;

    private static final long START_NANOS = System.nanoTime();

    // ---------------- Ввод ----------------
    /** Состояние клавиш по кодам GLFW (0..511). */
    private static final AtomicIntegerArray KEYS = new AtomicIntegerArray(512);
    private static volatile boolean mouseLeft = false;
    private static volatile boolean mouseRight = false;
    private static volatile double cursorX = 0.0;
    private static volatile double cursorY = 0.0;
    private static double lastReturnedX = 0.0;
    private static double lastReturnedY = 0.0;
    private static volatile boolean cursorDisabled = false;

    /** Чувствительность свайпа: пиксели экрана -> «пиксели мыши» для Camera. */
    private static final float LOOK_SCALE = 1.8f;

    private static volatile double scrollAccum = 0.0;

    // ---------------- Экран / поверхность ----------------
    private static volatile int width = 1280;
    private static volatile int height = 720;
    /** Размер слоя сенсорного управления (в пикселях экрана, не буфера). */
    private static volatile int viewWidth = 1280;
    private static volatile int viewHeight = 720;
    private static volatile boolean paused = false;
    private static volatile boolean surfaceReady = false;
    private static volatile boolean exitRequested = false;

    private static GLFWFramebufferSizeCallbackI framebufferSizeCallback;
    private static GLFWScrollCallbackI scrollCallback;

    // ---------------- EGL ----------------
    private static EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private static EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private static EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
    private static EGLConfig eglConfig;

    private static volatile Surface pendingSurface;
    private static final Object SURFACE_LOCK = new Object();

    private static volatile boolean eglFailed = false;
    private static volatile String eglError = "";

    // =====================================================================
    //  Инициализация
    // =====================================================================

    public static void init(Activity a) {
        activity = a;
        assetManager = a.getAssets();
        filesDir = a.getFilesDir();
        cacheDir = a.getCacheDir();

        // Игра использует относительные пути (saves/, настройки) — привязываем к данным приложения.
        System.setProperty("user.home", filesDir.getAbsolutePath());
        System.setProperty("user.dir", filesDir.getAbsolutePath());

        // Масштаб интерфейса по плотности экрана: GUI рисуется в пикселях
        // буфера рендера (0.8 от экрана), поэтому на телефоне текст и слоты
        // получаются крошечными. density 2.75 (обычный телефон) → ~2.9.
        try {
            float density = a.getResources().getDisplayMetrics().density;
            org.maintir.engine.UiScale.set(density * 1.05f);
        } catch (Throwable ignored) {
            org.maintir.engine.UiScale.set(1.0f);
        }
    }

    public static Activity getActivity() { return activity; }
    public static AssetManager getAssetManager() { return assetManager; }
    public static File getFilesDir() { return filesDir; }
    public static File getCacheDir() { return cacheDir; }

    public static double getTimeSeconds() {
        return (System.nanoTime() - START_NANOS) / 1_000_000_000.0;
    }

    public static int getWidth() { return width; }
    public static int getHeight() { return height; }

    public static void setWindowTitle(String title) {
        // Заголовка окна на Android нет. FPS рисуется прямо в HUD игры,
        // поэтому каждый кадр дёргать UI-поток незачем.
    }

    /** Размер слоя управления в пикселях экрана — для пересчёта касаний. */
    public static void setViewSize(int w, int h) {
        if (w > 0 && h > 0) {
            viewWidth = w;
            viewHeight = h;
        }
    }

    private static float viewScaleX() {
        return viewWidth > 0 ? (float) width / viewWidth : 1f;
    }

    private static float viewScaleY() {
        return viewHeight > 0 ? (float) height / viewHeight : 1f;
    }

    // =====================================================================
    //  EGL
    // =====================================================================

    /** Создаёт EGL-контекст ES 3.0 и первую поверхность. Вызывается из игрового потока. */
    public static boolean createEgl(Surface surface) {
        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                fail("eglGetDisplay вернул EGL_NO_DISPLAY");
                return false;
            }

            int[] version = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                fail("eglInitialize не удался");
                return false;
            }

            // MSAA ВЫКЛЮЧЕН. На мобильном GPU 4x-сглаживание при 1080p съедает
            // больше половины кадрового бюджета, а картинка и так рендерится
            // с понижением разрешения (см. GameSurfaceView) и растягивается.
            int[] configAttribs = {
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_DEPTH_SIZE, 24,
                    EGL14.EGL_SAMPLE_BUFFERS, 0,
                    EGL14.EGL_SAMPLES, 0,
                    EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT_KHR
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];

            boolean ok = EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1,
                    numConfigs, 0);
            if (!ok || numConfigs[0] == 0) {
                fail("Не найден EGL-конфиг с OpenGL ES 3.0");
                return false;
            }
            eglConfig = configs[0];

            // Проверяем, что у конфига реально есть буфер глубины. Без него
            // мир рисуется «слоями»: дальние блоки перекрывают ближние.
            int[] depthBits = new int[1];
            EGL14.eglGetConfigAttrib(eglDisplay, eglConfig, EGL14.EGL_DEPTH_SIZE, depthBits, 0);
            if (depthBits[0] < 16) {
                fail("У EGL-конфига нет буфера глубины (depth=" + depthBits[0] + ")");
                return false;
            }

            int[] contextAttribs = {
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
                    EGL14.EGL_NONE
            };
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT,
                    contextAttribs, 0);
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                fail("eglCreateContext вернул EGL_NO_CONTEXT");
                return false;
            }

            eglSurface = createWindowSurface(surface);
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                fail("eglCreateWindowSurface не удался");
                return false;
            }

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                fail("eglMakeCurrent не удался");
                return false;
            }

            // Явно просим вертикальную синхронизацию (иначе на части
            // устройств кадры уходят в очередь и появляется «рвань»).
            try {
                EGL14.eglSwapInterval(eglDisplay, 1);
            } catch (Throwable ignored) {}

            surfaceReady = true;
            pendingSurface = null;
            return true;
        } catch (Throwable t) {
            fail(t.toString());
            return false;
        }
    }

    private static EGLSurface createWindowSurface(Surface surface) {
        int[] attribs = {EGL14.EGL_NONE};
        return EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surface, attribs, 0);
    }

    private static void fail(String message) {
        eglFailed = true;
        eglError = message;
        System.err.println("[Maintir] EGL error: " + message);
    }

    public static String getEglError() { return eglError; }
    public static boolean isEglFailed() { return eglFailed; }

    /** Своп буферов; здесь же ждём, пока приложение на паузе или поверхность пропала. */
    public static void swapBuffers() {
        while (true) {
            synchronized (SURFACE_LOCK) {
                while ((paused || !surfaceReady) && !exitRequested) {
                    try {
                        SURFACE_LOCK.wait(100);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (exitRequested) return;

                if (pendingSurface != null) {
                    if (eglSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE,
                                EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                        EGL14.eglDestroySurface(eglDisplay, eglSurface);
                        eglSurface = EGL14.EGL_NO_SURFACE;
                    }
                    eglSurface = createWindowSurface(pendingSurface);
                    pendingSurface = null;
                    if (eglSurface == EGL14.EGL_NO_SURFACE
                            || !EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                        surfaceReady = false;
                        continue;
                    }
                }

                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    // ВАЖНО: viewport выставляется здесь, на игровом потоке.
                    // Колбэк изменения размера приходит в UI-поток, где
                    // GL-контекст не текущий, и glViewport оттуда молча
                    // игнорируется — из-за этого картинка «застревала» в
                    // старом прямоугольнике после скрытия системных панелей.
                    android.opengl.GLES30.glViewport(0, 0, width, height);
                    EGL14.eglSwapBuffers(eglDisplay, eglSurface);
                }
                return;
            }
        }
    }

    public static void destroyEgl() {
        synchronized (SURFACE_LOCK) {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface);
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext);
                }
                EGL14.eglTerminate(eglDisplay);
            }
            eglDisplay = EGL14.EGL_NO_DISPLAY;
            eglContext = EGL14.EGL_NO_CONTEXT;
            eglSurface = EGL14.EGL_NO_SURFACE;
        }
    }

    // =====================================================================
    //  Жизненный цикл поверхности
    // =====================================================================

    public static void onSurfaceCreated(Surface surface, int w, int h) {
        synchronized (SURFACE_LOCK) {
            pendingSurface = surface;
            setSurfaceSize(w, h);
            surfaceReady = true;
            SURFACE_LOCK.notifyAll();
        }
    }

    public static void onSurfaceChanged(int w, int h) {
        setSurfaceSize(w, h);
    }

    public static void onSurfaceDestroyed() {
        synchronized (SURFACE_LOCK) {
            surfaceReady = false;
            pendingSurface = null;
            SURFACE_LOCK.notifyAll();
        }
    }

    public static void setSurfaceSize(int w, int h) {
        if (w <= 0 || h <= 0) return;
        width = w;
        height = h;
        GLFWFramebufferSizeCallbackI cb = framebufferSizeCallback;
        if (cb != null) cb.invoke(1L, w, h);
    }

    public static void setPaused(boolean value) {
        paused = value;
        synchronized (SURFACE_LOCK) {
            SURFACE_LOCK.notifyAll();
        }
    }

    public static boolean isPaused() { return paused; }

    // =====================================================================
    //  Ввод
    // =====================================================================

    public static void setKey(int key, boolean down) {
        if (key >= 0 && key < KEYS.length()) KEYS.set(key, down ? 1 : 0);
    }

    public static boolean isKeyDown(int key) {
        return key >= 0 && key < KEYS.length() && KEYS.get(key) != 0;
    }

    public static void clearKeys() {
        for (int i = 0; i < KEYS.length(); i++) KEYS.set(i, 0);
        mouseLeft = false;
        mouseRight = false;
    }

    public static void setMouseButton(int button, boolean down) {
        if (button == 0) mouseLeft = down;
        else if (button == 1) mouseRight = down;
    }

    public static boolean isMouseDown(int button) {
        if (button == 0) return mouseLeft;
        if (button == 1) return mouseRight;
        return false;
    }

    public static void getCursor(double[] xpos, double[] ypos) {
        if (xpos != null) xpos[0] = cursorX;
        if (ypos != null) ypos[0] = cursorY;
        lastReturnedX = cursorX;
        lastReturnedY = cursorY;
    }

    /** Абсолютная позиция курсора (для меню и интерфейса). */
    public static void setCursor(double x, double y) {
        // Касания приходят в пикселях экрана, а интерфейс игры считает
        // координаты в пикселях буфера рендера (он меньше экрана).
        cursorX = x * viewScaleX();
        cursorY = y * viewScaleY();
    }

    /** Смещение взгляда свайпом (для игры). */
    public static void addLook(float dx, float dy) {
        if (cursorDisabled) {
            cursorX += dx * LOOK_SCALE;
            cursorY += dy * LOOK_SCALE;
        } else {
            cursorX += dx;
            cursorY += dy;
        }
    }

    public static void setCursorMode(int mode) {
        boolean disabled = (mode == 0x00034003); // GLFW_CURSOR_DISABLED
        if (disabled && !cursorDisabled) {
            // Не даём камере дёрнуться на первом кадре после входа в игру.
            cursorX = lastReturnedX;
            cursorY = lastReturnedY;
        }
        cursorDisabled = disabled;
    }

    public static boolean isCursorDisabled() { return cursorDisabled; }

    public static void addScroll(double amount) {
        scrollAccum += amount;
        GLFWScrollCallbackI cb = scrollCallback;
        if (cb != null) cb.invoke(1L, 0.0, amount);
    }

    public static double consumeScroll() {
        double s = scrollAccum;
        scrollAccum = 0;
        return s;
    }

    public static void setFramebufferSizeCallback(GLFWFramebufferSizeCallbackI cb) {
        framebufferSizeCallback = cb;
        // Сообщаем игре актуальный размер сразу после регистрации колбэка.
        if (cb != null) cb.invoke(1L, width, height);
    }

    public static void setScrollCallback(GLFWScrollCallbackI cb) {
        scrollCallback = cb;
    }

    // =====================================================================
    //  Выход
    // =====================================================================

    public static boolean isExitRequested() { return exitRequested; }

    public static void requestExit(boolean value) {
        exitRequested = value;
        if (value) {
            synchronized (SURFACE_LOCK) {
                SURFACE_LOCK.notifyAll();
            }
        }
    }
}
