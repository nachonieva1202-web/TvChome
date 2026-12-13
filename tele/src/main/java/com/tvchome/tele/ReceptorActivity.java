package com.tvchome.tele;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/** Muestra la IP y el código, y pide el permiso para la ventana flotante. */
public class ReceptorActivity extends Activity {
    private Imagen imagen;
    private LinearLayout menu;
    private TextView texto;
    private Button permiso;
    private boolean sinPantallaDePermiso;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout raiz = new FrameLayout(this);
        imagen = new Imagen(this);
        raiz.addView(imagen.raiz, new FrameLayout.LayoutParams(-1, -1));

        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setGravity(Gravity.CENTER);
        menu.setBackgroundColor(0xFF000000);
        texto = new TextView(this);
        texto.setTextSize(22);
        texto.setGravity(Gravity.CENTER);
        texto.setTextColor(0xFFFFFFFF);
        menu.addView(texto);
        permiso = boton("Permitir ventana flotante", this::pedirPermiso);
        boton("Cerrar tvChome", () -> {
            stopService(new Intent(this, ReceptorService.class));
            finish();
        });
        raiz.addView(menu, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);
    }

    private Button boton(String nombre, Runnable accion) {
        Button b = new Button(this);
        b.setText(nombre);
        b.setOnClickListener(v -> accion.run());
        menu.addView(b, new LinearLayout.LayoutParams(-2, -2));
        return b;
    }

    @Override
    protected void onResume() {
        super.onResume();
        ReceptorService.imagenEnApp = imagen;
        ReceptorService.alCambiar = this::actualizar;
        Intent i = new Intent(this, ReceptorService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        actualizar();
    }

    @Override
    protected void onPause() {
        ReceptorService.alCambiar = null;
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (ReceptorService.imagenEnApp == imagen) ReceptorService.imagenEnApp = null;
        super.onStop();
    }

    private void actualizar() {
        boolean puede = Settings.canDrawOverlays(this);
        // Sin permiso, la imagen se ve aquí mismo, a pantalla completa.
        menu.setVisibility(!puede && ReceptorService.conectado ? View.GONE : View.VISIBLE);
        permiso.setVisibility(puede ? View.GONE : View.VISIBLE);

        String estado;
        if (ReceptorService.error != null) {
            estado = ReceptorService.error;
        } else if (ReceptorService.conectado) {
            estado = "Celu conectado.\nPulsa Inicio en el control y abre la app que quieras.";
        } else if (puede) {
            estado = "Conecta el celu. Después pulsa Inicio y abre la app que quieras.";
        } else if (sinPantallaDePermiso) {
            estado = "Este tele no muestra el permiso. Búscalo en Ajustes > Apps >\n"
                    + "Acceso especial > Mostrar sobre otras apps, o actívalo por ADB.";
        } else {
            estado = "Falta el permiso para flotar sobre otras apps.";
        }
        texto.setText("tvChome TV\n\nIP: " + direccion() + "\nCódigo: "
                + ReceptorService.pin(this) + "\n\n" + estado + "\n");
    }

    private void pedirPermiso() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException | SecurityException e) {
            sinPantallaDePermiso = true;
            actualizar();
        }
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
}
