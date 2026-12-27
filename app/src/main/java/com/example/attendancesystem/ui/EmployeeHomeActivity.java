package com.example.attendancesystem.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.EmployeeDashboard;
import com.example.attendancesystem.network.MonthSummary;
import com.example.attendancesystem.util.AppPrefs;
import com.example.attendancesystem.util.AttendanceLabels;
import com.example.attendancesystem.util.EmployeeSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.TimeFormat;
import com.example.attendancesystem.util.UiUtils;

/** Employee dashboard: today's check-in/out and this month's totals. View only. */
public class EmployeeHomeActivity extends AppCompatActivity {

    private TextView textWelcome, textTodayTimes, textTodayStatus, textMonthTitle,
            textPresent, textAbsent, textLate, textEarly, textMissing, textHours, textOvertime, textError;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_home);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.employee_home_title);

        // A new employee must change the first password before using the app
        if (new AppPrefs(this).employeeMustChangePassword()) {
            startActivity(EmployeeChangePasswordActivity.intent(this, true));
            finish();
            return;
        }

        textWelcome = findViewById(R.id.textWelcome);
        textTodayTimes = findViewById(R.id.textTodayTimes);
        textTodayStatus = findViewById(R.id.textTodayStatus);
        textMonthTitle = findViewById(R.id.textMonthTitle);
        textPresent = findViewById(R.id.textPresent);
        textAbsent = findViewById(R.id.textAbsent);
        textLate = findViewById(R.id.textLate);
        textEarly = findViewById(R.id.textEarly);
        textMissing = findViewById(R.id.textMissing);
        textHours = findViewById(R.id.textHours);
        textOvertime = findViewById(R.id.textOvertime);
        textError = findViewById(R.id.textError);

        findViewById(R.id.buttonHistory).setOnClickListener(v ->
                startActivity(new Intent(this, MyAttendanceActivity.class)));
        findViewById(R.id.buttonProfile).setOnClickListener(v ->
                startActivity(new Intent(this, MyProfileActivity.class)));
        findViewById(R.id.buttonChangePassword).setOnClickListener(v ->
                startActivity(EmployeeChangePasswordActivity.intent(this, false)));
        findViewById(R.id.buttonLogout).setOnClickListener(v -> {
            EmployeeSession.logout(this);
            finish();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing()) {
            load();
        }
    }

    private void load() {
        String bearer = EmployeeSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).myDashboard(bearer).enqueue(new SimpleCallback<EmployeeDashboard>(this, true) {
            @Override
            protected void onSuccess(EmployeeDashboard d) {
                textError.setVisibility(View.GONE);
                show(d);
            }

            @Override
            protected void showError(String message) {
                textError.setText(message);
                textError.setVisibility(View.VISIBLE);
            }
        });
    }

    private void show(EmployeeDashboard d) {
        textWelcome.setText(getString(R.string.welcome_employee, d.fullName, d.employeeCode, d.designation));

        AttendanceRecord today = d.today;
        if (today == null) {
            textTodayTimes.setText(getString(R.string.in_out_times, "—", "—"));
            textTodayStatus.setText(R.string.not_checked_in_today);
        } else {
            textTodayTimes.setText(getString(R.string.in_out_times,
                    TimeFormat.time(today.checkInTime), TimeFormat.time(today.checkOutTime)));
            textTodayStatus.setText(AttendanceLabels.status(this, today));
        }

        MonthSummary m = d.thisMonth;
        textMonthTitle.setText(getString(R.string.this_month_title, m.month));
        textPresent.setText(String.valueOf(m.presentDays));
        textAbsent.setText(String.valueOf(m.absentDays));
        textLate.setText(String.valueOf(m.lateArrivals));
        textEarly.setText(String.valueOf(m.earlyDepartures));
        textMissing.setText(String.valueOf(m.missingCheckouts));
        textHours.setText(m.totalWorkingHours);
        textOvertime.setText(m.totalOvertimeHours);
    }
}
