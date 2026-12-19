package com.example.eventtracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public final class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        EventTrackerApp app = (EventTrackerApp) context.getApplicationContext();
        Runnable task;
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            task = () -> app.events.restoreReminders();
        } else if (AndroidReminderScheduler.ACTION.equals(intent.getAction()) && intent.getData() != null) {
            long id;
            try {
                id = Long.parseLong(intent.getData().getLastPathSegment());
            } catch (NumberFormatException malformed) {
                return;
            }
            task = () -> app.events.onReminderAlarm(id);
        } else {
            return;
        }

        PendingResult pending = goAsync();
        app.worker.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException failure) {
                Log.w("EventTracker", "Reminder work could not complete.", failure);
            } finally {
                pending.finish();
            }
        });
    }
}
