package com.example.attendancesystem.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.AdminLoginRequest;
import com.example.attendancesystem.network.AdminLoginResponse;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.EmployeeLoginRequest;
import com.example.attendancesystem.network.EmployeeLoginResponse;
import com.example.attendancesystem.util.ApiErrors;
import com.example.attendancesystem.util.AppPrefs;
import com.example.attendancesystem.util.UiUtils;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * One login screen used by both sections:
 * Admin (username + password) and Employee (Employee ID + password).
 */
public class LoginActivity extends AppCompatActivity {

    private static final String EXTRA_ROLE = "role";
    public static final String ROLE_ADMIN = "admin";
    public static final String ROLE_EMPLOYEE = "employee";

    private String role;
    private AppPrefs prefs;

    private TextInputLayout layoutUser;
    private TextInputLayout layoutPassword;
    private TextInputEditText editUser;
    private TextInputEditText editPassword;
    private Button buttonLogin;
    private ProgressBar progress;
    private TextView textError;

    public static Intent intent(Context context, String role) {
        return new Intent(context, LoginActivity.class).putExtra(EXTRA_ROLE, role);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_login);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        prefs = new AppPrefs(this);
        role = getIntent().getStringExtra(EXTRA_ROLE);
        if (role == null) {
            role = ROLE_EMPLOYEE;
        }

        layoutUser = findViewById(R.id.layoutUser);
        layoutPassword = findViewById(R.id.layoutPassword);
        editUser = findViewById(R.id.editUser);
        editPassword = findViewById(R.id.editPassword);
        buttonLogin = findViewById(R.id.buttonLogin);
        progress = findViewById(R.id.progress);
        textError = findViewById(R.id.textError);

        boolean isAdmin = ROLE_ADMIN.equals(role);
        UiUtils.setScreenTitle(this, isAdmin ? R.string.login_title_admin : R.string.login_title_employee);
        layoutUser.setHint(isAdmin ? R.string.hint_username : R.string.hint_employee_id);

        buttonLogin.setOnClickListener(v -> attemptLogin());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Always start empty, so one person's ID or password is never shown to the next person
        editUser.setText("");
        editPassword.setText("");
        editUser.requestFocus();
    }

    private void attemptLogin() {
        String user = text(editUser);
        String password = text(editPassword);

        layoutUser.setError(null);
        layoutPassword.setError(null);
        textError.setVisibility(View.GONE);

        if (user.isEmpty()) {
            layoutUser.setError(getString(R.string.error_required));
            return;
        }
        if (password.isEmpty()) {
            layoutPassword.setError(getString(R.string.error_required));
            return;
        }

        setLoading(true);
        if (ROLE_ADMIN.equals(role)) {
            loginAdmin(user, password);
        } else {
            loginEmployee(user.toUpperCase(), password);
        }
    }

    private void loginAdmin(String username, String password) {
        ApiClient.get(this).adminLogin(new AdminLoginRequest(username, password))
                .enqueue(new Callback<AdminLoginResponse>() {
                    @Override
                    public void onResponse(Call<AdminLoginResponse> call,
                                           Response<AdminLoginResponse> response) {
                        setLoading(false);
                        AdminLoginResponse body = response.body();
                        if (response.isSuccessful() && body != null) {
                            prefs.setAdminToken(body.accessToken);
                            startActivity(new Intent(LoginActivity.this, AdminHomeActivity.class));
                            finish();
                        } else {
                            showError(ApiErrors.message(LoginActivity.this, response));
                        }
                    }

                    @Override
                    public void onFailure(Call<AdminLoginResponse> call, Throwable error) {
                        setLoading(false);
                        showError(ApiErrors.unreachable(LoginActivity.this));
                    }
                });
    }

    private void loginEmployee(String employeeCode, String password) {
        ApiClient.get(this).employeeLogin(new EmployeeLoginRequest(employeeCode, password))
                .enqueue(new Callback<EmployeeLoginResponse>() {
                    @Override
                    public void onResponse(Call<EmployeeLoginResponse> call,
                                           Response<EmployeeLoginResponse> response) {
                        setLoading(false);
                        EmployeeLoginResponse body = response.body();
                        if (response.isSuccessful() && body != null) {
                            prefs.setEmployeeToken(body.accessToken);
                            prefs.setEmployeeMustChangePassword(body.mustChangePassword);
                            // A first password from the admin must be changed before anything else
                            startActivity(body.mustChangePassword
                                    ? EmployeeChangePasswordActivity.intent(LoginActivity.this, true)
                                    : new Intent(LoginActivity.this, EmployeeHomeActivity.class));
                            finish();
                        } else {
                            showError(ApiErrors.message(LoginActivity.this, response));
                        }
                    }

                    @Override
                    public void onFailure(Call<EmployeeLoginResponse> call, Throwable error) {
                        setLoading(false);
                        showError(ApiErrors.unreachable(LoginActivity.this));
                    }
                });
    }

    private void setLoading(boolean loading) {
        if (isFinishing()) {
            return;
        }
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        buttonLogin.setEnabled(!loading);
    }

    private void showError(String message) {
        if (isFinishing()) {
            return;
        }
        textError.setText(message);
        textError.setVisibility(View.VISIBLE);
    }

    private static String text(TextInputEditText edit) {
        return edit.getText() == null ? "" : edit.getText().toString().trim();
    }
}
