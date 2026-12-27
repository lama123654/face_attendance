package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** An employee's full details, as returned by the backend. */
public class EmployeeDetail {

    @SerializedName("employee_id")
    public int employeeId;

    @SerializedName("employee_code")
    public String employeeCode;

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("email")
    public String email;

    @SerializedName("phone")
    public String phone;

    @SerializedName("designation")
    public String designation;

    @SerializedName("joining_date")
    public String joiningDate;

    @SerializedName("profile_photo")
    public String profilePhoto;

    @SerializedName("employment_status")
    public String employmentStatus;

    public boolean isActive() {
        return "ACTIVE".equals(employmentStatus);
    }
}
