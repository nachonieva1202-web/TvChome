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
    static int posicion(Context c) { return de(c).getInt("posicion", 1); }
    static int volumen(Context c) { return de(c).getInt("volumen", 80); }
    static boolean mute(Context c) { return de(c).getBoolean("mute", false); }
    static int orientacion(Context c) { return de(c).getInt("orientacion", AUTO); }
}
