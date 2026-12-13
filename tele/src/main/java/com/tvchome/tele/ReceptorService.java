package com.tvchome.tele;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.Surface;
import android.view.WindowManager;

import com.tvchome.comun.Protocolo;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.security.SecureRandom;

/** Sigue recibiendo aunque en el tele se use otra app. */
public class ReceptorService extends Service {
    /** La pantalla principal se entera de los cambios. Solo se usan en el hilo principal. */
    static Runnable alCambiar;
    static boolean conectado;
    static String error;
    /** Se usa cuando el tele no permite ventanas flotantes. */
    static volatile Imagen imagenEnApp;

    private final Handler principal = new Handler(Looper.getMainLooper());
    private volatile boolean activo;
    private volatile ServerSocket servidor;
    private volatile Socket cliente;
    private volatile Imagen ventana;
    private final Object turno = new Object(); // un solo espejo a la vez
    private final Object freno = new Object();
    private Reproductor reproductor;
    private NsdManager nsd;
    private NsdManager.RegistrationListener registro;

    // Último tamaño de video y ajustes recibidos (hilo principal).
    private int anchoVideo, altoVideo;
    private boolean flotante = true;
    private int tamanoVentana = 40, tamanoCompleta = 100, posicion = 1;
    private int[] recorte = new int[4];

    /** El código se crea una sola vez, así el celu puede recordarlo. */
    static String pin(Context c) {
        SharedPreferences datos = c.getSharedPreferences("ajustes", MODE_PRIVATE);
        String pin = datos.getString("pin", null);
        if (pin == null) {
            pin = String.valueOf(100000 + new SecureRandom().nextInt(900000));
            datos.edit().putString("pin", pin).apply();
        }
        return pin;
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        startForeground(1, notificacion());
        reproductor = new Reproductor(this);
        activo = true;
        error = null;
        new Thread(this::atender, "servidor").start();
        anunciar();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        activo = false;
        if (registro != null) nsd.unregisterService(registro);
        try {
            if (cliente != null) cliente.close();
            if (servidor != null) servidor.close();
        } catch (IOException ignorado) {
            // Se está cerrando la app.
        }
        quitarVentana();
        reproductor.cerrar();
        conectado = false;
        super.onDestroy();
    }

    private Notification notificacion() {
        PendingIntent abrir = PendingIntent.getActivity(this, 0,
                new Intent(this, ReceptorActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("receptor", "Receptor",
                            NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, "receptor");
        } else {
            b = new Notification.Builder(this);
        }
        return b.setSmallIcon(android.R.drawable.ic_menu_slideshow)
                .setContentTitle("tvChome TV está esperando al celu")
                .setContentIntent(abrir)
                .build();
    }

    /** Publica el servicio para que el celu lo encuentre solo. */
    private void anunciar() {
        nsd = (NsdManager) getSystemService(NSD_SERVICE);
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName("tvChome TV");
        info.setServiceType(Protocolo.SERVICIO);
        info.setPort(Protocolo.PUERTO);
        registro = new NsdManager.RegistrationListener() {
            @Override public void onServiceRegistered(NsdServiceInfo s) {}
            @Override public void onRegistrationFailed(NsdServiceInfo s, int e) {}
            @Override public void onServiceUnregistered(NsdServiceInfo s) {}
            @Override public void onUnregistrationFailed(NsdServiceInfo s, int e) {}
        };
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, registro);
    }

    private void atender() {
        try (ServerSocket s = new ServerSocket(Protocolo.PUERTO)) {
            servidor = s;
            while (activo && !s.isClosed()) {
                try {
                    Socket c = s.accept();
                    new Thread(() -> atenderCliente(c), "cliente").start();
                } catch (IOException e) {
                    // Se cerró el servidor o falló un intento de conexión.
                }
            }
        } catch (IOException e) {
            principal.post(() -> {
                error = "No se pudo abrir la conexión. Cierra tvChome y vuelve a abrirlo.";
                avisar();
            });
        }
    }

    private void avisar() {
        if (alCambiar != null) alCambiar.run();
    }

    private Imagen destino() {
        Imagen v = ventana;
        return v != null ? v : imagenEnApp;
    }

    private Surface superficie() {
        Imagen i = destino();
        return i == null ? null : i.superficie;
    }

