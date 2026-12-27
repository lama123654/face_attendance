package com.example.attendancesystem.ui;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.CheckinCorrectionRequest;
import com.example.attendancesystem.network.CheckoutCorrectionRequest;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.AttendanceLabels;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.TimeFormat;
import com.example.attendancesystem.util.UiUtils;
import com.example.attendancesystem.util.Validation;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import retrofit2.Call;

/**
 * Admin: attendance records with filters (dates, status, late only, one employee).
 * Tapping a "Missing checkout" record opens the correction dialog.
 */
public class AttendanceRecordsActivity extends AppCompatActivity {

    private static final String EXTRA_EMPLOYEE_ID = "employee_id";
    // Filter choices, in the same order as R.array.attendance_filter
    // Same order as R.array.attendance_filter
    private static final String[] STATUS_VALUES = {null, "PRESENT", "ABSENT", "MISSING_CHECKOUT",
            "MISSING_CHECKIN", null};
    private static final int LATE_ONLY_POSITION = 5;
    private static final int MAX_RANGE_DAYS = 366;

    private int employeeId; // 0 = all employees
    private Calendar dateFrom = DateUtils.daysAgo(6); // the last 7 days by default
    private Calendar dateTo = Calendar.getInstance();

    private Button buttonFrom, buttonTo;
    private Spinner spinnerStatus;
    private ProgressBar progress;
    private TextView textSummary;
    private AttendanceAdapter adapter;
    private Call<List<AttendanceRecord>> currentCall;
    private TextInputEditText editSearch;
    private final List<AttendanceRecord> allRecords = new ArrayList<>(); // before the search filter

