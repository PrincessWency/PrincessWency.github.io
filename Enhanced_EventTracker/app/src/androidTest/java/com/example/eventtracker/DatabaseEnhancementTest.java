package com.example.eventtracker;

import android.content.ContentValues;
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
import java.util.List;
import static org.junit.Assert.*;

/** Uses only an isolated fixture DB; never deletes EventTracker.db. */
@RunWith(AndroidJUnit4.class)
public class DatabaseEnhancementTest {
    private static final String NAME = "database-enhancement-test.db";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private DatabaseHelper helper;

    @Before public void before() { context.deleteDatabase(NAME); }
    @After public void after() {
        if (helper != null) helper.close();
        context.deleteDatabase(NAME);
    }

    @Test public void freshInstallEnforcesRelationshipsAndContentConstraints() {
        SQLiteEventRepository repository = open();
        long owner = account("owner");
        SQLiteDatabase db = helper.getWritableDatabase();
        assertEquals(3, db.getVersion());
        assertThrows(SQLiteException.class, () -> db.execSQL(eventInsert(owner, " ", "1000", "2000", "UTC")));
        assertThrows(SQLiteException.class, () -> db.execSQL(eventInsert(owner, "Title", "1000", "2000", "")));
        assertThrows(SQLiteException.class, () -> db.execSQL(eventInsert(owner, "Title", "2000", "1000", "UTC")));
        assertThrows(SQLiteException.class, () -> db.execSQL(eventInsert(owner, "Title", "1000.5", "2000", "UTC")));
        assertThrows(SQLiteException.class, () -> db.execSQL(eventInsert(99999, "Title", "1000", "2000", "UTC")));
        repository.save(owner, 0, draft("Valid", 1000, -1));
        assertEquals(1, repository.list(owner).size());
        assertTrue(foreignKeysClean(db));
    }

    @Test public void duplicateReminderBadStatusAndMissingParentAreRejected() {
        SQLiteEventRepository repository = open();
        long owner = account("owner");
        repository.save(owner, 0, draft("Reminder", 600000, 5));
        long id = repository.list(owner).get(0).id;
        SQLiteDatabase db = helper.getWritableDatabase();
        assertThrows(SQLiteException.class, () -> db.execSQL(reminderInsert(id, "pending", "300000", "5")));
        assertThrows(SQLiteException.class, () -> db.execSQL(reminderInsert(99999, "pending", "300000", "5")));
        repository.save(owner, 0, draft("No reminder", 900000, -1));
        long other = repository.list(owner).get(1).id;
        assertThrows(SQLiteException.class, () -> db.execSQL(reminderInsert(other, "unknown", "300000", "5")));
        assertThrows(SQLiteException.class, () -> db.execSQL(reminderInsert(other, "pending", "300000.5", "5")));
        assertThrows(SQLiteException.class, () -> db.execSQL(reminderInsert(other, "pending", "300000", "7")));
    }

    @Test public void rangeIsAccountScopedOrderedAndHalfOpen() {
        SQLiteEventRepository repository = open();
        long a = account("a"), b = account("b");
        repository.save(a, 0, draft("At end", 3000, -1));
        repository.save(a, 0, draft("Inside", 2000, -1));
        repository.save(a, 0, draft("At start", 1000, -1));
        repository.save(a, 0, draft("Before", 999, -1));
        repository.save(b, 0, draft("Private", 1500, -1));
        List<Event> result = repository.listStartingBetween(a, new AgendaRange(1000, 3000));
        assertEquals(2, result.size());
        assertEquals("At start", result.get(0).details.title);
        assertEquals("Inside", result.get(1).details.title);
        assertTrue(repository.listStartingBetween(a, new AgendaRange(5000, 6000)).isEmpty());
        assertEquals(1, repository.listStartingBetween(b, new AgendaRange(1000, 3000)).size());
        assertThrows(IllegalArgumentException.class, () -> repository.listStartingBetween(0, new AgendaRange(1, 2)));
    }

