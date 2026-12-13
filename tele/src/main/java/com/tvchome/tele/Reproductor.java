package com.tvchome.tele;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reproduce un enlace en una ventana sobre las demás apps. Solo hilo principal. */
final class Reproductor {
    private static final Pattern YOUTUBE = Pattern.compile(
            "(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:\\S*&)?v=|live/|shorts/|embed/))"
                    + "([A-Za-z0-9_-]{11})");
    private static final String BASE = "https://com.tvchome.tele";

    private final Context c;
    private final WindowManager wm;
    private FrameLayout raiz, marco;
    private View contenido;
    private WebView web;
    private MediaPlayer video;
    private boolean youtube;
    private float aspecto = 16f / 9;
    private Vista vista;

    Reproductor(Context c) {
        this.c = c;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    void abrir(String enlace, Vista v) {
        cerrar();
        vista = v;
        aspecto = 16f / 9;
        Uri uri = Uri.parse(enlace);
        String esquema = uri.getScheme();
        if (!"http".equals(esquema) && !"https".equals(esquema)) return;
        String ruta = uri.getPath() == null ? "" : uri.getPath().toLowerCase();
        boolean directo = ruta.contains(".m3u8") || ruta.endsWith(".mp4")
                || ruta.endsWith(".webm") || ruta.endsWith(".mkv") || ruta.endsWith(".ts");
        try {
            contenido = directo ? crearVideo(uri) : crearWeb(enlace);
            raiz = new FrameLayout(c);
            marco = new FrameLayout(c);
            marco.addView(contenido, new FrameLayout.LayoutParams(-1, -1));
            raiz.addView(marco, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            int tipo = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(640, 360, tipo,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.END;
            wm.addView(raiz, p);
            acomodar();
        } catch (RuntimeException e) {
            avisar("El tele no pudo abrir este enlace");
            cerrar();
        }
    }

    private View crearWeb(String enlace) {
        web = new WebView(c);
        web.setBackgroundColor(0xFF000000);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
                // No se abren otras apps desde la página.
                String e = r.getUrl().getScheme();
                return !"http".equals(e) && !"https".equals(e);
            }

            @Override
            public void onPageFinished(WebView w, String url) {
                // El reproductor de la página puede tardar en aparecer.
                for (int espera : new int[]{1500, 4000, 9000}) {
                    w.postDelayed(() -> {
                        if (w == web) prepararPagina();
                    }, espera);
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView w, RenderProcessGoneDetail d) {
                if (w == web) cerrar();
                return true;
            }
        });

        Matcher m = YOUTUBE.matcher(enlace);
        youtube = m.find();
        if (youtube) {
            String html = "<!doctype html><html><head><style>html,body{margin:0;background:#000;"
                    + "overflow:hidden}iframe{width:100vw;height:100vh;border:0}</style></head>"
                    + "<body><div id='v'></div>"
                    + "<script src='https://www.youtube.com/iframe_api'></script><script>"
                    + "var p;function onYouTubeIframeAPIReady(){p=new YT.Player('v',{videoId:'"
                    + m.group(1) + "',playerVars:{autoplay:1,playsinline:1,origin:'" + BASE
                    + "'},events:{onReady:function(e){"
                    + (vista.mute ? "e.target.mute();" : "")
                    + "e.target.setVolume(" + vista.volumen + ");e.target.playVideo();}}});}"
                    + "</script></body></html>";
            web.loadDataWithBaseURL(BASE + "/", html, "text/html", "utf-8", null);
        } else {
            web.loadUrl(enlace);
        }
        return web;
    }

    /** En una página común, agranda el video más grande y lo pone en marcha. */
    private void prepararPagina() {
        if (youtube) return;
        web.evaluateJavascript("(function(){var mejor=null,area=10000;"
                + "document.querySelectorAll('video,iframe').forEach(function(e){"
                + "var r=e.getBoundingClientRect(),a=r.width*r.height*(e.tagName=='VIDEO'?4:1);"
                + "if(a>area){area=a;mejor=e;}});if(!mejor)return;"
                + "mejor.style.cssText='position:fixed!important;left:0!important;top:0!important;"
                + "width:100vw!important;height:100vh!important;max-width:none!important;"
                + "max-height:none!important;z-index:2147483647!important;background:#000;"
                + "object-fit:contain';if(mejor.play){mejor.play();}})()", null);
        volumenEnPagina();
    }

    private View crearVideo(Uri uri) {
        youtube = false;
        TextureView t = new TextureView(c);
        t.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                MediaPlayer nuevo = new MediaPlayer();
                video = nuevo;
                nuevo.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA).build());
                nuevo.setSurface(new Surface(st));
                nuevo.setOnPreparedListener(mp -> {
                    volumenEnVideo();
                    mp.start();
                });
                nuevo.setOnVideoSizeChangedListener((mp, ancho, alto) -> {
                    if (ancho > 0 && alto > 0 && mp == video) {
                        aspecto = (float) ancho / alto;
                        acomodar();
                    }
                });
                nuevo.setOnErrorListener((mp, a, b) -> {
                    avisar("No se pudo reproducir este video");
                    return true;
                });
                try {
                    nuevo.setDataSource(c, uri);
                    nuevo.prepareAsync();
                } catch (IOException | RuntimeException e) {
                    avisar("No se pudo reproducir este video");
                }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
        return t;
    }

    void ajustar(Vista v) {
        vista = v;
        if (raiz == null) return;
        acomodar();
        if (web != null) volumenEnPagina();
        else volumenEnVideo();
    }

    private void volumenEnPagina() {
        if (youtube) {
            web.evaluateJavascript("if(window.p&&p.setVolume){p.setVolume(" + vista.volumen
                    + ");" + (vista.mute ? "p.mute();" : "p.unMute();") + "}", null);
        } else {
            web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){"
                    + "v.volume=" + vista.volumen / 100f + ";v.muted=" + vista.mute + ";})", null);
        }
    }

    private void volumenEnVideo() {
        if (video == null) return;
        float v = vista.mute ? 0f : vista.volumen / 100f;
        video.setVolume(v, v);
    }

    void pausar() {
        if (web != null) {
            web.evaluateJavascript(youtube
                    ? "if(window.p&&p.getPlayerState){p.getPlayerState()==1?"
                            + "p.pauseVideo():p.playVideo();}"
                    : "document.querySelectorAll('video').forEach(function(v){"
                            + "v.paused?v.play():v.pause();})", null);
        } else if (video != null) {
            try {
                if (video.isPlaying()) video.pause();
                else video.start();
            } catch (IllegalStateException ignorado) {
                // Todavía no estaba listo.
            }
        }
    }

    /** Para las páginas que piden pulsar "reproducir". */
    void tocar() {
        if (web == null) return;
        float x = web.getWidth() / 2f, y = web.getHeight() / 2f;
        long ahora = SystemClock.uptimeMillis();
        for (int accion : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent e = MotionEvent.obtain(ahora,
                    accion == MotionEvent.ACTION_UP ? ahora + 60 : ahora, accion, x, y, 0);
            e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            web.dispatchTouchEvent(e);
            e.recycle();
        }
    }

    private void acomodar() {
        if (raiz == null) return;
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        int[] r = vista.recorte;
        float fx = (100 - r[0] - r[2]) / 100f, fy = (100 - r[1] - r[3]) / 100f;
        int porcentaje = vista.flotante ? vista.ventana : vista.completa;
        float escala = Math.min(m.widthPixels / (aspecto * fx), m.heightPixels / fy)
                * porcentaje / 100f;
        int ancho = Math.round(aspecto * escala), alto = Math.round(escala);
        int x = ancho * r[0] / 100, y = alto * r[1] / 100;
        int verAncho = ancho - x - ancho * r[2] / 100;
        int verAlto = alto - y - alto * r[3] / 100;
        marco.setLayoutParams(new FrameLayout.LayoutParams(verAncho, verAlto, Gravity.CENTER));
        FrameLayout.LayoutParams dentro =
                new FrameLayout.LayoutParams(ancho, alto, Gravity.TOP | Gravity.LEFT);
        dentro.leftMargin = -x;
        dentro.topMargin = -y;
        contenido.setLayoutParams(dentro);

        WindowManager.LayoutParams p = (WindowManager.LayoutParams) raiz.getLayoutParams();
        if (vista.flotante) {
            int[] lugares = {Gravity.TOP | Gravity.START, Gravity.TOP | Gravity.END,
                    Gravity.BOTTOM | Gravity.START, Gravity.BOTTOM | Gravity.END,
                    Gravity.CENTER};
            p.width = verAncho;
            p.height = verAlto;
            p.gravity = lugares[vista.posicion];
            p.x = p.y = vista.posicion == 4 ? 0 : 32;
            raiz.setBackgroundColor(0x00000000);
        } else {
            p.width = m.widthPixels;
            p.height = m.heightPixels;
            p.gravity = Gravity.TOP | Gravity.START;
            p.x = p.y = 0;
            raiz.setBackgroundColor(0xFF000000);
        }
        wm.updateViewLayout(raiz, p);
    }

    private void avisar(String texto) {
        Toast.makeText(c, texto, Toast.LENGTH_LONG).show();
    }

    void cerrar() {
        if (video != null) {
            video.release();
            video = null;
        }
        if (raiz != null && raiz.isAttachedToWindow()) wm.removeViewImmediate(raiz);
        if (web != null) {
            if (marco != null) marco.removeView(web);
            web.destroy();
            web = null;
        }
        raiz = marco = null;
        contenido = null;
        youtube = false;
    }
}