    private void atenderCliente(Socket entrante) {
        try (Socket c = entrante) {
            c.setSoTimeout(10000);
            DataInputStream in =
                    new DataInputStream(new BufferedInputStream(c.getInputStream()));
            int magia = in.readInt();
            if (magia == Protocolo.MAGIA_ORDEN) orden(c, in);
            else if (magia == Protocolo.MAGIA) espejo(c, in);
        } catch (IOException e) {
            // El celu se desconectó.
        } catch (RuntimeException e) {
            // Llegó un dato inválido.
        }
    }

    private boolean validar(String codigo) {
        if (pin(this).equals(codigo)) return true;
        synchronized (freno) {
            esperar(2000); // frena los intentos repetidos, uno por vez
        }
        return false;
    }

    private static void responder(Socket c, int valor) throws IOException {
        c.getOutputStream().write(valor);
        c.getOutputStream().flush();
    }

    /** Órdenes sobre el enlace que reproduce el propio tele. */
    private void orden(Socket c, DataInputStream in) throws IOException {
        String codigo = in.readUTF(), orden = in.readUTF(), argumento = in.readUTF();
        Vista vista = Vista.leer(in);
        if (!validar(codigo)) {
            responder(c, 0);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            responder(c, 2);
            return;
        }
        principal.post(() -> {
            if (!activo) return;
            if (orden.equals("abrir")) {
                cerrarEspejo();
                reproductor.abrir(argumento, vista);
                return;
            }
            reproductor.ajustar(vista);
            if (orden.equals("pausa")) reproductor.pausar();
            else if (orden.equals("tocar")) reproductor.tocar();
            else if (orden.equals("cerrar")) reproductor.cerrar();
        });
        responder(c, 1);
    }

