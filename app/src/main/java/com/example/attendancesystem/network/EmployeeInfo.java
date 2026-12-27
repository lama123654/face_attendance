package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** An employee's basic details, as returned by the backend. */
public class EmployeeInfo {

    @SerializedName("employee_id")
    public int employeeId;

    @SerializedName("employee_code")
    public String employeeCode;

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("designation")
    public String designation;
}
