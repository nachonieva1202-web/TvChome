package com.tvchome.celu;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Surface;
import android.widget.Toast;

import com.tvchome.comun.Protocolo;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Captura pantalla y audio y los envía al tele. */
public class CastService extends Service {
    private static CastService actual;
    static Runnable alCambiar;

    private static final class Mensaje {
        final int tipo;
        final byte[] datos;
        Mensaje(int tipo, byte[] datos) { this.tipo = tipo; this.datos = datos; }
    }

    private final Handler principal = new Handler(Looper.getMainLooper());
    private final LinkedBlockingQueue<Mensaje> cola = new LinkedBlockingQueue<>(90);
    private volatile boolean corriendo;
    private Socket socket;
    private MediaProjection proyeccion;
    private VirtualDisplay pantalla;
    private Codificador codificador;
    private Flotante flotante;
    private String enlace; // si no es null, se transmite esta página y no la pantalla
    private PaginaEnlace pagina;
    private int ancho, alto;
    private boolean silenciado;

    static boolean activo() { return actual != null; }

    static void aplicarAjustes() {
        if (actual == null) return;
        actual.enviarAjustes();
        actual.aplicarSilencio();
        if (actual.enlace == null) actual.flotante.aplicarOrientacion();
    }

    static void mostrarBurbuja() {
        if (actual != null && actual.enlace == null) actual.flotante.mostrarSiNada();
    }

    static void recortar() {
        if (actual != null && actual.enlace == null) actual.flotante.recortar();
    }

    static boolean enlaceEnCelu() { return actual != null && actual.enlace != null; }

    static void pausarEnlace() {
        if (actual != null && actual.pagina != null) actual.pagina.pausar();
    }

    static void tocarEnlace() {
        if (actual != null && actual.pagina != null) actual.pagina.tocar();
    }

