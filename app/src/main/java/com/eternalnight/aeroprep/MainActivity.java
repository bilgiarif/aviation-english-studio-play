package com.eternalnight.aeroprep;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import org.json.JSONObject;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int FILE_REQ = 1001;
    private static final int NOTIF_PERM_REQ = 1002;
    private static final long MIN_SPLASH_MS = 1150L;
    private static final String VIRTUAL_HOST = "appassets.aviationstudio.local";
    private static final String START_URL = "https://" + VIRTUAL_HOST + "/index.html";

    private FrameLayout rootLayout;
    private FrameLayout webContainer;
    private FrameLayout splashOverlay;
    private ObjectAnimator ringPulseX;
    private ObjectAnimator ringPulseY;
    private ObjectAnimator ringPulseA;
    private WebView web;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsInitStarted = false;
    private String pendingSpeakText = null;
    private long launchStartedAt = 0L;
    private boolean revealScheduled = false;
    private boolean webShown = false;
    private ValueCallback<Uri[]> fileCallback;
    private OnBackInvokedCallback backCallback;
    private int pendingRemHour = 21;
    private int pendingRemMin = 0;

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private File getNativeProgressFile() {
        return new File(getFilesDir(), "ilerleme_native.json");
    }

    private void applySystemBarAppearance(int col, boolean isLight) {
        if (rootLayout != null) rootLayout.setBackgroundColor(col);
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(col);
            getWindow().setNavigationBarColor(col);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(isLight ? mask : 0, mask);
            }
        }
    }

    private FrameLayout buildSplashOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#0D1F37"), Color.parseColor("#081426"), Color.parseColor("#06101E")}
        );
        overlay.setBackground(bg);
        overlay.setClickable(true);
        overlay.setFocusable(true);

        LinearLayout centerBox = new LinearLayout(this);
        centerBox.setOrientation(LinearLayout.VERTICAL);
        centerBox.setGravity(Gravity.CENTER_HORIZONTAL);
        centerBox.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        FrameLayout badgeHost = new FrameLayout(this);
        int hostSize = dp(156);
        LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(hostSize, hostSize);
        hostLp.bottomMargin = dp(20);
        badgeHost.setLayoutParams(hostLp);

        View outerRing = new View(this);
        GradientDrawable ringDr = new GradientDrawable();
        ringDr.setShape(GradientDrawable.OVAL);
        ringDr.setColor(Color.parseColor("#16FFB000"));
        ringDr.setStroke(dp(1.5f), Color.parseColor("#66FFB000"));
        outerRing.setBackground(ringDr);
        int ringSize = dp(144);
        outerRing.setLayoutParams(new FrameLayout.LayoutParams(ringSize, ringSize, Gravity.CENTER));
        badgeHost.addView(outerRing);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.splash_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int logoSize = dp(108);
        logo.setLayoutParams(new FrameLayout.LayoutParams(logoSize, logoSize, Gravity.CENTER));
        badgeHost.addView(logo);

        centerBox.addView(badgeHost);

        TextView title = new TextView(this);
        title.setText("AeroPrep");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.03f);
        title.setGravity(Gravity.CENTER);
        centerBox.addView(title);

        TextView sub = new TextView(this);
        sub.setText("SHGM HAVACILIK İNGİLİZCESİ");
        sub.setTextColor(Color.parseColor("#FFB000"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        sub.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        sub.setLetterSpacing(0.14f);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(6);
        subLp.bottomMargin = dp(28);
        sub.setLayoutParams(subLp);
        centerBox.addView(sub);

        FrameLayout track = new FrameLayout(this);
        int trackW = dp(148);
        int trackH = dp(4);
        GradientDrawable trackDr = new GradientDrawable();
        trackDr.setColor(Color.parseColor("#1D385C"));
        trackDr.setCornerRadius(dp(4));
        track.setBackground(trackDr);
        track.setLayoutParams(new LinearLayout.LayoutParams(trackW, trackH));

        View bar = new View(this);
        GradientDrawable barDr = new GradientDrawable();
        barDr.setColor(Color.parseColor("#FFB000"));
        barDr.setCornerRadius(dp(4));
        bar.setBackground(barDr);
        bar.setLayoutParams(new FrameLayout.LayoutParams(trackW, trackH));
        bar.setPivotX(0f);
        bar.setScaleX(0.08f);
        track.addView(bar);
        centerBox.addView(track);

        overlay.addView(centerBox);

        TextView foot = new TextView(this);
        foot.setText("Çevrimdışı Eğitim Kokpiti • v1.0.8");
        foot.setTextColor(Color.parseColor("#6E88A8"));
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        foot.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams footLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        footLp.bottomMargin = dp(44);
        foot.setLayoutParams(footLp);
        overlay.addView(foot);

        centerBox.setAlpha(0f);
        centerBox.setTranslationY(dp(12));
        centerBox.animate().alpha(1f).translationY(0f).setDuration(380)
                .setInterpolator(new DecelerateInterpolator()).start();

        bar.animate().scaleX(1f).setDuration(MIN_SPLASH_MS - 120)
                .setInterpolator(new DecelerateInterpolator()).start();

        ringPulseX = ObjectAnimator.ofFloat(outerRing, "scaleX", 0.94f, 1.07f);
        ringPulseX.setDuration(1100);
        ringPulseX.setRepeatCount(ValueAnimator.INFINITE);
        ringPulseX.setRepeatMode(ValueAnimator.REVERSE);
        ringPulseX.start();

        ringPulseY = ObjectAnimator.ofFloat(outerRing, "scaleY", 0.94f, 1.07f);
        ringPulseY.setDuration(1100);
        ringPulseY.setRepeatCount(ValueAnimator.INFINITE);
        ringPulseY.setRepeatMode(ValueAnimator.REVERSE);
        ringPulseY.start();

        ringPulseA = ObjectAnimator.ofFloat(outerRing, "alpha", 0.55f, 1f);
        ringPulseA.setDuration(1100);
        ringPulseA.setRepeatCount(ValueAnimator.INFINITE);
        ringPulseA.setRepeatMode(ValueAnimator.REVERSE);
        ringPulseA.start();

        return overlay;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        launchStartedAt = SystemClock.uptimeMillis();

        int bgCol = Color.parseColor("#0D1F37");

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(bgCol);

        webContainer = new FrameLayout(this);
        webContainer.setBackgroundColor(Color.parseColor("#091526"));
        rootLayout.setOnApplyWindowInsetsListener((View v, WindowInsets insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                int mask = WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.ime();
                Insets sys = insets.getInsets(mask);
                webContainer.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                return WindowInsets.CONSUMED;
            } else {
                webContainer.setPadding(
                        insets.getSystemWindowInsetLeft(),
                        insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),
                        insets.getSystemWindowInsetBottom()
                );
                return insets.consumeSystemWindowInsets();
            }
        });

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#091526"));
        web.setAlpha(0f);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setBuiltInZoomControls(false);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && VIRTUAL_HOST.equalsIgnoreCase(uri.getHost())) {
                    String path = uri.getPath();
                    try {
                        if (path == null || path.isEmpty() || "/".equals(path) || "/index.html".equals(path)) {
                            InputStream is = new BufferedInputStream(getAssets().open("index.html"), 65536);
                            return new WebResourceResponse("text/html", "UTF-8", is);
                        }
                        if ("/app_data.js".equals(path)) {
                            InputStream is = new BufferedInputStream(getAssets().open("app_data.js"), 65536);
                            return new WebResourceResponse("application/javascript", "UTF-8", is);
                        }
                    } catch (Exception ignored) {}
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                markAppReady();
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && VIRTUAL_HOST.equalsIgnoreCase(uri.getHost())) {
                    return false;
                }
                if (uri != null && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {}
                    return true;
                }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("application/json");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "*/*"});
                try {
                    startActivityForResult(Intent.createChooser(intent, "ilerleme.json seç"), FILE_REQ);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        webContainer.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        rootLayout.addView(webContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        splashOverlay = buildSplashOverlay();
        rootLayout.addView(splashOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        setContentView(rootLayout);
        applySystemBarAppearance(bgCol, false);
        rootLayout.requestApplyInsets();

        // Emniyet: WebView her durumda en geç 2200ms içinde görünür olur
        rootLayout.postDelayed(this::markAppReady, 2200);

        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = this::dispatchWebBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback
            );
        }

        web.loadUrl(START_URL);
    }

    private void initTtsLazy() {
        if (ttsInitStarted) return;
        ttsInitStarted = true;
        try {
            tts = new TextToSpeech(getApplicationContext(), status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    tts.setLanguage(Locale.US);
                    tts.setSpeechRate(0.92f);
                    ttsReady = true;
                    String queued = pendingSpeakText;
                    pendingSpeakText = null;
                    if (queued != null && !queued.isEmpty()) {
                        tts.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "utt");
                    }
                }
            });
        } catch (Exception ignored) {}
    }

    private void markAppReady() {
        runOnUiThread(() -> {
            if (webShown || revealScheduled) return;
            revealScheduled = true;
            long elapsed = SystemClock.uptimeMillis() - launchStartedAt;
            long wait = Math.max(0L, MIN_SPLASH_MS - elapsed);
            if (wait > 0L && rootLayout != null) {
                rootLayout.postDelayed(this::performReveal, wait);
            } else {
                performReveal();
            }
        });
    }

    private void stopSplashAnims() {
        if (ringPulseX != null) { ringPulseX.cancel(); ringPulseX = null; }
        if (ringPulseY != null) { ringPulseY.cancel(); ringPulseY = null; }
        if (ringPulseA != null) { ringPulseA.cancel(); ringPulseA = null; }
    }

    private void performReveal() {
        runOnUiThread(() -> {
            if (webShown || web == null) return;
            webShown = true;
            web.animate().alpha(1f).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator()).start();
            if (splashOverlay != null) {
                final View ov = splashOverlay;
                splashOverlay = null;
                ov.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setDuration(280)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(() -> {
                            stopSplashAnims();
                            if (rootLayout != null) rootLayout.removeView(ov);
                            if (web != null) {
                                web.evaluateJavascript("window.__onSplashHidden && window.__onSplashHidden()", null);
                            }
                        }).start();
            } else {
                web.evaluateJavascript("window.__onSplashHidden && window.__onSplashHidden()", null);
            }
            web.postDelayed(this::initTtsLazy, 600);
        });
    }

    private void dispatchWebBack() {
        if (web == null) {
            finish();
            return;
        }
        web.evaluateJavascript(
                "window.handleAndroidBack ? window.handleAndroidBack() : 'exit'",
                val -> {
                    if (val != null && val.contains("exit")) {
                        finish();
                    }
                }
        );
    }

    @Override
    public void onBackPressed() {
        dispatchWebBack();
    }

    private void scheduleReminder(boolean enabled, int hour, int minute) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(this, ReminderReceiver.class);
        PendingIntent pi = PendingIntent.getBroadcast(
                this, 4201, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        if (!enabled) {
            am.cancel(pi);
            notifyReminder(true, "🔕 Günlük hatırlatıcı kapatıldı");
            return;
        }
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, hour)));
        cal.set(Calendar.MINUTE, Math.max(0, Math.min(59, minute)));
        cal.set(Calendar.SECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 5000) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        am.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                cal.getTimeInMillis(),
                AlarmManager.INTERVAL_DAY,
                pi
        );
        String hm = String.format(Locale.US, "%02d:%02d", hour, minute);
        notifyReminder(true, "🔔 Günlük hatırlatıcı ayarlandı (" + hm + ")");
    }

    private void notifyReminder(boolean ok, String msg) {
        runOnUiThread(() -> {
            if (web != null) {
                web.evaluateJavascript(
                        "window.onReminderResult && window.onReminderResult(" + ok + ", " + JSONObject.quote(msg) + ")",
                        null
                );
            }
        });
    }

    private class Bridge {
        @JavascriptInterface
        public void onAppReady() {
            markAppReady();
        }

        @JavascriptInterface
        public void setSystemBars(String hexColor, boolean isLight) {
            runOnUiThread(() -> {
                try {
                    int col = Color.parseColor(hexColor);
                    applySystemBarAppearance(col, isLight);
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void setDailyReminder(boolean enabled, int hour, int minute) {
            runOnUiThread(() -> {
                if (enabled && Build.VERSION.SDK_INT >= 33) {
                    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        pendingRemHour = hour;
                        pendingRemMin = minute;
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIF_PERM_REQ);
                        return;
                    }
                }
                scheduleReminder(enabled, hour, minute);
            });
        }

        @JavascriptInterface
        public void speak(String text) {
            if (text == null || text.isEmpty()) return;
            if (ttsReady && tts != null) {
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "utt");
            } else {
                pendingSpeakText = text;
                runOnUiThread(MainActivity.this::initTtsLazy);
            }
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            try {
                Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (v == null || !v.hasVibrator()) return;
                int dur = Math.max(10, Math.min(ms, 200));
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(dur);
                }
            } catch (Exception ignored) {}
        }

        @JavascriptInterface
        public void setKeepScreenOn(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        @JavascriptInterface
        public void saveNativeProgress(String jsonText) {
            try {
                File tmp = new File(getFilesDir(), "ilerleme_native.tmp");
                try (FileOutputStream fos = new FileOutputStream(tmp)) {
                    fos.write(jsonText.getBytes(StandardCharsets.UTF_8));
                }
                File dst = getNativeProgressFile();
                if (dst.exists()) dst.delete();
                tmp.renameTo(dst);
            } catch (Exception ignored) {}
        }

        @JavascriptInterface
        public String loadNativeProgress() {
            try {
                File f = getNativeProgressFile();
                if (!f.exists()) return "";
                byte[] buf = new byte[(int) f.length()];
                try (FileInputStream fis = new FileInputStream(f)) {
                    int read = fis.read(buf);
                    if (read > 0) return new String(buf, 0, read, StandardCharsets.UTF_8);
                }
            } catch (Exception ignored) {}
            return "";
        }

        @JavascriptInterface
        public void shareProgress(String jsonText) {
            runOnUiThread(() -> {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_SUBJECT, "aeroprep_yedek.json");
                send.putExtra(Intent.EXTRA_TEXT, jsonText);
                startActivity(Intent.createChooser(send, "İlerleme yedeğini paylaş / kaydet"));
            });
        }

        @JavascriptInterface
        public void shareText(String subject, String body) {
            runOnUiThread(() -> {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_SUBJECT, subject);
                send.putExtra(Intent.EXTRA_TEXT, body);
                startActivity(Intent.createChooser(send, "Sonucunu paylaş"));
            });
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == NOTIF_PERM_REQ) {
            boolean granted = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                scheduleReminder(true, pendingRemHour, pendingRemMin);
            } else {
                notifyReminder(false, "Bildirim izni verilmediği için hatırlatıcı açılamadı.");
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    @Override
    protected void onActivityResult(int reqCode, int resCode, Intent data) {
        if (reqCode == FILE_REQ && fileCallback != null) {
            Uri[] result = WebChromeClient.FileChooserParams.parseResult(resCode, data);
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
        super.onActivityResult(reqCode, resCode, data);
    }

    @Override
    protected void onPause() {
        if (web != null) {
            try {
                web.evaluateJavascript("window.__saveActiveExamDraft && window.__saveActiveExamDraft()", null);
            } catch (Exception ignored) {}
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopSplashAnims();
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null) {
            try {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            } catch (Exception ignored) {}
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
