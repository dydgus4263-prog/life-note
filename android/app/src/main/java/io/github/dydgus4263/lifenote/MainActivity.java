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

    @Override protected void onResume() {
        super.onResume();
        if (hasNoti() && NotiListener.self == null) {
            try { android.service.notification.NotificationListenerService.requestRebind(new android.content.ComponentName(this, NotiListener.class)); } catch (Exception ignored) { }
        }
        catchUp(); drain(); perm();
    }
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
        scan(c.getTimeInMillis(), true);
    }

    /** 앱을 열 때마다 지난번 이후 받은 문자를 다시 훑는다. 실시간으로 놓친 결제도 여기서 채워진다 */
    void catchUp() {
        if (!hasSms()) return;
        long since = getSharedPreferences("lifenote_scan", 0).getLong("last", 0);
        if (since == 0) { importMonth(); return; }
        scan(since - 3L * 24 * 3600 * 1000, false);
    }

    /** 일반 문자(SMS)와 장문·[Web발신] 문자(LMS/MMS)를 모두 읽는다 */
    void scan(long since, boolean report) {
        Runnable l = Queue.listener;
        Queue.listener = null;
        int sms = 0, mms = 0, hit = 0;
        try (Cursor cur = getContentResolver().query(Uri.parse("content://sms/inbox"),
                new String[]{"body", "date"}, "date>=?", new String[]{String.valueOf(since)}, "date ASC")) {
            while (cur != null && cur.moveToNext()) {
                sms++;
                String body = cur.getString(0);
                if (Queue.looksLikePayment(body)) { Queue.add(this, body, "sms", cur.getLong(1)); hit++; }
            }
        } catch (Exception ignored) { }
        try (Cursor cur = getContentResolver().query(Uri.parse("content://mms"),
                new String[]{"_id", "date", "msg_box"}, "date>=? AND msg_box=1", new String[]{String.valueOf(since / 1000)}, "date ASC")) {
            while (cur != null && cur.moveToNext()) {
                mms++;
                String body = mmsText(cur.getString(0));
                if (Queue.looksLikePayment(body)) { Queue.add(this, body, "sms", cur.getLong(1) * 1000); hit++; }
            }
        } catch (Exception ignored) { }
        // 삼성 메시지의 채팅·'알림' 메시지(RCS)는 따로 보관된다. 읽을 수 있는 폰에서는 함께 읽는다
        int rcs = 0;
        String rcsInfo = "";
        for (String u : new String[]{"content://im/chat", "content://im/message"}) {
            try (Cursor cur = getContentResolver().query(Uri.parse(u), null, null, null, null)) {
                if (cur == null) { rcsInfo += u + " 없음; "; continue; }
                int bi = -1, di = -1, ti = cur.getColumnIndex("type");
                for (String n : new String[]{"body", "text", "content"}) if (bi < 0) bi = cur.getColumnIndex(n);
                for (String n : new String[]{"date", "timestamp", "date_sent"}) if (di < 0) di = cur.getColumnIndex(n);
                rcsInfo += u + " " + cur.getCount() + "개 열=" + String.join(",", cur.getColumnNames()).substring(0, Math.min(200, String.join(",", cur.getColumnNames()).length())) + "; ";
                if (bi < 0) continue;
                while (cur.moveToNext()) {
                    long d = di >= 0 ? cur.getLong(di) : System.currentTimeMillis();
                    if (d > 0 && d < 100000000000L) d *= 1000;
                    if (d < since) continue;
                    if (ti >= 0 && cur.getInt(ti) == 2) continue; // 보낸 메시지
                    String body = cur.getString(bi);
                    rcs++;
                    if (Queue.looksLikePayment(body)) { Queue.add(this, body, "sms", d); hit++; }
                }
                break;
            } catch (Exception ex) { rcsInfo += u + " 오류 " + ex.getClass().getSimpleName() + ": " + ex.getMessage() + "; "; }
        }
        Queue.log(this, "문자 불러오기: 문자 " + sms + " · 장문 " + mms + " · 채팅 " + rcs + " → 결제 " + hit, "", rcsInfo);
        getSharedPreferences("lifenote_scan", 0).edit().putLong("last", System.currentTimeMillis()).apply();
        Queue.listener = l;
        drain();
        if (report && w != null) {
            final int rcsN = rcs; final String js = "window.lifeNoteScanned&&window.lifeNoteScanned(" + sms + "," + (mms + rcs) + "," + hit + ")";
            w.postDelayed(() -> w.evaluateJavascript(js, null), 400);
        }
    }

    String mmsText(String id) {
        StringBuilder b = new StringBuilder();
        try (Cursor p = getContentResolver().query(Uri.parse("content://mms/part"),
                new String[]{"_id", "ct", "text", "_data"}, "mid=?", new String[]{id}, null)) {
            while (p != null && p.moveToNext()) {
                if (!"text/plain".equals(p.getString(1))) continue;
                String t = p.getString(2);
                if (p.getString(3) != null) {
                    try (java.io.InputStream in = getContentResolver().openInputStream(Uri.parse("content://mms/part/" + p.getString(0)))) {
                        t = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    } catch (Exception ignored) { }
                }
                if (t != null) b.append(t).append("\n");
            }
        } catch (Exception ignored) { }
        return b.toString();
    }

    static final int PICK_OCR = 7;
    @Override protected void onActivityResult(int rc, int res, Intent data) {
        super.onActivityResult(rc, res, data);
        if (rc != PICK_OCR) return;
        if (res != RESULT_OK || data == null || data.getData() == null) { js("window.lifeNoteOcr&&window.lifeNoteOcr(null)"); return; }
        try {
            com.google.mlkit.vision.common.InputImage img = com.google.mlkit.vision.common.InputImage.fromFilePath(this, data.getData());
            final int iw = img.getWidth(), ih = img.getHeight();
            com.google.mlkit.vision.text.TextRecognition.getClient(new com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions.Builder().build())
                .process(img)
                .addOnSuccessListener(t -> {
                    org.json.JSONArray a = new org.json.JSONArray();
                    for (com.google.mlkit.vision.text.Text.TextBlock bl : t.getTextBlocks())
                        for (com.google.mlkit.vision.text.Text.Line ln : bl.getLines()) {
                            android.graphics.Rect r = ln.getBoundingBox();
                            if (r == null) continue;
                            try { a.put(new org.json.JSONObject().put("t", ln.getText()).put("x", r.left).put("y", r.top).put("w", r.width()).put("h", r.height())); } catch (Exception ignored) { }
                        }
                    String o = "{\"w\":" + iw + ",\"h\":" + ih + ",\"lines\":" + a + "}";
                    js("window.lifeNoteOcr&&window.lifeNoteOcr(" + org.json.JSONObject.quote(o) + ")");
                })
                .addOnFailureListener(e -> js("window.lifeNoteOcr&&window.lifeNoteOcr(null)"));
        } catch (Exception e) { js("window.lifeNoteOcr&&window.lifeNoteOcr(null)"); }
    }
    void js(String code) { runOnUiThread(() -> { if (w != null) w.evaluateJavascript(code, null); }); }

    /** 카드 이미지를 갤러리(사진/인생관리)에 저장하고 공유 창을 띄운다 */
    void shareImage(String b64, String name) {
        byte[] png = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
        boolean saved = false;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                android.content.ContentValues v = new android.content.ContentValues();
                v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
                v.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                v.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/인생관리");
                Uri u = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { o.write(png); }
                saved = true;
            } catch (Exception ignored) { }
        }
        try {
            java.io.File dir = new java.io.File(getCacheDir(), "share"); dir.mkdirs();
            java.io.File f = new java.io.File(dir, "card.png");
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(png); }
            Uri u = androidx.core.content.FileProvider.getUriForFile(this, "io.github.dydgus4263.lifenote.files", f);
            Intent i = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, u)
                .putExtra(Intent.EXTRA_TEXT, "인생관리로 기록한 내 수익 · " + URL).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "수익 인증 카드 공유"));
        } catch (Exception ignored) { }
        if (saved) js("window.toastMsg&&window.toastMsg('갤러리 사진/인생관리에 저장했어요')");
    }

    class Bridge {
        /** 실시간 시세: 웹 화면은 다른 사이트(야후·업비트)를 직접 못 부르니 앱이 대신 받아 준다. 시세 주소만 허용 */
        @JavascriptInterface public String fetch(String url) {
            try {
                String h = Uri.parse(url).getHost();
                if (h == null || !(h.endsWith("finance.yahoo.com") || h.equals("api.upbit.com"))) return "";
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(8000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0"); c.setRequestProperty("Accept", "application/json");
                try (java.io.InputStream in = c.getInputStream()) { return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
            } catch (Exception e) { return ""; }
        }
        @JavascriptInterface public void shareImage(String b64, String name) { runOnUiThread(() -> MainActivity.this.shareImage(b64, name)); }
        @JavascriptInterface public void pickOcr() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i, "증권앱 캡처 고르기"), PICK_OCR);
            });
        }
        @JavascriptInterface public int version() {
            try { return (int) getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode(); } catch (Exception e) { return 0; }
        }
        @JavascriptInterface public String logs() { return Queue.logs(MainActivity.this); }
        @JavascriptInterface public void rescan() {
            NotiListener n = NotiListener.self;
            if (n != null) n.rescan();
            else if (hasNoti()) try { android.service.notification.NotificationListenerService.requestRebind(new android.content.ComponentName(MainActivity.this, NotiListener.class)); } catch (Exception ignored) { }
            runOnUiThread(MainActivity.this::drain);
        }
        @JavascriptInterface public boolean bound() { return NotiListener.self != null; }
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
