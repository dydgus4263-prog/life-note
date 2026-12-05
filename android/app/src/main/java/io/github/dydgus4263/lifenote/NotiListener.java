package io.github.dydgus4263.lifenote;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** 카드사·은행 앱 알림(카카오톡 알림톡, 삼성 메시지 '알림' 포함)에서 결제 알림만 골라 상자에 넣는다. */
public class NotiListener extends NotificationListenerService {
    static volatile NotiListener self;
    private String last = "";

    @Override public void onListenerConnected() {
        self = this;
        Queue.log(this, "알림 읽기 연결됨", "", "");
        rescan();
    }
    @Override public void onListenerDisconnected() { self = null; Queue.log(this, "알림 읽기 끊김", "", ""); }

    /** 지금 알림창에 떠 있는 알림을 다시 읽는다 */
    void rescan() {
        try { for (StatusBarNotification s : getActiveNotifications()) handle(s, true); } catch (Exception ignored) { }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) { handle(sbn, false); }

    static String str(Object o) { return o == null ? "" : o.toString(); }

    void handle(StatusBarNotification sbn, boolean again) {
        String pkg = sbn.getPackageName();
        if (pkg.equals(getPackageName())) return;
        Notification n = sbn.getNotification();
        Bundle e = n.extras;
        String title = str(e.getCharSequence(Notification.EXTRA_TITLE));
        StringBuilder all = new StringBuilder();
        all.append(str(e.getCharSequence(Notification.EXTRA_BIG_TEXT))).append('\n');
        all.append(str(e.getCharSequence(Notification.EXTRA_TEXT))).append('\n');
        // 대화형 알림(삼성 메시지 등): 쌓인 메시지 본문을 각각 본다
        android.os.Parcelable[] ms = e.getParcelableArray(Notification.EXTRA_MESSAGES);
        java.util.List<String> bodies = new java.util.ArrayList<>();
        if (ms != null) for (android.os.Parcelable p : ms) if (p instanceof Bundle) bodies.add(str(((Bundle) p).getCharSequence("text")));
        CharSequence[] lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) for (CharSequence l : lines) bodies.add(str(l));
        if (bodies.isEmpty()) bodies.add(all.toString());
        if (n.tickerText != null && !Queue.looksLikePayment(String.join("", bodies))) bodies.add(n.tickerText.toString());
        boolean money = (title + all + String.join("", bodies)).matches("(?s).*([0-9]\\s*원|KRW|USD).*");
        if (!money) return; // 돈 얘기가 없는 알림은 기록도 하지 않는다
        if (pkg.equals("com.kakao.talk") && !title.matches(".*(카드|은행|뱅크|페이|증권).*")) { Queue.log(this, "건너뜀(카톡 대화)", pkg, title); return; }
        int hit = 0;
        for (String b : bodies) {
            String t = title + "\n" + b;
            if (!Queue.looksLikePayment(t)) continue;
            String key = pkg + "|" + t;
            if (key.equals(last)) continue;
            last = key;
            Queue.add(this, t, "noti", sbn.getPostTime());
            hit++;
        }
        Queue.log(this, hit > 0 ? (again ? "다시 읽음 " : "받음 ") + hit + "건" : "결제 아님", pkg, (title + " " + String.join(" ", bodies)).replace('\n', ' '));
    }
}
