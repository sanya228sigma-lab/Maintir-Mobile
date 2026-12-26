package org.maintir.android;

import android.content.Context;
import android.graphics.Rect;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import org.maintir.Main;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * SurfaceView, в котором на отдельном потоке живёт вся игра.
 * EGL-контекст создаётся вручную (OpenGL ES 3.0), своп — в AndroidBridge.
 *
 * Поверхность рисуется в полном разрешении экрана. Производительность
 * поднимается за счёт ВЫКЛЮЧЕННОГО MSAA (см. AndroidBridge.createEgl) и
 * уменьшенной дальности прорисовки — это самый безопасный путь без риска
 * рассинхронизировать буфер с EGL-поверхностью.
 */
public class GameSurfaceView extends SurfaceView implements SurfaceHolder.Callback {

    /**
     * Доля разрешения буфера рендера. 0.8 — это 64% пикселей: на мобильном GPU
     * даёт ощутимый прирост FPS, а интерфейс остаётся читаемым (система
     * растягивает буфер на весь экран аппаратно).
     */
    private static final float RENDER_SCALE = 0.8f;

    private Thread gameThread;
    private boolean started = false;

    public GameSurfaceView(Context context) {
        super(context);
        getHolder().addCallback(this);
        setFocusable(true);
        setKeepScreenOn(true);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // Слой управления живёт в полном разрешении экрана — запоминаем его,
        // чтобы пересчитывать координаты касаний в координаты буфера.
        AndroidBridge.setViewSize(w, h);
        applyRenderScale(w, h);
    }

    /** Просим у SurfaceView буфер меньшего размера; система растянет его сама. */
    private void applyRenderScale(int w, int h) {
        if (w <= 0 || h <= 0) return;
        int rw = Math.max(320, Math.round(w * RENDER_SCALE)) & ~1;
        int rh = Math.max(180, Math.round(h * RENDER_SCALE)) & ~1;
        try {
            Rect cur = getHolder().getSurfaceFrame();
            if (cur.width() != rw || cur.height() != rh) {
                getHolder().setFixedSize(rw, rh);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        Surface surface = holder.getSurface();
        // Размер буфера — тот, что задал setFixedSize (может быть меньше экрана).
        Rect frame = holder.getSurfaceFrame();
        int w = frame.width() > 0 ? frame.width() : Math.round(getWidth() * RENDER_SCALE);
        int h = frame.height() > 0 ? frame.height() : Math.round(getHeight() * RENDER_SCALE);

        AndroidBridge.onSurfaceCreated(surface, w, h);

        if (!started) {
            started = true;
            startGame(surface);
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        AndroidBridge.onSurfaceChanged(width, height);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        AndroidBridge.onSurfaceDestroyed();
    }

    private void startGame(Surface surface) {
        gameThread = new Thread(() -> {
            boolean failed = false;
            try {
                if (!AndroidBridge.createEgl(surface)) {
                    failed = true;
                    fatal("Не удалось создать контекст OpenGL ES 3.0:\n"
                            + AndroidBridge.getEglError());
                    return;
                }
                Main.main(new String[0]);
            } catch (Throwable t) {
                failed = true;
                Log.e("Maintir", "Игра упала при запуске", t);
                fatal("Ошибка запуска игры:\n" + describe(t));
            } finally {
                AndroidBridge.destroyEgl();
                if (!failed) {
                    final MaintirActivity activity = (MaintirActivity) AndroidBridge.getActivity();
                    if (activity != null) {
                        activity.runOnUiThread(() -> {
                            try { activity.finish(); } catch (Throwable ignored) {}
                        });
                    }
                }
            }
        }, "MaintirGame");
        gameThread.setPriority(Thread.MAX_PRIORITY);
        gameThread.start();
    }

    /** Полный стек-трейс с цепочкой причин — чтобы ошибку было видно целиком. */
    private static String describe(Throwable t) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        t.printStackTrace(pw);
        pw.flush();

        StringBuilder sb = new StringBuilder(sw.toString());
        Throwable cause = t.getCause();
        int depth = 0;
        while (cause != null && depth < 6) {
            sb.append("\n--- причина ").append(depth + 1).append(" ---\n");
            StringWriter cw = new StringWriter();
            PrintWriter cpw = new PrintWriter(cw);
            cause.printStackTrace(cpw);
            cpw.flush();
            sb.append(cw);
            cause = cause.getCause();
            depth++;
        }
        return sb.toString();
    }

    private void fatal(String message) {
        final MaintirActivity activity = (MaintirActivity) AndroidBridge.getActivity();
        if (activity != null) activity.showFatalError(message);
    }
}
