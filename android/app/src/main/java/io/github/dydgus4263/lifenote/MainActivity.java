package io.github.dydgus4263.lifenote;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.util.Calendar;

public class MainActivity extends Activity {
    static final String URL = "https://dydgus4263-prog.github.io/life-note/";
    private WebView w;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff00463c);
        w = new WebView(this);
        setContentView(w);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUserAgentString(s.getUserAgentString() + " LifeNoteApp/1");
        w.addJavascriptInterface(new Bridge(), "LifeNoteNative");
        w.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String u) { drain(); }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u.toString().startsWith(URL)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });
        if (b == null) w.loadUrl(URL); else w.restoreState(b);
        Queue.listener = () -> runOnUiThread(this::drain);
    }

    void drain() { if (w != null) w.evaluateJavascript("window.lifeNoteDrain&&window.lifeNoteDrain()", null); }
    void perm() { if (w != null) w.evaluateJavascript("window.lifeNotePerm&&window.lifeNotePerm()", null); }

    @Override protected void onResume() { super.onResume(); drain(); perm(); }
    @Override protected void onSaveInstanceState(Bundle o) { super.onSaveInstanceState(o); w.saveState(o); }
    @Override protected void onDestroy() { Queue.listener = null; super.onDestroy(); }
    @Override public void onBackPressed() { if (w.canGoBack()) w.goBack(); else super.onBackPressed(); }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] g) {
        if (hasSms()) importMonth();
        perm();
    }

    boolean hasSms() {
        return checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
            && checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    boolean hasNoti() {
        String f = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return f != null && f.contains(getPackageName());
    }

    /** 이번 달 1일부터 받은 결제 문자를 한 번에 읽어 온다 (같은 내역은 웹 화면이 걸러냄) */
    void importMonth() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0);
        Runnable l = Queue.listener;
        Queue.listener = null;
        try (Cursor cur = getContentResolver().query(Uri.parse("content://sms/inbox"),
                new String[]{"body", "date"}, "date>=?", new String[]{String.valueOf(c.getTimeInMillis())}, "date ASC")) {
            while (cur != null && cur.moveToNext()) {
                String body = cur.getString(0);
                if (Queue.looksLikePayment(body)) Queue.add(this, body, "sms", cur.getLong(1));
            }
        } catch (Exception ignored) { }
        Queue.listener = l;
        drain();
    }

    class Bridge {
        @JavascriptInterface public int version() {
            try { return (int) getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode(); } catch (Exception e) { return 0; }
        }
        @JavascriptInterface public String take() { return Queue.take(MainActivity.this); }
        @JavascriptInterface public String status() { return "{\"sms\":" + hasSms() + ",\"noti\":" + hasNoti() + "}"; }
        @JavascriptInterface public void askSms() {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS}, 1));
        }
        @JavascriptInterface public void askNoti() {
            runOnUiThread(() -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        }
        @JavascriptInterface public void importMonth() { runOnUiThread(() -> { if (hasSms()) MainActivity.this.importMonth(); }); }
    }
}
