package org.lwjgl.stb;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Замена stb_image: декодирует PNG/JPG через Android BitmapFactory
 * и отдаёт пиксели в формате RGBA (как stbi_load с req_comp=4).
 */
public final class STBImage {

    private STBImage() {}

    private static boolean flipVertically = false;
    private static String lastError = "";

    public static void stbi_set_flip_vertically_on_load(boolean flip) {
        flipVertically = flip;
    }

    public static String stbi_failure_reason() {
        return lastError;
    }

    public static void stbi_image_free(ByteBuffer data) {
        // Буферы Java собирает GC — освобождать вручную не нужно.
    }

    public static ByteBuffer stbi_load_from_memory(ByteBuffer data, IntBuffer x, IntBuffer y,
                                                   IntBuffer channelsInFile, int desiredChannels) {
        try {
            ByteBuffer src = data.duplicate();
            byte[] bytes = new byte[src.remaining()];
            src.get(bytes);

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            options.inPremultiplied = false;

            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (bitmap == null) {
                lastError = "BitmapFactory не смог декодировать изображение";
                return null;
            }

            int w = bitmap.getWidth();
            int h = bitmap.getHeight();

            // ARGB_8888 в памяти лежит как R,G,B,A — это ровно то, что нужно OpenGL.
            ByteBuffer pixels = ByteBuffer.allocateDirect(w * h * 4);
            bitmap.copyPixelsToBuffer(pixels);
            pixels.position(0);

            if (flipVertically) {
                pixels = flipRows(pixels, w, h);
            }

            bitmap.recycle();

            if (x != null) x.put(0, w);
            if (y != null) y.put(0, h);
            if (channelsInFile != null) channelsInFile.put(0, 4);
            return pixels;
        } catch (Throwable t) {
            lastError = t.toString();
            return null;
        }
    }

    private static ByteBuffer flipRows(ByteBuffer src, int w, int h) {
        int rowBytes = w * 4;
        ByteBuffer out = ByteBuffer.allocateDirect(src.capacity());
        byte[] row = new byte[rowBytes];
        for (int y = h - 1; y >= 0; y--) {
            src.position(y * rowBytes);
            src.get(row, 0, rowBytes);
            out.put(row, 0, rowBytes);
        }
        out.position(0);
        return out;
    }
}
