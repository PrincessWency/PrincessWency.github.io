package com.example.eventtracker;

final class Event {
    final long id;
    final EventDraft details;
    final String reminderStatus;

    Event(long id, EventDraft details, String reminderStatus) {
        this.id = id;
        this.details = details;
        this.reminderStatus = reminderStatus;
    }
}
