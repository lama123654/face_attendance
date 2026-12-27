package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** One enrolled employee's face samples, from GET /face/templates (kiosk only). */
public class FaceTemplate {

    @SerializedName("employee_id")
    public int employeeId;

    @SerializedName("employee_code")
    public String employeeCode;

    @SerializedName("full_name")
    public String fullName;

    @SerializedName("model_version")
    public String modelVersion;

    /** 5 embeddings of 128 numbers each */
    @SerializedName("embeddings")
    public List<float[]> embeddings;
}
