package com.open.spring.mvc.teamcalendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * ISO 8601 dates and date-times as the Flask backend reads and writes them. Times are "floating" (no time zone):
 * 09:00 means 09:00 wherever you are, which is what a team calendar of meetings and deadlines wants.
 */
public final class IsoTimes {

    /** Always with seconds, like Python's datetime.isoformat(): 2026-12-01T09:30:00. */
    public static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private IsoTimes() {
    }

    /** 2026-12-01, 2026-12-01T09:30, 2026-12-01T09:30:00Z or with an offset; null when it is none of those. */
    public static LocalDateTime parse(Object value) {
        if (!(value instanceof String raw) || raw.isBlank()) {
            return null;
        }
        String text = raw.strip().replace(' ', 'T');
        if (text.endsWith("Z") || text.endsWith("z")) {
            text = text.substring(0, text.length() - 1);
        }
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay();
            }
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException notLocal) {
            try {
                return OffsetDateTime.parse(text).toLocalDateTime();
            } catch (DateTimeParseException notOffset) {
                return null;
            }
        }
    }

    public static String format(LocalDateTime value) {
        return value == null ? null : value.format(OUT);
    }
}
