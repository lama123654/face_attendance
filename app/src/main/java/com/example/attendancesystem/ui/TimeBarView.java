package com.example.attendancesystem.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;

/**
 * A thin bar for one day: the track runs from 07:00 to 19:00, a grey band marks
 * office hours, and a coloured part shows when the employee was in.
 * A part with an unknown end (no check-out yet) or unknown start (no check-in) is drawn faded.
 */
public class TimeBarView extends View {

    private static final int START = 7 * 60, END = 19 * 60; // the track, in minutes of the day

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int trackColor, bandColor;

    private int officeStart = 9 * 60, officeEnd = 17 * 60;
    private int from = -1, to = -1;  // minutes of the day; -1 = unknown
    private int color;
    private boolean faded;

    public TimeBarView(Context context) {
        this(context, null);
    }

    public TimeBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        trackColor = ContextCompat.getColor(context, R.color.neutral_soft);
        bandColor = ContextCompat.getColor(context, R.color.line);
        color = ContextCompat.getColor(context, R.color.brand);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the times are in the text beside it
    }

    public void setOfficeHours(int startMinutes, int endMinutes) {
        officeStart = startMinutes;
        officeEnd = endMinutes;
        invalidate();
    }

    /**
     * @param fromMinutes check-in (-1 if unknown: then the office start is used, faded)
     * @param toMinutes   check-out (-1 if unknown: then the office end is used, faded)
     */
    public void setPeriod(int fromMinutes, int toMinutes, int barColor) {
        faded = fromMinutes < 0 || toMinutes < 0;
        from = fromMinutes < 0 ? Math.min(officeStart, toMinutes < 0 ? officeStart : toMinutes) : fromMinutes;
        to = toMinutes < 0 ? Math.max(officeEnd, from) : toMinutes;
        color = barColor;
        invalidate();
    }

    /** Nothing to show (absent or no record): only the track and office band. */
    public void clearPeriod() {
        from = to = -1;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int height = (int) (8 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height);
    }

    private float x(int minutes) {
        int clamped = Math.max(START, Math.min(END, minutes));
        return getWidth() * (clamped - START) / (float) (END - START);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float r = getHeight() / 2f;
        paint.setAlpha(255);

        paint.setColor(trackColor);
        rect.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(rect, r, r, paint);

        paint.setColor(bandColor);
        rect.set(x(officeStart), 0, x(officeEnd), getHeight());
        canvas.drawRoundRect(rect, r, r, paint);

        if (from >= 0 && to > from) {
            paint.setColor(color);
            paint.setAlpha(faded ? 110 : 255);
            rect.set(x(from), 0, Math.max(x(to), x(from) + getHeight()), getHeight());
            canvas.drawRoundRect(rect, r, r, paint);
        }
    }
}