    /** @param employeeId 0 for all employees */
    public static Intent intent(Context context, int employeeId) {
        return new Intent(context, AttendanceRecordsActivity.class).putExtra(EXTRA_EMPLOYEE_ID, employeeId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_attendance_records);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        employeeId = getIntent().getIntExtra(EXTRA_EMPLOYEE_ID, 0);
        if (employeeId != 0) {
            dateFrom = DateUtils.daysAgo(29); // one employee: the last 30 days
        }
        UiUtils.setScreenTitle(this, employeeId == 0 ? R.string.menu_attendance_records
                : R.string.employee_attendance);

        buttonFrom = findViewById(R.id.buttonFrom);
        buttonTo = findViewById(R.id.buttonTo);
        spinnerStatus = findViewById(R.id.spinnerStatus);
        progress = findViewById(R.id.progress);
        textSummary = findViewById(R.id.textSummary);

        adapter = new AttendanceAdapter(this::onRecordClicked);
        RecyclerView list = findViewById(R.id.listRecords);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        ArrayAdapter<CharSequence> statusAdapter = ArrayAdapter.createFromResource(
                this, R.array.attendance_filter, android.R.layout.simple_spinner_item);
        statusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerStatus.setAdapter(statusAdapter);
        spinnerStatus.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                loadRecords();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        // Search filters the records already loaded (name or Employee ID), no server trip needed
        editSearch = findViewById(R.id.editSearch);
        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                showFiltered();
            }
        });

        buttonFrom.setOnClickListener(v -> pickDate(true));
        buttonTo.setOnClickListener(v -> pickDate(false));
        // Manual entries are added from the main Records screen only,
        // not from one employee's "View attendance"
        View buttonAddManual = findViewById(R.id.buttonAddManual);
        if (employeeId != 0) {
            buttonAddManual.setVisibility(View.GONE);
        } else {
            buttonAddManual.setOnClickListener(v ->
                    startActivity(ManualEntryActivity.intent(this, 0)));
        }
        showDates();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadRecords(); // also refreshes after a manual entry
    }

    // ---------- Filters ----------

    private void pickDate(boolean from) {
        Calendar current = from ? dateFrom : dateTo;
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, day) -> {
            Calendar chosen = Calendar.getInstance();
            chosen.set(year, month, day);
            if (from) {
                dateFrom = chosen;
            } else {
                dateTo = chosen;
            }
            if (!checkRange()) {
                return;
            }
            showDates();
            loadRecords();
        }, current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis()); // no future dates
        dialog.show();
    }

    /** "To" must not be before "From", and the range must be a year or less (backend rule). */
    private boolean checkRange() {
        if (dateTo.before(dateFrom)) {
            Toast.makeText(this, R.string.error_date_order, Toast.LENGTH_LONG).show();
            dateTo = (Calendar) dateFrom.clone();
        }
        long days = (dateTo.getTimeInMillis() - dateFrom.getTimeInMillis()) / (24L * 60 * 60 * 1000);
        if (days > MAX_RANGE_DAYS) {
            Toast.makeText(this, R.string.error_date_range, Toast.LENGTH_LONG).show();
            dateFrom = (Calendar) dateTo.clone();
            dateFrom.add(Calendar.DAY_OF_MONTH, -MAX_RANGE_DAYS);
        }
        showDates();
        return true;
    }

    private void showDates() {
        buttonFrom.setText(getString(R.string.from_date, DateUtils.date(dateFrom)));
        buttonTo.setText(getString(R.string.to_date, DateUtils.date(dateTo)));
    }

    // ---------- Loading ----------

    private void loadRecords() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        if (currentCall != null) {
            currentCall.cancel();
        }
        int position = Math.max(0, spinnerStatus.getSelectedItemPosition());
        progress.setVisibility(View.VISIBLE);

        currentCall = ApiClient.get(this).attendance(bearer,
                DateUtils.date(dateFrom), DateUtils.date(dateTo),
                employeeId == 0 ? null : employeeId,
                STATUS_VALUES[position],
                position == LATE_ONLY_POSITION ? Boolean.TRUE : null);
        currentCall.enqueue(new SimpleCallback<List<AttendanceRecord>>(this) {
            @Override
            protected void onSuccess(List<AttendanceRecord> records) {
                progress.setVisibility(View.GONE);
                allRecords.clear();
                allRecords.addAll(records);
                showFiltered();
            }

            @Override
            protected void showError(String message) {
                textSummary.setText(message);
            }

            @Override
            protected void onFinishedWithError() {
                progress.setVisibility(View.GONE);
            }
        });
    }

    /** Shows only the records whose name or Employee ID contains the search text. */
    private void showFiltered() {
        String query = editSearch.getText() == null ? ""
                : editSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<AttendanceRecord> shown = new ArrayList<>();
        int missing = 0;
        for (AttendanceRecord r : allRecords) {
            if (query.isEmpty() || r.fullName.toLowerCase(Locale.ROOT).contains(query)
                    || r.employeeCode.toLowerCase(Locale.ROOT).contains(query)) {
                shown.add(r);
                if (AttendanceLabels.isMissingCheckout(r) || AttendanceLabels.isMissingCheckin(r)
                        || (employeeId == 0 && AttendanceLabels.isAbsent(r))) {
                    missing++;
                }
            }
        }
        adapter.setItems(shown);
        textSummary.setText(shown.isEmpty() ? getString(R.string.no_records)
                : getString(R.string.records_summary, shown.size(), missing));
    }

    // ---------- Fixing a record ----------

    /**
     * Missing check-out → enter the check-out time.
     * Missing check-in  → enter the check-in time.
     * Absent (main Records screen) → add a manual entry with the employee and date filled in.
     */
    private void onRecordClicked(AttendanceRecord record) {
        if (AttendanceLabels.isMissingCheckout(record) && record.checkInTime != null) {
            RecordCorrections.correctCheckout(this, record, this::loadRecords);
        } else if (AttendanceLabels.isMissingCheckin(record) && record.checkOutTime != null) {
            RecordCorrections.correctCheckin(this, record, this::loadRecords);
        } else if (AttendanceLabels.isAbsent(record) && employeeId == 0) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.absent_fix_title)
                    .setMessage(getString(R.string.absent_fix_message, record.fullName,
                            record.employeeCode, record.attendanceDate))
                    .setPositiveButton(R.string.add_manual_entry, (d, which) -> startActivity(
                            ManualEntryActivity.intent(this, record.employeeId, record.attendanceDate)))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        } else {
            Toast.makeText(this, R.string.only_missing_can_be_corrected, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (currentCall != null) {
            currentCall.cancel();
        }
    }
}
