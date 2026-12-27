package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** The reply after a successful check-in or check-out. */
public class AttendanceResult {

    @SerializedName("employee_code")
    public String employeeCode;

    @SerializedName("full_name")
    public String fullName;

    /** "CHECK_IN" or "CHECK_OUT" */
    @SerializedName("action")
    public String action;

    @SerializedName("time")
    public String time;

    @SerializedName("late_minutes")
    public int lateMinutes;

    @SerializedName("message")
    public String message;
}