    @Test public void rangeQueryUsesCompositeIndexWithGeneratedData() {
        open();
        long owner = account("owner");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            for (int i = 0; i < 2000; i++) db.execSQL(eventInsert(owner, "Generated", Long.toString(i * 1000L), Long.toString(i * 1000L + 500), "UTC"));
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        boolean usesIndex = false;
        try (Cursor plan = db.rawQuery("EXPLAIN QUERY PLAN " + SQLiteEventRepository.EVENT_COLUMNS
                + DatabaseSchema.RANGE_PREDICATE + DatabaseSchema.EVENT_ORDER,
                new String[]{Long.toString(owner), "100000", "110000"})) {
            while (plan.moveToNext()) usesIndex |= plan.getString(3).contains("Events_account_start");
        }
        assertTrue("Account/start index should support this fixture query", usesIndex);
    }

    @Test public void versionTwoUpgradePreservesIdsCredentialsArchiveAndSequence() {
        createV2(false);
        SQLiteEventRepository repository = open();
        assertEquals(7, helper.authenticate("previous", "fixture-password".toCharArray()));
        Event event = repository.find(7, 12);
        assertNotNull(event);
        assertEquals("Preserved", event.details.title);
        assertEquals("blocked", repository.findReminder(22).status);
        assertEquals(3, helper.getReadableDatabase().getVersion());
        assertEquals(1, count("LegacyEvents"));
        EventRepository.Change change = repository.save(7, 0, draft("After upgrade", 800000, 5));
        assertTrue(change.currentReminder.id > 800);
        assertTrue(repository.list(7).get(1).id > 900);
        assertTrue(foreignKeysClean(helper.getReadableDatabase()));
    }

    @Test public void invalidVersionTwoDataRollsBackCompleteUpgrade() {
        createV2(true);
        helper = new DatabaseHelper(context, NAME);
        assertThrows(SQLiteException.class, () -> helper.getWritableDatabase());
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(context.getDatabasePath(NAME).getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
            assertEquals(2, db.getVersion());
            try (Cursor rows = db.rawQuery("SELECT title FROM Events WHERE id = 12", null)) {
                assertTrue(rows.moveToFirst()); assertEquals(" ", rows.getString(0));
            }
            try (Cursor rows = db.rawQuery("SELECT name FROM sqlite_master WHERE name IN ('Events_v3','Reminders_v3')", null)) {
                assertFalse(rows.moveToFirst());
            }
        }
    }

    @Test public void loginValuesAreBoundAndNewSchemaHasNoPlaintextField() {
        open();
        account("ordinary");
        assertEquals(0, helper.authenticate("ordinary' OR 1=1 --", "fixture-password".toCharArray()));
        assertEquals(0, helper.authenticate("ordinary", "wrong".toCharArray()));
        assertFalse(helper.register("ordinary", "another".toCharArray()));
        try (Cursor columns = helper.getReadableDatabase().rawQuery("PRAGMA table_info(Users)", null)) {
            while (columns.moveToNext()) assertNotEquals("password", columns.getString(1));
        }
    }

    @Test public void cascadeRemovesRemindersWhenOwnerIsDeleted() {
        SQLiteEventRepository repository = open();
        long owner = account("owner");
        long reminder = repository.save(owner, 0, draft("Owned", 600000, 5)).currentReminder.id;
        helper.getWritableDatabase().delete("Users", "id = ?", new String[]{Long.toString(owner)});
        assertTrue(repository.list(owner).isEmpty());
        assertNull(repository.findReminder(reminder));
    }

