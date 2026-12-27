package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** One attendance record, as returned by the backend. Times are text like "2026-12-23T09:05:00". */
public class AttendanceRecord {

    @SerializedName("attendance_id")
    public int attendanceId;

    @SerializedName("employee_id")
    public int employeeId;

    @SerializedName("employee_code")
    public String employeeCode;

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("attendance_date")
    public String attendanceDate;

    @SerializedName("check_in_time")
    public String checkInTime;

    @SerializedName("check_out_time")
    public String checkOutTime;

    @SerializedName("attendance_status")
    public String attendanceStatus;

    @SerializedName("late_minutes")
    public int lateMinutes;

    @SerializedName("early_departure_minutes")
    public int earlyDepartureMinutes;

    @SerializedName("working_hours")
    public String workingHours;

    @SerializedName("overtime_hours")
    public String overtimeHours;

    @SerializedName("verification_method")
    public String verificationMethod;

    @SerializedName("checkout_verification_method")
    public String checkoutVerificationMethod;
}
