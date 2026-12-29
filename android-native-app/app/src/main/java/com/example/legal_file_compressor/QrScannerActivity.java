package com.example.legal_file_compressor;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.Camera;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.HapticFeedbackConstants;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;

import java.io.InputStream;
import java.net.URI;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * الخدمة الرابعة: قارئ الباركود وQR Code (يدعم الكاميرا المباشرة وصور الاستوديو أوفلاين 100%).
 * - جميع عمليات التحليل وفك التشفير تتم محلياً عبر com.google.zxing:core:3.5.3 بدون أي إنترنت.
 * - يدعم رمز QR المربع وأشهر أنواع الباركود الخطي (Code 128, Code 39, EAN-13, EAN-8, UPC-A, ITF, Codabar).
 */
@SuppressWarnings("deprecation")
public class QrScannerActivity extends Activity implements SurfaceHolder.Callback {

    public static final String EXTRA_START_MODE = "start_mode";
    public static final String MODE_CAMERA = "camera";
    public static final String MODE_GALLERY = "gallery";

    private static final int REQ_CAMERA_PERMISSION = 401;
    private static final int REQ_PICK_GALLERY_IMAGE = 402;
    private static final long DECODE_INTERVAL_MS = 140L;
    private static final int MAX_GALLERY_DECODE_DIM = 1600;
    private static final int MAX_CROP_DECODE_DIM = 2200;

    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private View guideOverlay;
    private View permissionPanel;
    private View galleryPanel;
    private View galleryLoading;
    private View cropOverlay;
    private View resultOverlay;
    private GalleryCropView galleryCropView;
    private TextView tvGalleryStatusTitle;
    private TextView tvGalleryStatusDesc;
    private TextView tvCropErrorMsg;
    private TextView tvQrKind;
    private TextView tvQrResultText;
    private TextView tvQrHint;
    private Button btnBack;
    private Button btnFlash;
    private Button btnGrantPerm;
    private Button btnPickGallery;
    private Button btnSwitchCamera;
    private Button btnCropZoomIn;
    private Button btnCropZoomOut;
    private Button btnCropReset;
    private Button btnCropRead;
    private Button btnCropCancel;
    private Button btnOpenUrl;
    private Button btnCopy;
    private Button btnRescan;
    private Button btnRecropSame;

    private Camera camera;
    private int cameraId = -1;
    private boolean surfaceReady = false;
    private boolean flashEnabled = false;
    private boolean galleryMode = false;
    private boolean launchedExternalUrl = false;
    private boolean launchedFromCrop = false;
    private volatile boolean resultShown = false;
    private long lastDecodeTimeMs = 0L;
    private String lastDecodedText = "";
    private String detectedUrl = null;
    private Uri cropSourceUri = null;
    private Bitmap cropPreviewBitmap = null;

