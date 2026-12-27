package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /admins */
public class AdminCreateRequest {

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("username")
    public String username;

    @SerializedName("email")
    public String email;

    @SerializedName("password")
    public String password;
}
