package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** One admin account, as returned by GET /admins */
public class AdminAccount {

    @SerializedName("admin_id")
    public int adminId;

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("username")
    public String username;

    @SerializedName("email")
    public String email;

    @SerializedName("account_status")
    public String accountStatus;

    public boolean isActive() {
        return "ACTIVE".equals(accountStatus);
    }
}
