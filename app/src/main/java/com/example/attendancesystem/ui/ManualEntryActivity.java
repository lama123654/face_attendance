package com.example.attendancesystem.ui;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.EmployeeDetail;
import com.example.attendancesystem.network.ManualEntryRequest;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;
import com.example.attendancesystem.util.Validation;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Admin: add attendance by hand, e.g. when the kiosk or server was down.
 * A reason is required. The record is saved as MANUAL with the admin's ID.
 */
public class ManualEntryActivity extends AppCompatActivity {

    private static final String EXTRA_EMPLOYEE_ID = "employee_id";
    private static final String EXTRA_DATE = "date";

    private final List<EmployeeDetail> employees = new ArrayList<>();      // all active employees
    private final List<EmployeeDetail> shownEmployees = new ArrayList<>(); // after the search filter
    private TextInputEditText editSearch;
    private int preselectedEmployeeId;
    private Calendar date = Calendar.getInstance();
    private int checkInMinutes = -1;  // -1 = not chosen
    private int checkOutMinutes = -1; // -1 = not chosen (optional)

    private Spinner spinnerEmployee;
    private Button buttonDate, buttonCheckIn, buttonCheckOut, buttonClearCheckOut, buttonSave;
    private TextInputLayout layoutReason;
    private TextInputEditText editReason;
    private TextView textError;
    private ProgressBar progress;

    /** @param employeeId 0 = let the admin choose (nothing is picked at first) */
    public static Intent intent(Context context, int employeeId) {
        return new Intent(context, ManualEntryActivity.class).putExtra(EXTRA_EMPLOYEE_ID, employeeId);
    }

