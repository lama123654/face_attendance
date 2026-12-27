package com.example.attendancesystem.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.AdminAccount;
import com.example.attendancesystem.network.AdminCreateRequest;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.ChangePasswordRequest;
import com.example.attendancesystem.network.MessageResponse;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;
import com.example.attendancesystem.util.Validation;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

/**
 * Admin: list, add, deactivate and reactivate admin accounts (all admins are equal),
 * and change your own password. The backend refuses to deactivate the last active admin.
 */
public class AdminAccountsActivity extends AppCompatActivity {

    private LinearLayout listAdmins;
    private TextView textInfo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_accounts);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.menu_admins);

        listAdmins = findViewById(R.id.listAdmins);
        textInfo = findViewById(R.id.textInfo);
        findViewById(R.id.buttonAddAdmin).setOnClickListener(v -> showCreateDialog());
        findViewById(R.id.buttonChangePassword).setOnClickListener(v -> showChangePasswordDialog());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAdmins();
    }

    private void loadAdmins() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).admins(bearer).enqueue(new SimpleCallback<List<AdminAccount>>(this) {
            @Override
            protected void onSuccess(List<AdminAccount> admins) {
                listAdmins.removeAllViews();
                for (AdminAccount admin : admins) {
                    addRow(admin);
                }
                textInfo.setText(getString(R.string.admins_count, admins.size()));
            }
        });
    }

    private void addRow(AdminAccount admin) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_admin, listAdmins, false);
        ((TextView) row.findViewById(R.id.textName)).setText(
                getString(R.string.name_with_code, admin.fullName, admin.username));
        ((TextView) row.findViewById(R.id.textEmail)).setText(admin.email);
        TextView status = row.findViewById(R.id.textStatus);
        status.setText(admin.isActive() ? R.string.active : R.string.inactive);
        status.setTextColor(ContextCompat.getColor(this,
                admin.isActive() ? android.R.color.holo_green_dark : android.R.color.darker_gray));
        Button button = row.findViewById(R.id.buttonToggle);
        button.setText(admin.isActive() ? R.string.deactivate_short : R.string.reactivate_short);
        button.setOnClickListener(v -> confirmToggle(admin));
        listAdmins.addView(row);
    }

    // ---------- Activate / deactivate ----------

    private void confirmToggle(AdminAccount admin) {
        boolean deactivating = admin.isActive();
        new AlertDialog.Builder(this)
                .setTitle(deactivating ? R.string.deactivate_title : R.string.reactivate_title)
                .setMessage(getString(deactivating ? R.string.deactivate_admin_message
                        : R.string.reactivate_admin_message, admin.fullName))
                .setPositiveButton(deactivating ? R.string.deactivate_short : R.string.reactivate_short,
                        (d, which) -> toggle(admin, deactivating))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void toggle(AdminAccount admin, boolean deactivate) {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        SimpleCallback<AdminAccount> callback = new SimpleCallback<AdminAccount>(this) {
            @Override
            protected void onSuccess(AdminAccount updated) {
                Toast.makeText(AdminAccountsActivity.this, R.string.saved, Toast.LENGTH_SHORT).show();
                loadAdmins(); // if you deactivated yourself, the next request logs you out
            }
            // Errors such as "You can't deactivate the last active admin" appear as a message
        };
        if (deactivate) {
            ApiClient.get(this).deactivateAdmin(bearer, admin.adminId).enqueue(callback);
        } else {
            ApiClient.get(this).reactivateAdmin(bearer, admin.adminId).enqueue(callback);
        }
    }

    // ---------- Add admin ----------

    private void showCreateDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_create_admin, null);
        TextInputLayout layoutName = view.findViewById(R.id.layoutName);
        TextInputLayout layoutUsername = view.findViewById(R.id.layoutUsername);
        TextInputLayout layoutEmail = view.findViewById(R.id.layoutEmail);
        TextInputLayout layoutPassword = view.findViewById(R.id.layoutPassword);
        TextInputLayout layoutConfirm = view.findViewById(R.id.layoutConfirm);
        TextView textError = view.findViewById(R.id.textError);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.add_admin)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = text(view, R.id.editName).trim();
            String username = text(view, R.id.editUsername).trim();
            String email = text(view, R.id.editEmail).trim();
            String password = text(view, R.id.editPassword);
            String confirm = text(view, R.id.editConfirm);

            boolean ok = check(layoutName, Validation.isName(name), R.string.error_name)
                    & check(layoutUsername, Validation.isUsername(username), R.string.error_username)
                    & check(layoutEmail, Validation.isEmail(email), R.string.error_email)
                    & check(layoutPassword, Validation.isPasswordLengthOk(password), R.string.error_password_length)
                    & check(layoutConfirm, password.equals(confirm), R.string.error_password_match);
            if (!ok) {
                return;
            }
            AdminCreateRequest request = new AdminCreateRequest();
            request.fullName = name;
            request.username = username;
            request.email = email;
            request.password = password;
            createAdmin(request, dialog, textError);
        }));
        dialog.show();
    }

    private void createAdmin(AdminCreateRequest request, AlertDialog dialog, TextView errorView) {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).createAdmin(bearer, request).enqueue(new SimpleCallback<AdminAccount>(this) {
            @Override
            protected void onSuccess(AdminAccount created) {
                dialog.dismiss();
                Toast.makeText(AdminAccountsActivity.this,
                        getString(R.string.admin_created, created.username), Toast.LENGTH_LONG).show();
                loadAdmins();
            }

            @Override
            protected void showError(String message) {
                errorView.setText(message); // e.g. "This username is already taken"
                errorView.setVisibility(View.VISIBLE);
                Toast.makeText(AdminAccountsActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    // ---------- Change my password ----------

    private void showChangePasswordDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_change_password, null);
        TextInputLayout layoutCurrent = view.findViewById(R.id.layoutCurrent);
        TextInputLayout layoutNew = view.findViewById(R.id.layoutNew);
        TextInputLayout layoutConfirm = view.findViewById(R.id.layoutConfirm);
        TextView textError = view.findViewById(R.id.textError);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.change_my_password)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String current = text(view, R.id.editCurrent);
            String newPassword = text(view, R.id.editNew);
            String confirm = text(view, R.id.editConfirm);

            boolean ok = check(layoutCurrent, !current.isEmpty(), R.string.error_required)
                    & check(layoutNew, Validation.isPasswordLengthOk(newPassword), R.string.error_password_length)
                    & check(layoutConfirm, newPassword.equals(confirm), R.string.error_password_match);
            if (ok && newPassword.equals(current)) {
                ok = check(layoutNew, false, R.string.error_password_same);
            }
            if (!ok) {
                return;
            }
            String bearer = AdminSession.bearerOrLogin(this);
            if (bearer == null) {
                return;
            }
            ApiClient.get(this).changeAdminPassword(bearer, new ChangePasswordRequest(current, newPassword))
                    .enqueue(new SimpleCallback<MessageResponse>(this) {
                        @Override
                        protected void onSuccess(MessageResponse body) {
                            dialog.dismiss();
                            Toast.makeText(AdminAccountsActivity.this, R.string.password_changed,
                                    Toast.LENGTH_LONG).show();
                        }

                        @Override
                        protected void showError(String message) {
                            // Shown on the field (visible above the keyboard) and as a pop-up
                            if (message.toLowerCase().contains("current password")) {
                                layoutCurrent.setError(message);
                            } else {
                                layoutNew.setError(message);
                            }
                            textError.setText(message);
                            textError.setVisibility(View.VISIBLE);
                            Toast.makeText(AdminAccountsActivity.this, message, Toast.LENGTH_LONG).show();
                        }
                    });
        }));
        dialog.show();
    }

    // ---------- Helpers ----------

    /** Shows or clears a field's error. Returns whether the field is fine. */
    private boolean check(TextInputLayout layout, boolean ok, int errorRes) {
        layout.setError(ok ? null : getString(errorRes));
        return ok;
    }

    private static String text(View parent, int editId) {
        TextInputEditText edit = parent.findViewById(editId);
        return edit.getText() == null ? "" : edit.getText().toString();
    }
}
