        new Handler(Looper.getMainLooper()).postDelayed(this::finish, 5000);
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
