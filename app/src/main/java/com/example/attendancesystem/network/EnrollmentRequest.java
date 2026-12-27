package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

/** Sent to POST /face/enroll/{id}: five embeddings, numbered 1 to 5. */
public class EnrollmentRequest {

    @SerializedName("model_version")
    public final String modelVersion;

    @SerializedName("samples")
    public final List<Sample> samples = new ArrayList<>();

    public EnrollmentRequest(String modelVersion) {
        this.modelVersion = modelVersion;
    }

    public static class Sample {
        @SerializedName("sample_number")
        public final int sampleNumber;

        @SerializedName("embedding")
        public final float[] embedding;

        public Sample(int sampleNumber, float[] embedding) {
            this.sampleNumber = sampleNumber;
            this.embedding = embedding;
        }
    }
}
