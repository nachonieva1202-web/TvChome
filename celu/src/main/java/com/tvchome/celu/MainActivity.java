package com.tvchome.celu;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tvchome.comun.Protocolo;

import java.util.Calendar;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** La app del celu: cinco secciones y la barra de abajo. */
public class MainActivity extends Activity {
    private static final int PEDIR_AUDIO = 1, PEDIR_CAPTURA = 2, PEDIR_SOLO_AUDIO = 3;
    private static final Pattern ENLACE = Pattern.compile("https?://\\S+");

    private ScrollView scroll;
    private LinearLayout contenido, barra;
    private String pestana = "inicio", dibujada = "";
    private String url = "";
    private String enlacePendiente; // null: se transmite la pantalla
    private boolean recorteAbierto;
    private NsdManager nsd;
    private NsdManager.DiscoveryListener busqueda;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        nsd = (NsdManager) getSystemService(NSD_SERVICE);
        url = Ajustes.de(this).getString("enlace_url", "");

        LinearLayout raiz = Ui.columna(this);
        raiz.setBackgroundColor(Ui.CREMA);
        scroll = new ScrollView(this);
        contenido = Ui.columna(this);
        int m = Ui.dp(this, 16);
        contenido.setPadding(m, m, m, m);
        scroll.addView(contenido);
        raiz.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        barra = Ui.fila(this);
        barra.setBackgroundColor(Ui.TARJETA);
        barra.setElevation(Ui.dp(this, 8));
        raiz.addView(barra, new LinearLayout.LayoutParams(-1, Ui.dp(this, 78)));
        setContentView(raiz);
        recibir(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        recibir(i);
        dibujar();
    }