    /** Opened from an Absent record: the employee and the date are filled in already. */
    public static Intent intent(Context context, int employeeId, String yyyyMmDd) {
        return intent(context, employeeId).putExtra(EXTRA_DATE, yyyyMmDd);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manual_entry);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.manual_entry_title);

        preselectedEmployeeId = getIntent().getIntExtra(EXTRA_EMPLOYEE_ID, 0);
        String presetDate = getIntent().getStringExtra(EXTRA_DATE);
        if (presetDate != null) {
            date = DateUtils.parseDate(presetDate);
        }
        spinnerEmployee = findViewById(R.id.spinnerEmployee);
        buttonDate = findViewById(R.id.buttonDate);
        buttonCheckIn = findViewById(R.id.buttonCheckIn);
        buttonCheckOut = findViewById(R.id.buttonCheckOut);
        buttonClearCheckOut = findViewById(R.id.buttonClearCheckOut);
        buttonSave = findViewById(R.id.buttonSave);
        layoutReason = findViewById(R.id.layoutReason);
        editReason = findViewById(R.id.editReason);
        textError = findViewById(R.id.textError);
        progress = findViewById(R.id.progress);

        buttonDate.setOnClickListener(v -> pickDate());
        buttonCheckIn.setOnClickListener(v -> pickTime(true));
        buttonCheckOut.setOnClickListener(v -> pickTime(false));
        buttonClearCheckOut.setOnClickListener(v -> {
            checkOutMinutes = -1;
            showChoices();
        });
        buttonSave.setOnClickListener(v -> save());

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
                preselectedEmployeeId = 0; // the admin is choosing now
                fillEmployeeSpinner();
            }
        });

        showChoices();
        loadEmployees();
    }

    /** Only ACTIVE employees can receive new attendance. */
    private void loadEmployees() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).employees(bearer, null, "ACTIVE")
                .enqueue(new SimpleCallback<List<EmployeeDetail>>(this) {
                    @Override
                    protected void onSuccess(List<EmployeeDetail> list) {
                        employees.clear();
                        employees.addAll(list);
                        fillEmployeeSpinner();
                        if (list.isEmpty()) {
                            showError(getString(R.string.no_active_employees));
                        }
                    }

                    @Override
                    protected void showError(String message) {
                        textError.setText(message);
                        textError.setVisibility(View.VISIBLE);
                    }
                });
    }

    /**
     * First choice is always "Choose an employee", so nobody is picked by mistake.
     * The search narrows the list; with exactly one match, that employee is picked.
     * When opened from an Absent record, that employee is picked.
     */
    private void fillEmployeeSpinner() {
        String query = text(editSearch).toLowerCase(Locale.ROOT);
        shownEmployees.clear();
        for (EmployeeDetail e : employees) {
            if (query.isEmpty() || e.fullName.toLowerCase(Locale.ROOT).contains(query)
                    || e.employeeCode.toLowerCase(Locale.ROOT).contains(query)) {
                shownEmployees.add(e);
            }
        }
        List<String> names = new ArrayList<>();
        names.add(query.isEmpty() ? getString(R.string.choose_employee_prompt)
                : getString(R.string.choose_from_matches, shownEmployees.size()));
        int selected = 0;
        for (int i = 0; i < shownEmployees.size(); i++) {
            EmployeeDetail e = shownEmployees.get(i);
            names.add(getString(R.string.name_with_code, e.fullName, e.employeeCode));
            if (e.employeeId == preselectedEmployeeId) {
                selected = i + 1;
            }
        }
        if (!query.isEmpty() && shownEmployees.size() == 1) {
            selected = 1;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerEmployee.setAdapter(adapter);
        spinnerEmployee.setSelection(selected);
    }

    /** The chosen employee, or null while "Choose an employee" is showing. */
    private EmployeeDetail chosenEmployee() {
        int position = spinnerEmployee.getSelectedItemPosition();
        return position <= 0 || position > shownEmployees.size() ? null : shownEmployees.get(position - 1);
    }

    private void pickDate() {
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, day) -> {
            date = Calendar.getInstance();
            date.set(year, month, day);
            showChoices();
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis()); // no future dates
        dialog.show();
    }

    private void pickTime(boolean checkIn) {
        int current = checkIn ? checkInMinutes : checkOutMinutes;
        int defaultMinutes = checkIn ? 9 * 60 : 17 * 60;
        int start = current >= 0 ? current : defaultMinutes;
        new TimePickerDialog(this, (picker, hour, minute) -> {
            if (checkIn) {
                checkInMinutes = hour * 60 + minute;
            } else {
                checkOutMinutes = hour * 60 + minute;
            }
            showChoices();
        }, start / 60, start % 60, true).show();
    }

    private void showChoices() {
        buttonDate.setText(getString(R.string.date_chosen, DateUtils.date(date)));
        buttonCheckIn.setText(checkInMinutes < 0 ? getString(R.string.choose_check_in)
                : getString(R.string.check_in_chosen, DateUtils.time(checkInMinutes / 60, checkInMinutes % 60)));
        buttonCheckOut.setText(checkOutMinutes < 0 ? getString(R.string.choose_check_out)
                : getString(R.string.check_out_chosen, DateUtils.time(checkOutMinutes / 60, checkOutMinutes % 60)));
        buttonClearCheckOut.setVisibility(checkOutMinutes < 0 ? View.GONE : View.VISIBLE);
    }

    /** Checks on the phone first; the backend checks again (future times, duplicates). */
    private boolean validate() {
        textError.setVisibility(View.GONE);
        layoutReason.setError(null);
        if (chosenEmployee() == null) {
            textError.setText(R.string.error_choose_employee);
            textError.setVisibility(View.VISIBLE);
            return false;
        }
        if (checkInMinutes < 0) {
            textError.setText(R.string.error_choose_check_in);
            textError.setVisibility(View.VISIBLE);
            return false;
        }
        if (checkOutMinutes >= 0 && checkOutMinutes <= checkInMinutes) {
            textError.setText(R.string.error_checkout_after_checkin);
            textError.setVisibility(View.VISIBLE);
            return false;
        }
        if (text(editReason).length() < Validation.MIN_REASON_LENGTH) {
            layoutReason.setError(getString(R.string.error_reason));
            return false;
        }
        return true;
    }

    private void save() {
        if (!validate()) {
            return;
        }
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ManualEntryRequest request = new ManualEntryRequest();
        request.employeeId = chosenEmployee().employeeId;
        request.attendanceDate = DateUtils.date(date);
        request.checkInTime = DateUtils.time(checkInMinutes / 60, checkInMinutes % 60);
        request.checkOutTime = checkOutMinutes < 0 ? null
                : DateUtils.time(checkOutMinutes / 60, checkOutMinutes % 60);
        request.reason = text(editReason);

        progress.setVisibility(View.VISIBLE);
        buttonSave.setEnabled(false);
        ApiClient.get(this).manualEntry(bearer, request).enqueue(new SimpleCallback<AttendanceRecord>(this) {
            @Override
            protected void onSuccess(AttendanceRecord saved) {
                Toast.makeText(ManualEntryActivity.this,
                        getString(R.string.manual_saved, saved.fullName, saved.attendanceDate),
                        Toast.LENGTH_LONG).show();
                finish(); // back to the records list, which refreshes itself
            }

            @Override
            protected void showError(String message) {
                textError.setText(message); // e.g. "This employee already has attendance for that date"
                textError.setVisibility(View.VISIBLE);
            }

            @Override
            protected void onFinishedWithError() {
                progress.setVisibility(View.GONE);
                buttonSave.setEnabled(true);
            }
        });
    }

    private static String text(TextInputEditText edit) {
        return edit.getText() == null ? "" : edit.getText().toString().trim();
    }
}
