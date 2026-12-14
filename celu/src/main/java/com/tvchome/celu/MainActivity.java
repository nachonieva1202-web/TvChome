package com.tvchome.celu;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tvchome.comun.Protocolo;

/** Panel en pantalla completa. */
public class MainActivity extends Activity {
    private static final int PEDIR_AUDIO = 1, PEDIR_CAPTURA = 2;

    private EditText ip, pin;
    private Button boton;
    private TextView estado;
    private LinearLayout caja;
    private NsdManager nsd;
    private NsdManager.DiscoveryListener busqueda;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        nsd = (NsdManager) getSystemService(NSD_SERVICE);

        caja = new LinearLayout(this);
        caja.setOrientation(LinearLayout.VERTICAL);
        int m = (int) (20 * getResources().getDisplayMetrics().density);
        caja.setPadding(m, m, m, m);

        estado = new TextView(this);
        estado.setTextSize(18);
        caja.addView(estado);

        ip = campo("Dirección IP del tele", Ajustes.de(this).getString("ip", ""),
                InputType.TYPE_CLASS_PHONE);
        pin = campo("Código que muestra el tele", Ajustes.de(this).getString("pin", ""),
                InputType.TYPE_CLASS_NUMBER);
        boton("Buscar tele", this::buscar);
        boton = boton("", this::iniciar);
        boton("Botón flotante (minimizar app)", this::flotante);
        boton("Reproducir un enlace en el tele",
                () -> startActivity(new Intent(this, EnlaceActivity.class)));
        boton("Detener el video del enlace", this::detenerEnlace);
        boton("Desconectar el celu del tele", this::desconectar);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(caja);
        setContentView(scroll);
    }

    private LinearLayout controles;

    @Override
    protected void onResume() {
        super.onResume();
        // Se rehacen para mostrar lo que se haya cambiado desde la burbuja.
        if (controles != null) caja.removeView(controles);
        controles = Controles.crear(this);
        caja.addView(controles);
        CastService.alCambiar = this::actualizar;
        CastService.ocultarBurbuja();
        actualizar();
    }

    @Override
    protected void onPause() {
        CastService.alCambiar = null;
        super.onPause();
    }

    @Override
    protected void onStop() {
        // Al salir de la app queda el botón flotante para ajustar.
        CastService.mostrarBurbuja();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        dejarDeBuscar();
        super.onDestroy();
    }

    private EditText campo(String pista, String valor, int tipo) {
        EditText e = new EditText(this);
        e.setHint(pista);
        e.setText(valor);
        e.setInputType(tipo);
        caja.addView(e);
        return e;
    }

    private Button boton(String texto, Runnable accion) {
        Button b = new Button(this);
        b.setText(texto);
        b.setOnClickListener(v -> accion.run());
        caja.addView(b);
        return b;
    }

    private void actualizar() {
        boolean activo = CastService.activo();
        boton.setText("Iniciar transmisión");
        boton.setEnabled(!activo);
        estado.setText(activo ? "Transmitiendo" : "Sin transmitir");
    }

    private void detenerEnlace() {
        if (CastService.enlaceEnCelu()) stopService(new Intent(this, CastService.class));
        getSystemService(NotificationManager.class).cancel(2);
        Orden.enviar(this, "cerrar", "",
                problema -> aviso(problema != null ? problema : "Video detenido en el tele"));
    }

    private void desconectar() {
        if (!CastService.activo()) {
            aviso("El celu no está conectado");
            return;
        }
        stopService(new Intent(this, CastService.class));
    }

    private void iniciar() {
        if (CastService.activo()) return;
        if (ip.getText().toString().trim().isEmpty() || pin.getText().toString().trim().isEmpty()) {
            aviso("Completa la IP y el código del tele");
            return;
        }
        Ajustes.de(this).edit()
                .putString("ip", ip.getText().toString().trim())
                .putString("pin", pin.getText().toString().trim())
                .apply();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PEDIR_AUDIO);
        } else {
            pedirCaptura();
        }
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permisos, int[] resultados) {
        // Si no da permiso de audio se transmite solo la imagen.
        if (codigo == PEDIR_AUDIO) pedirCaptura();
    }

    private void pedirCaptura() {
        MediaProjectionManager mpm =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mpm.createScreenCaptureIntent(), PEDIR_CAPTURA);
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        if (codigo != PEDIR_CAPTURA || resultado != RESULT_OK || datos == null) return;
        Intent i = new Intent(this, CastService.class)
                .putExtra("resultado", resultado)
                .putExtra("datos", datos)
                .putExtra("ip", ip.getText().toString().trim())
                .putExtra("pin", pin.getText().toString().trim());
        startForegroundService(i);
    }

    private void flotante() {
        if (!Settings.canDrawOverlays(this)) {
            Controles.pedirPermisoFlotante(this);
        } else if (!CastService.activo()) {
            aviso("Primero inicia la transmisión");
        } else {
            CastService.mostrarBurbuja();
            moveTaskToBack(true);
        }
    }

    private void buscar() {
        dejarDeBuscar();
        aviso("Buscando... abre tvChome en el tele");
        busqueda = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo s) {
                nsd.resolveService(s, new NsdManager.ResolveListener() {
                    @Override public void onServiceResolved(NsdServiceInfo r) {
                        runOnUiThread(() -> {
                            ip.setText(r.getHost().getHostAddress());
                            aviso("Tele encontrado");
                            dejarDeBuscar();
                        });
                    }
                    @Override public void onResolveFailed(NsdServiceInfo r, int error) {}
                });
            }
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}
            @Override public void onServiceLost(NsdServiceInfo s) {}
            @Override public void onStartDiscoveryFailed(String t, int e) {}
            @Override public void onStopDiscoveryFailed(String t, int e) {}
        };
        nsd.discoverServices(Protocolo.SERVICIO, NsdManager.PROTOCOL_DNS_SD, busqueda);
    }

    private void dejarDeBuscar() {
        if (busqueda == null) return;
        try {
            nsd.stopServiceDiscovery(busqueda);
        } catch (IllegalArgumentException ignorado) {
            // La búsqueda ya había terminado.
        }
        busqueda = null;
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_SHORT).show();
    }
}
