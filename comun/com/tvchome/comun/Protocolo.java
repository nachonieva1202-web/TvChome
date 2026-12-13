package com.tvchome.comun;

/** Formato de los mensajes: int tipo, int largo, datos. */
public final class Protocolo {
    public static final int PUERTO = 47800;
    /** Órdenes para reproducir un enlace: PIN, orden, argumento y ajustes. */
    public static final int MAGIA_ORDEN = 0x50414F31;
    public static final int MAGIA = 0x50414E33;
    public static final String SERVICIO = "_tvchome._tcp.";

    public static final int TAMANO_VIDEO = 1; // int ancho, int alto
    public static final int VIDEO = 2;        // int flags, bytes H.264
    public static final int AUDIO = 3;        // PCM 16 bits, estéreo, 48 kHz
    public static final int AJUSTES = 4;      // boolean flotante, int ventana %, int completa %,
                                              // int posición, int volumen %, boolean mute,
                                              // 4 int recorte % (izq, arriba, der, abajo)
    public static final int PING = 5;

    public static final int FRECUENCIA = 48000;
    public static final int MAX_MENSAJE = 8 * 1024 * 1024;

    private Protocolo() {}
}
