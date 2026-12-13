package com.tvchome.celu;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Burbuja, panel flotante y bloqueo de orientación. */
final class Flotante {
    private final Service servicio;
    private final Context tema;
    private final WindowManager wm;
    private View burbuja, panel, giro, recorte;
    private int x = 0, y = 300;
    private int modoGiro = Ajustes.AUTO;

    Flotante(Service s) {
        servicio = s;
        tema = new ContextThemeWrapper(s, android.R.style.Theme_Material);
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
    }

    private WindowManager.LayoutParams params(int ancho, int alto) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(ancho, alto,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = x;
        p.y = y;
        return p;
    }

    private int dp(int v) {
        return (int) (v * servicio.getResources().getDisplayMetrics().density);
    }

    /** Muestra la burbuja: se puede arrastrar y al tocarla abre el panel. */
    void mostrar() {
        if (!Settings.canDrawOverlays(servicio)) return;
        ocultar();
        TextView b = new TextView(tema);
        b.setText("TV");
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        GradientDrawable circulo = new GradientDrawable();
        circulo.setShape(GradientDrawable.OVAL);
        circulo.setColor(0xCC1565C0);
        b.setBackground(circulo);

        WindowManager.LayoutParams p = params(dp(48), dp(48));
        int margen = ViewConfiguration.get(servicio).getScaledTouchSlop();
        b.setOnTouchListener(new View.OnTouchListener() {
            private float inicioX, inicioY;
            private int origenX, origenY;
            private boolean arrastrando;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        inicioX = e.getRawX();
                        inicioY = e.getRawY();
                        origenX = p.x;
                        origenY = p.y;
                        arrastrando = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - inicioX, dy = e.getRawY() - inicioY;
                        if (Math.hypot(dx, dy) > margen) arrastrando = true;
                        if (arrastrando) {
                            x = p.x = origenX + (int) dx;
                            y = p.y = origenY + (int) dy;
                            wm.updateViewLayout(v, p);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!arrastrando) abrirPanel();
                        return true;
                    default:
                        return false;
                }
            }
        });
        burbuja = b;
        wm.addView(b, p);
    }

    private void abrirPanel() {
        ocultar();
        LinearLayout caja = new LinearLayout(tema);
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setPadding(dp(16), dp(16), dp(16), dp(16));
        caja.addView(Controles.crear(tema));
        boton(caja, "Minimizar", this::mostrar);
        boton(caja, "Pantalla completa", () -> {
            ocultar();
            servicio.startActivity(new Intent(servicio, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        boton(caja, "Desconectar el celu del tele", servicio::stopSelf);

        ScrollView scroll = new ScrollView(tema);
        scroll.setBackgroundColor(0xF0212121);
        scroll.addView(caja);
        panel = scroll;
        WindowManager.LayoutParams p =
                params(dp(280), WindowManager.LayoutParams.WRAP_CONTENT);
        p.gravity = Gravity.CENTER;
        p.x = 0;
        p.y = 0;
        wm.addView(scroll, p);
    }

    private void boton(LinearLayout caja, String texto, Runnable accion) {
        Button b = new Button(tema);
        b.setText(texto);
        b.setOnClickListener(v -> accion.run());
        caja.addView(b);
    }

    void ocultar() {
        if (burbuja != null) wm.removeView(burbuja);
        if (panel != null) wm.removeView(panel);
        if (recorte != null) wm.removeView(recorte);
        burbuja = null;
        panel = null;
        recorte = null;
    }

    /** Muestra el botón solo si no hay ya algo flotando. */
    void mostrarSiNada() {
        if (burbuja == null && panel == null && recorte == null) mostrar();
    }

    /** Abre el recuadro sobre toda la pantalla. */
    void recortar() {
        if (!Settings.canDrawOverlays(servicio)) return;
        ocultar();
        recorte = new Recorte(tema, this::mostrar);
        WindowManager.LayoutParams p = params(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);
        p.x = 0;
        p.y = 0;
        p.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        p.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        wm.addView(recorte, p);
    }

    /** Una ventana invisible obliga al celu a ponerse horizontal o vertical. */
    void aplicarOrientacion() {
        int modo = Ajustes.orientacion(servicio);
        if (modo == modoGiro) return;
        modoGiro = modo;
        if (giro != null) wm.removeView(giro);
        giro = null;
        if (modo == Ajustes.AUTO || !Settings.canDrawOverlays(servicio)) return;
        WindowManager.LayoutParams p = params(0, 0);
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        p.screenOrientation = modo == Ajustes.HORIZONTAL
                ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        giro = new View(tema);
        wm.addView(giro, p);
    }

    void cerrar() {
        ocultar();
        if (giro != null) wm.removeView(giro);
        giro = null;
    }
}
