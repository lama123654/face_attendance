package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** The reply from GET /health. Gson fills these fields from the JSON. */
public class HealthResponse {

    @SerializedName("database")
    public String database;

    @SerializedName("admin_account_exists")
    public boolean adminAccountExists;

    @SerializedName("office_settings_exist")
    public boolean officeSettingsExist;
}
