package com.example.attendancesystem.face;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.Rect;

import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceLandmark;

/**
 * Cuts the face out of a photo and straightens it into a 112 x 112 image,
 * with the eyes, nose and mouth in standard positions. MobileFaceNet was
 * trained on faces aligned this way, so alignment improves accuracy.
 *
 * Important: camera photos are large (a face can be 1500+ pixels wide).
 * Shrinking that to 112 pixels in ONE step makes the image grainy ("aliasing")
 * and all faces start to look alike to the model. So we first cut out the
 * area around the face, then halve its size step by step, and only then
 * do the final small resize.
 */
public final class FaceAligner {

    public static final int SIZE = 112;

    // Standard positions (in a 112 x 112 image) used by MobileFaceNet / ArcFace:
    // eye on the image's left, eye on the image's right, nose, mouth left, mouth right
    private static final float[][] TEMPLATE = {
            {38.2946f, 51.6963f},
            {73.5318f, 51.5014f},
            {56.0252f, 71.7366f},
            {41.5493f, 92.3655f},
            {70.7299f, 92.2041f},
    };

    // The five ML Kit points we need. Their left/right NAMES depend on whether the
    // photo is mirrored, so we don't trust the names: points() orders each pair by
    // position in the image instead (smaller x = image's left side).
    private static final int[] LANDMARKS = {
            FaceLandmark.LEFT_EYE,
            FaceLandmark.RIGHT_EYE,
            FaceLandmark.NOSE_BASE,
            FaceLandmark.MOUTH_LEFT,
            FaceLandmark.MOUTH_RIGHT,
    };

    private FaceAligner() {
    }

    /** True if ML Kit found all five points needed for proper alignment. */
    public static boolean hasAllLandmarks(Face face) {
        for (int type : LANDMARKS) {
            if (face.getLandmark(type) == null) {
                return false;
            }
        }
        return true;
    }

    /** Returns a 112 x 112 aligned face. Falls back to a simple crop if landmarks are missing. */
    public static Bitmap align(Bitmap photo, Face face) {
        Rect box = face.getBoundingBox();

        boolean allFound = hasAllLandmarks(face);
        PointF[] points = allFound ? points(face) : null;

        // 1. Cut out the area around the face (the face plus one face-width on each side)
        int margin = Math.max(box.width(), box.height());
        int left = clamp(box.centerX() - margin, 0, photo.getWidth() - 1);
        int top = clamp(box.centerY() - margin, 0, photo.getHeight() - 1);
        int right = clamp(box.centerX() + margin, left + 1, photo.getWidth());
        int bottom = clamp(box.centerY() + margin, top + 1, photo.getHeight());
        Bitmap region = Bitmap.createBitmap(photo, left, top, right - left, bottom - top);
        Rect faceInRegion = new Rect(box.left - left, box.top - top, box.right - left, box.bottom - top);
        if (allFound) {
            for (PointF p : points) {
                p.offset(-left, -top);
            }
        }

        // 2. How much the final resize would shrink the image (1.0 = no shrinking)
        float shrink = allFound
                ? transformScale(points)
                : SIZE / (Math.max(faceInRegion.width(), faceInRegion.height()) * 1.1f);

        // 3. Halve the image until the final step shrinks it by at most 2x
        while (shrink < 0.5f && region.getWidth() >= 2 * SIZE && region.getHeight() >= 2 * SIZE) {
            region = Bitmap.createScaledBitmap(region, region.getWidth() / 2, region.getHeight() / 2, true);
            if (allFound) {
                for (PointF p : points) {
                    p.set(p.x / 2f, p.y / 2f);
                }
            }
            faceInRegion.set(faceInRegion.left / 2, faceInRegion.top / 2,
                    faceInRegion.right / 2, faceInRegion.bottom / 2);
            shrink *= 2f;
        }

        // 4. Final rotate + resize into the standard 112 x 112 position
        return allFound ? draw(region, toMatrix(similarity(points))) : simpleCrop(region, faceInRegion);
    }

    /**
     * Returns the points in TEMPLATE order: eye on the image's left, eye on the
     * image's right, nose, mouth corner on the left, mouth corner on the right.
     * Ordering by x position works for mirrored and normal photos alike.
     */
    private static PointF[] points(Face face) {
        PointF eye1 = copy(face, FaceLandmark.LEFT_EYE);
        PointF eye2 = copy(face, FaceLandmark.RIGHT_EYE);
        PointF mouth1 = copy(face, FaceLandmark.MOUTH_LEFT);
        PointF mouth2 = copy(face, FaceLandmark.MOUTH_RIGHT);
        return new PointF[]{
                eye1.x <= eye2.x ? eye1 : eye2,
                eye1.x <= eye2.x ? eye2 : eye1,
                copy(face, FaceLandmark.NOSE_BASE),
                mouth1.x <= mouth2.x ? mouth1 : mouth2,
                mouth1.x <= mouth2.x ? mouth2 : mouth1,
        };
    }

    private static PointF copy(Face face, int type) {
        PointF p = face.getLandmark(type).getPosition();
        return new PointF(p.x, p.y);
    }

    /**
     * Finds the rotation + scale + shift that moves the five face points
     * as close as possible to the standard positions (least squares).
     * Returns {a, b, tx, ty}: x' = a*x - b*y + tx, y' = b*x + a*y + ty
     */
    private static float[] similarity(PointF[] src) {
        int n = src.length;
        float sx = 0, sy = 0, dx = 0, dy = 0;
        for (int i = 0; i < n; i++) {
            sx += src[i].x;
            sy += src[i].y;
            dx += TEMPLATE[i][0];
            dy += TEMPLATE[i][1];
        }
        sx /= n;
        sy /= n;
        dx /= n;
        dy /= n;

        double num1 = 0, num2 = 0, den = 0;
        for (int i = 0; i < n; i++) {
            double xs = src[i].x - sx, ys = src[i].y - sy;
            double xd = TEMPLATE[i][0] - dx, yd = TEMPLATE[i][1] - dy;
            num1 += xs * xd + ys * yd;
            num2 += xs * yd - ys * xd;
            den += xs * xs + ys * ys;
        }
        float a = (float) (num1 / den);
        float b = (float) (num2 / den);
        float tx = dx - (a * sx - b * sy);
        float ty = dy - (b * sx + a * sy);
        return new float[]{a, b, tx, ty};
    }

    private static float transformScale(PointF[] points) {
        float[] t = similarity(points);
        return (float) Math.sqrt(t[0] * t[0] + t[1] * t[1]);
    }

    private static Matrix toMatrix(float[] t) {
        Matrix matrix = new Matrix();
        matrix.setValues(new float[]{t[0], -t[1], t[2], t[1], t[0], t[3], 0, 0, 1});
        return matrix;
    }

    /** Used only when ML Kit doesn't find all five points. */
    private static Bitmap simpleCrop(Bitmap image, Rect box) {
        float side = Math.max(box.width(), box.height()) * 1.1f;
        float left = box.centerX() - side / 2f;
        float top = box.centerY() - side / 2f;
        Matrix matrix = new Matrix();
        matrix.setTranslate(-left, -top);
        matrix.postScale(SIZE / side, SIZE / side);
        return draw(image, matrix);
    }

    private static Bitmap draw(Bitmap image, Matrix matrix) {
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        new Canvas(out).drawBitmap(image, matrix, new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
