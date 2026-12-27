package com.example.attendancesystem.network;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;
import retrofit2.http.Streaming;

/**
 * The backend APIs the app calls. Each method matches one API you tested in Swagger.
 * "Authorization" is the saved token, in the form "Bearer <token>".
 */
public interface ApiService {

    @GET("health")
    Call<HealthResponse> health();

    // ----- Login -----

    @POST("auth/admin/login")
    Call<AdminLoginResponse> adminLogin(@Body AdminLoginRequest request);

    @POST("auth/employee/login")
    Call<EmployeeLoginResponse> employeeLogin(@Body EmployeeLoginRequest request);

    @GET("auth/admin/me")
    Call<AdminInfo> adminMe(@Header("Authorization") String bearerToken);

    @GET("auth/employee/me")
    Call<EmployeeInfo> employeeMe(@Header("Authorization") String bearerToken);

    // ----- Kiosk -----

    @POST("kiosk/activate")
    Call<KioskActivation> activateKiosk(@Header("Authorization") String adminBearerToken);

    @GET("kiosk/check")
    Call<Map<String, String>> checkKiosk(@Header("Authorization") String kioskBearerToken);

    // ----- Admin: dashboard and employees -----

    @GET("dashboard")
    Call<DashboardResponse> dashboard(@Header("Authorization") String adminBearerToken);

    /** search and status may be null; Retrofit then leaves them out. */
    @GET("employees")
    Call<List<EmployeeDetail>> employees(@Header("Authorization") String adminBearerToken,
                                         @Query("search") String search,
                                         @Query("employment_status") String employmentStatus);

    @POST("employees")
    Call<EmployeeDetail> registerEmployee(@Header("Authorization") String adminBearerToken,
                                          @Body EmployeeRequest request);

    @GET("employees/{id}")
    Call<EmployeeDetail> employee(@Header("Authorization") String adminBearerToken,
                                  @Path("id") int employeeId);

    @PATCH("employees/{id}")
    Call<EmployeeDetail> updateEmployee(@Header("Authorization") String adminBearerToken,
                                        @Path("id") int employeeId,
                                        @Body EmployeeRequest request);

    @POST("employees/{id}/deactivate")
    Call<EmployeeDetail> deactivateEmployee(@Header("Authorization") String adminBearerToken,
                                            @Path("id") int employeeId);

    @POST("employees/{id}/reactivate")
    Call<EmployeeDetail> reactivateEmployee(@Header("Authorization") String adminBearerToken,
                                            @Path("id") int employeeId);

    @POST("employees/{id}/pin")
    Call<MessageResponse> setEmployeePin(@Header("Authorization") String adminBearerToken,
                                         @Path("id") int employeeId,
                                         @Body PinRequest request);

    @GET("face/status/{id}")
    Call<EnrollmentStatus> enrollmentStatus(@Header("Authorization") String adminBearerToken,
                                            @Path("id") int employeeId);

    // ----- Admin: attendance records -----

    /** Null values are left out of the request. Dates: 2026-12-23 */
    @GET("attendance")
    Call<List<AttendanceRecord>> attendance(@Header("Authorization") String adminBearerToken,
                                            @Query("date_from") String dateFrom,
                                            @Query("date_to") String dateTo,
                                            @Query("employee_id") Integer employeeId,
                                            @Query("attendance_status") String attendanceStatus,
                                            @Query("late_only") Boolean lateOnly);

    @POST("attendance/{id}/correct-checkout")
    Call<AttendanceRecord> correctCheckout(@Header("Authorization") String adminBearerToken,
                                           @Path("id") int attendanceId,
                                           @Body CheckoutCorrectionRequest request);

    @POST("attendance/{id}/correct-checkin")
    Call<AttendanceRecord> correctCheckin(@Header("Authorization") String adminBearerToken,
                                          @Path("id") int attendanceId,
                                          @Body CheckinCorrectionRequest request);

    @POST("attendance/manual")
    Call<AttendanceRecord> manualEntry(@Header("Authorization") String adminBearerToken,
                                       @Body ManualEntryRequest request);

