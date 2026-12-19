package com.example.eventtracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteStatement;
import android.os.Build;

import java.util.Arrays;

final class DatabaseHelper extends SQLiteOpenHelper {
    DatabaseHelper(Context context) {
        this(context, "EventTracker.db");
    }

    DatabaseHelper(Context context, String name) {
        super(context, name, null, DatabaseSchema.VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
        try (SQLiteStatement setting = db.compileStatement("PRAGMA secure_delete = ON")) {
            setting.simpleQueryForLong();
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        execute(db, DatabaseSchema.CREATE_V3);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (newVersion != DatabaseSchema.VERSION || oldVersion < 1 || oldVersion > 2) {
            throw new IllegalStateException("Unsupported database upgrade.");
        }
        // SQLiteOpenHelper owns one transaction for the complete upgrade chain.
        if (oldVersion == 1) migrateOneToTwo(db);
        migrateTwoToThree(db);
    }

    private static void execute(SQLiteDatabase db, String[] statements) {
        for (String sql : statements) db.execSQL(sql);
    }

    private void migrateOneToTwo(SQLiteDatabase db) {
        long usersBefore = count(db, "Users");
        long eventsBefore = count(db, "Events");
        long userSequence = sequence(db, "Users");
        db.execSQL("ALTER TABLE Users RENAME TO PreviousUsers");
        db.execSQL("ALTER TABLE Events RENAME TO LegacyEvents");
        execute(db, DatabaseSchema.CREATE_V2);
        try (Cursor users = db.rawQuery("SELECT id, username, password FROM PreviousUsers", null)) {
            while (users.moveToNext()) {
                char[] password = users.getString(2).toCharArray();
                try {
                    ContentValues values = credentialValues(users.getString(1), password);
                    values.put("id", users.getLong(0));
                    db.insertOrThrow("Users", null, values);
                } finally {
                    Arrays.fill(password, '\0');
                }
            }
        }
        requireCount(db, "Users", usersBefore);
        requireCount(db, "LegacyEvents", eventsBefore);
        preserveSequence(db, "Users", userSequence);
        db.execSQL("DROP TABLE PreviousUsers");
    }

    private static void migrateTwoToThree(SQLiteDatabase db) {
        long usersBefore = count(db, "Users");
        long eventsBefore = count(db, "Events");
        long remindersBefore = count(db, "Reminders");
        long eventSequence = sequence(db, "Events");
        long reminderSequence = sequence(db, "Reminders");
        verifyForeignKeys(db);
        execute(db, DatabaseSchema.UPGRADE_2_TO_3);
        requireCount(db, "Users", usersBefore);
        requireCount(db, "Events", eventsBefore);
        requireCount(db, "Reminders", remindersBefore);
        // Preserve deleted high IDs as well as live IDs; obsolete alarms must not find reused IDs.
        preserveSequence(db, "Events", eventSequence);
        preserveSequence(db, "Reminders", reminderSequence);
        verifyForeignKeys(db);
    }

    private static long count(SQLiteDatabase db, String table) {
        try (Cursor row = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
            row.moveToFirst();
            return row.getLong(0);
        }
    }

    private static void requireCount(SQLiteDatabase db, String table, long expected) {
        if (count(db, table) != expected) throw new IllegalStateException("Migration row-count mismatch.");
    }

    private static long sequence(SQLiteDatabase db, String table) {
        try (Cursor row = db.rawQuery("SELECT seq FROM sqlite_sequence WHERE name = ?", new String[]{table})) {
            return row.moveToFirst() ? row.getLong(0) : 0;
        }
    }

    private static void preserveSequence(SQLiteDatabase db, String table, long previous) {
        long value = Math.max(previous, sequence(db, table));
        ContentValues values = new ContentValues();
        values.put("seq", value);
        if (db.update("sqlite_sequence", values, "name = ?", new String[]{table}) == 0) {
            values.put("name", table);
            db.insertOrThrow("sqlite_sequence", null, values);
        }
    }

    private static void verifyForeignKeys(SQLiteDatabase db) {
        try (Cursor violations = db.rawQuery("PRAGMA foreign_key_check", null)) {
            if (violations.moveToFirst()) throw new IllegalStateException("Migration found an invalid relationship.");
        }
    }

    boolean register(String username, char[] password) {
        SQLiteDatabase db = getWritableDatabase();
        return db.insertWithOnConflict("Users", null, credentialValues(username, password),
                SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    long authenticate(String username, char[] password) {
        try (Cursor user = getReadableDatabase().query("Users",
                new String[]{"id", "algorithm", "iterations", "salt", "hash"},
                "username = ?", new String[]{username}, null, null, null)) {
            if (!user.moveToFirst()) {
                return 0;
            }
            PasswordCredentials credentials = new PasswordCredentials(user.getString(1), user.getInt(2),
                    user.getBlob(3), user.getBlob(4));
            return credentials.matches(password) ? user.getLong(0) : 0;
        }
    }

    private static ContentValues credentialValues(String username, char[] password) {
        PasswordCredentials credentials = PasswordCredentials.create(password, Build.VERSION.SDK_INT >= 26);
        ContentValues values = new ContentValues();
        values.put("username", username);
        values.put("algorithm", credentials.algorithm);
        values.put("iterations", credentials.iterations);
        values.put("salt", credentials.salt);
        values.put("hash", credentials.hash);
        return values;
    }
}
