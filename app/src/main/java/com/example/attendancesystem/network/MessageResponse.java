package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** Simple replies like {"message": "PIN set"} */
public class MessageResponse {

    @SerializedName("message")
    public String message;
}
