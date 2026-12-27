package com.example.attendancesystem.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.OfficeSettings;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.AttendanceLabels;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.StatusStyle;
import com.example.attendancesystem.util.TimeFormat;
import com.example.attendancesystem.util.UiUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;

/**
 * Admin: one employee's attendance, a month at a time:
 * the month's totals, a calendar coloured by status, then a card for each day.
 * Tapping a "missing check-out" or "missing check-in" day opens the correction.
 */
public class EmployeeAttendanceActivity extends AppCompatActivity {

    private static final String EXTRA_EMPLOYEE_ID = "employee_id";
    private static final String EXTRA_NAME = "name";
    private static final String EXTRA_CODE = "code";
    // Calendar.SUNDAY = 1 ... SATURDAY = 7, as the backend writes the working days
    private static final String[] DAY_CODES = {"SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"};

    private int employeeId;
    private Calendar month = Calendar.getInstance(); // any day in the month shown
    private List<String> workingDays;                // null until the settings load
    private int officeStart = 9 * 60, officeEnd = 17 * 60;

    private TextView textMonth, textPresent, textLate, textAbsent, textHours, textEmpty;
    private ImageButton buttonNext;
    private GridLayout gridCalendar;
    private LinearLayout listDays;
    private ProgressBar progress;
    private Call<List<AttendanceRecord>> currentCall;

    public static Intent intent(Context context, int employeeId, String name, String code) {
        return new Intent(context, EmployeeAttendanceActivity.class)
                .putExtra(EXTRA_EMPLOYEE_ID, employeeId)
                .putExtra(EXTRA_NAME, name)
                .putExtra(EXTRA_CODE, code);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_attendance);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        employeeId = getIntent().getIntExtra(EXTRA_EMPLOYEE_ID, 0);
        String name = getIntent().getStringExtra(EXTRA_NAME);
        String code = getIntent().getStringExtra(EXTRA_CODE);
        ((TextView) findViewById(R.id.screenTitle)).setText(name);
        ((TextView) findViewById(R.id.textSubtitle)).setText(getString(R.string.attendance_subtitle, code));
        ((TextView) findViewById(R.id.textInitial)).setText(StatusStyle.initial(name));

        textMonth = findViewById(R.id.textMonth);
        textPresent = findViewById(R.id.textPresent);
        textLate = findViewById(R.id.textLate);
        textAbsent = findViewById(R.id.textAbsent);
        textHours = findViewById(R.id.textHours);
        textEmpty = findViewById(R.id.textEmpty);
        gridCalendar = findViewById(R.id.gridCalendar);
        listDays = findViewById(R.id.listDays);
        progress = findViewById(R.id.progress);
        buttonNext = findViewById(R.id.buttonNextMonth);

