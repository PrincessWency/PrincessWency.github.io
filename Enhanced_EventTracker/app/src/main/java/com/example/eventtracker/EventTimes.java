package com.example.eventtracker;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;

final class EventTimes {
    private EventTimes() {}

    static long toMillis(LocalDateTime time, ZoneId zone) {
        List<ZoneOffset> offsets = zone.getRules().getValidOffsets(time);
        if (offsets.isEmpty()) {
            throw new IllegalArgumentException("That time is skipped by the clock change. Choose another time.");
        }
        // If clocks repeat, both pickers consistently use the earlier occurrence.
        return time.toInstant(offsets.get(0)).toEpochMilli();
    }

    static String format(long epoch, String zone) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .format(Instant.ofEpochMilli(epoch).atZone(ZoneId.of(zone)));
    }
}
