package com.tvchome.celu;

import android.content.Context;
import android.content.SharedPreferences;

/** Valores que se guardan entre usos. */
final class Ajustes {
    static final int AUTO = 0, HORIZONTAL = 1, VERTICAL = 2;

    static SharedPreferences de(Context c) {
        return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
    }

    static int tamano(Context c) { return de(c).getInt("tamano", 100); }
    static int volumen(Context c) { return de(c).getInt("volumen", 80); }
    static boolean mute(Context c) { return de(c).getBoolean("mute", false); }
    static int orientacion(Context c) { return de(c).getInt("orientacion", AUTO); }
}