    // ----- Admin: reports -----

    /** file_format "json": shown in the app. Rows differ between report types. */
    @GET("reports")
    Call<JsonObject> report(@Header("Authorization") String adminBearerToken,
                            @Query("report_type") String reportType,
                            @Query("date_from") String dateFrom,
                            @Query("date_to") String dateTo,
                            @Query("employee_id") Integer employeeId,
                            @Query("file_format") String fileFormat);

    /** file_format "xlsx" or "pdf": the file itself. @Streaming = don't load it all into memory. */
    @Streaming
    @GET("reports")
    Call<ResponseBody> downloadReport(@Header("Authorization") String adminBearerToken,
                                      @Query("report_type") String reportType,
                                      @Query("date_from") String dateFrom,
                                      @Query("date_to") String dateTo,
                                      @Query("employee_id") Integer employeeId,
                                      @Query("file_format") String fileFormat);

    // ----- Admin: office settings -----

    @GET("settings")
    Call<OfficeSettings> settings(@Header("Authorization") String adminBearerToken);

    @PUT("settings")
    Call<OfficeSettings> updateSettings(@Header("Authorization") String adminBearerToken,
                                        @Body OfficeSettings settings);

    // ----- Admin: admin accounts -----

    @GET("admins")
    Call<List<AdminAccount>> admins(@Header("Authorization") String adminBearerToken);

    @POST("admins")
    Call<AdminAccount> createAdmin(@Header("Authorization") String adminBearerToken,
                                   @Body AdminCreateRequest request);

    @POST("admins/{id}/deactivate")
    Call<AdminAccount> deactivateAdmin(@Header("Authorization") String adminBearerToken,
                                       @Path("id") int adminId);

    @POST("admins/{id}/reactivate")
    Call<AdminAccount> reactivateAdmin(@Header("Authorization") String adminBearerToken,
                                       @Path("id") int adminId);

    @POST("auth/admin/change-password")
    Call<MessageResponse> changeAdminPassword(@Header("Authorization") String adminBearerToken,
                                              @Body ChangePasswordRequest request);

    // ----- Employee section (only the logged-in employee's own data) -----

    @GET("me/dashboard")
    Call<EmployeeDashboard> myDashboard(@Header("Authorization") String employeeBearerToken);

    @GET("me/profile")
    Call<EmployeeDetail> myProfile(@Header("Authorization") String employeeBearerToken);

    /** month: "2026-12" */
    @GET("me/attendance")
    Call<List<AttendanceRecord>> myAttendance(@Header("Authorization") String employeeBearerToken,
                                              @Query("month") String month);

    @GET("me/summary")
    Call<MonthSummary> mySummary(@Header("Authorization") String employeeBearerToken,
                                 @Query("month") String month);

    @POST("auth/employee/change-password")
    Call<MessageResponse> changeEmployeePassword(@Header("Authorization") String employeeBearerToken,
                                                 @Body ChangePasswordRequest request);

    // ----- Admin: face enrollment -----

    @POST("face/enroll/{id}")
    Call<EnrollmentStatus> enrollFace(@Header("Authorization") String adminBearerToken,
                                      @Path("id") int employeeId,
                                      @Body EnrollmentRequest request);

    // ----- Kiosk (attendance tablet; kiosk token) -----

    @GET("face/templates")
    Call<List<FaceTemplate>> faceTemplates(@Header("Authorization") String kioskBearerToken);

    @POST("attendance/check-in")
    Call<AttendanceResult> checkIn(@Header("Authorization") String kioskBearerToken,
                                   @Body AttendanceActionRequest request);

    @POST("attendance/check-out")
    Call<AttendanceResult> checkOut(@Header("Authorization") String kioskBearerToken,
                                    @Body AttendanceActionRequest request);

    /** Returns the employee's basic details if the Employee ID and PIN are right. */
    @POST("attendance/pin-verify")
    Call<EmployeeInfo> pinVerify(@Header("Authorization") String kioskBearerToken,
                                 @Body PinCheckRequest request);
}
