package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /attendance/pin-verify */
public class PinCheckRequest {

    @SerializedName("employee_code")
    public final String employeeCode;

    @SerializedName("pin")
    public final String pin;

    public PinCheckRequest(String employeeCode, String pin) {
        this.employeeCode = employeeCode;
        this.pin = pin;
    }
}
