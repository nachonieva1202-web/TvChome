package com.tvchome.celu;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;

/** Recorte libre: se arrastran los bordes o las esquinas del recuadro. */
final class VistaRecorte extends View {
    private static final int MINIMO = 20; // siempre queda al menos este % visible

    private final Paint pincel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pantalla = new RectF();
    private final float d;
    private int[] r;
    private final int[] inicio = new int[4];
    private boolean izq, arr, der, aba;
    private float x0, y0;

    VistaRecorte(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
        r = Ajustes.recorte(c);
    }

    /** Vuelve a leer lo guardado (al cambiar de modo o quitar el recorte). */
    void recargar() {
        r = Ajustes.recorte(getContext());
        invalidate();
    }

    @Override
    protected void onMeasure(int anchoSpec, int altoSpec) {
        setMeasuredDimension(MeasureSpec.getSize(anchoSpec), (int) (260 * d));
    }

    private RectF recuadro() {
        return new RectF(pantalla.left + pantalla.width() * r[0] / 100,
                pantalla.top + pantalla.height() * r[1] / 100,
                pantalla.right - pantalla.width() * r[2] / 100,
                pantalla.bottom - pantalla.height() * r[3] / 100);
    }

    @Override
    protected void onDraw(Canvas lienzo) {
        // Dibuja el contorno del celu con su proporción actual.
        DisplayMetrics m = getResources().getDisplayMetrics();
        float margen = 14 * d;
        float escala = Math.min((getWidth() - 2 * margen) / m.widthPixels,
                (getHeight() - 2 * margen) / m.heightPixels);
        float w = m.widthPixels * escala, h = m.heightPixels * escala;
        pantalla.set((getWidth() - w) / 2, (getHeight() - h) / 2,
                (getWidth() + w) / 2, (getHeight() + h) / 2);

        pincel.setStyle(Paint.Style.FILL);
        pincel.setColor(0xFF555555);
        lienzo.drawRect(pantalla, pincel);
        RectF q = recuadro();
        pincel.setColor(0xFF1565C0);
        lienzo.drawRect(q, pincel);
        pincel.setStyle(Paint.Style.STROKE);
        pincel.setStrokeWidth(2 * d);
        pincel.setColor(0xFFFFFFFF);
        lienzo.drawRect(q, pincel);
        pincel.setStyle(Paint.Style.FILL);
        for (float x : new float[]{q.left, q.right}) {
            for (float y : new float[]{q.top, q.bottom}) lienzo.drawCircle(x, y, 7 * d, pincel);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (pantalla.isEmpty()) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            RectF q = recuadro();
            x0 = e.getX();
            y0 = e.getY();
            float cerca = 28 * d;
            izq = Math.abs(x0 - q.left) < cerca && x0 <= q.centerX();
            der = Math.abs(x0 - q.right) < cerca && x0 > q.centerX();
            arr = Math.abs(y0 - q.top) < cerca && y0 <= q.centerY();
            aba = Math.abs(y0 - q.bottom) < cerca && y0 > q.centerY();
            System.arraycopy(r, 0, inicio, 0, 4);
            return true;
        }
        if (e.getAction() != MotionEvent.ACTION_MOVE) return true;

        int dx = Math.round((e.getX() - x0) * 100 / pantalla.width());
        int dy = Math.round((e.getY() - y0) * 100 / pantalla.height());
        int[] n = inicio.clone();
        if (izq) n[0] = limitar(inicio[0] + dx, 100 - MINIMO - inicio[2]);
        if (der) n[2] = limitar(inicio[2] - dx, 100 - MINIMO - inicio[0]);
        if (arr) n[1] = limitar(inicio[1] + dy, 100 - MINIMO - inicio[3]);
        if (aba) n[3] = limitar(inicio[3] - dy, 100 - MINIMO - inicio[1]);
        if (!izq && !der && !arr && !aba) {
            // Desde el medio se mueve el recuadro entero.
            int mx = Math.max(-inicio[0], Math.min(dx, inicio[2]));
            int my = Math.max(-inicio[1], Math.min(dy, inicio[3]));
            n = new int[]{inicio[0] + mx, inicio[1] + my, inicio[2] - mx, inicio[3] - my};
        }
        if (!java.util.Arrays.equals(n, r)) {
            r = n;
            Ajustes.guardarRecorte(getContext(), r);
            CastService.aplicarAjustes();
            invalidate();
        }
        return true;
    }

    private static int limitar(int valor, int maximo) {
        return Math.max(0, Math.min(valor, maximo));
    }
}
