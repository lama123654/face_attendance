package com.example.attendancesystem.util;

/** Turns backend times like "2026-12-23T09:05:00" into "09:05". */
public final class TimeFormat {

    private TimeFormat() {
    }

    public static String time(String dateTime) {
        if (dateTime == null || dateTime.length() < 16) {
            return "—";
        }
        return dateTime.substring(11, 16);
    }
}
