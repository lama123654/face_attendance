package com.example.attendancesystem.network;

import android.content.Context;

import com.example.attendancesystem.util.AppPrefs;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Creates the Retrofit connection to the backend.
 * If the server address is changed in the app, a new connection is made.
 */
public final class ApiClient {

    private static ApiService service;
    private static String currentUrl;

    private ApiClient() {
    }

    public static synchronized ApiService get(Context context) {
        String url = new AppPrefs(context).getServerUrl();

        if (service == null || !url.equals(currentUrl)) {
            OkHttpClient httpClient = new OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .build();

            Retrofit retrofit = new Retrofit.Builder()
                    .baseUrl(url)
                    .client(httpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();

            service = retrofit.create(ApiService.class);
            currentUrl = url;
        }
        return service;
    }
}
