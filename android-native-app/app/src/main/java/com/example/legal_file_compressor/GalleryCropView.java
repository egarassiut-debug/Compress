package com.example.legal_file_compressor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/**
 * أداة تفاعلية لعرض صورة المعرض مع إمكانية التكبير والتصغير والتحريك،
 * وإطار قص مستطيل قابل للتحريك وتغيير الحجم بمقابض واضحة لتحديد باركود واحد بدقة.
 */
public class GalleryCropView extends View {

    private static final int MODE_NONE = 0;
    private static final int MODE_DRAG_CROP = 1;
    private static final int MODE_PAN_IMAGE = 2;
    private static final int MODE_HANDLE_TL = 3;
    private static final int MODE_HANDLE_TR = 4;
    private static final int MODE_HANDLE_BL = 5;
    private static final int MODE_HANDLE_BR = 6;
    private static final int MODE_HANDLE_LEFT = 7;
    private static final int MODE_HANDLE_TOP = 8;
    private static final int MODE_HANDLE_RIGHT = 9;
    private static final int MODE_HANDLE_BOTTOM = 10;

    private static final float MIN_ZOOM = 1.0f;
    private static final float MAX_ZOOM = 6.0f;

    private Bitmap bitmap;
    private float density = 1f;

    private final RectF imageRect = new RectF();
    private final RectF cropRect = new RectF();
    private boolean initializedForView = false;

    private float baseScale = 1f;
    private float userZoom = 1f;
    private float panX = 0f;
    private float panY = 0f;

    private int activeMode = MODE_NONE;
    private float lastTouchX = 0f;
    private float lastTouchY = 0f;

    private ScaleGestureDetector scaleDetector;

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint scrimPaint = new Paint();
    private final Paint borderShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GalleryCropView(Context context) {
        super(context);
        init(context);
    }

    public GalleryCropView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public GalleryCropView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;

        scrimPaint.setStyle(Paint.Style.FILL);
        scrimPaint.setColor(Color.argb(150, 5, 12, 30));

