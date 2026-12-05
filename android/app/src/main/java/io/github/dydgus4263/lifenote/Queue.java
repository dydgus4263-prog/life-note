package io.github.dydgus4263.lifenote;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Pattern;

/** 받은 결제 문자·알림을 앱이 열릴 때까지 모아 두는 상자. 웹 화면이 꺼내 가계부에 넣는다. */
public class Queue {
    private static final String P = "lifenote_queue";
    static volatile Runnable listener;
    private static final Pattern MONEY = Pattern.compile("[0-9][0-9,]*\\s*원");
    private static final Pattern WORD = Pattern.compile("승인|결제|입금|취소|출금|사용|이용");

    static boolean looksLikePayment(String s) {
        return s != null && MONEY.matcher(s).find() && WORD.matcher(s).find();
    }

    static synchronized void add(Context c, String text, String src, long when) {
        SharedPreferences sp = c.getSharedPreferences(P, 0);
        try {
            JSONArray a = new JSONArray(sp.getString("q", "[]"));
            JSONObject o = new JSONObject();
            o.put("t", text);
            o.put("s", src);
            o.put("d", new SimpleDateFormat("yyyy-MM-dd", Locale.KOREA).format(new Date(when)));
            a.put(o);
            sp.edit().putString("q", a.toString()).apply();
        } catch (Exception ignored) { }
        Runnable l = listener;
        if (l != null) l.run();
    }

    /** 진단 기록: 최근 40개 (돈 관련 알림만) */
    static synchronized void log(Context c, String what, String pkg, String text) {
        SharedPreferences sp = c.getSharedPreferences("lifenote_log", 0);
        try {
            JSONArray a = new JSONArray(sp.getString("l", "[]"));
            JSONObject o = new JSONObject();
            o.put("at", new SimpleDateFormat("MM/dd HH:mm:ss", Locale.KOREA).format(new Date()));
            o.put("w", what); o.put("p", pkg);
            o.put("t", text.length() > 400 ? text.substring(0, 400) : text);
            a.put(o);
            JSONArray b = new JSONArray();
            for (int i = Math.max(0, a.length() - 40); i < a.length(); i++) b.put(a.get(i));
            sp.edit().putString("l", b.toString()).apply();
        } catch (Exception ignored) { }
    }
    static String logs(Context c) { return c.getSharedPreferences("lifenote_log", 0).getString("l", "[]"); }

    static synchronized String take(Context c) {
        SharedPreferences sp = c.getSharedPreferences(P, 0);
        String q = sp.getString("q", "[]");
        sp.edit().putString("q", "[]").apply();
        return q;
    }
}
