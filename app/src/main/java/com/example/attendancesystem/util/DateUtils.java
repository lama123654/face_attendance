package com.example.attendancesystem.util;

import java.util.Calendar;
import java.util.Locale;

/** Date and time text in the formats the backend expects. */
public final class DateUtils {

    private DateUtils() {
    }

    /** 2026-12-23 */
    public static String date(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** 09:05 */
    public static String time(int hour, int minute) {
        return String.format(Locale.US, "%02d:%02d", hour, minute);
    }

    /** Minutes since midnight, from "09:05" or "2026-12-23T09:05:00". */
    public static int minutesOfDay(String timeOrDateTime) {
        String hhmm = timeOrDateTime.length() >= 16 ? timeOrDateTime.substring(11, 16) : timeOrDateTime;
        return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3, 5));
    }

    public static Calendar daysAgo(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -days);
        return c;
    }

    /** Calendar set from "2026-12-23". */
    public static Calendar parseDate(String yyyyMmDd) {
        Calendar c = Calendar.getInstance();
        c.set(Integer.parseInt(yyyyMmDd.substring(0, 4)),
                Integer.parseInt(yyyyMmDd.substring(5, 7)) - 1,
                Integer.parseInt(yyyyMmDd.substring(8, 10)));
        return c;
    }

    /** 2026-12 */
    public static String month(Calendar c) {
        return String.format(Locale.US, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
    }
}