    private final AtomicBoolean isDecoding = new AtomicBoolean(false);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService decodeExecutor;
    private MultiFormatReader multiFormatReader;
    private Map<DecodeHintType, Object> decodeHints;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_qr_scanner);

        String startMode = getIntent() != null ? getIntent().getStringExtra(EXTRA_START_MODE) : null;
        galleryMode = MODE_GALLERY.equals(startMode);

        surfaceView = (SurfaceView) findViewById(R.id.qr_surface_view);
        guideOverlay = findViewById(R.id.qr_guide_overlay);
        permissionPanel = findViewById(R.id.qr_permission_panel);
        galleryPanel = findViewById(R.id.qr_gallery_panel);
        galleryLoading = findViewById(R.id.qr_gallery_loading);
        cropOverlay = findViewById(R.id.qr_crop_overlay);
        resultOverlay = findViewById(R.id.qr_result_overlay);
        galleryCropView = (GalleryCropView) findViewById(R.id.qr_crop_view);
        tvGalleryStatusTitle = (TextView) findViewById(R.id.tv_gallery_status_title);
        tvGalleryStatusDesc = (TextView) findViewById(R.id.tv_gallery_status_desc);
        tvCropErrorMsg = (TextView) findViewById(R.id.tv_crop_error_msg);
        tvQrKind = (TextView) findViewById(R.id.tv_qr_kind);
        tvQrResultText = (TextView) findViewById(R.id.tv_qr_result_text);
        tvQrHint = (TextView) findViewById(R.id.tv_qr_hint);
        btnBack = (Button) findViewById(R.id.btn_qr_back);
        btnFlash = (Button) findViewById(R.id.btn_qr_flash);
        btnGrantPerm = (Button) findViewById(R.id.btn_qr_grant_perm);
        btnPickGallery = (Button) findViewById(R.id.btn_qr_pick_gallery);
        btnSwitchCamera = (Button) findViewById(R.id.btn_qr_switch_camera);
        btnCropZoomIn = (Button) findViewById(R.id.btn_crop_zoom_in);
        btnCropZoomOut = (Button) findViewById(R.id.btn_crop_zoom_out);
        btnCropReset = (Button) findViewById(R.id.btn_crop_reset);
        btnCropRead = (Button) findViewById(R.id.btn_crop_read);
        btnCropCancel = (Button) findViewById(R.id.btn_crop_cancel);
        btnOpenUrl = (Button) findViewById(R.id.btn_qr_open_url);
        btnCopy = (Button) findViewById(R.id.btn_qr_copy);
        btnRescan = (Button) findViewById(R.id.btn_qr_rescan);
        btnRecropSame = (Button) findViewById(R.id.btn_qr_recrop_same);

        multiFormatReader = new MultiFormatReader();
        decodeHints = new EnumMap<DecodeHintType, Object>(DecodeHintType.class);
        decodeHints.put(DecodeHintType.CHARACTER_SET, "UTF-8");
        decodeHints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        decodeHints.put(DecodeHintType.POSSIBLE_FORMATS, Arrays.asList(
            BarcodeFormat.QR_CODE,
            BarcodeFormat.EAN_13,
            BarcodeFormat.EAN_8,
            BarcodeFormat.UPC_A,
            BarcodeFormat.UPC_E,
            BarcodeFormat.CODE_128,
            BarcodeFormat.CODE_39,
            BarcodeFormat.CODE_93,
            BarcodeFormat.ITF,
            BarcodeFormat.CODABAR
        ));
        multiFormatReader.setHints(decodeHints);
        decodeExecutor = Executors.newSingleThreadExecutor();

        surfaceHolder = surfaceView.getHolder();
        surfaceHolder.addCallback(this);

        surfaceView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!galleryMode && !resultShown) {
                    triggerAutoFocus();
                }
            }
        });

        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnFlash.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleFlash();
            }
        });

        btnGrantPerm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestCameraPermission();
            }
        });

        if (btnPickGallery != null) {
            btnPickGallery.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openGalleryImagePicker();
                }
            });
        }

        if (btnCropZoomIn != null) {
            btnCropZoomIn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (galleryCropView != null) {
                        galleryCropView.zoomInStep();
                    }
                }
            });
        }

        if (btnCropZoomOut != null) {
            btnCropZoomOut.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (galleryCropView != null) {
                        galleryCropView.zoomOutStep();
                    }
                }
            });
        }

        if (btnCropReset != null) {
            btnCropReset.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (galleryCropView != null) {
                        galleryCropView.resetViewAndCrop();
                    }
                }
            });
        }

        if (btnCropRead != null) {
            btnCropRead.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    decodeSelectedCropRegion();
                }
            });
        }

        if (btnCropCancel != null) {
            btnCropCancel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchedFromCrop = false;
                    clearCropState();
                    showGalleryPromptPanel(false);
                }
            });
        }

        if (btnRecropSame != null) {
            btnRecropSame.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    returnToCropScreen(false);
                }
            });
        }

        if (btnSwitchCamera != null) {
            btnSwitchCamera.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchToCameraMode();
                }
            });
        }

        btnOpenUrl.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDetectedUrl();
            }
        });

        btnCopy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyResultToClipboard();
            }
        });

        btnRescan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resumeScanning();
            }
        });

        if (galleryMode) {
            showPermissionPanel(false);
            if (guideOverlay != null) {
                guideOverlay.setVisibility(View.GONE);
            }
            if (btnFlash != null) {
                btnFlash.setVisibility(View.GONE);
            }
            btnRescan.setText("اختيار صورة أخرى");
            showGalleryPromptPanel(false);
            openGalleryImagePicker();
        } else {
            btnRescan.setText("مسح جديد");
            if (!hasCameraPermission()) {
                showPermissionPanel(true);
                requestCameraPermission();
            } else {
                showPermissionPanel(false);
            }
        }
    }

    private void showGalleryPromptPanel(boolean notFoundError) {
        if (cropOverlay != null) {
            cropOverlay.setVisibility(View.GONE);
        }
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.VISIBLE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.GONE);
        }
        if (notFoundError) {
            if (tvGalleryStatusTitle != null) {
                tvGalleryStatusTitle.setText("لم يتم العثور على باركود في الصورة");
            }
            if (tvGalleryStatusDesc != null) {
                tvGalleryStatusDesc.setText(
                    "تعذر قراءة رمز QR أو باركود خطي من الصورة المختارة. تأكد من وضوح الرمز وإضاءته ثم اختر صورة أخرى أو استخدم الكاميرا.");
            }
            if (btnPickGallery != null) {
                btnPickGallery.setText("اختيار صورة أخرى");
            }
        } else {
            if (tvGalleryStatusTitle != null) {
                tvGalleryStatusTitle.setText("قراءة الباركود وQR Code من الاستوديو");
            }
            if (tvGalleryStatusDesc != null) {
                tvGalleryStatusDesc.setText(
                    "اختر صورة تحتوي على رمز QR أو باركود خطي، ثم حدد الجزء المطلوب قراءته بدقة بدون إنترنت.");
            }
            if (btnPickGallery != null) {
                btnPickGallery.setText("اختيار صورة من الاستوديو");
            }
        }
    }

    private void openGalleryImagePicker() {
        try {
            Intent openDoc = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            openDoc.addCategory(Intent.CATEGORY_OPENABLE);
            openDoc.setType("image/*");
            openDoc.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(openDoc, REQ_PICK_GALLERY_IMAGE);
        } catch (ActivityNotFoundException e) {
            try {
                Intent getContent = new Intent(Intent.ACTION_GET_CONTENT);
                getContent.setType("image/*");
                getContent.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(
                    Intent.createChooser(getContent, "اختر صورة تحتوي على باركود أو QR Code"),
                    REQ_PICK_GALLERY_IMAGE);
            } catch (Exception ex) {
                Toast.makeText(this, "تعذر فتح منتقي الصور على هذا الجهاز", Toast.LENGTH_SHORT).show();
                showGalleryPromptPanel(false);
            }
        }
    }

    private void switchToCameraMode() {
        galleryMode = false;
        launchedExternalUrl = false;
        launchedFromCrop = false;
        resultShown = false;
        clearCropState();
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.GONE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.GONE);
        }
        if (resultOverlay != null) {
            resultOverlay.setVisibility(View.GONE);
        }
        if (guideOverlay != null) {
            guideOverlay.setVisibility(View.VISIBLE);
        }
        if (tvQrHint != null) {
            tvQrHint.setVisibility(View.VISIBLE);
        }
        btnRescan.setText("مسح جديد");
        if (!hasCameraPermission()) {
            showPermissionPanel(true);
            requestCameraPermission();
        } else {
            showPermissionPanel(false);
            if (surfaceReady) {
                openCameraAndStartPreview();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_GALLERY_IMAGE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                openCropScreenForImageUri(data.getData());
            } else if (galleryMode && !resultShown) {
                if (cropOverlay != null && cropOverlay.getVisibility() == View.VISIBLE
                        && cropPreviewBitmap != null && !cropPreviewBitmap.isRecycled()) {
                    // الإبقاء على شاشة القص الحالية إذا ألغى المستخدم اختيار صورة بديلة
                    return;
                }
                showGalleryPromptPanel(false);
            }
        }
    }

    private void openCropScreenForImageUri(final Uri imageUri) {
        if (imageUri == null || decodeExecutor == null || decodeExecutor.isShutdown()) {
            return;
        }
        launchedFromCrop = false;
        resultShown = false;
        clearCropState();
        if (resultOverlay != null) {
            resultOverlay.setVisibility(View.GONE);
        }
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.GONE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.VISIBLE);
        }

        decodeExecutor.execute(new Runnable() {
            @Override
            public void run() {
                Bitmap preview = null;
                try {
                    preview = loadOrientedBitmapFromUri(imageUri);
                } catch (Exception ignored) {
                    preview = null;
                }
                final Bitmap loadedPreview = preview;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            if (loadedPreview != null && !loadedPreview.isRecycled()) {
                                loadedPreview.recycle();
                            }
                            return;
                        }
                        if (galleryLoading != null) {
                            galleryLoading.setVisibility(View.GONE);
                        }
                        if (loadedPreview == null) {
                            showGalleryPromptPanel(true);
                            Toast.makeText(
                                QrScannerActivity.this,
                                "تعذر فتح الصورة المختارة، جرّب صورة أخرى",
                                Toast.LENGTH_SHORT
                            ).show();
                            return;
                        }
                        cropSourceUri = imageUri;
                        cropPreviewBitmap = loadedPreview;
                        if (tvCropErrorMsg != null) {
                            tvCropErrorMsg.setVisibility(View.GONE);
                        }
                        if (galleryCropView != null) {
                            galleryCropView.setImageBitmap(loadedPreview);
                        }
                        if (cropOverlay != null) {
                            cropOverlay.setVisibility(View.VISIBLE);
                        }
                    }
                });
            }
        });
    }

    private void decodeSelectedCropRegion() {
        if (cropSourceUri == null || galleryCropView == null
                || decodeExecutor == null || decodeExecutor.isShutdown()) {
            return;
        }
        final RectF normCrop = galleryCropView.getNormalizedCropRect();
        if (normCrop == null) {
            Toast.makeText(this, "يرجى وضع إطار القص فوق جزء من الصورة أولاً", Toast.LENGTH_SHORT).show();
            return;
        }
        final Uri targetUri = cropSourceUri;
        if (tvCropErrorMsg != null) {
            tvCropErrorMsg.setVisibility(View.GONE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.VISIBLE);
        }

        decodeExecutor.execute(new Runnable() {
            @Override
            public void run() {
                Result decoded = null;
                boolean ioError = false;
                try {
                    Bitmap cropped = extractExactCroppedBitmap(targetUri, normCrop);
                    if (cropped != null) {
                        try {
                            decoded = decodeCroppedBitmapWithZxing(cropped);
                        } finally {
                            if (!cropped.isRecycled()) {
                                cropped.recycle();
                            }
                        }
                    } else {
                        ioError = true;
                    }
                } catch (Exception e) {
                    ioError = true;
                }

                final Result finalResult = decoded;
                final boolean hadError = ioError;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (galleryLoading != null) {
                            galleryLoading.setVisibility(View.GONE);
                        }
                        if (finalResult != null && finalResult.getText() != null
                                && !finalResult.getText().trim().isEmpty()) {
                            handleDecodedPayload(finalResult.getBarcodeFormat(), finalResult.getText(), true);
                        } else {
                            if (tvCropErrorMsg != null) {
                                tvCropErrorMsg.setText(
                                    hadError
                                        ? "تعذر قص الجزء المحدد من الصورة. أعد التحديد وحاول مرة أخرى."
                                        : "لم يتم العثور على باركود في الجزء المحدد. حرّك الإطار أو كبّر الصورة وأعد المحاولة.");
                                tvCropErrorMsg.setVisibility(View.VISIBLE);
                            }
                            Toast.makeText(
                                QrScannerActivity.this,
                                hadError
                                    ? "تعذر استخراج الجزء المحدد من الصورة، أعد المحاولة"
                                    : "لم يتم العثور على باركود في الجزء المحدد، حرّك الإطار وحاول مرة أخرى",
                                Toast.LENGTH_LONG
                            ).show();
                        }
                    }
                });
            }
        });
    }

    private Result decodeCroppedBitmapWithZxing(Bitmap cropped) {
        if (cropped == null || cropped.isRecycled()) return null;

        // 1. المحاولة المباشرة بالدقة الكاملة للجزء المقصوص
        Result direct = decodeSingleFromBitmap(cropped, true);
        if (direct != null) {
            return direct;
        }

        // 2. التدوير 90 درجة لدعم الباركودات العمودية
        Bitmap rot90 = rotateBitmap(cropped, 90f);
        if (rot90 != null) {
            try {
                Result rotRes = decodeSingleFromBitmap(rot90, true);
                if (rotRes != null) {
                    return rotRes;
                }
            } finally {
                if (rot90 != cropped && !rot90.isRecycled()) {
                    rot90.recycle();
                }
            }
        }

        // 3. إضافة هامش أبيض (Quiet Zone) عند قص المستخدم لحافة الباركود تماماً
        Bitmap padded = createWithWhiteQuietZone(cropped);
        if (padded != null) {
            try {
                Result padRes = decodeSingleFromBitmap(padded, true);
                if (padRes != null) {
                    return padRes;
                }
                Bitmap padRot90 = rotateBitmap(padded, 90f);
                if (padRot90 != null) {
                    try {
                        Result padRotRes = decodeSingleFromBitmap(padRot90, true);
                        if (padRotRes != null) {
                            return padRotRes;
                        }
                    } finally {
                        if (padRot90 != padded && !padRot90.isRecycled()) {
                            padRot90.recycle();
                        }
                    }
                }
            } finally {
                if (!padded.isRecycled()) {
                    padded.recycle();
                }
            }
        }

        // 4. تصغير لطيف فقط إذا كان الجزء المقصوص كبيراً جداً (> 1100 بكسل) لتحسين ثبات بعض الرموز عالية الكثافة
        int maxDim = Math.max(cropped.getWidth(), cropped.getHeight());
        if (maxDim > 1100) {
            float scale = 900f / maxDim;
            int sw = Math.max(120, Math.round(cropped.getWidth() * scale));
            int sh = Math.max(120, Math.round(cropped.getHeight() * scale));
            Bitmap scaled = Bitmap.createScaledBitmap(cropped, sw, sh, true);
            if (scaled != null) {
                try {
                    Result scaledRes = decodeSingleFromBitmap(scaled, true);
                    if (scaledRes != null) {
                        return scaledRes;
                    }
                } finally {
                    if (scaled != cropped && !scaled.isRecycled()) {
                        scaled.recycle();
                    }
                }
            }
        }
        return null;
    }

    private Bitmap createWithWhiteQuietZone(Bitmap src) {
        if (src == null || src.isRecycled()) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return null;
        int pad = Math.max(24, Math.min(96, Math.max(w, h) / 10));
        if (w + 2 * pad > MAX_CROP_DECODE_DIM || h + 2 * pad > MAX_CROP_DECODE_DIM) {
            return null;
        }
        try {
            Bitmap out = Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(src, pad, pad, null);
            return out;
        } catch (OutOfMemoryError ignored) {
            return null;
        }
    }

    /**
     * يستخرج الجزء المحدد بدقة من الصورة الأصلية دون تقليل غير مبرر للدقة:
     * - يحول الإحداثيات النسبية [0..1] للصورة المعتدلة إلى إحداثيات الملف الأصلي قبل التدوير (عكس EXIF).
     * - يستخدم BitmapRegionDecoder لاستخراج المنطقة مباشرة بالدقة الكاملة.
     * - يوفّر مساراً بديلاً آمناً في حال عدم دعم التنسيق من BitmapRegionDecoder.
     */
    private Bitmap extractExactCroppedBitmap(Uri uri, RectF normCrop) throws Exception {
        BitmapFactory.Options boundsOpts = new BitmapFactory.Options();
        boundsOpts.inJustDecodeBounds = true;
        InputStream boundsStream = null;
        try {
            boundsStream = getContentResolver().openInputStream(uri);
            if (boundsStream == null) return null;
            BitmapFactory.decodeStream(boundsStream, null, boundsOpts);
        } finally {
            if (boundsStream != null) {
                try { boundsStream.close(); } catch (Exception ignored) {}
            }
        }

        int rawW = boundsOpts.outWidth;
        int rawH = boundsOpts.outHeight;
        if (rawW <= 0 || rawH <= 0) {
            return null;
        }

        int exifOrientation = readExifOrientation(uri);
        boolean swapsDimensions = (
            exifOrientation == ExifInterface.ORIENTATION_ROTATE_90
                || exifOrientation == ExifInterface.ORIENTATION_ROTATE_270
                || exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE
                || exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE
        );
        int uprightW = swapsDimensions ? rawH : rawW;
        int uprightH = swapsDimensions ? rawW : rawH;

        int uLeft = Math.max(0, Math.min(uprightW - 1, Math.round(normCrop.left * uprightW)));
        int uTop = Math.max(0, Math.min(uprightH - 1, Math.round(normCrop.top * uprightH)));
        int uRight = Math.max(uLeft + 1, Math.min(uprightW, Math.round(normCrop.right * uprightW)));
        int uBottom = Math.max(uTop + 1, Math.min(uprightH, Math.round(normCrop.bottom * uprightH)));

        Rect rawCropRect = mapUprightRectToRaw(
            uLeft, uTop, uRight, uBottom, rawW, rawH, exifOrientation);

        // محاولة الاستخراج المباشر بأعلى دقة عبر BitmapRegionDecoder
        Bitmap regionBmp = decodeRegionSafely(uri, rawCropRect);
        if (regionBmp != null) {
            return applyExifOrientation(regionBmp, exifOrientation);
        }

        // مسار بديل آمن إذا لم يدعم BitmapRegionDecoder هذا التنسيق
        Bitmap fullOriented = loadOrientedBitmapFromUri(uri);
        if (fullOriented == null) {
            return null;
        }
        try {
            int fw = fullOriented.getWidth();
            int fh = fullOriented.getHeight();
            int fl = Math.max(0, Math.min(fw - 1, Math.round(normCrop.left * fw)));
            int ft = Math.max(0, Math.min(fh - 1, Math.round(normCrop.top * fh)));
            int fr = Math.max(fl + 1, Math.min(fw, Math.round(normCrop.right * fw)));
            int fb = Math.max(ft + 1, Math.min(fh, Math.round(normCrop.bottom * fh)));
            Bitmap sliced = Bitmap.createBitmap(fullOriented, fl, ft, fr - fl, fb - ft);
            if (sliced != fullOriented && !fullOriented.isRecycled()) {
                fullOriented.recycle();
            }
            return sliced;
        } catch (OutOfMemoryError ignored) {
            return fullOriented;
        }
    }

    private Rect mapUprightRectToRaw(
            int uLeft, int uTop, int uRight, int uBottom,
            int rawW, int rawH, int exifOrientation) {
        int rLeft;
        int rTop;
        int rRight;
        int rBottom;
        switch (exifOrientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                rLeft = uTop;
                rTop = rawH - uRight;
                rRight = uBottom;
                rBottom = rawH - uLeft;
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                rLeft = rawW - uRight;
                rTop = rawH - uBottom;
                rRight = rawW - uLeft;
                rBottom = rawH - uTop;
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                rLeft = rawW - uBottom;
                rTop = uLeft;
                rRight = rawW - uTop;
                rBottom = uRight;
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                rLeft = rawW - uRight;
                rTop = uTop;
                rRight = rawW - uLeft;
                rBottom = uBottom;
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                rLeft = uLeft;
                rTop = rawH - uBottom;
                rRight = uRight;
                rBottom = rawH - uTop;
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                rLeft = uTop;
                rTop = uLeft;
                rRight = uBottom;
                rBottom = uRight;
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                rLeft = rawW - uBottom;
                rTop = rawH - uRight;
                rRight = rawW - uTop;
                rBottom = rawH - uLeft;
                break;
            default:
                rLeft = uLeft;
                rTop = uTop;
                rRight = uRight;
                rBottom = uBottom;
                break;
        }
        rLeft = Math.max(0, Math.min(rawW - 1, rLeft));
        rTop = Math.max(0, Math.min(rawH - 1, rTop));
        rRight = Math.max(rLeft + 1, Math.min(rawW, rRight));
        rBottom = Math.max(rTop + 1, Math.min(rawH, rBottom));
        return new Rect(rLeft, rTop, rRight, rBottom);
    }

    private Bitmap decodeRegionSafely(Uri uri, Rect rawCropRect) {
        InputStream stream = null;
        BitmapRegionDecoder decoder = null;
        try {
            stream = getContentResolver().openInputStream(uri);
            if (stream == null) return null;
            decoder = BitmapRegionDecoder.newInstance(stream, false);
            if (decoder == null) return null;

            int inSample = 1;
            int maxRegionDim = Math.max(rawCropRect.width(), rawCropRect.height());
            while (maxRegionDim / inSample > MAX_CROP_DECODE_DIM) {
                inSample *= 2;
            }

            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = inSample;
                    opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    Bitmap bmp = decoder.decodeRegion(rawCropRect, opts);
                    if (bmp != null) {
                        return bmp;
                    }
                } catch (OutOfMemoryError oom) {
                    inSample *= 2;
                }
            }
            return null;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (decoder != null) {
                try { decoder.recycle(); } catch (Exception ignored) {}
            }
            if (stream != null) {
                try { stream.close(); } catch (Exception ignored) {}
            }
        }
    }

    private void returnToCropScreen(boolean showRetryHint) {
        resultShown = false;
        lastDecodedText = "";
        detectedUrl = null;
        if (resultOverlay != null) {
            resultOverlay.setVisibility(View.GONE);
        }
        if (cropPreviewBitmap != null && !cropPreviewBitmap.isRecycled() && cropOverlay != null) {
            if (tvCropErrorMsg != null) {
                tvCropErrorMsg.setVisibility(showRetryHint ? View.VISIBLE : View.GONE);
            }
            cropOverlay.setVisibility(View.VISIBLE);
        } else {
            launchedFromCrop = false;
            showGalleryPromptPanel(false);
        }
    }

    private void clearCropState() {
        cropSourceUri = null;
        if (tvCropErrorMsg != null) {
            tvCropErrorMsg.setVisibility(View.GONE);
        }
        if (cropOverlay != null) {
            cropOverlay.setVisibility(View.GONE);
        }
        if (galleryCropView != null) {
            galleryCropView.clear();
        }
        if (cropPreviewBitmap != null) {
            if (!cropPreviewBitmap.isRecycled()) {
                cropPreviewBitmap.recycle();
            }
            cropPreviewBitmap = null;
        }
    }

    private Result decodeCodeFromImageUri(Uri uri) throws Exception {
        Bitmap oriented = loadOrientedBitmapFromUri(uri);
        if (oriented == null) {
            throw new Exception("Unable to decode image");
        }
        try {
            Result direct = decodeSingleFromBitmap(oriented, true);
            if (direct != null) {
                return direct;
            }
            Bitmap rot90 = rotateBitmap(oriented, 90f);
            if (rot90 != null) {
                try {
                    Result rotRes = decodeSingleFromBitmap(rot90, true);
                    if (rotRes != null) {
                        return rotRes;
                    }
                } finally {
                    if (rot90 != oriented && !rot90.isRecycled()) {
                        rot90.recycle();
                    }
                }
            }
            int maxDim = Math.max(oriented.getWidth(), oriented.getHeight());
            if (maxDim > 900) {
                float scale = 800f / maxDim;
                int sw = Math.max(120, Math.round(oriented.getWidth() * scale));
                int sh = Math.max(120, Math.round(oriented.getHeight() * scale));
                Bitmap scaled = Bitmap.createScaledBitmap(oriented, sw, sh, true);
                if (scaled != null) {
                    try {
                        Result scaledRes = decodeSingleFromBitmap(scaled, true);
                        if (scaledRes != null) {
                            return scaledRes;
                        }
                    } finally {
                        if (scaled != oriented && !scaled.isRecycled()) {
                            scaled.recycle();
                        }
                    }
                }
            }
            return null;
        } finally {
            if (!oriented.isRecycled()) {
                oriented.recycle();
            }
        }
    }

    private Result decodeSingleFromBitmap(Bitmap bmp, boolean allowInvertAndGlobal) {
        if (bmp == null || bmp.isRecycled()) return null;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) return null;

        int[] pixels = new int[w * h];
        bmp.getPixels(pixels, 0, w, 0, 0, w, h);
        RGBLuminanceSource src = new RGBLuminanceSource(w, h, pixels);

        Result res = tryDecodeSource(src);
        if (res != null) return res;

        if (allowInvertAndGlobal) {
            res = tryDecodeGlobal(src);
            if (res != null) return res;

            LuminanceSource inv = src.invert();
            res = tryDecodeSource(inv);
            if (res != null) return res;
        }
        return null;
    }

    private Bitmap loadOrientedBitmapFromUri(Uri uri) throws Exception {
        BitmapFactory.Options boundsOpts = new BitmapFactory.Options();
        boundsOpts.inJustDecodeBounds = true;
        InputStream boundsStream = null;
        try {
            boundsStream = getContentResolver().openInputStream(uri);
            if (boundsStream == null) return null;
            BitmapFactory.decodeStream(boundsStream, null, boundsOpts);
        } finally {
            if (boundsStream != null) {
                try { boundsStream.close(); } catch (Exception ignored) {}
            }
        }

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            return null;
        }

        int inSample = 1;
        int maxDim = Math.max(boundsOpts.outWidth, boundsOpts.outHeight);
        while (maxDim / inSample > MAX_GALLERY_DECODE_DIM) {
            inSample *= 2;
        }

        int exifOrientation = readExifOrientation(uri);

        Bitmap decoded = null;
        for (int attempt = 0; attempt < 3 && decoded == null; attempt++) {
            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = inSample;
            decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            InputStream imgStream = null;
            try {
                imgStream = getContentResolver().openInputStream(uri);
                if (imgStream == null) return null;
                decoded = BitmapFactory.decodeStream(imgStream, null, decodeOpts);
            } catch (OutOfMemoryError oom) {
                decoded = null;
                inSample *= 2;
            } finally {
                if (imgStream != null) {
                    try { imgStream.close(); } catch (Exception ignored) {}
                }
            }
        }

        if (decoded == null) {
            return null;
        }
        return applyExifOrientation(decoded, exifOrientation);
    }

    private int readExifOrientation(Uri uri) {
        if (Build.VERSION.SDK_INT >= 24) {
            InputStream exifStream = null;
            try {
                exifStream = getContentResolver().openInputStream(uri);
                if (exifStream != null) {
                    ExifInterface exif = new ExifInterface(exifStream);
                    int orient = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL);
                    if (orient != ExifInterface.ORIENTATION_UNDEFINED) {
                        return orient;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (exifStream != null) {
                    try { exifStream.close(); } catch (Exception ignored) {}
                }
            }
        }

        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(
                uri,
                new String[]{ MediaStore.Images.ImageColumns.ORIENTATION },
                null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int deg = cursor.getInt(0);
                if (deg == 90) return ExifInterface.ORIENTATION_ROTATE_90;
                if (deg == 180) return ExifInterface.ORIENTATION_ROTATE_180;
                if (deg == 270) return ExifInterface.ORIENTATION_ROTATE_270;
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        return ExifInterface.ORIENTATION_NORMAL;
    }

    private Bitmap applyExifOrientation(Bitmap src, int orientation) {
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.postRotate(90f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.postRotate(180f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.postRotate(270f);
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.preScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.preScale(1f, -1f);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.postRotate(90f);
                matrix.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270f);
                matrix.postScale(-1f, 1f);
                break;
            default:
                return src;
        }
        try {
            Bitmap transformed = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), matrix, true);
            if (transformed != src) {
                src.recycle();
            }
            return transformed;
        } catch (OutOfMemoryError ignored) {
            return src;
        }
    }

    private Bitmap rotateBitmap(Bitmap src, float degrees) {
        try {
            Matrix m = new Matrix();
            m.postRotate(degrees);
            return Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
        } catch (OutOfMemoryError ignored) {
            return null;
        }
    }

    private boolean hasCameraPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true;
        }
        return checkSelfPermission("android.permission.CAMERA") == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCameraPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            requestPermissions(new String[]{ "android.permission.CAMERA" }, REQ_CAMERA_PERMISSION);
        }
    }

    private void showPermissionPanel(boolean show) {
        if (permissionPanel != null) {
            permissionPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CAMERA_PERMISSION) {
            if (grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showPermissionPanel(false);
                if (!galleryMode && surfaceReady && !resultShown) {
                    openCameraAndStartPreview();
                }
            } else {
                if (!galleryMode) {
                    showPermissionPanel(true);
                    Toast.makeText(this, "إذن الكاميرا مطلوب لقراءة الباركود وQR Code", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (launchedExternalUrl) {
            launchedExternalUrl = false;
            resultShown = false;
            lastDecodedText = "";
            detectedUrl = null;
            lastDecodeTimeMs = System.currentTimeMillis() + 650L;
            if (resultOverlay != null) {
                resultOverlay.setVisibility(View.GONE);
            }
            if (launchedFromCrop
                    && cropPreviewBitmap != null && !cropPreviewBitmap.isRecycled()
                    && cropOverlay != null) {
                returnToCropScreen(false);
            } else if (galleryMode) {
                launchedFromCrop = false;
                showGalleryPromptPanel(false);
            } else {
                if (guideOverlay != null) {
                    guideOverlay.setVisibility(View.VISIBLE);
                }
                if (tvQrHint != null) {
                    tvQrHint.setVisibility(View.VISIBLE);
                }
            }
        }
        if (!galleryMode && hasCameraPermission() && surfaceReady && !resultShown) {
            openCameraAndStartPreview();
        }
    }

    @Override
    protected void onPause() {
        releaseCamera();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (resultOverlay != null && resultOverlay.getVisibility() == View.VISIBLE
                && launchedFromCrop
                && cropPreviewBitmap != null && !cropPreviewBitmap.isRecycled()) {
            returnToCropScreen(false);
            return;
        }
        if (cropOverlay != null && cropOverlay.getVisibility() == View.VISIBLE) {
            launchedFromCrop = false;
            clearCropState();
            showGalleryPromptPanel(false);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        releaseCamera();
        clearCropState();
        if (decodeExecutor != null) {
            decodeExecutor.shutdownNow();
            decodeExecutor = null;
        }
        super.onDestroy();
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        if (!galleryMode && hasCameraPermission() && !resultShown) {
            openCameraAndStartPreview();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (!galleryMode && camera != null && holder.getSurface() != null && !resultShown) {
            try {
                camera.stopPreview();
            } catch (Exception ignored) {}
            startPreviewSafe(holder);
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        releaseCamera();
    }

    private int findBackCameraId() {
        int count = Camera.getNumberOfCameras();
        Camera.CameraInfo info = new Camera.CameraInfo();
        for (int i = 0; i < count; i++) {
            Camera.getCameraInfo(i, info);
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                return i;
            }
        }
        return count > 0 ? 0 : -1;
    }

    private void openCameraAndStartPreview() {
        if (galleryMode || resultShown) return;
        if (camera != null) {
            startPreviewSafe(surfaceHolder);
            return;
        }
        cameraId = findBackCameraId();
        if (cameraId < 0) {
            Toast.makeText(this, "لم يتم العثور على كاميرا في هذا الجهاز", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            camera = Camera.open(cameraId);
            configureCameraParameters();
            setCameraDisplayOrientation();
            startPreviewSafe(surfaceHolder);
        } catch (Exception e) {
            releaseCamera();
            Toast.makeText(this, "تعذر تشغيل الكاميرا: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void configureCameraParameters() {
        if (camera == null) return;
        try {
            Camera.Parameters params = camera.getParameters();
            List<Camera.Size> sizes = params.getSupportedPreviewSizes();
            if (sizes != null && !sizes.isEmpty()) {
                Camera.Size best = pickBestPreviewSize(sizes, 1280, 720);
                if (best != null) {
                    params.setPreviewSize(best.width, best.height);
                }
            }
            List<String> focusModes = params.getSupportedFocusModes();
            if (focusModes != null) {
                if (focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                    params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
                } else if (focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO)) {
                    params.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
                }
            }
            List<String> flashModes = params.getSupportedFlashModes();
            if (flashModes == null || !flashModes.contains(Camera.Parameters.FLASH_MODE_TORCH)) {
                btnFlash.setVisibility(View.GONE);
            } else {
                btnFlash.setVisibility(View.VISIBLE);
                params.setFlashMode(flashEnabled
                    ? Camera.Parameters.FLASH_MODE_TORCH
                    : Camera.Parameters.FLASH_MODE_OFF);
            }
            camera.setParameters(params);
        } catch (Exception ignored) {}
    }

    private Camera.Size pickBestPreviewSize(List<Camera.Size> sizes, int targetW, int targetH) {
        Camera.Size best = sizes.get(0);
        int bestDiff = Integer.MAX_VALUE;
        for (Camera.Size s : sizes) {
            int diff = Math.abs(s.width - targetW) + Math.abs(s.height - targetH);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = s;
            }
        }
        return best;
    }

    private void setCameraDisplayOrientation() {
        if (camera == null || cameraId < 0) return;
        try {
            Camera.CameraInfo info = new Camera.CameraInfo();
            Camera.getCameraInfo(cameraId, info);
            int rotation = getWindowManager().getDefaultDisplay().getRotation();
            int degrees = 0;
            if (rotation == Surface.ROTATION_90) degrees = 90;
            else if (rotation == Surface.ROTATION_180) degrees = 180;
            else if (rotation == Surface.ROTATION_270) degrees = 270;

            int result;
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
                result = (info.orientation + degrees) % 360;
                result = (360 - result) % 360;
            } else {
                result = (info.orientation - degrees + 360) % 360;
            }
            camera.setDisplayOrientation(result);
        } catch (Exception ignored) {}
    }

    private void startPreviewSafe(SurfaceHolder holder) {
        if (camera == null || holder == null || galleryMode || resultShown) return;
        try {
            camera.setPreviewDisplay(holder);
            camera.startPreview();
            camera.setPreviewCallback(previewCallback);
        } catch (Exception ignored) {}
    }

    private void stopPreviewOnly() {
        if (camera != null) {
            try { camera.setPreviewCallback(null); } catch (Exception ignored) {}
            try { camera.stopPreview(); } catch (Exception ignored) {}
        }
    }

    private void releaseCamera() {
        flashEnabled = false;
        if (btnFlash != null) {
            btnFlash.setText("فلاش: إيقاف");
        }
        if (camera != null) {
            try { camera.setPreviewCallback(null); } catch (Exception ignored) {}
            try { camera.stopPreview(); } catch (Exception ignored) {}
            try { camera.release(); } catch (Exception ignored) {}
            camera = null;
        }
    }

    private void triggerAutoFocus() {
        if (camera == null || resultShown || galleryMode) return;
        try {
            camera.autoFocus(null);
        } catch (Exception ignored) {}
    }

    private void toggleFlash() {
        if (camera == null || galleryMode) return;
        try {
            Camera.Parameters params = camera.getParameters();
            List<String> flashModes = params.getSupportedFlashModes();
            if (flashModes == null || !flashModes.contains(Camera.Parameters.FLASH_MODE_TORCH)) {
                Toast.makeText(this, "الفلاش غير متاح على هذا الجهاز", Toast.LENGTH_SHORT).show();
                return;
            }
            flashEnabled = !flashEnabled;
            params.setFlashMode(flashEnabled
                ? Camera.Parameters.FLASH_MODE_TORCH
                : Camera.Parameters.FLASH_MODE_OFF);
            camera.setParameters(params);
            btnFlash.setText(flashEnabled ? "فلاش: تشغيل" : "فلاش: إيقاف");
        } catch (Exception ignored) {}
    }

    private final Camera.PreviewCallback previewCallback = new Camera.PreviewCallback() {
        @Override
        public void onPreviewFrame(final byte[] data, Camera cam) {
            if (galleryMode || resultShown || data == null || cam == null
                    || decodeExecutor == null || decodeExecutor.isShutdown()) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastDecodeTimeMs < DECODE_INTERVAL_MS) {
                return;
            }
            if (!isDecoding.compareAndSet(false, true)) {
                return;
            }
            lastDecodeTimeMs = now;

            final int w;
            final int h;
            try {
                Camera.Size size = cam.getParameters().getPreviewSize();
                w = size.width;
                h = size.height;
            } catch (Exception e) {
                isDecoding.set(false);
                return;
            }

            decodeExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        Result res = decodeFrameNv21(data, w, h);
                        if (res != null && res.getText() != null
                                && !res.getText().trim().isEmpty()
                                && !resultShown && !galleryMode) {
                            final Result found = res;
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    onCodeDecoded(found);
                                }
                            });
                        }
                    } finally {
                        isDecoding.set(false);
                    }
                }
            });
        }
    };

    private Result decodeFrameNv21(byte[] nv21, int srcW, int srcH) {
        if (nv21 == null || srcW <= 0 || srcH <= 0 || nv21.length < srcW * srcH) {
            return null;
        }
        int cropW = Math.max(180, Math.round(srcW * 0.85f));
        int cropH = Math.max(160, Math.round(srcH * 0.78f));
        int left = Math.max(0, (srcW - cropW) / 2);
        int top = Math.max(0, (srcH - cropH) / 2);

        PlanarYUVLuminanceSource centerSrc = new PlanarYUVLuminanceSource(
            nv21, srcW, srcH, left, top, cropW, cropH, false);
        Result res = tryDecodeSource(centerSrc);
        if (res != null) return res;

        byte[] rotY = rotateCropY90(nv21, srcW, left, top, cropW, cropH);
        if (rotY != null) {
            PlanarYUVLuminanceSource rotSrc = new PlanarYUVLuminanceSource(
                rotY, cropH, cropW, 0, 0, cropH, cropW, false);
            res = tryDecodeSource(rotSrc);
            if (res != null) return res;
        }
        return null;
    }

    private Result tryDecodeSource(LuminanceSource source) {
        if (source == null || multiFormatReader == null) return null;
        try {
            BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(source));
            return multiFormatReader.decodeWithState(bitmap);
        } catch (Exception ignored) {
            return null;
        } finally {
            multiFormatReader.reset();
            multiFormatReader.setHints(decodeHints);
        }
    }

    private Result tryDecodeGlobal(LuminanceSource source) {
        if (source == null || multiFormatReader == null) return null;
        try {
            BinaryBitmap bitmap = new BinaryBitmap(new GlobalHistogramBinarizer(source));
            return multiFormatReader.decodeWithState(bitmap);
        } catch (Exception ignored) {
            return null;
        } finally {
            multiFormatReader.reset();
            multiFormatReader.setHints(decodeHints);
        }
    }

    private byte[] rotateCropY90(byte[] nv21, int srcW, int left, int top, int cropW, int cropH) {
        try {
            byte[] rotated = new byte[cropW * cropH];
            for (int y = 0; y < cropH; y++) {
                int srcRow = (top + y) * srcW + left;
                int dstCol = cropH - 1 - y;
                for (int x = 0; x < cropW; x++) {
                    rotated[x * cropH + dstCol] = nv21[srcRow + x];
                }
            }
            return rotated;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void onCodeDecoded(Result result) {
        if (resultShown || result == null || result.getText() == null) return;
        handleDecodedPayload(result.getBarcodeFormat(), result.getText(), false);
    }

    private void handleDecodedPayload(BarcodeFormat format, String rawText, boolean fromCrop) {
        if (resultShown || rawText == null || rawText.trim().isEmpty()) return;

        resultShown = true;
        launchedFromCrop = fromCrop;
        lastDecodedText = rawText;

        stopPreviewOnly();

        try {
            surfaceView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Exception ignored) {}

        UrlEvaluation urlEval = evaluateUrlContent(rawText);
        if (urlEval.status == UrlEvaluation.STATUS_VALID && urlEval.normalizedUrl != null) {
            detectedUrl = urlEval.normalizedUrl;
            openUrlDirectly(format, rawText, urlEval.normalizedUrl);
            return;
        }

        detectedUrl = null;
        boolean malformedUrl = (urlEval.status == UrlEvaluation.STATUS_INVALID);
        showDecodedResultCard(format, rawText, null, malformedUrl);
        if (malformedUrl) {
            Toast.makeText(
                this,
                "الرابط المستخرج غير صالح للفتح المباشر، يمكنك مراجعته أو نسخه",
                Toast.LENGTH_LONG
            ).show();
        }
    }

    private void openUrlDirectly(BarcodeFormat format, String rawText, String validUrl) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(validUrl));
            launchedExternalUrl = true;
            startActivity(intent);
        } catch (Exception e) {
            launchedExternalUrl = false;
            Toast.makeText(
                this,
                "تعذر فتح الرابط مباشرة: لا يوجد متصفح مناسب أو تعذر تشغيل الرابط",
                Toast.LENGTH_LONG
            ).show();
            showDecodedResultCard(format, rawText, validUrl, false);
        }
    }

    private void showDecodedResultCard(
            BarcodeFormat format,
            String rawText,
            String validUrl,
            boolean malformedUrl) {
        detectedUrl = validUrl;
        if (malformedUrl) {
            tvQrKind.setText(formatBadgeName(format) + " • رابط غير صالح");
        } else {
            tvQrKind.setText(classifyCodeResult(format, rawText, validUrl != null));
        }
        tvQrResultText.setText(rawText);
        btnCopy.setText("نسخ النص");
        btnRescan.setText(galleryMode ? "اختيار صورة أخرى" : "مسح جديد");

        if (btnOpenUrl != null) {
            btnOpenUrl.setVisibility(validUrl != null ? View.VISIBLE : View.GONE);
        }
        if (btnRecropSame != null) {
            btnRecropSame.setVisibility(
                (launchedFromCrop && cropPreviewBitmap != null && !cropPreviewBitmap.isRecycled())
                    ? View.VISIBLE : View.GONE);
        }
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.GONE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.GONE);
        }
        if (cropOverlay != null) {
            cropOverlay.setVisibility(View.GONE);
        }
        resultOverlay.setVisibility(View.VISIBLE);
        if (tvQrHint != null) {
            tvQrHint.setVisibility(View.GONE);
        }
    }

    private String formatBadgeName(BarcodeFormat format) {
        if (format == null || format == BarcodeFormat.QR_CODE) {
            return "QR Code";
        }
        switch (format) {
            case EAN_13: return "باركود خطي (EAN-13)";
            case EAN_8: return "باركود خطي (EAN-8)";
            case UPC_A: return "باركود خطي (UPC-A)";
            case UPC_E: return "باركود خطي (UPC-E)";
            case CODE_128: return "باركود خطي (Code 128)";
            case CODE_39: return "باركود خطي (Code 39)";
            case CODE_93: return "باركود خطي (Code 93)";
            case ITF: return "باركود خطي (ITF)";
            case CODABAR: return "باركود خطي (Codabar)";
            default: return "باركود (" + format.name() + ")";
        }
    }

    private String classifyCodeResult(BarcodeFormat format, String text, boolean isValidUrl) {
        String badge = formatBadgeName(format);
        String trimmed = text.trim();
        String lower = trimmed.toLowerCase(Locale.US);
        if (isValidUrl) {
            return badge + " • رابط إلكتروني";
        } else if (lower.startsWith("wifi:")) {
            return badge + " • شبكة واي فاي";
        } else if (lower.startsWith("begin:vcard") || lower.startsWith("mecard:")) {
            return badge + " • جهة اتصال";
        } else if (trimmed.matches("\\d{6,20}")) {
            return badge + " • رقم مرجعي / تسلسلي";
        }
        return badge + " • نص / بيانات";
    }

    private static final class UrlEvaluation {
        static final int STATUS_NONE = 0;
        static final int STATUS_VALID = 1;
        static final int STATUS_INVALID = 2;

        final int status;
        final String normalizedUrl;

        UrlEvaluation(int status, String normalizedUrl) {
            this.status = status;
            this.normalizedUrl = normalizedUrl;
        }
    }

    private UrlEvaluation evaluateUrlContent(String rawText) {
        if (rawText == null) {
            return new UrlEvaluation(UrlEvaluation.STATUS_NONE, null);
        }
        String trimmed = rawText.trim();
        if (trimmed.isEmpty()) {
            return new UrlEvaluation(UrlEvaluation.STATUS_NONE, null);
        }
        String lower = trimmed.toLowerCase(Locale.US);

        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            if (containsWhitespaceOrControl(trimmed)) {
                return new UrlEvaluation(UrlEvaluation.STATUS_INVALID, null);
            }
            int schemeLen = lower.startsWith("https://") ? 8 : 7;
            String normalized = lower.substring(0, schemeLen) + trimmed.substring(schemeLen);
            if (isValidWebUrl(normalized)) {
                return new UrlEvaluation(UrlEvaluation.STATUS_VALID, normalized);
            }
            return new UrlEvaluation(UrlEvaluation.STATUS_INVALID, null);
        }

        if (lower.startsWith("www.")) {
            if (containsWhitespaceOrControl(trimmed)) {
                return new UrlEvaluation(UrlEvaluation.STATUS_INVALID, null);
            }
            String normalized = "https://" + trimmed;
            if (isValidWebUrl(normalized)) {
                return new UrlEvaluation(UrlEvaluation.STATUS_VALID, normalized);
            }
            return new UrlEvaluation(UrlEvaluation.STATUS_INVALID, null);
        }

        if (lower.startsWith("http:") || lower.startsWith("https:")) {
            return new UrlEvaluation(UrlEvaluation.STATUS_INVALID, null);
        }

        return new UrlEvaluation(UrlEvaluation.STATUS_NONE, null);
    }

    private boolean containsWhitespaceOrControl(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isWhitespace(c) || c < 0x20 || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    private boolean isValidWebUrl(String url) {
        try {
            URI parsed = new URI(url);
            String scheme = parsed.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                return false;
            }
            Uri androidUri = Uri.parse(url);
            String host = androidUri.getHost();
            if (host == null || host.isEmpty()) {
                return false;
            }
            if (host.startsWith(".") || host.endsWith(".") || host.contains("..")) {
                return false;
            }
            if (!"localhost".equalsIgnoreCase(host) && host.indexOf('.') <= 0) {
                return false;
            }
            int port = androidUri.getPort();
            if (port != -1 && (port < 1 || port > 65535)) {
                return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void openDetectedUrl() {
        if (detectedUrl == null || detectedUrl.isEmpty()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(detectedUrl));
            launchedExternalUrl = true;
            startActivity(intent);
        } catch (Exception e) {
            launchedExternalUrl = false;
            Toast.makeText(
                this,
                "تعذر فتح الرابط: لا يوجد متصفح مناسب على هذا الجهاز",
                Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void copyResultToClipboard() {
        if (lastDecodedText == null || lastDecodedText.isEmpty()) return;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Barcode Result", lastDecodedText));
                Toast.makeText(this, "تم نسخ النتيجة بنجاح", Toast.LENGTH_SHORT).show();
                btnCopy.setText("✓ تم النسخ");
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (btnCopy != null && resultShown) {
                            btnCopy.setText("نسخ النص");
                        }
                    }
                }, 1500);
            }
        } catch (Exception e) {
            Toast.makeText(this, "تعذر النسخ: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void resumeScanning() {
        launchedExternalUrl = false;
        launchedFromCrop = false;
        resultShown = false;
        lastDecodedText = "";
        detectedUrl = null;
        resultOverlay.setVisibility(View.GONE);
        if (galleryMode) {
            clearCropState();
            showGalleryPromptPanel(false);
            openGalleryImagePicker();
            return;
        }
        if (guideOverlay != null) {
            guideOverlay.setVisibility(View.VISIBLE);
        }
        if (tvQrHint != null) {
            tvQrHint.setVisibility(View.VISIBLE);
        }
        if (hasCameraPermission() && surfaceReady) {
            openCameraAndStartPreview();
        }
    }
}
