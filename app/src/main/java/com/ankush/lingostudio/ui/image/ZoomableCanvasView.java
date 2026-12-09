package com.ankush.lingostudio.ui.image;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import com.ankush.lingostudio.engine.MultiScriptOcrEngine;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive 4-Mode Spatial Canvas:
 * 1. MODE_FULL: Full on-image translated overlay with 1x-6x pinch zoom & pan
 * 2. MODE_SPLIT: Interactive Before/After vertical wipe slider across graphs
 * 3. MODE_RUB: Finger-rub brush reveals translation only on brushed labels
 * 4. MODE_INSPECT: Tap any bounding box on the chart to inspect & copy
 */
public class ZoomableCanvasView extends View {

    public static final int MODE_FULL = 0;
    public static final int MODE_SPLIT = 1;
    public static final int MODE_RUB = 2;
    public static final int MODE_INSPECT = 3;

    public interface BoxTapListener {
        void onBoxTapped(MultiScriptOcrEngine.DetectedLine line);
    }

    private Bitmap originalBitmap;
    private Bitmap translatedBitmap;
    private Bitmap rubMaskBitmap;
    private Canvas rubMaskCanvas;
    private List<MultiScriptOcrEngine.DetectedLine> detectedLines = new ArrayList<>();
    private MultiScriptOcrEngine.DetectedLine selectedLine;
    private BoxTapListener boxTapListener;

    private int interactionMode = MODE_FULL;
    private float splitFraction = 0.55f;

    private final Matrix drawMatrix = new Matrix();
    private final Matrix inverseMatrix = new Matrix();
    private final float[] matrixVals = new float[9];
    private ScaleGestureDetector scaleDetector;

    private float saveScale = 1f;
    private final PointF lastTouch = new PointF();
    private final PointF downTouch = new PointF();
    private boolean isDraggingSplit = false;

    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint splitLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rubBrushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectedBoxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint maskComposePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path rubPath = new Path();

    public ZoomableCanvasView(Context context) {
        super(context);
        init(context);
    }

