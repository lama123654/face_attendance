package com.example.attendancesystem.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.ChangePasswordRequest;
import com.example.attendancesystem.network.MessageResponse;
import com.example.attendancesystem.util.AppPrefs;
import com.example.attendancesystem.util.EmployeeSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;
import com.example.attendancesystem.util.Validation;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Employee: change my password.
 * "Required" mode is used after the first login: the employee can't skip it;
 * pressing Back logs them out instead.
 */
public class EmployeeChangePasswordActivity extends AppCompatActivity {

    private static final String EXTRA_REQUIRED = "required";

    private boolean required;
    private TextInputLayout layoutCurrent, layoutNew, layoutConfirm;
    private TextInputEditText editCurrent, editNew, editConfirm;
    private TextView textError;
    private Button buttonSave;
    private ProgressBar progress;

    public static Intent intent(Context context, boolean required) {
        return new Intent(context, EmployeeChangePasswordActivity.class).putExtra(EXTRA_REQUIRED, required);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_change_password);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.change_password);

        required = getIntent().getBooleanExtra(EXTRA_REQUIRED, false);
        findViewById(R.id.textRequired).setVisibility(required ? View.VISIBLE : View.GONE);

        layoutCurrent = findViewById(R.id.layoutCurrent);
        layoutNew = findViewById(R.id.layoutNew);
        layoutConfirm = findViewById(R.id.layoutConfirm);
        editCurrent = findViewById(R.id.editCurrent);
        editNew = findViewById(R.id.editNew);
        editConfirm = findViewById(R.id.editConfirm);
        textError = findViewById(R.id.textError);
        buttonSave = findViewById(R.id.buttonSave);
        progress = findViewById(R.id.progress);
        buttonSave.setOnClickListener(v -> save());

        if (required) {
            // Back = log out, so the first password can't be kept by skipping this screen
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    EmployeeSession.logout(EmployeeChangePasswordActivity.this);
                    Toast.makeText(EmployeeChangePasswordActivity.this, R.string.logged_out_password_required,
                            Toast.LENGTH_LONG).show();
                    finish();
                }
            });
        }
    }

    private void save() {
        String current = text(editCurrent);
        String newPassword = text(editNew);
        String confirm = text(editConfirm);
        textError.setVisibility(View.GONE);

        boolean ok = check(layoutCurrent, !current.isEmpty(), R.string.error_required)
                & check(layoutNew, Validation.isPasswordLengthOk(newPassword), R.string.error_password_length)
                & check(layoutConfirm, newPassword.equals(confirm), R.string.error_password_match);
        if (ok && newPassword.equals(current)) {
            ok = check(layoutNew, false, R.string.error_password_same);
        }
        if (!ok) {
            return;
        }
        String bearer = EmployeeSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        progress.setVisibility(View.VISIBLE);
        buttonSave.setEnabled(false);
        ApiClient.get(this).changeEmployeePassword(bearer, new ChangePasswordRequest(current, newPassword))
                .enqueue(new SimpleCallback<MessageResponse>(this, true) {
                    @Override
                    protected void onSuccess(MessageResponse body) {
                        new AppPrefs(EmployeeChangePasswordActivity.this).setEmployeeMustChangePassword(false);
                        Toast.makeText(EmployeeChangePasswordActivity.this, R.string.password_changed,
                                Toast.LENGTH_LONG).show();
                        if (required) {
                            startActivity(new Intent(EmployeeChangePasswordActivity.this,
                                    EmployeeHomeActivity.class));
                        }
                        finish();
                    }

                    @Override
                    protected void showError(String message) {
                        if (message.toLowerCase().contains("current password")) {
                            layoutCurrent.setError(message);
                        } else {
                            layoutNew.setError(message);
                        }
                        textError.setText(message); // e.g. "Current password is incorrect"
                        textError.setVisibility(View.VISIBLE);
                        Toast.makeText(EmployeeChangePasswordActivity.this, message, Toast.LENGTH_LONG).show();
                    }

                    @Override
                    protected void onFinishedWithError() {
                        progress.setVisibility(View.GONE);
                        buttonSave.setEnabled(true);
                    }
                });
    }

    private boolean check(TextInputLayout layout, boolean ok, int errorRes) {
        layout.setError(ok ? null : getString(errorRes));
        return ok;
    }

    private static String text(TextInputEditText edit) {
        return edit.getText() == null ? "" : edit.getText().toString();
    }
}
