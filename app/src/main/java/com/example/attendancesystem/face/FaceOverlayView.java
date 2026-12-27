package com.example.attendancesystem.face;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * A transparent layer on top of the camera preview that draws a box
 * around each detected face. Green = one good face, orange = problem.
 */
public class FaceOverlayView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Rect> boxes = new ArrayList<>();

    public FaceOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(6f * getResources().getDisplayMetrics().density / 2f);
    }

    /** Boxes must already be in this view's coordinates. */
    public void setFaces(List<Rect> faceBoxes, boolean good) {
        boxes.clear();
        boxes.addAll(faceBoxes);
        paint.setColor(good ? Color.GREEN : Color.rgb(255, 152, 0));
        invalidate(); // redraw
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        for (Rect box : boxes) {
            canvas.drawRect(box, paint);
        }
    }
}
