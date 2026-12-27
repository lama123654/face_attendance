package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** The reply from GET /me/dashboard. "today" is null if there is no record yet today. */
public class EmployeeDashboard {

    @SerializedName("employee_code")
    public String employeeCode;

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("designation")
    public String designation;

    @SerializedName("today")
    public AttendanceRecord today;

    @SerializedName("this_month")
    public MonthSummary thisMonth;
}