    private void cerrarEspejo() {
        Socket s = cliente;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignorado) {
                // Ya estaba cerrado.
            }
        }
        quitarVentana();
    }

    private void espejo(Socket c, DataInputStream in) throws IOException {
        boolean valido = validar(in.readUTF());
        responder(c, valido ? 1 : 0);
        if (!valido) return;
        Socket anterior = cliente;
        cliente = c;
        if (anterior != null) anterior.close();
        synchronized (turno) {
            if (cliente != c) return;
            try {
                recibir(c, in);
            } finally {
                principal.post(() -> {
                    quitarVentana();
                    conectado = false;
                    avisar();
                });
            }
        }
    }

    private void recibir(Socket c, DataInputStream in) throws IOException {
        c.setSoTimeout(30000);
        principal.post(() -> {
            reproductor.cerrar(); // el espejo reemplaza al enlace
            anchoVideo = altoVideo = 0;
            conectado = true;
            crearVentana();
            avisar();
        });
        // La ventana tarda un momento en estar lista para dibujar.
        // Con permiso se espera la ventana flotante, no el recuadro de la app.
        boolean flota = Settings.canDrawOverlays(this);
        for (int i = 0; i < 60 && (superficie() == null || flota && ventana == null); i++) {
            esperar(50);
        }

        Decodificador decodificador = null;
        Surface usada = null;
        byte[] config = null;
        boolean porSoftware = false;
        Sonido sonido = new Sonido();
        int w = 0, h = 0;
        try {
            while (activo) {
                int tipo = in.readInt();
                int largo = in.readInt();
                if (largo < 0 || largo > Protocolo.MAX_MENSAJE) return;
                if (tipo == Protocolo.TAMANO_VIDEO) {
                    w = in.readInt();
                    h = in.readInt();
                    if (decodificador != null) decodificador.cerrar();
                    decodificador = null;
                    config = null;
                    int nw = w, nh = h;
                    principal.post(() -> {
                        anchoVideo = nw;
                        altoVideo = nh;
                        acomodar();
                    });
                } else if (tipo == Protocolo.AJUSTES) {
                    boolean enVentana = in.readBoolean();
                    int chica = in.readInt();
                    int grande = in.readInt();
                    int donde = in.readInt();
                    int volumen = in.readInt();
                    boolean mute = in.readBoolean();
                    int[] bordes = new int[4];
                    for (int i = 0; i < 4; i++) {
                        bordes[i] = Math.max(0, Math.min(in.readInt(), 80));
                    }
                    sonido.volumen(mute ? 0f : volumen / 100f);
                    principal.post(() -> {
                        flotante = enVentana;
                        tamanoVentana = chica;
                        tamanoCompleta = grande;
                        posicion = donde;
                        recorte = bordes;
                        acomodar();
                    });
                } else {
                    byte[] datos = new byte[largo];
                    in.readFully(datos);
                    if (tipo == Protocolo.AUDIO) {
                        sonido.reproducir(datos);
                    } else if (tipo == Protocolo.VIDEO && largo > 4 && w > 0) {
                        if (Decodificador.esConfiguracion(datos)) {
                            config = datos;
                            continue;
                        }
                        Surface actual = superficie();
                        if (decodificador != null && actual != usada) {
                            decodificador.cerrar();
                            decodificador = null;
                        }
                        try {
                            // Un decodificador nuevo solo puede empezar en un cuadro clave.
                            if (decodificador == null && actual != null && config != null
                                    && Decodificador.esClave(datos)) {
                                decodificador = new Decodificador(actual, w, h, porSoftware);
                                usada = actual;
                                decodificador.agregar(config);
                            }
                            if (decodificador != null && !decodificador.agregar(datos)) {
                                // Se trabó, casi siempre porque otra app usa el chip de video.
                                decodificador.cerrar();
                                decodificador = null;
                                porSoftware = true;
                            }
                        } catch (IOException | RuntimeException e) {
                            // Otra app puede ocupar el decodificador: se reintenta luego.
                            porSoftware = true;
                            if (decodificador != null) decodificador.cerrar();
                            decodificador = null;
                        }
                    }
                }
            }
        } finally {
            if (decodificador != null) decodificador.cerrar();
            sonido.cerrar();
        }
    }

    private static void esperar(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void crearVentana() {
        if (!activo || ventana != null || !Settings.canDrawOverlays(this)) return;
        Imagen nueva = new Imagen(this);
        int tipo = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
        // No toma el foco: el control remoto sigue manejando la app de abajo.
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(320, 180, tipo,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.END;
        try {
            ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(nueva.raiz, p);
            ventana = nueva;
        } catch (RuntimeException e) {
            ventana = null; // El tele rechazó la ventana: se usa la app.
        }
    }

    private void quitarVentana() {
        if (ventana == null) return;
        ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(ventana.raiz);
        ventana = null;
    }

    /** Aplica modo, tamaño y posición. */
    private void acomodar() {
        Imagen i = destino();
        if (i == null || anchoVideo == 0) return;
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics pantalla = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(pantalla);
        boolean enVentana = ventana != null && flotante;
        int porcentaje = enVentana ? tamanoVentana : tamanoCompleta;
        // El tamaño elegido se aplica a la parte que queda visible.
        float visibleAncho = anchoVideo * Math.max(20, 100 - recorte[0] - recorte[2]) / 100f;
        float visibleAlto = altoVideo * Math.max(20, 100 - recorte[1] - recorte[3]) / 100f;
        float escala = Math.min(pantalla.widthPixels / visibleAncho,
                pantalla.heightPixels / visibleAlto) * porcentaje / 100f;
        int[] visible = i.medir(Math.round(anchoVideo * escala),
                Math.round(altoVideo * escala), recorte);
        if (ventana == null) return;

        WindowManager.LayoutParams p = (WindowManager.LayoutParams) i.raiz.getLayoutParams();
        if (enVentana) {
            p.width = visible[0];
            p.height = visible[1];
            int[] lugares = {Gravity.TOP | Gravity.START, Gravity.TOP | Gravity.END,
                    Gravity.BOTTOM | Gravity.START, Gravity.BOTTOM | Gravity.END,
                    Gravity.CENTER};
            p.gravity = lugares[Math.max(0, Math.min(posicion, 4))];
            p.x = p.y = posicion == 4 ? 0 : 32;
            i.raiz.setBackgroundColor(0x00000000);
        } else {
            p.width = pantalla.widthPixels;
            p.height = pantalla.heightPixels;
            p.gravity = Gravity.TOP | Gravity.START;
            p.x = p.y = 0;
            i.raiz.setBackgroundColor(0xFF000000);
        }
        wm.updateViewLayout(i.raiz, p);
    }
}
