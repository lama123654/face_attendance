package com.example.attendancesystem.util;

import android.content.Context;
import android.content.SharedPreferences;

import okhttp3.HttpUrl;

/**
 * Settings stored on this device: the server address and the login tokens.
 * Each section has its own token, so one phone can be used for all three
 * sections during testing.
 */
public class AppPrefs {

    /** Inside the emulator, 10.0.2.2 means "the laptop running the emulator". */
    public static final String DEFAULT_SERVER_URL = "http://10.0.2.2:8000/";

    private static final String FILE_NAME = "attendance_prefs";
    private static final String KEY_SERVER_URL = "server_url";
    private static final String KEY_ADMIN_TOKEN = "admin_token";
    private static final String KEY_EMPLOYEE_TOKEN = "employee_token";
    private static final String KEY_KIOSK_TOKEN = "kiosk_token";
    private static final String KEY_EMPLOYEE_MUST_CHANGE = "employee_must_change_password";
    private static final String KEY_KIOSK_MODE = "kiosk_mode";

    private final SharedPreferences prefs;

    public AppPrefs(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
    }

    // ----- Server address -----

    public String getServerUrl() {
        return prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL);
    }

    public void setServerUrl(String url) {
        prefs.edit().putString(KEY_SERVER_URL, url).apply();
    }

    // ----- Tokens (null means "not logged in") -----

    public String getAdminToken() {
        return prefs.getString(KEY_ADMIN_TOKEN, null);
    }

    public void setAdminToken(String token) {
        save(KEY_ADMIN_TOKEN, token);
    }

    public String getEmployeeToken() {
        return prefs.getString(KEY_EMPLOYEE_TOKEN, null);
    }

    public void setEmployeeToken(String token) {
        save(KEY_EMPLOYEE_TOKEN, token);
    }

    /** True after logging in with the first password given by the admin. */
    public boolean employeeMustChangePassword() {
        return prefs.getBoolean(KEY_EMPLOYEE_MUST_CHANGE, false);
    }

    public void setEmployeeMustChangePassword(boolean mustChange) {
        prefs.edit().putBoolean(KEY_EMPLOYEE_MUST_CHANGE, mustChange).apply();
    }

    public String getKioskToken() {
        return prefs.getString(KEY_KIOSK_TOKEN, null);
    }

    public void setKioskToken(String token) {
        save(KEY_KIOSK_TOKEN, token);
        if (token == null) {
            setKioskMode(false); // no activation = no kiosk mode
        }
    }

    /**
     * Kiosk mode: the app opens straight into Attendance and can only be left
     * by an admin. Only possible on an activated kiosk device.
     */
    public boolean isKioskMode() {
        return prefs.getBoolean(KEY_KIOSK_MODE, false) && getKioskToken() != null;
    }

    public void setKioskMode(boolean on) {
        prefs.edit().putBoolean(KEY_KIOSK_MODE, on).apply();
    }

    private void save(String key, String value) {
        if (value == null) {
            prefs.edit().remove(key).apply();
        } else {
            prefs.edit().putString(key, value).apply();
        }
    }

    /** The backend expects tokens in this form: "Bearer <token>". */
    public static String bearer(String token) {
        return "Bearer " + token;
    }

    /**
     * Turns what the user typed into a proper address, e.g.
     * "192.168.1.10:8000" -> "http://192.168.1.10:8000/".
     * Returns null if it isn't a valid address.
     */
    public static String cleanServerUrl(String input) {
        if (input == null) {
            return null;
        }
        String url = input.trim();
        if (url.isEmpty()) {
            return null;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "http://" + url;
        }
        if (!url.endsWith("/")) {
            url = url + "/";
        }
        try {
            HttpUrl.get(url); // throws if the address is invalid
            return url;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
