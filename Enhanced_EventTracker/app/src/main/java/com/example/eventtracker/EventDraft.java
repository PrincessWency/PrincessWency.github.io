package com.example.eventtracker;

import java.time.ZoneId;

final class EventDraft {
    static final int NO_REMINDER = -1;
    static final int[] LEAD_MINUTES = {NO_REMINDER, 0, 5, 15, 30, 60};

    final String title;
    final long start;
    final long end;
    final String zone;
    final String location;
    final String notes;
    final int leadMinutes;

    EventDraft(String title, long start, long end, String zone, String location, String notes,
               int leadMinutes) {
        this.title = title.trim();
        this.start = start;
        this.end = end;
        this.zone = zone;
        this.location = location.trim();
        this.notes = notes.trim();
        this.leadMinutes = leadMinutes;
    }

    long reminderTime() {
        return Math.subtractExact(start, leadMinutes * 60_000L);
    }

    void validate() {
        if (title.isEmpty()) {
            throw new IllegalArgumentException("Enter an event title.");
        }
        if (end <= start) {
            throw new IllegalArgumentException("The event must end after it starts.");
        }
        ZoneId.of(zone);
        for (int option : LEAD_MINUTES) {
            if (option == leadMinutes) {
                return;
            }
        }
        throw new IllegalArgumentException("Choose one of the reminder options.");
    }
}
