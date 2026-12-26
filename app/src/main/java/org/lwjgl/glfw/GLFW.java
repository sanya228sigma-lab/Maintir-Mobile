package org.lwjgl.glfw;

import org.maintir.android.AndroidBridge;

/**
 * Android-совместимая замена GLFW.
 * Окно — это поверхность SurfaceView; ввод приходит из TouchControls.
 */
public final class GLFW {

    private GLFW() {}

    // --- Коды клавиш (значения как в настоящем GLFW) ---
    public static final int GLFW_RELEASE = 0;
    public static final int GLFW_PRESS = 1;
    public static final int GLFW_REPEAT = 2;

    public static final int GLFW_KEY_SPACE = 32;
    public static final int GLFW_KEY_APOSTROPHE = 39;
    public static final int GLFW_KEY_COMMA = 44;
    public static final int GLFW_KEY_MINUS = 45;
    public static final int GLFW_KEY_PERIOD = 46;
    public static final int GLFW_KEY_SLASH = 47;
    public static final int GLFW_KEY_0 = 48;
    public static final int GLFW_KEY_1 = 49;
    public static final int GLFW_KEY_2 = 50;
    public static final int GLFW_KEY_3 = 51;
    public static final int GLFW_KEY_4 = 52;
    public static final int GLFW_KEY_5 = 53;
    public static final int GLFW_KEY_6 = 54;
    public static final int GLFW_KEY_7 = 55;
    public static final int GLFW_KEY_8 = 56;
    public static final int GLFW_KEY_9 = 57;
    public static final int GLFW_KEY_SEMICOLON = 59;
    public static final int GLFW_KEY_EQUAL = 61;
    public static final int GLFW_KEY_A = 65;
    public static final int GLFW_KEY_B = 66;
    public static final int GLFW_KEY_C = 67;
    public static final int GLFW_KEY_D = 68;
    public static final int GLFW_KEY_E = 69;
    public static final int GLFW_KEY_F = 70;
    public static final int GLFW_KEY_G = 71;
    public static final int GLFW_KEY_H = 72;
    public static final int GLFW_KEY_I = 73;
    public static final int GLFW_KEY_J = 74;
    public static final int GLFW_KEY_K = 75;
    public static final int GLFW_KEY_L = 76;
    public static final int GLFW_KEY_M = 77;
    public static final int GLFW_KEY_N = 78;
    public static final int GLFW_KEY_O = 79;
    public static final int GLFW_KEY_P = 80;
    public static final int GLFW_KEY_Q = 81;
    public static final int GLFW_KEY_R = 82;
    public static final int GLFW_KEY_S = 83;
    public static final int GLFW_KEY_T = 84;
    public static final int GLFW_KEY_U = 85;
    public static final int GLFW_KEY_V = 86;
    public static final int GLFW_KEY_W = 87;
    public static final int GLFW_KEY_X = 88;
    public static final int GLFW_KEY_Y = 89;
    public static final int GLFW_KEY_Z = 90;
    public static final int GLFW_KEY_LEFT_BRACKET = 91;
    public static final int GLFW_KEY_BACKSLASH = 92;
    public static final int GLFW_KEY_RIGHT_BRACKET = 93;
    public static final int GLFW_KEY_GRAVE_ACCENT = 96;

    public static final int GLFW_KEY_ESCAPE = 256;
    public static final int GLFW_KEY_ENTER = 257;
    public static final int GLFW_KEY_TAB = 258;
    public static final int GLFW_KEY_BACKSPACE = 259;
    public static final int GLFW_KEY_INSERT = 260;
    public static final int GLFW_KEY_DELETE = 261;
    public static final int GLFW_KEY_RIGHT = 262;
    public static final int GLFW_KEY_LEFT = 263;
    public static final int GLFW_KEY_DOWN = 264;
    public static final int GLFW_KEY_UP = 265;
    public static final int GLFW_KEY_PAGE_UP = 266;
    public static final int GLFW_KEY_PAGE_DOWN = 267;
    public static final int GLFW_KEY_HOME = 268;
    public static final int GLFW_KEY_END = 269;
    public static final int GLFW_KEY_CAPS_LOCK = 280;
    public static final int GLFW_KEY_SCROLL_LOCK = 281;
    public static final int GLFW_KEY_PRINT_SCREEN = 282;
    public static final int GLFW_KEY_PAUSE = 283;
    public static final int GLFW_KEY_F1 = 290;
    public static final int GLFW_KEY_F2 = 291;
    public static final int GLFW_KEY_F3 = 292;
    public static final int GLFW_KEY_F4 = 293;
    public static final int GLFW_KEY_F5 = 294;
    public static final int GLFW_KEY_F6 = 295;
    public static final int GLFW_KEY_F7 = 296;
    public static final int GLFW_KEY_F8 = 297;
    public static final int GLFW_KEY_F9 = 298;
    public static final int GLFW_KEY_F10 = 299;
    public static final int GLFW_KEY_F11 = 300;
    public static final int GLFW_KEY_F12 = 301;
    public static final int GLFW_KEY_KP_0 = 320;
    public static final int GLFW_KEY_KP_1 = 321;
    public static final int GLFW_KEY_KP_2 = 322;
    public static final int GLFW_KEY_KP_3 = 323;
    public static final int GLFW_KEY_KP_4 = 324;
    public static final int GLFW_KEY_KP_5 = 325;
    public static final int GLFW_KEY_KP_6 = 326;
    public static final int GLFW_KEY_KP_7 = 327;
    public static final int GLFW_KEY_KP_8 = 328;
    public static final int GLFW_KEY_KP_9 = 329;
    public static final int GLFW_KEY_KP_DECIMAL = 330;
    public static final int GLFW_KEY_KP_DIVIDE = 331;
    public static final int GLFW_KEY_KP_MULTIPLY = 332;
    public static final int GLFW_KEY_KP_SUBTRACT = 333;
    public static final int GLFW_KEY_KP_ADD = 334;
    public static final int GLFW_KEY_KP_ENTER = 335;
    public static final int GLFW_KEY_KP_EQUAL = 336;
    public static final int GLFW_KEY_LEFT_SHIFT = 340;
    public static final int GLFW_KEY_LEFT_CONTROL = 341;
    public static final int GLFW_KEY_LEFT_ALT = 342;
    public static final int GLFW_KEY_LEFT_SUPER = 343;
    public static final int GLFW_KEY_RIGHT_SHIFT = 344;
    public static final int GLFW_KEY_RIGHT_CONTROL = 345;
    public static final int GLFW_KEY_RIGHT_ALT = 346;
    public static final int GLFW_KEY_RIGHT_SUPER = 347;

