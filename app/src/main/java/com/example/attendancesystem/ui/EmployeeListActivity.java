package com.example.attendancesystem.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.EmployeeDetail;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.ApiErrors;
import com.example.attendancesystem.util.UiUtils;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Admin: list of employees with search (name, email or EMP001) and status filter. */
public class EmployeeListActivity extends AppCompatActivity {

    // Wait this long after the last keystroke before searching, to avoid one request per letter
    private static final long SEARCH_DELAY_MS = 400;
    private static final String[] STATUS_VALUES = {null, "ACTIVE", "INACTIVE"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable searchNow = this::loadEmployees;

    private TextInputEditText editSearch;
    private Spinner spinnerStatus;
    private ProgressBar progress;
    private TextView textEmpty;
    private EmployeeAdapter adapter;
    private Call<List<EmployeeDetail>> currentCall;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_list);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        UiUtils.setScreenTitle(this, R.string.menu_employees);
        editSearch = findViewById(R.id.editSearch);
        spinnerStatus = findViewById(R.id.spinnerStatus);
        progress = findViewById(R.id.progress);
        textEmpty = findViewById(R.id.textEmpty);

        adapter = new EmployeeAdapter(employee ->
                startActivity(EmployeeDetailActivity.intent(this, employee.employeeId)));
        RecyclerView list = findViewById(R.id.listEmployees);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        ArrayAdapter<CharSequence> statusAdapter = ArrayAdapter.createFromResource(
                this, R.array.status_filter, android.R.layout.simple_spinner_item);
        statusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerStatus.setAdapter(statusAdapter);
        spinnerStatus.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                loadEmployees();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                handler.removeCallbacks(searchNow);
                handler.postDelayed(searchNow, SEARCH_DELAY_MS);
            }
        });

        findViewById(R.id.buttonRegister).setOnClickListener(v ->
                startActivity(EmployeeFormActivity.register(this)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadEmployees(); // refresh when coming back from another screen
    }

    private void loadEmployees() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        if (currentCall != null) {
            currentCall.cancel(); // a newer search replaces an older one
        }
        String search = editSearch.getText() == null ? "" : editSearch.getText().toString().trim();
        String status = STATUS_VALUES[Math.max(0, spinnerStatus.getSelectedItemPosition())];

        progress.setVisibility(View.VISIBLE);
        currentCall = ApiClient.get(this).employees(bearer, search.isEmpty() ? null : search, status);
        currentCall.enqueue(new Callback<List<EmployeeDetail>>() {
            @Override
            public void onResponse(Call<List<EmployeeDetail>> call, Response<List<EmployeeDetail>> response) {
                if (isFinishing() || call.isCanceled()) {
                    return;
                }
                progress.setVisibility(View.GONE);
                if (response.isSuccessful() && response.body() != null) {
                    adapter.setItems(response.body());
                    textEmpty.setText(R.string.no_employees);
                    textEmpty.setVisibility(response.body().isEmpty() ? View.VISIBLE : View.GONE);
                } else if (ApiErrors.isLoggedOut(response)) {
                    AdminSession.expired(EmployeeListActivity.this);
                } else {
                    textEmpty.setText(ApiErrors.message(EmployeeListActivity.this, response));
                    textEmpty.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onFailure(Call<List<EmployeeDetail>> call, Throwable error) {
                if (isFinishing() || call.isCanceled()) {
                    return;
                }
                progress.setVisibility(View.GONE);
                textEmpty.setText(ApiErrors.unreachable(EmployeeListActivity.this));
                textEmpty.setVisibility(View.VISIBLE);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(searchNow);
        if (currentCall != null) {
            currentCall.cancel();
        }
    }
}
