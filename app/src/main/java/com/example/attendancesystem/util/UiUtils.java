package com.example.attendancesystem.util;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.attendancesystem.R;

/** Small helpers shared by all screens. */
public final class UiUtils {

    private UiUtils() {
    }

    /** Shows the screen's title at the top. (Back uses the phone's own Back button.) */
    public static void setScreenTitle(Activity activity, CharSequence title) {
        TextView view = activity.findViewById(R.id.screenTitle);
        view.setText(title);
    }

    public static void setScreenTitle(Activity activity, int titleRes) {
        setScreenTitle(activity, activity.getString(titleRes));
    }

    /** Keeps a screen's content away from the status bar and navigation bar. */
    public static void applySystemBarPadding(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }
}
