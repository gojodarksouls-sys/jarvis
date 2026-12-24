package com.jarvis;

import android.app.Activity;
import android.os.Bundle;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.widget.*;
import java.io.*;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.security.*;
import java.security.cert.*;
import java.security.interfaces.RSAPublicKey;
import javax.net.ssl.*;

public class TV extends Activity {
    SSLSocket par;
    RSAPublicKey daTv;
    TextView aviso;
    EditText ip, codigo;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setPadding(40, 120, 40, 40);
        aviso = new TextView(this);
        aviso.setText("1) Digite o IP da TV e toque em Parear");
        ip = new EditText(this);
        ip.setHint("IP da TV, ex: 192.168.0.10");
        ip.setText(getSharedPreferences("tv", 0).getString("ip", ""));
        codigo = new EditText(this);
        codigo.setHint("Código que aparece na TV");
        tela.addView(aviso);
        tela.addView(ip);
        botao(tela, "Parear", this::parear);
        tela.addView(codigo);
        botao(tela, "Confirmar código", this::confirmar);
        botao(tela, "Ligar TV", () -> tecla(224));
        botao(tela, "Desligar TV", () -> tecla(223));
        setContentView(tela);
        int t = getIntent().getIntExtra("tecla", 0);
        if (t != 0 && getSharedPreferences("tv", 0).contains("chave"))
            rodar(() -> { tecla(t); runOnUiThread(this::finish); });
    }

    interface Acao { void fazer() throws Exception; }

    void rodar(Acao a) {
        new Thread(() -> {
            try {
                a.fazer();
            } catch (Exception e) {
                diga("Erro: " + e.getMessage());
            }
        }).start();
    }

    void botao(LinearLayout tela, String nome, Acao a) {
        Button bt = new Button(this);
        bt.setText(nome);
        bt.setOnClickListener(v -> rodar(a));
        tela.addView(bt);
    }

    void diga(String s) {
        runOnUiThread(() -> {
            aviso.setText(s);
            Toast.makeText(this, s, Toast.LENGTH_LONG).show();
        });
    }

    KeyStore chaves() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias("jarvis")) {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA", "AndroidKeyStore");
            g.initialize(new KeyGenParameterSpec.Builder("jarvis",
                    KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048)
                    .setDigests("NONE", "SHA-256", "SHA-384", "SHA-512")
                    .setSignaturePaddings("PKCS1", "PSS")
                    .setEncryptionPaddings("NoPadding")
                    .build());
            g.generateKeyPair();
        }
        return ks;
    }

    SSLSocket conectar(int porta) throws Exception {
        KeyManagerFactory km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(chaves(), null);
        X509TrustManager confia = new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] c, String s) { }
            public void checkServerTrusted(X509Certificate[] c, String s) { }
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(km.getKeyManagers(), new TrustManager[]{confia}, null);
        SSLSocket s = (SSLSocket) ctx.getSocketFactory().createSocket();
        s.connect(new InetSocketAddress(ip.getText().toString().trim(), porta), 5000);
        s.setSoTimeout(8000);
        s.startHandshake();
        daTv = (RSAPublicKey) s.getSession().getPeerCertificates()[0].getPublicKey();
        return s;
    }

    // mensagens no formato protobuf
    static byte[] junta(byte[]... partes) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] p : partes) o.write(p, 0, p.length);
        return o.toByteArray();
    }

    static byte[] varint(int v) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        while (v > 127) {
            o.write((v & 127) | 128);
            v >>>= 7;
        }
        o.write(v);
        return o.toByteArray();
    }

    static byte[] num(int campo, int v) { return junta(varint(campo << 3), varint(v)); }

    static byte[] bloco(int campo, byte[] d) {
        return junta(varint(campo << 3 | 2), varint(d.length), d);
    }

    static int leVarint(InputStream in) throws IOException {
        int v = 0, desl = 0, b;
        do {
            b = in.read();
            if (b < 0) throw new IOException("a TV fechou a conexão");
            v |= (b & 127) << desl;
            desl += 7;
        } while ((b & 128) != 0);
        return v;
    }

    static void envia(SSLSocket s, byte[] m) throws IOException {
        s.getOutputStream().write(junta(varint(m.length), m));
        s.getOutputStream().flush();
    }

    static byte[] recebe(SSLSocket s) throws IOException {
        byte[] m = new byte[leVarint(s.getInputStream())];
        new DataInputStream(s.getInputStream()).readFully(m);
        return m;
    }

    void pareia(byte[] corpo, int campo) throws Exception {
        envia(par, junta(num(1, 2), num(2, 200), bloco(campo, corpo)));
        byte[] r = recebe(par);
        ByteArrayInputStream in = new ByteArrayInputStream(r);
        while (in.available() > 0) {
            int tag = leVarint(in);
            if ((tag & 7) == 0) {
                int v = leVarint(in);
                if (tag >> 3 == 2 && v != 200) throw new IOException("a TV recusou (" + v + ")");
            } else {
                in.skip(leVarint(in));
            }
        }
    }

    void parear() throws Exception {
        getSharedPreferences("tv", 0).edit().putString("ip", ip.getText().toString().trim()).apply();
        par = conectar(6467);
        byte[] hex = junta(num(1, 3), num(2, 6));
        pareia(junta(bloco(1, "atvremote".getBytes()), bloco(2, "Jarvis".getBytes())), 10);
        pareia(junta(bloco(1, hex), num(3, 1)), 20);
        pareia(junta(bloco(1, hex), num(2, 1)), 30);
        diga("2) Digite o código da TV e toque em Confirmar");
    }

    static byte[] semZero(BigInteger n) {
        byte[] b = n.toByteArray();
        return b[0] == 0 ? java.util.Arrays.copyOfRange(b, 1, b.length) : b;
    }

    void confirmar() throws Exception {
        String c = codigo.getText().toString().trim();
        if (par == null || !c.matches("[0-9a-fA-F]{6}")) {
            diga("Toque em Parear e digite os 6 caracteres");
            return;
        }
        RSAPublicKey meu = (RSAPublicKey) chaves().getCertificate("jarvis").getPublicKey();
        MessageDigest h = MessageDigest.getInstance("SHA-256");
        h.update(semZero(meu.getModulus()));
        h.update(semZero(meu.getPublicExponent()));
        h.update(semZero(daTv.getModulus()));
        h.update(semZero(daTv.getPublicExponent()));
        for (int i = 2; i < 6; i += 2) h.update((byte) Integer.parseInt(c.substring(i, i + 2), 16));
        byte[] segredo = h.digest();
        if ((segredo[0] & 255) != Integer.parseInt(c.substring(0, 2), 16)) {
            diga("Código errado, confira");
            return;
        }
        pareia(bloco(1, segredo), 40);
        par.close();
        getSharedPreferences("tv", 0).edit().putString("chave", daTv.getModulus().toString()).apply();
        diga("Pareado! Teste Ligar e Desligar");
    }

    void tecla(int codigoTecla) throws Exception {
        try (SSLSocket s = conectar(6466)) {
            if (!daTv.getModulus().toString().equals(getSharedPreferences("tv", 0).getString("chave", "")))
                throw new IOException("faça o pareamento primeiro");
            while (true) {
                byte[] m = recebe(s);
                ByteArrayInputStream in = new ByteArrayInputStream(m);
                int campo = leVarint(in) >> 3;
                if (campo == 1) {
                    byte[] info = junta(num(3, 1), bloco(4, "1".getBytes()),
                            bloco(5, "atvremote".getBytes()), bloco(6, "1.0.0".getBytes()));
                    envia(s, bloco(1, junta(num(1, 622), bloco(2, info))));
                } else if (campo == 2) {
                    envia(s, bloco(2, num(1, 622)));
                } else if (campo == 8) {
                    leVarint(in);
                    int v = 0;
                    if (in.available() > 0 && leVarint(in) == 8) v = leVarint(in);
                    envia(s, bloco(9, num(1, v)));
                } else if (campo == 40) {
                    envia(s, bloco(10, junta(num(1, codigoTecla), num(2, 3))));
                    Thread.sleep(700);
                    diga("Comando enviado");
                    return;
                }
            }
        }
    }
}
