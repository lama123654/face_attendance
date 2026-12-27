package com.example.attendancesystem.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;
import com.example.attendancesystem.face.FaceTestActivity;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.KioskActivation;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.ApiErrors;
import com.example.attendancesystem.util.AppPrefs;
import com.example.attendancesystem.util.UiUtils;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin: everything about the attendance kiosk on THIS device, on its own page:
 * activate the device, turn kiosk mode on or off, open the attendance screen,
 * and the developer face test. (Moved here from the dashboard.)
 */
public class KioskSettingsActivity extends AppCompatActivity {

    private AppPrefs prefs;
    private TextView textKioskStatus;
    private Button buttonActivateKiosk, buttonDeactivateKiosk;
    private SwitchCompat switchKiosk;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_kiosk_settings);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.kiosk_page_title);

        prefs = new AppPrefs(this);
        textKioskStatus = findViewById(R.id.textKioskStatus);
        buttonActivateKiosk = findViewById(R.id.buttonActivateKiosk);
        buttonDeactivateKiosk = findViewById(R.id.buttonDeactivateKiosk);
        switchKiosk = findViewById(R.id.switchKioskMode);

        buttonActivateKiosk.setOnClickListener(v -> confirmActivateKiosk());
        buttonDeactivateKiosk.setOnClickListener(v -> confirmDeactivateKiosk());
        switchKiosk.setOnCheckedChangeListener((button, on) -> {
            if (!button.isPressed()) {
                return; // changed by code, not by the admin
            }
            prefs.setKioskMode(on);
            Toast.makeText(this, on ? R.string.kiosk_mode_on : R.string.kiosk_mode_off,
                    Toast.LENGTH_LONG).show();
        });
        findViewById(R.id.buttonOpenKiosk).setOnClickListener(v ->
                startActivity(new Intent(this, AttendanceActivity.class)));
        findViewById(R.id.buttonFaceTest).setOnClickListener(v ->
                startActivity(new Intent(this, FaceTestActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        showKioskStatus();
    }

    private void showKioskStatus() {
        boolean activated = prefs.getKioskToken() != null;
        textKioskStatus.setText(activated ? R.string.kiosk_activated_here : R.string.kiosk_not_activated_here);
        textKioskStatus.setTextColor(ContextCompat.getColor(this, activated ? R.color.good_text : R.color.ink_soft));
        textKioskStatus.setBackgroundResource(activated ? R.drawable.bg_pill_good : R.drawable.bg_pill_neutral);
        buttonActivateKiosk.setText(activated ? R.string.reactivate_kiosk_button : R.string.activate_kiosk_button);
        buttonDeactivateKiosk.setVisibility(activated ? android.view.View.VISIBLE : android.view.View.GONE);
        switchKiosk.setEnabled(activated); // kiosk mode only on an activated device
        switchKiosk.setChecked(activated && prefs.isKioskMode());
        findViewById(R.id.buttonOpenKiosk).setEnabled(activated);
    }

    private void confirmActivateKiosk() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.activate_kiosk_title)
                .setMessage(R.string.activate_kiosk_message)
                .setPositiveButton(R.string.activate, (d, which) -> activateKiosk())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /**
     * Stops this device being the attendance kiosk: removes its kiosk key (kept only
     * on this device) and turns kiosk mode off. It can be activated again later.
     */
    private void confirmDeactivateKiosk() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.deactivate_kiosk_title)
                .setMessage(R.string.deactivate_kiosk_message)
                .setPositiveButton(R.string.deactivate_kiosk_confirm, (d, which) -> {
                    prefs.setKioskToken(null); // also turns kiosk mode off
                    prefs.setKioskMode(false);
                    showKioskStatus();
                    Toast.makeText(this, R.string.kiosk_deactivated_toast, Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void activateKiosk() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).activateKiosk(bearer).enqueue(new Callback<KioskActivation>() {
            @Override
            public void onResponse(Call<KioskActivation> call, Response<KioskActivation> response) {
                if (isFinishing()) {
                    return;
                }
                KioskActivation body = response.body();
                if (response.isSuccessful() && body != null) {
                    prefs.setKioskToken(body.kioskToken);
                    showKioskStatus();
                    Toast.makeText(KioskSettingsActivity.this, R.string.kiosk_activated_toast,
                            Toast.LENGTH_LONG).show();
                } else if (ApiErrors.isLoggedOut(response)) {
                    AdminSession.expired(KioskSettingsActivity.this);
                } else {
                    Toast.makeText(KioskSettingsActivity.this,
                            ApiErrors.message(KioskSettingsActivity.this, response), Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(Call<KioskActivation> call, Throwable error) {
                if (!isFinishing()) {
                    Toast.makeText(KioskSettingsActivity.this,
                            ApiErrors.unreachable(KioskSettingsActivity.this), Toast.LENGTH_LONG).show();
                }
            }
        });
    }
}
