package com.tvchome.tele;

import android.app.Activity;
import android.content.SharedPreferences;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.tvchome.comun.Protocolo;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.Collections;

/** Espera al celu y muestra lo que envía. */
public class ReceptorActivity extends Activity {
    private FrameLayout raiz;
    private TextureView video;
    private TextView texto;
    private String pin;

    private volatile boolean activo;
    private volatile Surface superficie;
    private ServerSocket servidor;
    private Socket cliente;
    private NsdManager nsd;
    private NsdManager.RegistrationListener registro;

    private int anchoVideo, altoVideo, tamano = 100;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // El código se crea una sola vez, así el celu puede recordarlo.
        SharedPreferences datos = getSharedPreferences("ajustes", MODE_PRIVATE);
        pin = datos.getString("pin", null);
        if (pin == null) {
            pin = String.valueOf(100000 + new SecureRandom().nextInt(900000));
            datos.edit().putString("pin", pin).apply();
        }

        raiz = new FrameLayout(this);
        video = new TextureView(this);
        video.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(
                    android.graphics.SurfaceTexture t, int w, int h) {
                superficie = new Surface(t);
            }
            @Override public void onSurfaceTextureSizeChanged(
                    android.graphics.SurfaceTexture t, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture t) {
                superficie = null;
                return true;
            }
            @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture t) {}
        });
        raiz.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        texto = new TextView(this);
        texto.setTextSize(28);
        texto.setGravity(Gravity.CENTER);
        texto.setTextColor(0xFFFFFFFF);
        texto.setBackgroundColor(0xFF000000);
        raiz.addView(texto, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);
    }

    @Override
    protected void onStart() {
        super.onStart();
        activo = true;
        esperando();
        new Thread(this::atender, "servidor").start();
        anunciar();
    }

    @Override
    protected void onStop() {
        activo = false;
        if (registro != null) {
            nsd.unregisterService(registro);
            registro = null;
        }
        try {
            if (cliente != null) cliente.close();
            if (servidor != null) servidor.close();
        } catch (IOException ignorado) {
            // Se está cerrando la app.
        }
        super.onStop();
    }

    private void esperando() {
        texto.setText("tvChome TV\n\nIP: " + direccion() + "\nCódigo: " + pin
                + "\n\nAbre tvChome en el celu");
        texto.setVisibility(TextView.VISIBLE);
    }

    private static String direccion() {
        try {
            for (NetworkInterface red : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!red.isUp() || red.isLoopback()) continue;
                for (InetAddress a : Collections.list(red.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (IOException ignorado) {
            // Sin red.
        }
        return "sin Wi-Fi";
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
                try (Socket c = s.accept()) {
                    cliente = c;
                    recibir(c);
                } catch (IOException e) {
                    // El celu se desconectó: se espera otra conexión.
                } catch (RuntimeException e) {
                    // Falló el decodificador o llegó un dato inválido.
                }
                runOnUiThread(this::esperando);
            }
        } catch (IOException e) {
            runOnUiThread(() -> texto.setText("No se pudo abrir la conexión. Cierra y vuelve a abrir."));
        }
    }

    private void recibir(Socket c) throws IOException {
        c.setSoTimeout(10000);
        DataInputStream in = new DataInputStream(new BufferedInputStream(c.getInputStream()));
        if (in.readInt() != Protocolo.MAGIA) return;
        boolean valido = pin.equals(in.readUTF());
        if (!valido) {
            try {
                Thread.sleep(2000); // frena los intentos repetidos
            } catch (InterruptedException e) {
                return;
            }
        }
        c.getOutputStream().write(valido ? 1 : 0);
        c.getOutputStream().flush();
        if (!valido) return;
        c.setSoTimeout(30000);
        runOnUiThread(() -> texto.setVisibility(TextView.GONE));

        Decodificador decodificador = null;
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
                    int nw = w, nh = h;
                    runOnUiThread(() -> {
                        anchoVideo = nw;
                        altoVideo = nh;
                        acomodar();
                    });
                } else if (tipo == Protocolo.AJUSTES) {
                    int nuevoTamano = in.readInt();
                    int volumen = in.readInt();
                    boolean mute = in.readBoolean();
                    sonido.volumen(mute ? 0f : volumen / 100f);
                    runOnUiThread(() -> {
                        tamano = nuevoTamano;
                        acomodar();
                    });
                } else {
                    byte[] datos = new byte[largo];
                    in.readFully(datos);
                    if (tipo == Protocolo.AUDIO) {
                        sonido.reproducir(datos);
                    } else if (tipo == Protocolo.VIDEO && superficie != null && w > 0) {
                        boolean config = Decodificador.esConfiguracion(datos);
                        // Cada decodificador empieza con los datos de configuración.
                        if (decodificador == null && config) {
                            decodificador = new Decodificador(superficie, w, h);
                        }
                        if (decodificador != null) decodificador.agregar(datos);
                    }
                }
            }
        } finally {
            if (decodificador != null) decodificador.cerrar();
            sonido.cerrar();
        }
    }

    /** Ajusta la imagen a la proporción del celu y al tamaño elegido. */
    private void acomodar() {
        if (anchoVideo == 0 || raiz.getWidth() == 0) return;
        float escala = Math.min((float) raiz.getWidth() / anchoVideo,
                (float) raiz.getHeight() / altoVideo) * tamano / 100f;
        video.setLayoutParams(new FrameLayout.LayoutParams(
                Math.round(anchoVideo * escala), Math.round(altoVideo * escala), Gravity.CENTER));
    }
}
