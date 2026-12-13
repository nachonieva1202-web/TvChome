package com.tvchome.tele;

import java.io.DataInputStream;
import java.io.IOException;

/** Cómo quiere ver el usuario el enlace. */
final class Vista {
    boolean flotante, mute;
    int ventana, completa, posicion, volumen;
    final int[] recorte = new int[4];

    static Vista leer(DataInputStream in) throws IOException {
        Vista v = new Vista();
        v.flotante = in.readBoolean();
        v.ventana = limitar(in.readInt(), 20, 100);
        v.completa = limitar(in.readInt(), 30, 150);
        v.posicion = limitar(in.readInt(), 0, 4);
        v.volumen = limitar(in.readInt(), 0, 100);
        v.mute = in.readBoolean();
        for (int i = 0; i < 4; i++) v.recorte[i] = limitar(in.readInt(), 0, 40);
        return v;
    }

    private static int limitar(int valor, int min, int max) {
        return Math.max(min, Math.min(valor, max));
    }
}
