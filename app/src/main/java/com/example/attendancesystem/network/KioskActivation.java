package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** The reply from POST /kiosk/activate */
public class KioskActivation {

    @SerializedName("kiosk_token")
    public String kioskToken;

    @SerializedName("expires_in_days")
    public int expiresInDays;

    @SerializedName("activated_by")
    public String activatedBy;
}
