package com.tvchome.celu;

import android.app.Presentation;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.SystemClock;
import android.view.Display;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Página que se reproduce en una pantalla virtual, invisible en el celu. */
final class PaginaEnlace {
    private static final Pattern YOUTUBE = Pattern.compile(
            "(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:\\S*&)?v=|live/|shorts/|embed/))"
                    + "([A-Za-z0-9_-]{11})");
    private static final String BASE = "https://com.tvchome.celu";

    private WebView web;
    private Presentation presentacion;
    private WindowManager ventanas; // solo si hubo que usar el otro método
    private boolean youtube;

    PaginaEnlace(Context c, Display pantalla, String enlace) {
        try {
            presentacion = new Presentation(c, pantalla);
            web = crear(presentacion.getContext(), enlace);
            presentacion.setContentView(web);
            presentacion.show();
        } catch (RuntimeException e) {
            // Algunos celus no permiten lo anterior desde un servicio.
            if (web != null) web.destroy();
            presentacion = null;
            if (Build.VERSION.SDK_INT < 30) throw e;
            Context ventana = c.createDisplayContext(pantalla).createWindowContext(
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
            web = crear(ventana, enlace);
            ventanas = ventana.getSystemService(WindowManager.class);
            ventanas.addView(web, new WindowManager.LayoutParams(-1, -1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.OPAQUE));
        }
    }

    private WebView crear(Context c, String enlace) {
        WebView w = new WebView(c);
        w.setBackgroundColor(0xFF000000);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.setWebChromeClient(new WebChromeClient());
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String e = r.getUrl().getScheme();
                return !"http".equals(e) && !"https".equals(e);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                for (int espera : new int[]{1500, 4000, 9000}) {
                    v.postDelayed(() -> {
                        if (v == web) agrandarVideo();
                    }, espera);
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                if (v == web) cerrar();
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
                    + "'},events:{onReady:function(e){e.target.playVideo();}}});}"
                    + "</script></body></html>";
            w.loadDataWithBaseURL(BASE + "/", html, "text/html", "utf-8", null);
        } else {
            w.loadUrl(enlace);
        }
        return w;
    }

    private void agrandarVideo() {
        if (youtube) return;
        web.evaluateJavascript("(function(){var mejor=null,area=10000;"
                + "document.querySelectorAll('video,iframe').forEach(function(e){"
                + "var r=e.getBoundingClientRect(),a=r.width*r.height*(e.tagName=='VIDEO'?4:1);"
                + "if(a>area){area=a;mejor=e;}});if(!mejor)return;"
                + "mejor.style.cssText='position:fixed!important;left:0!important;top:0!important;"
                + "width:100vw!important;height:100vh!important;max-width:none!important;"
                + "max-height:none!important;z-index:2147483647!important;background:#000;"
                + "object-fit:contain';if(mejor.play){mejor.play();}})()", null);
    }

    void pausar() {
        if (web == null) return;
        web.evaluateJavascript(youtube
                ? "if(window.p&&p.getPlayerState){p.getPlayerState()==1?"
                        + "p.pauseVideo():p.playVideo();}"
                : "document.querySelectorAll('video').forEach(function(v){"
                        + "v.paused?v.play():v.pause();})", null);
    }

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

    void cerrar() {
        if (ventanas != null && web != null) ventanas.removeViewImmediate(web);
        ventanas = null;
        if (presentacion != null) presentacion.dismiss();
        presentacion = null;
        if (web != null) web.destroy();
        web = null;
    }
}
