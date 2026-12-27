package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** The reply from GET /dashboard */
public class DashboardResponse {

    @SerializedName("date")
    public String date;

    @SerializedName("is_working_day")
    public boolean isWorkingDay;

    @SerializedName("total_employees")
    public int totalEmployees;

    @SerializedName("present_today")
    public int presentToday;

    @SerializedName("not_arrived_yet")
    public int notArrivedYet;

    @SerializedName("absent_today")
    public int absentToday;

    @SerializedName("currently_inside")
    public int currentlyInside;

    @SerializedName("late_arrivals")
    public int lateArrivals;

    @SerializedName("early_departures")
    public int earlyDepartures;

    @SerializedName("missing_checkouts")
    public int missingCheckouts;

    @SerializedName("overtime_hours_today")
    public String overtimeHoursToday;

    @SerializedName("todays_attendance")
    public List<AttendanceRecord> todaysAttendance;
}
