package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

/** An employee's totals for one month (GET /me/summary, and inside /me/dashboard). */
public class MonthSummary {

    @SerializedName("month")
    public String month;

    @SerializedName("present_days")
    public int presentDays;

    @SerializedName("absent_days")
    public int absentDays;

    @SerializedName("late_arrivals")
    public int lateArrivals;

    @SerializedName("early_departures")
    public int earlyDepartures;

    @SerializedName("missing_checkouts")
    public int missingCheckouts;

    @SerializedName("total_working_hours")
    public String totalWorkingHours;

    @SerializedName("total_overtime_hours")
    public String totalOvertimeHours;
}
