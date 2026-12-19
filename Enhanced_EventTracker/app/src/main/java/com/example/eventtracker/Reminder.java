package com.example.eventtracker;

final class Reminder {
    static final String PENDING = "pending";
    static final String BLOCKED = "blocked";
    static final String SENT = "sent";
    static final String EXPIRED = "expired";

    final long id;
    final long trigger;
    final long eventEnd;
    final String status;

    Reminder(long id, long trigger, long eventEnd, String status) {
        this.id = id;
        this.trigger = trigger;
        this.eventEnd = eventEnd;
        this.status = status;
    }

    boolean canRetry() {
        return PENDING.equals(status) || BLOCKED.equals(status);
    }
}
