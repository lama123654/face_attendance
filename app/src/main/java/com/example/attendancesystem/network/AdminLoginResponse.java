package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** The reply from POST /auth/admin/login */
public class AdminLoginResponse {

    @SerializedName("access_token")
    public String accessToken;

    @SerializedName("expires_in_hours")
    public int expiresInHours;

    @SerializedName("admin")
    public AdminInfo admin;
}