    /** Atiende "Compartir" y los toques en las notificaciones. */
    private void recibir(Intent i) {
        String ver = i.getStringExtra("ver");
        if (ver != null) pestana = ver;
        if (!Intent.ACTION_SEND.equals(i.getAction())) return;
        String compartido = i.getStringExtra(Intent.EXTRA_TEXT);
        if (compartido == null) return;
        Matcher m = ENLACE.matcher(compartido);
        if (m.find()) {
            url = m.group();
            pestana = "enlace";
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        CastService.alCambiar = this::dibujar;
        CastService.ocultarBurbuja();
        dibujar();
    }

    @Override
    protected void onPause() {
        CastService.alCambiar = null;
        super.onPause();
    }

    @Override
    protected void onStop() {
        // Al salir de la app queda el botón flotante.
        CastService.mostrarBurbuja();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        dejarDeBuscar();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (pestana.equals("inicio")) super.onBackPressed();
        else ir("inicio");
    }

    private void ir(String destino) {
        pestana = destino;
        dibujar();
    }

    private void dibujar() {
        int altura = pestana.equals(dibujada) ? scroll.getScrollY() : 0;
        dibujada = pestana;
        contenido.removeAllViews();
        switch (pestana) {
            case "pantalla": pantalla(); break;
            case "enlace": enlace(); break;
            case "sonido": sonido(); break;
            case "tele": tele(); break;
            default: inicio();
        }
        barraDeAbajo();
        scroll.post(() -> scroll.scrollTo(0, altura));
    }

    private void encabezado(String chico, String grande, int icono, String nombre, Runnable accion) {
        LinearLayout f = Ui.fila(this);
        LinearLayout textos = Ui.columna(this);
        textos.addView(Ui.texto(this, chico, 13, Ui.GRIS, false));
        textos.addView(Ui.texto(this, grande, 25, Ui.TINTA, true));
        f.addView(textos, new LinearLayout.LayoutParams(0, -2, 1));
        f.addView(Ui.redondo(this, icono, Ui.TARJETA, Ui.TINTA, nombre, accion));
        Ui.poner(contenido, f, 0);
    }

    private void barraDeAbajo() {
        barra.removeAllViews();
        seccion("inicio", "Inicio", R.drawable.ic_casa);
        seccion("pantalla", "Pantalla", R.drawable.ic_espejo);

        boolean activo = CastService.activo();
        LinearLayout centro = Ui.columna(this);
        centro.setGravity(Gravity.CENTER);
        View circulo = Ui.redondo(this, activo ? R.drawable.ic_parar : R.drawable.ic_play,
                activo ? Ui.ROJO : Ui.VERDE, Ui.BLANCO,
                activo ? "Detener" : "Transmitir", this::botonCentral);
        centro.addView(circulo, new LinearLayout.LayoutParams(Ui.dp(this, 50), Ui.dp(this, 50)));
        centro.addView(Ui.texto(this, activo ? "Detener" : "Transmitir", 11, Ui.GRIS, false));
        barra.addView(centro, new LinearLayout.LayoutParams(0, -1, 1));

        seccion("enlace", "Enlace", R.drawable.ic_enlace);
        seccion("sonido", "Sonido", R.drawable.ic_sonido);
    }

    private void seccion(String id, String nombre, int icono) {
        boolean aqui = pestana.equals(id);
        LinearLayout c = Ui.columna(this);
        c.setGravity(Gravity.CENTER);
        c.addView(Ui.icono(this, icono, aqui ? Ui.VERDE : Ui.GRIS),
                new LinearLayout.LayoutParams(Ui.dp(this, 23), Ui.dp(this, 23)));
        TextView t = Ui.texto(this, nombre, 11, aqui ? Ui.VERDE : Ui.GRIS, aqui);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        c.setBackground(Ui.tocable(null));
        c.setOnClickListener(v -> ir(id));
        barra.addView(c, new LinearLayout.LayoutParams(0, -1, 1));
    }

    // ---------- Inicio ----------

    private void inicio() {
        int hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String saludo = hora < 6 || hora >= 20 ? "Buenas noches"
                : hora < 13 ? "Buenos días" : "Buenas tardes";
        encabezado(saludo, "tvChome", R.drawable.ic_ajustes, "Tele y permisos", () -> ir("tele"));
        estado();

        LinearLayout accesos = Ui.tarjeta(contenido);
        accesos.addView(Ui.texto(this, "Accesos rápidos", 13, Ui.TINTA, true));
        Ui.enFila(accesos, 10,
                acceso("Espejo", R.drawable.ic_espejo, () -> ir("pantalla")),
                acceso("Enlace", R.drawable.ic_enlace, () -> ir("enlace")),
                acceso("Recortar", R.drawable.ic_recortar, this::recortar),
                acceso("Flotante", R.drawable.ic_flotante, this::flotante));
        ahora();

        LinearLayout cortar = Ui.tarjeta(contenido);
        cortar.addView(Ui.boton(this, Ui.PARAR, R.drawable.ic_parar,
                "Detener video del enlace", this::detenerEnlace));
        Ui.poner(cortar, Ui.boton(this, Ui.PARAR, R.drawable.ic_desconectar,
                "Desconectar el celu del tele", this::desconectar), 8);
    }

    private boolean hayDatos() {
        return !Ajustes.de(this).getString("ip", "").isEmpty()
                && !Ajustes.de(this).getString("pin", "").isEmpty();
    }

    private boolean enlaceEnTele() {
        return Ajustes.de(this).getBoolean("enlace_en_tele", false);
    }

    private void estado() {
        String titulo, detalle = Ajustes.de(this).getString("ip", "") + " · código guardado";
        if (!hayDatos()) {
            titulo = "Conecta tu tele";
            detalle = "Toca aquí para poner la IP y el código";
        } else if (CastService.enlaceEnCelu()) {
            titulo = "Enlace desde el celu";
        } else if (CastService.activo()) {
            titulo = "Transmitiendo";
        } else if (enlaceEnTele()) {
            titulo = "Enlace en el tele";
        } else {
            titulo = "Listo para transmitir";
        }
        LinearLayout t = Ui.tarjeta(contenido);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF6F8B59, 0xFF3B5A2B});
        d.setCornerRadius(Ui.dp(this, 20));
        t.setBackground(Ui.tocable(d));
        LinearLayout f = Ui.fila(this);
        LinearLayout textos = Ui.columna(this);
        textos.addView(Ui.texto(this, "Tu tele", 12, Ui.BLANCO, false));
        textos.addView(Ui.texto(this, titulo, 21, Ui.BLANCO, true));
        textos.addView(Ui.texto(this, detalle, 12, Ui.BLANCO, false));
        f.addView(textos, new LinearLayout.LayoutParams(0, -2, 1));
        f.addView(Ui.icono(this, R.drawable.ic_tv, Ui.BLANCO),
                new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        t.addView(f);
        t.setOnClickListener(v -> ir("tele"));
    }

