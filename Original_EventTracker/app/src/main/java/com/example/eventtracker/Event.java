package com.example.eventtracker;

import java.io.Serializable;

/******************************************************************************
 * Event
 *
 * Represents one event stored in the SQLite database.
 ******************************************************************************/
public class Event implements Serializable {

    private int id;
    private String title;
    private String date;
    private String time;
    private String location;
    private String notes;

    public Event(int id,
                 String title,
                 String date,
                 String time,
                 String location,
                 String notes) {

        this.id = id;
        this.title = title;
        this.date = date;
        this.time = time;
        this.location = location;
        this.notes = notes;
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDate() {
        return date;
    }

    public String getTime() {
        return time;
    }

    public String getLocation() {
        return location;
    }

    public String getNotes() {
        return notes;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}