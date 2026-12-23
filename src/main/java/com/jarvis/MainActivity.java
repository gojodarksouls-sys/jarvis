package com.jarvis;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    boolean pediu = false, ouvir = false;
    TextToSpeech voz;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ouvir = getIntent().getBooleanExtra("ouvir", false);
        if (!ouvir) return;
        voz = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) voz.setLanguage(new Locale("pt", "BR"));
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
        try {
            startActivityForResult(i, 1);
        } catch (ActivityNotFoundException e) {
            finish();
        }
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent dados) {
        if (resultado != RESULT_OK || dados == null) {
            finish();
            return;
        }
        String ordem = dados.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS).get(0).toLowerCase();
        String resposta = "Você disse: " + ordem;
        String site = null;
        int espera = 5000;
        if (ordem.contains("horas")) {
            resposta = "Agora são " + new SimpleDateFormat("HH:mm").format(new Date());
        } else if (ordem.contains("lanterna") && !ordem.startsWith("desenh")) {
            boolean ligar = !ordem.matches(".*(deslig|apag).*");
            try {
                android.hardware.camera2.CameraManager cm =
                    (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
                cm.setTorchMode(cm.getCameraIdList()[0], ligar);
                resposta = ligar ? "Lanterna ligada" : "Lanterna desligada";
            } catch (Exception e) {
                resposta = "Não consegui mexer na lanterna";
            }
        } else if (ordem.matches(".*(print|captura).*") && !ordem.startsWith("desenh")) {
            if (Print.ativo == null) {
                resposta = "Ative o Jarvis na acessibilidade";
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else {
                resposta = "";
                espera = 0;
                Print.ativo.tirar();
            }
        } else if (ordem.contains("youtube")) {
            resposta = "Abrindo o YouTube";
            site = "https://www.youtube.com";
        }
        voz.speak(resposta, TextToSpeech.QUEUE_FLUSH, null, "r");
        if (site != null) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(site)));
        new Handler(Looper.getMainLooper()).postDelayed(this::finish, espera);
    }

    @Override
    protected void onDestroy() {
        if (voz != null) voz.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ouvir) return;
        if (Settings.canDrawOverlays(this)) {
            startService(new Intent(this, Bolinha.class));
            finish();
        } else if (!pediu) {
            pediu = true;
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    public static class Print extends android.accessibilityservice.AccessibilityService {
        static Print ativo;

        @Override
        protected void onServiceConnected() { ativo = this; }

        @Override
        public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent e) { }

        @Override
        public void onInterrupt() { }

        @Override
        public void onDestroy() {
            ativo = null;
            super.onDestroy();
        }

        void tirar() {
            final Handler h = new Handler(Looper.getMainLooper());
            h.postDelayed(() -> {
                if (Bolinha.bola != null) Bolinha.bola.setVisibility(View.INVISIBLE);
                h.postDelayed(() -> {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
                    h.postDelayed(() -> {
                        if (Bolinha.bola != null) Bolinha.bola.setVisibility(View.VISIBLE);
                    }, 1000);
                }, 500);
            }, 1500);
        }
    }

    public static class Bolinha extends Service {
        static View bola;
        float inicioX, inicioY;
        boolean arrastou;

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
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    inicioX = e.getRawX();
                    inicioY = e.getRawY();
                    arrastou = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    if (Math.hypot(e.getRawX() - inicioX, e.getRawY() - inicioY) > 25)
                        arrastou = true;
                    if (arrastou) {
                        Rect tela = wm.getMaximumWindowMetrics().getBounds();
                        p.x = (int) e.getRawX() - tela.width() / 2;
                        p.y = (int) e.getRawY() - tela.height() / 2;
                        wm.updateViewLayout(bola, p);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !arrastou) {
                    Intent i = new Intent(this, MainActivity.class);
                    i.putExtra("ouvir", true);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                }
                return true;
            });
            wm.addView(bola, p);
        }
    }
}
