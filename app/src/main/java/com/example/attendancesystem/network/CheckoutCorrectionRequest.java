package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /attendance/{id}/correct-checkout */
public class CheckoutCorrectionRequest {

    /** Format: 2026-12-23T17:30:00 */
    @SerializedName("check_out_time")
    public final String checkOutTime;

    @SerializedName("reason")
    public final String reason;

    public CheckoutCorrectionRequest(String checkOutTime, String reason) {
        this.checkOutTime = checkOutTime;
        this.reason = reason;
    }
}
