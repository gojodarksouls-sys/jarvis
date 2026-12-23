package com.jarvis;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.IBinder;
import android.provider.Settings;
import android.view.*;

public class MainActivity extends Activity {
    boolean pediu = false;

    @Override
    protected void onResume() {
        super.onResume();
        if (Settings.canDrawOverlays(this)) {
            startService(new Intent(this, Bolinha.class));
            finish();
        } else if (!pediu) {
            pediu = true;
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    public static class Bolinha extends Service {
        View bola;

        @Override
        public IBinder onBind(Intent i) { return null; }

        @Override
        public void onCreate() {
            super.onCreate();
            final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            bola = new View(this);
            GradientDrawable forma = new GradientDrawable();
            forma.setShape(GradientDrawable.OVAL);
            forma.setColor(Color.rgb(79, 209, 238));
            forma.setStroke(8, Color.WHITE);
            bola.setBackground(forma);

            final WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                    170, 170,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);

            bola.setOnTouchListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    Rect tela = wm.getMaximumWindowMetrics().getBounds();
                    p.x = (int) e.getRawX() - tela.width() / 2;
                    p.y = (int) e.getRawY() - tela.height() / 2;
                    wm.updateViewLayout(bola, p);
                }
                return true;
            });
            wm.addView(bola, p);
        }
    }
}
