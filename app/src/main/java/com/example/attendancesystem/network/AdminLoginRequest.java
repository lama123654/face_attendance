package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /auth/admin/login */
public class AdminLoginRequest {

    @SerializedName("username")
    public final String username;

    @SerializedName("password")
    public final String password;

    public AdminLoginRequest(String username, String password) {
        this.username = username;
        this.password = password;
    }
}
