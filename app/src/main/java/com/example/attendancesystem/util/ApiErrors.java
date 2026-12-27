package com.example.attendancesystem.util;

import android.content.Context;

import com.example.attendancesystem.R;

import org.json.JSONArray;
import org.json.JSONObject;

import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Turns a failed backend reply into a short message for the user.
 * The backend sends errors as {"detail": "..."} or {"detail": [{"msg": "..."}]}.
 */
public final class ApiErrors {

    private ApiErrors() {
    }

    public static String message(Context context, Response<?> response) {
        try (ResponseBody body = response.errorBody()) {
            if (body != null) {
                JSONObject json = new JSONObject(body.string());
                Object detail = json.opt("detail");
                if (detail instanceof String) {
                    return (String) detail;
                }
                if (detail instanceof JSONArray && ((JSONArray) detail).length() > 0) {
                    JSONObject first = ((JSONArray) detail).optJSONObject(0);
                    if (first != null && first.has("msg")) {
                        return first.optString("msg").replace("Value error, ", "");
                    }
                }
            }
        } catch (Exception ignored) {
            // Not the usual error format: fall through to the generic message
        }
        return context.getString(R.string.error_server_code, response.code());
    }

    /** For when the server couldn't be reached at all. */
    public static String unreachable(Context context) {
        return context.getString(R.string.error_unreachable);
    }

    /** True when the saved login is no longer valid. */
    public static boolean isLoggedOut(Response<?> response) {
        return response.code() == 401 || response.code() == 403;
    }
}