    public ZoomableCanvasView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                float factor = detector.getScaleFactor();
                float nextScale = Math.max(1f, Math.min(6f, saveScale * factor));
                float applied = nextScale / saveScale;
                saveScale = nextScale;
                drawMatrix.postScale(applied, applied, detector.getFocusX(), detector.getFocusY());
                invalidate();
                return true;
            }
        });

        splitLinePaint.setColor(Color.parseColor("#38BDF8"));
        splitLinePaint.setStrokeWidth(5f);

        rubBrushPaint.setColor(Color.WHITE);
        rubBrushPaint.setStyle(Paint.Style.STROKE);
        rubBrushPaint.setStrokeCap(Paint.Cap.ROUND);
        rubBrushPaint.setStrokeJoin(Paint.Join.ROUND);
        rubBrushPaint.setStrokeWidth(70f);

        selectedBoxPaint.setColor(Color.parseColor("#38BDF8"));
        selectedBoxPaint.setStyle(Paint.Style.STROKE);
        selectedBoxPaint.setStrokeWidth(5f);

        maskComposePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    public void setBoxTapListener(BoxTapListener listener) {
        this.boxTapListener = listener;
    }

    public void setBitmaps(Bitmap original, Bitmap translated, List<MultiScriptOcrEngine.DetectedLine> lines) {
        this.originalBitmap = original;
        this.translatedBitmap = translated;
        this.detectedLines = lines != null ? lines : new ArrayList<>();
        this.selectedLine = null;
        resetRubMask();
        fitToScreen();
        invalidate();
    }

    public void setInteractionMode(int mode) {
        this.interactionMode = mode;
        if (mode == MODE_RUB) {
            resetRubMask();
        }
        invalidate();
    }

    private void resetRubMask() {
        if (originalBitmap != null) {
            rubMaskBitmap = Bitmap.createBitmap(originalBitmap.getWidth(), originalBitmap.getHeight(), Bitmap.Config.ARGB_8888);
            rubMaskCanvas = new Canvas(rubMaskBitmap);
            rubMaskCanvas.drawColor(Color.TRANSPARENT);
        }
    }

    public void fitToScreen() {
        if (originalBitmap == null || getWidth() == 0 || getHeight() == 0) return;
        float vw = getWidth();
        float vh = getHeight();
        float bw = originalBitmap.getWidth();
        float bh = originalBitmap.getHeight();
        float scale = Math.min(vw / bw, vh / bh);
        drawMatrix.reset();
        drawMatrix.setScale(scale, scale);
        drawMatrix.postTranslate((vw - bw * scale) / 2f, (vh - bh * scale) / 2f);
        saveScale = 1f;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fitToScreen();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (originalBitmap == null) return;

        Bitmap activeTranslated = translatedBitmap != null ? translatedBitmap : originalBitmap;

        if (interactionMode == MODE_SPLIT && translatedBitmap != null) {
            float splitX = getWidth() * splitFraction;

            // Left of slider: Translated Graph
            canvas.save();
            canvas.clipRect(0, 0, splitX, getHeight());
            canvas.drawBitmap(activeTranslated, drawMatrix, bitmapPaint);
            canvas.restore();

            // Right of slider: Original Untouched Graph
            canvas.save();
            canvas.clipRect(splitX, 0, getWidth(), getHeight());
            canvas.drawBitmap(originalBitmap, drawMatrix, bitmapPaint);
            canvas.restore();

            // Divider Line + Center Handle Circle
            canvas.drawLine(splitX, 0, splitX, getHeight(), splitLinePaint);
            float cy = getHeight() / 2f;
            canvas.drawCircle(splitX, cy, 24f, splitLinePaint);
        } else if (interactionMode == MODE_RUB && translatedBitmap != null && rubMaskBitmap != null) {
            canvas.drawBitmap(originalBitmap, drawMatrix, bitmapPaint);

            int layer = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
            canvas.drawBitmap(activeTranslated, drawMatrix, bitmapPaint);
            canvas.drawBitmap(rubMaskBitmap, drawMatrix, maskComposePaint);
            canvas.restoreToCount(layer);
        } else {
            canvas.drawBitmap(activeTranslated, drawMatrix, bitmapPaint);
        }

        if (selectedLine != null) {
            canvas.save();
            canvas.concat(drawMatrix);
            canvas.drawRect(new RectF(selectedLine.box), selectedBoxPaint);
            canvas.restore();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (originalBitmap == null) return false;

        if (interactionMode == MODE_SPLIT) {
            if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
                splitFraction = Math.max(0.05f, Math.min(0.95f, event.getX() / Math.max(1f, getWidth())));
                invalidate();
                return true;
            }
        }

        if (interactionMode == MODE_RUB && event.getPointerCount() == 1 && rubMaskCanvas != null) {
            float[] pts = new float[]{event.getX(), event.getY()};
            drawMatrix.invert(inverseMatrix);
            inverseMatrix.mapPoints(pts);

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    rubPath.reset();
                    rubPath.moveTo(pts[0], pts[1]);
                    rubMaskCanvas.drawPoint(pts[0], pts[1], rubBrushPaint);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    rubPath.lineTo(pts[0], pts[1]);
                    rubMaskCanvas.drawPath(rubPath, rubBrushPaint);
                    invalidate();
                    return true;
            }
        }

        scaleDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastTouch.set(event.getX(), event.getY());
                downTouch.set(event.getX(), event.getY());
                break;

            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress() && saveScale > 1f) {
                    float dx = event.getX() - lastTouch.x;
                    float dy = event.getY() - lastTouch.y;
                    drawMatrix.postTranslate(dx, dy);
                    invalidate();
                }
                lastTouch.set(event.getX(), event.getY());
                break;

            case MotionEvent.ACTION_UP:
                float moveDist = (float) Math.hypot(event.getX() - downTouch.x, event.getY() - downTouch.y);
                if (moveDist < 16f && !detectedLines.isEmpty()) {
                    handleBoxTap(event.getX(), event.getY());
                }
                break;
        }
        return true;
    }

    private void handleBoxTap(float viewX, float viewY) {
        float[] pts = new float[]{viewX, viewY};
        drawMatrix.invert(inverseMatrix);
        inverseMatrix.mapPoints(pts);
        int bx = (int) pts[0];
        int by = (int) pts[1];

        for (MultiScriptOcrEngine.DetectedLine line : detectedLines) {
            if (line.box.contains(bx, by)) {
                selectedLine = line;
                invalidate();
                if (boxTapListener != null) boxTapListener.onBoxTapped(line);
                return;
            }
        }
    }
}
