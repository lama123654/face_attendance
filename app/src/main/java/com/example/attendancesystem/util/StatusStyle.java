package com.example.attendancesystem.util;

import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.AttendanceRecord;

/** Colours for the small status labels: green = on time, orange = late, red = absent,
 *  grey = missing check-out or missing check-in. */
public final class StatusStyle {

    private StatusStyle() {
    }

    /** Gives a status label the background and text colour that match the record. */
    public static void applyChip(TextView chip, AttendanceRecord r) {
        int background, text;
        if ("ABSENT".equals(r.attendanceStatus)) {
            background = R.drawable.bg_pill_bad;
            text = R.color.bad_text;
        } else if ("MISSING_CHECKOUT".equals(r.attendanceStatus)
                || "MISSING_CHECKIN".equals(r.attendanceStatus)) {
            background = R.drawable.bg_pill_neutral;
            text = R.color.ink_soft;
        } else if (r.lateMinutes > 0) {
            background = R.drawable.bg_pill_warn;
            text = R.color.warn_text;
        } else {
            background = R.drawable.bg_pill_good;
            text = R.color.good_text;
        }
        chip.setBackgroundResource(background);
        chip.setTextColor(ContextCompat.getColor(chip.getContext(), text));
    }

    /** First letter of a name, for the round avatar ("Naresh" → "N"). */
    public static String initial(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "?";
        }
        return name.trim().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
    }
}
