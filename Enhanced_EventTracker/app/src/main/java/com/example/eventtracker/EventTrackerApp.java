package com.example.eventtracker;

import android.app.Activity;
import android.app.Application;
import android.util.Log;

import java.time.Clock;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class EventTrackerApp extends Application {
    final ExecutorService worker = Executors.newSingleThreadExecutor();
    final AccountSession session = new AccountSession();
    DatabaseHelper database;
    EventService events;

    @Override
    public void onCreate() {
        super.onCreate();
        database = new DatabaseHelper(this);
        events = new EventService(new SQLiteEventRepository(database),
                new AndroidReminderScheduler(this), Clock.systemUTC());
        // Wait until first use to open SQLite. Startup repair runs independently of the screens.
        worker.execute(() -> {
            try {
                events.restoreReminders();
            } catch (RuntimeException failure) {
                Log.w("EventTracker", "Startup reminder repair could not complete.", failure);
            }
        });
    }

    <T> void run(Activity activity, Callable<T> task, Consumer<T> success, Consumer<Exception> error) {
        worker.execute(() -> {
            try {
                T result = task.call();
                if (success != null) {
                    activity.runOnUiThread(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            success.accept(result);
                        }
                    });
                }
            } catch (Exception failure) {
                if (error != null) {
                    activity.runOnUiThread(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            error.accept(failure);
                        }
                    });
                }
            }
        });
    }

    void requireSession(long expected) {
        if (expected <= 0 || session.currentAccount() != expected) {
            throw new IllegalArgumentException("Please sign in again.");
        }
    }
}
