package com.example.attendancesystem.ui;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceRecord;
import com.example.attendancesystem.network.EmployeeDetail;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.ApiErrors;
import com.example.attendancesystem.util.AttendanceLabels;
import com.example.attendancesystem.util.DateUtils;
import com.example.attendancesystem.util.FileSaver;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.TimeFormat;
import com.example.attendancesystem.util.UiUtils;
import com.google.android.material.textfield.TextInputEditText;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin: reports. Choose a type, a period and optionally one employee, then
 * view it here or download it as Excel or PDF into the phone's Downloads folder.
 * Daily / weekly / monthly reports are the same report with different dates.
 */
public class ReportsActivity extends AppCompatActivity {

    // Same order as R.array.report_types
    private static final String[] REPORT_TYPES = {"attendance", "summary", "late", "early_departure",
            "missing_checkout", "overtime", "absent", "missing_checkin"};
    // Same order as R.array.report_periods
    private static final int PERIOD_TODAY = 0, PERIOD_WEEK = 1, PERIOD_MONTH = 2, PERIOD_CUSTOM = 3;
    private static final int MAX_PREVIEW_ROWS = 100;
    private static final int MAX_RANGE_DAYS = 366;

    private final List<EmployeeDetail> employees = new ArrayList<>();      // all employees
    private final List<EmployeeDetail> shownEmployees = new ArrayList<>(); // after the search filter
    private TextInputEditText editSearch;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Gson gson = new Gson();

    private Calendar dateFrom = Calendar.getInstance();
    private Calendar dateTo = Calendar.getInstance();

