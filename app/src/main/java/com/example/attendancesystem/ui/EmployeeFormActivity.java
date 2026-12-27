package com.example.attendancesystem.ui;

import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.EmployeeDetail;
import com.example.attendancesystem.network.EmployeeRequest;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;
import com.example.attendancesystem.util.Validation;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Calendar;
import java.util.Locale;

/**
 * Admin: register a new employee, or edit an existing one.
 * Edit mode hides the password field (the employee changes it themselves).
 */
public class EmployeeFormActivity extends AppCompatActivity {

    private static final String EXTRA_EMPLOYEE_ID = "employee_id";

    private int employeeId; // 0 = registering a new employee

    private TextInputLayout layoutName, layoutEmail, layoutPhone, layoutDesignation,
            layoutJoiningDate, layoutPassword;
    private TextInputEditText editName, editEmail, editPhone, editDesignation,
            editJoiningDate, editPassword;
    private Button buttonSave;
    private ProgressBar progress;
    private TextView textError;

    public static Intent register(Context context) {
        return new Intent(context, EmployeeFormActivity.class);
    }

    public static Intent edit(Context context, int employeeId) {
        return new Intent(context, EmployeeFormActivity.class).putExtra(EXTRA_EMPLOYEE_ID, employeeId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_form);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        employeeId = getIntent().getIntExtra(EXTRA_EMPLOYEE_ID, 0);
        boolean editing = employeeId != 0;

        layoutName = findViewById(R.id.layoutName);
        layoutEmail = findViewById(R.id.layoutEmail);
        layoutPhone = findViewById(R.id.layoutPhone);
        layoutDesignation = findViewById(R.id.layoutDesignation);
        layoutJoiningDate = findViewById(R.id.layoutJoiningDate);
        layoutPassword = findViewById(R.id.layoutPassword);
        editName = findViewById(R.id.editName);
        editEmail = findViewById(R.id.editEmail);
        editPhone = findViewById(R.id.editPhone);
        editDesignation = findViewById(R.id.editDesignation);
        editJoiningDate = findViewById(R.id.editJoiningDate);
        editPassword = findViewById(R.id.editPassword);
        buttonSave = findViewById(R.id.buttonSave);
        progress = findViewById(R.id.progress);
        textError = findViewById(R.id.textError);

        UiUtils.setScreenTitle(this, editing ? R.string.edit_employee : R.string.register_employee_title);
        layoutPassword.setVisibility(editing ? View.GONE : View.VISIBLE);
        findViewById(R.id.textPasswordHelp).setVisibility(editing ? View.GONE : View.VISIBLE);

        // The date is picked from a calendar, not typed
        editJoiningDate.setOnClickListener(v -> pickDate());
        buttonSave.setOnClickListener(v -> save());

        if (editing) {
            loadEmployee();
        }
    }

    private void loadEmployee() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        setLoading(true);
        ApiClient.get(this).employee(bearer, employeeId).enqueue(new SimpleCallback<EmployeeDetail>(this) {
            @Override
            protected void onSuccess(EmployeeDetail e) {
                setLoading(false);
                editName.setText(e.fullName);
                editEmail.setText(e.email);
                editPhone.setText(e.phone);
                editDesignation.setText(e.designation);
                editJoiningDate.setText(e.joiningDate);
            }

            @Override
            protected void onFinishedWithError() {
                setLoading(false);
            }
        });
    }

    private void pickDate() {
        Calendar calendar = Calendar.getInstance();
        String current = text(editJoiningDate);
        if (current.length() == 10) { // yyyy-MM-dd
            calendar.set(Integer.parseInt(current.substring(0, 4)),
                    Integer.parseInt(current.substring(5, 7)) - 1,
                    Integer.parseInt(current.substring(8, 10)));
        }
        new DatePickerDialog(this, (view, year, month, day) ->
                editJoiningDate.setText(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)),
                calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** Checks the form on the phone first, so simple mistakes don't need a server trip. */
    private boolean validate() {
        boolean ok = true;
        for (TextInputLayout layout : new TextInputLayout[]{layoutName, layoutEmail, layoutPhone,
                layoutDesignation, layoutJoiningDate, layoutPassword}) {
            layout.setError(null);
        }
        if (!Validation.isName(text(editName))) {
            layoutName.setError(getString(R.string.error_name));
            ok = false;
        }
        if (!Validation.isEmail(text(editEmail))) {
            layoutEmail.setError(getString(R.string.error_email));
            ok = false;
        }
        if (!Validation.isNepalMobile(text(editPhone))) {
            layoutPhone.setError(getString(R.string.error_phone));
            ok = false;
        }
        if (!Validation.isName(text(editDesignation))) {
            layoutDesignation.setError(getString(R.string.error_designation));
            ok = false;
        }
        if (text(editJoiningDate).isEmpty()) {
            layoutJoiningDate.setError(getString(R.string.error_required));
            ok = false;
        }
        if (employeeId == 0 && !Validation.isPasswordLengthOk(
                editPassword.getText() == null ? "" : editPassword.getText().toString())) {
            layoutPassword.setError(getString(R.string.error_password_length));
            ok = false;
        }
        return ok;
    }

    private void save() {
        textError.setVisibility(View.GONE);
        if (!validate()) {
            return;
        }
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }

        EmployeeRequest request = new EmployeeRequest();
        request.fullName = text(editName);
        request.email = text(editEmail);
        request.phone = text(editPhone);
        request.designation = text(editDesignation);
        request.joiningDate = text(editJoiningDate);
        if (employeeId == 0) {
            request.initialPassword = editPassword.getText() == null ? "" : editPassword.getText().toString();
        }

        setLoading(true);
        SimpleCallback<EmployeeDetail> callback = new SimpleCallback<EmployeeDetail>(this) {
            @Override
            protected void onSuccess(EmployeeDetail saved) {
                if (employeeId == 0) {
                    Toast.makeText(EmployeeFormActivity.this,
                            getString(R.string.employee_registered, saved.employeeCode), Toast.LENGTH_LONG).show();
                    startActivity(EmployeeDetailActivity.intent(EmployeeFormActivity.this, saved.employeeId));
                } else {
                    Toast.makeText(EmployeeFormActivity.this, R.string.saved, Toast.LENGTH_SHORT).show();
                }
                finish();
            }

            @Override
            protected void showError(String message) {
                textError.setText(message); // e.g. "Another employee already uses this email"
                textError.setVisibility(View.VISIBLE);
            }

            @Override
            protected void onFinishedWithError() {
                setLoading(false);
            }
        };

        if (employeeId == 0) {
            ApiClient.get(this).registerEmployee(bearer, request).enqueue(callback);
        } else {
            ApiClient.get(this).updateEmployee(bearer, employeeId, request).enqueue(callback);
        }
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        buttonSave.setEnabled(!loading);
    }

    private static String text(TextInputEditText edit) {
        return edit.getText() == null ? "" : edit.getText().toString().trim();
    }
}