    static void ocultarBurbuja() { if (actual != null) actual.flotante.ocultar(); }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || actual != null) return START_NOT_STICKY;
        enlace = i.getStringExtra("enlace");
        startForeground(1, notificacion(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        MediaProjectionManager mpm =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        proyeccion = mpm.getMediaProjection(i.getIntExtra("resultado", 0),
                i.getParcelableExtra("datos"));
        if (proyeccion == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        proyeccion.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopSelf(); }
        }, principal);

        actual = this;
        corriendo = true;
        flotante = new Flotante(this);
        String ip = i.getStringExtra("ip");
        String pin = i.getStringExtra("pin");
        new Thread(() -> conectar(ip, pin), "red").start();
        avisarCambio();
        return START_NOT_STICKY;
    }

    /** Conecta, valida el código y después envía todo lo que llegue a la cola. */
    private void conectar(String ip, String pin) {
        try (Socket s = new Socket()) {
            socket = s;
            s.connect(new InetSocketAddress(ip, Protocolo.PUERTO), 5000);
            s.setTcpNoDelay(true);
            DataOutputStream salida =
                    new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            salida.writeInt(Protocolo.MAGIA);
            salida.writeUTF(pin);
            salida.flush();
            s.setSoTimeout(5000);
            if (s.getInputStream().read() != 1) {
                terminar("Código incorrecto, o la app del tele es de otra versión");
                return;
            }
            principal.post(this::empezarCaptura);
            while (corriendo) {
                Mensaje m = cola.poll(500, TimeUnit.MILLISECONDS);
                if (m == null) {
                    // Señal de vida para que el tele no corte si la pantalla está quieta.
                    salida.writeInt(Protocolo.PING);
                    salida.writeInt(0);
                    salida.flush();
                    continue;
                }
                salida.writeInt(m.tipo);
                salida.writeInt(m.datos.length);
                salida.write(m.datos);
                if (cola.isEmpty()) salida.flush();
            }
        } catch (IOException | InterruptedException e) {
            if (corriendo) terminar("Se perdió la conexión con el tele");
        }
    }

    private void terminar(String motivo) {
        principal.post(() -> {
            if (!corriendo) return;
            Toast.makeText(this, motivo, Toast.LENGTH_LONG).show();
            stopSelf();
        });
    }

    private void empezarCaptura() {
        if (!corriendo) return;
        enviarAjustes();
        aplicarSilencio();
        if (enlace != null) {
            iniciarEnlace();
            iniciarAudio();
            return;
        }
        iniciarVideo();
        iniciarAudio();
        flotante.aplicarOrientacion();
        ((DisplayManager) getSystemService(DISPLAY_SERVICE))
                .registerDisplayListener(cambioDePantalla, principal);
    }

    private final DisplayManager.DisplayListener cambioDePantalla =
            new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) {}
        @Override public void onDisplayChanged(int id) {
            if (id != Display.DEFAULT_DISPLAY || !corriendo) return;
            int[] t = medidas();
            if (t[0] != ancho || t[1] != alto) iniciarVideo();
        }
    };

    /** Ancho y alto a transmitir: lado mayor 1280, múltiplos de 16. */
    private int[] medidas() {
        DisplayMetrics m = new DisplayMetrics();
        ((DisplayManager) getSystemService(DISPLAY_SERVICE))
                .getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        float escala = Math.min(1f, 1280f / Math.max(m.widthPixels, m.heightPixels));
        return new int[]{Math.round(m.widthPixels * escala / 16f) * 16,
                Math.round(m.heightPixels * escala / 16f) * 16,
                m.densityDpi};
    }

    /** Se llama al empezar y cada vez que el celu gira. */
    private void iniciarVideo() {
        if (codificador != null) {
            pantalla.setSurface(null);
            codificador.detener();
        }
        int[] t = medidas();
        ancho = t[0];
        alto = t[1];
        try {
            codificador = new Codificador(ancho, alto);
        } catch (IOException | RuntimeException e) {
            codificador = null;
            terminar("Este celu no pudo codificar el video");
            return;
        }
        poner(Protocolo.TAMANO_VIDEO,
                ByteBuffer.allocate(8).putInt(ancho).putInt(alto).array());
        if (pantalla == null) {
            pantalla = proyeccion.createVirtualDisplay("tvChome", ancho, alto, t[2],
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    codificador.entrada, null, null);
        } else {
            pantalla.resize(ancho, alto, t[2]);
            pantalla.setSurface(codificador.entrada);
        }
        codificador.start();
    }

    /** La página va a una pantalla propia: lo que hagas en el celu no se ve en el tele. */
    private void iniciarEnlace() {
        ancho = 1280;
        alto = 720;
        try {
            codificador = new Codificador(ancho, alto);
            poner(Protocolo.TAMANO_VIDEO,
                    ByteBuffer.allocate(8).putInt(ancho).putInt(alto).array());
            DisplayManager pantallas = (DisplayManager) getSystemService(DISPLAY_SERVICE);
            pantalla = pantallas.createVirtualDisplay("tvChome-enlace", ancho, alto, 240,
                    codificador.entrada,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                            | DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
            codificador.start();
            pagina = new PaginaEnlace(this, pantalla.getDisplay(), enlace);
        } catch (IOException | RuntimeException e) {
            terminar("Este celu no pudo reproducir el enlace escondido");
        }
    }

    private final class Codificador extends Thread {
        private final MediaCodec codec;
        final Surface entrada;
        private volatile boolean seguir = true;

        Codificador(int w, int h) throws IOException {
            MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
            f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            entrada = codec.createInputSurface();
            codec.start();
        }

        @Override
        public void run() {
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (seguir && corriendo) {
                int i = codec.dequeueOutputBuffer(info, 10_000);
                if (i < 0) continue;
                ByteBuffer salida = codec.getOutputBuffer(i);
                if (salida != null && info.size > 0) {
                    salida.position(info.offset);
                    salida.limit(info.offset + info.size);
                    byte[] datos = new byte[4 + info.size];
                    ByteBuffer.wrap(datos).putInt(info.flags).put(salida);
                    Mensaje m = new Mensaje(Protocolo.VIDEO, datos);
                    try {
                        while (seguir && corriendo && !cola.offer(m, 100, TimeUnit.MILLISECONDS)) {
                            // Red lenta: se espera sin romper la secuencia de video.
                        }
                    } catch (InterruptedException e) {
                        break;
                    }
                }
                codec.releaseOutputBuffer(i, false);
            }
            codec.stop();
            codec.release();
            entrada.release();
        }

        void detener() {
            seguir = false;
            try {
                join(1000);
            } catch (InterruptedException ignorado) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void iniciarAudio() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return;
        AudioRecord grabador;
        try {
            AudioPlaybackCaptureConfiguration.Builder reglas =
                    new AudioPlaybackCaptureConfiguration.Builder(proyeccion);
            if (enlace != null) {
                // Solo el sonido de la página: nada de otras apps.
                reglas.addMatchingUid(Process.myUid());
            } else {
                reglas.addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN);
            }
            AudioPlaybackCaptureConfiguration config = reglas.build();
            grabador = new AudioRecord.Builder()
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(Protocolo.FRECUENCIA)
                            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                            .build())
                    .setBufferSizeInBytes(32768)
                    .setAudioPlaybackCaptureConfig(config)
                    .build();
            grabador.startRecording();
        } catch (RuntimeException e) {
            Toast.makeText(this, "No se pudo capturar el audio", Toast.LENGTH_LONG).show();
            return;
        }
        new Thread(() -> {
            byte[] bloque = new byte[3840]; // 20 ms
            while (corriendo) {
                int n = grabador.read(bloque, 0, bloque.length);
                if (n <= 0) break;
                byte[] copia = new byte[n];
                System.arraycopy(bloque, 0, copia, 0, n);
                cola.offer(new Mensaje(Protocolo.AUDIO, copia)); // si no entra, se descarta
            }
            grabador.release();
        }, "audio").start();
    }

    private void enviarAjustes() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream d = new DataOutputStream(bytes)) {
            d.writeBoolean(Ajustes.flotanteEnTele(this));
            d.writeInt(Ajustes.ventana(this));
            d.writeInt(Ajustes.completa(this));
            d.writeInt(Ajustes.posicion(this));
            d.writeInt(enlace == null ? Ajustes.volumen(this) : Ajustes.volumenEnlace(this));
            d.writeBoolean(enlace == null ? Ajustes.mute(this) : Ajustes.muteEnlace(this));
            int[] bordes = Ajustes.recorte(this);
            if (enlace != null) {
                for (int i = 0; i < 4; i++) {
                    bordes[i] = Ajustes.de(this).getInt("enlace_recorte" + i, 0);
                }
            }
            for (int borde : bordes) d.writeInt(borde);
        } catch (IOException imposible) {
            return;
        }
        // Si la cola está llena se vuelve a leer lo último, no un valor viejo.
        if (corriendo && !cola.offer(new Mensaje(Protocolo.AJUSTES, bytes.toByteArray()))) {
            principal.postDelayed(this::enviarAjustes, 50);
        }
    }

    /** Apaga o devuelve el sonido del propio celu. */
    private void aplicarSilencio() {
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        boolean quiere = Ajustes.muteCelu(this);
        if (quiere && !silenciado && !audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
            silenciado = true;
        } else if (!quiere && silenciado) {
            devolverSonido();
        }
    }

    private void devolverSonido() {
        if (!silenciado) return;
        ((AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
        silenciado = false;
    }

    /** Para mensajes que no se pueden perder: si la cola está llena, reintenta. */
    private void poner(int tipo, byte[] datos) {
        if (corriendo && !cola.offer(new Mensaje(tipo, datos))) {
            principal.postDelayed(() -> poner(tipo, datos), 50);
        }
    }

    private Notification notificacion() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "transmision", "Transmisión", NotificationManager.IMPORTANCE_LOW));
        PendingIntent abrir = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class)
                        .putExtra("ver", enlace == null ? "inicio" : "enlace"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "transmision")
                .setSmallIcon(R.drawable.ic_tv)
                .setContentTitle("tvChome está transmitiendo")
                .setContentText("Toca para abrir el panel")
                .setContentIntent(abrir)
                .setOngoing(true)
                .build();
    }

    private void avisarCambio() {
        if (alCambiar != null) alCambiar.run();
    }

    @Override
    public void onDestroy() {
        corriendo = false;
        devolverSonido();
        ((DisplayManager) getSystemService(DISPLAY_SERVICE))
                .unregisterDisplayListener(cambioDePantalla);
        if (flotante != null) flotante.cerrar();
        if (pagina != null) pagina.cerrar();
        pagina = null;
        if (codificador != null) codificador.detener();
        if (pantalla != null) pantalla.release();
        if (proyeccion != null) proyeccion.stop();
        Socket s = socket;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignorado) {
                // Ya estaba cerrado.
            }
        }
        actual = null;
        avisarCambio();
        super.onDestroy();
    }
}