    public static final int GLFW_MOUSE_BUTTON_LEFT = 0;
    public static final int GLFW_MOUSE_BUTTON_RIGHT = 1;
    public static final int GLFW_MOUSE_BUTTON_MIDDLE = 2;

    // --- Константы окон/ввода ---
    public static final int GLFW_TRUE = 1;
    public static final int GLFW_FALSE = 0;

    public static final int GLFW_VISIBLE = 0x00020004;
    public static final int GLFW_RESIZABLE = 0x00020003;
    public static final int GLFW_SAMPLES = 0x0002100D;
    public static final int GLFW_DECORATED = 0x00020005;

    public static final int GLFW_CURSOR = 0x00033001;
    public static final int GLFW_CURSOR_NORMAL = 0x00034001;
    public static final int GLFW_CURSOR_HIDDEN = 0x00034002;
    public static final int GLFW_CURSOR_DISABLED = 0x00034003;

    private static boolean init = false;

    // ---------------- Окно ----------------

    public static boolean glfwInit() {
        init = true;
        return true;
    }

    public static void glfwDefaultWindowHints() {}

    public static void glfwWindowHint(int hint, int value) {}

    public static long glfwCreateWindow(int width, int height, CharSequence title,
                                        long monitor, long share) {
        return 1L;
    }

    public static void glfwMakeContextCurrent(long window) {}
    public static void glfwSwapInterval(int interval) {}
    public static void glfwShowWindow(long window) {}
    public static void glfwHideWindow(long window) {}
    public static void glfwDestroyWindow(long window) {}
    public static void glfwTerminate() { init = false; }

    public static void glfwPollEvents() {}

    /** Своп буферов + ожидание vsync/паузы. */
    public static void glfwSwapBuffers(long window) {
        AndroidBridge.swapBuffers();
    }

    public static boolean glfwWindowShouldClose(long window) {
        return AndroidBridge.isExitRequested();
    }

    public static void glfwSetWindowShouldClose(long window, boolean value) {
        AndroidBridge.requestExit(value);
    }

    public static void glfwSetWindowTitle(long window, CharSequence title) {
        AndroidBridge.setWindowTitle(title == null ? "" : title.toString());
    }

    public static long glfwGetPrimaryMonitor() { return 1L; }

    public static GLFWVidMode glfwGetVideoMode(long monitor) {
        return new GLFWVidMode(AndroidBridge.getWidth(), AndroidBridge.getHeight(), 60);
    }

    public static void glfwSetWindowMonitor(long window, long monitor, int x, int y,
                                            int width, int height, int refreshRate) {}
    public static void glfwSetWindowPos(long window, int x, int y) {}
    public static void glfwSetWindowSize(long window, int width, int height) {}

    public static void glfwSetFramebufferSizeCallback(long window,
                                                      GLFWFramebufferSizeCallbackI callback) {
        AndroidBridge.setFramebufferSizeCallback(callback);
    }

    public static void glfwSetScrollCallback(long window, GLFWScrollCallbackI callback) {
        AndroidBridge.setScrollCallback(callback);
    }

    // ---------------- Ввод ----------------

    public static int glfwGetKey(long window, int key) {
        return AndroidBridge.isKeyDown(key) ? GLFW_PRESS : GLFW_RELEASE;
    }

    public static int glfwGetMouseButton(long window, int button) {
        return AndroidBridge.isMouseDown(button) ? GLFW_PRESS : GLFW_RELEASE;
    }

    public static void glfwGetCursorPos(long window, double[] xpos, double[] ypos) {
        AndroidBridge.getCursor(xpos, ypos);
    }

    public static void glfwSetInputMode(long window, int mode, int value) {
        if (mode == GLFW_CURSOR) {
            AndroidBridge.setCursorMode(value);
        }
    }

    public static double glfwGetTime() {
        return AndroidBridge.getTimeSeconds();
    }
}
