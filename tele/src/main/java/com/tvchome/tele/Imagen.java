package com.tvchome.tele;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;

/** El recuadro donde se dibuja la pantalla del celu. */
final class Imagen {
    final FrameLayout raiz;
    private final FrameLayout marco;
    private final TextureView video;
    volatile Surface superficie;

    Imagen(Context c) {
        raiz = new FrameLayout(c);
        marco = new FrameLayout(c);
        video = new TextureView(c);
        video.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) {
                superficie = new Surface(t);
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
                superficie = null;
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture t) {}
        });
        marco.addView(video, new FrameLayout.LayoutParams(-1, -1));
        raiz.addView(marco, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    }

    /**
     * Dibuja el video a ancho x alto y deja ver solo lo que queda tras el recorte.
     * Devuelve el ancho y alto visibles.
     */
    int[] medir(int ancho, int alto, int[] recorte) {
        int x = ancho * recorte[0] / 100, y = alto * recorte[1] / 100;
        int visibleAncho = ancho - x - ancho * recorte[2] / 100;
        int visibleAlto = alto - y - alto * recorte[3] / 100;
        marco.setLayoutParams(new FrameLayout.LayoutParams(
                visibleAncho, visibleAlto, Gravity.CENTER));
        FrameLayout.LayoutParams p =
                new FrameLayout.LayoutParams(ancho, alto, Gravity.TOP | Gravity.LEFT);
        p.leftMargin = -x;
        p.topMargin = -y;
        video.setLayoutParams(p);
        return new int[]{visibleAncho, visibleAlto};
    }
}
