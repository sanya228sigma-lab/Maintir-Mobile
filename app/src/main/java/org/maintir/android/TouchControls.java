package org.maintir.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import org.lwjgl.glfw.GLFW;
import org.maintir.Main;

import java.util.ArrayList;
import java.util.List;

/**
 * Экранное сенсорное управление:
 *  - левый джойстик — ходьба/бег,
 *  - свайп по свободному месту — обзор,
 *  - кнопки: удар, поставить блок, прыжок, пауза, инвентарь, режим, слоты.
 *
 * В меню касание работает как клик мышью по координате пальца.
 */
public class TouchControls extends View {

    private static final int ROLE_NONE = 0;
    private static final int ROLE_JOY = 1;
    private static final int ROLE_LOOK = 2;
    private static final int ROLE_BUTTON = 3;
    private static final int ROLE_TAP = 4;

    private static final int TYPE_KEY = 0;
    private static final int TYPE_MOUSE = 1;
    private static final int TYPE_ACTION = 2;

    private static final int ACT_PAUSE = 1;
    private static final int ACT_INVENTORY = 2;
    private static final int ACT_MODE = 3;
    private static final int ACT_SLOT_PREV = 4;
    private static final int ACT_SLOT_NEXT = 5;

    private static final class Button {
        final String label;
        final int type;
        final int code;
        float cx, cy, r;
        boolean down;

        Button(String label, int type, int code) {
            this.label = label;
            this.type = type;
            this.code = code;
        }
    }

    private final List<Button> buttons = new ArrayList<>();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float joyCx, joyCy, joyR, knobR;
    private float knobX, knobY;
    private boolean joyActive = false;

    private final int[] pointerRole = new int[32];
    private final float[] lookLastX = new float[32];
    private final float[] lookLastY = new float[32];
    private final Button[] pointerButton = new Button[32];
    private final long[] tapDownTime = new long[32];
    private int tapToken = 0;

    private float density;

    public TouchControls(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setBackgroundColor(Color.TRANSPARENT);
        setWillNotDraw(false);

        buttons.add(new Button("ПАУЗА", TYPE_ACTION, ACT_PAUSE));
        buttons.add(new Button("ИНВ", TYPE_ACTION, ACT_INVENTORY));
        buttons.add(new Button("РЕЖ", TYPE_ACTION, ACT_MODE));
        buttons.add(new Button("<", TYPE_ACTION, ACT_SLOT_PREV));
        buttons.add(new Button(">", TYPE_ACTION, ACT_SLOT_NEXT));
        buttons.add(new Button("УДАР", TYPE_MOUSE, 0));
        buttons.add(new Button("СТАВ", TYPE_MOUSE, 1));
        buttons.add(new Button("ПРЫЖ", TYPE_KEY, GLFW.GLFW_KEY_SPACE));

        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2.5f * density);
        text.setColor(Color.WHITE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(13f * density);
        text.setShadowLayer(3f * density, 0f, 1f * density, Color.BLACK);

        startRedrawLoop();
    }

    private void startRedrawLoop() {
        postDelayed(new Runnable() {
            @Override
            public void run() {
                invalidate();
                postDelayed(this, 120);
            }
        }, 120);
    }

    private boolean gameControlsVisible() {
        Main.GameState st = Main.getState();
        return st == Main.GameState.GAME || st == Main.GameState.CONSOLE;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);

        // Касания приходят в пикселях экрана; игра рисует в буфер меньшего
        // разрешения, поэтому запоминаем размер слоя для пересчёта координат.
        AndroidBridge.setViewSize(w, h);

        float min = Math.min(w, h);
        joyCx = w * 0.16f;
        joyCy = h * 0.68f;
        joyR = min * 0.17f;
        knobR = joyR * 0.42f;
        knobX = joyCx;
        knobY = joyCy;

