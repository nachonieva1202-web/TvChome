package com.tvchome.celu;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Colores y piezas del diseño. */
final class Ui {
    static final int VERDE = 0xFF3F6B2A, OSCURO = 0xFF233A18, SUAVE = 0xFFE3EAD8,
            CREMA = 0xFFF4F1E8, TARJETA = 0xFFFFFDF8, TINTA = 0xFF1E211B, GRIS = 0xFF65695F,
            ROJO = 0xFFA8492F, BLANCO = 0xFFFFFFFF;
    static final int LLENO = 0, CLARO = 1, PARAR = 2;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable fondo(Context c, int color, float radio) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radio));
        return d;
    }

    static Drawable tocable(Drawable d) {
        return new RippleDrawable(ColorStateList.valueOf(0x333F6B2A), d, null);
    }

    static TextView texto(Context c, String t, float sp, int color, boolean negrita) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (negrita) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return v;
    }

    static ImageView icono(Context c, int recurso, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(recurso);
        v.setImageTintList(ColorStateList.valueOf(color));
        return v;
    }

    static LinearLayout fila(Context c) {
        LinearLayout f = new LinearLayout(c);
        f.setGravity(Gravity.CENTER_VERTICAL);
        return f;
    }

    static LinearLayout columna(Context c) {
        LinearLayout f = new LinearLayout(c);
        f.setOrientation(LinearLayout.VERTICAL);
        return f;
    }

    /** Agrega una vista a lo ancho, con separación arriba. */
    static <T extends View> T poner(LinearLayout caja, T v, int arriba) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(caja.getContext(), arriba);
        caja.addView(v, p);
        return v;
    }

    static LinearLayout tarjeta(LinearLayout padre) {
        Context c = padre.getContext();
        LinearLayout t = columna(c);
        t.setBackground(fondo(c, TARJETA, 20));
        t.setElevation(dp(c, 2));
        int m = dp(c, 14);
        t.setPadding(m, m, m, m);
        return poner(padre, t, 12);
    }

    static LinearLayout boton(Context c, int estilo, int icono, String nombre, Runnable accion) {
        LinearLayout b = fila(c);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(dp(c, 46));
        int color = estilo == LLENO ? BLANCO : estilo == CLARO ? OSCURO : ROJO;
        GradientDrawable d = fondo(c,
                estilo == LLENO ? VERDE : estilo == CLARO ? SUAVE : TARJETA, 14);
        if (estilo == PARAR) d.setStroke(dp(c, 1.5f), ROJO);
        b.setBackground(tocable(d));
        int m = dp(c, 8);
        b.setPadding(m, m, m, m);
        b.addView(icono(c, icono, color), new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
        TextView t = texto(c, nombre, 13, color, true);
        t.setPadding(dp(c, 7), 0, 0, 0);
        t.setGravity(Gravity.CENTER);
        b.addView(t, new LinearLayout.LayoutParams(-2, -2));
        b.setClickable(true);
        b.setFocusable(true);
        b.setContentDescription(nombre);
        b.setOnClickListener(v -> accion.run());
        return b;
    }

    /** Reparte varias vistas en una fila, del mismo ancho. */
    static void enFila(LinearLayout caja, int arriba, View... vistas) {
        LinearLayout f = fila(caja.getContext());
        for (int i = 0; i < vistas.length; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) p.leftMargin = dp(caja.getContext(), 8);
            f.addView(vistas[i], p);
        }
        poner(caja, f, arriba);
    }

    static View redondo(Context c, int icono, int fondo, int color, String nombre,
                        Runnable accion) {
        FrameLayout f = new FrameLayout(c);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fondo);
        f.setBackground(tocable(d));
        f.addView(icono(c, icono, color),
                new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20), Gravity.CENTER));
        f.setContentDescription(nombre);
        f.setOnClickListener(v -> accion.run());
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        return f;
    }

    static LinearLayout segmentos(Context c, String[] opciones, int elegida, IntConsumer alElegir) {
        LinearLayout caja = fila(c);
        caja.setBackground(fondo(c, SUAVE, 14));
        int m = dp(c, 3);
        caja.setPadding(m, m, m, m);
        TextView[] partes = new TextView[opciones.length];
        for (int i = 0; i < opciones.length; i++) {
            int yo = i;
            TextView t = texto(c, opciones[i], 12, TINTA, false);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(c, 40));
            t.setOnClickListener(v -> {
                marcar(c, partes, yo);
                alElegir.accept(yo);
            });
            partes[i] = t;
            caja.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        marcar(c, partes, elegida);
        return caja;
    }

    private static void marcar(Context c, TextView[] partes, int elegida) {
        for (int i = 0; i < partes.length; i++) {
            boolean si = i == elegida;
            partes[i].setBackground(si ? fondo(c, VERDE, 11) : null);
            partes[i].setTextColor(si ? BLANCO : TINTA);
            partes[i].setSelected(si);
        }
    }

    static void deslizador(LinearLayout caja, String nombre, int min, int max, int actual,
                           IntConsumer alCambiar) {
        Context c = caja.getContext();
        LinearLayout titulo = fila(c);
        titulo.addView(texto(c, nombre, 12, GRIS, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView valor = texto(c, actual + "%", 12, TINTA, true);
        titulo.addView(valor);
        poner(caja, titulo, 10);

        SeekBar barra = new SeekBar(c);
        barra.setMin(min);
        barra.setMax(max);
        barra.setProgress(actual);
        barra.setProgressTintList(ColorStateList.valueOf(VERDE));
        barra.setProgressBackgroundTintList(ColorStateList.valueOf(0xFFB9C7A8));
        barra.setThumbTintList(ColorStateList.valueOf(VERDE));
        barra.setContentDescription(nombre);
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean delUsuario) {
                valor.setText(v + "%");
                if (delUsuario) alCambiar.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        barra.setMinimumHeight(dp(c, 32));
        poner(caja, barra, 4);
    }

    static Switch interruptor(Context c, boolean marcado, Consumer<Boolean> alCambiar) {
        Switch s = new Switch(c);
        s.setChecked(marcado);
        int[][] estados = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(estados, new int[]{VERDE, 0xFFF1F1EA}));
        s.setTrackTintList(new ColorStateList(estados, new int[]{VERDE, 0xFF8A8D83}));
        s.setOnCheckedChangeListener((b, v) -> alCambiar.accept(v));
        return s;
    }
}
