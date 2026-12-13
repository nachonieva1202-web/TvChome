package com.tvchome.celu;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tvchome.comun.Protocolo;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Manda un enlace al tele, que lo reproduce solo: el celu queda libre. */
public class EnlaceActivity extends Activity {
    private static final Pattern ENLACE = Pattern.compile("https?://\\S+");
    private static final ExecutorService RED = Executors.newSingleThreadExecutor();
    private final AtomicBoolean ajustesEnEspera = new AtomicBoolean();

    private LinearLayout caja;
    private EditText enlace, ip, pin;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        caja = new LinearLayout(this);
        caja.setOrientation(LinearLayout.VERTICAL);
        int m = (int) (20 * getResources().getDisplayMetrics().density);
        caja.setPadding(m, m, m, m);

        texto("Enlace del directo o video");
        enlace = campo("https://...", "", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        ip = campo("Dirección IP del tele", Ajustes.de(this).getString("ip", ""),
                InputType.TYPE_CLASS_PHONE);
        pin = campo("Código que muestra el tele", Ajustes.de(this).getString("pin", ""),
                InputType.TYPE_CLASS_NUMBER);
        boton("Reproducir en el tele (celu libre)", this::abrir);
        boton("Reproducir desde el celu (junto al cable)", this::abrirEnCelu);
        boton("Pausar / seguir", () -> {
            if (CastService.enlaceEnCelu()) CastService.pausarEnlace();
            else enviar("pausa", "");
        });
        boton("Tocar el centro del video", () -> {
            if (CastService.enlaceEnCelu()) CastService.tocarEnlace();
            else enviar("tocar", "");
        });
        boton("Detener el video del enlace", this::detenerEnlace);
        boton("Desconectar el celu del tele", () -> {
            stopService(new Intent(this, CastService.class));
            detenerEnlace();
        });

        CheckBox flota = casilla("Ventana flotante (sin marcar: pantalla completa)",
                Ajustes.flotanteEnTele(this), "flotante");
        caja.addView(flota);
        String[] lugares = {"arriba izquierda", "arriba derecha",
                "abajo izquierda", "abajo derecha", "centro"};
        Button posicion = boton("Posición: " + lugares[Ajustes.posicion(this)], () -> {});
        posicion.setOnClickListener(v -> {
            int nueva = (Ajustes.posicion(this) + 1) % lugares.length;
            posicion.setText("Posición: " + lugares[nueva]);
            guardar("posicion", nueva);
        });
        Controles.deslizador(this, caja, "Tamaño de la ventana", 20, 100,
                Ajustes.ventana(this), v -> guardar("ventana", v));
        Controles.deslizador(this, caja, "Tamaño en pantalla completa", 30, 150,
                Ajustes.completa(this), v -> guardar("completa", v));
        Controles.deslizador(this, caja, "Volumen", 0, 100,
                Ajustes.volumen(this), v -> guardar("volumen", v));
        caja.addView(casilla("Silenciar en el tele", Ajustes.mute(this), "mute"));
        caja.addView(casilla("Silenciar el altavoz del celu (al reproducir desde el celu)",
                Ajustes.muteCelu(this), "muteCelu"));

        String[] bordes = {"Recortar izquierda", "Recortar arriba",
                "Recortar derecha", "Recortar abajo"};
        for (int i = 0; i < 4; i++) {
            String clave = "enlace_recorte" + i;
            Controles.deslizador(this, caja, bordes[i], 0, 40,
                    Ajustes.de(this).getInt(clave, 0), v -> guardar(clave, v));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(caja);
        setContentView(scroll);
        recibir(getIntent());

        // Pedido desde la pantalla principal: detener y volver.
        if (getIntent().getBooleanExtra("detener", false)) {
            detenerEnlace();
            finish();
        }
    }

    private void detenerEnlace() {
        if (CastService.enlaceEnCelu()) stopService(new Intent(this, CastService.class));
        enviar("cerrar", "");
        getSystemService(NotificationManager.class).cancel(2);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        recibir(i);
    }

    /** Toma el enlace cuando se usa "Compartir". */
    private void recibir(Intent i) {
        if (!Intent.ACTION_SEND.equals(i.getAction())) return;
        String compartido = i.getStringExtra(Intent.EXTRA_TEXT);
        if (compartido == null) return;
        Matcher m = ENLACE.matcher(compartido);
        if (m.find()) enlace.setText(m.group());
    }

    private void texto(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        caja.addView(v);
    }

    private EditText campo(String pista, String valor, int tipo) {
        EditText e = new EditText(this);
        e.setHint(pista);
        e.setText(valor);
        e.setInputType(tipo);
        caja.addView(e);
        return e;
    }

    private Button boton(String nombre, Runnable accion) {
        Button b = new Button(this);
        b.setText(nombre);
        b.setOnClickListener(v -> accion.run());
        caja.addView(b);
        return b;
    }

    private CheckBox casilla(String nombre, boolean marcada, String clave) {
        CheckBox c = new CheckBox(this);
        c.setText(nombre);
        c.setChecked(marcada);
        c.setOnCheckedChangeListener((b, valor) -> {
            Ajustes.de(this).edit().putBoolean(clave, valor).apply();
            aplicar();
        });
        return c;
    }

    private void guardar(String clave, int valor) {
        Ajustes.de(this).edit().putInt(clave, valor).apply();
        aplicar();
    }

    private void aplicar() {
        if (CastService.enlaceEnCelu()) CastService.aplicarAjustes();
        else enviarAjustes();
    }

    private void abrir() {
        Matcher m = ENLACE.matcher(enlace.getText().toString());
        if (!m.find() || m.group().length() > 4000) {
            aviso("Pega o comparte un enlace que empiece con http");
            return;
        }
        // El espejo se detiene: nada de lo que hagas en el celu se ve en el tele.
        stopService(new Intent(this, CastService.class));
        enviar("abrir", m.group());
    }

    /** El celu reproduce la página escondida y la manda como el espejo. */
    private void abrirEnCelu() {
        Matcher m = ENLACE.matcher(enlace.getText().toString());
        if (!m.find()) {
            aviso("Pega o comparte un enlace que empiece con http");
            return;
        }
        if (ip.getText().toString().trim().isEmpty()
                || pin.getText().toString().trim().isEmpty()) {
            aviso("Completa la IP y el código del tele");
            return;
        }
        Ajustes.de(this).edit().putString("ip", ip.getText().toString().trim())
                .putString("pin", pin.getText().toString().trim()).apply();
        if (!Settings.canDrawOverlays(this)) {
            Controles.pedirPermisoFlotante(this);
            return;
        }
        stopService(new Intent(this, CastService.class));
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        } else {
            pedirCaptura();
        }
    }