    @Test public void versionOneUpgradeChecksMultipleAccountsAndLegacyRows() {
        try (SQLiteDatabase db = context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null)) {
            db.execSQL("CREATE TABLE Users (id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT UNIQUE, password TEXT)");
            db.execSQL("CREATE TABLE Events (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, date TEXT, time TEXT, location TEXT, notes TEXT)");
            db.execSQL("INSERT INTO Users VALUES(7,'first','fixture-password'),(9,'second','fixture-password')");
            db.execSQL("INSERT INTO Events(id,title) VALUES(5,'Unassigned one'),(8,'Unassigned two')");
            db.execSQL("UPDATE sqlite_sequence SET seq=50 WHERE name='Users'");
            db.setVersion(1);
        }
        SQLiteEventRepository repository = open();
        assertEquals(7, helper.authenticate("first", "fixture-password".toCharArray()));
        assertEquals(9, helper.authenticate("second", "fixture-password".toCharArray()));
        assertEquals(2, count("Users"));
        assertEquals(2, count("LegacyEvents"));
        assertTrue(repository.list(7).isEmpty());
        assertTrue(repository.list(9).isEmpty());
        assertTrue(account("new") > 50);
    }

    @Test public void emptyVersionTwoUpgradeRemainsWritable() {
        createV2(false);
        try (SQLiteDatabase db = context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null)) {
            db.setForeignKeyConstraintsEnabled(true);
            db.execSQL("DELETE FROM Events");
        }
        SQLiteEventRepository repository = open();
        assertTrue(repository.list(7).isEmpty());
        EventRepository.Change change = repository.save(7, 0, draft("First after migration", 900000, 5));
        assertTrue(change.currentReminder.id > 800);
        assertTrue(repository.list(7).get(0).id > 900);
    }

    private SQLiteEventRepository open() { helper = new DatabaseHelper(context, NAME); return new SQLiteEventRepository(helper); }
    private long account(String name) {
        assertTrue(helper.register(name, "fixture-password".toCharArray()));
        return helper.authenticate(name, "fixture-password".toCharArray());
    }
    private EventDraft draft(String title, long start, int lead) { return new EventDraft(title, start, start + 500, "UTC", "", "", lead); }
    private long count(String table) {
        try (Cursor row = helper.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + table, null)) { row.moveToFirst(); return row.getLong(0); }
    }
    private boolean foreignKeysClean(SQLiteDatabase db) {
        try (Cursor rows = db.rawQuery("PRAGMA foreign_key_check", null)) { return !rows.moveToFirst(); }
    }
    private String eventInsert(long owner, String title, String start, String end, String zone) {
        // All arguments are fixed/generated test fixtures, not application query construction.
        return "INSERT INTO Events(user_id,title,start_at,end_at,zone_id,location,notes) VALUES (" + owner + ",'" + title + "'," + start + "," + end + ",'" + zone + "','','')";
    }
    private String reminderInsert(long id, String status, String trigger, String lead) {
        return "INSERT INTO Reminders(event_id,trigger_at,lead_minutes,status) VALUES (" + id + "," + trigger + "," + lead + ",'" + status + "')";
    }
    private void createV2(boolean invalidTitle) {
        try (SQLiteDatabase db = context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null)) {
            db.setForeignKeyConstraintsEnabled(true);
            for (String sql : DatabaseSchema.CREATE_V2) db.execSQL(sql);
            PasswordCredentials credentials = PasswordCredentials.create("fixture-password".toCharArray(), true);
            ContentValues user = new ContentValues();
            user.put("id", 7); user.put("username", "previous"); user.put("algorithm", credentials.algorithm);
            user.put("iterations", credentials.iterations); user.put("salt", credentials.salt); user.put("hash", credentials.hash);
            db.insertOrThrow("Users", null, user);
            db.execSQL("INSERT INTO Events VALUES (12,7,?,600000,700000,'UTC','','')", new Object[]{invalidTitle ? " " : "Preserved"});
            db.execSQL("INSERT INTO Reminders VALUES (22,12,300000,5,'blocked')");
            db.execSQL("UPDATE sqlite_sequence SET seq=900 WHERE name='Events'");
            db.execSQL("UPDATE sqlite_sequence SET seq=800 WHERE name='Reminders'");
            db.execSQL("CREATE TABLE LegacyEvents (id INTEGER PRIMARY KEY, title TEXT)");
            db.execSQL("INSERT INTO LegacyEvents VALUES (1,'Unassigned')");
            db.setVersion(2);
        }
    }
}
