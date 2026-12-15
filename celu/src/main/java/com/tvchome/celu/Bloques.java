package com.tvchome.celu;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bloques que se repiten en la app y en el panel flotante. */
final class Bloques {
    private static final String[] LUGARES = {"Arriba izquierda", "Arriba derecha",
            "Abajo izquierda", "Abajo derecha", "Centro"};
    // Posición que corresponde a cada casilla del mini tele de 3x3 (-1: vacía).
    private static final int[] CASILLAS = {0, -1, 1, -1, 4, -1, 2, -1, 3};

    /** Manda al tele lo que se acaba de cambiar. */
    static void aplicar(Context c) {
        if (CastService.activo()) CastService.aplicarAjustes();
        else Orden.enviarAjustes(c, problema -> {});
    }

    static void guardar(Context c, String clave, int valor) {
        Ajustes.de(c).edit().putInt(clave, valor).apply();
        aplicar(c);
    }

    static void guardar(Context c, String clave, boolean valor) {
        Ajustes.de(c).edit().putBoolean(clave, valor).apply();
        aplicar(c);
    }

    static void modoYTamano(LinearLayout caja, Runnable alCambiarModo) {
        Context c = caja.getContext();
        boolean flota = Ajustes.flotanteEnTele(c);
        Ui.poner(caja, Ui.segmentos(c, new String[]{"Ventana flotante", "Pantalla completa"},
                flota ? 0 : 1, i -> {
                    guardar(c, "flotante", i == 0);
                    caja.post(alCambiarModo);
                }), 8);
        if (flota) {
            Ui.deslizador(caja, "Tamaño", 20, 100, Ajustes.ventana(c),
                    v -> guardar(c, "ventana", v));
        } else {
            Ui.deslizador(caja, "Tamaño", 30, 150, Ajustes.completa(c),
                    v -> guardar(c, "completa", v));
        }
    }

    /** Un mini tele: se toca el lugar donde se quiere la ventana. */
    static void posicion(LinearLayout caja) {
        Context c = caja.getContext();
        LinearLayout fila = Ui.fila(c);
        LinearLayout textos = Ui.columna(c);
        textos.addView(Ui.texto(c, "Posición", 13, Ui.TINTA, true));
        TextView nombre = Ui.texto(c, LUGARES[Ajustes.posicion(c)], 12, Ui.GRIS, false);
        textos.addView(nombre);
        fila.addView(textos, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout grilla = Ui.columna(c);
        View[] celdas = new View[9];
        for (int f = 0; f < 3; f++) {
            LinearLayout renglon = Ui.fila(c);
            renglon.setGravity(Gravity.CENTER);
            for (int k = 0; k < 3; k++) {
                int n = f * 3 + k;
                View celda = new View(c);
                LinearLayout.LayoutParams p =
                        new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 26));
                p.setMargins(Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2), Ui.dp(c, 2));
                renglon.addView(celda, p);
                celdas[n] = celda;
                if (CASILLAS[n] < 0) continue;
                celda.setContentDescription(LUGARES[CASILLAS[n]]);
                celda.setOnClickListener(v -> {
                    guardar(c, "posicion", CASILLAS[n]);
                    nombre.setText(LUGARES[CASILLAS[n]]);
                    pintar(c, celdas);
                });
            }
            grilla.addView(renglon);
        }
        pintar(c, celdas);
        fila.addView(grilla);
        Ui.poner(caja, fila, 6);
    }

    private static void pintar(Context c, View[] celdas) {
        int elegida = Ajustes.posicion(c);
        for (int n = 0; n < 9; n++) {
            if (CASILLAS[n] >= 0) {
                celdas[n].setBackground(
                        Ui.fondo(c, CASILLAS[n] == elegida ? Ui.VERDE : Ui.SUAVE, 6));
            }
        }
    }
}
