package io.github.dydgus4263.lifenote;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** 카드사·은행 앱 알림(카카오톡 알림톡 포함)에서 결제 알림만 골라 상자에 넣는다. */
public class NotiListener extends NotificationListenerService {
    private String last = "";

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (pkg.equals(getPackageName())) return;
        // 문자 앱 알림은 SmsReceiver가 이미 받으므로 건너뛴다
        if (pkg.contains("messaging") || pkg.contains("mms") || pkg.contains(".sms")) return;
        Bundle e = sbn.getNotification().extras;
        CharSequence ti = e.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence tx = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (tx == null) tx = e.getCharSequence(Notification.EXTRA_TEXT);
        String title = ti == null ? "" : ti.toString();
        String t = title + "\n" + (tx == null ? "" : tx.toString());
        // 카카오톡은 카드사·은행 알림톡만 (친구 대화는 읽지 않음)
        if (pkg.equals("com.kakao.talk") && !title.matches(".*(카드|은행|뱅크|페이|증권).*")) return;
        if (!Queue.looksLikePayment(t)) return;
        String key = pkg + "|" + t;
        if (key.equals(last)) return; // 같은 알림이 갱신될 때 두 번 넣지 않기
        last = key;
        Queue.add(this, t, "noti", sbn.getPostTime());
    }
}
