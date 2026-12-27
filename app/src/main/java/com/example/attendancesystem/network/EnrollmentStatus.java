package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** The reply from GET /face/status/{id} */
public class EnrollmentStatus {

    @SerializedName("enrolled")
    public boolean enrolled;

    @SerializedName("sample_count")
    public int sampleCount;

    @SerializedName("model_version")
    public String modelVersion;

    @SerializedName("enrolled_at")
    public String enrolledAt;
}
