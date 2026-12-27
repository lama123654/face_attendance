package com.example.attendancesystem.face;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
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

import com.example.attendancesystem.R;
import com.example.attendancesystem.network.ApiClient;
import com.example.attendancesystem.network.EnrollmentRequest;
import com.example.attendancesystem.network.EnrollmentStatus;
import com.example.attendancesystem.util.AdminSession;
import com.example.attendancesystem.util.SimpleCallback;
import com.example.attendancesystem.util.UiUtils;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.interfaces.Detector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Admin-authorized face enrollment: captures 5 samples of one employee
 * (front, natural, turned one way, turned the other way, natural), checks they
 * match each other, and saves their embeddings to the backend.
 * Each sample is taken automatically once the pose has been held briefly.
 */
public class EnrollmentActivity extends AppCompatActivity {

    private static final String EXTRA_EMPLOYEE_ID = "employee_id";
    private static final String EXTRA_EMPLOYEE_NAME = "employee_name";

    private static final int SAMPLES = 5;
    private static final float MIN_FACE_WIDTH_SHARE = 0.30f;
    private static final int STEADY_FRAMES = 8;            // about half a second
    private static final float MIN_CONSISTENCY = 0.55f;    // lowest allowed similarity between two samples

    // What each sample needs, and its instruction (same order)
    private static final int[] INSTRUCTIONS = {R.string.enroll_step_front, R.string.enroll_step_natural,
            R.string.enroll_step_side_a, R.string.enroll_step_side_b, R.string.enroll_step_natural_again};

    private int employeeId;
    private PreviewView previewView;
    private FaceOverlayView overlay;
    private TextView textInstruction, textStatus, textProgress;
    private ImageView[] thumbnails;
    private Button buttonSave, buttonRestart;
    private ProgressBar progress;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LifecycleCameraController cameraController;
    private FaceDetector liveDetector;
    private FaceEngine engine;

    private final List<float[]> embeddings = new ArrayList<>();
    private int steadyCount = 0;
    private boolean capturing = false;
    private boolean finishedCapturing = false;

