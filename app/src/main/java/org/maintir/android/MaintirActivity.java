package org.maintir.android;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.maintir.Main;

/** Главная Activity: полноэкранная игра + сенсорное управление. */
public class MaintirActivity extends Activity {

    private GameSurfaceView surfaceView;
    private TouchControls controls;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AndroidBridge.init(this);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);

        FrameLayout root = new FrameLayout(this);

        surfaceView = new GameSurfaceView(this);
        root.addView(surfaceView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        controls = new TouchControls(this);
        root.addView(controls, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        hideSystemUi();
    }

    private void hideSystemUi() {
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            decor.getWindowInsetsController().hide(
                    android.view.WindowInsets.Type.systemBars()
                            | android.view.WindowInsets.Type.displayCutout());
            decor.getWindowInsetsController().setSystemBarsBehavior(
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        } else {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AndroidBridge.setPaused(false);
        hideSystemUi();
    }

    @Override
    protected void onPause() {
        AndroidBridge.clearKeys();
        AndroidBridge.setPaused(true);
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (!Main.mobileOnBack()) {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        AndroidBridge.requestExit(true);
        super.onDestroy();
    }

    void showFatalError(String message) {
        final String text = (message == null || message.isEmpty())
                ? "Неизвестная ошибка" : message;
        android.util.Log.e("Maintir", text);

        runOnUiThread(() -> {
            try {
                // Дублируем в файл — пригодится, если текст не влезет на экран.
                try (java.io.FileOutputStream out =
                             new java.io.FileOutputStream(new java.io.File(getFilesDir(), "last_error.txt"))) {
                    out.write(text.getBytes("UTF-8"));
                } catch (Throwable ignored) {}

                android.widget.LinearLayout box = new android.widget.LinearLayout(this);
                box.setOrientation(android.widget.LinearLayout.VERTICAL);
                box.setBackgroundColor(0xFF101418);

                android.widget.TextView tv = new android.widget.TextView(this);
                tv.setText(text);
                tv.setTextColor(0xFFE8E8E8);
                tv.setTextSize(11f);
                tv.setTypeface(android.graphics.Typeface.MONOSPACE);
                tv.setTextIsSelectable(true);
                tv.setPadding(24, 24, 24, 24);

                android.widget.ScrollView scroll = new android.widget.ScrollView(this);
                scroll.addView(tv);
                box.addView(scroll, new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

                android.widget.Button copy = new android.widget.Button(this);
                copy.setText("КОПИРОВАТЬ ТЕКСТ ОШИБКИ");
                copy.setOnClickListener(v -> {
                    try {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Maintir error", text));
                        Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {}
                });
                box.addView(copy, new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT));

                android.view.ViewGroup content =
                        (android.view.ViewGroup) findViewById(android.R.id.content);
                content.addView(box, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
            } catch (Throwable ignored) {
                try {
                    Toast.makeText(this, text, Toast.LENGTH_LONG).show();
                } catch (Throwable ignored2) {}
            }
        });
    }
}
