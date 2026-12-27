package com.example.attendancesystem.ui;

import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.EmployeeDetail;
import com.example.attendancesystem.util.EmployeeSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;

/** Employee: my profile. Read only; changes are made by an admin. */
public class MyProfileActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_my_profile);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        UiUtils.setScreenTitle(this, R.string.my_profile);

        String bearer = EmployeeSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).myProfile(bearer).enqueue(new SimpleCallback<EmployeeDetail>(this, true) {
            @Override
            protected void onSuccess(EmployeeDetail e) {
                set(R.id.textName, e.fullName);
                set(R.id.textCode, e.employeeCode);
                set(R.id.textEmail, e.email);
                set(R.id.textPhone, e.phone);
                set(R.id.textDesignation, e.designation);
                set(R.id.textJoined, e.joiningDate);
                set(R.id.textStatus, getString(e.isActive() ? R.string.active : R.string.inactive));
            }
        });
    }

    private void set(int viewId, String value) {
        ((TextView) findViewById(viewId)).setText(value);
    }
}
