package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Sent to POST /auth/admin/change-password (and the employee version later) */
public class ChangePasswordRequest {

    @SerializedName("current_password")
    public final String currentPassword;

    @SerializedName("new_password")
    public final String newPassword;

    public ChangePasswordRequest(String currentPassword, String newPassword) {
        this.currentPassword = currentPassword;
        this.newPassword = newPassword;
    }
}
