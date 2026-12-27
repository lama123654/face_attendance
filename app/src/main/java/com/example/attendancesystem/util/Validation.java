package com.example.attendancesystem.util;

import android.util.Patterns;

/**
 * Input rules shared by all forms. They match the backend's rules, so
 * mistakes are caught on the phone before anything is sent.
 */
public final class Validation {

    private Validation() {
    }

    // Nepal mobile: 10 digits starting with 9, optionally with +977 (spaces/dashes ignored)
    private static final String NEPAL_MOBILE = "^(\\+977)?9\\d{9}$";
    // Admin usernames: 3-50 letters, digits, "_" or "."
    private static final String USERNAME = "^[A-Za-z0-9_.]{3,50}$";

    public static final int MIN_PASSWORD_LENGTH = 8;
    public static final int MAX_PASSWORD_BYTES = 72; // bcrypt limit used by the backend
    public static final int MIN_REASON_LENGTH = 5;

    public static boolean isEmail(String value) {
        return value != null && value.length() <= 150 && Patterns.EMAIL_ADDRESS.matcher(value).matches();
    }

    public static boolean isNepalMobile(String value) {
        return value != null && value.replaceAll("[ -]", "").matches(NEPAL_MOBILE);
    }

    public static boolean isUsername(String value) {
        return value != null && value.matches(USERNAME);
    }

    public static boolean isName(String value) {
        return value != null && value.trim().length() >= 2 && value.trim().length() <= 100;
    }

    /** At least 8 characters, and not over the 72-byte limit of the password hashing. */
    public static boolean isPasswordLengthOk(String value) {
        return value != null && value.length() >= MIN_PASSWORD_LENGTH
                && value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES;
    }
}