    @Override
    public void onRequestPermissionsResult(int codigo, String[] permisos, int[] resultados) {
        pedirCaptura();
    }

    private void pedirCaptura() {
        // Android exige este permiso para poder enviar el sonido de la página.
        startActivityForResult(getSystemService(MediaProjectionManager.class)
                .createScreenCaptureIntent(), 2);
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        if (codigo != 2 || resultado != RESULT_OK || datos == null) return;
        Matcher m = ENLACE.matcher(enlace.getText().toString());
        if (!m.find()) return;
        startForegroundService(new Intent(this, CastService.class)
                .putExtra("resultado", resultado)
                .putExtra("datos", datos)
                .putExtra("ip", ip.getText().toString().trim())
                .putExtra("pin", pin.getText().toString().trim())
                .putExtra("enlace", m.group()));
    }

    /** Al arrastrar un control se junta todo en un solo envío con lo último. */
    private void enviarAjustes() {
        if (ajustesEnEspera.getAndSet(true)) return;
        enviar("ajustes", "");
    }

    private void enviar(String orden, String argumento) {
        String destino = ip.getText().toString().trim();
        String codigo = pin.getText().toString().trim();
        if (destino.isEmpty() || codigo.isEmpty()) {
            ajustesEnEspera.set(false);
            aviso("Completa la IP y el código del tele");
            return;
        }
        Ajustes.de(this).edit().putString("ip", destino).putString("pin", codigo).apply();
        RED.execute(() -> {
            if (orden.equals("ajustes")) ajustesEnEspera.set(false);
            String problema = null;
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(destino, Protocolo.PUERTO), 4000);
                s.setSoTimeout(6000);
                s.getOutputStream().write(mensaje(codigo, orden, argumento));
                s.getOutputStream().flush();
                int respuesta = s.getInputStream().read();
                if (respuesta == 2) problema = "Falta el permiso de ventana flotante en el tele";
                else if (respuesta != 1) problema = "Código incorrecto o app del tele antigua";
            } catch (IOException e) {
                problema = "No se pudo conectar. Abre tvChome TV en el tele";
            }
            String resultado = problema;
            runOnUiThread(() -> {
                if (resultado != null) aviso(resultado);
                else if (orden.equals("cerrar")) aviso("Video detenido en el tele");
                else if (orden.equals("abrir")) {
                    aviso("Enviado al tele");
                    notificar();
                }
            });
        });
    }

    private byte[] mensaje(String codigo, String orden, String argumento) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(bytes);
        d.writeInt(Protocolo.MAGIA_ORDEN);
        d.writeUTF(codigo);
        d.writeUTF(orden);
        d.writeUTF(argumento);
        d.writeBoolean(Ajustes.flotanteEnTele(this));
        d.writeInt(Ajustes.ventana(this));
        d.writeInt(Ajustes.completa(this));
        d.writeInt(Ajustes.posicion(this));
        d.writeInt(Ajustes.volumen(this));
        d.writeBoolean(Ajustes.mute(this));
        for (int i = 0; i < 4; i++) {
            d.writeInt(Ajustes.de(this).getInt("enlace_recorte" + i, 0));
        }
        return bytes.toByteArray();
    }

    /** Acceso rápido a los controles mientras usas otras apps. */
    private void notificar() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "enlace", "Enlace en el tele", NotificationManager.IMPORTANCE_LOW));
        PendingIntent abrir = PendingIntent.getActivity(this, 1,
                new Intent(this, EnlaceActivity.class), PendingIntent.FLAG_IMMUTABLE);
        nm.notify(2, new Notification.Builder(this, "enlace")
                .setSmallIcon(android.R.drawable.ic_menu_slideshow)
                .setContentTitle("tvChome: reproduciendo en el tele")
                .setContentText("Toca para controlar")
                .setContentIntent(abrir)
                .build());
    }

    private void aviso(String t) {
        Toast.makeText(this, t, Toast.LENGTH_LONG).show();
    }
}
