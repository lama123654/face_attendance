package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /employees/{id}/pin */
public class PinRequest {

    @SerializedName("pin")
    public final String pin;

    public PinRequest(String pin) {
        this.pin = pin;
    }
}
