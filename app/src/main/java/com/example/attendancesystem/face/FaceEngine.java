package com.example.attendancesystem.face;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.io.IOException;
import java.util.List;

/**
 * The full face pipeline for one photo, used by enrollment and the kiosk:
 * find exactly one face -> check it -> align it to 112 x 112 -> MobileFaceNet embedding.
 * process() is slow (a few hundred ms), so always call it on a background thread.
 */
public class FaceEngine implements AutoCloseable {

    /** What went wrong, if anything. */
    public enum Problem { NONE, NO_FACE, MANY_FACES, NO_LANDMARKS, EYES_CLOSED }

    public static class Result {
        public final Problem problem;
        public final Face face;          // null unless exactly one face
        public final Bitmap aligned;     // 112 x 112, null on a problem
        public final float[] embedding;  // 128 numbers, null on a problem

        Result(Problem problem, Face face, Bitmap aligned, float[] embedding) {
            this.problem = problem;
            this.face = face;
            this.aligned = aligned;
            this.embedding = embedding;
        }

        public boolean ok() {
            return problem == Problem.NONE;
        }
    }

    private static final float EYES_OPEN = 0.4f;

    private final FaceDetector stillDetector;
    private final FaceEmbedder embedder;

    public FaceEngine(Context context) throws IOException {
        embedder = new FaceEmbedder(context);
        stillDetector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)        // eyes, nose, mouth
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) // eyes open
                .build());
    }

    /** Blocking: call on a background thread. */
    public Result process(Bitmap photo) throws Exception {
        List<Face> faces = Tasks.await(stillDetector.process(InputImage.fromBitmap(photo, 0)));
        if (faces.isEmpty()) {
            return new Result(Problem.NO_FACE, null, null, null);
        }
        if (faces.size() > 1) {
            return new Result(Problem.MANY_FACES, null, null, null);
        }
        Face face = faces.get(0);
        if (!FaceAligner.hasAllLandmarks(face)) {
            return new Result(Problem.NO_LANDMARKS, face, null, null);
        }
        Float left = face.getLeftEyeOpenProbability();
        Float right = face.getRightEyeOpenProbability();
        if (left != null && right != null && left < EYES_OPEN && right < EYES_OPEN) {
            return new Result(Problem.EYES_CLOSED, face, null, null);
        }
        Bitmap aligned = FaceAligner.align(photo, face);
        return new Result(Problem.NONE, face, aligned, embedder.embed(aligned));
    }

    public static Bitmap rotate(Bitmap bitmap, int degrees) {
        if (degrees == 0) {
            return bitmap;
        }
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
    }

    @Override
    public void close() {
        stillDetector.close();
        embedder.close();
    }
}
