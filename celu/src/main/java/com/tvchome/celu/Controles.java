package com.tvchome.celu;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.IntConsumer;

/** Controles compartidos por el panel completo y el flotante. */
final class Controles {
    static LinearLayout crear(Context c) {
        LinearLayout caja = new LinearLayout(c);
        caja.setOrientation(LinearLayout.VERTICAL);

        TextView enTele = new TextView(c);
        enTele.setText("En el tele");
        caja.addView(enTele);

        RadioGroup modo = new RadioGroup(c);
        RadioButton enVentana = new RadioButton(c);
        enVentana.setText("Ventana flotante");
        enVentana.setId(2000);
        modo.addView(enVentana);
        RadioButton enCompleta = new RadioButton(c);
        enCompleta.setText("Pantalla completa");
        enCompleta.setId(2001);
        modo.addView(enCompleta);
        modo.check(Ajustes.flotanteEnTele(c) ? 2000 : 2001);
        caja.addView(modo);

        modo.setOnCheckedChangeListener((g, id) -> {
            Ajustes.de(c).edit().putBoolean("flotante", id == 2000).apply();
            CastService.aplicarAjustes();
        });

        Button recortar = new Button(c);
        recortar.setText("Recortar mirando la pantalla");
        recortar.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(c)) {
                pedirPermisoFlotante(c);
            } else if (!CastService.activo()) {
                Toast.makeText(c, "Primero inicia la transmisión", Toast.LENGTH_SHORT).show();
            } else {
                // Desde la app: se minimiza para ver lo que se quiere recortar.
                if (c instanceof Activity) ((Activity) c).moveTaskToBack(true);
                CastService.recortar();
            }
        });
        caja.addView(recortar);

        Button sinRecorte = new Button(c);
        sinRecorte.setText("Quitar recorte");
        sinRecorte.setOnClickListener(v -> {
            Ajustes.guardarRecorte(c, new int[4]);
            CastService.aplicarAjustes();
        });
        caja.addView(sinRecorte);

        String[] posiciones = {"arriba izquierda", "arriba derecha",
                "abajo izquierda", "abajo derecha", "centro"};
        Button posicion = new Button(c);
        posicion.setText("Posición: " + posiciones[Ajustes.posicion(c)]);
        posicion.setOnClickListener(v -> {
            int nueva = (Ajustes.posicion(c) + 1) % posiciones.length;
            posicion.setText("Posición: " + posiciones[nueva]);
            guardar(c, "posicion", nueva);
        });
        caja.addView(posicion);

        deslizador(c, caja, "Tamaño de la ventana flotante", 20, 100, Ajustes.ventana(c),
                v -> guardar(c, "ventana", v));
        deslizador(c, caja, "Tamaño en pantalla completa", 30, 150, Ajustes.completa(c),
                v -> guardar(c, "completa", v));
        deslizador(c, caja, "Volumen del celu en el tele", 0, 100, Ajustes.volumen(c),
                v -> guardar(c, "volumen", v));

        CheckBox mute = new CheckBox(c);
        mute.setText("Silenciar en el tele el sonido del celu");
        mute.setChecked(Ajustes.mute(c));
        mute.setOnCheckedChangeListener((b, marcado) -> {
            Ajustes.de(c).edit().putBoolean("mute", marcado).apply();
            CastService.aplicarAjustes();
        });
        caja.addView(mute);

        CheckBox altavoz = new CheckBox(c);
        altavoz.setText("Silenciar el altavoz del celu");
        altavoz.setChecked(Ajustes.muteCelu(c));
        altavoz.setOnCheckedChangeListener((b, marcado) -> {
            Ajustes.de(c).edit().putBoolean("muteCelu", marcado).apply();
            CastService.aplicarAjustes();
        });
        caja.addView(altavoz);

        TextView titulo = new TextView(c);
        titulo.setText("Orientación");
        caja.addView(titulo);

        RadioGroup grupo = new RadioGroup(c);
        grupo.setOrientation(LinearLayout.VERTICAL);
        String[] nombres = {"Automática", "Horizontal", "Vertical"};
        for (int i = 0; i < nombres.length; i++) {
            RadioButton r = new RadioButton(c);
            r.setText(nombres[i]);
            r.setId(1000 + i);
            grupo.addView(r);
        }
        grupo.check(1000 + Ajustes.orientacion(c));
        grupo.setOnCheckedChangeListener((g, id) -> {
            int valor = id - 1000;
            if (valor != Ajustes.AUTO && !Settings.canDrawOverlays(c)) {
                pedirPermisoFlotante(c);
                g.check(1000 + Ajustes.AUTO);
                return;
            }
            guardar(c, "orientacion", valor);
        });
        caja.addView(grupo);
        return caja;
    }

    static void pedirPermisoFlotante(Context c) {
        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + c.getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    static void guardar(Context c, String clave, int valor) {
        Ajustes.de(c).edit().putInt(clave, valor).apply();
        CastService.aplicarAjustes();
    }

    static void deslizador(Context c, LinearLayout caja, String nombre,
                                   int min, int max, int actual, IntConsumer alCambiar) {
        TextView texto = new TextView(c);
        texto.setText(nombre + ": " + actual + "%");
        SeekBar barra = new SeekBar(c);
        barra.setMin(min);
        barra.setMax(max);
        barra.setProgress(actual);
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean delUsuario) {
                texto.setText(nombre + ": " + v + "%");
                if (delUsuario) alCambiar.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        caja.addView(texto);
        caja.addView(barra);
    }
}
