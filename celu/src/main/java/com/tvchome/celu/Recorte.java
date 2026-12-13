package com.tvchome.celu;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/**
 * Recuadro sobre la pantalla real del celu: lo que queda dentro es lo que se ve en el tele.
 * El borde y las marcas se dibujan por fuera, así no salen en el tele.
 */
final class Recorte extends FrameLayout {
    private static final int MINIMO = 20; // siempre queda al menos este % visible

    private final Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private final LinearLayout barra;
    private int[] r;
    private final int[] inicio = new int[4];
    private boolean izq, arr, der, aba;
    private float x0, y0;

    Recorte(Context c, Runnable alTerminar) {
        super(c);
        d = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        r = Ajustes.recorte(c);
        if (r[0] + r[1] + r[2] + r[3] == 0) {
            r = new int[]{10, 10, 10, 10}; // para que el recuadro se vea desde el principio
            guardar();
        }

        barra = new LinearLayout(c);
        barra.setOrientation(LinearLayout.VERTICAL);
        barra.setBackgroundColor(0xE6212121);
        int m = (int) (10 * d);
        barra.setPadding(m, m, m, m);
        boolean ventana = Ajustes.flotanteEnTele(c);
        if (ventana) {
            Controles.deslizador(c, barra, "Tamaño en el tele", 20, 100, Ajustes.ventana(c),
                    v -> Controles.guardar(c, "ventana", v));
        } else {
            Controles.deslizador(c, barra, "Tamaño en el tele", 30, 150, Ajustes.completa(c),
                    v -> Controles.guardar(c, "completa", v));
        }
        LinearLayout botones = new LinearLayout(c);
        Button quitar = new Button(c);
        quitar.setText("Quitar recorte");
        quitar.setOnClickListener(v -> {
            r = new int[4];
            guardar();
            alTerminar.run();
        });
        botones.addView(quitar, new LinearLayout.LayoutParams(0, -2, 1));
        Button listo = new Button(c);
        listo.setText("Listo");
        listo.setOnClickListener(v -> alTerminar.run());
        botones.addView(listo, new LinearLayout.LayoutParams(0, -2, 1));
        barra.addView(botones);
        addView(barra);
        ubicarBarra();
    }

    /** La barra va del lado con más espacio fuera del recuadro. */
    private void ubicarBarra() {
        LayoutParams p = new LayoutParams((int) (300 * d), LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL | (r[3] >= r[1] ? Gravity.BOTTOM : Gravity.TOP));
        p.topMargin = p.bottomMargin = (int) (52 * d);
        barra.setLayoutParams(p);
    }

    private void guardar() {
        Ajustes.guardarRecorte(getContext(), r);
        CastService.aplicarAjustes();
    }

    private DisplayMetrics medidas() {
        DisplayMetrics m = new DisplayMetrics();
        ((WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE))
                .getDefaultDisplay().getRealMetrics(m);
        return m;
    }

    /** El recuadro en coordenadas de la pantalla física, que es lo que se transmite. */
    private RectF recuadro(DisplayMetrics m) {
        return new RectF(m.widthPixels * r[0] / 100f, m.heightPixels * r[1] / 100f,
                m.widthPixels * (100 - r[2]) / 100f, m.heightPixels * (100 - r[3]) / 100f);
    }

    @Override
    protected void onDraw(Canvas lienzo) {
        int[] origen = new int[2];
        getLocationOnScreen(origen);
        RectF q = recuadro(medidas());
        q.offset(-origen[0], -origen[1]);

        pincel.setStyle(Paint.Style.FILL);
        pincel.setColor(0x99000000);
        lienzo.drawRect(0, 0, getWidth(), q.top, pincel);
        lienzo.drawRect(0, q.bottom, getWidth(), getHeight(), pincel);
        lienzo.drawRect(0, q.top, q.left, q.bottom, pincel);
        lienzo.drawRect(q.right, q.top, getWidth(), q.bottom, pincel);

        float grosor = 3 * d, fuera = grosor / 2 + 2;
        pincel.setStyle(Paint.Style.STROKE);
        pincel.setStrokeWidth(grosor);
        pincel.setColor(0xFFFFFFFF);
        lienzo.drawRect(q.left - fuera, q.top - fuera, q.right + fuera, q.bottom + fuera, pincel);

        pincel.setStyle(Paint.Style.FILL);
        pincel.setColor(0xFF2196F3);
        float radio = 10 * d;
        for (float x : new float[]{q.left - radio, q.right + radio}) {
            for (float y : new float[]{q.top - radio, q.bottom + radio}) {
                lienzo.drawCircle(x, y, radio, pincel);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        DisplayMetrics m = medidas();
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN: {
                RectF q = recuadro(m);
                x0 = e.getRawX();
                y0 = e.getRawY();
                float cerca = 48 * d;
                izq = Math.abs(x0 - q.left) < cerca && x0 <= q.centerX();
                der = Math.abs(x0 - q.right) < cerca && x0 > q.centerX();
                arr = Math.abs(y0 - q.top) < cerca && y0 <= q.centerY();
                aba = Math.abs(y0 - q.bottom) < cerca && y0 > q.centerY();
                System.arraycopy(r, 0, inicio, 0, 4);
                barra.setVisibility(View.INVISIBLE);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int dx = Math.round((e.getRawX() - x0) * 100 / m.widthPixels);
                int dy = Math.round((e.getRawY() - y0) * 100 / m.heightPixels);
                int[] n = inicio.clone();
                if (izq) n[0] = limitar(inicio[0] + dx, 100 - MINIMO - inicio[2]);
                if (der) n[2] = limitar(inicio[2] - dx, 100 - MINIMO - inicio[0]);
                if (arr) n[1] = limitar(inicio[1] + dy, 100 - MINIMO - inicio[3]);
                if (aba) n[3] = limitar(inicio[3] - dy, 100 - MINIMO - inicio[1]);
                if (!izq && !der && !arr && !aba) {
                    // Desde el medio se mueve el recuadro entero.
                    int mx = Math.max(-inicio[0], Math.min(dx, inicio[2]));
                    int my = Math.max(-inicio[1], Math.min(dy, inicio[3]));
                    n = new int[]{inicio[0] + mx, inicio[1] + my,
                            inicio[2] - mx, inicio[3] - my};
                }
                if (!java.util.Arrays.equals(n, r)) {
                    r = n;
                    guardar();
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                ubicarBarra();
                barra.setVisibility(View.VISIBLE);
                return true;
            default:
                return true;
        }
    }

    private static int limitar(int valor, int maximo) {
        return Math.max(0, Math.min(valor, maximo));
    }
}
