package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** An admin's basic details, as returned by the backend. */
public class AdminInfo {

    @SerializedName("admin_id")
    public int adminId;

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("username")
    public String username;

    @SerializedName("email")
    public String email;
}
