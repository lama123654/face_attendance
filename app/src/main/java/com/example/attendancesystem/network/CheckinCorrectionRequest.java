package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /attendance/{id}/correct-checkin (the employee forgot to check in) */
public class CheckinCorrectionRequest {

    /** Format: 2026-12-23T09:10:00 */
    @SerializedName("check_in_time")
    public final String checkInTime;

    @SerializedName("reason")
    public final String reason;

    public CheckinCorrectionRequest(String checkInTime, String reason) {
        this.checkInTime = checkInTime;
        this.reason = reason;
    }
}
