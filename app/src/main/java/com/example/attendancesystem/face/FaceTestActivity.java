package com.example.attendancesystem.face;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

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
import com.example.attendancesystem.util.UiUtils;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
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
 * FACE TEST, step 2: take a photo, find the face, align it and turn it into
 * 128 numbers with MobileFaceNet; then compare two faces.
 *
 * FACE TEST, step 1: camera preview + ML Kit face detection.
 * Shows how many faces are visible, how big the face is, which way the head
 * is turned and whether the eyes are open. These checks are reused later for
 * enrollment, liveness (blink / turn head) and the kiosk.
 */
public class FaceTestActivity extends AppCompatActivity {

    // A face narrower than this share of the screen is too far away
    private static final float MIN_FACE_WIDTH_SHARE = 0.25f;
    // Head turned or tilted more than this (degrees) is not "looking straight"
    private static final float MAX_ANGLE = 15f;

    private PreviewView previewView;
    private FaceOverlayView overlay;
    private TextView textInfo;

    private LifecycleCameraController cameraController;
    private FaceDetector faceDetector;

    // Step 2: still photos, landmarks, MobileFaceNet
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private FaceDetector stillDetector;
    private FaceEmbedder embedder;
    private float[] savedEmbedding;

    private ImageView imageA;
    private ImageView imageB;
    private TextView textResult;
    private Button buttonSave;
    private Button buttonCompare;

    // Liveness test (null when not running)
    private LivenessChecker liveness;

