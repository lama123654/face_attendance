package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** The reply from POST /auth/employee/login */
public class EmployeeLoginResponse {

    @SerializedName("access_token")
    public String accessToken;

    @SerializedName("expires_in_hours")
    public int expiresInHours;

    @SerializedName("must_change_password")
    public boolean mustChangePassword;

    @SerializedName("employee")
    public EmployeeInfo employee;
}
