package com.wntgamecheet.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;

public class OverlayService extends Service {
    public static boolean running = false;
    private static final String CH = "wnt_overlay";

    private WindowManager wm;
    private TextView fab;
    private GradientDrawable fabBg;
    private WebView panel;
    private WindowManager.LayoutParams fabLp, panelLp;
    private MediaProjection mp;
    private VirtualDisplay vd;
    private ImageReader ir;
    private int sw, sh, dpi;
    private Bitmap cache;
    private SharedPreferences sp;
    private boolean stopping = false;
    private ReflexBot bot;
    private Thread reflexThread;
    private volatile boolean reflexOn = false;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent i) { return null; }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @SuppressWarnings("deprecation")
    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        if (in == null || running) return START_NOT_STICKY;
        try {
            sp = getSharedPreferences("wnt", Context.MODE_PRIVATE);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CH, "WNT ai STUDIO", NotificationManager.IMPORTANCE_LOW));
            }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
            b.setContentTitle("WNT ai STUDIO").setContentText("AI overlay is running").setSmallIcon(android.R.drawable.ic_media_play);
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(1, b.build());
            }

            int code = in.getIntExtra("code", 0);
            Intent data = in.getParcelableExtra("data");
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            mp = mpm.getMediaProjection(code, data);
            mp.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() { if (!stopping) stopSelf(); }
            }, ui);

            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (Build.VERSION.SDK_INT >= 30) {
                Rect r = wm.getMaximumWindowMetrics().getBounds();
                sw = r.width();
                sh = r.height();
            } else {
                DisplayMetrics dm = new DisplayMetrics();
                wm.getDefaultDisplay().getRealMetrics(dm);
                sw = dm.widthPixels;
                sh = dm.heightPixels;
            }
            dpi = getResources().getDisplayMetrics().densityDpi;

            ir = ImageReader.newInstance(sw / 2, sh / 2, PixelFormat.RGBA_8888, 2);
            vd = mp.createVirtualDisplay("wnt", sw / 2, sh / 2, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir.getSurface(), null, null);

            buildOverlay();
            running = true;
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @android.annotation.SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility", "AddJavascriptInterface"})
    private void buildOverlay() {
        // panel (WebView): 1x1 and untouchable while closed
        panel = new WebView(new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault));
        WebSettings s = panel.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        panel.setBackgroundColor(Color.parseColor("#000000"));
        panel.addJavascriptInterface(new Bridge(), "Native");
        panel.loadUrl("file:///android_asset/public/panel.html");
        panelLp = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        panelLp.gravity = Gravity.BOTTOM | Gravity.START;
        wm.addView(panel, panelLp);

        // floating button
        fab = new TextView(new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault));
        fab.setText("W");
        fab.setTextSize(24);
        fab.setTextColor(Color.WHITE);
        fab.setGravity(Gravity.CENTER);
        fabBg = new GradientDrawable();
        fabBg.setShape(GradientDrawable.OVAL);
        fabBg.setColor(Color.parseColor("#000000"));
        fabBg.setStroke(dp(3), Color.WHITE);
        fab.setBackground(fabBg);
        fabLp = new WindowManager.LayoutParams(dp(56), dp(56), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        fabLp.gravity = Gravity.TOP | Gravity.START;
        fabLp.x = sw - dp(72);
        fabLp.y = sh / 3;
        fab.setOnTouchListener(new android.view.View.OnTouchListener() {
            float dx, dy;
            int sx, sy;
            boolean moved;
            @Override
            public boolean onTouch(android.view.View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX(); dy = e.getRawY(); sx = fabLp.x; sy = fabLp.y; moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float mx = e.getRawX() - dx, my = e.getRawY() - dy;
                        if (Math.abs(mx) > dp(8) || Math.abs(my) > dp(8)) moved = true;
                        if (moved) {
                            fabLp.x = (int) (sx + mx);
                            fabLp.y = (int) (sy + my);
                            wm.updateViewLayout(fab, fabLp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) js("window.__fab&&window.__fab()");
                        return true;
                }
                return false;
            }
        });
        wm.addView(fab, fabLp);
    }

    private void js(final String code) {
        ui.post(() -> { if (panel != null) panel.evaluateJavascript(code, null); });
    }

    private void applyPanel(boolean open) {
        if (panel == null) return;
        if (open) {
            panelLp.width = WindowManager.LayoutParams.MATCH_PARENT;
            panelLp.height = (int) (sh * 0.58f);
            panelLp.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
            panelLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        } else {
            panelLp.width = 1;
            panelLp.height = 1;
            panelLp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        wm.updateViewLayout(panel, panelLp);
        fab.setText(open ? "\u2715" : "W");
        // keep the button above the panel
        wm.removeView(fab);
        wm.addView(fab, fabLp);
    }

    private void setHidden(final boolean h) {
        ui.post(() -> {
            float a = h ? 0f : 1f;
            if (fab != null) fab.setAlpha(a);
            if (panel != null) panel.setAlpha(a);
        });
    }

    private synchronized String captureB64() {
        try {
            Image img = null;
            long end = SystemClock.uptimeMillis() + 2500;
            while (SystemClock.uptimeMillis() < end) {
                img = ir.acquireLatestImage();
                // while the fast bot reads frames the cache is old, so wait briefly for a new one
                if (img != null || (cache != null && (!reflexOn || SystemClock.uptimeMillis() > end - 2200))) break;
                Thread.sleep(60);
            }
            if (img != null) {
                Image.Plane p = img.getPlanes()[0];
                ByteBuffer buf = p.getBuffer();
                int ps = p.getPixelStride(), rs = p.getRowStride();
                int w = img.getWidth(), h = img.getHeight();
                Bitmap full = Bitmap.createBitmap(w + (rs - ps * w) / ps, h, Bitmap.Config.ARGB_8888);
                full.copyPixelsFromBuffer(buf);
                cache = Bitmap.createBitmap(full, 0, 0, w, h);
                full.recycle();
                img.close();
            }
            if (cache == null) return "";
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            cache.compress(Bitmap.CompressFormat.JPEG, 55, bo);
            return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private void startReflex(int lead) {
        stopReflex();
        reflexOn = true;
        bot = new ReflexBot(
                (fx, fy, ms, delay) -> ui.postDelayed(() -> {
                    GameAccessibilityService s = GameAccessibilityService.instance;
                    if (s != null) s.tap(fx * sw, fy * sh, ms);
                }, delay),
                msg -> js("window.__reflexLog&&window.__reflexLog(" + JSONObject.quote(msg) + ")"),
                SystemClock.uptimeMillis());
        final ReflexBot rb = bot;
        rb.autoRestart = !"0".equals(sp.getString("raw_autorestart", "1"));
        rb.autoLead = lead <= 0;
        if (lead > 0) rb.leadMs = lead;
        rb.importStats(sp.getString("reflex_stats", ""));
        rb.onStats = () -> sp.edit().putString("reflex_stats", rb.exportStats()).apply();
        reflexThread = new Thread(() -> {
            while (reflexOn) {
                boolean got = false;
                synchronized (OverlayService.this) {
                    Image img = null;
                    try { img = ir.acquireLatestImage(); } catch (Exception ignored) { }
                    if (img != null) {
                        try {
                            Image.Plane p = img.getPlanes()[0];
                            ByteBuffer b = p.getBuffer();
                            byte[] data = new byte[b.remaining()];
                            b.get(data);
                            int w = img.getWidth(), h = img.getHeight(), rs = p.getRowStride(), ps = p.getPixelStride();
                            img.close();
                            img = null;
                            bot.process(data, w, h, rs, ps, SystemClock.uptimeMillis());
                            got = true;
                        } catch (Exception e) {
                            try { if (img != null) img.close(); } catch (Exception ignored) { }
                        }
                    }
                }
                if (!got) {
                    bot.idle(SystemClock.uptimeMillis());
                    try { Thread.sleep(20); } catch (InterruptedException ie) { break; }
                }
            }
        });
        reflexThread.start();
    }

    private void stopReflex() {
        reflexOn = false;
        if (reflexThread != null) {
            try { reflexThread.join(400); } catch (Exception ignored) { }
            reflexThread = null;
        }
    }

    private class Bridge {
        @JavascriptInterface
        public void autoRestart(boolean on) {
            sp.edit().putString("raw_autorestart", on ? "1" : "0").apply();
            if (bot != null) bot.autoRestart = on;
        }

        @JavascriptInterface
        public void reflex(boolean on, int lead) {
            if (on) startReflex(lead); else stopReflex();
        }

        @JavascriptInterface
        public String getPref(String k) { return sp.getString(k, ""); }

        @JavascriptInterface
        public void setPref(String k, String v) { sp.edit().putString(k, v).apply(); }

        @JavascriptInterface
        public void shot(final int id) {
            new Thread(() -> {
                setHidden(true);
                try { Thread.sleep(260); } catch (InterruptedException ignored) { }
                String b = captureB64();
                setHidden(false);
                js("window.__shotDone(" + id + "," + JSONObject.quote(b) + ")");
            }).start();
        }

        @JavascriptInterface
        public boolean tap(double x, double y, int ms) {
            GameAccessibilityService s = GameAccessibilityService.instance;
            if (s == null) return false;
            s.tap((float) (x * sw), (float) (y * sh), ms);
            return true;
        }

        @JavascriptInterface
        public boolean swipe(double x1, double y1, double x2, double y2, int ms) {
            GameAccessibilityService s = GameAccessibilityService.instance;
            if (s == null) return false;
            s.swipe((float) (x1 * sw), (float) (y1 * sh), (float) (x2 * sw), (float) (y2 * sh), ms);
            return true;
        }

        @JavascriptInterface
        public void back() {
            GameAccessibilityService s = GameAccessibilityService.instance;
            if (s != null) s.back();
        }

        @JavascriptInterface
        public void panel(final boolean open) { ui.post(() -> applyPanel(open)); }

        @JavascriptInterface
        public void badge(final boolean on) {
            ui.post(() -> { if (fabBg != null) { fabBg.setColor(on ? Color.WHITE : Color.BLACK); fabBg.setStroke(dp(3), on ? Color.BLACK : Color.WHITE); fab.setTextColor(on ? Color.BLACK : Color.WHITE); } });
        }

        @JavascriptInterface
        public void home() {
            GameAccessibilityService s = GameAccessibilityService.instance;
            if (s != null) s.home();
        }

        @JavascriptInterface
        public void type(String text) {
            GameAccessibilityService s = GameAccessibilityService.instance;
            if (s != null) s.type(text);
        }

        @JavascriptInterface
        public boolean openApp(String name) {
            android.content.pm.PackageManager pm = getPackageManager();
            android.content.Intent q = new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
            String want = name.trim().toLowerCase(), pkg = null;
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(q, 0)) {
                String label = r.loadLabel(pm).toString().toLowerCase();
                if (label.equals(want)) { pkg = r.activityInfo.packageName; break; }
                if (pkg == null && !want.isEmpty() && label.contains(want)) pkg = r.activityInfo.packageName;
            }
            android.content.Intent i = pkg == null ? null : pm.getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }

        @JavascriptInterface
        public void copy(final String text) {
            ui.post(() -> ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                    .setPrimaryClip(android.content.ClipData.newPlainText("WNT log", text)));
        }

        @JavascriptInterface
        public void quit() { ui.post(() -> stopSelf()); }

        @JavascriptInterface
        public void api(final int id, final String key, final String body) {
            new Thread(() -> {
                int status = 0;
                String text;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://openrouter.ai/api/v1/chat/completions").openConnection();
                    c.setRequestMethod("POST");
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(90000);
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setRequestProperty("Authorization", "Bearer " + key);
                    c.setRequestProperty("HTTP-Referer", "https://wntgamecheet.app");
                    c.setRequestProperty("X-Title", "WNT ai STUDIO");
                    OutputStream o = c.getOutputStream();
                    o.write(body.getBytes("UTF-8"));
                    o.close();
                    status = c.getResponseCode();
                    InputStream is = status >= 400 ? c.getErrorStream() : c.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while (is != null && (n = is.read(buf)) > 0) bo.write(buf, 0, n);
                    text = bo.toString("UTF-8");
                } catch (Exception e) {
                    text = "{\"error\":{\"message\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}}";
                }
                js("window.__apiDone(" + id + "," + status + "," + JSONObject.quote(text) + ")");
            }).start();
        }
    }

    @Override
    public void onDestroy() {
        stopping = true;
        running = false;
        stopReflex();
        try { if (fab != null) wm.removeView(fab); } catch (Exception ignored) { }
        try { if (panel != null) { wm.removeView(panel); panel.destroy(); } } catch (Exception ignored) { }
        try { if (vd != null) vd.release(); } catch (Exception ignored) { }
        try { if (ir != null) ir.close(); } catch (Exception ignored) { }
        try { if (mp != null) mp.stop(); } catch (Exception ignored) { }
        super.onDestroy();
    }
}
