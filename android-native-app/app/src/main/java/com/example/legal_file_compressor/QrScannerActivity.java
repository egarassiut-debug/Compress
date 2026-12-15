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
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.YuvImage;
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
import android.widget.LinearLayout;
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
import com.google.zxing.ResultPoint;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.GenericMultipleBarcodeReader;
import com.google.zxing.multi.MultipleBarcodeReader;
import com.google.zxing.multi.qrcode.QRCodeMultiReader;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * الخدمة الرابعة: قارئ الباركود وQR Code (يدعم الكاميرا المباشرة وصور الاستوديو أوفلاين 100%).
 * - جميع عمليات التحليل وفك التشفير تتم محلياً عبر com.google.zxing:core:3.5.3 بدون أي خوادم أو مواقع وسيطة.
 * - مسار سريع لقراءة الباركود المفرد بدون بطء أو استهلاك زائد، مع تفعيل الفحص المتعدد عند وجود أكثر من رمز.
 * - فتح الروابط الصالحة مباشرة عبر Intent.ACTION_VIEW مع الحفاظ الكامل على الرابط الأصلي ومعاملاته.
 * - عند تعدد الباركودات: عرض إطارات مرقّمة متطابقة الإحداثيات وعدم فتح أي رابط قبل اختيار المستخدم.
 * - روابط Google / Google Drive تُفتح مباشرة عبر ACTION_VIEW ليُدير المتصفح أو تطبيق Drive الحسابات بشكل حقيقي
 *   بدون نافذة اختيار حساب شكلية أو أذونات/OAuth غير مبررة، لأن جلسة Chrome مستقلة عن التطبيق.
 */
@SuppressWarnings("deprecation")
public class QrScannerActivity extends Activity implements SurfaceHolder.Callback {

    public static final String EXTRA_START_MODE = "start_mode";
    public static final String MODE_CAMERA = "camera";
    public static final String MODE_GALLERY = "gallery";

    private static final int REQ_CAMERA_PERMISSION = 401;
    private static final int REQ_PICK_GALLERY_IMAGE = 402;
    private static final long DECODE_INTERVAL_MS = 120L;
    private static final int MAX_GALLERY_DECODE_DIM = 1800;
    private static final Pattern EMBEDDED_URL_PATTERN =
        Pattern.compile("((?:https?://|www\\.)\\S+)", Pattern.CASE_INSENSITIVE);

    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private View guideOverlay;
    private View permissionPanel;
    private View galleryPanel;
    private View galleryLoading;
    private View multiOverlay;
    private TextView tvQrMultiTitle;
    private MultiBarcodeOverlayView multiOverlayView;
    private LinearLayout layoutQrMultiChips;
    private Button btnQrMultiRetry;
    private View resultOverlay;
    private TextView tvGalleryStatusTitle;
    private TextView tvGalleryStatusDesc;
    private TextView tvQrKind;
    private TextView tvQrResultText;
    private TextView tvQrHint;
    private Button btnBack;
    private Button btnFlash;
    private Button btnGrantPerm;
    private Button btnPickGallery;
    private Button btnSwitchCamera;
    private Button btnOpenUrl;
    private Button btnCopy;
    private Button btnRescan;
    private Button btnQrBackToMulti;

    private Camera camera;
    private int cameraId = -1;
    private volatile int currentCameraDisplayOrientation = 90;
    private volatile boolean currentCameraIsFront = false;
    private boolean surfaceReady = false;
    private boolean flashEnabled = false;
    private boolean galleryMode = false;
    private volatile boolean resultShown = false;
    private volatile boolean multiSelectionShown = false;
    private boolean openedFromMultiSelection = false;
    private boolean launchedExternalUrl = false;
    private long lastDecodeTimeMs = 0L;
    private String lastDecodedText = "";
    private String detectedUrl = null;

    private Bitmap multiDisplayBitmap = null;
    private final List<MultiBarcodeOverlayView.DetectedBarcodeItem> currentMultiItems =
        new ArrayList<MultiBarcodeOverlayView.DetectedBarcodeItem>();

    private final AtomicBoolean isDecoding = new AtomicBoolean(false);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService decodeExecutor;
    private MultiFormatReader multiFormatReader;
    private GenericMultipleBarcodeReader genericMultiReader;
    private QRCodeMultiReader qrMultiReader;
    private Map<DecodeHintType, Object> decodeHints;

    private static class DetectedCandidate {
        final Result result;
        final RectF rect;
        final int passPriority;

        DetectedCandidate(Result result, RectF rect, int passPriority) {
            this.result = result;
            this.rect = rect;
            this.passPriority = passPriority;
        }
    }

    private static class GalleryDecodeOutcome {
        final Bitmap displayBitmap;
        final List<MultiBarcodeOverlayView.DetectedBarcodeItem> items;

        GalleryDecodeOutcome(Bitmap displayBitmap, List<MultiBarcodeOverlayView.DetectedBarcodeItem> items) {
            this.displayBitmap = displayBitmap;
            this.items = items;
        }
    }

    private static class UrlEvaluation {
        final String validUrl;
        final boolean isInvalidUrlAttempt;

        UrlEvaluation(String validUrl, boolean isInvalidUrlAttempt) {
            this.validUrl = validUrl;
            this.isInvalidUrlAttempt = isInvalidUrlAttempt;
        }
    }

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
        multiOverlay = findViewById(R.id.qr_multi_overlay);
        tvQrMultiTitle = (TextView) findViewById(R.id.tv_qr_multi_title);
        multiOverlayView = (MultiBarcodeOverlayView) findViewById(R.id.qr_multi_overlay_view);
        layoutQrMultiChips = (LinearLayout) findViewById(R.id.layout_qr_multi_chips);
        btnQrMultiRetry = (Button) findViewById(R.id.btn_qr_multi_retry);
        resultOverlay = findViewById(R.id.qr_result_overlay);
        tvGalleryStatusTitle = (TextView) findViewById(R.id.tv_gallery_status_title);
        tvGalleryStatusDesc = (TextView) findViewById(R.id.tv_gallery_status_desc);
        tvQrKind = (TextView) findViewById(R.id.tv_qr_kind);
        tvQrResultText = (TextView) findViewById(R.id.tv_qr_result_text);
        tvQrHint = (TextView) findViewById(R.id.tv_qr_hint);
        btnBack = (Button) findViewById(R.id.btn_qr_back);
        btnFlash = (Button) findViewById(R.id.btn_qr_flash);
        btnGrantPerm = (Button) findViewById(R.id.btn_qr_grant_perm);
        btnPickGallery = (Button) findViewById(R.id.btn_qr_pick_gallery);
        btnSwitchCamera = (Button) findViewById(R.id.btn_qr_switch_camera);
        btnOpenUrl = (Button) findViewById(R.id.btn_qr_open_url);
        btnCopy = (Button) findViewById(R.id.btn_qr_copy);
        btnRescan = (Button) findViewById(R.id.btn_qr_rescan);
        btnQrBackToMulti = (Button) findViewById(R.id.btn_qr_back_to_multi);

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
        genericMultiReader = new GenericMultipleBarcodeReader(multiFormatReader);
        qrMultiReader = new QRCodeMultiReader();
        decodeExecutor = Executors.newSingleThreadExecutor();

