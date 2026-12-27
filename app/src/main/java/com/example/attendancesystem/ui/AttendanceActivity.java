package com.example.attendancesystem.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.mlkit.vision.MlKitAnalyzer;
import androidx.camera.view.CameraController;
import androidx.camera.view.LifecycleCameraController;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.example.attendancesystem.MainActivity;
import com.example.attendancesystem.R;
import com.example.attendancesystem.face.FaceEngine;
import com.example.attendancesystem.face.FaceMatcher;
import com.example.attendancesystem.face.FaceOverlayView;
import com.example.attendancesystem.face.LivenessChecker;
import com.example.attendancesystem.network.AdminLoginRequest;
import com.example.attendancesystem.network.AdminLoginResponse;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.AttendanceActionRequest;
import com.example.attendancesystem.network.AttendanceResult;
import com.example.attendancesystem.network.EmployeeInfo;
import com.example.attendancesystem.network.FaceTemplate;
import com.example.attendancesystem.network.PinCheckRequest;
import com.example.attendancesystem.util.ApiErrors;
import com.example.attendancesystem.util.AppPrefs;
import com.example.attendancesystem.util.UiUtils;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.interfaces.Detector;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * The attendance kiosk (office entrance tablet). No login: it only works on a device
 * an admin has activated.
 *
 * Flow: scanning -> liveness challenge -> photo -> recognition -> employee shown ->
 * Check In / Check Out -> backend records it -> result -> back to scanning.
 * After 3 failed face attempts, "Use PIN" appears (or at once if the camera can't be used).
 * Attendance is only recorded when the backend accepts it: no offline attendance.
 *
 * Kiosk mode: Back does nothing; an admin leaves by long-pressing the title and logging in.
 * (For full protection also turn on Android's "App pinning" on the tablet.)
 */
public class AttendanceActivity extends AppCompatActivity {

    private enum Stage { LOADING, NOT_ACTIVATED, SCANNING, LIVENESS, RECOGNIZING, IDENTIFIED, SUBMITTING, RESULT }

    private static final int STEADY_FRAMES = 5;
    private static final float MIN_FACE_WIDTH_SHARE = 0.25f;
    private static final long LIVENESS_TIMEOUT_MS = 8_000;
    private static final int FAILURES_BEFORE_PIN = 3;
    private static final long IDENTIFIED_TIMEOUT_MS = 15_000;   // nobody tapped a button
    private static final long RESULT_SHOW_MS = 4_000;
    private static final long FAILURE_SHOW_MS = 2_500;
    private static final long IDLE_RESET_MS = 30_000;           // forget failures when nobody is there
    private static final long TEMPLATE_REFRESH_MS = 5 * 60_000; // new enrollments appear within 5 min

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private AppPrefs prefs;
    private PreviewView previewView;
    private FaceOverlayView overlay;
    private TextView textStatus, textInstruction, textEmployee, textTemplates;
    private View panelEmployee;
    private Button buttonUsePin;

    private LifecycleCameraController cameraController;
    private FaceDetector liveDetector;
    private FaceEngine engine;
    private List<FaceTemplate> templates = new ArrayList<>();

    private Stage stage = Stage.LOADING;
    private int steadyCount = 0;
    private int failures = 0;
    private long lastFaceSeen = System.currentTimeMillis();
    private LivenessChecker liveness;

    // The identified employee and how they were verified
    private String employeeCode;
    private String method;   // "FACE" or "PIN"
    private String pin;      // only for PIN

    private final Runnable backToScanning = this::startScanning;
    private final Runnable refreshTemplates = new Runnable() {
        @Override
        public void run() {
            loadTemplates();
            handler.postDelayed(this, TEMPLATE_REFRESH_MS);
        }
    };

    private final ActivityResultLauncher<String> cameraPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startCamera();
                } else {
                    showStatus(getString(R.string.camera_permission_needed), Color.YELLOW);
                    buttonUsePin.setVisibility(View.VISIBLE); // no camera: PIN straight away
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_attendance);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));
        // Dark kiosk screen: light status-bar and navigation icons so they stay visible
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);
        UiUtils.setScreenTitle(this, R.string.attendance_title);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); // kiosk screen stays on

        prefs = new AppPrefs(this);
        previewView = findViewById(R.id.previewView);
        overlay = findViewById(R.id.overlay);
        textStatus = findViewById(R.id.textStatus);
        textInstruction = findViewById(R.id.textInstruction);
        textEmployee = findViewById(R.id.textEmployee);
        textTemplates = findViewById(R.id.textTemplates);
        panelEmployee = findViewById(R.id.panelEmployee);
        buttonUsePin = findViewById(R.id.buttonUsePin);

        findViewById(R.id.buttonCheckIn).setOnClickListener(v -> submit(true));
        findViewById(R.id.buttonCheckOut).setOnClickListener(v -> submit(false));
        findViewById(R.id.buttonCancel).setOnClickListener(v -> startScanning());
        buttonUsePin.setOnClickListener(v -> showPinDialog());

        // Kiosk mode: people can't leave the attendance screen; only an admin can
        findViewById(R.id.screenTitle).setOnLongClickListener(v -> {
            showAdminExitDialog();
            return true;
        });
        if (prefs.isKioskMode()) {
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    Toast.makeText(AttendanceActivity.this, R.string.kiosk_locked, Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (prefs.getKioskToken() == null) {
            notActivated();
            return;
        }
        showStatus(getString(R.string.kiosk_loading), Color.WHITE);
        worker.execute(() -> {
            try {
                engine = new FaceEngine(this);
                runOnUiThread(this::askCameraPermission);
            } catch (Exception e) {
                runOnUiThread(() -> {
                    showStatus(getString(R.string.model_missing, e.getMessage()), Color.YELLOW);
                    buttonUsePin.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs.getKioskToken() != null) {
            handler.post(refreshTemplates);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refreshTemplates);
    }

    private void notActivated() {
        stage = Stage.NOT_ACTIVATED;
        showStatus(getString(R.string.kiosk_not_activated), Color.YELLOW);
        textInstruction.setText("");
        buttonUsePin.setVisibility(View.GONE);
    }

    private String kioskBearer() {
        String token = prefs.getKioskToken();
        return token == null ? null : AppPrefs.bearer(token);
    }

    // ---------- Enrolled faces ----------

    private void loadTemplates() {
        String bearer = kioskBearer();
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).faceTemplates(bearer).enqueue(new Callback<List<FaceTemplate>>() {
            @Override
            public void onResponse(Call<List<FaceTemplate>> call, Response<List<FaceTemplate>> response) {
                if (isFinishing()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    templates = response.body();
                    textTemplates.setText(getString(R.string.templates_loaded, templates.size(),
                            DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date())));
                } else if (response.code() == 401 || response.code() == 403) {
                    prefs.setKioskToken(null); // activation cancelled on the server
                    notActivated();
                } else {
                    textTemplates.setText(ApiErrors.message(AttendanceActivity.this, response));
                }
            }

            @Override
            public void onFailure(Call<List<FaceTemplate>> call, Throwable error) {
                if (!isFinishing()) {
                    textTemplates.setText(R.string.server_unavailable);
                }
            }
        });
    }

    // ---------- Camera ----------

    private void askCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA);
        }
    }

    private void startCamera() {
        liveDetector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) // eyes / smile
                .setMinFaceSize(0.15f)
                .enableTracking() // the same person must finish the liveness check
                .build());
        List<Detector<?>> detectors = new ArrayList<>();
        detectors.add(liveDetector);
        Executor main = ContextCompat.getMainExecutor(this);

        cameraController = new LifecycleCameraController(this);
        cameraController.setCameraSelector(CameraSelector.DEFAULT_FRONT_CAMERA);
        cameraController.setEnabledUseCases(CameraController.IMAGE_CAPTURE | CameraController.IMAGE_ANALYSIS);
        cameraController.setImageAnalysisAnalyzer(main, new MlKitAnalyzer(detectors,
                ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, main, result -> {
                    List<Face> faces = result.getValue(liveDetector);
                    if (faces != null) {
                        onFrame(faces);
                    }
                }));
        cameraController.bindToLifecycle(this);
        previewView.setController(cameraController);
        startScanning();
    }

    // ---------- Stages ----------

    private void startScanning() {
        handler.removeCallbacks(backToScanning);
        stage = Stage.SCANNING;
        liveness = null;
        steadyCount = 0;
        employeeCode = null;
        method = null;
        pin = null;
        panelEmployee.setVisibility(View.GONE);
        showStatus(getString(R.string.kiosk_stand_in_front), Color.WHITE);
        textInstruction.setText("");
        buttonUsePin.setVisibility(failures >= FAILURES_BEFORE_PIN ? View.VISIBLE : View.GONE);
    }

    private void onFrame(List<Face> faces) {
        List<Rect> boxes = new ArrayList<>();
        for (Face f : faces) {
            boxes.add(f.getBoundingBox());
        }
        overlay.setFaces(boxes, faces.size() == 1);

        long now = System.currentTimeMillis();
        if (!faces.isEmpty()) {
            lastFaceSeen = now;
        } else if (now - lastFaceSeen > IDLE_RESET_MS && failures > 0 && stage == Stage.SCANNING) {
            failures = 0; // the previous person has gone
            buttonUsePin.setVisibility(View.GONE);
        }

        if (stage == Stage.SCANNING) {
            scan(faces);
        } else if (stage == Stage.LIVENESS) {
            checkLiveness(faces);
        }
    }

    private void scan(List<Face> faces) {
        if (faces.isEmpty()) {
            steadyCount = 0;
            showStatus(getString(R.string.kiosk_stand_in_front), Color.WHITE);
            return;
        }
        if (faces.size() > 1) {
            steadyCount = 0;
            showStatus(getString(R.string.kiosk_one_person), Color.YELLOW);
            return;
        }
        Face face = faces.get(0);
        float share = previewView.getWidth() == 0 ? 0
                : face.getBoundingBox().width() / (float) previewView.getWidth();
        if (share < MIN_FACE_WIDTH_SHARE) {
            steadyCount = 0;
            showStatus(getString(R.string.face_too_far), Color.YELLOW);
            return;
        }
        if (Math.abs(face.getHeadEulerAngleY()) > 15 || Math.abs(face.getHeadEulerAngleZ()) > 15) {
            steadyCount = 0;
            showStatus(getString(R.string.face_not_straight), Color.YELLOW);
            return;
        }
        if (templates.isEmpty()) {
            showStatus(getString(R.string.kiosk_no_templates), Color.YELLOW);
            return;
        }
        if (++steadyCount >= STEADY_FRAMES) {
            // A random challenge each time, so a prepared video can't know what to do
            stage = Stage.LIVENESS;
            liveness = LivenessChecker.random(LIVENESS_TIMEOUT_MS);
            showStatus(getString(R.string.kiosk_liveness_title), Color.WHITE);
            textInstruction.setText(liveness.instructionRes());
        }
    }

    private void checkLiveness(List<Face> faces) {
        if (faces.size() > 1) {
            failAttempt(getString(R.string.kiosk_one_person));
            return;
        }
        if (faces.isEmpty()) {
            return; // the timeout handles someone walking away
        }
        LivenessChecker.State state = liveness.update(faces.get(0));
        if (state == LivenessChecker.State.PASSED) {
            recognize();
        } else if (state == LivenessChecker.State.FAILED_TIMEOUT) {
            failAttempt(getString(R.string.liveness_timeout));
        } else if (state == LivenessChecker.State.FAILED_FACE_CHANGED) {
            failAttempt(getString(R.string.liveness_face_changed));
        }
    }

    /** Liveness passed: take a photo straight away and find who it is. */
    private void recognize() {
        stage = Stage.RECOGNIZING;
        showStatus(getString(R.string.kiosk_recognizing), Color.WHITE);
        textInstruction.setText("");
        cameraController.takePicture(worker, new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(ImageProxy image) {
                Bitmap photo;
                try {
                    photo = FaceEngine.rotate(image.toBitmap(), image.getImageInfo().getRotationDegrees());
                } finally {
                    image.close();
                }
                try {
                    FaceEngine.Result result = engine.process(photo);
                    FaceMatcher.Match match = result.ok() ? FaceMatcher.find(result.embedding, templates) : null;
                    runOnUiThread(() -> onRecognized(result, match));
                } catch (Exception e) {
                    runOnUiThread(() -> failAttempt(getString(R.string.face_error, e.getMessage())));
                }
            }

            @Override
            public void onError(ImageCaptureException error) {
                runOnUiThread(() -> failAttempt(getString(R.string.capture_failed, error.getMessage())));
            }
        });
    }

    private void onRecognized(FaceEngine.Result result, FaceMatcher.Match match) {
        if (!result.ok()) {
            failAttempt(getString(R.string.kiosk_face_unclear));
            return;
        }
        if (match == null || match.employee == null) {
            failAttempt(getString(R.string.kiosk_not_recognized));
            return;
        }
        showIdentified(match.employee.employeeCode, match.employee.fullName, "FACE", null);
    }

    private void showIdentified(String code, String name, String howVerified, String pinUsed) {
        stage = Stage.IDENTIFIED;
        employeeCode = code;
        method = howVerified;
        pin = pinUsed;
        showStatus(getString(R.string.kiosk_hello), Color.GREEN);
        textInstruction.setText(R.string.kiosk_choose_action);
        textEmployee.setText(getString(R.string.name_with_code, name, code));
        panelEmployee.setVisibility(View.VISIBLE);
        buttonUsePin.setVisibility(View.GONE);
        handler.removeCallbacks(backToScanning);
        handler.postDelayed(backToScanning, IDENTIFIED_TIMEOUT_MS); // nobody chose: start again
    }

    private void failAttempt(String message) {
        failures++;
        stage = Stage.RESULT;
        liveness = null;
        showStatus(message, Color.YELLOW);
        textInstruction.setText(failures >= FAILURES_BEFORE_PIN ? getString(R.string.kiosk_try_pin)
                : getString(R.string.kiosk_try_again));
        if (failures >= FAILURES_BEFORE_PIN) {
            buttonUsePin.setVisibility(View.VISIBLE);
        }
        handler.removeCallbacks(backToScanning);
        handler.postDelayed(backToScanning, FAILURE_SHOW_MS);
    }

    // ---------- Check In / Check Out ----------

    private void submit(boolean checkIn) {
        String bearer = kioskBearer();
        if (bearer == null || employeeCode == null) {
            return;
        }
        handler.removeCallbacks(backToScanning);
        stage = Stage.SUBMITTING;
        panelEmployee.setVisibility(View.GONE);
        showStatus(getString(R.string.kiosk_saving), Color.WHITE);
        textInstruction.setText("");

        AttendanceActionRequest request = new AttendanceActionRequest(employeeCode, method, pin);
        Call<AttendanceResult> call = checkIn
                ? ApiClient.get(this).checkIn(bearer, request)
                : ApiClient.get(this).checkOut(bearer, request);
        call.enqueue(new Callback<AttendanceResult>() {
            @Override
            public void onResponse(Call<AttendanceResult> call, Response<AttendanceResult> response) {
                if (isFinishing()) {
                    return;
                }
                // The person was identified and the backend answered: start fresh for the next person
                failures = 0;
                if (response.isSuccessful() && response.body() != null) {
                    showResult(response.body().message, Color.GREEN);
                } else if (response.code() == 401 && "FACE".equals(method)) {
                    prefs.setKioskToken(null); // kiosk activation no longer valid
                    notActivated();
                } else {
                    // e.g. "already checked in today at 09:05" or "hasn't checked in today"
                    showResult(ApiErrors.message(AttendanceActivity.this, response), Color.YELLOW);
                }
            }

            @Override
            public void onFailure(Call<AttendanceResult> call, Throwable error) {
                if (!isFinishing()) {
                    showResult(getString(R.string.kiosk_not_recorded), Color.RED);
                }
            }
        });
    }

    private void showResult(String message, int color) {
        stage = Stage.RESULT;
        buttonUsePin.setVisibility(failures >= FAILURES_BEFORE_PIN ? View.VISIBLE : View.GONE);
        showStatus(message, color);
        textInstruction.setText("");
        handler.removeCallbacks(backToScanning);
        handler.postDelayed(backToScanning, RESULT_SHOW_MS);
    }

    // ---------- PIN backup ----------

    private void showPinDialog() {
        handler.removeCallbacks(backToScanning);
        stage = Stage.RESULT; // pause face scanning while the dialog is open

        View view = LayoutInflater.from(this).inflate(R.layout.dialog_pin, null);
        TextInputLayout layoutCode = view.findViewById(R.id.layoutCode);
        TextInputLayout layoutPin = view.findViewById(R.id.layoutPin);
        TextInputEditText editCode = view.findViewById(R.id.editCode);
        TextInputEditText editPin = view.findViewById(R.id.editPin);
        TextView textError = view.findViewById(R.id.textError);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.use_pin)
                .setView(view)
                .setPositiveButton(R.string.continue_button, null)
                .setNegativeButton(R.string.cancel, (d, w) -> startScanning())
                .setOnCancelListener(d -> startScanning())
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String code = editCode.getText() == null ? "" : editCode.getText().toString().trim().toUpperCase();
            String pinText = editPin.getText() == null ? "" : editPin.getText().toString();
            layoutCode.setError(code.isEmpty() ? getString(R.string.error_required) : null);
            layoutPin.setError(pinText.matches("\\d{6}") ? null : getString(R.string.error_pin));
            if (code.isEmpty() || !pinText.matches("\\d{6}")) {
                return;
            }
            verifyPin(code, pinText, dialog, textError);
        }));
        dialog.show();
    }

    private void verifyPin(String code, String pinText, AlertDialog dialog, TextView errorView) {
        String bearer = kioskBearer();
        if (bearer == null) {
            return;
        }
        ApiClient.get(this).pinVerify(bearer, new PinCheckRequest(code, pinText)).enqueue(new Callback<EmployeeInfo>() {
            @Override
            public void onResponse(Call<EmployeeInfo> call, Response<EmployeeInfo> response) {
                if (isFinishing()) {
                    return;
                }
                EmployeeInfo employee = response.body();
                if (response.isSuccessful() && employee != null) {
                    dialog.dismiss();
                    showIdentified(employee.employeeCode, employee.fullName, "PIN", pinText);
                } else {
                    // "Incorrect Employee ID or PIN", or "Too many wrong PINs. Try again after 09:15"
                    errorView.setText(ApiErrors.message(AttendanceActivity.this, response));
                    errorView.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onFailure(Call<EmployeeInfo> call, Throwable error) {
                if (!isFinishing()) {
                    errorView.setText(R.string.kiosk_not_recorded);
                    errorView.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    // ---------- Admin exit (kiosk mode) ----------

    private void showAdminExitDialog() {
        handler.removeCallbacks(backToScanning);
        stage = Stage.RESULT; // pause scanning while the dialog is open

        View view = LayoutInflater.from(this).inflate(R.layout.dialog_admin_exit, null);
        TextInputLayout layoutUser = view.findViewById(R.id.layoutUser);
        TextInputLayout layoutPassword = view.findViewById(R.id.layoutPassword);
        TextInputEditText editUser = view.findViewById(R.id.editUser);
        TextInputEditText editPassword = view.findViewById(R.id.editPassword);
        TextView textError = view.findViewById(R.id.textError);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.admin_exit_title)
                .setView(view)
                .setPositiveButton(R.string.login, null)
                .setNegativeButton(R.string.cancel, (d, w) -> startScanning())
                .setOnCancelListener(d -> startScanning())
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String user = editUser.getText() == null ? "" : editUser.getText().toString().trim();
            String password = editPassword.getText() == null ? "" : editPassword.getText().toString();
            layoutUser.setError(user.isEmpty() ? getString(R.string.error_required) : null);
            layoutPassword.setError(password.isEmpty() ? getString(R.string.error_required) : null);
            if (user.isEmpty() || password.isEmpty()) {
                return;
            }
            ApiClient.get(this).adminLogin(new AdminLoginRequest(user, password)).enqueue(new Callback<AdminLoginResponse>() {
                @Override
                public void onResponse(Call<AdminLoginResponse> call, Response<AdminLoginResponse> response) {
                    if (isFinishing()) {
                        return;
                    }
                    if (response.isSuccessful() && response.body() != null) {
                        prefs.setAdminToken(response.body().accessToken);
                        dialog.dismiss();
                        showExitChoices();
                    } else {
                        textError.setText(ApiErrors.message(AttendanceActivity.this, response));
                        textError.setVisibility(View.VISIBLE);
                    }
                }

                @Override
                public void onFailure(Call<AdminLoginResponse> call, Throwable error) {
                    if (!isFinishing()) {
                        textError.setText(ApiErrors.unreachable(AttendanceActivity.this));
                        textError.setVisibility(View.VISIBLE);
                    }
                }
            });
        }));
        dialog.show();
    }

    private void showExitChoices() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.admin_exit_choose)
                .setItems(new CharSequence[]{getString(R.string.exit_to_home), getString(R.string.exit_kiosk_mode_off),
                        getString(R.string.cancel)}, (d, which) -> {
                    if (which == 2) {
                        startScanning();
                        return;
                    }
                    if (which == 1) {
                        prefs.setKioskMode(false);
                        Toast.makeText(this, R.string.kiosk_mode_off, Toast.LENGTH_LONG).show();
                    }
                    startActivity(new Intent(this, MainActivity.class).putExtra(MainActivity.EXTRA_STAY_HOME, true));
                    finish();
                })
                .setOnCancelListener(d -> startScanning())
                .show();
    }

    // ---------- Helpers ----------

    private void showStatus(String message, int color) {
        textStatus.setText(message);
        textStatus.setTextColor(color);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (liveDetector != null) {
            liveDetector.close();
        }
        worker.execute(() -> {
            if (engine != null) {
                engine.close();
            }
        });
        worker.shutdown();
    }
}
