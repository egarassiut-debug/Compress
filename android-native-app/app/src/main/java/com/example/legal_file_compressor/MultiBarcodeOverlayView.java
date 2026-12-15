package com.example.legal_file_compressor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.google.zxing.Result;

import java.util.ArrayList;
import java.util.List;

/**
 * عنصر عرض تفاعلي يعرض الصورة أو لقطة الكاميرا مع رسم إطارات مرقّمة (1، 2، 3...)
 * متطابقة الإحداثيات فوق كل باركود مكتشف، مع دعم اختيار الباركود بالضغط المباشر على إطاره.
 */
public class MultiBarcodeOverlayView extends View {

    public static class DetectedBarcodeItem {
        public final int number;
        public final Result result;
        public final String formatLabel;
        public final RectF imageRect;

        public DetectedBarcodeItem(int number, Result result, String formatLabel, RectF imageRect) {
            this.number = number;
            this.result = result;
            this.formatLabel = formatLabel;
            this.imageRect = imageRect;
        }
    }

    public interface OnBarcodeSelectedListener {
        void onBarcodeSelected(DetectedBarcodeItem item);
    }

    private Bitmap bitmap;
    private final List<DetectedBarcodeItem> items = new ArrayList<DetectedBarcodeItem>();
    private final List<RectF> viewRects = new ArrayList<RectF>();
    private OnBarcodeSelectedListener listener;

    private final RectF imageDestRect = new RectF();
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint boxFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boxOuterStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boxInnerStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float density = 1f;
    private float drawScale = 1f;
    private float drawOffsetX = 0f;
    private float drawOffsetY = 0f;

    public MultiBarcodeOverlayView(Context context) {
        super(context);
        init(context);
    }

    public MultiBarcodeOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public MultiBarcodeOverlayView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;

        boxFillPaint.setStyle(Paint.Style.FILL);
        boxFillPaint.setColor(Color.argb(46, 29, 95, 117));

        boxOuterStrokePaint.setStyle(Paint.Style.STROKE);
        boxOuterStrokePaint.setStrokeWidth(4.5f * density);
        boxOuterStrokePaint.setColor(Color.argb(230, 15, 37, 87));

        boxInnerStrokePaint.setStyle(Paint.Style.STROKE);
        boxInnerStrokePaint.setStrokeWidth(2.4f * density);
        boxInnerStrokePaint.setColor(Color.rgb(253, 224, 71));

        badgeBgPaint.setStyle(Paint.Style.FILL);
        badgeBgPaint.setColor(Color.rgb(29, 95, 117));

        badgeBorderPaint.setStyle(Paint.Style.STROKE);
        badgeBorderPaint.setStrokeWidth(1.8f * density);
        badgeBorderPaint.setColor(Color.rgb(253, 224, 71));

        badgeTextPaint.setColor(Color.WHITE);
        badgeTextPaint.setTextSize(13f * density);
        badgeTextPaint.setFakeBoldText(true);
        badgeTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setOnBarcodeSelectedListener(OnBarcodeSelectedListener listener) {
        this.listener = listener;
    }

    public void setData(Bitmap bmp, List<DetectedBarcodeItem> detectedItems) {
        this.bitmap = bmp;
        this.items.clear();
        if (detectedItems != null) {
            this.items.addAll(detectedItems);
        }
        recomputeGeometry();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        recomputeGeometry();
    }

    private void recomputeGeometry() {
        viewRects.clear();
        if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() <= 0 || bitmap.getHeight() <= 0) {
            imageDestRect.setEmpty();
            return;
        }
        int padL = getPaddingLeft();
        int padT = getPaddingTop();
        int availW = Math.max(1, getWidth() - padL - getPaddingRight());
        int availH = Math.max(1, getHeight() - padT - getPaddingBottom());