        setButton(0, w * 0.955f, h * 0.09f, min * 0.045f);  // ПАУЗА
        setButton(1, w * 0.870f, h * 0.09f, min * 0.045f);  // ИНВ
        setButton(2, w * 0.785f, h * 0.09f, min * 0.045f);  // РЕЖ
        setButton(3, w * 0.955f, h * 0.45f, min * 0.040f);  // слот <
        setButton(4, w * 0.955f, h * 0.56f, min * 0.040f);  // слот >
        setButton(5, w * 0.865f, h * 0.64f, min * 0.085f);  // УДАР
        setButton(6, w * 0.720f, h * 0.82f, min * 0.075f);  // СТАВ
        setButton(7, w * 0.875f, h * 0.84f, min * 0.075f);  // ПРЫЖ
    }

    private void setButton(int index, float cx, float cy, float r) {
        Button b = buttons.get(index);
        b.cx = cx;
        b.cy = cy;
        b.r = r;
    }

    // =====================================================================
    //  Отрисовка
    // =====================================================================

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!gameControlsVisible()) return;

        // --- джойстик ---
        fill.setColor(0x33FFFFFF);
        canvas.drawCircle(joyCx, joyCy, joyR, fill);
        stroke.setColor(0x88FFFFFF);
        canvas.drawCircle(joyCx, joyCy, joyR, stroke);
        fill.setColor(joyActive ? 0xCCFFFFFF : 0x77FFFFFF);
        canvas.drawCircle(knobX, knobY, knobR, fill);

        // --- кнопки ---
        for (Button b : buttons) {
            fill.setColor(b.down ? 0x99FFFFFF : 0x44FFFFFF);
            canvas.drawCircle(b.cx, b.cy, b.r, fill);
            stroke.setColor(b.down ? 0xFFFFFFFF : 0x99FFFFFF);
            canvas.drawCircle(b.cx, b.cy, b.r, stroke);

            float ty = b.cy + text.getTextSize() * 0.35f;
            canvas.drawText(b.label, b.cx, ty, text);
        }
    }

    // =====================================================================
    //  Ввод
    // =====================================================================

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int i = e.getActionIndex();
            handleDown(e.getPointerId(i), e.getX(i), e.getY(i));
        } else if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < e.getPointerCount(); i++) {
                handleMove(e.getPointerId(i), e.getX(i), e.getY(i));
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            int i = e.getActionIndex();
            handleUp(e.getPointerId(i));
        }

        invalidate();
        return true;
    }

    private void handleDown(int id, float x, float y) {
        if (id < 0 || id >= pointerRole.length) return;
        pointerRole[id] = ROLE_NONE;
        pointerButton[id] = null;

        if (gameControlsVisible()) {
            for (Button b : buttons) {
                float dx = x - b.cx, dy = y - b.cy;
                if (dx * dx + dy * dy <= (b.r * 1.25f) * (b.r * 1.25f)) {
                    pointerRole[id] = ROLE_BUTTON;
                    pointerButton[id] = b;
                    b.down = true;
                    pressButton(b, true);
                    return;
                }
            }

            float dx = x - joyCx, dy = y - joyCy;
            if (dx * dx + dy * dy <= (joyR * 1.35f) * (joyR * 1.35f)) {
                pointerRole[id] = ROLE_JOY;
                joyActive = true;
                updateJoystick(x, y);
                return;
            }

            pointerRole[id] = ROLE_LOOK;
            lookLastX[id] = x;
            lookLastY[id] = y;
            return;
        }

        // Меню, пауза, инвентарь, экран смерти — касание = клик мышью.
        pointerRole[id] = ROLE_TAP;
        tapDownTime[id] = System.currentTimeMillis();
        AndroidBridge.setCursor(x, y);
        AndroidBridge.setMouseButton(0, true);
    }

    private void handleMove(int id, float x, float y) {
        if (id < 0 || id >= pointerRole.length) return;

        switch (pointerRole[id]) {
            case ROLE_JOY -> updateJoystick(x, y);
            case ROLE_LOOK -> {
                float dx = x - lookLastX[id];
                float dy = y - lookLastY[id];
                lookLastX[id] = x;
                lookLastY[id] = y;
                AndroidBridge.addLook(dx, dy);
            }
            case ROLE_TAP -> AndroidBridge.setCursor(x, y);
            default -> { }
        }
    }

    private void handleUp(int id) {
        if (id < 0 || id >= pointerRole.length) return;

        switch (pointerRole[id]) {
            case ROLE_JOY -> {
                joyActive = false;
                knobX = joyCx;
                knobY = joyCy;
                clearMoveKeys();
            }
            case ROLE_BUTTON -> {
                Button b = pointerButton[id];
                if (b != null) {
                    b.down = false;
                    pressButton(b, false);
                }
                pointerButton[id] = null;
            }
            case ROLE_TAP -> {
                // Держим «нажатие» минимум 90 мс, чтобы меню успело его увидеть.
                final int token = ++tapToken;
                long elapsed = System.currentTimeMillis() - tapDownTime[id];
                long delay = Math.max(0, 90 - elapsed);
                postDelayed(() -> {
                    if (token == tapToken) AndroidBridge.setMouseButton(0, false);
                }, delay);
            }
            default -> { }
        }
        pointerRole[id] = ROLE_NONE;
    }

    private void pressButton(Button b, boolean down) {
        switch (b.type) {
            case TYPE_KEY -> AndroidBridge.setKey(b.code, down);
            case TYPE_MOUSE -> AndroidBridge.setMouseButton(b.code, down);
            case TYPE_ACTION -> {
                if (!down) return;
                switch (b.code) {
                    case ACT_PAUSE -> Main.mobileTogglePause();
                    case ACT_INVENTORY -> Main.mobileToggleInventory();
                    case ACT_MODE -> Main.mobileCycleMode();
                    case ACT_SLOT_PREV -> Main.mobileCycleSlot(-1);
                    case ACT_SLOT_NEXT -> Main.mobileCycleSlot(1);
                    default -> { }
                }
            }
            default -> { }
        }
    }

    private void updateJoystick(float x, float y) {
        float dx = x - joyCx;
        float dy = y - joyCy;
        float dist = (float) Math.hypot(dx, dy);
        if (dist < 1e-3f) dist = 1e-3f;

        float clamped = Math.min(dist, joyR);
        knobX = joyCx + dx / dist * clamped;
        knobY = joyCy + dy / dist * clamped;

        float mag = Math.min(1f, dist / joyR);
        if (mag < 0.18f) {
            clearMoveKeys();
            return;
        }

        float ux = dx / dist;
        float uy = dy / dist;

        AndroidBridge.setKey(GLFW.GLFW_KEY_W, uy < -0.35f);
        AndroidBridge.setKey(GLFW.GLFW_KEY_S, uy > 0.35f);
        AndroidBridge.setKey(GLFW.GLFW_KEY_A, ux < -0.35f);
        AndroidBridge.setKey(GLFW.GLFW_KEY_D, ux > 0.35f);
        AndroidBridge.setKey(GLFW.GLFW_KEY_LEFT_SHIFT, mag > 0.86f);
    }

    private void clearMoveKeys() {
        AndroidBridge.setKey(GLFW.GLFW_KEY_W, false);
        AndroidBridge.setKey(GLFW.GLFW_KEY_S, false);
        AndroidBridge.setKey(GLFW.GLFW_KEY_A, false);
        AndroidBridge.setKey(GLFW.GLFW_KEY_D, false);
        AndroidBridge.setKey(GLFW.GLFW_KEY_LEFT_SHIFT, false);
    }
}
