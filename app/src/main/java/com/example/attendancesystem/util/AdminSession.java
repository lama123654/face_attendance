package com.example.attendancesystem.util;

import android.app.Activity;
import android.widget.Toast;

import com.example.attendancesystem.R;
import com.example.attendancesystem.ui.LoginActivity;

/** Shared login handling for every Admin screen. */
public final class AdminSession {

    private AdminSession() {
    }

    /** The "Bearer ..." header, or null after sending the user to the login screen. */
    public static String bearerOrLogin(Activity activity) {
        String token = new AppPrefs(activity).getAdminToken();
        if (token == null) {
            expired(activity);
            return null;
        }
        return AppPrefs.bearer(token);
    }

    /** The login is no longer valid: forget it and show the login screen. */
    public static void expired(Activity activity) {
        new AppPrefs(activity).setAdminToken(null);
        Toast.makeText(activity, R.string.session_expired, Toast.LENGTH_LONG).show();
        activity.startActivity(LoginActivity.intent(activity, LoginActivity.ROLE_ADMIN));
        activity.finish();
    }
}
