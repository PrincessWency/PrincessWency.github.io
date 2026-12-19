package com.example.eventtracker;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

final class SQLiteEventRepository implements EventRepository {
    static final String EVENT_COLUMNS = "SELECT e.id, e.title, e.start_at, e.end_at, "
            + "e.zone_id, e.location, e.notes, r.lead_minutes, r.status "
            + "FROM Events e LEFT JOIN Reminders r ON r.event_id = e.id";
    private static final String REMINDER_COLUMNS = "SELECT r.id, r.trigger_at, e.end_at, r.status "
            + "FROM Reminders r JOIN Events e ON e.id = r.event_id";
    private static final String OWNER_AND_ID = "user_id = ? AND id = ?";

    private final DatabaseHelper database;

    SQLiteEventRepository(DatabaseHelper database) {
        this.database = database;
    }

    @Override
    public List<Event> list(long account) {
        requireAccount(account);
        List<Event> events = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(
                EVENT_COLUMNS + " WHERE e.user_id = ? ORDER BY e.start_at, e.id", args(account))) {
            while (rows.moveToNext()) {
                events.add(readEvent(rows));
            }
        }
        return events;
    }

    @Override
    public List<Event> listStartingBetween(long account, AgendaRange range) {
        requireAccount(account);
        if (range == null) throw new IllegalArgumentException("Choose an agenda range.");
        List<Event> events = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(EVENT_COLUMNS
                + DatabaseSchema.RANGE_PREDICATE + DatabaseSchema.EVENT_ORDER,
                args(account, range.from, range.to))) {
            while (rows.moveToNext()) events.add(readEvent(rows));
        }
        return events;
    }

    @Override
    public Event find(long account, long eventId) {
        requireAccount(account);
        try (Cursor row = database.getReadableDatabase().rawQuery(
                EVENT_COLUMNS + " WHERE e.user_id = ? AND e.id = ?", args(account, eventId))) {
            return row.moveToFirst() ? readEvent(row) : null;
        }
    }

    @Override
    public boolean hasOverlap(long account, long eventId, long start, long end) {
        requireAccount(account);
        try (Cursor row = database.getReadableDatabase().rawQuery(
                "SELECT 1 FROM Events WHERE user_id = ? AND id <> ? "
                        + "AND start_at < ? AND end_at > ? LIMIT 1", args(account, eventId, end, start))) {
            return row.moveToFirst();
        }
    }

    @Override
    public Change save(long account, long eventId, EventDraft draft) {
        requireAccount(account);
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("user_id", account);
            values.put("title", draft.title);
            values.put("start_at", draft.start);
            values.put("end_at", draft.end);
            values.put("zone_id", draft.zone);
            values.put("location", draft.location);
            values.put("notes", draft.notes);
            long previous = 0;
            if (eventId == 0) {
                eventId = db.insertOrThrow("Events", null, values);
            } else {
                requireChanged(db.update("Events", values, OWNER_AND_ID, args(account, eventId)));
                previous = reminderId(db, eventId);
                db.delete("Reminders", "event_id = ?", args(eventId));
            }

            Reminder current = null;
            if (draft.leadMinutes != EventDraft.NO_REMINDER) {
                ContentValues reminder = new ContentValues();
                reminder.put("event_id", eventId);
                reminder.put("trigger_at", draft.reminderTime());
                reminder.put("lead_minutes", draft.leadMinutes);
                reminder.put("status", Reminder.PENDING);
                long newId = db.insertOrThrow("Reminders", null, reminder);
                current = new Reminder(newId, draft.reminderTime(), draft.end, Reminder.PENDING);
            }
            db.setTransactionSuccessful();
            return new Change(previous, current);
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public Change delete(long account, long eventId) {
        requireAccount(account);
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            long previous = reminderId(db, eventId);
            requireChanged(db.delete("Events", OWNER_AND_ID, args(account, eventId)));
            db.setTransactionSuccessful();
            return new Change(previous, null);
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public Reminder findReminder(long id) {
        try (Cursor row = database.getReadableDatabase().rawQuery(
                REMINDER_COLUMNS + " WHERE r.id = ?", args(id))) {
            return row.moveToFirst() ? readReminder(row) : null;
        }
    }

    @Override
    public List<Reminder> outstandingReminders() {
        List<Reminder> reminders = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(REMINDER_COLUMNS
                + " WHERE r.status IN (?, ?) ORDER BY r.trigger_at",
                new String[]{Reminder.PENDING, Reminder.BLOCKED})) {
            while (rows.moveToNext()) {
                reminders.add(readReminder(rows));
            }
        }
        return reminders;
    }

    @Override
    public void updateReminderStatus(long id, String status) {
        ContentValues values = new ContentValues();
        values.put("status", status);
        database.getWritableDatabase().update("Reminders", values, "id = ?", args(id));
    }

    private static Event readEvent(Cursor row) {
        EventDraft draft = new EventDraft(row.getString(1), row.getLong(2), row.getLong(3),
                row.getString(4), row.getString(5), row.getString(6),
                row.isNull(7) ? EventDraft.NO_REMINDER : row.getInt(7));
        return new Event(row.getLong(0), draft, row.getString(8));
    }

    private static Reminder readReminder(Cursor row) {
        return new Reminder(row.getLong(0), row.getLong(1), row.getLong(2), row.getString(3));
    }

    private static long reminderId(SQLiteDatabase db, long event) {
        try (Cursor row = db.query("Reminders", new String[]{"id"}, "event_id = ?",
                args(event), null, null, null)) {
            return row.moveToFirst() ? row.getLong(0) : 0;
        }
    }

    private static void requireChanged(int count) {
        if (count != 1) {
            throw new IllegalArgumentException("This event is unavailable.");
        }
    }

    private static void requireAccount(long account) {
        if (account <= 0) throw new IllegalArgumentException("Please sign in again.");
    }

    private static String[] args(long... values) {
        String[] text = new String[values.length];
        for (int index = 0; index < values.length; index++) {
            text[index] = Long.toString(values[index]);
        }
        return text;
    }
}
