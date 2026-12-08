package com.example.legal_file_compressor;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import com.google.zxing.Result;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;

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
 * الخدمة الرابعة: قارئ الباركود وQR Code (يدعم QR Code والباركود الخطي التقليدي).
 * يعمل محلياً 100% أوفلاين باستخدام ZXing MultiFormatReader الخفيف والمستقر.
 */
@SuppressWarnings("deprecation")
public class QrScannerActivity extends Activity implements SurfaceHolder.Callback {

    private static final int REQ_CAMERA_PERMISSION = 401;
    private static final long DECODE_INTERVAL_MS = 120L;
    private static final Pattern URL_PATTERN =
        Pattern.compile("((?:https?://|www\\.)[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)", Pattern.CASE_INSENSITIVE);

    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private View permissionPanel;
    private View resultOverlay;
    private TextView tvQrKind;
    private TextView tvQrResultText;
    private TextView tvQrHint;
    private Button btnBack;
    private Button btnFlash;
    private Button btnGrantPerm;
    private Button btnOpenUrl;
    private Button btnCopy;
    private Button btnRescan;

    private Camera camera;
    private int cameraId = -1;
    private boolean surfaceReady = false;
    private boolean flashEnabled = false;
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

        surfaceView = (SurfaceView) findViewById(R.id.qr_surface_view);
        permissionPanel = findViewById(R.id.qr_permission_panel);
        resultOverlay = findViewById(R.id.qr_result_overlay);
        tvQrKind = (TextView) findViewById(R.id.tv_qr_kind);
        tvQrResultText = (TextView) findViewById(R.id.tv_qr_result_text);
        tvQrHint = (TextView) findViewById(R.id.tv_qr_hint);
        btnBack = (Button) findViewById(R.id.btn_qr_back);
        btnFlash = (Button) findViewById(R.id.btn_qr_flash);
        btnGrantPerm = (Button) findViewById(R.id.btn_qr_grant_perm);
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
                triggerAutoFocus();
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

        if (!hasCameraPermission()) {
            showPermissionPanel(true);
            requestCameraPermission();
        } else {
            showPermissionPanel(false);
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
                if (surfaceReady) {
                    openCameraAndStartPreview();
                }
            } else {
                showPermissionPanel(true);
                Toast.makeText(this, "إذن الكاميرا مطلوب لقراءة الباركود وQR Code", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasCameraPermission() && surfaceReady && !resultShown) {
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
        if (hasCameraPermission() && !resultShown) {
            openCameraAndStartPreview();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (camera != null && holder.getSurface() != null && !resultShown) {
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
        if (camera == null || holder == null) return;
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
        if (camera == null || resultShown) return;
        try {
            camera.autoFocus(null);
        } catch (Exception ignored) {}
    }

    private void toggleFlash() {
        if (camera == null) return;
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
            if (resultShown || data == null || cam == null || decodeExecutor == null || decodeExecutor.isShutdown()) {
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
                        if (decoded != null && decoded.getText() != null && !decoded.getText().trim().isEmpty() && !resultShown) {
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
        if (btnOpenUrl != null) {
            btnOpenUrl.setVisibility(detectedUrl != null ? View.VISIBLE : View.GONE);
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
        if (btnOpenUrl != null) {
            btnOpenUrl.setVisibility(View.GONE);
        }
        if (tvQrHint != null) {
            tvQrHint.setVisibility(View.VISIBLE);
        }
        if (hasCameraPermission() && surfaceReady) {
            openCameraAndStartPreview();
        }
    }
}
