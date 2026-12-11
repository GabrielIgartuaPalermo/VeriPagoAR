package com.palermo.veripago;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.Arrays;
import java.util.List;

public class NotificacionCobroService extends NotificationListenerService {

    private static final List<String> APPS_FINANCIERAS = Arrays.asList(
        "com.mercadopago.wallet",
        "ar.com.playdigital.modo",
        "ar.com.bapro.cuentadni",
        "com.galicia.mobile",
        "ar.com.santander.rio.mbanking",
        "com.brubank",
        "ar.com.uala",
        "com.naranjax.app",
        "com.bbva.nxt_argentina",
        "com.icbc.mobile.abanking",
        "com.macro.mobile",
        "com.personalpay.app",
        "com.lemoncash.app"
    );

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        String pkg = sbn.getPackageName();
        if (!APPS_FINANCIERAS.contains(pkg)) return;

        Bundle extras = sbn.getNotification().extras;
        if (extras == null) return;

        CharSequence titleCs = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textCs = extras.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence bigTextCs = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);

        String titulo = titleCs != null ? titleCs.toString() : "";
        String texto = bigTextCs != null ? bigTextCs.toString() : (textCs != null ? textCs.toString() : "");

        if (!texto.isEmpty()) {
            NotificacionPlugin.emitirNotificacion(pkg, titulo, texto);
        }
    }
}
