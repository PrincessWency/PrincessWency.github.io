package com.example.eventtracker;

interface ReminderScheduler {
    boolean canNotify();
    void schedule(Reminder reminder);
    void cancel(long reminderId);
    void show(long reminderId);
}
