package com.example.attendancesystem;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.text.InputType;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.HealthResponse;
import com.example.attendancesystem.ui.AdminHomeActivity;
import com.example.attendancesystem.ui.AttendanceActivity;
import com.example.attendancesystem.ui.EmployeeHomeActivity;
import com.example.attendancesystem.ui.LoginActivity;
import com.example.attendancesystem.util.AppPrefs;
import com.example.attendancesystem.util.UiUtils;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Home screen: the three sections of the app and the server connection status.
 */
public class MainActivity extends AppCompatActivity {

    /** Set when an admin leaves the kiosk on purpose, so the home screen stays open. */
    public static final String EXTRA_STAY_HOME = "stay_home";

    private static final String TAG = "ServerCheck";

    private TextView textServerStatus;
    private AppPrefs prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Kiosk device: go straight to the attendance screen
        if (new AppPrefs(this).isKioskMode() && !getIntent().getBooleanExtra(EXTRA_STAY_HOME, false)) {
            startActivity(new Intent(this, AttendanceActivity.class));
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        prefs = new AppPrefs(this);
        textServerStatus = findViewById(R.id.textServerStatus);

        Button buttonAttendance = findViewById(R.id.buttonAttendance);
        View buttonEmployee = findViewById(R.id.buttonEmployee); // a card, not a button
        View buttonAdmin = findViewById(R.id.buttonAdmin);
        Button buttonServer = findViewById(R.id.buttonServerSettings);

        buttonAttendance.setOnClickListener(v ->
                startActivity(new Intent(this, AttendanceActivity.class)));

        // If already logged in, go straight to that section's home screen
        buttonEmployee.setOnClickListener(v -> startActivity(prefs.getEmployeeToken() != null
                ? new Intent(this, EmployeeHomeActivity.class)
                : LoginActivity.intent(this, LoginActivity.ROLE_EMPLOYEE)));
        buttonAdmin.setOnClickListener(v -> startActivity(prefs.getAdminToken() != null
                ? new Intent(this, AdminHomeActivity.class)
                : LoginActivity.intent(this, LoginActivity.ROLE_ADMIN)));

        buttonServer.setOnClickListener(v -> showServerDialog());
        textServerStatus.setOnClickListener(v -> checkConnection());
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkConnection();
    }

    /** Calls GET /health and shows the result on the home screen. */
    private void checkConnection() {
        showStatus(getString(R.string.status_checking), android.R.color.darker_gray);

        ApiClient.get(this).health().enqueue(new Callback<HealthResponse>() {
            @Override
            public void onResponse(Call<HealthResponse> call, Response<HealthResponse> response) {
                if (isFinishing()) {
                    return;
                }
                HealthResponse body = response.body();
                if (response.isSuccessful() && body != null && "connected".equals(body.database)) {
                    showStatus(getString(R.string.status_connected), android.R.color.holo_green_dark);
                } else if (response.code() == 503) {
                    showStatus(getString(R.string.status_no_database), android.R.color.holo_orange_dark);
                } else {
                    showStatus(getString(R.string.status_server_error, response.code()),
                            android.R.color.holo_red_dark);
                }
            }

            @Override
            public void onFailure(Call<HealthResponse> call, Throwable error) {
                if (isFinishing()) {
                    return;
                }
                // The exact reason goes to Logcat (search "ServerCheck") and to the screen
                Log.e(TAG, "Can't reach " + prefs.getServerUrl(), error);
                showStatus(getString(R.string.status_unreachable, prefs.getServerUrl())
                                + "\n\n" + error.getClass().getSimpleName() + ": " + error.getMessage(),
                        android.R.color.holo_red_dark);
            }
        });
    }

    private void showStatus(String message, int colorRes) {
        textServerStatus.setText(message);
        // A coloured pill: green = connected, orange = no database, red = problem, grey = checking
        int textColor, background;
        if (colorRes == android.R.color.holo_green_dark) {
            textColor = R.color.good_text;
            background = R.drawable.bg_pill_good;
        } else if (colorRes == android.R.color.holo_orange_dark) {
            textColor = R.color.warn_text;
            background = R.drawable.bg_pill_warn;
        } else if (colorRes == android.R.color.holo_red_dark) {
            textColor = R.color.bad_text;
            background = R.drawable.bg_pill_bad;
        } else {
            textColor = R.color.ink_soft;
            background = R.drawable.bg_pill_neutral;
        }
        textServerStatus.setTextColor(ContextCompat.getColor(this, textColor));
        textServerStatus.setBackgroundResource(background);
    }

    /** Lets the user change the server address, e.g. to the laptop's Wi-Fi address. */
    private void showServerDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(prefs.getServerUrl());
        input.setSelection(input.getText().length());

        int padding = (int) (20 * getResources().getDisplayMetrics().density);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.server_dialog_title)
                .setMessage(R.string.server_dialog_message)
                .setView(input)
                .setPositiveButton(R.string.save, null)
                .setNeutralButton(R.string.reset, (d, which) -> {
                    prefs.setServerUrl(AppPrefs.DEFAULT_SERVER_URL);
                    checkConnection();
                })
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> {
            if (input.getParent() instanceof android.view.View) {
                ((android.view.View) input.getParent()).setPadding(padding, 0, padding, 0);
            }
            // Handled here so the dialog stays open if the address is invalid
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String url = AppPrefs.cleanServerUrl(input.getText().toString());
                if (url == null) {
                    input.setError(getString(R.string.server_invalid));
                    return;
                }
                prefs.setServerUrl(url);
                dialog.dismiss();
                checkConnection();
            });
        });
        dialog.show();
    }
}
