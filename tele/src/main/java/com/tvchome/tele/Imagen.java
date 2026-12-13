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
    private final TextureView video;
    volatile Surface superficie;

    Imagen(Context c) {
        raiz = new FrameLayout(c);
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
        raiz.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    }

    void medir(int ancho, int alto) {
        video.setLayoutParams(new FrameLayout.LayoutParams(ancho, alto, Gravity.CENTER));
    }
}
