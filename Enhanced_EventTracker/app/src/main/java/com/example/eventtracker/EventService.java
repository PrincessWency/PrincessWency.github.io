package com.example.eventtracker;

import java.time.Clock;
import java.util.List;

/** Coordinates event writes and their Android side effects on the app's serial worker. */
final class EventService {
    enum SaveResult { SAVED, REMINDER_BLOCKED, REMINDER_WARNING, CONFLICT }

    private final EventRepository repository;
    private final ReminderScheduler scheduler;
    private final Clock clock;

    EventService(EventRepository repository, ReminderScheduler scheduler, Clock clock) {
        this.repository = repository;
        this.scheduler = scheduler;
        this.clock = clock;
    }

    List<Event> list(long account) {
        return repository.list(account);
    }

    List<Event> listNextSevenDays(long account) {
        if (account <= 0) throw new IllegalArgumentException("Please sign in again.");
        return repository.listStartingBetween(account, AgendaRange.nextSevenDays(clock.millis()));
    }

    Event find(long account, long eventId) {
        return repository.find(account, eventId);
    }

    static final class ScheduleCheck {
        final int eventCount;
        final Event first;
        final Event second;

        ScheduleCheck(int eventCount, Event first, Event second) {
            this.eventCount = eventCount;
            this.first = first;
            this.second = second;
        }

        boolean hasConflict() {
            return first != null;
        }
    }

    /** Checks one account's complete saved schedule on the app's existing worker. */
    ScheduleCheck checkSchedule(long account) {
        if (account <= 0) {
            throw new IllegalArgumentException("Please sign in again.");
        }
        List<Event> events = repository.list(account);
        ScheduleInterval[] intervals = new ScheduleInterval[events.size()];
        int index = 0;
        for (Event event : events) {
            intervals[index++] = new ScheduleInterval(event.id, event.details.start, event.details.end);
        }
        ScheduleConflictDetector.Conflict conflict = ScheduleConflictDetector.findAny(intervals);
        if (conflict == null) {
            return new ScheduleCheck(events.size(), null, null);
        }
        Event first = null;
        Event second = null;
        for (Event event : events) {
            if (event.id == conflict.first.id) first = event;
            if (event.id == conflict.second.id) second = event;
        }
        return new ScheduleCheck(events.size(), first, second);
    }

    SaveResult save(long account, long id, EventDraft draft, boolean confirmOverlap) {
        draft.validate();
        if (id != 0 && repository.find(account, id) == null) {
            throw new IllegalArgumentException("This event is unavailable.");
        }
        if (draft.leadMinutes != EventDraft.NO_REMINDER && draft.reminderTime() <= clock.millis()) {
            throw new IllegalArgumentException("Choose a reminder time that is still in the future.");
        }
        if (!confirmOverlap && repository.hasOverlap(account, id, draft.start, draft.end)) {
            return SaveResult.CONFLICT;
        }

        EventRepository.Change change = repository.save(account, id, draft);
        boolean cancelled = cancelPrevious(change.previousReminderId);
        try {
            if (change.currentReminder != null && !arm(change.currentReminder)) {
                return SaveResult.REMINDER_BLOCKED;
            }
        } catch (RuntimeException failure) {
            // The committed event remains visible. The outstanding reminder can be retried.
            return SaveResult.REMINDER_WARNING;
        }
        return cancelled ? SaveResult.SAVED : SaveResult.REMINDER_WARNING;
    }

    boolean delete(long account, long eventId) {
        EventRepository.Change change = repository.delete(account, eventId);
        return cancelPrevious(change.previousReminderId);
    }

    private boolean cancelPrevious(long id) {
        if (id == 0) {
            return true;
        }
        try {
            scheduler.cancel(id);
            return true;
        } catch (RuntimeException failure) {
            // The callback independently checks storage, so an obsolete alarm is harmless.
            return false;
        }
    }

    void restoreReminders() {
        for (Reminder reminder : repository.outstandingReminders()) {
            try {
                if (reminder.trigger <= clock.millis()) {
                    // A pending alarm can already be queued by Android. Leave it eligible
                    // while the event is active, but never resurrect a missed alarm.
                    if (reminder.eventEnd <= clock.millis() || Reminder.BLOCKED.equals(reminder.status)) {
                        repository.updateReminderStatus(reminder.id, Reminder.EXPIRED);
                    }
                } else {
                    arm(reminder);
                }
            } catch (RuntimeException failure) {
                // Keep retryable records and continue through the rest of the agenda.
            }
        }
    }

    private boolean arm(Reminder reminder) {
        if (!scheduler.canNotify()) {
            repository.updateReminderStatus(reminder.id, Reminder.BLOCKED);
            return false;
        }
        scheduler.schedule(reminder);
        if (Reminder.BLOCKED.equals(reminder.status)) {
            repository.updateReminderStatus(reminder.id, Reminder.PENDING);
        }
        return true;
    }

    void onReminderAlarm(long id) {
        Reminder reminder = repository.findReminder(id);
        if (reminder == null || !reminder.canRetry() || reminder.trigger > clock.millis()) {
            return;
        }
        if (reminder.eventEnd <= clock.millis()) {
            repository.updateReminderStatus(id, Reminder.EXPIRED);
            return;
        }
        if (!scheduler.canNotify()) {
            repository.updateReminderStatus(id, Reminder.BLOCKED);
            return;
        }
        scheduler.show(id);
        repository.updateReminderStatus(id, Reminder.SENT);
    }
}
