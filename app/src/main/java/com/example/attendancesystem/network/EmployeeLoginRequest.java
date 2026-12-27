package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /auth/employee/login */
public class EmployeeLoginRequest {

    @SerializedName("employee_code")
    public final String employeeCode;

    @SerializedName("password")
    public final String password;

    public EmployeeLoginRequest(String employeeCode, String password) {
        this.employeeCode = employeeCode;
        this.password = password;
    }
}
