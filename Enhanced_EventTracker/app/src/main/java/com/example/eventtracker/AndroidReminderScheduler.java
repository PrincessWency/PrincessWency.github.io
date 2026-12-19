package com.example.eventtracker;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationManagerCompat;

final class AndroidReminderScheduler implements ReminderScheduler {
    static final String ACTION = "com.example.eventtracker.REMINDER";
    private static final String CHANNEL = "event_reminders";
    private final Context context;
    private final AlarmManager alarms;
    private final NotificationManager notifications;

    AndroidReminderScheduler(Context context) {
        this.context = context;
        alarms = context.getSystemService(AlarmManager.class);
        notifications = context.getSystemService(NotificationManager.class);
    }

    @Override
    public boolean canNotify() {
        if (Build.VERSION.SDK_INT >= 26 && notifications.getNotificationChannel(CHANNEL) == null) {
            notifications.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "Event reminders", NotificationManager.IMPORTANCE_DEFAULT));
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                && (Build.VERSION.SDK_INT < 26 || notifications.getNotificationChannel(CHANNEL)
                    .getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    @Override
    public void schedule(Reminder reminder) {
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, alarmIntent(reminder.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.trigger, pending);
    }

    @Override
    public void cancel(long reminderId) {
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, alarmIntent(reminderId),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            alarms.cancel(pending);
            pending.cancel();
        }
        notifications.cancel(Long.toString(reminderId), 0);
    }

    @Override
    public void show(long reminderId) {
        Intent launch = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openApp = PendingIntent.getActivity(context, 0, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(context, CHANNEL);
        } else {
            builder = new Notification.Builder(context).setDefaults(Notification.DEFAULT_ALL);
        }
        // Keep event and account details out of the notification and its intent.
        notifications.notify(Long.toString(reminderId), 0, builder
                .setSmallIcon(R.drawable.ic_event_reminder)
                .setContentTitle("Event Tracker")
                .setContentText("You have an event reminder.")
                .setContentIntent(openApp)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build());
    }

    private Intent alarmIntent(long reminderId) {
        return new Intent(context, ReminderReceiver.class).setAction(ACTION)
                .setData(Uri.parse("eventtracker://reminder/" + reminderId));
    }
}
