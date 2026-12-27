package com.example.attendancesystem.util;

import android.app.Activity;
import android.widget.Toast;

import com.example.attendancesystem.R;
import com.example.attendancesystem.ui.LoginActivity;

/** Shared login handling for every Employee screen. */
public final class EmployeeSession {

    private EmployeeSession() {
    }

    /** The "Bearer ..." header, or null after sending the user to the login screen. */
    public static String bearerOrLogin(Activity activity) {
        String token = new AppPrefs(activity).getEmployeeToken();
        if (token == null) {
            expired(activity);
            return null;
        }
        return AppPrefs.bearer(token);
    }

    /** The login is no longer valid (expired or deactivated): log out and show the login screen. */
    public static void expired(Activity activity) {
        logout(activity);
        Toast.makeText(activity, R.string.session_expired, Toast.LENGTH_LONG).show();
        activity.startActivity(LoginActivity.intent(activity, LoginActivity.ROLE_EMPLOYEE));
        activity.finish();
    }

    public static void logout(Activity activity) {
        AppPrefs prefs = new AppPrefs(activity);
        prefs.setEmployeeToken(null);
        prefs.setEmployeeMustChangePassword(false);
    }
}
