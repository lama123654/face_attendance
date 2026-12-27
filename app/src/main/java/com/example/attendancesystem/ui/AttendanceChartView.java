package com.example.attendancesystem.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.R;

import java.util.ArrayList;
import java.util.List;

/**
 * A simple chart drawn by hand (no chart library needed). Two kinds:
 *  - Employees: one horizontal bar per employee, split into on-time, late and absent days.
 *  - Days: one vertical bar per day for one employee, as tall as the hours worked,
 *    coloured on time / late / missing check-out / absent.
 */
public class AttendanceChartView extends View {

    public static final int KIND_ON_TIME = 0, KIND_LATE = 1, KIND_MISSING = 2, KIND_ABSENT = 3;

    /** One employee's totals for the period. */
    public static class EmployeeBar {
        final String label;
        final int onTime, late, absent;

        public EmployeeBar(String label, int onTime, int late, int absent) {
            this.label = label;
            this.onTime = Math.max(onTime, 0);
            this.late = Math.max(late, 0);
            this.absent = Math.max(absent, 0);
        }

        int total() {
            return onTime + late + absent;
        }
    }

    /** One day of one employee. */
    public static class DayBar {
        final String date; // "2026-12-23"
        final float hours;
        final int kind;

        public DayBar(String date, float hours, int kind) {
            this.date = date;
            this.hours = Math.max(hours, 0f);
            this.kind = kind;
        }
    }

    private final List<EmployeeBar> employees = new ArrayList<>();
    private final List<DayBar> days = new ArrayList<>();
    private boolean showingDays = false;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint quietText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final int colorOnTime, colorLate, colorMissing, colorAbsent;
    private final float dp;

    public AttendanceChartView(Context context) {
        this(context, null);
    }

    public AttendanceChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        colorOnTime = ContextCompat.getColor(context, R.color.chart_on_time);
        colorLate = ContextCompat.getColor(context, R.color.chart_late);
        colorMissing = ContextCompat.getColor(context, R.color.chart_missing);
        colorAbsent = ContextCompat.getColor(context, R.color.chart_absent);

        // Text colours follow the theme, so the chart is readable in dark mode too
        TypedArray a = context.obtainStyledAttributes(new int[]{
                android.R.attr.textColorPrimary, android.R.attr.textColorSecondary});
        text.setColor(a.getColor(0, 0xFF000000));
        quietText.setColor(a.getColor(1, 0xFF666666));
        a.recycle();

