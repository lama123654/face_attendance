package com.example.attendancesystem.network;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** GET and PUT /settings. Times are text like "09:00" or "09:00:00". */
public class OfficeSettings {

    @SerializedName("office_start_time")
    public String officeStartTime;

    @SerializedName("office_end_time")
    public String officeEndTime;

    @SerializedName("late_grace_minutes")
    public int lateGraceMinutes;

    @SerializedName("min_overtime_minutes")
    public int minOvertimeMinutes;

    /** e.g. ["SUN", "MON", "TUE", "WED", "THU", "FRI"] */
    @SerializedName("working_days")
    public List<String> workingDays;

    @SerializedName("absence_marking_time")
    public String absenceMarkingTime;
}
