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
        // 장문·[Web발신] 결제 문자(MMS)는 SmsReceiver로 오지 않아 문자 앱 알림에서 받는다 (중복은 웹 화면이 걸러냄)
        if ((sbn.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Bundle e = sbn.getNotification().extras;
        CharSequence ti = e.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence tx = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (tx == null) tx = e.getCharSequence(Notification.EXTRA_TEXT);
        // 삼성 메시지 등 대화형 알림은 마지막 메시지 본문을 쓴다 (여러 개 쌓이면 EXTRA_TEXT가 "새 메시지 2개"가 됨)
        android.os.Parcelable[] ms = e.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (ms != null && ms.length > 0 && ms[ms.length - 1] instanceof Bundle) {
            CharSequence mt = ((Bundle) ms[ms.length - 1]).getCharSequence("text");
            if (mt != null) tx = mt;
        }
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