        borderShadowPaint.setStyle(Paint.Style.STROKE);
        borderShadowPaint.setStrokeWidth(4.5f * density);
        borderShadowPaint.setColor(Color.argb(180, 15, 37, 87));

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2.2f * density);
        borderPaint.setColor(Color.rgb(253, 224, 71));

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * density);
        gridPaint.setColor(Color.argb(90, 255, 255, 255));

        handleFillPaint.setStyle(Paint.Style.FILL);
        handleFillPaint.setColor(Color.rgb(253, 224, 71));

        handleStrokePaint.setStyle(Paint.Style.STROKE);
        handleStrokePaint.setStrokeWidth(2f * density);
        handleStrokePaint.setColor(Color.rgb(15, 37, 87));

        scaleDetector = new ScaleGestureDetector(context,
            new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    if (bitmap == null || bitmap.isRecycled()) return false;
                    float factor = detector.getScaleFactor();
                    if (Float.isNaN(factor) || Float.isInfinite(factor)) return false;
                    applyZoomAroundPoint(userZoom * factor, detector.getFocusX(), detector.getFocusY());
                    return true;
                }
            });
    }

    public void setImageBitmap(Bitmap previewBitmap) {
        this.bitmap = previewBitmap;
        this.userZoom = 1f;
        this.panX = 0f;
        this.panY = 0f;
        this.initializedForView = false;
        this.activeMode = MODE_NONE;
        requestLayout();
        invalidate();
    }

    public void clear() {
        this.bitmap = null;
        this.initializedForView = false;
        this.activeMode = MODE_NONE;
        invalidate();
    }

    public void zoomInStep() {
        applyZoomAroundPoint(userZoom * 1.35f, getWidth() * 0.5f, getHeight() * 0.5f);
    }

    public void zoomOutStep() {
        applyZoomAroundPoint(userZoom / 1.35f, getWidth() * 0.5f, getHeight() * 0.5f);
    }

    public void resetViewAndCrop() {
        userZoom = 1f;
        panX = 0f;
        panY = 0f;
        initializedForView = false;
        invalidate();
    }

    private void applyZoomAroundPoint(float newZoom, float focusX, float focusY) {
        if (bitmap == null || bitmap.isRecycled()) return;
        float clampedZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));
        if (Math.abs(clampedZoom - userZoom) < 0.001f) return;

        updateImageRect();
        float oldDrawW = imageRect.width();
        float oldDrawH = imageRect.height();
        if (oldDrawW <= 0f || oldDrawH <= 0f) return;

        float relX = (focusX - imageRect.left) / oldDrawW;
        float relY = (focusY - imageRect.top) / oldDrawH;

        userZoom = clampedZoom;
        float newScale = baseScale * userZoom;
        float newDrawW = bitmap.getWidth() * newScale;
        float newDrawH = bitmap.getHeight() * newScale;

        float newLeft = focusX - relX * newDrawW;
        float newTop = focusY - relY * newDrawH;

        float viewW = getWidth();
        float viewH = getHeight();
        float defaultLeft = (viewW - newDrawW) * 0.5f;
        float defaultTop = (viewH - newDrawH) * 0.5f;

        panX = newLeft - defaultLeft;
        panY = newTop - defaultTop;
        clampPan();
        updateImageRect();
        invalidate();
    }

    private void clampPan() {
        if (bitmap == null || bitmap.isRecycled()) return;
        float viewW = getWidth();
        float viewH = getHeight();
        if (viewW <= 0f || viewH <= 0f) return;

        float totalScale = baseScale * userZoom;
        float drawW = bitmap.getWidth() * totalScale;
        float drawH = bitmap.getHeight() * totalScale;

        float maxPanX = Math.max(viewW * 0.35f, (drawW - viewW) * 0.5f + viewW * 0.25f);
        float maxPanY = Math.max(viewH * 0.35f, (drawH - viewH) * 0.5f + viewH * 0.25f);

        panX = Math.max(-maxPanX, Math.min(maxPanX, panX));
        panY = Math.max(-maxPanY, Math.min(maxPanY, panY));
    }

    private void ensureInitialized() {
        int viewW = getWidth();
        int viewH = getHeight();
        if (bitmap == null || bitmap.isRecycled() || viewW <= 0 || viewH <= 0) {
            return;
        }
        int bmpW = bitmap.getWidth();
        int bmpH = bitmap.getHeight();
        if (bmpW <= 0 || bmpH <= 0) {
            return;
        }

        float pad = 12f * density;
        float availW = Math.max(1f, viewW - 2f * pad);
        float availH = Math.max(1f, viewH - 2f * pad);
        baseScale = Math.min(availW / bmpW, availH / bmpH);

        updateImageRect();

        if (!initializedForView) {
            float frameW = Math.max(72f * density, Math.min(imageRect.width() * 0.78f, availW * 0.85f));
            float frameH = Math.max(64f * density, Math.min(imageRect.height() * 0.45f, availH * 0.55f));
            float cx = imageRect.centerX();
            float cy = imageRect.centerY();
            cropRect.set(cx - frameW * 0.5f, cy - frameH * 0.5f, cx + frameW * 0.5f, cy + frameH * 0.5f);
            clampCropRectToView();
            initializedForView = true;
        }
    }

    private void updateImageRect() {
        if (bitmap == null || bitmap.isRecycled()) return;
        float viewW = getWidth();
        float viewH = getHeight();
        float totalScale = baseScale * userZoom;
        float drawW = bitmap.getWidth() * totalScale;
        float drawH = bitmap.getHeight() * totalScale;
        float left = (viewW - drawW) * 0.5f + panX;
        float top = (viewH - drawH) * 0.5f + panY;
        imageRect.set(left, top, left + drawW, top + drawH);
    }

    private void clampCropRectToView() {
        float viewW = getWidth();
        float viewH = getHeight();
        if (viewW <= 0f || viewH <= 0f) return;

        float pad = 10f * density;
        float minSize = 52f * density;

        if (cropRect.width() < minSize) {
            float cx = cropRect.centerX();
            cropRect.left = cx - minSize * 0.5f;
            cropRect.right = cx + minSize * 0.5f;
        }
        if (cropRect.height() < minSize) {
            float cy = cropRect.centerY();
            cropRect.top = cy - minSize * 0.5f;
            cropRect.bottom = cy + minSize * 0.5f;
        }

        if (cropRect.left < pad) {
            float dx = pad - cropRect.left;
            cropRect.offset(dx, 0f);
        }
        if (cropRect.right > viewW - pad) {
            float dx = (viewW - pad) - cropRect.right;
            cropRect.offset(dx, 0f);
        }
        if (cropRect.top < pad) {
            float dy = pad - cropRect.top;
            cropRect.offset(0f, dy);
        }
        if (cropRect.bottom > viewH - pad) {
            float dy = (viewH - pad) - cropRect.bottom;
            cropRect.offset(0f, dy);
        }

        cropRect.left = Math.max(pad, cropRect.left);
        cropRect.top = Math.max(pad, cropRect.top);
        cropRect.right = Math.min(viewW - pad, cropRect.right);
        cropRect.bottom = Math.min(viewH - pad, cropRect.bottom);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            return;
        }
        if (initializedForView && bitmap != null && !bitmap.isRecycled()
                && oldw > 0 && oldh > 0
                && imageRect.width() > 0f && imageRect.height() > 0f) {
            float oldImgW = imageRect.width();
            float oldImgH = imageRect.height();
            float relL = (cropRect.left - imageRect.left) / oldImgW;
            float relT = (cropRect.top - imageRect.top) / oldImgH;
            float relR = (cropRect.right - imageRect.left) / oldImgW;
            float relB = (cropRect.bottom - imageRect.top) / oldImgH;

            ensureInitialized();
            clampPan();
            updateImageRect();

            cropRect.set(
                imageRect.left + relL * imageRect.width(),
                imageRect.top + relT * imageRect.height(),
                imageRect.left + relR * imageRect.width(),
                imageRect.top + relB * imageRect.height()
            );
            clampCropRectToView();
        } else {
            ensureInitialized();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null || bitmap.isRecycled()) {
            return;
        }
        ensureInitialized();
        updateImageRect();

        canvas.drawBitmap(bitmap, null, imageRect, bitmapPaint);

        float viewW = getWidth();
        float viewH = getHeight();

        // Darken outside the crop rectangle
        canvas.drawRect(0f, 0f, viewW, cropRect.top, scrimPaint);
        canvas.drawRect(0f, cropRect.bottom, viewW, viewH, scrimPaint);
        canvas.drawRect(0f, cropRect.top, cropRect.left, cropRect.bottom, scrimPaint);
        canvas.drawRect(cropRect.right, cropRect.top, viewW, cropRect.bottom, scrimPaint);

        // Rule-of-thirds guides inside crop rectangle
        float thirdW = cropRect.width() / 3f;
        float thirdH = cropRect.height() / 3f;
        canvas.drawLine(cropRect.left + thirdW, cropRect.top, cropRect.left + thirdW, cropRect.bottom, gridPaint);
        canvas.drawLine(cropRect.left + 2f * thirdW, cropRect.top, cropRect.left + 2f * thirdW, cropRect.bottom, gridPaint);
        canvas.drawLine(cropRect.left, cropRect.top + thirdH, cropRect.right, cropRect.top + thirdH, gridPaint);
        canvas.drawLine(cropRect.left, cropRect.top + 2f * thirdH, cropRect.right, cropRect.top + 2f * thirdH, gridPaint);

        // Crop frame border
        canvas.drawRect(cropRect, borderShadowPaint);
        canvas.drawRect(cropRect, borderPaint);

        // Corner circular handles
        float cornerR = 8.5f * density;
        drawHandleCircle(canvas, cropRect.left, cropRect.top, cornerR);
        drawHandleCircle(canvas, cropRect.right, cropRect.top, cornerR);
        drawHandleCircle(canvas, cropRect.left, cropRect.bottom, cornerR);
        drawHandleCircle(canvas, cropRect.right, cropRect.bottom, cornerR);

        // Edge midpoint handles
        float edgeHalfLen = 11f * density;
        float edgeHalfThick = 3f * density;
        drawEdgeBar(canvas, cropRect.centerX(), cropRect.top, edgeHalfLen, edgeHalfThick);
        drawEdgeBar(canvas, cropRect.centerX(), cropRect.bottom, edgeHalfLen, edgeHalfThick);
        drawEdgeBar(canvas, cropRect.left, cropRect.centerY(), edgeHalfThick, edgeHalfLen);
        drawEdgeBar(canvas, cropRect.right, cropRect.centerY(), edgeHalfThick, edgeHalfLen);
    }

    private void drawHandleCircle(Canvas canvas, float cx, float cy, float radius) {
        canvas.drawCircle(cx, cy, radius, handleFillPaint);
        canvas.drawCircle(cx, cy, radius, handleStrokePaint);
    }

    private void drawEdgeBar(Canvas canvas, float cx, float cy, float halfW, float halfH) {
        float r = 3f * density;
        canvas.drawRoundRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH, r, r, handleFillPaint);
        canvas.drawRoundRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH, r, r, handleStrokePaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (bitmap == null || bitmap.isRecycled()) {
            return super.onTouchEvent(event);
        }
        ensureInitialized();
        scaleDetector.onTouchEvent(event);

        int action = event.getActionMasked();
        if (event.getPointerCount() > 1 || scaleDetector.isInProgress()) {
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                activeMode = MODE_PAN_IMAGE;
                lastTouchX = computeFocusX(event);
                lastTouchY = computeFocusY(event);
            } else if (action == MotionEvent.ACTION_POINTER_UP) {
                activeMode = MODE_NONE;
            } else if (action == MotionEvent.ACTION_MOVE && !scaleDetector.isInProgress()) {
                float fx = computeFocusX(event);
                float fy = computeFocusY(event);
                panX += fx - lastTouchX;
                panY += fy - lastTouchY;
                clampPan();
                lastTouchX = fx;
                lastTouchY = fy;
                invalidate();
            }
            return true;
        }

        float x = event.getX();
        float y = event.getY();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                activeMode = detectHitMode(x, y);
                lastTouchX = x;
                lastTouchY = y;
                return true;

            case MotionEvent.ACTION_MOVE:
                float dx = x - lastTouchX;
                float dy = y - lastTouchY;
                applyDrag(dx, dy);
                lastTouchX = x;
                lastTouchY = y;
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activeMode = MODE_NONE;
                return true;
        }
        return true;
    }

    private float computeFocusX(MotionEvent ev) {
        float sum = 0f;
        int n = ev.getPointerCount();
        for (int i = 0; i < n; i++) sum += ev.getX(i);
        return n > 0 ? sum / n : ev.getX();
    }

    private float computeFocusY(MotionEvent ev) {
        float sum = 0f;
        int n = ev.getPointerCount();
        for (int i = 0; i < n; i++) sum += ev.getY(i);
        return n > 0 ? sum / n : ev.getY();
    }

    private int detectHitMode(float x, float y) {
        float cornerHit = 26f * density;
        if (dist(x, y, cropRect.left, cropRect.top) <= cornerHit) return MODE_HANDLE_TL;
        if (dist(x, y, cropRect.right, cropRect.top) <= cornerHit) return MODE_HANDLE_TR;
        if (dist(x, y, cropRect.left, cropRect.bottom) <= cornerHit) return MODE_HANDLE_BL;
        if (dist(x, y, cropRect.right, cropRect.bottom) <= cornerHit) return MODE_HANDLE_BR;

        float edgeHit = 22f * density;
        if (Math.abs(x - cropRect.left) <= edgeHit && y >= cropRect.top - edgeHit && y <= cropRect.bottom + edgeHit) {
            return MODE_HANDLE_LEFT;
        }
        if (Math.abs(x - cropRect.right) <= edgeHit && y >= cropRect.top - edgeHit && y <= cropRect.bottom + edgeHit) {
            return MODE_HANDLE_RIGHT;
        }
        if (Math.abs(y - cropRect.top) <= edgeHit && x >= cropRect.left - edgeHit && x <= cropRect.right + edgeHit) {
            return MODE_HANDLE_TOP;
        }
        if (Math.abs(y - cropRect.bottom) <= edgeHit && x >= cropRect.left - edgeHit && x <= cropRect.right + edgeHit) {
            return MODE_HANDLE_BOTTOM;
        }

        if (cropRect.contains(x, y)) {
            return MODE_DRAG_CROP;
        }
        return MODE_PAN_IMAGE;
    }

    private void applyDrag(float dx, float dy) {
        float pad = 10f * density;
        float minSize = 52f * density;
        float viewW = getWidth();
        float viewH = getHeight();

        switch (activeMode) {
            case MODE_PAN_IMAGE:
                panX += dx;
                panY += dy;
                clampPan();
                break;

            case MODE_DRAG_CROP:
                cropRect.offset(dx, dy);
                clampCropRectToView();
                break;

            case MODE_HANDLE_TL:
                cropRect.left = Math.max(pad, Math.min(cropRect.right - minSize, cropRect.left + dx));
                cropRect.top = Math.max(pad, Math.min(cropRect.bottom - minSize, cropRect.top + dy));
                break;

            case MODE_HANDLE_TR:
                cropRect.right = Math.min(viewW - pad, Math.max(cropRect.left + minSize, cropRect.right + dx));
                cropRect.top = Math.max(pad, Math.min(cropRect.bottom - minSize, cropRect.top + dy));
                break;

            case MODE_HANDLE_BL:
                cropRect.left = Math.max(pad, Math.min(cropRect.right - minSize, cropRect.left + dx));
                cropRect.bottom = Math.min(viewH - pad, Math.max(cropRect.top + minSize, cropRect.bottom + dy));
                break;

            case MODE_HANDLE_BR:
                cropRect.right = Math.min(viewW - pad, Math.max(cropRect.left + minSize, cropRect.right + dx));
                cropRect.bottom = Math.min(viewH - pad, Math.max(cropRect.top + minSize, cropRect.bottom + dy));
                break;

            case MODE_HANDLE_LEFT:
                cropRect.left = Math.max(pad, Math.min(cropRect.right - minSize, cropRect.left + dx));
                break;

            case MODE_HANDLE_RIGHT:
                cropRect.right = Math.min(viewW - pad, Math.max(cropRect.left + minSize, cropRect.right + dx));
                break;

            case MODE_HANDLE_TOP:
                cropRect.top = Math.max(pad, Math.min(cropRect.bottom - minSize, cropRect.top + dy));
                break;

            case MODE_HANDLE_BOTTOM:
                cropRect.bottom = Math.min(viewH - pad, Math.max(cropRect.top + minSize, cropRect.bottom + dy));
                break;
        }
    }

    private float dist(float x1, float y1, float x2, float y2) {
        return (float) Math.hypot(x1 - x2, y1 - y2);
    }

    /**
     * يحسب الإحداثيات النسبية الدقيقة [0..1] لإطار القص بالنسبة للصورة الكاملة المعتدلة الاتجاه.
     * يعيد null إذا كان إطار القص خارج حدود الصورة بالكامل.
     */
    public RectF getNormalizedCropRect() {
        if (bitmap == null || bitmap.isRecycled()) {
            return null;
        }
        ensureInitialized();
        updateImageRect();
        float drawW = imageRect.width();
        float drawH = imageRect.height();
        if (drawW <= 0f || drawH <= 0f) {
            return null;
        }

        float left = Math.max(imageRect.left, cropRect.left);
        float top = Math.max(imageRect.top, cropRect.top);
        float right = Math.min(imageRect.right, cropRect.right);
        float bottom = Math.min(imageRect.bottom, cropRect.bottom);

        if (right <= left + 4f || bottom <= top + 4f) {
            return null;
        }

        float nL = clamp01((left - imageRect.left) / drawW);
        float nT = clamp01((top - imageRect.top) / drawH);
        float nR = clamp01((right - imageRect.left) / drawW);
        float nB = clamp01((bottom - imageRect.top) / drawH);

        if (nR <= nL || nB <= nT) {
            return null;
        }
        return new RectF(nL, nT, nR, nB);
    }

    private float clamp01(float val) {
        return Math.max(0f, Math.min(1f, val));
    }
}
