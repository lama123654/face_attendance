package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /attendance/check-in and /check-out. pin is null (not sent) for FACE. */
public class AttendanceActionRequest {

    @SerializedName("employee_code")
    public final String employeeCode;

    /** "FACE" or "PIN" */
    @SerializedName("method")
    public final String method;

    @SerializedName("pin")
    public final String pin;

    public AttendanceActionRequest(String employeeCode, String method, String pin) {
        this.employeeCode = employeeCode;
        this.method = method;
        this.pin = pin;
    }
}
