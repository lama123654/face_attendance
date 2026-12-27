package com.example.attendancesystem.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.AdminInfo;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.DashboardResponse;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.ApiErrors;
import com.example.attendancesystem.util.AppPrefs;
import com.example.attendancesystem.util.AttendanceLabels;
import com.example.attendancesystem.util.StatusStyle;
import com.example.attendancesystem.util.TimeFormat;
import com.example.attendancesystem.util.UiUtils;

import java.text.DateFormat;
import java.util.Date;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin dashboard: today's numbers and attendance list, refreshed every 15 seconds,
 * plus links to the admin features.
 */
public class AdminHomeActivity extends AppCompatActivity {

    private static final long REFRESH_MS = 15_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoRefresh = new Runnable() {
        @Override
        public void run() {
            loadDashboard();
            handler.postDelayed(this, REFRESH_MS);
        }
    };

    private AppPrefs prefs;
    private TextView textWelcome;
    private TextView textDate;
    private GridLayout gridStats;
    private TextView textOvertime;
    private LinearLayout listToday;
    private TextView textTodayEmpty;
    private TextView textUpdated;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_admin_home);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        UiUtils.setScreenTitle(this, R.string.dashboard_title);
        prefs = new AppPrefs(this);
        textWelcome = findViewById(R.id.textWelcome);
        textDate = findViewById(R.id.textDate);
        gridStats = findViewById(R.id.gridStats);
        textOvertime = findViewById(R.id.textOvertime);
        listToday = findViewById(R.id.listToday);
        textTodayEmpty = findViewById(R.id.textTodayEmpty);
        textUpdated = findViewById(R.id.textUpdated);

        View buttonEmployees = findViewById(R.id.buttonEmployees); // a shortcut tile
        Button buttonLogout = findViewById(R.id.buttonLogout);

        buttonEmployees.setOnClickListener(v ->
                startActivity(new Intent(this, EmployeeListActivity.class)));
        findViewById(R.id.buttonAttendanceRecords).setOnClickListener(v ->
                startActivity(AttendanceRecordsActivity.intent(this, 0)));
        findViewById(R.id.buttonReports).setOnClickListener(v ->
                startActivity(new Intent(this, ReportsActivity.class)));
        findViewById(R.id.buttonSettings).setOnClickListener(v ->
                startActivity(new Intent(this, OfficeSettingsActivity.class)));
        findViewById(R.id.buttonAdmins).setOnClickListener(v ->
                startActivity(new Intent(this, AdminAccountsActivity.class)));
        // Kiosk activation, kiosk mode and the face test are on their own page
        findViewById(R.id.buttonKiosk).setOnClickListener(v ->
                startActivity(new Intent(this, KioskSettingsActivity.class)));
        buttonLogout.setOnClickListener(v -> {
            prefs.setAdminToken(null);
            finish();
        });
        textUpdated.setOnClickListener(v -> loadDashboard());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAdminName();
        handler.post(autoRefresh); // load now, then every 15 seconds
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(autoRefresh); // no refreshing while the screen is hidden
    }

    // ---------- Data ----------

    private void loadAdminName() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).adminMe(bearer).enqueue(new Callback<AdminInfo>() {
            @Override
            public void onResponse(Call<AdminInfo> call, Response<AdminInfo> response) {
                if (!isFinishing() && response.isSuccessful() && response.body() != null) {
                    textWelcome.setText(getString(R.string.welcome_admin,
                            response.body().fullName, response.body().username));
                }
            }

            @Override
            public void onFailure(Call<AdminInfo> call, Throwable error) {
                // The dashboard call below shows connection problems
            }
        });
    }

    private void loadDashboard() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).dashboard(bearer).enqueue(new Callback<DashboardResponse>() {
            @Override
            public void onResponse(Call<DashboardResponse> call, Response<DashboardResponse> response) {
                if (isFinishing()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    showDashboard(response.body());
                } else if (ApiErrors.isLoggedOut(response)) {
                    AdminSession.expired(AdminHomeActivity.this);
                } else {
                    textUpdated.setText(ApiErrors.message(AdminHomeActivity.this, response));
                }
            }

            @Override
            public void onFailure(Call<DashboardResponse> call, Throwable error) {
                if (!isFinishing()) {
                    textUpdated.setText(ApiErrors.unreachable(AdminHomeActivity.this));
                }
            }
        });
    }

    // ---------- Display ----------

    private void showDashboard(DashboardResponse d) {
        textDate.setText(getString(d.isWorkingDay ? R.string.working_day : R.string.non_working_day, d.date));

        gridStats.removeAllViews();
        addStat(d.totalEmployees, R.string.stat_total);
        addStat(d.presentToday, R.string.stat_present);
        addStat(d.notArrivedYet, R.string.stat_not_arrived);
        addStat(d.absentToday, R.string.stat_absent);
        addStat(d.currentlyInside, R.string.stat_inside);
        addStat(d.lateArrivals, R.string.stat_late);
        addStat(d.earlyDepartures, R.string.stat_early);
        addStat(d.missingCheckouts, R.string.stat_missing);
        textOvertime.setText(getString(R.string.stat_overtime, d.overtimeHoursToday));

        listToday.removeAllViews();
        boolean empty = d.todaysAttendance == null || d.todaysAttendance.isEmpty();
        textTodayEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (!empty) {
            for (AttendanceRecord record : d.todaysAttendance) {
                addTodayRow(record);
            }
        }

        textUpdated.setText(getString(R.string.last_updated,
                DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date())));
    }

    private void addStat(int value, int labelRes) {
        View card = LayoutInflater.from(this).inflate(R.layout.item_stat, gridStats, false);
        TextView number = card.findViewById(R.id.textValue);
        number.setText(String.valueOf(value));
        ((TextView) card.findViewById(R.id.textLabel)).setText(labelRes);
        // Problem numbers get a colour when they are above zero
        int color = R.color.ink;
        if (value > 0 && labelRes == R.string.stat_late) {
            color = R.color.warn;
        } else if (value > 0 && (labelRes == R.string.stat_absent || labelRes == R.string.stat_missing)) {
            color = R.color.bad;
        } else if (labelRes == R.string.stat_present) {
            color = R.color.brand;
        }
        number.setTextColor(ContextCompat.getColor(this, color));

        // Two equal columns
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED, 1f),
                GridLayout.spec(GridLayout.UNDEFINED, 1f));
        params.width = 0;
        int margin = (int) (4 * getResources().getDisplayMetrics().density);
        params.setMargins(margin, margin, margin, margin);
        gridStats.addView(card, params);
    }

    private void addTodayRow(AttendanceRecord r) {
        View row = LayoutInflater.from(this).inflate(R.layout.item_today, listToday, false);
        ((TextView) row.findViewById(R.id.textName)).setText(
                getString(R.string.name_with_code, r.fullName, r.employeeCode));
        ((TextView) row.findViewById(R.id.textTimes)).setText(getString(R.string.in_out_times,
                TimeFormat.time(r.checkInTime), TimeFormat.time(r.checkOutTime)));
        TextView status = row.findViewById(R.id.textStatus);
        status.setText(AttendanceLabels.status(this, r));
        StatusStyle.applyChip(status, r);
        ((TextView) row.findViewById(R.id.textInitial)).setText(StatusStyle.initial(r.fullName));
        listToday.addView(row);
    }
}
