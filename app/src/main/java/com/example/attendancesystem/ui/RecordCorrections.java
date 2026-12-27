package com.example.attendancesystem.ui;

import android.app.TimePickerDialog;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.CheckinCorrectionRequest;
import com.example.attendancesystem.network.CheckoutCorrectionRequest;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.TimeFormat;
import com.example.attendancesystem.util.Validation;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * The two admin corrections, shared by Attendance records and an employee's attendance page:
 * add a missing check-out, or add a missing check-in. Both need a time and a reason.
 * onSaved runs after the server accepts the correction (e.g. to reload the list).
 */
public final class RecordCorrections {

    private RecordCorrections() {
    }

    /** Missing check-in: the admin enters the time the employee actually arrived. */
    public static void correctCheckin(AppCompatActivity a, AttendanceRecord record, Runnable onSaved) {
        View view = LayoutInflater.from(a).inflate(R.layout.dialog_correct_checkout, null);
        TextView textInfo = view.findViewById(R.id.textInfo);
        Button buttonTime = view.findViewById(R.id.buttonTime);
        TextView textTimeError = view.findViewById(R.id.textTimeError);
        TextInputLayout layoutReason = view.findViewById(R.id.layoutReason);
        TextInputEditText editReason = view.findViewById(R.id.editReason);

        textInfo.setText(a.getString(R.string.correct_checkin_info, record.fullName, record.employeeCode,
                record.attendanceDate, TimeFormat.time(record.checkOutTime)));
        buttonTime.setText(R.string.choose_checkin_time);
        int checkOutMinutes = DateUtils.minutesOfDay(record.checkOutTime);
        final int[] chosenMinutes = {-1}; // -1 = not chosen yet

        buttonTime.setOnClickListener(v -> new TimePickerDialog(a, (picker, hour, minute) -> {
            chosenMinutes[0] = hour * 60 + minute;
            buttonTime.setText(a.getString(R.string.checkin_time_chosen, DateUtils.time(hour, minute)));
            textTimeError.setVisibility(View.GONE);
        }, 9, 0, true).show());

        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle(R.string.correct_checkin_title)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            // Check on the phone first (the backend checks again)
            boolean ok = true;
            if (chosenMinutes[0] < 0) {
                textTimeError.setText(R.string.error_choose_checkin_time);
                textTimeError.setVisibility(View.VISIBLE);
                ok = false;
            } else if (chosenMinutes[0] >= checkOutMinutes) {
                textTimeError.setText(R.string.error_checkin_before_checkout);
                textTimeError.setVisibility(View.VISIBLE);
                ok = false;
            }
            String reason = editReason.getText() == null ? "" : editReason.getText().toString().trim();
            if (reason.length() < Validation.MIN_REASON_LENGTH) {
                layoutReason.setError(a.getString(R.string.error_reason));
                ok = false;
            } else {
                layoutReason.setError(null);
            }
            if (ok) {
                String checkin = record.attendanceDate + "T"
                        + DateUtils.time(chosenMinutes[0] / 60, chosenMinutes[0] % 60) + ":00";
                saveCheckinCorrection(a, record, checkin, reason, dialog, textTimeError, onSaved);
            }
        }));
        dialog.show();
    }

    private static void saveCheckinCorrection(AppCompatActivity a, AttendanceRecord record, String checkin,
                                              String reason, AlertDialog dialog, TextView errorView,
                                              Runnable onSaved) {
        String bearer = AdminSession.bearerOrLogin(a);
        if (bearer == null) {
            return;
        }
        ApiClient.get(a).correctCheckin(bearer, record.attendanceId,
                new CheckinCorrectionRequest(checkin, reason)).enqueue(new SimpleCallback<AttendanceRecord>(a) {
            @Override
            protected void onSuccess(AttendanceRecord updated) {
                dialog.dismiss();
                Toast.makeText(a,
                        a.getString(R.string.correction_saved, updated.workingHours), Toast.LENGTH_LONG).show();
                onSaved.run();
            }

            @Override
            protected void showError(String message) {
                errorView.setText(message); // e.g. "Check-in must be before the check-out time"
                errorView.setVisibility(View.VISIBLE);
            }
        });
    }

    /** Missing check-out: the admin enters the time the employee actually left. */
    public static void correctCheckout(AppCompatActivity a, AttendanceRecord record, Runnable onSaved) {
        View view = LayoutInflater.from(a).inflate(R.layout.dialog_correct_checkout, null);
        TextView textInfo = view.findViewById(R.id.textInfo);
        Button buttonTime = view.findViewById(R.id.buttonTime);
        TextView textTimeError = view.findViewById(R.id.textTimeError);
        TextInputLayout layoutReason = view.findViewById(R.id.layoutReason);
        TextInputEditText editReason = view.findViewById(R.id.editReason);

        textInfo.setText(a.getString(R.string.correct_info, record.fullName, record.employeeCode,
                record.attendanceDate, TimeFormat.time(record.checkInTime)));
        int checkInMinutes = DateUtils.minutesOfDay(record.checkInTime);
        final int[] chosenMinutes = {-1}; // -1 = not chosen yet

        buttonTime.setOnClickListener(v -> new TimePickerDialog(a, (picker, hour, minute) -> {
            chosenMinutes[0] = hour * 60 + minute;
            buttonTime.setText(a.getString(R.string.checkout_time_chosen, DateUtils.time(hour, minute)));
            textTimeError.setVisibility(View.GONE);
        }, 17, 0, true).show());

        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle(R.string.correct_checkout_title)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            // Check everything on the phone first (the backend checks again)
            boolean ok = true;
            if (chosenMinutes[0] < 0) {
                textTimeError.setText(R.string.error_choose_time);
                textTimeError.setVisibility(View.VISIBLE);
                ok = false;
            } else if (chosenMinutes[0] <= checkInMinutes) {
                textTimeError.setText(R.string.error_checkout_after_checkin);
                textTimeError.setVisibility(View.VISIBLE);
                ok = false;
            }
            String reason = editReason.getText() == null ? "" : editReason.getText().toString().trim();
            if (reason.length() < Validation.MIN_REASON_LENGTH) {
                layoutReason.setError(a.getString(R.string.error_reason));
                ok = false;
            } else {
                layoutReason.setError(null);
            }
            if (ok) {
                String checkout = record.attendanceDate + "T"
                        + DateUtils.time(chosenMinutes[0] / 60, chosenMinutes[0] % 60) + ":00";
                saveCorrection(a, record, checkout, reason, dialog, textTimeError, onSaved);
            }
        }));
        dialog.show();
    }

    private static void saveCorrection(AppCompatActivity a, AttendanceRecord record, String checkout,
                                       String reason, AlertDialog dialog, TextView errorView,
                                       Runnable onSaved) {
        String bearer = AdminSession.bearerOrLogin(a);
        if (bearer == null) {
            return;
        }
        ApiClient.get(a).correctCheckout(bearer, record.attendanceId,
                new CheckoutCorrectionRequest(checkout, reason)).enqueue(new SimpleCallback<AttendanceRecord>(a) {
            @Override
            protected void onSuccess(AttendanceRecord updated) {
                dialog.dismiss();
                Toast.makeText(a,
                        a.getString(R.string.correction_saved, updated.workingHours), Toast.LENGTH_LONG).show();
                onSaved.run();
            }

            @Override
            protected void showError(String message) {
                errorView.setText(message); // e.g. "Checkout can't be in the future"
                errorView.setVisibility(View.VISIBLE);
            }
        });
    }
}
