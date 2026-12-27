package com.example.attendancesystem.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;
import com.example.attendancesystem.face.EnrollmentActivity;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.EmployeeDetail;
import com.example.attendancesystem.network.EnrollmentStatus;
import com.example.attendancesystem.network.MessageResponse;
import com.example.attendancesystem.network.PinRequest;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.StatusStyle;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Admin: one employee's details, with edit, PIN and activate/deactivate. */
public class EmployeeDetailActivity extends AppCompatActivity {

    private static final String EXTRA_EMPLOYEE_ID = "employee_id";

    private int employeeId;
    private EmployeeDetail employee;

    private TextView textName, textCode, textStatus, textEmail, textPhone,
            textDesignation, textJoined, textFace, textInitial;
    private TextView textMonthName, textMonthPresent, textMonthLate, textMonthAbsent, textMonthHours;
    private Button buttonEnrollFace;
    private Button buttonStatus;

    /** Opens face enrollment; when it saves successfully, go back to the employee list. */
    private final ActivityResultLauncher<Intent> enrollLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    finish();
                }
            });

    public static Intent intent(Context context, int employeeId) {
        return new Intent(context, EmployeeDetailActivity.class).putExtra(EXTRA_EMPLOYEE_ID, employeeId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_detail);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        UiUtils.setScreenTitle(this, R.string.employee_details);
        employeeId = getIntent().getIntExtra(EXTRA_EMPLOYEE_ID, 0);

        textName = findViewById(R.id.textName);
        textCode = findViewById(R.id.textCode);
        textStatus = findViewById(R.id.textStatus);
        textEmail = findViewById(R.id.textEmail);
        textPhone = findViewById(R.id.textPhone);
        textDesignation = findViewById(R.id.textDesignation);
        textJoined = findViewById(R.id.textJoined);
        textFace = findViewById(R.id.textFace);
        textInitial = findViewById(R.id.textInitial);
        textMonthName = findViewById(R.id.textMonthName);
        textMonthPresent = findViewById(R.id.textMonthPresent);
        textMonthLate = findViewById(R.id.textMonthLate);
        textMonthAbsent = findViewById(R.id.textMonthAbsent);
        textMonthHours = findViewById(R.id.textMonthHours);
        buttonEnrollFace = findViewById(R.id.buttonEnrollFace);
        buttonStatus = findViewById(R.id.buttonStatus);

        findViewById(R.id.buttonEdit).setOnClickListener(v ->
                startActivity(EmployeeFormActivity.edit(this, employeeId)));
        // The month calendar and day cards for this employee
        findViewById(R.id.buttonViewAttendance).setOnClickListener(v -> {
            if (employee != null) {
                startActivity(EmployeeAttendanceActivity.intent(this, employeeId,
                        employee.fullName, employee.employeeCode));
            }
        });
        findViewById(R.id.buttonPin).setOnClickListener(v -> showPinDialog());
        findViewById(R.id.buttonEnrollFace).setOnClickListener(v -> {
            if (employee == null) {
                return;
            }
            if (!employee.isActive()) {
                Toast.makeText(this, R.string.enroll_inactive, Toast.LENGTH_LONG).show();
                return;
            }
            enrollLauncher.launch(EnrollmentActivity.intent(this, employeeId, employee.fullName));
        });
        buttonStatus.setOnClickListener(v -> confirmStatusChange());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadEmployee(); // also refreshes after editing
        loadFaceStatus();
        loadMonthTotals();
    }

    private void loadEmployee() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).employee(bearer, employeeId).enqueue(new SimpleCallback<EmployeeDetail>(this) {
            @Override
            protected void onSuccess(EmployeeDetail e) {
                show(e);
            }
        });
    }

    private void loadFaceStatus() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).enrollmentStatus(bearer, employeeId).enqueue(new SimpleCallback<EnrollmentStatus>(this) {
            @Override
            protected void onSuccess(EnrollmentStatus status) {
                textFace.setText(status.enrolled
                        ? getString(R.string.face_enrolled, status.sampleCount)
                        : getString(R.string.face_not_enrolled));
                textFace.setTextColor(ContextCompat.getColor(EmployeeDetailActivity.this,
                        status.enrolled ? R.color.good_text : R.color.bad_text));
                buttonEnrollFace.setText(status.enrolled ? R.string.re_enroll_face : R.string.enroll_face);
            }
        });
    }

    private void show(EmployeeDetail e) {
        employee = e;
        textName.setText(e.fullName);
        textCode.setText(e.employeeCode);
        textStatus.setText(e.isActive() ? R.string.active : R.string.inactive);
        textStatus.setAlpha(e.isActive() ? 1f : 0.7f);
        textInitial.setText(StatusStyle.initial(e.fullName));
        textEmail.setText(e.email);
        textPhone.setText(e.phone);
        textDesignation.setText(e.designation);
        textJoined.setText(e.joiningDate);
        buttonStatus.setText(e.isActive() ? R.string.deactivate : R.string.reactivate);
    }

    /** This month's totals, from the summary report for this one employee. */
    private void loadMonthTotals() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        Calendar first = Calendar.getInstance();
        first.set(Calendar.DAY_OF_MONTH, 1);
        textMonthName.setText(new SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(first.getTime()));
        ApiClient.get(this).report(bearer, "summary", DateUtils.date(first), DateUtils.date(Calendar.getInstance()),
                employeeId, "json").enqueue(new SimpleCallback<JsonObject>(this) {
            @Override
            protected void onSuccess(JsonObject report) {
                JsonArray rows = report.getAsJsonArray("rows");
                if (rows == null || rows.size() == 0) {
                    showMonthTotals(0, 0, 0, "0");
                    return;
                }
                JsonObject row = rows.get(0).getAsJsonObject();
                String hours = row.get("total_working_hours").getAsString();
                try {
                    hours = String.format(Locale.US, "%.0f", Double.parseDouble(hours));
                } catch (NumberFormatException ignored) {
                    // show it as the server sent it
                }
                showMonthTotals(row.get("present_days").getAsInt(), row.get("late_arrivals").getAsInt(),
                        row.get("absent_days").getAsInt(), hours);
            }

            @Override
            protected void showError(String message) {
                // The rest of the page still works; the totals stay as dashes
            }
        });
    }

    private void showMonthTotals(int present, int late, int absent, String hours) {
        textMonthPresent.setText(String.valueOf(present));
        textMonthLate.setText(String.valueOf(late));
        textMonthAbsent.setText(String.valueOf(absent));
        textMonthHours.setText(hours);
    }

    // ---------- Activate / deactivate ----------

    private void confirmStatusChange() {
        if (employee == null) {
            return;
        }
        boolean deactivating = employee.isActive();
        new AlertDialog.Builder(this)
                .setTitle(deactivating ? R.string.deactivate_title : R.string.reactivate_title)
                .setMessage(getString(deactivating ? R.string.deactivate_message : R.string.reactivate_message,
                        employee.fullName))
                .setPositiveButton(deactivating ? R.string.deactivate : R.string.reactivate,
                        (d, which) -> changeStatus(deactivating))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void changeStatus(boolean deactivate) {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        SimpleCallback<EmployeeDetail> callback = new SimpleCallback<EmployeeDetail>(this) {
            @Override
            protected void onSuccess(EmployeeDetail e) {
                show(e);
                Toast.makeText(EmployeeDetailActivity.this, R.string.saved, Toast.LENGTH_SHORT).show();
            }
        };
        if (deactivate) {
            ApiClient.get(this).deactivateEmployee(bearer, employeeId).enqueue(callback);
        } else {
            ApiClient.get(this).reactivateEmployee(bearer, employeeId).enqueue(callback);
        }
    }

    // ---------- Kiosk PIN ----------

    private void showPinDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        input.setHint(R.string.pin_hint);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.set_pin_title)
                .setMessage(R.string.set_pin_message)
                .setView(input)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> {
            if (input.getParent() instanceof android.view.View) {
                ((android.view.View) input.getParent()).setPadding(padding, 0, padding, 0);
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String pin = input.getText().toString();
                if (!pin.matches("\\d{6}")) {
                    input.setError(getString(R.string.error_pin));
                    return;
                }
                savePin(pin, dialog, input);
            });
        });
        dialog.show();
    }

    private void savePin(String pin, AlertDialog dialog, EditText input) {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).setEmployeePin(bearer, employeeId, new PinRequest(pin))
                .enqueue(new SimpleCallback<MessageResponse>(this) {
                    @Override
                    protected void onSuccess(MessageResponse body) {
                        dialog.dismiss();
                        Toast.makeText(EmployeeDetailActivity.this, R.string.pin_saved, Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    protected void showError(String message) {
                        input.setError(message); // e.g. "This PIN is too easy to guess"
                    }
                });
    }
}
