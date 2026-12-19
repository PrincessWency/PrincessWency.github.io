package com.example.eventtracker;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class EventRepositoryTest {
    private static final String DB_NAME = "milestone-test.db";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private DatabaseHelper helper;

    @Before
    public void removePreviousTestDatabase() {
        context.deleteDatabase(DB_NAME);
    }

    @After
    public void close() {
        if (helper != null) {
            helper.close();
        }
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void eventsArePrivateAndTouchingTimesDoNotOverlap() {
        SQLiteEventRepository repository = openFresh();
        long first = account("first");
        long second = account("second");
        repository.save(first, 0, draft("Personal event", 1000, 3000, -1));
        long eventId = repository.list(first).get(0).id;
        assertTrue(repository.hasOverlap(first, 0, 2000, 3500));
        assertFalse(repository.hasOverlap(first, 0, 3000, 5000));
        assertFalse(repository.hasOverlap(first, eventId, 2000, 3500));
        assertFalse(repository.hasOverlap(second, 0, 2000, 3500));
        assertTrue(repository.list(second).isEmpty());
        assertNull(repository.find(second, eventId));
        assertThrows(IllegalArgumentException.class, () -> repository.delete(second, eventId));
        assertThrows(IllegalArgumentException.class,
                () -> repository.save(second, eventId, draft("Changed", 2000, 4000, -1)));
        assertEquals("Personal event", repository.find(first, eventId).details.title);
    }

    @Test
    public void failedReminderWriteRollsBackEventAndReminder() {
        SQLiteEventRepository repository = openFresh();
        long owner = account("owner");
        long oldReminder = repository.save(owner, 0, draft("Before edit", 600_000, 900_000, 5))
                .currentReminder.id;
        long eventId = repository.list(owner).get(0).id;
        helper.getWritableDatabase().execSQL("CREATE TRIGGER reject_new_reminder BEFORE INSERT ON Reminders "
                + "BEGIN SELECT RAISE(ABORT, 'test failure'); END");
        assertThrows(SQLiteException.class,
                () -> repository.save(owner, eventId, draft("After edit", 800_000, 900_000, 5)));
        assertEquals("Before edit", repository.find(owner, eventId).details.title);
        assertNotNull(repository.findReminder(oldReminder));
        assertEquals(oldReminder, repository.delete(owner, eventId).previousReminderId);
        assertNull(repository.findReminder(oldReminder));
    }

    @Test
    public void upgradePreservesAccountAndUnassignedLegacyEvent() {
        createLegacy("legacy-user");
        helper = new DatabaseHelper(context, DB_NAME);
        SQLiteEventRepository repository = new SQLiteEventRepository(helper);
        assertEquals(7, helper.authenticate("legacy-user", "old-example".toCharArray()));
        assertEquals(0, helper.authenticate("legacy-user", "wrong".toCharArray()));
        assertTrue(repository.list(7).isEmpty());
        try (Cursor row = helper.getReadableDatabase().rawQuery("SELECT title FROM LegacyEvents", null)) {
            assertTrue(row.moveToFirst());
            assertEquals("Original event", row.getString(0));
        }
        try (Cursor columns = helper.getReadableDatabase().rawQuery("PRAGMA table_info(Users)", null)) {
            while (columns.moveToNext()) {
                assertNotEquals("password", columns.getString(1));
            }
        }
    }

    @Test
    public void invalidLegacyRowRollsBackMigration() {
        createLegacy(null);
        helper = new DatabaseHelper(context, DB_NAME);
        assertThrows(SQLiteException.class, () -> helper.getWritableDatabase());
        try (SQLiteDatabase old = SQLiteDatabase.openDatabase(context.getDatabasePath(DB_NAME).getPath(),
                null, SQLiteDatabase.OPEN_READONLY)) {
            assertEquals(1, old.getVersion());
            try (Cursor row = old.rawQuery("SELECT title FROM Events", null)) {
                assertTrue(row.moveToFirst());
                assertEquals("Original event", row.getString(0));
            }
        }
    }

    private void createLegacy(String username) {
        try (SQLiteDatabase old = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null)) {
            old.execSQL("CREATE TABLE Users (id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT UNIQUE, password TEXT)");
            old.execSQL("CREATE TABLE Events (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "title TEXT, date TEXT, time TEXT, location TEXT, notes TEXT)");
            old.execSQL("INSERT INTO Users(id,username,password) VALUES (7, ?, 'old-example')", new Object[]{username});
            old.execSQL("INSERT INTO Events(title) VALUES ('Original event')");
            old.setVersion(1);
        }
    }

    private SQLiteEventRepository openFresh() {
        helper = new DatabaseHelper(context, DB_NAME);
        return new SQLiteEventRepository(helper);
    }

    private long account(String name) {
        assertTrue(helper.register(name, "test-credential".toCharArray()));
        return helper.authenticate(name, "test-credential".toCharArray());
    }

    private EventDraft draft(String name, long start, long end, int lead) {
        return new EventDraft(name, start, end, "UTC", "", "", lead);
    }
}
