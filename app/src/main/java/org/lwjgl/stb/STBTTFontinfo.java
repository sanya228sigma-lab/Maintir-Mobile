package org.lwjgl.stb;

import android.graphics.Typeface;

/** Замена stbtt_fontinfo: хранит Typeface, загруженный из TTF-байтов. */
public final class STBTTFontinfo {

    Typeface typeface;
    float pixelHeight = 64f;

    public STBTTFontinfo() {}

    public static STBTTFontinfo create() {
        return new STBTTFontinfo();
    }

    public void free() {
        typeface = null;
    }
}
