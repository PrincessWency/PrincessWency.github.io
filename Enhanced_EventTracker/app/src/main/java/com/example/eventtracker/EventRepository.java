package com.example.eventtracker;

import java.util.List;

interface EventRepository {
    List<Event> list(long account);
    List<Event> listStartingBetween(long account, AgendaRange range);
    Event find(long account, long eventId);
    boolean hasOverlap(long account, long eventId, long start, long end);
    Change save(long account, long eventId, EventDraft draft);
    Change delete(long account, long eventId);
    Reminder findReminder(long reminderId);
    List<Reminder> outstandingReminders();
    void updateReminderStatus(long reminderId, String status);

    final class Change {
        final long previousReminderId;
        final Reminder currentReminder;

        Change(long previousReminderId, Reminder currentReminder) {
            this.previousReminderId = previousReminderId;
            this.currentReminder = currentReminder;
        }
    }
}
