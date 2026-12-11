package com.eternalnight.aeroprep;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class ReminderReceiver extends BroadcastReceiver {
    public static final String CHANNEL_ID = "aviation_study_reminder";
    public static final int NOTIF_ID = 4201;

    @Override
    public void onReceive(Context context, Intent intent) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Günlük Çalışma Hatırlatıcısı",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            ch.setDescription("Günlük Aviation English çalışma serini koruman için çevrimdışı hatırlatma.");
            nm.createNotificationChannel(ch);
        }

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder nb = (Build.VERSION.SDK_INT >= 26)
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);

        nb.setSmallIcon(R.drawable.ic_launcher_foreground)
          .setContentTitle("✈ Uçuşa Hazır mısın?")
          .setContentText("3 dakikalık 5 soruluk sprintle günlük serini koru!")
          .setAutoCancel(true)
          .setContentIntent(pi);

        try {
            nm.notify(NOTIF_ID, nb.build());
        } catch (SecurityException ignored) {}
    }
}
