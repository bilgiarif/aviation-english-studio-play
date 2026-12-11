package com.eternalnight.aeroprep;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.BufferedInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int FILE_REQ = 1001;
    private static final int NOTIF_PERM_REQ = 1002;
    private static final String VIRTUAL_HOST = "appassets.aviationstudio.local";
    private static final String START_URL = "https://" + VIRTUAL_HOST + "/index.html";

    private FrameLayout rootLayout;
    private WebView web;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsInitStarted = false;
    private String pendingSpeakText = null;
    private boolean webShown = false;
    private ValueCallback<Uri[]> fileCallback;
    private OnBackInvokedCallback backCallback;
    private int pendingRemHour = 21;
    private int pendingRemMin = 0;

    private File getNativeProgressFile() {
        return new File(getFilesDir(), "ilerleme_native.json");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int bgCol = Color.parseColor("#0D1F37");
        getWindow().getDecorView().setBackgroundColor(bgCol);
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(bgCol);
            getWindow().setNavigationBarColor(bgCol);
        }

        // TextToSpeech açılışı geciktirmemek için ilk çizim sonrası tembel başlatılır

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(bgCol);
        rootLayout.setOnApplyWindowInsetsListener((View v, WindowInsets insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                int mask = WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.ime();
                Insets sys = insets.getInsets(mask);
                v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            } else {
                v.setPadding(
                        insets.getSystemWindowInsetLeft(),
                        insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),
                        insets.getSystemWindowInsetBottom()
                );
            }
            return insets;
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
                revealWeb();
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
        rootLayout.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(rootLayout);
        rootLayout.requestApplyInsets();

        // Emniyet: WebView her durumda en geç 900ms içinde görünür olur
        web.postDelayed(this::revealWeb, 900);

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

    private void revealWeb() {
        runOnUiThread(() -> {
            if (webShown || web == null) return;
            webShown = true;
            web.animate().alpha(1f).setDuration(110).start();
            web.postDelayed(this::initTtsLazy, 650);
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
            revealWeb();
        }

        @JavascriptInterface
        public void setSystemBars(String hexColor, boolean isLight) {
            runOnUiThread(() -> {
                try {
                    int col = Color.parseColor(hexColor);
                    if (rootLayout != null) rootLayout.setBackgroundColor(col);
                    getWindow().getDecorView().setBackgroundColor(col);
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
