package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /attendance/manual. checkOutTime may be null (not sent). */
public class ManualEntryRequest {

    @SerializedName("employee_id")
    public int employeeId;

    /** Format: 2026-12-23 */
    @SerializedName("attendance_date")
    public String attendanceDate;

    /** Format: 09:05 */
    @SerializedName("check_in_time")
    public String checkInTime;

    @SerializedName("check_out_time")
    public String checkOutTime;

    @SerializedName("reason")
    public String reason;
}
