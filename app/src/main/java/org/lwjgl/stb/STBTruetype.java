package org.lwjgl.stb;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;

import org.maintir.android.AndroidBridge;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Замена stb_truetype: запекает атлас шрифта средствами Android (Canvas/Paint)
 * и заполняет те же метрики, что и stbtt_BakeFontBitmap.
 */
public final class STBTruetype {

    private STBTruetype() {}

    public static boolean stbtt_InitFont(STBTTFontinfo info, ByteBuffer data) {
        try {
            Typeface tf = null;

            // Основной путь: шрифт лежит в assets/fonts/arial.ttf.
            try {
                if (AndroidBridge.getAssetManager() != null) {
                    tf = Typeface.createFromAsset(AndroidBridge.getAssetManager(), "fonts/arial.ttf");
                }
            } catch (Throwable ignored) {
            }

            // Резерв: записать байты во временный файл и загрузить оттуда.
            if (tf == null) {
                ByteBuffer src = data.duplicate();
                byte[] bytes = new byte[src.remaining()];
                src.get(bytes);
                File f = new File(AndroidBridge.getCacheDir(), "maintir_font.ttf");
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(bytes);
                }
                tf = Typeface.createFromFile(f);
            }

            if (tf == null) return false;
            info.typeface = tf;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static float stbtt_ScaleForPixelHeight(STBTTFontinfo info, float height) {
        info.pixelHeight = height;
        return 1.0f;
    }

    public static void stbtt_GetFontVMetrics(STBTTFontinfo info, IntBuffer ascent,
                                             IntBuffer descent, IntBuffer lineGap) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(info.typeface);
        paint.setTextSize(info.pixelHeight);
        Paint.FontMetrics fm = paint.getFontMetrics();
        if (ascent != null) ascent.put(0, Math.round(-fm.ascent));
        if (descent != null) descent.put(0, Math.round(fm.descent));
        if (lineGap != null) lineGap.put(0, 0);
    }

    public static int stbtt_BakeFontBitmap(ByteBuffer data, float pixelHeight,
                                           ByteBuffer pixels, int pw, int ph,
                                           int firstChar, STBTTBakedChar.Buffer chardata) {
        try {
            Typeface tf = Typeface.createFromAsset(AndroidBridge.getAssetManager(), "fonts/arial.ttf");

            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(tf);
            paint.setTextSize(pixelHeight);
            paint.setColor(0xFFFFFFFF);
            paint.setStyle(Paint.Style.FILL);

            Bitmap atlas = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(atlas);
            canvas.drawColor(0x00000000);

            Rect rect = new Rect();
            int shelfX = 1, shelfY = 1, shelfH = 0;
            int baked = 0;

            int count = chardata.capacity();
            for (int c = firstChar; c < count; c++) {
                String s = String.valueOf((char) c);

                float advance = paint.measureText(s);
                if (!(advance > 0f)) advance = pixelHeight * 0.3f;

                paint.getTextBounds(s, 0, 1, rect);
                int gw = rect.width();
                int gh = rect.height();

                int cellW = gw + 2;
                int cellH = gh + 2;

                STBTTBakedChar ch = chardata.get(c);
                ch.xadvance = advance;

                if (gw <= 0 || gh <= 0) {
                    // Пробел и прочие глифы без «чернил» — только ширина.
                    ch.x0 = 0; ch.y0 = 0; ch.x1 = 0; ch.y1 = 0;
                    ch.xoff = 0; ch.yoff = 0;
                    continue;
                }

                if (shelfX + cellW >= pw) {
                    shelfX = 1;
                    shelfY += shelfH + 1;
                    shelfH = 0;
                }
                if (shelfY + cellH >= ph) {
                    // Атлас переполнен: оставляем глиф пустым, но с шириной.
                    ch.x0 = 0; ch.y0 = 0; ch.x1 = 0; ch.y1 = 0;
                    ch.xoff = 0; ch.yoff = 0;
                    continue;
                }

                float drawX = shelfX + 1 - rect.left;
                float drawY = shelfY + 1 - rect.top;
                canvas.drawText(s, drawX, drawY, paint);

                ch.x0 = (short) shelfX;
                ch.y0 = (short) shelfY;
                ch.x1 = (short) (shelfX + cellW);
                ch.y1 = (short) (shelfY + cellH);
                ch.xoff = rect.left;
                ch.yoff = rect.top;
                ch.xoff2 = rect.left + cellW;
                ch.yoff2 = rect.top + cellH;

                shelfX += cellW + 1;
                shelfH = Math.max(shelfH, cellH);
                baked++;
            }

            // Переносим альфа-канал в буфер (формат GL_RED, строки сверху вниз — как в stb).
            int[] row = new int[pw];
            for (int y = 0; y < ph; y++) {
                atlas.getPixels(row, 0, pw, 0, y, pw, 1);
                int base = y * pw;
                for (int x = 0; x < pw; x++) {
                    pixels.put(base + x, (byte) ((row[x] >>> 24) & 0xFF));
                }
            }
            atlas.recycle();
            return baked;
        } catch (Throwable t) {
            return -1;
        }
    }
}
