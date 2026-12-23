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
        String resposta = "Você disse: " + ordem;
        String site = null;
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
        } else if (ordem.contains("youtube")) {
            resposta = "Abrindo o YouTube";
            site = "https://www.youtube.com";
        }
        if (!resposta.startsWith("Abrindo"))
            voz.speak(resposta, TextToSpeech.QUEUE_FLUSH, null, "r");
        if (site != null) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(site)));
        new Handler(Loope
