package com.example.attendancesystem.util;

import android.content.Context;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.AttendanceRecord;

/** Short status text for an attendance record, e.g. "Late 15 min · Left". */
public final class AttendanceLabels {

    private AttendanceLabels() {
    }

    /** Several facts can show at once (late AND left early), as the project requires. */
    public static String status(Context context, AttendanceRecord r) {
        if ("ABSENT".equals(r.attendanceStatus)) {
            return context.getString(R.string.status_absent);
        }
        if ("MISSING_CHECKIN".equals(r.attendanceStatus)) {
            return context.getString(R.string.status_missing_checkin);
        }
        StringBuilder label = new StringBuilder();
        if (r.lateMinutes > 0) {
            label.append(context.getString(R.string.status_late, r.lateMinutes)).append(" · ");
        }
        if (r.earlyDepartureMinutes > 0) {
            label.append(context.getString(R.string.status_early, r.earlyDepartureMinutes)).append(" · ");
        }
        if ("MISSING_CHECKOUT".equals(r.attendanceStatus)) {
            label.append(context.getString(R.string.status_missing));
        } else if (r.checkOutTime == null) {
            label.append(context.getString(R.string.status_inside));
        } else {
            label.append(context.getString(R.string.status_left));
        }
        return label.toString();
    }

    public static boolean isMissingCheckout(AttendanceRecord r) {
        return "MISSING_CHECKOUT".equals(r.attendanceStatus);
    }

    /** Checked out without checking in: an admin adds the check-in time. */
    public static boolean isMissingCheckin(AttendanceRecord r) {
        return "MISSING_CHECKIN".equals(r.attendanceStatus);
    }

    public static boolean isAbsent(AttendanceRecord r) {
        return "ABSENT".equals(r.attendanceStatus);
    }
}