    private Spinner spinnerType, spinnerPeriod, spinnerEmployee;
    private Button buttonFrom, buttonTo, buttonView, buttonExcel, buttonPdf;
    private ProgressBar progress;
    private TextView textResult;
    private LinearLayout listPreview;
    private TextView textChartTitle, textChartNote;
    private AttendanceChartView chart;
    private View cardChart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_reports);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.menu_reports);

        spinnerType = findViewById(R.id.spinnerType);
        spinnerPeriod = findViewById(R.id.spinnerPeriod);
        spinnerEmployee = findViewById(R.id.spinnerEmployee);
        buttonFrom = findViewById(R.id.buttonFrom);
        buttonTo = findViewById(R.id.buttonTo);
        buttonView = findViewById(R.id.buttonView);
        buttonExcel = findViewById(R.id.buttonExcel);
        buttonPdf = findViewById(R.id.buttonPdf);
        progress = findViewById(R.id.progress);
        textResult = findViewById(R.id.textResult);
        listPreview = findViewById(R.id.listPreview);
        textChartTitle = findViewById(R.id.textChartTitle);
        textChartNote = findViewById(R.id.textChartNote);
        chart = findViewById(R.id.chart);
        cardChart = findViewById(R.id.cardChart);

        setSpinner(spinnerType, R.array.report_types);
        setSpinner(spinnerPeriod, R.array.report_periods);
        spinnerPeriod.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                applyPeriod(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        editSearch = findViewById(R.id.editSearch);
        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                fillEmployeeSpinner();
            }
        });

        buttonFrom.setOnClickListener(v -> pickDate(true));
        buttonTo.setOnClickListener(v -> pickDate(false));
        buttonView.setOnClickListener(v -> viewReport());
        buttonExcel.setOnClickListener(v -> download("xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        buttonPdf.setOnClickListener(v -> download("pdf", "application/pdf"));

        loadEmployees();
    }

    private void setSpinner(Spinner spinner, int arrayRes) {
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this, arrayRes, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    // ---------- Choices ----------

    private void loadEmployees() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        // All employees, including inactive ones: old reports may include them
        ApiClient.get(this).employees(bearer, null, null).enqueue(new SimpleCallback<List<EmployeeDetail>>(this) {
            @Override
            protected void onSuccess(List<EmployeeDetail> list) {
                employees.clear();
                employees.addAll(list);
                fillEmployeeSpinner();
            }
        });
    }

    /**
     * Fills the employee choice with employees matching the search (name or ID).
     * With exactly one match, it is selected automatically.
     */
    private void fillEmployeeSpinner() {
        String query = editSearch.getText() == null ? ""
                : editSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        shownEmployees.clear();
        for (EmployeeDetail e : employees) {
            if (query.isEmpty() || e.fullName.toLowerCase(Locale.ROOT).contains(query)
                    || e.employeeCode.toLowerCase(Locale.ROOT).contains(query)) {
                shownEmployees.add(e);
            }
        }
        List<String> names = new ArrayList<>();
        names.add(query.isEmpty() ? getString(R.string.all_employees)
                : getString(R.string.all_matching, shownEmployees.size()));
        for (EmployeeDetail e : shownEmployees) {
            names.add(getString(R.string.name_with_code, e.fullName, e.employeeCode));
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerEmployee.setAdapter(adapter);
        if (!query.isEmpty() && shownEmployees.size() == 1) {
            spinnerEmployee.setSelection(1);
        }
    }

    /** Today, this week (Sunday-Saturday), this month, or custom dates. */
    private void applyPeriod(int period) {
        boolean custom = period == PERIOD_CUSTOM;
        buttonFrom.setEnabled(custom);
        buttonTo.setEnabled(custom);
        if (!custom) {
            dateTo = Calendar.getInstance();
            dateFrom = Calendar.getInstance();
            if (period == PERIOD_WEEK) {
                dateFrom.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY);
                if (dateFrom.after(dateTo)) {
                    dateFrom.add(Calendar.DAY_OF_MONTH, -7);
                }
            } else if (period == PERIOD_MONTH) {
                dateFrom.set(Calendar.DAY_OF_MONTH, 1);
            }
        }
        showDates();
    }

    private void pickDate(boolean from) {
        Calendar current = from ? dateFrom : dateTo;
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, day) -> {
            Calendar chosen = Calendar.getInstance();
            chosen.set(year, month, day);
            if (from) {
                dateFrom = chosen;
            } else {
                dateTo = chosen;
            }
            fixRange();
            showDates();
        }, current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private void fixRange() {
        if (dateTo.before(dateFrom)) {
            Toast.makeText(this, R.string.error_date_order, Toast.LENGTH_LONG).show();
            dateTo = (Calendar) dateFrom.clone();
        }
        long days = (dateTo.getTimeInMillis() - dateFrom.getTimeInMillis()) / (24L * 60 * 60 * 1000);
        if (days > MAX_RANGE_DAYS) {
            Toast.makeText(this, R.string.error_date_range, Toast.LENGTH_LONG).show();
            dateFrom = (Calendar) dateTo.clone();
            dateFrom.add(Calendar.DAY_OF_MONTH, -MAX_RANGE_DAYS);
        }
    }

    private void showDates() {
        buttonFrom.setText(getString(R.string.from_date, DateUtils.date(dateFrom)));
        buttonTo.setText(getString(R.string.to_date, DateUtils.date(dateTo)));
    }

    private String reportType() {
        return REPORT_TYPES[Math.max(0, spinnerType.getSelectedItemPosition())];
    }

    /** Null = all employees. */
    private Integer employeeId() {
        int position = spinnerEmployee.getSelectedItemPosition();
        return position <= 0 || position > shownEmployees.size() ? null : shownEmployees.get(position - 1).employeeId;
    }

    /** With a search but "all matching" chosen, the shown rows are limited to the matches. */
    private boolean matchesSearch(String name, String code) {
        String query = editSearch.getText() == null ? ""
                : editSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        return query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query)
                || code.toLowerCase(Locale.ROOT).contains(query);
    }

    // ---------- View in the app ----------

    private void viewReport() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        setBusy(true);
        String type = reportType();
        ApiClient.get(this).report(bearer, type, DateUtils.date(dateFrom), DateUtils.date(dateTo),
                employeeId(), "json").enqueue(new SimpleCallback<JsonObject>(this) {
            @Override
            protected void onSuccess(JsonObject report) {
                setBusy(false);
                showReport(type, report);
                loadChart(bearer, type, report);
            }

            @Override
            protected void showError(String message) {
                textResult.setText(message);
            }

            @Override
            protected void onFinishedWithError() {
                setBusy(false);
            }
        });
    }

    private void showReport(String type, JsonObject report) {
        listPreview.removeAllViews();
        JsonArray rows = report.getAsJsonArray("rows");
        int count = report.get("count").getAsInt();
        String heading = report.get("title").getAsString() + "\n" + report.get("subtitle").getAsString()
                + "\n" + getString(R.string.report_count, count);
        if (count > MAX_PREVIEW_ROWS) {
            heading += "\n" + getString(R.string.report_preview_limit, MAX_PREVIEW_ROWS);
        }
        textResult.setText(heading);

        int shown = 0;
        for (int i = 0; i < rows.size() && shown < MAX_PREVIEW_ROWS; i++) {
            JsonObject row = rows.get(i).getAsJsonObject();
            if (!matchesSearch(row.get("full_name").getAsString(), row.get("employee_code").getAsString())) {
                continue;
            }
            shown++;
            if ("summary".equals(type)) {
                addSummaryRow(row);
            } else {
                addRecordRow(gson.fromJson(row, AttendanceRecord.class));
            }
        }
    }

    private void addRecordRow(AttendanceRecord r) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_attendance, listPreview, false);
        ((TextView) view.findViewById(R.id.textTop)).setText(
                getString(R.string.record_top, r.attendanceDate, r.fullName, r.employeeCode));
        ((TextView) view.findViewById(R.id.textMiddle)).setText(getString(R.string.record_middle,
                TimeFormat.time(r.checkInTime), TimeFormat.time(r.checkOutTime),
                r.workingHours == null ? "—" : r.workingHours,
                r.overtimeHours == null ? "—" : r.overtimeHours));
        ((TextView) view.findViewById(R.id.textStatus)).setText(AttendanceLabels.status(this, r));
        ((TextView) view.findViewById(R.id.textMethods)).setText(getString(R.string.record_methods,
                r.verificationMethod == null ? "—" : r.verificationMethod,
                r.checkoutVerificationMethod == null ? "—" : r.checkoutVerificationMethod));
        listPreview.addView(view);
    }

    private void addSummaryRow(JsonObject s) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_attendance, listPreview, false);
        ((TextView) view.findViewById(R.id.textTop)).setText(getString(R.string.name_with_code,
                s.get("full_name").getAsString(), s.get("employee_code").getAsString()));
        ((TextView) view.findViewById(R.id.textMiddle)).setText(getString(R.string.summary_line1,
                s.get("present_days").getAsInt(), s.get("absent_days").getAsInt(),
                s.get("late_arrivals").getAsInt(), s.get("early_departures").getAsInt()));
        ((TextView) view.findViewById(R.id.textStatus)).setText(getString(R.string.summary_line2,
                s.get("missing_checkouts").getAsInt(),
                s.has("missing_checkins") ? s.get("missing_checkins").getAsInt() : 0,
                s.get("total_working_hours").getAsString(), s.get("total_overtime_hours").getAsString()));
        view.findViewById(R.id.textMethods).setVisibility(View.GONE);
        listPreview.addView(view);
    }

    // ---------- Chart ----------

    /**
     * All employees: one bar per employee (on time / late / absent days), from the summary report.
     * One employee: one bar per day (hours worked), from the attendance report.
     * If the report already on screen is the right kind, it is reused; otherwise it is fetched.
     */
    private void loadChart(String bearer, String type, JsonObject shownReport) {
        hideChart();
        Integer employee = employeeId();
        String needed = employee == null ? "summary" : "attendance";
        if (needed.equals(type)) {
            drawChart(employee, shownReport);
            return;
        }
        ApiClient.get(this).report(bearer, needed, DateUtils.date(dateFrom), DateUtils.date(dateTo),
                employee, "json").enqueue(new SimpleCallback<JsonObject>(this) {
            @Override
            protected void onSuccess(JsonObject report) {
                drawChart(employee, report);
            }

            @Override
            protected void showError(String message) {
                // The report itself is already shown; just leave the chart out
            }
        });
    }

    private void drawChart(Integer employee, JsonObject report) {
        JsonArray rows = report.getAsJsonArray("rows");
        if (employee == null) {
            List<AttendanceChartView.EmployeeBar> bars = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                JsonObject s = rows.get(i).getAsJsonObject();
                String name = s.get("full_name").getAsString();
                String code = s.get("employee_code").getAsString();
                if (!matchesSearch(name, code)) {
                    continue;
                }
                int present = s.get("present_days").getAsInt();
                int late = s.get("late_arrivals").getAsInt();
                int absent = s.get("absent_days").getAsInt();
                if (present + absent == 0) {
                    continue; // nothing to draw for this employee
                }
                bars.add(new AttendanceChartView.EmployeeBar(
                        getString(R.string.name_with_code, name, code), present - late, late, absent));
            }
            if (bars.isEmpty()) {
                showNoChartData();
                return;
            }
            textChartTitle.setText(R.string.chart_title_employees);
            textChartNote.setVisibility(View.GONE);
            chart.showEmployees(bars);
        } else {
            List<AttendanceRecord> records = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                records.add(gson.fromJson(rows.get(i), AttendanceRecord.class));
            }
            if (records.isEmpty()) {
                showNoChartData();
                return;
            }
            // Oldest day on the left
            Collections.sort(records, (a, b) -> a.attendanceDate.compareTo(b.attendanceDate));
            List<AttendanceChartView.DayBar> bars = new ArrayList<>();
            for (AttendanceRecord r : records) {
                bars.add(new AttendanceChartView.DayBar(r.attendanceDate, hours(r.workingHours), kindOf(r)));
            }
            AttendanceRecord first = records.get(0);
            textChartTitle.setText(getString(R.string.chart_title_days,
                    getString(R.string.name_with_code, first.fullName, first.employeeCode)));
            textChartNote.setText(R.string.chart_days_note);
            textChartNote.setVisibility(View.VISIBLE);
            chart.showDays(bars);
        }
        textChartTitle.setVisibility(View.VISIBLE);
        chart.setVisibility(View.VISIBLE);
        cardChart.setVisibility(View.VISIBLE);
    }

    private static int kindOf(AttendanceRecord r) {
        if ("ABSENT".equals(r.attendanceStatus)) {
            return AttendanceChartView.KIND_ABSENT;
        }
        if ("MISSING_CHECKOUT".equals(r.attendanceStatus) || "MISSING_CHECKIN".equals(r.attendanceStatus)
                || r.checkInTime == null || r.checkOutTime == null) {
            return AttendanceChartView.KIND_MISSING;
        }
        return r.lateMinutes > 0 ? AttendanceChartView.KIND_LATE : AttendanceChartView.KIND_ON_TIME;
    }

    private static float hours(String value) {
        try {
            return value == null ? 0f : Float.parseFloat(value);
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    private void showNoChartData() {
        textChartTitle.setText(R.string.chart_no_data);
        textChartTitle.setVisibility(View.VISIBLE);
        cardChart.setVisibility(View.VISIBLE);
        chart.setVisibility(View.GONE);
        textChartNote.setVisibility(View.GONE);
    }

    private void hideChart() {
        cardChart.setVisibility(View.GONE);
        textChartTitle.setVisibility(View.GONE);
        chart.setVisibility(View.GONE);
        textChartNote.setVisibility(View.GONE);
    }

    // ---------- Download Excel / PDF ----------

    private void download(String format, String mimeType) {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        String type = reportType();
        String fileName = type + "_" + DateUtils.date(dateFrom) + "_" + DateUtils.date(dateTo)
                + (employeeId() == null ? "" : "_EMP" + employeeId()) + "_" + System.currentTimeMillis() % 100000
                + "." + format;
        setBusy(true);
        textResult.setText(R.string.downloading);

        ApiClient.get(this).downloadReport(bearer, type, DateUtils.date(dateFrom), DateUtils.date(dateTo),
                employeeId(), format).enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (isFinishing()) {
                    return;
                }
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null) {
                    setBusy(false);
                    if (response.code() == 401) {
                        AdminSession.expired(ReportsActivity.this);
                    } else {
                        textResult.setText(ApiErrors.message(ReportsActivity.this, response));
                    }
                    return;
                }
                // Saving reads the whole file, so it runs off the main thread
                worker.execute(() -> {
                    try (InputStream input = body.byteStream()) {
                        FileSaver.Saved saved = FileSaver.save(ReportsActivity.this, input, fileName, mimeType);
                        runOnUiThread(() -> onSaved(saved, mimeType));
                    } catch (Exception e) {
                        runOnUiThread(() -> {
                            setBusy(false);
                            textResult.setText(getString(R.string.download_failed, e.getMessage()));
                        });
                    } finally {
                        body.close();
                    }
                });
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable error) {
                if (!isFinishing()) {
                    setBusy(false);
                    textResult.setText(ApiErrors.unreachable(ReportsActivity.this));
                }
            }
        });
    }

    private void onSaved(FileSaver.Saved saved, String mimeType) {
        setBusy(false);
        textResult.setText(getString(R.string.saved_to, saved.location));
        if (saved.openUri != null && !FileSaver.open(this, saved.openUri, mimeType)) {
            Toast.makeText(this, R.string.no_app_to_open, Toast.LENGTH_LONG).show();
        }
    }

    private void setBusy(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        buttonView.setEnabled(!busy);
        buttonExcel.setEnabled(!busy);
        buttonPdf.setEnabled(!busy);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }
}