    private View acceso(String nombre, int icono, Runnable accion) {
        LinearLayout c = Ui.columna(this);
        c.setGravity(Gravity.CENTER);
        LinearLayout cuadro = Ui.fila(this);
        cuadro.setGravity(Gravity.CENTER);
        cuadro.setBackground(Ui.fondo(this, Ui.CREMA, 15));
        cuadro.addView(Ui.icono(this, icono, Ui.TINTA),
                new LinearLayout.LayoutParams(Ui.dp(this, 23), Ui.dp(this, 23)));
        c.addView(cuadro, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        TextView t = Ui.texto(this, nombre, 11, Ui.TINTA, false);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        c.setOnClickListener(v -> accion.run());
        return c;
    }

    private void ahora() {
        LinearLayout t = Ui.tarjeta(contenido);
        t.addView(Ui.texto(this, "Ahora en el tele", 13, Ui.TINTA, true));
        boolean link = CastService.enlaceEnCelu() || !CastService.activo() && enlaceEnTele();
        boolean espejo = CastService.activo() && !CastService.enlaceEnCelu();
        boolean flota = Ajustes.flotanteEnTele(this);
        String titulo = link ? (flota ? "Directo en ventana" : "Directo en pantalla completa")
                : espejo ? "Espejo del celu" : "Nada todavía";
        String host = Uri.parse(Ajustes.de(this).getString("enlace_url", "")).getHost();
        String detalle = link ? (host == null ? "" : host)
                : espejo ? (flota ? "Ventana flotante" : "Pantalla completa")
                : "Transmite la pantalla o un enlace";

        LinearLayout f = Ui.fila(this);
        f.addView(Ui.redondo(this, R.drawable.ic_radio, Ui.SUAVE, Ui.VERDE, titulo, () -> {}));
        LinearLayout textos = Ui.columna(this);
        textos.setPadding(Ui.dp(this, 10), 0, 0, 0);
        textos.addView(Ui.texto(this, titulo, 13, Ui.TINTA, true));
        textos.addView(Ui.texto(this, detalle, 12, Ui.GRIS, false));
        f.addView(textos, new LinearLayout.LayoutParams(0, -2, 1));
        if (link) {
            f.addView(Ui.redondo(this, R.drawable.ic_pausa, Ui.VERDE, Ui.BLANCO,
                    "Pausar o seguir", this::pausar));
        }
        Ui.poner(t, f, 8);
    }

    // ---------- Pantalla ----------

    private void pantalla() {
        encabezado("Espejo del celu", "Pantalla", R.drawable.ic_espejo, "Volver al inicio",
                () -> ir("inicio"));
        LinearLayout vista = Ui.tarjeta(contenido);
        vista.addView(Ui.texto(this, "Cómo se ve en el tele", 13, Ui.TINTA, true));
        Bloques.modoYTamano(vista, this::dibujar);
        Bloques.posicion(Ui.tarjeta(contenido));

        LinearLayout corte = Ui.tarjeta(contenido);
        corte.addView(Ui.texto(this, "Recorte", 13, Ui.TINTA, true));
        Ui.enFila(corte, 8,
                Ui.boton(this, Ui.LLENO, R.drawable.ic_recortar, "Recortar mirando",
                        this::recortar),
                Ui.boton(this, Ui.CLARO, R.drawable.ic_deshacer, "Quitar", () -> {
                    Ajustes.guardarRecorte(this, new int[4]);
                    Bloques.aplicar(this);
                    aviso("Recorte quitado");
                }));

        LinearLayout giro = Ui.tarjeta(contenido);
        giro.addView(Ui.texto(this, "Orientación", 13, Ui.TINTA, true));
        Ui.poner(giro, Ui.segmentos(this, new String[]{"Automática", "Horizontal", "Vertical"},
                Ajustes.orientacion(this), i -> {
                    if (i != Ajustes.AUTO && !Settings.canDrawOverlays(this)) {
                        pedirPermisoFlotante();
                        giro.post(this::dibujar);
                        return;
                    }
                    Bloques.guardar(this, "orientacion", i);
                }), 8);

        Ui.tarjeta(contenido).addView(Ui.boton(this, Ui.CLARO, R.drawable.ic_flotante,
                "Botón flotante", this::flotante));
    }

    private void recortar() {
        if (!Settings.canDrawOverlays(this)) {
            pedirPermisoFlotante();
        } else if (!CastService.activo() || CastService.enlaceEnCelu()) {
            aviso("Primero transmite la pantalla con el botón Transmitir");
        } else {
            // Se minimiza para ver lo que se quiere recortar.
            moveTaskToBack(true);
            CastService.recortar();
        }
    }

    private void flotante() {
        if (!Settings.canDrawOverlays(this)) {
            pedirPermisoFlotante();
        } else if (!CastService.activo() || CastService.enlaceEnCelu()) {
            aviso("Primero transmite la pantalla con el botón Transmitir");
        } else {
            CastService.mostrarBurbuja();
            moveTaskToBack(true);
        }
    }

    private void pedirPermisoFlotante() {
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    // ---------- Enlace ----------

    private void enlace() {
        encabezado("Directos y videos", "Enlace", R.drawable.ic_enlace, "Volver al inicio",
                () -> ir("inicio"));
        LinearLayout envio = Ui.tarjeta(contenido);
        EditText campo = campo(envio, "Pega el enlace (https://...)", url,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, v -> url = v);
        campo.setSingleLine(true);
        Ui.poner(envio, Ui.boton(this, Ui.LLENO, R.drawable.ic_tv, "Reproducir en el tele",
                this::abrirEnTele), 10);
        nota(envio, "El celu queda libre");
        Ui.poner(envio, Ui.boton(this, Ui.CLARO, R.drawable.ic_celu, "Reproducir desde el celu",
                this::abrirEnCelu), 8);
        nota(envio, "Junto al canal de cable");

        LinearLayout control = Ui.tarjeta(contenido);
        Ui.enFila(control, 0,
                Ui.boton(this, Ui.CLARO, R.drawable.ic_pausa, "Pausar / seguir", this::pausar),
                Ui.boton(this, Ui.CLARO, R.drawable.ic_tocar, "Tocar video", () -> {
                    if (CastService.enlaceEnCelu()) CastService.tocarEnlace();
                    else enviar("tocar", "", null);
                }));
        Ui.poner(control, Ui.boton(this, Ui.PARAR, R.drawable.ic_parar,
                "Detener video del enlace", this::detenerEnlace), 8);

        LinearLayout vista = Ui.tarjeta(contenido);
        Bloques.modoYTamano(vista, this::dibujar);
        Bloques.posicion(vista);

        LinearLayout corte = Ui.tarjeta(contenido);
        LinearLayout titulo = Ui.fila(this);
        titulo.setMinimumHeight(Ui.dp(this, 32));
        titulo.addView(Ui.icono(this, R.drawable.ic_recortar, Ui.VERDE),
                new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));
        TextView t = Ui.texto(this, "Recorte del video", 13, Ui.TINTA, true);
        t.setPadding(Ui.dp(this, 8), 0, 0, 0);
        titulo.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        titulo.addView(Ui.icono(this, R.drawable.ic_abrir, Ui.GRIS),
                new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        titulo.setOnClickListener(v -> {
            recorteAbierto = !recorteAbierto;
            dibujar();
        });
        corte.addView(titulo);
        if (recorteAbierto) {
            String[] bordes = {"Izquierda", "Arriba", "Derecha", "Abajo"};
            for (int i = 0; i < 4; i++) {
                String clave = "enlace_recorte" + i;
                Ui.deslizador(corte, bordes[i], 0, 40, Ajustes.de(this).getInt(clave, 0),
                        v -> Bloques.guardar(this, clave, v));
            }
        }
    }

    private void nota(LinearLayout caja, String texto) {
        TextView t = Ui.texto(this, texto, 11, Ui.GRIS, false);
        t.setGravity(Gravity.CENTER);
        Ui.poner(caja, t, 2);
    }

    private EditText campo(LinearLayout caja, String pista, String valor, int tipo,
                           Consumer<String> alEscribir) {
        EditText e = new EditText(this);
        e.setHint(pista);
        e.setInputType(tipo);
        e.setText(valor);
        e.setTextSize(14);
        e.setBackground(Ui.fondo(this, Ui.CREMA, 12));
        int m = Ui.dp(this, 12);
        e.setPadding(m, m, m, m);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                alEscribir.accept(s.toString().trim());
            }
        });
        return Ui.poner(caja, e, 6);
    }

    private String enlaceEscrito() {
        Matcher m = ENLACE.matcher(url);
        if (m.find() && m.group().length() <= 4000) return m.group();
        aviso("Pega o comparte un enlace que empiece con http");
        return null;
    }

    private boolean faltanDatos() {
        if (hayDatos()) return false;
        aviso("Primero pon la IP y el código del tele");
        ir("tele");
        return true;
    }

    private void enviar(String orden, String argumento, Runnable siSale) {
        Orden.enviar(this, orden, argumento, problema -> {
            if (problema != null) aviso(problema);
            else if (siSale != null) siSale.run();
        });
    }

    private void abrirEnTele() {
        String enlace = enlaceEscrito();
        if (enlace == null || faltanDatos()) return;
        stopService(new Intent(this, CastService.class));
        enviar("abrir", enlace, () -> {
            Ajustes.de(this).edit().putBoolean("enlace_en_tele", true)
                    .putString("enlace_url", enlace).apply();
            aviso("Enviado al tele");
            notificar();
            dibujar();
        });
    }

    /** El celu reproduce la página escondida y la manda como el espejo. */
    private void abrirEnCelu() {
        String enlace = enlaceEscrito();
        if (enlace == null || faltanDatos()) return;
        if (!Settings.canDrawOverlays(this)) {
            pedirPermisoFlotante();
            return;
        }
        stopService(new Intent(this, CastService.class));
        enlacePendiente = enlace;
        pedirPermisosDeCaptura();
    }

    private void pausar() {
        if (CastService.enlaceEnCelu()) CastService.pausarEnlace();
        else enviar("pausa", "", null);
    }

    private void detenerEnlace() {
        if (CastService.enlaceEnCelu()) stopService(new Intent(this, CastService.class));
        getSystemService(NotificationManager.class).cancel(2);
        Ajustes.de(this).edit().putBoolean("enlace_en_tele", false).apply();
        dibujar();
        if (hayDatos()) enviar("cerrar", "", () -> aviso("Video detenido en el tele"));
    }

    private void desconectar() {
        if (!CastService.activo()) {
            aviso("El celu no está conectado");
            return;
        }
        stopService(new Intent(this, CastService.class));
    }

    /** Acceso rápido a los controles mientras usas otras apps. */
    private void notificar() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "enlace", "Enlace en el tele", NotificationManager.IMPORTANCE_LOW));
        PendingIntent abrir = PendingIntent.getActivity(this, 1,
                new Intent(this, MainActivity.class).putExtra("ver", "enlace"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        nm.notify(2, new Notification.Builder(this, "enlace")
                .setSmallIcon(R.drawable.ic_tv)
                .setContentTitle("tvChome: reproduciendo en el tele")
                .setContentText("Toca para controlar")
                .setContentIntent(abrir)
                .build());
    }

    // ---------- Sonido ----------

    private void sonido() {
        encabezado("Cada audio por separado", "Sonido", R.drawable.ic_sonido, "Volver al inicio",
                () -> ir("inicio"));
        tarjetaSonido("Enlace en el tele", R.drawable.ic_enlace, Ajustes.volumenEnlace(this),
                Ajustes.muteEnlace(this),
                v -> Bloques.guardar(this, "volumen_enlace", v),
                m -> Bloques.guardar(this, "mute_enlace", m));
        tarjetaSonido("Espejo en el tele", R.drawable.ic_espejo, Ajustes.volumen(this),
                Ajustes.mute(this),
                v -> Bloques.guardar(this, "volumen", v),
                m -> Bloques.guardar(this, "mute", m));
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        int maximo = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        LinearLayout altavoz = tarjetaSonido("Altavoz del celu", R.drawable.ic_celu,
                audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / maximo,
                Ajustes.muteCelu(this),
                v -> audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                        Math.round(v * maximo / 100f), 0),
                m -> Bloques.guardar(this, "muteCelu", m));
        Ui.poner(altavoz, Ui.texto(this, "Silenciar se aplica mientras transmites.", 11,
                Ui.GRIS, false), 4);

        LinearLayout aviso = Ui.tarjeta(contenido);
        aviso.setBackground(Ui.fondo(this, Ui.SUAVE, 20));
        aviso.addView(Ui.texto(this,
                "El volumen del canal de cable se cambia con el control del tele.",
                13, Ui.OSCURO, false));
    }

    private LinearLayout tarjetaSonido(String nombre, int icono, int volumen, boolean mudo,
                                       java.util.function.IntConsumer alVolumen,
                                       Consumer<Boolean> alSilenciar) {
        LinearLayout t = Ui.tarjeta(contenido);
        LinearLayout f = Ui.fila(this);
        f.addView(Ui.icono(this, icono, Ui.VERDE),
                new LinearLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19)));
        TextView titulo = Ui.texto(this, nombre, 13, Ui.TINTA, true);
        titulo.setPadding(Ui.dp(this, 8), 0, 0, 0);
        f.addView(titulo, new LinearLayout.LayoutParams(0, -2, 1));
        f.addView(Ui.texto(this, "Silenciar", 12, Ui.GRIS, false));
        f.addView(Ui.interruptor(this, mudo, alSilenciar));
        t.addView(f);
        Ui.deslizador(t, "Volumen", 0, 100, volumen, alVolumen);
        return t;
    }

    // ---------- Tele y permisos ----------

    private void tele() {
        encabezado("Conexión", "Tele y permisos", R.drawable.ic_atras, "Volver",
                () -> ir("inicio"));
        LinearLayout datos = Ui.tarjeta(contenido);
        datos.addView(Ui.texto(this, "Dirección IP del tele", 12, Ui.GRIS, false));
        campo(datos, "Ej.: 192.168.0.25", Ajustes.de(this).getString("ip", ""),
                InputType.TYPE_CLASS_PHONE,
                v -> Ajustes.de(this).edit().putString("ip", v).apply());
        Ui.poner(datos, Ui.texto(this, "Código que muestra el tele", 12, Ui.GRIS, false), 10);
        campo(datos, "6 números", Ajustes.de(this).getString("pin", ""),
                InputType.TYPE_CLASS_NUMBER,
                v -> Ajustes.de(this).edit().putString("pin", v).apply());
        Ui.enFila(datos, 12,
                Ui.boton(this, Ui.CLARO, R.drawable.ic_buscar, "Buscar tele", this::buscar),
                Ui.boton(this, Ui.LLENO, R.drawable.ic_listo, "Guardar", () -> {
                    if (hayDatos()) {
                        aviso("Guardado");
                        ir("inicio");
                    } else {
                        aviso("Completa la IP y el código");
                    }
                }));

        LinearLayout permisos = Ui.tarjeta(contenido);
        permisos.addView(Ui.texto(this, "Permisos del celu", 13, Ui.TINTA, true));
        permiso(permisos, "Mostrar sobre otras apps", R.drawable.ic_flotante,
                Settings.canDrawOverlays(this), this::pedirPermisoFlotante);
        permiso(permisos, "Capturar el sonido", R.drawable.ic_mic,
                checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED,
                () -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                        PEDIR_SOLO_AUDIO));
        Ui.poner(permisos, Ui.texto(this, "La captura de pantalla Android la pide cada vez.",
                11, Ui.GRIS, false), 6);
    }

    private void permiso(LinearLayout caja, String nombre, int icono, boolean dado,
                         Runnable pedir) {
        LinearLayout f = Ui.fila(this);
        f.setMinimumHeight(Ui.dp(this, 46));
        f.addView(Ui.icono(this, icono, Ui.VERDE),
                new LinearLayout.LayoutParams(Ui.dp(this, 19), Ui.dp(this, 19)));
        TextView t = Ui.texto(this, nombre, 13, Ui.TINTA, false);
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        f.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        if (dado) {
            f.addView(Ui.icono(this, R.drawable.ic_ok, Ui.VERDE),
                    new LinearLayout.LayoutParams(Ui.dp(this, 21), Ui.dp(this, 21)));
        } else {
            f.addView(Ui.texto(this, "Activar", 13, Ui.ROJO, true));
            f.setOnClickListener(v -> pedir.run());
        }
        Ui.poner(caja, f, 2);
    }

    private void buscar() {
        dejarDeBuscar();
        aviso("Buscando... abre tvChome TV en el tele");
        busqueda = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo s) {
                nsd.resolveService(s, new NsdManager.ResolveListener() {
                    @Override public void onServiceResolved(NsdServiceInfo r) {
                        runOnUiThread(() -> {
                            Ajustes.de(MainActivity.this).edit()
                                    .putString("ip", r.getHost().getHostAddress()).apply();
                            aviso("Tele encontrado");
                            dejarDeBuscar();
                            dibujar();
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

    // ---------- Transmisión ----------

    private void botonCentral() {
        if (CastService.activo()) {
            stopService(new Intent(this, CastService.class));
            return;
        }
        if (faltanDatos()) return;
        Ajustes.de(this).edit().putBoolean("enlace_en_tele", false).apply();
        getSystemService(NotificationManager.class).cancel(2);
        enlacePendiente = null;
        pedirPermisosDeCaptura();
    }

    private void pedirPermisosDeCaptura() {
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
        else dibujar();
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
                .putExtra("ip", Ajustes.de(this).getString("ip", ""))
                .putExtra("pin", Ajustes.de(this).getString("pin", ""));
        if (enlacePendiente != null) {
            i.putExtra("enlace", enlacePendiente);
            Ajustes.de(this).edit().putBoolean("enlace_en_tele", false)
                    .putString("enlace_url", enlacePendiente).apply();
        }
        startForegroundService(i);
    }

    private void aviso(String texto) {
        Toast.makeText(this, texto, Toast.LENGTH_SHORT).show();
    }
}
