package com.tvchome.celu;

import android.content.Context;
import android.content.SharedPreferences;

/** Valores que se guardan entre usos. */
final class Ajustes {
    static final int AUTO = 0, HORIZONTAL = 1, VERTICAL = 2;

    static SharedPreferences de(Context c) {
        return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
    }

    static boolean flotanteEnTele(Context c) { return de(c).getBoolean("flotante", true); }
    static int ventana(Context c) { return de(c).getInt("ventana", 40); }
    static int completa(Context c) { return de(c).getInt("completa", 100); }
    static int volumenEnlace(Context c) { return de(c).getInt("volumen_enlace", 80); }
    static boolean muteEnlace(Context c) { return de(c).getBoolean("mute_enlace", false); }
    static boolean muteCelu(Context c) { return de(c).getBoolean("muteCelu", false); }

    /** Porcentaje cortado de cada borde: izquierda, arriba, derecha, abajo. */
    static int[] recorte(Context c) {
        String modo = flotanteEnTele(c) ? "f" : "c";
        int[] r = new int[4];
        for (int i = 0; i < 4; i++) r[i] = de(c).getInt("recorte_" + modo + i, 0);
        return r;
    }

    static void guardarRecorte(Context c, int[] r) {
        String modo = flotanteEnTele(c) ? "f" : "c";
        SharedPreferences.Editor e = de(c).edit();
        for (int i = 0; i < 4; i++) e.putInt("recorte_" + modo + i, r[i]);
        e.apply();
    }

    static int posicion(Context c) { return de(c).getInt("posicion", 1); }
    static int volumen(Context c) { return de(c).getInt("volumen", 80); }
    static boolean mute(Context c) { return de(c).getBoolean("mute", false); }
    static int orientacion(Context c) { return de(c).getInt("orientacion", AUTO); }
}
