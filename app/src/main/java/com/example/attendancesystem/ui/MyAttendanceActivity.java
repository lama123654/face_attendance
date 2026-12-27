package com.example.attendancesystem.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.MonthSummary;
import com.example.attendancesystem.util.AttendanceLabels;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.EmployeeSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.TimeFormat;
import com.example.attendancesystem.util.UiUtils;

import java.util.Calendar;
import java.util.List;

/** Employee: my attendance history and totals, one month at a time. View only. */
public class MyAttendanceActivity extends AppCompatActivity {

    private final Calendar month = Calendar.getInstance();

    private Button buttonPrevious, buttonNext;
    private TextView textMonth, textSummary, textEmpty;
    private AttendanceAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_my_attendance);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.my_attendance);

        month.set(Calendar.DAY_OF_MONTH, 1);
        buttonPrevious = findViewById(R.id.buttonPrevious);
        buttonNext = findViewById(R.id.buttonNext);
        textMonth = findViewById(R.id.textMonth);
        textSummary = findViewById(R.id.textSummary);
        textEmpty = findViewById(R.id.textEmpty);

        adapter = new AttendanceAdapter(this::showDetails);
        RecyclerView list = findViewById(R.id.listRecords);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        buttonPrevious.setOnClickListener(v -> changeMonth(-1));
        buttonNext.setOnClickListener(v -> changeMonth(1));
        load();
    }

    private void changeMonth(int by) {
        month.add(Calendar.MONTH, by);
        load();
    }

    /** No "next" after the current month: future months have no attendance. */
    private boolean isCurrentMonth() {
        Calendar now = Calendar.getInstance();
        return month.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                && month.get(Calendar.MONTH) == now.get(Calendar.MONTH);
    }

    private void load() {
        String bearer = EmployeeSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        String monthText = DateUtils.month(month);
        textMonth.setText(monthText);
        buttonNext.setEnabled(!isCurrentMonth());
        textSummary.setText(R.string.status_checking);

        ApiClient.get(this).mySummary(bearer, monthText).enqueue(new SimpleCallback<MonthSummary>(this, true) {
            @Override
            protected void onSuccess(MonthSummary m) {
                textSummary.setText(getString(R.string.month_summary, m.presentDays, m.absentDays,
                        m.lateArrivals, m.earlyDepartures, m.missingCheckouts,
                        m.totalWorkingHours, m.totalOvertimeHours));
            }

            @Override
            protected void showError(String message) {
                textSummary.setText(message);
            }
        });

        ApiClient.get(this).myAttendance(bearer, monthText).enqueue(new SimpleCallback<List<AttendanceRecord>>(this, true) {
            @Override
            protected void onSuccess(List<AttendanceRecord> records) {
                adapter.setItems(records);
                textEmpty.setVisibility(records.isEmpty() ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void showDetails(AttendanceRecord r) {
        String message = getString(R.string.my_record_details,
                TimeFormat.time(r.checkInTime), TimeFormat.time(r.checkOutTime),
                AttendanceLabels.status(this, r),
                r.workingHours == null ? "—" : r.workingHours,
                r.overtimeHours == null ? "—" : r.overtimeHours,
                r.verificationMethod == null ? "—" : r.verificationMethod,
                r.checkoutVerificationMethod == null ? "—" : r.checkoutVerificationMethod);
        if (AttendanceLabels.isMissingCheckout(r)) {
            message += "\n\n" + getString(R.string.missing_checkout_help);
        }
        new AlertDialog.Builder(this)
                .setTitle(r.attendanceDate)
                .setMessage(message)
                .setPositiveButton(R.string.ok, null)
                .show();
    }
}
