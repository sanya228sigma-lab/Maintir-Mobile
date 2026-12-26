package org.lwjgl.opengl;

/**
 * Замена org.lwjgl.opengl.GL.
 * На Android контекст создаёт EGL, поэтому createCapabilities() ничего не делает.
 */
public final class GL {

    private static final Capabilities CAPS = new Capabilities();

    private GL() {}

    public static Capabilities createCapabilities() {
        return CAPS;
    }

    public static Capabilities getCapabilities() {
        return CAPS;
    }

    /** Набор доступных расширений. Анизотропию отключаем — не во всех GLES-драйверах есть. */
    public static final class Capabilities {
        public final boolean GL_EXT_texture_filter_anisotropic = false;
        public final boolean GL_ARB_texture_filter_anisotropic = false;
        public final boolean OpenGL30 = true;
        public final boolean OpenGLES3 = true;
    }
}
