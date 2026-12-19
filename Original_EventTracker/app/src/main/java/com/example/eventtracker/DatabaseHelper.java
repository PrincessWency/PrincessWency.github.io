package com.example.eventtracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;

/******************************************************************************
 //DatabaseHelper
 *
 //This class manages the application's SQLite database.
 //It creates the database, stores user accounts, and stores event information.
 ******************************************************************************/
public class DatabaseHelper extends SQLiteOpenHelper {

    // Database Information
    private static final String DATABASE_NAME = "EventTracker.db";
    private static final int DATABASE_VERSION = 1;

    // Users Table
    private static final String TABLE_USERS = "Users";
    private static final String USER_ID = "id";
    private static final String USERNAME = "username";
    private static final String PASSWORD = "password";

    // Events Table
    private static final String TABLE_EVENTS = "Events";
    private static final String EVENT_ID = "id";
    private static final String TITLE = "title";
    private static final String DATE = "date";
    private static final String TIME = "time";
    private static final String LOCATION = "location";
    private static final String NOTES = "notes";

    /**************************************************************************
     //Constructor
     **************************************************************************/
    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    /**************************************************************************
     //Creates the database tables.
     **************************************************************************/
    @Override
    public void onCreate(SQLiteDatabase db) {

        String createUsersTable =
                "CREATE TABLE " + TABLE_USERS + " (" +
                        USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        USERNAME + " TEXT UNIQUE, " +
                        PASSWORD + " TEXT)";

        String createEventsTable =
                "CREATE TABLE " + TABLE_EVENTS + " (" +
                        EVENT_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        TITLE + " TEXT, " +
                        DATE + " TEXT, " +
                        TIME + " TEXT, " +
                        LOCATION + " TEXT, " +
                        NOTES + " TEXT)";

        db.execSQL(createUsersTable);
        db.execSQL(createEventsTable);
    }

    /**************************************************************************
     //Recreates the database if the version number changes.
     **************************************************************************/
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {

        db.execSQL("DROP TABLE IF EXISTS " + TABLE_USERS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_EVENTS);

        onCreate(db);
    }

    /**************************************************************************
     //Adds a new user account to the Users table.
     *
     //Returns:
     //true  = account created successfully
     //false = account could not be created
     **************************************************************************/
    public boolean addUser(String username, String password) {

        SQLiteDatabase db = this.getWritableDatabase();

        ContentValues values = new ContentValues();
        values.put(USERNAME, username);
        values.put(PASSWORD, password);

        long result = db.insert(TABLE_USERS, null, values);

        return result != -1;
    }

    /**************************************************************************
     //Checks whether the username and password match a saved account.
     *
     //Returns:
     //true  = valid login
     //false = invalid login
     **************************************************************************/

    /**************************************************************************
     * Checks whether the username and password match a saved account.
     *
     * Returns:
     * true  = valid login
     * false = invalid login
     **************************************************************************/
    public boolean checkUser(String username, String password) {

        SQLiteDatabase db = this.getReadableDatabase();

        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_USERS +
                        " WHERE " + USERNAME + "=? AND " + PASSWORD + "=?",
                new String[]{username, password});

        boolean exists = cursor.getCount() > 0;

        cursor.close();

        return exists;
    }

    /**************************************************************************
     * Adds a new event to the Events table.
     **************************************************************************/
    public boolean addEvent(String title, String date, String time,
                            String location, String notes) {

        SQLiteDatabase db = this.getWritableDatabase();

        ContentValues values = new ContentValues();
        values.put(TITLE, title);
        values.put(DATE, date);
        values.put(TIME, time);
        values.put(LOCATION, location);
        values.put(NOTES, notes);

        long result = db.insert(TABLE_EVENTS, null, values);

        return result != -1;
    }

    /**************************************************************************
     * Returns all saved events from the Events table.
     **************************************************************************/
    public ArrayList<Event> getAllEvents() {

        ArrayList<Event> events = new ArrayList<>();

        SQLiteDatabase db = this.getReadableDatabase();

        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_EVENTS,
                null);

        if (cursor.moveToFirst()) {

            do {

                Event event = new Event(
                        cursor.getInt(cursor.getColumnIndexOrThrow(EVENT_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TITLE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(DATE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TIME)),
                        cursor.getString(cursor.getColumnIndexOrThrow(LOCATION)),
                        cursor.getString(cursor.getColumnIndexOrThrow(NOTES))
                );

                events.add(event);

            } while (cursor.moveToNext());
        }

        cursor.close();

        return events;
    }

    /**************************************************************************
     * Deletes an event from the database.
     **************************************************************************/
    public void deleteEvent(int id) {

        SQLiteDatabase db = this.getWritableDatabase();

        db.delete(
                TABLE_EVENTS,
                EVENT_ID + "=?",
                new String[]{String.valueOf(id)});
    }

    /**************************************************************************
     * Updates an existing event.
     **************************************************************************/
    public boolean updateEvent(Event event) {

        SQLiteDatabase db = this.getWritableDatabase();

        ContentValues values = new ContentValues();

        values.put(TITLE, event.getTitle());
        values.put(DATE, event.getDate());
        values.put(TIME, event.getTime());
        values.put(LOCATION, event.getLocation());
        values.put(NOTES, event.getNotes());

        int rows = db.update(
                TABLE_EVENTS,
                values,
                EVENT_ID + "=?",
                new String[]{String.valueOf(event.getId())});

        return rows > 0;
    }
}