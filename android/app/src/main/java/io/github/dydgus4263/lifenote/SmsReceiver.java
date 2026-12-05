package io.github.dydgus4263.lifenote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** 문자가 오면 결제·입금 문자만 골라 상자에 넣는다. 앱이 꺼져 있어도 동작한다. */
public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        SmsMessage[] ms = Telephony.Sms.Intents.getMessagesFromIntent(i);
        if (ms == null || ms.length == 0) return;
        StringBuilder b = new StringBuilder();
        for (SmsMessage m : ms) b.append(m.getMessageBody());
        String t = b.toString();
        if (Queue.looksLikePayment(t)) Queue.add(c, t, "sms", ms[0].getTimestampMillis());
    }
}
