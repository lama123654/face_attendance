package com.example.attendancesystem.util;

import android.app.Activity;
import android.widget.Toast;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * A Retrofit callback for Admin and Employee screens that handles the common cases once:
 * expired login, error messages and "can't reach the server".
 * Screens only write what happens on success.
 */
public abstract class SimpleCallback<T> implements Callback<T> {

    private final Activity activity;
    private final boolean employeeSection;

    /** For Admin screens. */
    protected SimpleCallback(Activity activity) {
        this(activity, false);
    }

    /** employeeSection = true for Employee screens (an expired login goes to the employee login). */
    protected SimpleCallback(Activity activity, boolean employeeSection) {
        this.activity = activity;
        this.employeeSection = employeeSection;
    }

    protected abstract void onSuccess(T body);

    /** Called after an error message is shown, e.g. to re-enable a button. */
    protected void onFinishedWithError() {
    }

    /** Override to show errors somewhere other than a Toast. */
    protected void showError(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onResponse(Call<T> call, Response<T> response) {
        if (activity.isFinishing() || call.isCanceled()) {
            return;
        }
        if (response.isSuccessful() && response.body() != null) {
            onSuccess(response.body());
        } else if (response.code() == 401) {
            if (employeeSection) {
                EmployeeSession.expired(activity);
            } else {
                AdminSession.expired(activity);
            }
        } else {
            showError(ApiErrors.message(activity, response));
            onFinishedWithError();
        }
    }

    @Override
    public void onFailure(Call<T> call, Throwable error) {
        if (activity.isFinishing() || call.isCanceled()) {
            return;
        }
        showError(ApiErrors.unreachable(activity));
        onFinishedWithError();
    }
}
