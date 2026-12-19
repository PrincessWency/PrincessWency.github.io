package com.example.eventtracker;

/** Versioned SQL snapshots. Identifiers below are fixed developer constants, never user input. */
final class DatabaseSchema {
    static final int VERSION = 3;
    static final String USERS = "CREATE TABLE Users (id INTEGER PRIMARY KEY AUTOINCREMENT, "
            + "username TEXT NOT NULL UNIQUE, algorithm TEXT NOT NULL, iterations INTEGER NOT NULL, "
            + "salt BLOB NOT NULL, hash BLOB NOT NULL)";
    static final String EVENT_INDEX = "CREATE INDEX Events_account_start ON Events(user_id, start_at, id)";
    static final String REMINDER_INDEX = "CREATE INDEX Reminders_status_trigger ON Reminders(status, trigger_at)";
    static final String RANGE_PREDICATE = " WHERE e.user_id = ? AND e.start_at >= ? AND e.start_at < ?";
    static final String EVENT_ORDER = " ORDER BY e.start_at, e.id";

    // Keep the published version-two layout intact for sequential upgrades from version one.
    static final String[] CREATE_V2 = {USERS, events("Events", false),
            reminders("Reminders", "Events", false), EVENT_INDEX, REMINDER_INDEX};
    static final String[] CREATE_V3 = {USERS, events("Events", true),
            reminders("Reminders", "Events", true), EVENT_INDEX, REMINDER_INDEX};
    static final String[] UPGRADE_2_TO_3 = {
            events("Events_v3", true), reminders("Reminders_v3", "Events_v3", true),
            "INSERT INTO Events_v3 SELECT id,user_id,title,start_at,end_at,zone_id,location,notes FROM Events",
            "INSERT INTO Reminders_v3 SELECT id,event_id,trigger_at,lead_minutes,status FROM Reminders",
            // Remove the old child first. Foreign-key enforcement stays enabled throughout.
            "DROP TABLE Reminders", "DROP TABLE Events",
            "ALTER TABLE Events_v3 RENAME TO Events", "ALTER TABLE Reminders_v3 RENAME TO Reminders",
            EVENT_INDEX, REMINDER_INDEX
    };

    private static String events(String table, boolean strict) {
        return "CREATE TABLE " + table + " (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER NOT NULL REFERENCES Users(id) ON DELETE CASCADE, "
                + "title TEXT NOT NULL, start_at INTEGER NOT NULL, end_at INTEGER NOT NULL, "
                + "zone_id TEXT NOT NULL, location TEXT NOT NULL, notes TEXT NOT NULL, "
                + "CHECK (end_at > start_at)"
                + (strict ? ", CHECK (length(trim(title)) > 0), CHECK (length(trim(zone_id)) > 0), "
                + "CHECK (typeof(start_at) = 'integer' AND typeof(end_at) = 'integer')" : "") + ")";
    }

    private static String reminders(String table, String parent, boolean strict) {
        return "CREATE TABLE " + table + " (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "event_id INTEGER NOT NULL UNIQUE REFERENCES " + parent + "(id) ON DELETE CASCADE, "
                + "trigger_at INTEGER NOT NULL, lead_minutes INTEGER NOT NULL "
                + "CHECK (lead_minutes IN (0, 5, 15, 30, 60)), "
                + "status TEXT NOT NULL CHECK (status IN ('pending', 'blocked', 'sent', 'expired'))"
                + (strict ? ", CHECK (typeof(trigger_at) = 'integer'), "
                + "CHECK (typeof(lead_minutes) = 'integer')" : "") + ")";
    }

    private DatabaseSchema() { }
}
