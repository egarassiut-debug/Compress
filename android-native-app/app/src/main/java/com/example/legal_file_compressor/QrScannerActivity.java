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
import android.graphics.Matrix;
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
import java.util.Arrays;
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
 * يدعم QR Code والباركود الخطي باستخدام ZXing MultiFormatReader.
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
    private static final Pattern URL_PATTERN =
        Pattern.compile("((?:https?://|www\\.)[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)", Pattern.CASE_INSENSITIVE);

    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private View guideOverlay;
    private View permissionPanel;
    private View galleryPanel;
    private View galleryLoading;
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

    private Camera camera;
    private int cameraId = -1;
    private boolean surfaceReady = false;
    private boolean flashEnabled = false;
    private boolean galleryMode = false;
    private volatile boolean resultShown = false;
    private long lastDecodeTimeMs = 0L;
    private String lastDecodedText = "";
    private String detectedUrl = null;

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
                if (!galleryMode) {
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
                processGalleryImageUri(data.getData());
            } else if (galleryMode && !resultShown) {
                showGalleryPromptPanel(false);
            }
        }
    }

    private void processGalleryImageUri(final Uri imageUri) {
        if (imageUri == null || decodeExecutor == null || decodeExecutor.isShutdown()) {
            return;
        }
        resultShown = false;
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
                Result decoded = null;
                boolean decodeFailedError = false;
                try {
                    decoded = decodeCodeFromImageUri(imageUri);
                } catch (Exception e) {
                    decodeFailedError = true;
                }
                final Result finalDecoded = decoded;
                final boolean hadIoError = decodeFailedError;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (galleryLoading != null) {
                            galleryLoading.setVisibility(View.GONE);
                        }
                        if (finalDecoded != null
                                && finalDecoded.getText() != null
                                && !finalDecoded.getText().trim().isEmpty()) {
                            onCodeDecoded(finalDecoded);
                        } else {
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

    private Result decodeCodeFromImageUri(Uri uri) throws Exception {
        Bitmap oriented = loadOrientedBitmapFromUri(uri);
        if (oriented == null) {
            throw new Exception("Unable to decode image");
        }
        try {
            return decodeCodeFromBitmap(oriented);
        } finally {
            if (!oriented.isRecycled()) {
                oriented.recycle();
            }
        }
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

    private Result decodeCodeFromBitmap(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return null;

        // 1. المحاولة المباشرة بالاتجاه الصحيح للصورة (QR والباركود الأفقي)
        Result result = decodeSingleBitmapPass(bitmap);
        if (result != null) return result;

        // 2. المحاولة بعد تدوير 90 درجة (لاكتشاف الباركود الخطي الرأسي)
        Bitmap rot90 = rotateBitmap(bitmap, 90f);
        if (rot90 != null) {
            try {
                result = decodeSingleBitmapPass(rot90);
                if (result != null) return result;
            } finally {
                if (rot90 != bitmap && !rot90.isRecycled()) {
                    rot90.recycle();
                }
            }
        }

        // 3. تقليل الحجم كخيار احتياطي لتنعيم تشويش الكاميرا أو تصوير الشاشة في الصور الكبيرة
        int maxDim = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (maxDim > 960) {
            float scale = 840f / maxDim;
            int targetW = Math.max(120, Math.round(bitmap.getWidth() * scale));
            int targetH = Math.max(120, Math.round(bitmap.getHeight() * scale));
            Bitmap scaled = null;
            Bitmap scaledRot = null;
            try {
                scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true);
                result = decodeSingleBitmapPass(scaled);
                if (result != null) return result;

                scaledRot = rotateBitmap(scaled, 90f);
                if (scaledRot != null) {
                    result = decodeSingleBitmapPass(scaledRot);
                    if (result != null) return result;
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

        return null;
    }

    private Result decodeSingleBitmapPass(Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return null;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) return null;

        int[] pixels = new int[w * h];
        bmp.getPixels(pixels, 0, w, 0, 0, w, h);
        RGBLuminanceSource source = new RGBLuminanceSource(w, h, pixels);

        Result result = tryDecodeSource(source);
        if (result != null) return result;

        // تجربة اللونية المعكوسة (لرموز QR فاتحة على خلفية داكنة)
        result = tryDecodeSource(source.invert());
        if (result != null) return result;

        // تجربة المنطقة المركزية إذا كانت الصورة كبيرة ومليئة بنصوص محيطة
        if (source.isCropSupported() && w > 320 && h > 320) {
            int cw = Math.round(w * 0.65f);
            int ch = Math.round(h * 0.65f);
            int cx = (w - cw) / 2;
            int cy = (h - ch) / 2;
            result = tryDecodeSource(source.crop(cx, cy, cw, ch));
            if (result != null) return result;
        }
        return null;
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
                if (!galleryMode && surfaceReady) {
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
    protected void onDestroy() {
        releaseCamera();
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
        if (galleryMode) return;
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
        if (camera == null || holder == null || galleryMode) return;
        try {
            camera.setPreviewDisplay(holder);
            camera.startPreview();
            camera.setPreviewCallback(previewCallback);
        } catch (Exception ignored) {}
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
            if (galleryMode || resultShown || data == null || cam == null || decodeExecutor == null || decodeExecutor.isShutdown()) {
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
                        final Result decoded = decodeCodeFromNv21(data, w, h);
                        if (decoded != null && decoded.getText() != null && !decoded.getText().trim().isEmpty() && !resultShown && !galleryMode) {
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    onCodeDecoded(decoded);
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

    private Result decodeCodeFromNv21(byte[] nv21, int srcW, int srcH) {
        if (nv21 == null || srcW <= 0 || srcH <= 0 || nv21.length < srcW * srcH) {
            return null;
        }

        // 1. فحص المنطقة المركزية بالوضع الأفقي المعتاد (يدعم QR والباركود الخطي)
        int cropW = Math.max(180, Math.round(srcW * 0.85f));
        int cropH = Math.max(160, Math.round(srcH * 0.78f));
        int left = Math.max(0, (srcW - cropW) / 2);
        int top = Math.max(0, (srcH - cropH) / 2);

        PlanarYUVLuminanceSource centerSrc = new PlanarYUVLuminanceSource(
            nv21, srcW, srcH, left, top, cropW, cropH, false);
        Result result = tryDecodeSource(centerSrc);

        // 2. فحص نفس المنطقة المركزية بعد تدوير 90 درجة لالتقاط الباركود الخطي في الوضع الرأسي للهاتف
        if (result == null) {
            byte[] rotatedY = rotateCropY90(nv21, srcW, left, top, cropW, cropH);
            if (rotatedY != null) {
                PlanarYUVLuminanceSource rotatedSrc = new PlanarYUVLuminanceSource(
                    rotatedY, cropH, cropW, 0, 0, cropH, cropW, false);
                result = tryDecodeSource(rotatedSrc);
            }
        }

        // 3. فحص الإطار الكامل كخيار احتياطي
        if (result == null) {
            PlanarYUVLuminanceSource fullSrc = new PlanarYUVLuminanceSource(
                nv21, srcW, srcH, 0, 0, srcW, srcH, false);
            result = tryDecodeSource(fullSrc);
        }

        return result;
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

    private Result tryDecodeSource(LuminanceSource source) {
        if (source == null || multiFormatReader == null) return null;
        try {
            return multiFormatReader.decodeWithState(new BinaryBitmap(new HybridBinarizer(source)));
        } catch (Exception ignored) {
        } finally {
            multiFormatReader.reset();
        }
        try {
            return multiFormatReader.decodeWithState(new BinaryBitmap(new GlobalHistogramBinarizer(source)));
        } catch (Exception ignored) {
        } finally {
            multiFormatReader.reset();
        }
        return null;
    }

    private void onCodeDecoded(Result result) {
        if (resultShown || result == null || result.getText() == null) return;
        String text = result.getText().trim();
        if (text.isEmpty()) return;

        resultShown = true;
        lastDecodedText = text;
        detectedUrl = extractValidUrl(text);

        if (camera != null) {
            try { camera.setPreviewCallback(null); } catch (Exception ignored) {}
            try { camera.stopPreview(); } catch (Exception ignored) {}
        }

        try {
            surfaceView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Exception ignored) {}

        tvQrKind.setText(classifyCodeResult(result.getBarcodeFormat(), text));
        tvQrResultText.setText(text);
        btnCopy.setText("نسخ");
        btnRescan.setText(galleryMode ? "اختيار صورة أخرى" : "مسح جديد");
        if (btnOpenUrl != null) {
            btnOpenUrl.setVisibility(detectedUrl != null ? View.VISIBLE : View.GONE);
        }
        if (galleryPanel != null) {
            galleryPanel.setVisibility(View.GONE);
        }
        if (galleryLoading != null) {
            galleryLoading.setVisibility(View.GONE);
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

    private String classifyCodeResult(BarcodeFormat format, String text) {
        String badge = formatBadgeName(format);
        String lower = text.toLowerCase(Locale.US);
        if (extractValidUrl(text) != null) {
            return badge + " • رابط إلكتروني";
        } else if (lower.startsWith("wifi:")) {
            return badge + " • شبكة واي فاي";
        } else if (lower.startsWith("begin:vcard") || lower.startsWith("mecard:")) {
            return badge + " • جهة اتصال";
        } else if (text.matches("\\d{6,20}")) {
            return badge + " • رقم مرجعي / تسلسلي";
        }
        return badge + " • نص / بيانات";
    }

    private String extractValidUrl(String text) {
        if (text == null) return null;
        Matcher m = URL_PATTERN.matcher(text.trim());
        if (!m.find()) return null;
        String candidate = m.group(1);
        if (candidate == null || candidate.isEmpty()) return null;
        String lower = candidate.toLowerCase(Locale.US);
        if (lower.startsWith("www.")) {
            candidate = "https://" + candidate;
        }
        try {
            Uri uri = Uri.parse(candidate);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                && host != null && host.contains(".")) {
                return candidate;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void openDetectedUrl() {
        if (detectedUrl == null || detectedUrl.isEmpty()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(detectedUrl));
            startActivity(intent);
        } catch (Exception e) {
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
        lastDecodedText = "";
        detectedUrl = null;
        resultOverlay.setVisibility(View.GONE);
        if (galleryMode) {
            showGalleryPromptPanel(false);
            openGalleryImagePicker();
            return;
        }
        if (tvQrHint != null) {
            tvQrHint.setVisibility(View.VISIBLE);
        }
        if (hasCameraPermission() && surfaceReady) {
            openCameraAndStartPreview();
        }
    }
}
