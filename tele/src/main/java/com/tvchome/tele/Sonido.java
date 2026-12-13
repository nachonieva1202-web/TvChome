package com.tvchome.tele;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import com.tvchome.comun.Protocolo;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Reproduce el audio en un hilo aparte para no frenar el video. */
final class Sonido {
    private final ArrayBlockingQueue<byte[]> cola = new ArrayBlockingQueue<>(10);
    private final AudioTrack pista;
    private final Thread hilo;
    private volatile boolean seguir = true;

    Sonido() {
        int minimo = AudioTrack.getMinBufferSize(Protocolo.FRECUENCIA,
                AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        pista = new AudioTrack(
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build(),
                new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(Protocolo.FRECUENCIA)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                Math.max(minimo, 15360),
                AudioTrack.MODE_STREAM,
                android.media.AudioManager.AUDIO_SESSION_ID_GENERATE);
        pista.play();
        hilo = new Thread(() -> {
            try {
                while (seguir) {
                    byte[] b = cola.poll(100, TimeUnit.MILLISECONDS);
                    if (b != null) pista.write(b, 0, b.length);
                }
            } catch (InterruptedException e) {
                seguir = false;
            }
        }, "sonido");
        hilo.start();
    }

    void reproducir(byte[] datos) {
        // Si se atrasa, se descarta lo más viejo para no acumular retraso.
        while (!cola.offer(datos)) cola.poll();
    }

    void volumen(float v) {
        pista.setVolume(v);
    }

    void cerrar() {
        seguir = false;
        try {
            hilo.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pista.release();
    }
}
