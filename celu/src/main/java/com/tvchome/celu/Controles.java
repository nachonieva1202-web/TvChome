package com.tvchome.celu;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Controles compartidos por el panel completo y el flotante. */
final class Controles {
    static LinearLayout crear(Context c) {
        LinearLayout caja = new LinearLayout(c);
        caja.setOrientation(LinearLayout.VERTICAL);

        deslizador(c, caja, "Tamaño en el tele", 30, 150, Ajustes.tamano(c),
                v -> guardar(c, "tamano", v));
        deslizador(c, caja, "Volumen en el tele", 0, 100, Ajustes.volumen(c),
                v -> guardar(c, "volumen", v));

        CheckBox mute = new CheckBox(c);
        mute.setText("Silenciar el tele");
        mute.setChecked(Ajustes.mute(c));
        mute.setOnCheckedChangeListener((b, marcado) -> {
            Ajustes.de(c).edit().putBoolean("mute", marcado).apply();
            CastService.aplicarAjustes();
        });
        caja.addView(mute);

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

    private static void guardar(Context c, String clave, int valor) {
        Ajustes.de(c).edit().putInt(clave, valor).apply();
        CastService.aplicarAjustes();
    }

    private static void deslizador(Context c, LinearLayout caja, String nombre,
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