        findViewById(R.id.buttonPrevMonth).setOnClickListener(v -> {
            month.add(Calendar.MONTH, -1);
            loadMonth();
        });
        buttonNext.setOnClickListener(v -> {
            month.add(Calendar.MONTH, 1);
            loadMonth();
        });
        month.set(Calendar.DAY_OF_MONTH, 1);
        loadSettings();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadMonth(); // also refreshes after a correction
    }

    /** Working days and office hours, for the calendar's days off and the time bars. */
    private void loadSettings() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).settings(bearer).enqueue(new SimpleCallback<OfficeSettings>(this) {
            @Override
            protected void onSuccess(OfficeSettings s) {
                workingDays = s.workingDays;
                officeStart = DateUtils.minutesOfDay(s.officeStartTime);
                officeEnd = DateUtils.minutesOfDay(s.officeEndTime);
                loadMonth();
            }
        });
    }

    private boolean isCurrentMonth() {
        Calendar now = Calendar.getInstance();
        return month.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                && month.get(Calendar.MONTH) == now.get(Calendar.MONTH);
    }

    private void loadMonth() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        textMonth.setText(new SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(month.getTime()));
        buttonNext.setEnabled(!isCurrentMonth()); // no future months
        buttonNext.setAlpha(isCurrentMonth() ? 0.3f : 1f);

        Calendar first = (Calendar) month.clone();
        first.set(Calendar.DAY_OF_MONTH, 1);
        Calendar last = (Calendar) month.clone();
        last.set(Calendar.DAY_OF_MONTH, month.getActualMaximum(Calendar.DAY_OF_MONTH));
        Calendar today = Calendar.getInstance();
        if (last.after(today)) {
            last = today;
        }

        if (currentCall != null) {
            currentCall.cancel();
        }
        progress.setVisibility(View.VISIBLE);
        currentCall = ApiClient.get(this).attendance(bearer, DateUtils.date(first), DateUtils.date(last),
                employeeId, null, null);
        currentCall.enqueue(new SimpleCallback<List<AttendanceRecord>>(this) {
            @Override
            protected void onSuccess(List<AttendanceRecord> records) {
                progress.setVisibility(View.GONE);
                show(records);
            }

            @Override
            protected void showError(String message) {
                textEmpty.setText(message);
                textEmpty.setVisibility(View.VISIBLE);
            }

            @Override
            protected void onFinishedWithError() {
                progress.setVisibility(View.GONE);
            }
        });
    }

    private void show(List<AttendanceRecord> records) {
        // Totals
        int present = 0, late = 0, absent = 0;
        double hours = 0;
        Map<String, AttendanceRecord> byDate = new HashMap<>();
        for (AttendanceRecord r : records) {
            byDate.put(r.attendanceDate, r);
            if (AttendanceLabels.isAbsent(r)) {
                absent++;
            } else {
                present++; // came: checked in and/or out
                if (r.lateMinutes > 0) {
                    late++;
                }
            }
            if (r.workingHours != null) {
                try {
                    hours += Double.parseDouble(r.workingHours);
                } catch (NumberFormatException ignored) {
                    // leave it out of the total
                }
            }
        }
        textPresent.setText(String.valueOf(present));
        textLate.setText(String.valueOf(late));
        textAbsent.setText(String.valueOf(absent));
        textHours.setText(String.format(Locale.US, "%.0f", hours));

        drawCalendar(byDate);

        // Day cards, newest first
        List<AttendanceRecord> sorted = new ArrayList<>(records);
        Collections.sort(sorted, (a, b) -> b.attendanceDate.compareTo(a.attendanceDate));
        listDays.removeAllViews();
        for (AttendanceRecord r : sorted) {
            addDayCard(r);
        }
        textEmpty.setText(R.string.no_attendance_month);
        textEmpty.setVisibility(records.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // ---------- Calendar ----------

    private void drawCalendar(Map<String, AttendanceRecord> byDate) {
        gridCalendar.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int cellHeight = (int) (40 * density);
        int margin = (int) (2 * density);

        Calendar day = (Calendar) month.clone();
        day.set(Calendar.DAY_OF_MONTH, 1);
        int blanks = day.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY; // weeks start on Sunday
        for (int i = 0; i < blanks; i++) {
            addCell("", 0, false, null, cellHeight, margin);
        }

        String today = DateUtils.date(Calendar.getInstance());
        int days = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        for (int d = 1; d <= days; d++) {
            day.set(Calendar.DAY_OF_MONTH, d);
            String date = DateUtils.date(day);
            AttendanceRecord r = byDate.get(date);
            int background;
            String meaning;
            if (date.compareTo(today) > 0) {
                background = 0; // future: no colour
                meaning = null;
            } else if (r == null) {
                // A day off, or a working day with no record (holiday, before joining): grey
                background = R.drawable.bg_day_off;
                meaning = getString(isWorkingDay(day) ? R.string.no_record : R.string.day_off);
            } else if (AttendanceLabels.isAbsent(r)) {
                background = R.drawable.bg_day_absent;
                meaning = getString(R.string.status_absent);
            } else if (AttendanceLabels.isMissingCheckout(r) || AttendanceLabels.isMissingCheckin(r)) {
                background = R.drawable.bg_day_missing;
                meaning = AttendanceLabels.status(this, r);
            } else if (r.lateMinutes > 0) {
                background = R.drawable.bg_day_late;
                meaning = AttendanceLabels.status(this, r);
            } else {
                background = R.drawable.bg_day_ontime;
                meaning = getString(R.string.chip_on_time);
            }
            addCell(String.valueOf(d), background, date.equals(today),
                    meaning == null ? null : getString(R.string.calendar_day_description, date, meaning),
                    cellHeight, margin);
        }
    }

    private boolean isWorkingDay(Calendar day) {
        return workingDays == null || workingDays.contains(DAY_CODES[day.get(Calendar.DAY_OF_WEEK) - 1]);
    }

    private void addCell(String label, int background, boolean today, String description,
                         int height, int margin) {
        TextView cell = new TextView(this);
        cell.setText(label);
        cell.setGravity(Gravity.CENTER);
        cell.setTextSize(13);
        cell.setTypeface(cell.getTypeface(), android.graphics.Typeface.BOLD);
        boolean dayOff = background == R.drawable.bg_day_off;
        cell.setTextColor(ContextCompat.getColor(this,
                background == 0 || dayOff ? R.color.ink_soft : R.color.ink));
        if (background != 0) {
            cell.setBackgroundResource(background);
        }
        if (today) {
            cell.setForeground(ContextCompat.getDrawable(this, R.drawable.bg_day_today));
        }
        if (description != null) {
            cell.setContentDescription(description);
        }
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        params.width = 0;
        params.height = height;
        params.setMargins(margin, margin, margin, margin);
        gridCalendar.addView(cell, params);
    }

    // ---------- Day cards ----------

    private void addDayCard(AttendanceRecord r) {
        View card = LayoutInflater.from(this).inflate(R.layout.item_day_card, listDays, false);
        Calendar day = DateUtils.parseDate(r.attendanceDate);
        ((TextView) card.findViewById(R.id.textWeekday)).setText(
                new SimpleDateFormat("EEE", Locale.ENGLISH).format(day.getTime()));
        ((TextView) card.findViewById(R.id.textDay)).setText(String.valueOf(day.get(Calendar.DAY_OF_MONTH)));

        String in = TimeFormat.time(r.checkInTime);
        String out = TimeFormat.time(r.checkOutTime);
        boolean missingOut = AttendanceLabels.isMissingCheckout(r);
        boolean missingIn = AttendanceLabels.isMissingCheckin(r);
        boolean absent = AttendanceLabels.isAbsent(r);
        boolean inside = !absent && !missingOut && r.checkInTime != null && r.checkOutTime == null;

        TextView times = card.findViewById(R.id.textTimes);
        if (absent) {
            times.setText(R.string.times_absent);
        } else if (missingIn) {
            times.setText(getString(R.string.times_no_checkin, out));
        } else if (missingOut) {
            times.setText(getString(R.string.times_no_checkout, in));
        } else if (inside) {
            times.setText(getString(R.string.times_inside, in));
        } else {
            times.setText(getString(R.string.times_in_out, in, out));
        }

        // Status label: the same words and colours as everywhere else
        TextView chip = card.findViewById(R.id.textChip);
        if (inside) {
            chip.setText(R.string.chip_inside);
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setTextColor(ContextCompat.getColor(this, R.color.brand_dark));
        } else {
            boolean plainOnTime = !absent && !missingIn && !missingOut && r.lateMinutes == 0
                    && r.earlyDepartureMinutes == 0;
            chip.setText(plainOnTime ? getString(R.string.chip_on_time) : AttendanceLabels.status(this, r));
            StatusStyle.applyChip(chip, r);
        }

        TimeBarView bar = card.findViewById(R.id.barTime);
        bar.setOfficeHours(officeStart, officeEnd);
        int barColor = ContextCompat.getColor(this, missingOut || missingIn ? R.color.ink_soft
                : r.lateMinutes > 0 ? R.color.warn : inside ? R.color.brand : R.color.good);
        if (absent) {
            bar.clearPeriod();
        } else {
            bar.setPeriod(r.checkInTime == null ? -1 : DateUtils.minutesOfDay(r.checkInTime),
                    r.checkOutTime == null ? -1 : DateUtils.minutesOfDay(r.checkOutTime), barColor);
        }

        TextView hoursText = card.findViewById(R.id.textHours);
        if (missingOut || missingIn) {
            hoursText.setText(getString(R.string.hours_unknown) + " · " + getString(R.string.tap_to_fix));
            hoursText.setTextColor(ContextCompat.getColor(this, R.color.brand));
        } else if (r.workingHours == null) {
            hoursText.setText("");
        } else if (r.overtimeHours != null && !r.overtimeHours.startsWith("0.00")) {
            hoursText.setText(getString(R.string.hours_with_overtime, r.workingHours, r.overtimeHours));
        } else {
            hoursText.setText(getString(R.string.hours_worked, r.workingHours));
        }

        ((TextView) card.findViewById(R.id.textMethod)).setText(absent ? ""
                : getString(R.string.methods_in_out,
                r.verificationMethod == null ? "—" : r.verificationMethod,
                r.checkoutVerificationMethod == null ? "—" : r.checkoutVerificationMethod));

        if (missingOut && r.checkInTime != null) {
            card.setOnClickListener(v -> RecordCorrections.correctCheckout(this, r, this::loadMonth));
        } else if (missingIn && r.checkOutTime != null) {
            card.setOnClickListener(v -> RecordCorrections.correctCheckin(this, r, this::loadMonth));
        } else {
            card.setClickable(false);
            card.setForeground(null);
        }
        listDays.addView(card);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (currentCall != null) {
            currentCall.cancel();
        }
    }
}
