package com.example.eventtracker;

import org.junit.Before;
import org.junit.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class EventServiceTest {
    private static final long NOW = 1_000_000L;
    private static final long ACCOUNT = 4;
    private final List<String> actions = new ArrayList<>();
    private final FakeRepository repository = new FakeRepository();
    private final FakeScheduler scheduler = new FakeScheduler();
    private final EventService service = new EventService(repository, scheduler,
            Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC));

    @Before
    public void setUp() {
        repository.savedReminder = new Reminder(21, NOW + 120_000, NOW + 360_000, Reminder.PENDING);
    }

    @Test
    public void savesBeforeScheduling() {
        assertEquals(EventService.SaveResult.SAVED, service.save(ACCOUNT, 0, validDraft(5), false));
        assertEquals(List.of("save", "schedule 21"), actions);
        assertEquals(ACCOUNT, repository.lastAccount);
    }

    @Test
    public void savingWithoutReminderDoesNotAskScheduler() {
        repository.savedReminder = null;
        assertEquals(EventService.SaveResult.SAVED,
                service.save(ACCOUNT, 0, validDraft(EventDraft.NO_REMINDER), false));
        assertEquals(List.of("save"), actions);
    }

    @Test
    public void storageFailureDoesNotScheduleAnAlarm() {
        repository.failSave = true;
        assertThrows(IllegalStateException.class, () -> service.save(ACCOUNT, 0, validDraft(5), false));
        assertEquals(List.of("save"), actions);
    }

    @Test
    public void deniedNotificationLeavesEventSavedAndMarksReminderBlocked() {
        scheduler.allowed = false;
        assertEquals(EventService.SaveResult.REMINDER_BLOCKED, service.save(ACCOUNT, 0, validDraft(5), false));
        assertEquals(List.of("save", "blocked 21"), actions);
    }

    @Test
    public void schedulerFailureReturnsSavedWithWarning() {
        scheduler.failSchedule = true;
        assertEquals(EventService.SaveResult.REMINDER_WARNING, service.save(ACCOUNT, 0, validDraft(5), false));
        assertEquals(List.of("save", "schedule 21"), actions);
    }

    @Test
    public void editCancelsOldAlarmAfterStorageCommits() {
        repository.existing = new Event(10, validDraft(5), Reminder.PENDING);
        repository.oldReminder = 20;
        assertEquals(EventService.SaveResult.SAVED, service.save(ACCOUNT, 10, validDraft(5), false));
        assertEquals(List.of("save", "cancel 20", "schedule 21"), actions);
    }

    @Test
    public void deleteCommitsBeforeCancellingTheAlarm() {
        repository.oldReminder = 20;
        assertTrue(service.delete(ACCOUNT, 10));
        assertEquals(List.of("delete", "cancel 20"), actions);
    }

    @Test
    public void missingOrOutOfScopeEventCannotBeEdited() {
        assertThrows(IllegalArgumentException.class, () -> service.save(ACCOUNT, 50, validDraft(5), false));
        assertTrue(actions.isEmpty());
        assertEquals(ACCOUNT, repository.lastAccount);
    }

    @Test
    public void conflictRequiresConfirmationBeforeSaving() {
        repository.overlap = true;
        assertEquals(EventService.SaveResult.CONFLICT, service.save(ACCOUNT, 0, validDraft(5), false));
        assertTrue(actions.isEmpty());
        assertEquals(EventService.SaveResult.SAVED, service.save(ACCOUNT, 0, validDraft(5), true));
    }

    @Test
    public void invalidDurationOrPastReminderIsRejected() {
        EventDraft backwards = new EventDraft("Weekly review", NOW + 500, NOW, "UTC", "", "", 0);
        EventDraft past = new EventDraft("Weekly review", NOW + 500, NOW + 600, "UTC", "", "", 5);
        assertThrows(IllegalArgumentException.class, () -> service.save(ACCOUNT, 0, backwards, false));
        assertThrows(IllegalArgumentException.class, () -> service.save(ACCOUNT, 0, past, false));
        assertTrue(actions.isEmpty());
    }

    @Test
    public void staleOrEarlyCallbacksDoNothing() {
        service.onReminderAlarm(99);
        repository.callback = new Reminder(21, NOW + 1, NOW + 1000, Reminder.PENDING);
        service.onReminderAlarm(21);
        assertTrue(actions.isEmpty());
    }

    @Test
    public void dueReminderShowsOnceAndExpiredReminderDoesNotShow() {
        repository.callback = new Reminder(21, NOW - 1, NOW + 1000, Reminder.PENDING);
        service.onReminderAlarm(21);
        service.onReminderAlarm(21);
        repository.callback = new Reminder(22, NOW - 1000, NOW - 1, Reminder.PENDING);
        service.onReminderAlarm(22);
        assertEquals(List.of("show 21", "sent 21", "expired 22"), actions);
    }

    @Test
    public void restoreRetriesFutureReminderAfterPermissionReturns() {
        repository.outstanding = List.of(
                new Reminder(31, NOW + 1000, NOW + 2000, Reminder.BLOCKED),
                new Reminder(32, NOW - 5000, NOW - 1000, Reminder.PENDING));
        service.restoreReminders();
        assertEquals(List.of("schedule 31", "pending 31", "expired 32"), actions);
    }

    @Test
    public void rejectsSkippedDaylightSavingTime() {
        ZoneId newYork = ZoneId.of("America/New_York");
        assertThrows(IllegalArgumentException.class,
                () -> EventTimes.toMillis(LocalDateTime.of(2026, 3, 8, 2, 30), newYork));
        assertEquals(Instant.parse("2026-11-01T05:30:00Z").toEpochMilli(),
                EventTimes.toMillis(LocalDateTime.of(2026, 11, 1, 1, 30), newYork));
    }

    @Test
    public void signOutDropsTheActiveAccount() {
        AccountSession session = new AccountSession();
        assertThrows(IllegalArgumentException.class, () -> session.begin(0));
        session.begin(ACCOUNT);
        assertEquals(ACCOUNT, session.currentAccount());
        session.end();
        assertEquals(0, session.currentAccount());
    }

    @Test
    public void passwordHashesUseDifferentSaltsAndRejectWrongPassword() {
        char[] password = "demo-password".toCharArray();
        PasswordCredentials first = PasswordCredentials.create(password, true);
        PasswordCredentials second = PasswordCredentials.create(password, true);
        assertFalse(java.util.Arrays.equals(first.salt, second.salt));
        assertFalse(java.util.Arrays.equals(first.hash, second.hash));
        assertTrue(first.matches(password));
        assertFalse(first.matches("wrong".toCharArray()));
    }

    private static EventDraft validDraft(int lead) {
        return new EventDraft("Weekly review", NOW + 420_000, NOW + 600_000, "UTC", "", "", lead);
    }

    @Test
    public void wholeScheduleCheckUsesTheRequestedAccountWithoutWritingOrScheduling() {
        repository.agenda = List.of(
                new Event(1, validDraft(-1), null), new Event(2, validDraft(-1), null));
        EventService.ScheduleCheck result = service.checkSchedule(ACCOUNT);
        assertEquals(ACCOUNT, repository.lastAccount);
        assertEquals(2, result.eventCount);
        assertTrue(result.hasConflict());
        assertEquals(1, result.first.id);
        assertEquals(2, result.second.id);
        assertTrue(actions.isEmpty());
    }

    @Test
    public void wholeScheduleCheckHandlesEmptyAndBackToBackAgendas() {
        assertFalse(service.checkSchedule(ACCOUNT).hasConflict());
        repository.agenda = List.of(
                new Event(1, new EventDraft("First", 0, 10, "UTC", "", "", -1), null),
                new Event(2, new EventDraft("Second", 10, 20, "UTC", "", "", -1), null));
        EventService.ScheduleCheck result = service.checkSchedule(ACCOUNT);
        assertEquals(2, result.eventCount);
        assertFalse(result.hasConflict());
    }

    @Test
    public void wholeScheduleCheckRejectsInvalidAccountBeforeReading() {
        assertThrows(IllegalArgumentException.class, () -> service.checkSchedule(0));
        assertThrows(IllegalArgumentException.class, () -> service.checkSchedule(-1));
        assertEquals(0, repository.lastAccount);
    }

    @Test
    public void wholeScheduleCheckSeesReplacedSavedEdits() {
        repository.agenda = List.of(new Event(1, new EventDraft("Only", 0, 10, "UTC", "", "", -1), null));
        assertFalse(service.checkSchedule(ACCOUNT).hasConflict());
        repository.agenda = List.of(new Event(1, new EventDraft("Only edited", 2, 12, "UTC", "", "", -1), null));
        assertEquals(1, service.checkSchedule(ACCOUNT).eventCount);
        assertFalse(service.checkSchedule(ACCOUNT).hasConflict());
    }

    @Test
    public void nextSevenDaysUsesFixedClockAccountAndStartTimeBounds() {
        long until = NOW + AgendaRange.SEVEN_DAYS_MILLIS;
        repository.agenda = List.of(
                new Event(1, new EventDraft("Before", NOW - 1, NOW + 1, "UTC", "", "", -1), null),
                new Event(2, new EventDraft("At start", NOW, NOW + 1, "UTC", "", "", -1), null),
                new Event(3, new EventDraft("Inside", until - 1, until + 1, "UTC", "", "", -1), null),
                new Event(4, new EventDraft("At end", until, until + 1, "UTC", "", "", -1), null));
        List<Event> result = service.listNextSevenDays(ACCOUNT);
        assertEquals(ACCOUNT, repository.lastAccount);
        assertEquals(2, result.size());
        assertEquals(2, result.get(0).id);
        assertEquals(3, result.get(1).id);
        assertTrue(actions.isEmpty());
    }

    @Test
    public void nextSevenDaysRejectsMissingAccountBeforeReading() {
        assertThrows(IllegalArgumentException.class, () -> service.listNextSevenDays(0));
        assertEquals(0, repository.lastAccount);
    }

    private final class FakeRepository implements EventRepository {
        boolean failSave;
        boolean overlap;
        long lastAccount;
        long oldReminder;
        Event existing;
        Reminder savedReminder;
        Reminder callback;
        List<Reminder> outstanding = Collections.emptyList();
        List<Event> agenda = Collections.emptyList();

        @Override public List<Event> list(long account) { lastAccount = account; return agenda; }
        @Override public List<Event> listStartingBetween(long account, AgendaRange range) {
            lastAccount = account;
            List<Event> result = new ArrayList<>();
            for (Event event : agenda) if (range.includes(event.details.start)) result.add(event);
            return result;
        }
        @Override public Event find(long account, long id) { lastAccount = account; return existing; }
        @Override public boolean hasOverlap(long account, long id, long start, long end) { return overlap; }
        @Override public Change save(long account, long id, EventDraft draft) {
            lastAccount = account;
            actions.add("save");
            if (failSave) {
                throw new IllegalStateException("Storage is unavailable");
            }
            return new Change(oldReminder, savedReminder);
        }
        @Override public Change delete(long account, long id) {
            actions.add("delete");
            return new Change(oldReminder, null);
        }
        @Override public Reminder findReminder(long id) { return callback != null && callback.id == id ? callback : null; }
        @Override public List<Reminder> outstandingReminders() { return outstanding; }
        @Override public void updateReminderStatus(long id, String status) {
            actions.add(status + " " + id);
            if (callback != null && callback.id == id) {
                callback = new Reminder(id, callback.trigger, callback.eventEnd, status);
            }
        }
    }

    private final class FakeScheduler implements ReminderScheduler {
        boolean allowed = true;
        boolean failSchedule;

        @Override public boolean canNotify() { return allowed; }
        @Override public void schedule(Reminder reminder) {
            actions.add("schedule " + reminder.id);
            if (failSchedule) {
                throw new IllegalStateException("Scheduler is unavailable");
            }
        }
        @Override public void cancel(long id) { actions.add("cancel " + id); }
        @Override public void show(long id) { actions.add("show " + id); }
    }
}
