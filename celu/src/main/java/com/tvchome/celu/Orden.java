package com.tvchome.celu;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.tvchome.comun.Protocolo;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Órdenes sobre el enlace que reproduce el tele. */
final class Orden {
    private static final ExecutorService RED = Executors.newSingleThreadExecutor();
    private static final Handler PRINCIPAL = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean AJUSTES_EN_ESPERA = new AtomicBoolean();

    /** Al terminar recibe null si salió bien, o el problema. */
    static void enviar(Context c, String orden, String argumento, Consumer<String> alTerminar) {
        Context app = c.getApplicationContext();
        String ip = Ajustes.de(app).getString("ip", "");
        String pin = Ajustes.de(app).getString("pin", "");
        if (ip.isEmpty() || pin.isEmpty()) {
            alTerminar.accept("Completa la IP y el código del tele");
            return;
        }
        RED.execute(() -> {
            if (orden.equals("ajustes")) AJUSTES_EN_ESPERA.set(false);
            String problema = null;
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(ip, Protocolo.PUERTO), 4000);
                s.setSoTimeout(6000);
                s.getOutputStream().write(mensaje(app, pin, orden, argumento));
                s.getOutputStream().flush();
                int respuesta = s.getInputStream().read();
                if (respuesta == 2) problema = "Falta el permiso de ventana flotante en el tele";
                else if (respuesta != 1) problema = "Código incorrecto o app del tele antigua";
            } catch (IOException e) {
                problema = "No se pudo conectar. Abre tvChome TV en el tele";
            }
            String resultado = problema;
            PRINCIPAL.post(() -> alTerminar.accept(resultado));
        });
    }

    /** Al arrastrar un control se junta todo en un solo envío con lo último. */
    static void enviarAjustes(Context c, Consumer<String> alTerminar) {
        if (Ajustes.de(c).getString("ip", "").isEmpty()) return;
        if (AJUSTES_EN_ESPERA.getAndSet(true)) return;
        enviar(c, "ajustes", "", alTerminar);
    }

    /** Aplica un cambio de volumen del enlace, se reproduzca en el tele o en el celu. */
    static void volumenDelEnlace(Context c) {
        if (CastService.enlaceEnCelu()) CastService.aplicarAjustes();
        else if (!CastService.activo()) enviarAjustes(c, problema -> {});
    }

    private static byte[] mensaje(Context c, String pin, String orden, String argumento)
            throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(bytes);
        d.writeInt(Protocolo.MAGIA_ORDEN);
        d.writeUTF(pin);
        d.writeUTF(orden);
        d.writeUTF(argumento);
        d.writeBoolean(Ajustes.flotanteEnTele(c));
        d.writeInt(Ajustes.ventana(c));
        d.writeInt(Ajustes.completa(c));
        d.writeInt(Ajustes.posicion(c));
        d.writeInt(Ajustes.volumenEnlace(c));
        d.writeBoolean(Ajustes.muteEnlace(c));
        for (int i = 0; i < 4; i++) {
            d.writeInt(Ajustes.de(c).getInt("enlace_recorte" + i, 0));
        }
        return bytes.toByteArray();
    }
}