    private final ActivityResultLauncher<String> cameraPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startCamera();
                } else {
                    textInfo.setText(R.string.camera_permission_needed);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_face_test);
        UiUtils.applySystemBarPadding(findViewById(R.id.main));

        UiUtils.setScreenTitle(this, R.string.face_test);
        previewView = findViewById(R.id.previewView);
        overlay = findViewById(R.id.overlay);
        textInfo = findViewById(R.id.textInfo);
        imageA = findViewById(R.id.imageA);
        imageB = findViewById(R.id.imageB);
        textResult = findViewById(R.id.textResult);
        buttonSave = findViewById(R.id.buttonSaveFace);
        buttonCompare = findViewById(R.id.buttonCompare);
        buttonSave.setOnClickListener(v -> captureFace(true));
        buttonCompare.setOnClickListener(v -> captureFace(false));
        findViewById(R.id.buttonLiveness).setOnClickListener(v -> {
            liveness = LivenessChecker.random(8000); // 8 seconds to do it
            textResult.setText(liveness.instructionRes());
        });
        buttonCompare.setEnabled(false);

        // Accurate mode + landmarks (eyes, nose, mouth) for alignment
        stillDetector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .build());
        worker.execute(this::loadModel);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA);
        }
    }

    private void startCamera() {
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                // Eye-open and smile probabilities: needed later for the blink check
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.15f)
                .enableTracking() // same person throughout the liveness check
                .build();
        faceDetector = FaceDetection.getClient(options);

        List<Detector<?>> detectors = new ArrayList<>();
        detectors.add(faceDetector);
        Executor mainExecutor = ContextCompat.getMainExecutor(this);

        cameraController = new LifecycleCameraController(this);
        cameraController.setCameraSelector(CameraSelector.DEFAULT_FRONT_CAMERA);
        cameraController.setEnabledUseCases(
                CameraController.IMAGE_CAPTURE | CameraController.IMAGE_ANALYSIS);
        // VIEW_REFERENCED: face boxes come back already matched to the preview
        // (scaled and mirrored), so they can be drawn directly
        cameraController.setImageAnalysisAnalyzer(mainExecutor, new MlKitAnalyzer(
                detectors,
                ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                mainExecutor,
                result -> {
                    List<Face> faces = result.getValue(faceDetector);
                    if (faces == null) {
                        Throwable error = result.getThrowable(faceDetector);
                        textInfo.setText(getString(R.string.face_error,
                                error == null ? "?" : error.getMessage()));
                        return;
                    }
                    showFaces(faces);
                }));
        cameraController.bindToLifecycle(this);
        previewView.setController(cameraController);
    }

    private void showFaces(List<Face> faces) {
        List<Rect> boxes = new ArrayList<>();
        for (Face face : faces) {
            boxes.add(face.getBoundingBox());
        }

        if (faces.isEmpty()) {
            overlay.setFaces(boxes, false);
            textInfo.setText(R.string.face_none);
            return;
        }
        if (faces.size() > 1) {
            overlay.setFaces(boxes, false);
            textInfo.setText(getString(R.string.face_many, faces.size()));
            return;
        }

        Face face = faces.get(0);
        updateLiveness(face);
        float widthShare = previewView.getWidth() == 0 ? 0
                : face.getBoundingBox().width() / (float) previewView.getWidth();
        float turn = face.getHeadEulerAngleY();  // left / right
        float tilt = face.getHeadEulerAngleZ();  // sideways tilt
        float up = face.getHeadEulerAngleX();    // up / down

        String problem = null;
        if (widthShare < MIN_FACE_WIDTH_SHARE) {
            problem = getString(R.string.face_too_far);
        } else if (Math.abs(turn) > MAX_ANGLE || Math.abs(tilt) > MAX_ANGLE || Math.abs(up) > MAX_ANGLE) {
            problem = getString(R.string.face_not_straight);
        }

        overlay.setFaces(boxes, problem == null);
        textInfo.setText(String.format(Locale.US,
                "%s\n\nSize: %.0f%% of width\nTurn: %.0f°   Tilt: %.0f°   Up/down: %.0f°\nEyes open: left %s, right %s",
                problem == null ? getString(R.string.face_good) : problem,
                widthShare * 100, turn, tilt, up,
                probability(face.getLeftEyeOpenProbability()),
                probability(face.getRightEyeOpenProbability())));
    }

    // ---------- Liveness test ----------

    private void updateLiveness(Face face) {
        if (liveness == null) {
            return;
        }
        LivenessChecker.State state = liveness.update(face);
        if (state == LivenessChecker.State.WAITING) {
            return;
        }
        textResult.setText(state == LivenessChecker.State.PASSED ? R.string.liveness_passed
                : state == LivenessChecker.State.FAILED_TIMEOUT ? R.string.liveness_timeout
                : R.string.liveness_face_changed);
        liveness = null;
    }

    // ---------- Step 2: MobileFaceNet ----------

    private void loadModel() {
        try {
            long start = SystemClock.elapsedRealtime();
            embedder = new FaceEmbedder(this);
            long ms = SystemClock.elapsedRealtime() - start;
            runOnUiThread(() -> textResult.setText(getString(R.string.model_loaded, ms)));
        } catch (Exception e) {
            runOnUiThread(() -> textResult.setText(getString(R.string.model_missing, e.getMessage())));
        }
    }

    /** Takes a photo, finds one face, aligns it and creates its embedding. */
    private void captureFace(boolean save) {
        if (embedder == null || cameraController == null) {
            textResult.setText(R.string.model_not_ready);
            return;
        }
        setButtonsEnabled(false);
        textResult.setText(R.string.capturing);

        cameraController.takePicture(worker, new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(ImageProxy image) {
                Bitmap photo;
                try {
                    photo = rotate(image.toBitmap(), image.getImageInfo().getRotationDegrees());
                } finally {
                    image.close();
                }
                processPhoto(photo, save);
            }

            @Override
            public void onError(ImageCaptureException error) {
                showResult(getString(R.string.capture_failed, error.getMessage()));
            }
        });
    }

    /** Runs on the worker thread. */
    private void processPhoto(Bitmap photo, boolean save) {
        try {
            long detectStart = SystemClock.elapsedRealtime();
            List<Face> faces = Tasks.await(stillDetector.process(InputImage.fromBitmap(photo, 0)));
            long detectMs = SystemClock.elapsedRealtime() - detectStart;

            if (faces.size() != 1) {
                showResult(faces.isEmpty() ? getString(R.string.face_none)
                        : getString(R.string.face_many, faces.size()));
                return;
            }

            Bitmap aligned = FaceAligner.align(photo, faces.get(0));
            long embedStart = SystemClock.elapsedRealtime();
            float[] embedding = embedder.embed(aligned);
            long embedMs = SystemClock.elapsedRealtime() - embedStart;

            String timing = getString(R.string.timing, detectMs, embedMs)
                    + String.format(Locale.US, " · Photo %dx%d · %s", photo.getWidth(), photo.getHeight(),
                    FaceAligner.hasAllLandmarks(faces.get(0)) ? "5-point align" : "simple crop");
            if (save) {
                savedEmbedding = embedding;
                runOnUiThread(() -> {
                    imageA.setImageBitmap(aligned);
                    imageB.setImageDrawable(null);
                    buttonCompare.setEnabled(true);
                });
                showResult(getString(R.string.face_saved, embedding.length) + "\n" + timing);
            } else {
                float similarity = FaceEmbedder.cosineSimilarity(savedEmbedding, embedding);
                runOnUiThread(() -> imageB.setImageBitmap(aligned));
                showResult(String.format(Locale.US, "%s %.3f\n%s",
                        getString(R.string.similarity), similarity, timing));
            }
        } catch (Exception e) {
            showResult(getString(R.string.face_error, e.getMessage()));
        }
    }

    private void showResult(String message) {
        runOnUiThread(() -> {
            textResult.setText(message);
            setButtonsEnabled(true);
        });
    }

    private void setButtonsEnabled(boolean enabled) {
        buttonSave.setEnabled(enabled);
        buttonCompare.setEnabled(enabled && savedEmbedding != null);
    }

    private static Bitmap rotate(Bitmap bitmap, int degrees) {
        if (degrees == 0) {
            return bitmap;
        }
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
    }

    private static String probability(Float value) {
        return value == null ? "?" : String.format(Locale.US, "%.2f", value);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (faceDetector != null) {
            faceDetector.close();
        }
        if (stillDetector != null) {
            stillDetector.close();
        }
        worker.execute(() -> {
            if (embedder != null) {
                embedder.close();
            }
        });
        worker.shutdown();
    }
}
