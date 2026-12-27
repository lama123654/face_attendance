package com.example.attendancesystem.ui;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.OfficeSettings;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Admin: the one office schedule shared by all employees.
 * New check-ins and check-outs use the new values; finished records keep theirs.
 */
public class OfficeSettingsActivity extends AppCompatActivity {

    private static final String[] DAYS = {"SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"};
    private static final int[] DAY_BOXES = {R.id.checkSun, R.id.checkMon, R.id.checkTue, R.id.checkWed,
            R.id.checkThu, R.id.checkFri, R.id.checkSat};
    private static final int MAX_GRACE = 120;
    private static final int MAX_MIN_OVERTIME = 240;

    // Times as minutes since midnight; -1 until loaded
    private int startMinutes = -1, endMinutes = -1, absenceMinutes = -1;

    private Button buttonStart, buttonEnd, buttonAbsence, buttonSave;
    private TextInputLayout layoutGrace, layoutOvertime;
    private TextInputEditText editGrace, editOvertime;
    private TextView textError;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_office_settings);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.menu_settings);

        buttonStart = findViewById(R.id.buttonStart);
        buttonEnd = findViewById(R.id.buttonEnd);
        buttonAbsence = findViewById(R.id.buttonAbsence);
        buttonSave = findViewById(R.id.buttonSave);
        layoutGrace = findViewById(R.id.layoutGrace);
        layoutOvertime = findViewById(R.id.layoutOvertime);
        editGrace = findViewById(R.id.editGrace);
        editOvertime = findViewById(R.id.editOvertime);
        textError = findViewById(R.id.textError);
        progress = findViewById(R.id.progress);

        buttonStart.setOnClickListener(v -> pickTime(0));
        buttonEnd.setOnClickListener(v -> pickTime(1));
        buttonAbsence.setOnClickListener(v -> pickTime(2));
        buttonSave.setOnClickListener(v -> save());
        buttonSave.setEnabled(false); // until the current settings are loaded

        load();
    }

    private void load() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        progress.setVisibility(View.VISIBLE);
        ApiClient.get(this).settings(bearer).enqueue(new SimpleCallback<OfficeSettings>(this) {
            @Override
            protected void onSuccess(OfficeSettings s) {
                progress.setVisibility(View.GONE);
                show(s);
                buttonSave.setEnabled(true);
            }

            @Override
            protected void onFinishedWithError() {
                progress.setVisibility(View.GONE);
            }
        });
    }

    private void show(OfficeSettings s) {
        startMinutes = DateUtils.minutesOfDay(s.officeStartTime);
        endMinutes = DateUtils.minutesOfDay(s.officeEndTime);
        absenceMinutes = DateUtils.minutesOfDay(s.absenceMarkingTime);
        editGrace.setText(String.valueOf(s.lateGraceMinutes));
        editOvertime.setText(String.valueOf(s.minOvertimeMinutes));
        for (int i = 0; i < DAYS.length; i++) {
            ((CheckBox) findViewById(DAY_BOXES[i])).setChecked(s.workingDays.contains(DAYS[i]));
        }
        showTimes();
    }

    private void showTimes() {
        buttonStart.setText(getString(R.string.office_start, format(startMinutes)));
        buttonEnd.setText(getString(R.string.office_end, format(endMinutes)));
        buttonAbsence.setText(getString(R.string.absence_time, format(absenceMinutes)));
    }

    private static String format(int minutes) {
        return minutes < 0 ? "—" : DateUtils.time(minutes / 60, minutes % 60);
    }

    /** which: 0 = start, 1 = end, 2 = absence marking */
    private void pickTime(int which) {
        int current = which == 0 ? startMinutes : which == 1 ? endMinutes : absenceMinutes;
        if (current < 0) {
            return;
        }
        new TimePickerDialog(this, (picker, hour, minute) -> {
            int value = hour * 60 + minute;
            if (which == 0) {
                startMinutes = value;
            } else if (which == 1) {
                endMinutes = value;
            } else {
                absenceMinutes = value;
            }
            showTimes();
        }, current / 60, current % 60, true).show();
    }

    /** Same rules as the backend. Returns the problem, or null if everything is fine. */
    private String validate(Integer grace, Integer overtime, List<String> days) {
        if (endMinutes <= startMinutes) {
            return getString(R.string.error_end_after_start);
        }
        if (absenceMinutes < startMinutes || absenceMinutes > endMinutes) {
            return getString(R.string.error_absence_time);
        }
        if (grace == null || grace < 0 || grace > MAX_GRACE) {
            layoutGrace.setError(getString(R.string.error_grace, MAX_GRACE));
            return getString(R.string.error_check_fields);
        }
        if (overtime == null || overtime < 0 || overtime > MAX_MIN_OVERTIME) {
            layoutOvertime.setError(getString(R.string.error_min_overtime, MAX_MIN_OVERTIME));
            return getString(R.string.error_check_fields);
        }
        if (days.isEmpty()) {
            return getString(R.string.error_working_days);
        }
        return null;
    }

    private void save() {
        layoutGrace.setError(null);
        layoutOvertime.setError(null);
        textError.setVisibility(View.GONE);

        Integer grace = number(editGrace);
        Integer overtime = number(editOvertime);
        List<String> days = new ArrayList<>();
        for (int i = 0; i < DAYS.length; i++) {
            if (((CheckBox) findViewById(DAY_BOXES[i])).isChecked()) {
                days.add(DAYS[i]);
            }
        }
        String problem = validate(grace, overtime, days);
        if (problem != null) {
            textError.setText(problem);
            textError.setVisibility(View.VISIBLE);
            return;
        }

        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        OfficeSettings s = new OfficeSettings();
        s.officeStartTime = format(startMinutes);
        s.officeEndTime = format(endMinutes);
        s.absenceMarkingTime = format(absenceMinutes);
        s.lateGraceMinutes = grace;
        s.minOvertimeMinutes = overtime;
        s.workingDays = days;

        progress.setVisibility(View.VISIBLE);
        buttonSave.setEnabled(false);
        ApiClient.get(this).updateSettings(bearer, s).enqueue(new SimpleCallback<OfficeSettings>(this) {
            @Override
            protected void onSuccess(OfficeSettings saved) {
                Toast.makeText(OfficeSettingsActivity.this, R.string.settings_saved, Toast.LENGTH_LONG).show();
                finish(); // back to the dashboard
            }

            @Override
            protected void showError(String message) {
                textError.setText(message);
                textError.setVisibility(View.VISIBLE);
            }

            @Override
            protected void onFinishedWithError() {
                progress.setVisibility(View.GONE);
                buttonSave.setEnabled(true);
            }
        });
    }

    private static Integer number(TextInputEditText edit) {
        try {
            return Integer.parseInt(edit.getText() == null ? "" : edit.getText().toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
