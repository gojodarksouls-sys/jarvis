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
        ordem = ordem.replaceAll("ti(k|c|que) ?to(k|c|que)", "tiktok");
        if (conversando || ordem.contains("conversar")) {
            conversa(ordem);
            return;
        }
        String resposta = "Você disse: " + ordem;
        String site = null;
        if (ordem.matches("(pesquisar|pesquisa|pesquise|procurar|procura|procure) .+")) {
            String busca = ordem.replaceFirst("^\\S+ (por )?", "");
            resposta = "Abrindo a pesquisa";
            site = "https://www.google.com/search?q=" + Uri.encode(busca);
        } else if (ordem.matches("(tocar|toca|toque) .+")) {
            String musica = ordem.replaceFirst("^\\S+ ", "");
            resposta = "Abrindo a música";
            site = "https://www.youtube.com/results?search_query=" + Uri.encode(musica);
        } else if (ordem.contains("volume")) {
            android.media.AudioManager som =
                    (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            boolean menos = ordem.matches(".*(abaix|baix|diminu|menos).*");
            for (int n = 0; n < 3; n++)
                som.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                        menos ? android.media.AudioManager.ADJUST_LOWER
                                : android.media.AudioManager.ADJUST_RAISE,
                        android.media.AudioManager.FLAG_SHOW_UI);
            resposta = menos ? "Volume mais baixo" : "Volume mais alto";
        } else if (ordem.contains("horas")) {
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
        } else if (ordem.matches(".*\\b(tv|televisão|televisao)\\b.*") && !ordem.startsWith("desenh")) {
            resposta = "Abrindo controle da TV";
            int tecla = ordem.contains("deslig") ? 223 : ordem.contains("lig") ? 224 : 0;
            startActivity(new Intent(this, TV.class).putExtra("tecla", tecla));
        } else if (ordem.contains("youtube")) {
            resposta = "Abrindo o YouTube";
            site = "https://www.youtube.com";
        }
        if (!resposta.startsWith("Abrindo")) voz.speak(resposta, TextToSpeech.QUEUE_FLUSH, null, "r");
        if (site != null) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(site)));
        new Handler(Looper.getMainLooper()).postDelayed(this::finish, 5000);
    }

    boolean conversando = false;
    final org.json.JSONArray historico = new org.json.JSONArray();

    void conversa(String fala) {
        String chave = getSharedPreferences("ia", 0).getString("chave", "");
        if (chave.isEmpty()) {
            pedirChave();
        } else if (!conversando) {
            conversando = true;
            falarEOuvir("Pode falar");
        } else if (fala.matches(".*\\b(tchau|parar|encerrar|sair)\\b.*")) {
            voz.speak("Até mais", TextToSpeech.QUEUE_FLUSH, null, "r");
            new Handler(Looper.getMainLooper()).postDelayed(this::finish, 2500);
        } else {
            new Thread(() -> {
                String r;
                try {
                    r = perguntar(chave, fala);
                } catch (Exception e) {
                    r = null;
                    String erro = e.getMessage();
                    runOnUiThread(() -> {
                        android.widget.Toast.makeText(this, "Erro na IA: " + erro,
                                android.widget.Toast.LENGTH_LONG).show();
                        if (erro != null && erro.matches("(400|401|403).*"))
                            getSharedPreferences("ia", 0).edit().remove("chave").apply();
                        finish();
                    });
                }
                final String resposta = r;
                if (resposta != null) runOnUiThread(() -> falarEOuvir(resposta));
            }).start();
        }
    }

    void falarEOuvir(String texto) {
        voz.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
            public void onStart(String id) { }
            public void onError(String id) { runOnUiThread(() -> finish()); }
            public void onDone(String id) {
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
                    startActivityForResult(i, 1);
                });
            }
        });
        voz.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "c");
    }

    org.json.JSONObject parte(String texto) throws Exception {
        return new org.json.JSONObject().put("parts", new org.json.JSONArray()
                .put(new org.json.JSONObject().put("text", texto)));
    }

    String perguntar(String chave, String fala) throws Exception {
        historico.put(parte(fala).put("role", "user"));
        org.json.JSONObject corpo = new org.json.JSONObject()
                .put("system_instruction", parte("Você é o Jarvis. Responda em português do Brasil, em no máximo três frases, sem formatação."))
                .put("contents", historico);
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent").openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("x-goog-api-key", chave);
        c.getOutputStream().write(corpo.toString().getBytes("UTF-8"));
        int status = c.getResponseCode();
        if (status != 200) throw new Exception(status + " do Google");
        String json = new Scanner(c.getInputStream(), "UTF-8").useDelimiter("\\A").next();
        String r = new org.json.JSONObject(json).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
        historico.put(parte(r).put("role", "model"));
        return r;
    }

    void pedirChave() {
        android.widget.EditText campo = new android.widget.EditText(this);
        campo.setHint("Cole a chave aqui");
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Chave do Gemini")
                .setView(campo)
                .setPositiveButton("Salvar", (d, w) -> getSharedPreferences("ia", 0).edit()
                        .putString("chave", campo.getText().toString().trim()).apply())
                .setOnDismissListener(d -> finish())
                .show();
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

    public static class Bolinha extends Service {
        View bola;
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
                    android.animation.ObjectAnimator pulso = android.animation.ObjectAnimator
                            .ofPropertyValuesHolder(v,
                                    android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 0.7f),
                                    android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 0.7f),
                                    android.animation.PropertyValuesHolder.ofFloat("alpha", 1f, 0.6f));
                    pulso.setDuration(500);
                    pulso.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                    pulso.setRepeatCount(11);
                    pulso.start();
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