    private final ActivityResultLauncher<String> cameraPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startCamera();
                } else {
                    textStatus.setText(R.string.camera_permission_needed);
                }
            });

    public static Intent intent(Context context, int employeeId, String employeeName) {
        return new Intent(context, EnrollmentActivity.class)
                .putExtra(EXTRA_EMPLOYEE_ID, employeeId)
                .putExtra(EXTRA_EMPLOYEE_NAME, employeeName);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_enrollment);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        employeeId = getIntent().getIntExtra(EXTRA_EMPLOYEE_ID, 0);
        UiUtils.setScreenTitle(this, getString(R.string.enroll_title,
                getIntent().getStringExtra(EXTRA_EMPLOYEE_NAME)));

        previewView = findViewById(R.id.previewView);
        overlay = findViewById(R.id.overlay);
        textInstruction = findViewById(R.id.textInstruction);
        textStatus = findViewById(R.id.textStatus);
        textProgress = findViewById(R.id.textProgress);
        buttonSave = findViewById(R.id.buttonSave);
        buttonRestart = findViewById(R.id.buttonRestart);
        progress = findViewById(R.id.progress);
        thumbnails = new ImageView[]{findViewById(R.id.sample1), findViewById(R.id.sample2),
                findViewById(R.id.sample3), findViewById(R.id.sample4), findViewById(R.id.sample5)};

        buttonSave.setOnClickListener(v -> save());
        buttonRestart.setOnClickListener(v -> restart());
        buttonSave.setEnabled(false);
        showStep();

        // Load the model in the background, then start the camera
        worker.execute(() -> {
            try {
                engine = new FaceEngine(this);
                runOnUiThread(this::askCameraPermission);
            } catch (Exception e) {
                runOnUiThread(() -> textStatus.setText(getString(R.string.model_missing, e.getMessage())));
            }
        });
    }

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
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.15f)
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
    }

    // ---------- Live guidance ----------

    private void onFrame(List<Face> faces) {
        List<Rect> boxes = new ArrayList<>();
        for (Face f : faces) {
            boxes.add(f.getBoundingBox());
        }
        if (finishedCapturing || capturing) {
            overlay.setFaces(boxes, true);
            return;
        }
        int problem = poseProblem(faces);
        overlay.setFaces(boxes, problem == 0);
        if (problem != 0) {
            steadyCount = 0;
            textStatus.setText(problem);
            return;
        }
        steadyCount++;
        textStatus.setText(R.string.enroll_hold_still);
        if (steadyCount >= STEADY_FRAMES) {
            steadyCount = 0;
            capture();
        }
    }

    /** 0 if the live face fits the current step, otherwise a message to show. */
    private int poseProblem(List<Face> faces) {
        if (faces.isEmpty()) {
            return R.string.face_none_short;
        }
        if (faces.size() > 1) {
            return R.string.face_many_short;
        }
        Face face = faces.get(0);
        float share = previewView.getWidth() == 0 ? 0
                : face.getBoundingBox().width() / (float) previewView.getWidth();
        if (share < MIN_FACE_WIDTH_SHARE) {
            return R.string.face_too_far;
        }
        Float left = face.getLeftEyeOpenProbability();
        Float right = face.getRightEyeOpenProbability();
        if (left != null && right != null && (left < 0.5f || right < 0.5f)) {
            return R.string.enroll_open_eyes;
        }
        float turn = face.getHeadEulerAngleY();
        float tilt = Math.abs(face.getHeadEulerAngleZ());
        float upDown = Math.abs(face.getHeadEulerAngleX());
        if (tilt > 15 || upDown > 15) {
            return R.string.enroll_keep_level;
        }
        switch (embeddings.size()) {
            case 2: // turned one way (10-30 degrees)
                return turn >= 10 && turn <= 30 ? 0 : R.string.enroll_step_side_a;
            case 3: // turned the other way
                return turn <= -10 && turn >= -30 ? 0 : R.string.enroll_step_side_b;
            default: // front / natural
                return Math.abs(turn) < 10 ? 0 : R.string.face_not_straight;
        }
    }

    // ---------- Capturing a sample ----------

    private void capture() {
        capturing = true;
        progress.setVisibility(View.VISIBLE);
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
                    runOnUiThread(() -> onSample(result));
                } catch (Exception e) {
                    runOnUiThread(() -> onSampleFailed(getString(R.string.face_error, e.getMessage())));
                }
            }

            @Override
            public void onError(ImageCaptureException error) {
                runOnUiThread(() -> onSampleFailed(getString(R.string.capture_failed, error.getMessage())));
            }
        });
    }

    private void onSample(FaceEngine.Result result) {
        if (!result.ok()) {
            onSampleFailed(getString(problemText(result.problem)));
            return;
        }
        thumbnails[embeddings.size()].setImageBitmap(result.aligned);
        embeddings.add(result.embedding);
        capturing = false;
        progress.setVisibility(View.GONE);

        if (embeddings.size() < SAMPLES) {
            showStep();
        } else {
            finishedCapturing = true;
            checkConsistency();
        }
    }

    private void onSampleFailed(String message) {
        capturing = false;
        progress.setVisibility(View.GONE);
        textStatus.setText(message); // the same step is tried again automatically
    }

    private static int problemText(FaceEngine.Problem problem) {
        switch (problem) {
            case NO_FACE:
                return R.string.face_none_short;
            case MANY_FACES:
                return R.string.face_many_short;
            case EYES_CLOSED:
                return R.string.enroll_open_eyes;
            default:
                return R.string.enroll_retry_light;
        }
    }

    private void showStep() {
        int step = embeddings.size();
        textProgress.setText(getString(R.string.enroll_progress, Math.min(step + 1, SAMPLES), SAMPLES));
        textInstruction.setText(INSTRUCTIONS[Math.min(step, SAMPLES - 1)]);
    }

    /**
     * All five samples should look like the same person. A low score usually means
     * bad lighting, a blurred photo or someone else stepping in.
     */
    private void checkConsistency() {
        float lowest = 1f;
        for (int i = 0; i < embeddings.size(); i++) {
            for (int j = i + 1; j < embeddings.size(); j++) {
                lowest = Math.min(lowest, FaceEmbedder.cosineSimilarity(embeddings.get(i), embeddings.get(j)));
            }
        }
        textProgress.setText(getString(R.string.enroll_all_captured, SAMPLES));
        if (lowest < MIN_CONSISTENCY) {
            textInstruction.setText(R.string.enroll_inconsistent);
            textStatus.setText(String.format(Locale.US, getString(R.string.enroll_lowest), lowest));
            buttonSave.setEnabled(false);
        } else {
            textInstruction.setText(R.string.enroll_ready);
            textStatus.setText(String.format(Locale.US, getString(R.string.enroll_lowest), lowest));
            buttonSave.setEnabled(true);
        }
    }

    private void restart() {
        embeddings.clear();
        for (ImageView thumbnail : thumbnails) {
            thumbnail.setImageDrawable(null);
        }
        finishedCapturing = false;
        capturing = false;
        steadyCount = 0;
        buttonSave.setEnabled(false);
        showStep();
    }

    // ---------- Saving ----------

    private void save() {
        String bearer = AdminSession.bearerOrLogin(this);
        if (bearer == null) {
            return;
        }
        EnrollmentRequest request = new EnrollmentRequest(FaceEmbedder.MODEL_VERSION);
        for (int i = 0; i < embeddings.size(); i++) {
            request.samples.add(new EnrollmentRequest.Sample(i + 1, embeddings.get(i)));
        }
        buttonSave.setEnabled(false);
        buttonRestart.setEnabled(false);
        progress.setVisibility(View.VISIBLE);
        ApiClient.get(this).enrollFace(bearer, employeeId, request).enqueue(new SimpleCallback<EnrollmentStatus>(this) {
            @Override
            protected void onSuccess(EnrollmentStatus status) {
                Toast.makeText(EnrollmentActivity.this,
                        getString(R.string.face_enrolled, status.sampleCount), Toast.LENGTH_LONG).show();
                setResult(RESULT_OK); // tells the employee screen to go back to the list
                finish();
            }

            @Override
            protected void showError(String message) {
                textStatus.setText(message);
            }

            @Override
            protected void onFinishedWithError() {
                progress.setVisibility(View.GONE);
                buttonSave.setEnabled(true);
                buttonRestart.setEnabled(true);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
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