        text.setTextSize(13 * dp);
        quietText.setTextSize(11 * dp);
        grid.setColor(quietText.getColor());
        grid.setAlpha(60);
        grid.setStrokeWidth(1 * dp);
    }

    public void showEmployees(List<EmployeeBar> bars) {
        employees.clear();
        employees.addAll(bars);
        showingDays = false;
        setContentDescription(getContext().getString(R.string.chart_employees_description, bars.size()));
        requestLayout();
        invalidate();
    }

    public void showDays(List<DayBar> bars) {
        days.clear();
        days.addAll(bars);
        showingDays = true;
        setContentDescription(getContext().getString(R.string.chart_days_description, bars.size()));
        requestLayout();
        invalidate();
    }

    // ---------- Size ----------

    private float legendHeight() {
        return 28 * dp;
    }

    private float employeeRowHeight() {
        return 44 * dp;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        float height = showingDays
                ? legendHeight() + 200 * dp
                : legendHeight() + Math.max(employees.size(), 1) * employeeRowHeight();
        setMeasuredDimension(width, (int) Math.ceil(height));
    }

    // ---------- Drawing ----------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        drawLegend(canvas);
        if (showingDays) {
            drawDays(canvas);
        } else {
            drawEmployees(canvas);
        }
    }

    private void drawLegend(Canvas canvas) {
        float x = 0;
        float y = 16 * dp;
        x = legendItem(canvas, x, y, colorOnTime, R.string.chart_on_time);
        x = legendItem(canvas, x, y, colorLate, R.string.chart_late);
        if (showingDays) {
            x = legendItem(canvas, x, y, colorMissing, R.string.chart_missing);
        }
        legendItem(canvas, x, y, colorAbsent, R.string.chart_absent);
    }

    private float legendItem(Canvas canvas, float x, float y, int color, int labelRes) {
        String label = getContext().getString(labelRes);
        fill.setColor(color);
        rect.set(x, y - 9 * dp, x + 10 * dp, y + 1 * dp);
        canvas.drawRoundRect(rect, 2 * dp, 2 * dp, fill);
        canvas.drawText(label, x + 14 * dp, y, quietText);
        return x + 14 * dp + quietText.measureText(label) + 14 * dp;
    }

    /** Horizontal bars: name above, a bar split into on time / late / absent, counts on the right. */
    private void drawEmployees(Canvas canvas) {
        int most = 1;
        for (EmployeeBar e : employees) {
            most = Math.max(most, e.total());
        }
        float width = getWidth();
        float top = legendHeight();
        for (EmployeeBar e : employees) {
            float nameY = top + 16 * dp;
            String counts = getContext().getString(R.string.chart_counts, e.onTime, e.late, e.absent);
            float countsWidth = quietText.measureText(counts);
            // Long names are shortened with "…" so they never run into the counts
            CharSequence name = TextUtils.ellipsize(e.label, text,
                    Math.max(width - countsWidth - 12 * dp, 0), TextUtils.TruncateAt.END);
            canvas.drawText(name, 0, name.length(), 0, nameY, text);
            canvas.drawText(counts, width - countsWidth, nameY, quietText);

            float barTop = top + 24 * dp;
            float barBottom = barTop + 12 * dp;
            float x = 0;
            x = segment(canvas, x, barTop, barBottom, width * e.onTime / most, colorOnTime);
            x = segment(canvas, x, barTop, barBottom, width * e.late / most, colorLate);
            segment(canvas, x, barTop, barBottom, width * e.absent / most, colorAbsent);
            top += employeeRowHeight();
        }
    }

    private float segment(Canvas canvas, float x, float top, float bottom, float length, int color) {
        if (length <= 0) {
            return x;
        }
        fill.setColor(color);
        rect.set(x, top, x + length, bottom);
        canvas.drawRect(rect, fill);
        return x + length;
    }

    /** Vertical bars, one per day: height = hours worked. Absent and missing days get a short stub. */
    private void drawDays(Canvas canvas) {
        float left = 28 * dp;           // room for the hour labels
        float plotTop = legendHeight() + 8 * dp;
        float plotBottom = getHeight() - 22 * dp; // room for the date labels
        float plotWidth = getWidth() - left;

        float most = 8f;
        for (DayBar d : days) {
            most = Math.max(most, d.hours);
        }
        int scaleTop = (int) Math.ceil(most / 2f) * 2; // round up to an even number of hours

        // Horizontal lines every 2 hours, labelled on the left
        for (int h = 0; h <= scaleTop; h += 2) {
            float y = plotBottom - (plotBottom - plotTop) * h / scaleTop;
            canvas.drawLine(left, y, getWidth(), y, grid);
            String label = getContext().getString(R.string.chart_hours_tick, h);
            canvas.drawText(label, left - 6 * dp - quietText.measureText(label), y + 4 * dp, quietText);
        }
        if (days.isEmpty()) {
            return;
        }

        float slot = plotWidth / days.size();
        float barWidth = Math.max(slot * 0.7f, 1f);
        int labelEvery = (int) Math.ceil(days.size() / 10f); // at most about 10 date labels
        float stub = 4 * dp;

        for (int i = 0; i < days.size(); i++) {
            DayBar d = days.get(i);
            float x = left + slot * i + (slot - barWidth) / 2;
            float barTopY;
            if (d.kind == KIND_ABSENT || d.kind == KIND_MISSING) {
                barTopY = plotBottom - stub;
            } else {
                barTopY = plotBottom - (plotBottom - plotTop) * d.hours / scaleTop;
                barTopY = Math.min(barTopY, plotBottom - 1 * dp); // a check-in with 0 h still shows
            }
            fill.setColor(colorFor(d.kind));
            rect.set(x, barTopY, x + barWidth, plotBottom);
            canvas.drawRect(rect, fill);

            if (i % labelEvery == 0 && d.date.length() >= 10) {
                String day = String.valueOf(Integer.parseInt(d.date.substring(8, 10)));
                float labelX = x + barWidth / 2 - quietText.measureText(day) / 2;
                canvas.drawText(day, labelX, plotBottom + 16 * dp, quietText);
            }
        }
    }

    private int colorFor(int kind) {
        switch (kind) {
            case KIND_LATE:
                return colorLate;
            case KIND_MISSING:
                return colorMissing;
            case KIND_ABSENT:
                return colorAbsent;
            default:
                return colorOnTime;
        }
    }
}
