package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/**
 * Sent to POST /employees (register) and PATCH /employees/{id} (edit).
 * Fields left null are not sent at all (Gson skips nulls), so for editing
 * initialPassword stays null.
 */
public class EmployeeRequest {

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("email")
    public String email;

    @SerializedName("phone")
    public String phone;

    @SerializedName("designation")
    public String designation;

    /** Format: 2026-12-25 */
    @SerializedName("joining_date")
    public String joiningDate;

    @SerializedName("initial_password")
    public String initialPassword;
}
