package com.tvchome.tele;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.view.Surface;

import java.io.IOException;
import java.nio.ByteBuffer;

/** Decodifica H.264 y lo dibuja en la pantalla. */
final class Decodificador {
    private final MediaCodec codec;
    private final Thread salida;
    private volatile boolean seguir = true;

    Decodificador(Surface superficie, int ancho, int alto) throws IOException {
        codec = abrir(superficie, ancho, alto);
        salida = new Thread(() -> {
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            try {
                while (seguir) {
                    int i = codec.dequeueOutputBuffer(info, 10_000);
                    if (i >= 0) codec.releaseOutputBuffer(i, true);
                }
            } catch (IllegalStateException e) {
                seguir = false;
            }
        }, "salida-video");
        salida.start();
    }

    /** Usa el decodificador del tele; si está ocupado, prueba los de software. */
    private static MediaCodec abrir(Surface superficie, int ancho, int alto) throws IOException {
        String[] nombres = {null, "c2.android.avc.decoder", "OMX.google.h264.decoder"};
        Exception ultimo = null;
        for (String nombre : nombres) {
            MediaCodec c = null;
            try {
                c = nombre == null
                        ? MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                        : MediaCodec.createByCodecName(nombre);
                c.configure(MediaFormat.createVideoFormat(
                        MediaFormat.MIMETYPE_VIDEO_AVC, ancho, alto), superficie, null, 0);
                c.start();
                return c;
            } catch (IOException | RuntimeException e) {
                ultimo = e;
                if (c != null) c.release();
            }
        }
        throw new IOException("Sin decodificador disponible", ultimo);
    }

    static boolean esClave(byte[] datos) {
        return (ByteBuffer.wrap(datos).getInt() & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
    }

    static boolean esConfiguracion(byte[] datos) {
        return datos.length > 4
                && (ByteBuffer.wrap(datos).getInt() & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
    }

    /** datos: 4 bytes de flags y después el cuadro. */
    void agregar(byte[] datos) {
        int flags = ByteBuffer.wrap(datos).getInt();
        while (seguir) {
            int i = codec.dequeueInputBuffer(10_000);
            if (i < 0) continue;
            ByteBuffer b = codec.getInputBuffer(i);
            b.clear();
            b.put(datos, 4, datos.length - 4);
            codec.queueInputBuffer(i, 0, datos.length - 4, System.nanoTime() / 1000,
                    flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG);
            return;
        }
    }

    void cerrar() {
        seguir = false;
        try {
            salida.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        codec.release();
    }
}