        int bmpW = bitmap.getWidth();
        int bmpH = bitmap.getHeight();
        drawScale = Math.min((float) availW / bmpW, (float) availH / bmpH);
        float drawW = bmpW * drawScale;
        float drawH = bmpH * drawScale;
        drawOffsetX = padL + (availW - drawW) / 2f;
        drawOffsetY = padT + (availH - drawH) / 2f;
        imageDestRect.set(drawOffsetX, drawOffsetY, drawOffsetX + drawW, drawOffsetY + drawH);

        for (DetectedBarcodeItem item : items) {
            RectF r = item.imageRect;
            RectF vr = new RectF(
                drawOffsetX + r.left * drawScale,
                drawOffsetY + r.top * drawScale,
                drawOffsetX + r.right * drawScale,
                drawOffsetY + r.bottom * drawScale
            );
            viewRects.add(vr);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null || bitmap.isRecycled()) {
            return;
        }
        if (imageDestRect.isEmpty() && getWidth() > 0 && getHeight() > 0) {
            recomputeGeometry();
        }
        canvas.drawBitmap(bitmap, null, imageDestRect, bitmapPaint);

        float cornerRadius = 8f * density;
        float badgeRadius = 14f * density;
        Paint.FontMetrics fm = badgeTextPaint.getFontMetrics();
        float textCenterOffset = -(fm.ascent + fm.descent) / 2f;

        for (int i = 0; i < items.size() && i < viewRects.size(); i++) {
            DetectedBarcodeItem item = items.get(i);
            RectF vr = viewRects.get(i);

            canvas.drawRoundRect(vr, cornerRadius, cornerRadius, boxFillPaint);
            canvas.drawRoundRect(vr, cornerRadius, cornerRadius, boxOuterStrokePaint);
            canvas.drawRoundRect(vr, cornerRadius, cornerRadius, boxInnerStrokePaint);

            float cx = Math.max(badgeRadius + 4f * density, Math.min(getWidth() - badgeRadius - 4f * density, vr.left + badgeRadius * 0.45f));
            float cy = Math.max(badgeRadius + 4f * density, Math.min(getHeight() - badgeRadius - 4f * density, vr.top - badgeRadius * 0.15f));

            canvas.drawCircle(cx, cy, badgeRadius, badgeBgPaint);
            canvas.drawCircle(cx, cy, badgeRadius, badgeBorderPaint);
            canvas.drawText(String.valueOf(item.number), cx, cy + textCenterOffset, badgeTextPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_UP) {
            float x = event.getX();
            float y = event.getY();
            float hitSlop = 16f * density;
            float badgeHitRadius = 22f * density;

            DetectedBarcodeItem bestMatch = null;
            float bestScore = Float.MAX_VALUE;

            for (int i = 0; i < items.size() && i < viewRects.size(); i++) {
                DetectedBarcodeItem item = items.get(i);
                RectF vr = viewRects.get(i);

                float badgeCx = Math.max(14f * density, Math.min(getWidth() - 14f * density, vr.left + 6f * density));
                float badgeCy = Math.max(14f * density, Math.min(getHeight() - 14f * density, vr.top - 2f * density));
                float distBadge = (float) Math.hypot(x - badgeCx, y - badgeCy);

                boolean insideBox =
                    x >= (vr.left - hitSlop) && x <= (vr.right + hitSlop) &&
                    y >= (vr.top - hitSlop) && y <= (vr.bottom + hitSlop);

                if (insideBox || distBadge <= badgeHitRadius) {
                    float centerDist = (float) Math.hypot(x - vr.centerX(), y - vr.centerY());
                    float areaTieBreak = Math.max(1f, vr.width() * vr.height()) * 0.0001f;
                    float score = (distBadge <= badgeHitRadius ? 0f : centerDist) + areaTieBreak;
                    if (score < bestScore) {
                        bestScore = score;
                        bestMatch = item;
                    }
                }
            }

            if (bestMatch != null && listener != null) {
                listener.onBarcodeSelected(bestMatch);
                return true;
            }
        }
        return super.onTouchEvent(event);
    }
}