        surfaceHolder = surfaceView.getHolder();
        surfaceHolder.addCallback(this);

        surfaceView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!galleryMode && !resultShown && !multiSelectionShown) {
                    triggerAutoFocus();
                }
            }
        });

        if (multiOverlayView != null) {
            multiOverlayView.setOnBarcodeSelectedListener(new MultiBarcodeOverlayView.OnBarcodeSelectedListener() {
                @Override
                public void onBarcodeSelected(MultiBarcodeOverlayView.DetectedBarcodeItem item) {
                    if (item != null && item.result != null) {
                        onCodeDecoded(item.result, true);
                    }
                }
            });
        }

        if (btnQrMultiRetry != null) {
            btnQrMultiRetry.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    resumeScanning();
                }
            });
        }

        if (btnQrBackToMulti != null) {
            btnQrBackToMulti.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    reopenMultiSelectionScreen();
                }
            });
        }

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
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.VISIBLE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.GONE);
        }
        if (multiOverlay != null) {
            multiOverlay.setVisibility(View.GONE);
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
                    "اختر صورة تحتوي على رمز QR أو باركود خطي لتحليلها محلياً بدون إنترنت.");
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
        resultShown = false;
        multiSelectionShown = false;
        openedFromMultiSelection = false;
        launchedExternalUrl = false;
        clearMultiDisplayState();
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.GONE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.GONE);
        }
        if (multiOverlay != null) {
            multiOverlay.setVisibility(View.GONE);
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
                processGalleryImageUri(data.getData());
            } else if (galleryMode && !resultShown && !multiSelectionShown) {
                showGalleryPromptPanel(false);
            }
        }
    }

    private void processGalleryImageUri(final Uri imageUri) {
        if (imageUri == null || decodeExecutor == null || decodeExecutor.isShutdown()) {
            return;
        }
        resultShown = false;
        multiSelectionShown = false;
        openedFromMultiSelection = false;
        launchedExternalUrl = false;
        clearMultiDisplayState();

        if (resultOverlay != null) {
            resultOverlay.setVisibility(View.GONE);
        }
        if (multiOverlay != null) {
            multiOverlay.setVisibility(View.GONE);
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
                GalleryDecodeOutcome outcome = null;
                boolean decodeFailedError = false;
                try {
                    outcome = decodeCodesFromImageUri(imageUri);
                } catch (Exception e) {
                    decodeFailedError = true;
                }
                final GalleryDecodeOutcome finalOutcome = outcome;
                final boolean hadIoError = decodeFailedError;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            if (finalOutcome != null && finalOutcome.displayBitmap != null
                                    && !finalOutcome.displayBitmap.isRecycled()) {
                                finalOutcome.displayBitmap.recycle();
                            }
                            return;
                        }
                        if (galleryLoading != null) {
                            galleryLoading.setVisibility(View.GONE);
                        }
                        if (finalOutcome != null && finalOutcome.items != null && !finalOutcome.items.isEmpty()) {
                            if (finalOutcome.items.size() == 1) {
                                if (finalOutcome.displayBitmap != null && !finalOutcome.displayBitmap.isRecycled()) {
                                    finalOutcome.displayBitmap.recycle();
                                }
                                onCodeDecoded(finalOutcome.items.get(0).result, false);
                            } else if (finalOutcome.displayBitmap != null && !finalOutcome.displayBitmap.isRecycled()) {
                                showMultiBarcodeSelection(finalOutcome.displayBitmap, finalOutcome.items);
                            } else {
                                onCodeDecoded(finalOutcome.items.get(0).result, false);
                            }
                        } else {
                            if (finalOutcome != null && finalOutcome.displayBitmap != null
                                    && !finalOutcome.displayBitmap.isRecycled()) {
                                finalOutcome.displayBitmap.recycle();
                            }
                            showGalleryPromptPanel(true);
                            if (hadIoError) {
                                Toast.makeText(
                                    QrScannerActivity.this,
                                    "تعذر قراءة ملف الصورة المختار، جرّب صورة أخرى",
                                    Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(
                                    QrScannerActivity.this,
                                    "لم يتم العثور على باركود أو QR Code في الصورة",
                                    Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                });
            }
        });
    }

    private GalleryDecodeOutcome decodeCodesFromImageUri(Uri uri) throws Exception {
        Bitmap oriented = loadOrientedBitmapFromUri(uri);
        if (oriented == null) {
            throw new Exception("Unable to decode image");
        }
        List<MultiBarcodeOverlayView.DetectedBarcodeItem> items = decodeAllFromBitmap(oriented, false);
        if (items.size() >= 2) {
            return new GalleryDecodeOutcome(oriented, items);
        }
        if (!oriented.isRecycled()) {
            oriented.recycle();
        }
        return new GalleryDecodeOutcome(null, items);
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
                matrix.preScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.postRotate(270f);
                matrix.preScale(-1f, 1f);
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

    /**
     * قراءة جميع الباركودات في الصورة بمسار متوازن وسريع:
     * - يبدأ بالمسح المتعدد السريع على الصورة كاملة (QRCodeMultiReader + GenericMultipleBarcodeReader).
     * - يفحص الأنصاف المتداخلة والوضع المدار 90° دون إبطاء غير مبرر للعثور على أي رمز ثانٍ/ثالث.
     * - لا يشغّل المعالجة العكسية (invert) أو التصغير الاحتياطي إلا عند تعذر إيجاد أي باركود.
     */
    private List<MultiBarcodeOverlayView.DetectedBarcodeItem> decodeAllFromBitmap(Bitmap bitmap, boolean fastSnapshotOnly) {
        List<DetectedCandidate> candidates = new ArrayList<DetectedCandidate>();
        if (bitmap == null || bitmap.isRecycled()) {
            return Collections.emptyList();
        }

        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        if (w <= 0 || h <= 0) {
            return Collections.emptyList();
        }

        int[] pixels = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        RGBLuminanceSource fullSrc = new RGBLuminanceSource(w, h, pixels);

        // 1. فحص الصورة كاملة بالوضع الطبيعي (Hybrid + GlobalHistogram)
        collectMultiFromSource(fullSrc, w, h, 0, 0, false, true, false, 0, candidates);

        // 2. فحص الأنصاف المتداخلة لاكتشاف باركودات متعددة في أجزاء متفرقة من الصورة
        if (fullSrc.isCropSupported() && w >= 240 && h >= 240) {
            int halfH = Math.max(120, Math.round(h * 0.58f));
            int halfW = Math.max(120, Math.round(w * 0.58f));

            collectMultiFromSource(fullSrc.crop(0, 0, w, halfH), w, h, 0, 0, false, false, false, 1, candidates);
            collectMultiFromSource(fullSrc.crop(0, h - halfH, w, halfH), w, h, 0, h - halfH, false, false, false, 1, candidates);
            collectMultiFromSource(fullSrc.crop(0, 0, halfW, h), w, h, 0, 0, false, false, false, 1, candidates);
            collectMultiFromSource(fullSrc.crop(w - halfW, 0, halfW, h), w, h, w - halfW, 0, false, false, false, 1, candidates);
        }

        // 3. مسح 90 درجة (يلتقط الباركود الخطي الرأسي سواء منفرداً أو بجانب QR)
        if (!fastSnapshotOnly || candidates.size() <= 1) {
            Bitmap rot90 = rotateBitmap(bitmap, 90f);
            if (rot90 != null) {
                try {
                    int rw = rot90.getWidth();
                    int rh = rot90.getHeight();
                    if (rw > 0 && rh > 0) {
                        int[] rotPixels = new int[rw * rh];
                        rot90.getPixels(rotPixels, 0, rw, 0, 0, rw, rh);
                        RGBLuminanceSource rotSrc = new RGBLuminanceSource(rw, rh, rotPixels);
                        collectMultiFromSource(rotSrc, w, h, 0, 0, true, false, false, 2, candidates);

                        if (!fastSnapshotOnly && candidates.size() <= 1 && rotSrc.isCropSupported() && rw >= 240 && rh >= 240) {
                            int rHalfH = Math.max(120, Math.round(rh * 0.58f));
                            int rHalfW = Math.max(120, Math.round(rw * 0.58f));
                            collectMultiFromSource(rotSrc.crop(0, 0, rw, rHalfH), w, h, 0, 0, true, false, false, 2, candidates);
                            collectMultiFromSource(rotSrc.crop(0, rh - rHalfH, rw, rHalfH), w, h, 0, rh - rHalfH, true, false, false, 2, candidates);
                            collectMultiFromSource(rotSrc.crop(0, 0, rHalfW, rh), w, h, 0, 0, true, false, false, 2, candidates);
                            collectMultiFromSource(rotSrc.crop(rw - rHalfW, 0, rHalfW, rh), w, h, rw - rHalfW, 0, true, false, false, 2, candidates);
                        }
                    }
                } catch (OutOfMemoryError ignored) {
                } finally {
                    if (rot90 != bitmap && !rot90.isRecycled()) {
                        rot90.recycle();
                    }
                }
            }
        }

        // 4. فحص احتياطي (اللونية المعكوسة أو الأرباع أو التصغير) فقط إذا لم يُكتشف أي باركود بعد
        if (!fastSnapshotOnly && candidates.isEmpty()) {
            collectMultiFromSource(fullSrc, w, h, 0, 0, false, false, true, 3, candidates);

            if (candidates.isEmpty() && fullSrc.isCropSupported() && w >= 360 && h >= 360) {
                int cw = Math.round(w * 0.68f);
                int ch = Math.round(h * 0.68f);
                int cx = (w - cw) / 2;
                int cy = (h - ch) / 2;
                collectMultiFromSource(fullSrc.crop(cx, cy, cw, ch), w, h, cx, cy, false, true, false, 3, candidates);
            }

            int maxDim = Math.max(w, h);
            if (candidates.isEmpty() && maxDim > 960) {
                float scale = 840f / maxDim;
                int targetW = Math.max(120, Math.round(w * scale));
                int targetH = Math.max(120, Math.round(h * scale));
                Bitmap scaled = null;
                Bitmap scaledRot = null;
                try {
                    scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true);
                    if (scaled != null) {
                        int sw = scaled.getWidth();
                        int sh = scaled.getHeight();
                        int[] sPixels = new int[sw * sh];
                        scaled.getPixels(sPixels, 0, sw, 0, 0, sw, sh);
                        RGBLuminanceSource sSrc = new RGBLuminanceSource(sw, sh, sPixels);
                        List<DetectedCandidate> scaledCands = new ArrayList<DetectedCandidate>();
                        collectMultiFromSource(sSrc, sw, sh, 0, 0, false, true, true, 3, scaledCands);

                        if (scaledCands.isEmpty()) {
                            scaledRot = rotateBitmap(scaled, 90f);
                            if (scaledRot != null) {
                                int srw = scaledRot.getWidth();
                                int srh = scaledRot.getHeight();
                                int[] srPixels = new int[srw * srh];
                                scaledRot.getPixels(srPixels, 0, srw, 0, 0, srw, srh);
                                RGBLuminanceSource srSrc = new RGBLuminanceSource(srw, srh, srPixels);
                                collectMultiFromSource(srSrc, sw, sh, 0, 0, true, true, true, 3, scaledCands);
                            }
                        }

                        float invScaleX = (float) w / sw;
                        float invScaleY = (float) h / sh;
                        for (DetectedCandidate sc : scaledCands) {
                            RectF mapped = new RectF(
                                sc.rect.left * invScaleX,
                                sc.rect.top * invScaleY,
                                sc.rect.right * invScaleX,
                                sc.rect.bottom * invScaleY
                            );
                            clampRect(mapped, w, h);
                            mergeCandidate(candidates, new DetectedCandidate(sc.result, mapped, sc.passPriority));
                        }
                    }
                } catch (OutOfMemoryError ignored) {
                } finally {
                    if (scaledRot != null && scaledRot != scaled && !scaledRot.isRecycled()) {
                        scaledRot.recycle();
                    }
                    if (scaled != null && scaled != bitmap && !scaled.isRecycled()) {
                        scaled.recycle();
                    }
                }
            }
        }

        return finalizeOrderedItems(candidates, w, h);
    }

    private void collectMultiFromSource(
            LuminanceSource source,
            int imgW,
            int imgH,
            int offsetX,
            int offsetY,
            boolean rotated90,
            boolean includeGlobal,
            boolean includeInvert,
            int passPriority,
            List<DetectedCandidate> out) {
        if (source == null || multiFormatReader == null) return;

        collectFromBinarizer(
            qrMultiReader, new BinaryBitmap(new HybridBinarizer(source)),
            imgW, imgH, offsetX, offsetY, source.getWidth(), source.getHeight(), rotated90, passPriority, out);
        collectFromBinarizer(
            genericMultiReader, new BinaryBitmap(new HybridBinarizer(source)),
            imgW, imgH, offsetX, offsetY, source.getWidth(), source.getHeight(), rotated90, passPriority, out);

        if (includeGlobal) {
            collectFromBinarizer(
                genericMultiReader, new BinaryBitmap(new GlobalHistogramBinarizer(source)),
                imgW, imgH, offsetX, offsetY, source.getWidth(), source.getHeight(), rotated90, passPriority, out);
        }

        if (includeInvert) {
            LuminanceSource inv = source.invert();
            collectFromBinarizer(
                qrMultiReader, new BinaryBitmap(new HybridBinarizer(inv)),
                imgW, imgH, offsetX, offsetY, source.getWidth(), source.getHeight(), rotated90, passPriority, out);
            collectFromBinarizer(
                genericMultiReader, new BinaryBitmap(new HybridBinarizer(inv)),
                imgW, imgH, offsetX, offsetY, source.getWidth(), source.getHeight(), rotated90, passPriority, out);
        }
    }

    private void collectFromBinarizer(
            MultipleBarcodeReader reader,
            BinaryBitmap binaryBitmap,
            int imgW,
            int imgH,
            int offsetX,
            int offsetY,
            int cropW,
            int cropH,
            boolean rotated90,
            int passPriority,
            List<DetectedCandidate> out) {
        if (reader == null || binaryBitmap == null) return;
        try {
            Result[] results = reader.decodeMultiple(binaryBitmap, decodeHints);
            if (results != null) {
                for (Result r : results) {
                    if (r == null || r.getText() == null || r.getText().trim().isEmpty()) {
                        continue;
                    }
                    RectF bounds = computePaddedBounds(r, imgW, imgH, offsetX, offsetY, cropW, cropH, rotated90);
                    mergeCandidate(out, new DetectedCandidate(r, bounds, passPriority));
                }
            }
        } catch (Exception ignored) {
        } finally {
            multiFormatReader.reset();
            multiFormatReader.setHints(decodeHints);
        }
    }

    private RectF computePaddedBounds(
            Result r,
            int imgW,
            int imgH,
            int offsetX,
            int offsetY,
            int cropW,
            int cropH,
            boolean rotated90) {
        ResultPoint[] pts = r.getResultPoints();
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        int validCount = 0;

        if (pts != null) {
            for (ResultPoint pt : pts) {
                if (pt == null) continue;
                float px = offsetX + pt.getX();
                float py = offsetY + pt.getY();
                float ix;
                float iy;
                if (rotated90) {
                    ix = py;
                    iy = (imgH - 1f) - px;
                } else {
                    ix = px;
                    iy = py;
                }
                if (ix < minX) minX = ix;
                if (ix > maxX) maxX = ix;
                if (iy < minY) minY = iy;
                if (iy > maxY) maxY = iy;
                validCount++;
            }
        }

        if (validCount == 0) {
            float l = offsetX + cropW * 0.12f;
            float t = offsetY + cropH * 0.12f;
            float ri = offsetX + cropW * 0.88f;
            float b = offsetY + cropH * 0.88f;
            RectF fallback;
            if (rotated90) {
                fallback = new RectF(t, (imgH - 1f) - ri, b, (imgH - 1f) - l);
            } else {
                fallback = new RectF(l, t, ri, b);
            }
            clampRect(fallback, imgW, imgH);
            return fallback;
        }

        float spanW = Math.max(1f, maxX - minX);
        float spanH = Math.max(1f, maxY - minY);
        BarcodeFormat fmt = r.getBarcodeFormat();

        float left;
        float top;
        float right;
        float bottom;

        if (fmt != BarcodeFormat.QR_CODE && spanH < Math.max(10f, spanW * 0.18f)) {
            float padX = Math.max(12f, spanW * 0.08f);
            float boxH = Math.max(imgH * 0.08f, Math.max(36f, spanW * 0.34f));
            float cy = (minY + maxY) / 2f;
            left = minX - padX;
            right = maxX + padX;
            top = cy - boxH / 2f;
            bottom = cy + boxH / 2f;
        } else if (fmt != BarcodeFormat.QR_CODE && spanW < Math.max(10f, spanH * 0.18f)) {
            float padY = Math.max(12f, spanH * 0.08f);
            float boxW = Math.max(imgW * 0.08f, Math.max(36f, spanH * 0.34f));
            float cx = (minX + maxX) / 2f;
            left = cx - boxW / 2f;
            right = cx + boxW / 2f;
            top = minY - padY;
            bottom = maxY + padY;
        } else {
            float padX = Math.max(14f, spanW * 0.20f);
            float padY = Math.max(14f, spanH * 0.20f);
            left = minX - padX;
            top = minY - padY;
            right = maxX + padX;
            bottom = maxY + padY;
        }

        RectF rect = new RectF(left, top, right, bottom);
        clampRect(rect, imgW, imgH);
        return rect;
    }

    private void clampRect(RectF rect, int imgW, int imgH) {
        float minL = 2f;
        float minT = 2f;
        float maxR = Math.max(minL + 4f, imgW - 2f);
        float maxB = Math.max(minT + 4f, imgH - 2f);
        rect.left = Math.max(minL, Math.min(maxR - 4f, rect.left));
        rect.top = Math.max(minT, Math.min(maxB - 4f, rect.top));
        rect.right = Math.max(rect.left + 4f, Math.min(maxR, rect.right));
        rect.bottom = Math.max(rect.top + 4f, Math.min(maxB, rect.bottom));
    }

    private void mergeCandidate(List<DetectedCandidate> list, DetectedCandidate incoming) {
        if (incoming == null || incoming.result == null || incoming.result.getText() == null) return;
        String inText = incoming.result.getText().trim();
        if (inText.isEmpty()) return;

        for (int i = 0; i < list.size(); i++) {
            DetectedCandidate existing = list.get(i);
            String exText = existing.result.getText() != null ? existing.result.getText().trim() : "";
            boolean sameFormat = existing.result.getBarcodeFormat() == incoming.result.getBarcodeFormat();
            boolean sameText = exText.equals(inText);

            if (sameFormat && sameText) {
                float dist = (float) Math.hypot(
                    existing.rect.centerX() - incoming.rect.centerX(),
                    existing.rect.centerY() - incoming.rect.centerY()
                );
                float maxRef = Math.max(
                    Math.max(existing.rect.width(), existing.rect.height()),
                    Math.max(incoming.rect.width(), incoming.rect.height())
                );
                if (RectF.intersects(existing.rect, incoming.rect) || dist < maxRef * 0.65f) {
                    int existingPts = existing.result.getResultPoints() != null ? existing.result.getResultPoints().length : 0;
                    int incomingPts = incoming.result.getResultPoints() != null ? incoming.result.getResultPoints().length : 0;
                    if (incoming.passPriority < existing.passPriority
                            || (incoming.passPriority == existing.passPriority && incomingPts > existingPts)) {
                        list.set(i, incoming);
                    }
                    return;
                }
            }
        }
        list.add(incoming);
    }

    private List<MultiBarcodeOverlayView.DetectedBarcodeItem> finalizeOrderedItems(
            List<DetectedCandidate> candidates,
            final int imgW,
            final int imgH) {
        if (candidates == null || candidates.isEmpty()) {
            return Collections.emptyList();
        }
        final float rowStep = Math.max(32f, imgH * 0.12f);
        Collections.sort(candidates, new Comparator<DetectedCandidate>() {
            @Override
            public int compare(DetectedCandidate a, DetectedCandidate b) {
                int rowA = Math.round(a.rect.centerY() / rowStep);
                int rowB = Math.round(b.rect.centerY() / rowStep);
                if (rowA != rowB) {
                    return Integer.compare(rowA, rowB);
                }
                return Float.compare(b.rect.centerX(), a.rect.centerX());
            }
        });

        List<MultiBarcodeOverlayView.DetectedBarcodeItem> items =
            new ArrayList<MultiBarcodeOverlayView.DetectedBarcodeItem>(candidates.size());
        for (int i = 0; i < candidates.size(); i++) {
            DetectedCandidate c = candidates.get(i);
            items.add(new MultiBarcodeOverlayView.DetectedBarcodeItem(
                i + 1,
                c.result,
                shortFormatLabel(c.result.getBarcodeFormat()),
                new RectF(c.rect)
            ));
        }
        return items;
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
                if (!galleryMode && surfaceReady && !resultShown && !multiSelectionShown) {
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
            lastDecodeTimeMs = System.currentTimeMillis() + 650L;
            if (openedFromMultiSelection
                    && !currentMultiItems.isEmpty()
                    && multiDisplayBitmap != null
                    && !multiDisplayBitmap.isRecycled()) {
                reopenMultiSelectionScreen();
                return;
            }
            if (galleryMode) {
                showGalleryPromptPanel(false);
                return;
            }
            if (guideOverlay != null) {
                guideOverlay.setVisibility(View.VISIBLE);
            }
            if (tvQrHint != null) {
                tvQrHint.setVisibility(View.VISIBLE);
            }
        }
        if (!galleryMode && hasCameraPermission() && surfaceReady && !resultShown && !multiSelectionShown) {
            openCameraAndStartPreview();
        }
    }

    @Override
    protected void onPause() {
        releaseCamera();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        releaseCamera();
        clearMultiDisplayState();
        if (decodeExecutor != null) {
            decodeExecutor.shutdownNow();
            decodeExecutor = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (resultShown && openedFromMultiSelection
                && !currentMultiItems.isEmpty()
                && multiDisplayBitmap != null
                && !multiDisplayBitmap.isRecycled()) {
            reopenMultiSelectionScreen();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        if (!galleryMode && hasCameraPermission() && !resultShown && !multiSelectionShown) {
            openCameraAndStartPreview();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (!galleryMode && camera != null && holder.getSurface() != null && !resultShown && !multiSelectionShown) {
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
        if (galleryMode || resultShown || multiSelectionShown) return;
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
            boolean isFront = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT;
            if (isFront) {
                result = (info.orientation + degrees) % 360;
                result = (360 - result) % 360;
            } else {
                result = (info.orientation - degrees + 360) % 360;
            }
            currentCameraIsFront = isFront;
            currentCameraDisplayOrientation = isFront ? ((info.orientation + degrees) % 360) : result;
            camera.setDisplayOrientation(result);
        } catch (Exception ignored) {}
    }

    private void startPreviewSafe(SurfaceHolder holder) {
        if (camera == null || holder == null || galleryMode || resultShown || multiSelectionShown) return;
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
        if (camera == null || resultShown || multiSelectionShown || galleryMode) return;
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
            if (galleryMode || resultShown || multiSelectionShown || data == null || cam == null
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
                        processCameraFrameNv21(data, w, h);
                    } finally {
                        isDecoding.set(false);
                    }
                }
            });
        }
    };

    /**
     * مسار سريع للكاميرا المباشرة يحافظ على سرعة النسخة المستقرة:
     * - أثناء البحث: يمسح الإطار الكامل بمرور سريع (0°) ثم المنطقة المركزية بزاوية 90° فقط عند عدم وجود رمز.
     * - بمجرد رصد رمز واحد على الأقل: يتحقق بخفة من وجود رمز ثانٍ/ثالث في نفس الإطار.
     * - رمز واحد -> فتح/عرض فوري بدون تجميد صورة؛ رمزان فأكثر -> تجميد الإطار وعرض الأرقام للاختيار.
     */
    private void processCameraFrameNv21(byte[] nv21, int srcW, int srcH) {
        if (nv21 == null || srcW <= 0 || srcH <= 0 || nv21.length < srcW * srcH) {
            return;
        }
        if (galleryMode || resultShown || multiSelectionShown) {
            return;
        }

        List<DetectedCandidate> candidates = new ArrayList<DetectedCandidate>();

        // 1. المسار السريع الأساسي (0° على الإطار الكامل بـ HybridBinarizer فقط)
        PlanarYUVLuminanceSource fullSrc = new PlanarYUVLuminanceSource(
            nv21, srcW, srcH, 0, 0, srcW, srcH, false);
        collectMultiFromSource(fullSrc, srcW, srcH, 0, 0, false, false, false, 0, candidates);

        // 2. فحص رأسي سريع للمنطقة المركزية عند عدم إيجاد أي رمز (للبـاركود الخطي في الوضع الرأسي للهاتف)
        boolean checkedRotFull = false;
        if (candidates.isEmpty()) {
            int cropW = Math.max(180, Math.round(srcW * 0.85f));
            int cropH = Math.max(160, Math.round(srcH * 0.78f));
            int left = Math.max(0, (srcW - cropW) / 2);
            int top = Math.max(0, (srcH - cropH) / 2);
            byte[] rotCenterY = rotateCropY90(nv21, srcW, left, top, cropW, cropH);
            if (rotCenterY != null) {
                PlanarYUVLuminanceSource rotCenterSrc = new PlanarYUVLuminanceSource(
                    rotCenterY, cropH, cropW, 0, 0, cropH, cropW, false);
                collectMultiFromSource(rotCenterSrc, srcW, srcH, left, top, true, false, false, 2, candidates);
            }
        }

        if (candidates.isEmpty()) {
            return;
        }

        // 3. عند وجود رمز واحد فقط مبدئياً: فحص خفيف على نفس الإطار للتأكد من عدم وجود باركود ثانٍ أو ثالث
        if (candidates.size() == 1) {
            if (fullSrc.isCropSupported() && srcW >= 240 && srcH >= 240) {
                int halfH = Math.max(120, Math.round(srcH * 0.58f));
                int halfW = Math.max(120, Math.round(srcW * 0.58f));
                collectMultiFromSource(fullSrc.crop(0, 0, srcW, halfH), srcW, srcH, 0, 0, false, false, false, 1, candidates);
                collectMultiFromSource(fullSrc.crop(0, srcH - halfH, srcW, halfH), srcW, srcH, 0, srcH - halfH, false, false, false, 1, candidates);
                collectMultiFromSource(fullSrc.crop(0, 0, halfW, srcH), srcW, srcH, 0, 0, false, false, false, 1, candidates);
                collectMultiFromSource(fullSrc.crop(srcW - halfW, 0, halfW, srcH), srcW, srcH, srcW - halfW, 0, false, false, false, 1, candidates);
            }

            byte[] rotFullY = rotateCropY90(nv21, srcW, 0, 0, srcW, srcH);
            checkedRotFull = true;
            if (rotFullY != null) {
                PlanarYUVLuminanceSource rotFullSrc = new PlanarYUVLuminanceSource(
                    rotFullY, srcH, srcW, 0, 0, srcH, srcW, false);
                collectMultiFromSource(rotFullSrc, srcW, srcH, 0, 0, true, false, false, 2, candidates);
            }
        }

        if (candidates.size() == 1) {
            final Result singleResult = candidates.get(0).result;
            if (singleResult != null && singleResult.getText() != null
                    && !singleResult.getText().trim().isEmpty()
                    && !resultShown && !multiSelectionShown && !galleryMode) {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        onCodeDecoded(singleResult, false);
                    }
                });
            }
            return;
        }

        // إذا التُقط رمزان فأكثر ولم نفحص rotFull بعد، نتحقق سريعاً من الوضع المدار حتى لا يفوت رمز ثالث رأسي
        if (!checkedRotFull) {
            byte[] rotFullY = rotateCropY90(nv21, srcW, 0, 0, srcW, srcH);
            if (rotFullY != null) {
                PlanarYUVLuminanceSource rotFullSrc = new PlanarYUVLuminanceSource(
                    rotFullY, srcH, srcW, 0, 0, srcH, srcW, false);
                collectMultiFromSource(rotFullSrc, srcW, srcH, 0, 0, true, false, false, 2, candidates);
            }
        }

        // 4. تعدد الباركودات: تجميد اللقطة وضبط الإطارات بدقة على الصورة المعروضة
        final Bitmap upright = nv21ToUprightBitmap(nv21, srcW, srcH, currentCameraDisplayOrientation, currentCameraIsFront);
        if (upright == null) {
            final Result fallback = candidates.get(0).result;
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    onCodeDecoded(fallback, false);
                }
            });
            return;
        }

        int upW = upright.getWidth();
        int upH = upright.getHeight();
        List<DetectedCandidate> mappedCandidates = new ArrayList<DetectedCandidate>();

        List<MultiBarcodeOverlayView.DetectedBarcodeItem> directItems = decodeAllFromBitmap(upright, true);
        for (MultiBarcodeOverlayView.DetectedBarcodeItem item : directItems) {
            mergeCandidate(mappedCandidates, new DetectedCandidate(item.result, new RectF(item.imageRect), 0));
        }

        for (DetectedCandidate c : candidates) {
            RectF mappedRect = mapSensorRectToUpright(
                c.rect, srcW, srcH, upW, upH, currentCameraDisplayOrientation, currentCameraIsFront);
            mergeCandidate(mappedCandidates, new DetectedCandidate(c.result, mappedRect, 1));
        }

        final List<MultiBarcodeOverlayView.DetectedBarcodeItem> finalItems = finalizeOrderedItems(mappedCandidates, upW, upH);
        if (finalItems.size() <= 1) {
            upright.recycle();
            if (finalItems.size() == 1) {
                final Result single = finalItems.get(0).result;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        onCodeDecoded(single, false);
                    }
                });
            }
            return;
        }

        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || galleryMode || resultShown || multiSelectionShown) {
                    if (!upright.isRecycled()) {
                        upright.recycle();
                    }
                    return;
                }
                showMultiBarcodeSelection(upright, finalItems);
            }
        });
    }

    private Bitmap nv21ToUprightBitmap(
            byte[] nv21,
            int srcW,
            int srcH,
            int displayOrient,
            boolean isFront) {
        ByteArrayOutputStream out = null;
        Bitmap raw = null;
        try {
            YuvImage yuvImage = new YuvImage(nv21, ImageFormat.NV21, srcW, srcH, null);
            out = new ByteArrayOutputStream();
            if (!yuvImage.compressToJpeg(new Rect(0, 0, srcW, srcH), 90, out)) {
                return null;
            }
            byte[] jpegBytes = out.toByteArray();
            raw = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length);
            if (raw == null) return null;

            Matrix m = new Matrix();
            if (displayOrient != 0) {
                m.postRotate(displayOrient);
            }
            if (isFront) {
                m.postScale(-1f, 1f);
            }
            if (m.isIdentity()) {
                return raw;
            }
            Bitmap rotated = Bitmap.createBitmap(raw, 0, 0, raw.getWidth(), raw.getHeight(), m, true);
            if (rotated != raw) {
                raw.recycle();
            }
            return rotated;
        } catch (Throwable ignored) {
            if (raw != null && !raw.isRecycled()) {
                raw.recycle();
            }
            return null;
        } finally {
            if (out != null) {
                try { out.close(); } catch (Exception ignored) {}
            }
        }
    }

    private RectF mapSensorRectToUpright(
            RectF sensorRect,
            int srcW,
            int srcH,
            int upW,
            int upH,
            int displayOrient,
            boolean isFront) {
        float[] corners = new float[]{
            sensorRect.left, sensorRect.top,
            sensorRect.right, sensorRect.top,
            sensorRect.right, sensorRect.bottom,
            sensorRect.left, sensorRect.bottom
        };
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;

        int normOrient = ((displayOrient % 360) + 360) % 360;
        for (int i = 0; i < corners.length; i += 2) {
            float x = corners[i];
            float y = corners[i + 1];
            float nx;
            float ny;
            if (normOrient == 90) {
                nx = (srcH - 1f) - y;
                ny = x;
            } else if (normOrient == 180) {
                nx = (srcW - 1f) - x;
                ny = (srcH - 1f) - y;
            } else if (normOrient == 270) {
                nx = y;
                ny = (srcW - 1f) - x;
            } else {
                nx = x;
                ny = y;
            }
            if (isFront) {
                nx = (upW - 1f) - nx;
            }
            if (nx < minX) minX = nx;
            if (nx > maxX) maxX = nx;
            if (ny < minY) minY = ny;
            if (ny > maxY) maxY = ny;
        }
        RectF mapped = new RectF(minX, minY, maxX, maxY);
        clampRect(mapped, upW, upH);
        return mapped;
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

    private void showMultiBarcodeSelection(
            Bitmap displayBitmap,
            List<MultiBarcodeOverlayView.DetectedBarcodeItem> items) {
        if (displayBitmap == null || displayBitmap.isRecycled() || items == null || items.isEmpty()) {
            return;
        }

        if (multiDisplayBitmap != null && multiDisplayBitmap != displayBitmap && !multiDisplayBitmap.isRecycled()) {
            if (multiOverlayView != null) {
                multiOverlayView.setData(null, null);
            }
            multiDisplayBitmap.recycle();
        }
        multiDisplayBitmap = displayBitmap;
        currentMultiItems.clear();
        currentMultiItems.addAll(items);

        multiSelectionShown = true;
        resultShown = false;
        openedFromMultiSelection = false;
        launchedExternalUrl = false;

        stopPreviewOnly();

        try {
            surfaceView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Exception ignored) {}

        if (tvQrMultiTitle != null) {
            tvQrMultiTitle.setText("تم اكتشاف " + items.size() + " رموز باركود — اختر الرمز المطلوب");
        }
        if (btnQrMultiRetry != null) {
            btnQrMultiRetry.setText(galleryMode ? "اختيار صورة أخرى" : "مسح لقطة جديدة بالكاميرا");
        }
        if (multiOverlayView != null) {
            multiOverlayView.setData(displayBitmap, items);
        }
        populateMultiBarcodeChips(items);

        if (galleryPanel != null) galleryPanel.setVisibility(View.GONE);
        if (galleryLoading != null) galleryLoading.setVisibility(View.GONE);
        if (guideOverlay != null) guideOverlay.setVisibility(View.GONE);
        if (tvQrHint != null) tvQrHint.setVisibility(View.GONE);
        if (resultOverlay != null) resultOverlay.setVisibility(View.GONE);
        if (multiOverlay != null) multiOverlay.setVisibility(View.VISIBLE);
    }

    private void populateMultiBarcodeChips(List<MultiBarcodeOverlayView.DetectedBarcodeItem> items) {
        if (layoutQrMultiChips == null) return;
        layoutQrMultiChips.removeAllViews();

        float density = getResources().getDisplayMetrics().density;
        int marginPx = Math.round(4f * density);
        int padHPx = Math.round(14f * density);
        int heightPx = Math.round(36f * density);

        for (final MultiBarcodeOverlayView.DetectedBarcodeItem item : items) {
            Button chip = new Button(this);
            chip.setText(item.number + " • " + item.formatLabel);
            chip.setTextColor(Color.WHITE);
            chip.setTextSize(12f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setAllCaps(false);
            chip.setBackgroundResource(R.drawable.bg_qr_flash_btn);
            chip.setPadding(padHPx, 0, padHPx, 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, heightPx);
            lp.setMargins(marginPx, 0, marginPx, 0);
            chip.setLayoutParams(lp);

            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    onCodeDecoded(item.result, true);
                }
            });
            layoutQrMultiChips.addView(chip);
        }
    }

    private void reopenMultiSelectionScreen() {
        if (currentMultiItems.isEmpty() || multiDisplayBitmap == null || multiDisplayBitmap.isRecycled()) {
            resumeScanning();
            return;
        }
        resultShown = false;
        multiSelectionShown = true;
        if (resultOverlay != null) {
            resultOverlay.setVisibility(View.GONE);
        }
        if (multiOverlay != null) {
            multiOverlay.setVisibility(View.VISIBLE);
        }
    }

    private void clearMultiDisplayState() {
        if (multiOverlayView != null) {
            multiOverlayView.setData(null, null);
        }
        if (layoutQrMultiChips != null) {
            layoutQrMultiChips.removeAllViews();
        }
        currentMultiItems.clear();
        if (multiDisplayBitmap != null) {
            if (!multiDisplayBitmap.isRecycled()) {
                multiDisplayBitmap.recycle();
            }
            multiDisplayBitmap = null;
        }
    }

    private void onCodeDecoded(Result result, boolean fromMultiSelection) {
        if (resultShown || result == null || result.getText() == null) return;
        String text = result.getText().trim();
        if (text.isEmpty()) return;

        resultShown = true;
        openedFromMultiSelection = fromMultiSelection;
        if (fromMultiSelection) {
            multiSelectionShown = false;
        }
        lastDecodedText = text;

        stopPreviewOnly();

        try {
            surfaceView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Exception ignored) {}

        UrlEvaluation urlEval = evaluateUrlContent(text);
        detectedUrl = urlEval.validUrl;

        // الحالة 1 و 2: رابط صالح -> يُفتح مباشرة عبر ACTION_VIEW بدون شاشة نتيجة وسيطة
        // مع الحفاظ على الرابط الأصلي كاملاً دون تعديل أو مواقع وسيطة.
        if (urlEval.validUrl != null) {
            if (openUrlDirectly(urlEval.validUrl, result.getBarcodeFormat(), text, fromMultiSelection)) {
                return;
            }
            // إذا تعذر الفتح لعدم وجود متصفح/تطبيق، نعرض البطاقة كبديل آمن دون تعطل
            return;
        }

        // الحالة 4: محاولة رابط غير صالح -> لا نفتح المتصفح ونعرض رسالة مناسبة بوضوح دون تعطل
        if (urlEval.isInvalidUrlAttempt) {
            Toast.makeText(this, "الرابط الموجود في الباركود غير صالح ولا يمكن فتحه", Toast.LENGTH_LONG).show();
            showDecodedResultCard(result.getBarcodeFormat(), text, true, fromMultiSelection);
            return;
        }

        // الحالة 3: محتوى نصي أو رقمي -> يعرض داخل التطبيق مع زر نسخ واضح
        showDecodedResultCard(result.getBarcodeFormat(), text, false, fromMultiSelection);
    }

    private boolean openUrlDirectly(String url, BarcodeFormat format, String rawText, boolean fromMultiSelection) {
        try {
            launchedExternalUrl = true;
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            launchedExternalUrl = false;
            Toast.makeText(this, "لا يوجد متصفح أو تطبيق متاح لفتح هذا الرابط", Toast.LENGTH_LONG).show();
            showDecodedResultCard(format, rawText, false, fromMultiSelection);
            return false;
        } catch (Exception e) {
            launchedExternalUrl = false;
            Toast.makeText(this, "تعذر فتح الرابط: " + e.getMessage(), Toast.LENGTH_LONG).show();
            showDecodedResultCard(format, rawText, false, fromMultiSelection);
            return false;
        }
    }

    private void showDecodedResultCard(
            BarcodeFormat format,
            String text,
            boolean invalidUrlWarning,
            boolean fromMultiSelection) {
        tvQrKind.setText(invalidUrlWarning
            ? formatBadgeName(format) + " • رابط غير صالح"
            : classifyCodeResult(format, text));
        tvQrResultText.setText(text);
        btnCopy.setText("نسخ");
        btnRescan.setText(galleryMode ? "اختيار صورة أخرى" : "مسح جديد");

        if (btnOpenUrl != null) {
            btnOpenUrl.setVisibility(detectedUrl != null ? View.VISIBLE : View.GONE);
        }
        if (btnQrBackToMulti != null) {
            boolean canReturnToMulti = fromMultiSelection
                && !currentMultiItems.isEmpty()
                && multiDisplayBitmap != null
                && !multiDisplayBitmap.isRecycled();
            btnQrBackToMulti.setVisibility(canReturnToMulti ? View.VISIBLE : View.GONE);
        }
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.GONE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.GONE);
        }
        if (multiOverlay != null) {
            multiOverlay.setVisibility(View.GONE);
        }
        resultOverlay.setVisibility(View.VISIBLE);
        if (tvQrHint != null) {
            tvQrHint.setVisibility(View.GONE);
        }
    }

    private String shortFormatLabel(BarcodeFormat format) {
        if (format == null || format == BarcodeFormat.QR_CODE) {
            return "QR Code";
        }
        switch (format) {
            case EAN_13: return "EAN-13";
            case EAN_8: return "EAN-8";
            case UPC_A: return "UPC-A";
            case UPC_E: return "UPC-E";
            case CODE_128: return "Code 128";
            case CODE_39: return "Code 39";
            case CODE_93: return "Code 93";
            case ITF: return "ITF";
            case CODABAR: return "Codabar";
            default: return format.name();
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

    private String classifyCodeResult(BarcodeFormat format, String text) {
        String badge = formatBadgeName(format);
        String lower = text.toLowerCase(Locale.US);
        if (evaluateUrlContent(text).validUrl != null) {
            return badge + " • رابط مباشر";
        } else if (lower.startsWith("wifi:")) {
            return badge + " • شبكة واي فاي";
        } else if (lower.startsWith("begin:vcard") || lower.startsWith("mecard:")) {
            return badge + " • جهة اتصال";
        } else if (text.matches("\\d{6,20}")) {
            return badge + " • رقم مرجعي / تسلسلي";
        }
        return badge + " • نص / بيانات";
    }

    private UrlEvaluation evaluateUrlContent(String rawText) {
        if (rawText == null) {
            return new UrlEvaluation(null, false);
        }
        String trimmed = rawText.trim();
        if (trimmed.isEmpty()) {
            return new UrlEvaluation(null, false);
        }
        String lower = trimmed.toLowerCase(Locale.US);
        boolean startsLikeUrl = lower.startsWith("http://")
            || lower.startsWith("https://")
            || lower.startsWith("www.")
            || lower.startsWith("http:/")
            || lower.startsWith("https:/");

        if (startsLikeUrl) {
            if (containsWhitespace(trimmed)) {
                return new UrlEvaluation(null, true);
            }
            if ((lower.startsWith("http:/") && !lower.startsWith("http://"))
                    || (lower.startsWith("https:/") && !lower.startsWith("https://"))) {
                return new UrlEvaluation(null, true);
            }
            String candidate = lower.startsWith("www.") ? ("https://" + trimmed) : trimmed;
            if (isValidWebUrl(candidate)) {
                return new UrlEvaluation(candidate, false);
            }
            return new UrlEvaluation(null, true);
        }

        Matcher m = EMBEDDED_URL_PATTERN.matcher(trimmed);
        if (m.find()) {
            String token = m.group(1);
            if (token != null && !token.isEmpty()) {
                String candidate = token.toLowerCase(Locale.US).startsWith("www.")
                    ? ("https://" + token)
                    : token;
                if (isValidWebUrl(candidate)) {
                    return new UrlEvaluation(candidate, false);
                }
                return new UrlEvaluation(null, true);
            }
        }
        return new UrlEvaluation(null, false);
    }

    private boolean containsWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean isValidWebUrl(String candidate) {
        if (candidate == null || candidate.isEmpty()) return false;
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            if (c <= 0x20 || c == 0x7F) {
                return false;
            }
        }
        try {
            Uri uri = Uri.parse(candidate);
            String scheme = uri.getScheme();
            String authority = uri.getAuthority();
            String host = uri.getHost();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                return false;
            }
            if (authority == null || authority.isEmpty() || host == null || host.length() < 3) {
                return false;
            }
            if (!host.contains(".") || host.startsWith(".") || host.endsWith(".") || host.contains("..")) {
                return false;
            }
            for (int i = 0; i < host.length(); i++) {
                char c = host.charAt(i);
                if (c == '<' || c == '>' || c == '"' || c == '{' || c == '}' || c == '|'
                        || c == '\\' || c == '^' || c == '`' || c == '?' || c == '#' || c == '/') {
                    return false;
                }
            }
            String[] labels = host.split("\\.", -1);
            if (labels.length < 2) {
                return false;
            }
            for (String label : labels) {
                if (label.isEmpty()) {
                    return false;
                }
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void openDetectedUrl() {
        if (detectedUrl == null || detectedUrl.isEmpty()) return;
        try {
            launchedExternalUrl = true;
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(detectedUrl));
            startActivity(intent);
        } catch (Exception e) {
            launchedExternalUrl = false;
            Toast.makeText(this, "تعذر فتح الرابط: " + e.getMessage(), Toast.LENGTH_SHORT).show();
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
                            btnCopy.setText("نسخ");
                        }
                    }
                }, 1500);
            }
        } catch (Exception e) {
            Toast.makeText(this, "تعذر النسخ: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void resumeScanning() {
        resultShown = false;
        multiSelectionShown = false;
        openedFromMultiSelection = false;
        launchedExternalUrl = false;
        lastDecodedText = "";
        detectedUrl = null;
        clearMultiDisplayState();
        if (multiOverlay != null) {
            multiOverlay.setVisibility(View.GONE);
        }
        if (resultOverlay != null) {
            resultOverlay.setVisibility(View.GONE);
        }
        if (galleryMode) {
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
