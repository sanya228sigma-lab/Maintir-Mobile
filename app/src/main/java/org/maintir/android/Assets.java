package org.maintir.android;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Доступ к ресурсам игры, упакованным в assets/ APK.
 * Заменяет Class.getResourceAsStream, который на Android не видит assets.
 */
public final class Assets {

    private Assets() {}

    public static InputStream open(String path) throws IOException {
        if (path == null) throw new IOException("Пустой путь к ресурсу");
        String name = path.startsWith("/") ? path.substring(1) : path;
        return AndroidBridge.getAssetManager().open(name);
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, in.available()));
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }
}
