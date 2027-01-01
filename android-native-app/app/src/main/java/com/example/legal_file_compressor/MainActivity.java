package com.example.legal_file_compressor;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.StrictMode;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_PICK_IMAGE = 101;
    private static final int REQ_PICK_PDF = 102;
    private static final int REQ_MERGE_IMAGES = 103;
    private static final int REQ_CAPTURE_DOC = 104;
    private static final int REQ_CAMERA_PERMISSION = 201;

    // المعيار الموحد الجديد لمنصة النيابة العامة: أقل من 500 KB حصرياً للصور والـ PDF
    private static final int UNIFIED_TARGET_KB = 500;
    private static final int UNIFIED_STRICT_BYTES = 485 * 1024; // 485 KB (< 500 KB)
    // حد صارم خاص بخدمة تصوير المستندات (#5) لضمان خروج الملف أقل من 500 KB دائماً دون التأثير على الخدمة 1
    private static final int STRICT_DOC_MAX_BYTES = 495 * 1024;
    private static final String KEY_PENDING_CAMERA_URI = "pending_camera_uri";
    private static final String KEY_PENDING_CAMERA_PATH = "pending_camera_path";
    private static final String KEY_CAPTURED_DOC_PATHS = "captured_doc_paths";

    private TextView tvStatus;
    private View btnCompressImage;
    private View btnCompressPdf;
    private View btnMergePdf;
    private View btnQrScanner;
    private View btnCaptureDocument;
    private Button btnShareAppHeader;
    private View cardPortals;
    private Uri pendingCameraUri;
    private String pendingCameraTempPath;
    private final ArrayList<String> capturedDocPaths = new ArrayList<String>();
    private Dialog activeDocReviewDialog;
    private View btnEditTargetImage;
    private View btnEditTargetPdf;
    private View btnEditTargetMerge;
    private TextView tvTargetImageBadge;
    private TextView tvTargetPdfBadge;
    private TextView tvTargetMergeBadge;

    // عناصر مربع حوار تأكيد الحفظ المركزي (3 ثوانٍ تلقائياً مع إغلاق يدوي × وتعديل الاسم وفتح الملف)
    private View layoutSaveDialogOverlay;
    private TextView tvDialogLocation;
    private TextView tvDialogSize;
    private View layoutDialogFilenameRow;
    private TextView tvDialogFilename;
    private ImageButton btnDialogEditName;
    private View layoutDialogRenameRow;
    private EditText etDialogFilename;
    private TextView tvDialogExt;
    private TextView tvDialogBatchHint;
    private Button btnDialogSaveName;
    private TextView btnDialogClose;
    private Button btnDialogOpen;
    private File lastSavedFile;
    private Uri lastSavedUri;
    private String lastSavedMime;
    private final ArrayList<SavedResult> currentDialogResults = new ArrayList<SavedResult>();
    private String currentDialogExt = ".pdf";
    private boolean isEditingDialogFilename = false;
    private int activeDialogToken = 0;
    private final Handler toastHandler = new Handler(Looper.getMainLooper());
    private Runnable hideToastRunnable;

    // قائمة الـ 10 مواقع القضائية الرسمية مرقمة بوضوح من 1 إلى 10 بنفس الترتيب والروابط
    private final String[] portalTitles = {
        "بوابة النيابة العامة",
        "محكمة الأسرة",
        "منصة مصر الرقمية",
        "بوابة وزارة العدل",
        "محكمة النقض المصرية",
        "مجلس الدولة المصري",
        "المحكمة الدستورية العليا",
        "نقابة المحامين المصرية",
        "الشهر العقاري والتوثيق",
        "نيابات المرور الإلكترونية"
    };

    private final String[] portalDescs = {
        "خدمات العرائض والجنائي",
        "دعاوى الأسرة والولاية على المال",
        "التوثيق والتوكيلات",
        "إقامة الدعاوى والاستعلام",
        "الطعون والأحكام",
        "محاكم القضاء الإداري",
        "الأحكام الدستورية",
        "الخدمات النقابية",
        "حجز المواعيد والمعاملات",
        "تظلمات المخالفات"
    };

    private final int[] portalIcons = {
        R.drawable.ic_portal_gavel,
        R.drawable.ic_portal_family,
        R.drawable.ic_portal_doc,
        R.drawable.ic_portal_scale,
        R.drawable.ic_portal_court,
        R.drawable.ic_portal_scroll,
        R.drawable.ic_portal_court,
        R.drawable.ic_portal_award,
        R.drawable.ic_portal_notary,
        R.drawable.ic_portal_car
    };

    private final String[] portalBadgeColors = {
        "#2B5B84",
        "#1D5F75",
        "#B85A2A",
        "#2B5B84",
        "#5E467A",
        "#2E7457",
        "#5E467A",
        "#2B5B84",
        "#1D5F75",
        "#B85A2A"
    };

    private final String[] portalUrls = {
        "https://ppo.gov.eg/",
        "https://ppo.gov.eg/",
        "https://digital.gov.eg/",
        "https://moj.gov.eg/",
        "https://cc.gov.eg/",
        "https://ecs.gov.eg/",
        "https://hccourt.gov.eg/",
        "https://egyls.com/",
        "https://rso.gov.eg/",
        "https://ppo.gov.eg/"
    };

    private static class SavedResult {
        File file;
        Uri contentUri;
        long sizeBytes;
        String displayName;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // السماح بفتح الملفات عبر زر [فتح] على أندرويد 7+ بسلاسة دون FileUriExposedException
        try {
            StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().build());
        } catch (Throwable ignored) {}

        setContentView(R.layout.activity_main);

        tvStatus = (TextView) findViewById(R.id.tv_status);
        btnCompressImage = findViewById(R.id.btn_compress_image);
        btnCompressPdf = findViewById(R.id.btn_compress_pdf);
        btnMergePdf = findViewById(R.id.btn_merge_pdf);
        btnQrScanner = findViewById(R.id.btn_qr_scanner);
        btnCaptureDocument = findViewById(R.id.btn_capture_document);
        View btnQrQuickCamera = findViewById(R.id.btn_qr_quick_camera);
        View btnQrQuickGallery = findViewById(R.id.btn_qr_quick_gallery);
        btnShareAppHeader = (Button) findViewById(R.id.btn_share_app_header);
        cardPortals = findViewById(R.id.card_portals);

        if (savedInstanceState != null) {
            String savedUriStr = savedInstanceState.getString(KEY_PENDING_CAMERA_URI);
            if (savedUriStr != null && !savedUriStr.isEmpty()) {
                pendingCameraUri = Uri.parse(savedUriStr);
            }
            pendingCameraTempPath = savedInstanceState.getString(KEY_PENDING_CAMERA_PATH);
            ArrayList<String> savedDocs = savedInstanceState.getStringArrayList(KEY_CAPTURED_DOC_PATHS);
            if (savedDocs != null) {
                capturedDocPaths.clear();
                for (String p : savedDocs) {
                    if (p != null && new File(p).exists()) {
                        capturedDocPaths.add(p);
                    }
                }
            }
        }
        btnEditTargetImage = findViewById(R.id.btn_edit_target_image);
        btnEditTargetPdf = findViewById(R.id.btn_edit_target_pdf);
        btnEditTargetMerge = findViewById(R.id.btn_edit_target_merge);
        tvTargetImageBadge = (TextView) findViewById(R.id.tv_target_image_badge);
        tvTargetPdfBadge = (TextView) findViewById(R.id.tv_target_pdf_badge);
        tvTargetMergeBadge = (TextView) findViewById(R.id.tv_target_merge_badge);
        updateTargetSizeBadges();
        View tvBrandEmail = findViewById(R.id.tv_brand_email);
        View tvBrandContact = findViewById(R.id.tv_brand_contact);

        // ربط مربع حوار تأكيد الحفظ المركزي
        layoutSaveDialogOverlay = findViewById(R.id.layout_save_dialog_overlay);
        tvDialogLocation = (TextView) findViewById(R.id.tv_dialog_location);
        tvDialogSize = (TextView) findViewById(R.id.tv_dialog_size);
        layoutDialogFilenameRow = findViewById(R.id.layout_dialog_filename_row);
        tvDialogFilename = (TextView) findViewById(R.id.tv_dialog_filename);
        btnDialogEditName = (ImageButton) findViewById(R.id.btn_dialog_edit_name);
        layoutDialogRenameRow = findViewById(R.id.layout_dialog_rename_row);
        etDialogFilename = (EditText) findViewById(R.id.et_dialog_filename);
        tvDialogExt = (TextView) findViewById(R.id.tv_dialog_ext);
        tvDialogBatchHint = (TextView) findViewById(R.id.tv_dialog_batch_hint);
        btnDialogSaveName = (Button) findViewById(R.id.btn_dialog_save_name);
        btnDialogClose = (TextView) findViewById(R.id.btn_dialog_close);
        btnDialogOpen = (Button) findViewById(R.id.btn_dialog_open);

        requestAppPermissions();
        migrateLegacyManzomaLawyerFolderAsync();

        // 1. تصغير حجم الصور (صورة أو أكثر دفعة واحدة في الأمر الواحد < 500 KB)
        btnCompressImage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("image/*");
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                startActivityForResult(Intent.createChooser(intent, "اختر صورة أو أكثر لضغطها (< " + getTargetImageKb() + " KB)"), REQ_PICK_IMAGE);
            }
        });

        // 2. تصغير حجم ملف PDF مع حفظ تلقائي فوري ورسالة 3 ثوانٍ
        btnCompressPdf.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("application/pdf");
                startActivityForResult(Intent.createChooser(intent, "اختر ملف PDF لتصغير حجمه (< " + getTargetPdfKb() + " KB)"), REQ_PICK_PDF);
            }
        });

        // 3. دمج الصور في ملف PDF واحد مع حفظ تلقائي فوري ورسالة 3 ثوانٍ
        btnMergePdf.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("image/*");
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                startActivityForResult(Intent.createChooser(intent, "اختر صور المستندات لدمجها في PDF (< " + getTargetPdfKb() + " KB)"), REQ_MERGE_IMAGES);
            }
        });

        // أزرار تعديل الحجم المستهدف (أيقونة القلم بجانب القيمة)
        if (btnEditTargetImage != null) {
            btnEditTargetImage.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEditTargetSizeDialog(true);
                }
            });
        }
        if (btnEditTargetPdf != null) {
            btnEditTargetPdf.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEditTargetSizeDialog(false);
                }
            });
        }
        if (btnEditTargetMerge != null) {
            btnEditTargetMerge.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEditTargetSizeDialog(false);
                }
            });
        }

        // زر مشاركة التطبيق العلوي الوحيد
        if (btnShareAppHeader != null) {
            btnShareAppHeader.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shareAppWithColleagues();
                }
            });
        }

        // 4. قراءة الباركود وQR Code (نافذة اختيار + زرّي تشغيل سريع: الكاميرا أو الاستوديو)
        if (btnQrQuickCamera != null) {
            btnQrQuickCamera.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent intent = new Intent(MainActivity.this, QrScannerActivity.class);
                    intent.putExtra(QrScannerActivity.EXTRA_START_MODE, QrScannerActivity.MODE_CAMERA);
                    startActivity(intent);
                }
            });
        }
        if (btnQrQuickGallery != null) {
            btnQrQuickGallery.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent intent = new Intent(MainActivity.this, QrScannerActivity.class);
                    intent.putExtra(QrScannerActivity.EXTRA_START_MODE, QrScannerActivity.MODE_GALLERY);
                    startActivity(intent);
                }
            });
        }
        if (btnQrScanner != null) {
            btnQrScanner.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showQrModeChooserDialog();
                }
            });
        }

        // 5. تصوير المستندات (صورة أو عدة صور متتالية) وضغطها تلقائياً إلى أقل من 500 KB أو دمجها في PDF
        if (btnCaptureDocument != null) {
            btnCaptureDocument.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    clearDocCaptureSession();
                    startDocumentCameraFlow();
                }
            });
        }

        // 6. المربع البنفسجي لروابط المواقع القضائية العشرة
        cardPortals.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPortalsDialog();
            }
        });

        // التذييل: فتح تطبيق البريد لمراسلة المطور عند الضغط على البريد أو عبارة التواصل
        View.OnClickListener contactClickListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDeveloperEmail();
            }
        };
        if (tvBrandEmail != null) {
            tvBrandEmail.setOnClickListener(contactClickListener);
        }
        if (tvBrandContact != null) {
            tvBrandContact.setOnClickListener(contactClickListener);
        }
    }

    private int getTargetImageKb() {
        int val = getSharedPreferences("manzoma_prefs", MODE_PRIVATE).getInt("manzoma_target_image_kb_v2", UNIFIED_TARGET_KB);
        return val > 0 ? val : UNIFIED_TARGET_KB;
    }

    private int getTargetPdfKb() {
        int val = getSharedPreferences("manzoma_prefs", MODE_PRIVATE).getInt("manzoma_target_pdf_kb", UNIFIED_TARGET_KB);
        return val > 0 ? val : UNIFIED_TARGET_KB;
    }

    private void setTargetImageKb(int kb) {
        getSharedPreferences("manzoma_prefs", MODE_PRIVATE)
            .edit()
            .putInt("manzoma_target_image_kb_v2", kb)
            .apply();
    }

    private void setTargetPdfKb(int kb) {
        getSharedPreferences("manzoma_prefs", MODE_PRIVATE)
            .edit()
            .putInt("manzoma_target_pdf_kb", kb)
            .apply();
    }

    private void resetTargetKb(boolean isImage) {
        getSharedPreferences("manzoma_prefs", MODE_PRIVATE)
            .edit()
            .remove(isImage ? "manzoma_target_image_kb_v2" : "manzoma_target_pdf_kb")
            .apply();
    }

    private int computeTargetBytes(int targetKb) {
        int safeKb = targetKb > 0 ? targetKb : UNIFIED_TARGET_KB;
        // عند القيمة الافتراضية 500 KB يعطي 485 KB بالضبط (496,640 بايت) مطابقاً لـ UNIFIED_STRICT_BYTES
        return Math.max(1024, Math.round(safeKb * 1024f * 0.97f));
    }

    private void updateTargetSizeBadges() {
        String imgLabel = getTargetImageKb() + " KB";
        String pdfLabel = getTargetPdfKb() + " KB";
        if (tvTargetImageBadge != null) {
            tvTargetImageBadge.setText(imgLabel);
        }
        if (tvTargetPdfBadge != null) {
            tvTargetPdfBadge.setText(pdfLabel);
        }
        if (tvTargetMergeBadge != null) {
            tvTargetMergeBadge.setText(pdfLabel);
        }
    }

    private void showEditTargetSizeDialog(final boolean isImage) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View root = LayoutInflater.from(this).inflate(R.layout.dialog_edit_target_kb, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int marginPx = Math.round(32 * getResources().getDisplayMetrics().density);
            dialog.getWindow().setLayout(Math.max(280, screenW - marginPx), WindowManager.LayoutParams.WRAP_CONTENT);
        }

        TextView tvTitle = (TextView) root.findViewById(R.id.tv_target_dialog_title);
        final EditText etInput = (EditText) root.findViewById(R.id.et_target_kb_input);
        final TextView tvError = (TextView) root.findViewById(R.id.tv_target_kb_error);
        TextView btnClose = (TextView) root.findViewById(R.id.btn_target_dialog_close);
        Button btnPreset300 = (Button) root.findViewById(R.id.btn_target_preset_300);
        Button btnPreset400 = (Button) root.findViewById(R.id.btn_target_preset_400);
        Button btnPreset500 = (Button) root.findViewById(R.id.btn_target_preset_500);
        Button btnSave = (Button) root.findViewById(R.id.btn_target_save);
        Button btnReset = (Button) root.findViewById(R.id.btn_target_reset);
        Button btnCancel = (Button) root.findViewById(R.id.btn_target_cancel);

        tvTitle.setText(isImage ? "تعديل حجم الصور المستهدف" : "تعديل حجم PDF المستهدف");
        String currentVal = String.valueOf(isImage ? getTargetImageKb() : getTargetPdfKb());
        etInput.setText(currentVal);
        etInput.setSelection(currentVal.length());

        View.OnClickListener presetListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int val = UNIFIED_TARGET_KB;
                if (v.getId() == R.id.btn_target_preset_300) val = 300;
                else if (v.getId() == R.id.btn_target_preset_400) val = 400;
                String s = String.valueOf(val);
                etInput.setText(s);
                etInput.setSelection(s.length());
                tvError.setVisibility(View.GONE);
            }
        };
        btnPreset300.setOnClickListener(presetListener);
        btnPreset400.setOnClickListener(presetListener);
        btnPreset500.setOnClickListener(presetListener);

        final Runnable saveAction = new Runnable() {
            @Override
            public void run() {
                String raw = etInput.getText() != null ? etInput.getText().toString().trim() : "";
                int parsed = -1;
                try {
                    parsed = Integer.parseInt(raw);
                } catch (Exception ignored) {}

                if (parsed <= 0) {
                    tvError.setText("يرجى إدخال رقم صحيح موجب أكبر من صفر (مثال: 350 أو 500)");
                    tvError.setVisibility(View.VISIBLE);
                    return;
                }

                if (isImage) {
                    setTargetImageKb(parsed);
                } else {
                    setTargetPdfKb(parsed);
                }
                updateTargetSizeBadges();
                Toast.makeText(
                    MainActivity.this,
                    isImage
                        ? "تم تعديل الحجم المستهدف للصور إلى " + parsed + " KB"
                        : "تم تعديل الحجم المستهدف لملفات PDF إلى " + parsed + " KB",
                    Toast.LENGTH_SHORT
                ).show();
                dialog.dismiss();
            }
        };

        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveAction.run();
            }
        });

        etInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    saveAction.run();
                    return true;
                }
                return false;
            }
        });

        btnReset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resetTargetKb(isImage);
                updateTargetSizeBadges();
                Toast.makeText(
                    MainActivity.this,
                    isImage
                        ? "تمت استعادة الحجم الافتراضي للصور (500 KB)"
                        : "تمت استعادة الحجم الافتراضي لملفات PDF (500 KB)",
                    Toast.LENGTH_SHORT
                ).show();
                dialog.dismiss();
            }
        });

        View.OnClickListener closeListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        };
        btnClose.setOnClickListener(closeListener);
        btnCancel.setOnClickListener(closeListener);

        dialog.show();
    }

    private void requestAppPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            ArrayList<String> perms = new ArrayList<String>();
            if (Build.VERSION.SDK_INT >= 33) {
                if (checkSelfPermission("android.permission.READ_MEDIA_IMAGES") != PackageManager.PERMISSION_GRANTED) {
                    perms.add("android.permission.READ_MEDIA_IMAGES");
                }
            } else {
                if (checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE") != PackageManager.PERMISSION_GRANTED) {
                    perms.add("android.permission.READ_EXTERNAL_STORAGE");
                }
                if (Build.VERSION.SDK_INT <= 29 &&
                    checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != PackageManager.PERMISSION_GRANTED) {
                    perms.add("android.permission.WRITE_EXTERNAL_STORAGE");
                }
            }
            if (perms.size() > 0) {
                requestPermissions(perms.toArray(new String[0]), 200);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (pendingCameraUri != null) {
            outState.putString(KEY_PENDING_CAMERA_URI, pendingCameraUri.toString());
        }
        if (pendingCameraTempPath != null) {
            outState.putString(KEY_PENDING_CAMERA_PATH, pendingCameraTempPath);
        }
        if (!capturedDocPaths.isEmpty()) {
            outState.putStringArrayList(KEY_CAPTURED_DOC_PATHS, new ArrayList<String>(capturedDocPaths));
        }
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (savedInstanceState != null) {
            String savedUriStr = savedInstanceState.getString(KEY_PENDING_CAMERA_URI);
            if (savedUriStr != null && !savedUriStr.isEmpty()) {
                pendingCameraUri = Uri.parse(savedUriStr);
            }
            pendingCameraTempPath = savedInstanceState.getString(KEY_PENDING_CAMERA_PATH);
            ArrayList<String> savedDocs = savedInstanceState.getStringArrayList(KEY_CAPTURED_DOC_PATHS);
            if (savedDocs != null) {
                capturedDocPaths.clear();
                for (String p : savedDocs) {
                    if (p != null && new File(p).exists()) {
                        capturedDocPaths.add(p);
                    }
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 200) {
            migrateLegacyManzomaLawyerFolderAsync();
        } else if (requestCode == REQ_CAMERA_PERMISSION) {
            boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                launchDocumentCameraIntent();
            } else {
                Toast.makeText(this, "يلزم السماح باستخدام الكاميرا لتصوير المستندات.", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ==================== 5. تصوير المستندات وضغطها تلقائياً إلى أقل من 500 KB ====================
    private void startDocumentCameraFlow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (checkSelfPermission("android.permission.CAMERA") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.CAMERA"}, REQ_CAMERA_PERMISSION);
                return;
            }
        }
        launchDocumentCameraIntent();
    }

    private void launchDocumentCameraIntent() {
        cleanupCameraOutput(pendingCameraUri, pendingCameraTempPath);
        pendingCameraUri = null;
        pendingCameraTempPath = null;

        try {
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            Uri outputUri = null;
            String tempName = "Daghta_cam_tmp_" + System.currentTimeMillis() + ".jpg";

            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, tempName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
                outputUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (outputUri != null) {
                    pendingCameraUri = outputUri;
                }
            } else {
                File cacheDir = getExternalCacheDir();
                if (cacheDir == null) {
                    cacheDir = getCacheDir();
                }
                if (cacheDir != null) {
                    if (!cacheDir.exists()) {
                        cacheDir.mkdirs();
                    }
                    File tempFile = new File(cacheDir, tempName);
                    pendingCameraTempPath = tempFile.getAbsolutePath();
                    outputUri = Uri.fromFile(tempFile);
                }
            }

            if (outputUri != null) {
                intent.putExtra(MediaStore.EXTRA_OUTPUT, outputUri);
                intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }

            startActivityForResult(intent, REQ_CAPTURE_DOC);
        } catch (android.content.ActivityNotFoundException e) {
            cleanupCameraOutput(pendingCameraUri, pendingCameraTempPath);
            pendingCameraUri = null;
            pendingCameraTempPath = null;
            Toast.makeText(this, "لم يتم العثور على تطبيق كاميرا متاح على الهاتف.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            cleanupCameraOutput(pendingCameraUri, pendingCameraTempPath);
            pendingCameraUri = null;
            pendingCameraTempPath = null;
            Toast.makeText(this, "تعذر فتح الكاميرا: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void cleanupCameraOutput(Uri tempUri, String tempPath) {
        if (tempUri != null) {
            try {
                getContentResolver().delete(tempUri, null, null);
            } catch (Exception ignored) {}
        }
        if (tempPath != null && !tempPath.isEmpty()) {
            try {
                File f = new File(tempPath);
                if (f.exists()) {
                    f.delete();
                }
            } catch (Exception ignored) {}
        }
    }

    // مشاركة التطبيق مع الزملاء عبر وسائل التواصل (الزر العلوي الوحيد)
    private void shareAppWithColleagues() {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "تطبيق «ضغطة» لتصغير حجم الصور والـ PDF للمنظومة القضائية");
        String shareBody = "زميلي العزيز المحامي ⚖️\n\n"
            + "إليك تطبيق «ضغطة» لضغط الصور والمستندات بحد أقصى موحد (< 500 KB) لمنصة النيابة العامة ومصر الرقمية.\n\n"
            + "• فتح فوري بدون تسجيل دخول وبدون إعلانات\n"
            + "• ضغط عدة صور دفعة واحدة لأقل من 500 KB وحفظها في المعرض مباشرة\n"
            + "• ضغط ودمج الـ PDF لأقل من 500 KB مع الحفاظ المطلق على الجودة والألوان والأختام\n\n"
            + "Al-Hawai Tech\n"
            + "alhawitech@gmail.com";
        shareIntent.putExtra(Intent.EXTRA_TEXT, shareBody);
        startActivity(Intent.createChooser(shareIntent, "مشاركة التطبيق مع الزملاء المحامين عبر:"));
    }

    private void openDeveloperEmail() {
        String email = getString(R.string.brand_email);
        String subject = "مراسلة مطور تطبيق ضغطة";
        Uri mailtoUri = Uri.parse("mailto:" + email + "?subject=" + Uri.encode(subject));
        Intent emailIntent = new Intent(Intent.ACTION_SENDTO);
        emailIntent.setData(mailtoUri);
        emailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{ email });
        emailIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
        try {
            startActivity(emailIntent);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(
                this,
                "لا يوجد تطبيق بريد إلكتروني مثبت على الهاتف (" + email + ")",
                Toast.LENGTH_LONG
            ).show();
        } catch (Exception e) {
            Toast.makeText(
                this,
                "تعذر فتح تطبيق البريد الإلكتروني: " + e.getMessage(),
                Toast.LENGTH_LONG
            ).show();
        }
    }

    private void showQrModeChooserDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View root = LayoutInflater.from(this).inflate(R.layout.dialog_qr_mode, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int marginPx = Math.round(32 * getResources().getDisplayMetrics().density);
            dialog.getWindow().setLayout(Math.max(280, screenW - marginPx), WindowManager.LayoutParams.WRAP_CONTENT);
        }

        View optCamera = root.findViewById(R.id.opt_qr_camera);
        View optGallery = root.findViewById(R.id.opt_qr_gallery);
        Button btnClose = (Button) root.findViewById(R.id.btn_qr_mode_close);

        optCamera.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                Intent intent = new Intent(MainActivity.this, QrScannerActivity.class);
                intent.putExtra(QrScannerActivity.EXTRA_START_MODE, QrScannerActivity.MODE_CAMERA);
                startActivity(intent);
            }
        });

        optGallery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                Intent intent = new Intent(MainActivity.this, QrScannerActivity.class);
                intent.putExtra(QrScannerActivity.EXTRA_START_MODE, QrScannerActivity.MODE_GALLERY);
                startActivity(intent);
            }
        });

        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        dialog.show();
    }

    private void showPortalsDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View root = LayoutInflater.from(this).inflate(R.layout.dialog_legal_portals, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int marginPx = Math.round(24 * getResources().getDisplayMetrics().density);
            dialog.getWindow().setLayout(Math.max(280, screenW - marginPx), WindowManager.LayoutParams.WRAP_CONTENT);
        }

        LinearLayout listContainer = (LinearLayout) root.findViewById(R.id.layout_portals_list);
        Button btnClose = (Button) root.findViewById(R.id.btn_portals_close);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (int i = 0; i < portalTitles.length; i++) {
            final int idx = i;
            View card = inflater.inflate(R.layout.item_legal_portal_card, listContainer, false);
            TextView tvNum = (TextView) card.findViewById(R.id.tv_portal_num);
            ImageView ivIcon = (ImageView) card.findViewById(R.id.iv_portal_icon);
            TextView tvTitle = (TextView) card.findViewById(R.id.tv_portal_title);
            TextView tvDesc = (TextView) card.findViewById(R.id.tv_portal_desc);

            tvNum.setText(String.valueOf(i + 1));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setShape(GradientDrawable.OVAL);
            badgeBg.setColor(Color.parseColor(portalBadgeColors[i]));
            tvNum.setBackground(badgeBg);

            ivIcon.setImageResource(portalIcons[i]);
            tvTitle.setText(portalTitles[i]);
            tvDesc.setText(portalDescs[i]);

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(portalUrls[idx]));
                        startActivity(intent);
                        dialog.dismiss();
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "تعذر فتح الموقع: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            });

            listContainer.addView(card);
        }

        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        dialog.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        // معالجة تصوير المستندات قبل فحص (data == null) لأن الكاميرا تعيد data = null غالباً مع EXTRA_OUTPUT
        if (requestCode == REQ_CAPTURE_DOC) {
            final Uri capturedUri = pendingCameraUri;
            final String capturedPath = pendingCameraTempPath;
            pendingCameraUri = null;
            pendingCameraTempPath = null;

            if (resultCode != RESULT_OK) {
                cleanupCameraOutput(capturedUri, capturedPath);
                // إذا كان المستخدم قد التقط صوراً قبل ذلك نعيد فتح شاشة المراجعة حتى لا تضيع صوره
                if (!capturedDocPaths.isEmpty()) {
                    showDocSessionReviewDialog();
                }
                return;
            }

            Bitmap fallbackThumb = null;
            if (data != null && data.getExtras() != null) {
                Object extraData = data.getExtras().get("data");
                if (extraData instanceof Bitmap) {
                    fallbackThumb = (Bitmap) extraData;
                }
            }
            final Bitmap finalFallbackThumb = fallbackThumb;

            tvStatus.setText("⏳ جاري إضافة الصورة إلى جلسة التصوير...");
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        byte[] rawBytes = null;
                        if (capturedUri != null) {
                            try {
                                rawBytes = readAllBytesFromUri(capturedUri);
                            } catch (Exception ignored) {}
                        }
                        if ((rawBytes == null || rawBytes.length == 0) && capturedPath != null) {
                            try {
                                File tempFile = new File(capturedPath);
                                if (tempFile.exists() && tempFile.length() > 0) {
                                    rawBytes = readAllBytesFromUri(Uri.fromFile(tempFile));
                                }
                            } catch (Exception ignored) {}
                        }

                        if ((rawBytes == null || rawBytes.length == 0) && finalFallbackThumb != null) {
                            ByteArrayOutputStream thumbOut = new ByteArrayOutputStream();
                            finalFallbackThumb.compress(Bitmap.CompressFormat.JPEG, 92, thumbOut);
                            rawBytes = thumbOut.toByteArray();
                        }

                        if (rawBytes == null || rawBytes.length == 0) {
                            throw new Exception("لم يتم استلام صورة صالحة من الكاميرا.");
                        }

                        File sessionFile = new File(getCacheDir(), "doc_session_" + System.currentTimeMillis() + "_" + capturedDocPaths.size() + ".jpg");
                        FileOutputStream fos = new FileOutputStream(sessionFile);
                        fos.write(rawBytes);
                        fos.close();

                        final String savedSessionPath = sessionFile.getAbsolutePath();
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                capturedDocPaths.add(savedSessionPath);
                                tvStatus.setText("تم التقاط " + capturedDocPaths.size() + " صورة — راجع الصور أو اختر طريقة الحفظ.");
                                showDocSessionReviewDialog();
                            }
                        });
                    } catch (final Exception e) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                tvStatus.setText("❌ تعذر استلام الصورة المصوّرة: " + e.getMessage());
                                Toast.makeText(MainActivity.this, "تعذر استلام الصورة المصوّرة: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                if (!capturedDocPaths.isEmpty()) {
                                    showDocSessionReviewDialog();
                                }
                            }
                        });
                    } finally {
                        cleanupCameraOutput(capturedUri, capturedPath);
                    }
                }
            }).start();
            return;
        }

        if (resultCode != RESULT_OK || data == null) {
            return;
        }

        if (requestCode == REQ_PICK_IMAGE) {
            final ArrayList<Uri> uris = new ArrayList<Uri>();
            if (data.getClipData() != null) {
                int count = data.getClipData().getItemCount();
                for (int i = 0; i < count; i++) {
                    uris.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }

            if (!uris.isEmpty()) {
                tvStatus.setText("⏳ جاري معالجة وحفظ " + uris.size() + " صورة بالألوان الكاملة (< " + getTargetImageKb() + " KB)...");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            compressAndSaveImagesBatch(uris);
                        } catch (final Exception e) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    tvStatus.setText("❌ حدث خطأ: " + e.getMessage());
                                    Toast.makeText(MainActivity.this, "خطأ: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                    }
                }).start();
            }
        } else if (requestCode == REQ_PICK_PDF) {
            final Uri pdfUri = data.getData();
            if (pdfUri != null) {
                tvStatus.setText("⏳ جاري فحص وضغط ملف الـ PDF بالألوان الكاملة (< " + getTargetPdfKb() + " KB)...");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            compressAndSavePdf(pdfUri);
                        } catch (final Exception e) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    tvStatus.setText("❌ حدث خطأ: " + e.getMessage());
                                    Toast.makeText(MainActivity.this, "خطأ: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                    }
                }).start();
            }
        } else if (requestCode == REQ_MERGE_IMAGES) {
            final ArrayList<Uri> imageUris = new ArrayList<Uri>();
            if (data.getClipData() != null) {
                int count = data.getClipData().getItemCount();
                for (int i = 0; i < count; i++) {
                    imageUris.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
                imageUris.add(data.getData());
            }

            if (!imageUris.isEmpty()) {
                tvStatus.setText("⏳ جاري دمج " + imageUris.size() + " صور في ملف PDF بالألوان الكاملة (< " + getTargetPdfKb() + " KB)...");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            mergeSelectedImagesToPdf(imageUris);
                        } catch (final Exception e) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    tvStatus.setText("❌ حدث خطأ: " + e.getMessage());
                                    Toast.makeText(MainActivity.this, "خطأ: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                }
                            });
                        }
                    }
                }).start();
            }
        }
    }

    private byte[] readAllBytesFromUri(Uri uri) throws Exception {
        InputStream is = getContentResolver().openInputStream(uri);
        if (is == null) throw new Exception("تعذر فتح الملف المحدد");
        ByteArrayOutputStream rawBuf = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int r;
        while ((r = is.read(buf, 0, buf.length)) != -1) {
            rawBuf.write(buf, 0, r);
        }
        is.close();
        return rawBuf.toByteArray();
    }

    // فك تشفير الصورة مع احترام اتجاه EXIF الأصلي (مهم لصور كاميرا الهاتف)
    private Bitmap decodeBitmapWithExif(byte[] rawBytes) {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.length, opts);
        if (decoded == null) return null;

        int rotationDegrees = 0;
        File tempExif = null;
        try {
            tempExif = File.createTempFile("exif_", ".jpg", getCacheDir());
            FileOutputStream fos = new FileOutputStream(tempExif);
            fos.write(rawBytes);
            fos.close();

            ExifInterface exif = new ExifInterface(tempExif.getAbsolutePath());
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) rotationDegrees = 90;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) rotationDegrees = 180;
            else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) rotationDegrees = 270;
        } catch (Exception ignored) {
        } finally {
            if (tempExif != null && tempExif.exists()) {
                tempExif.delete();
            }
        }

        if (rotationDegrees != 0) {
            Matrix matrix = new Matrix();
            matrix.postRotate(rotationDegrees);
            Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), matrix, true);
            if (rotated != decoded) {
                decoded.recycle();
            }
            return rotated;
        }
        return decoded;
    }

    // ==================== 1. ضغط صورة أو أكثر دفعة واحدة (< 500 KB مع Zero Data Loss) ====================
    private void compressAndSaveImagesBatch(List<Uri> uris) throws Exception {
        final int total = uris.size();
        long totalBytesSaved = 0;
        SavedResult mostRecent = null;
        final ArrayList<SavedResult> savedBatch = new ArrayList<SavedResult>();

        int targetLimit = computeTargetBytes(getTargetImageKb());

        for (int i = 0; i < total; i++) {
            Uri uri = uris.get(i);
            byte[] rawBytes = readAllBytesFromUri(uri);
            String outName = "Daghta_img_" + System.currentTimeMillis() + "_" + (i + 1) + ".jpg";

            // 1. Zero Data Loss: إذا كان الملف بالفعل أقل من 485 KB نحفظه مباشرة بجودته الأصلية 100%
            if (rawBytes.length <= targetLimit) {
                SavedResult res = saveImageToPhoneGallery(rawBytes, outName);
                totalBytesSaved += res.sizeBytes;
                mostRecent = res;
                savedBatch.add(res);
                continue;
            }

            Bitmap original = decodeBitmapWithExif(rawBytes);
            if (original == null) continue;

            // 2. تصغير هندسي ذكي يناسب صفحة A4 (حتى 2000 بكسل) مع الحفاظ الكامل على الألوان 24-bit
            int currentDim = 2000;
            Bitmap scaled = highQualitySteppedResample(original, currentDim);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            int quality = 85; // جودة حادة تمنع بهتان الحروف والأرقام والتواريخ
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);

            // 3. حلقة موازنة تدريجية آمنة مع احترام الحد الأدنى الصارم (Quality Floor >= 65%)
            int attempts = 0;
            while (baos.toByteArray().length > targetLimit && attempts < 6) {
                attempts++;
                if (quality > 69) {
                    quality = Math.max(65, quality - 5);
                } else if (currentDim > 1350) {
                    currentDim = Math.max(1350, Math.round(currentDim * 0.90f));
                    if (scaled != original) scaled.recycle();
                    scaled = highQualitySteppedResample(original, currentDim);
                    quality = 74;
                } else {
                    break; // نتوقف عند الحد الآمن لحماية وضوح النصوص والأختام
                }
                baos.reset();
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);
            }

            byte[] finalBytes = baos.toByteArray();
            if (scaled != original) scaled.recycle();
            original.recycle();

            SavedResult res = saveImageToPhoneGallery(finalBytes, outName);
            totalBytesSaved += res.sizeBytes;
            mostRecent = res;
            savedBatch.add(res);
        }

        if (mostRecent != null) {
            final long finalKb = Math.max(1, mostRecent.sizeBytes / 1024);
            final long totalKb = Math.max(1, totalBytesSaved / 1024);

            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    String statusText = total == 1
                        ? "✅ تم حفظ الصورة في Daghta/Images (" + finalKb + " KB)"
                        : "✅ تم حفظ " + total + " صور في Daghta/Images (إجمالي: " + totalKb + " KB)";
                    tvStatus.setText(statusText);

                    String toastMsg = total == 1
                        ? "(تم الحفظ - الحجم: " + finalKb + " KB)"
                        : "(تم حفظ " + total + " صور - إجمالي: " + totalKb + " KB)";
                    showSmartToastWithResults(toastMsg, savedBatch, "image/jpeg");
                }
            });
        }
    }

    // خوارزمية ترشيح متدرج عالية الدقة (Stepped Resampling) لمنع التشويش والتبكسل في النصوص والأختام
    private Bitmap highQualitySteppedResample(Bitmap src, int maxDimension) {
        int w = src.getWidth();
        int h = src.getHeight();
        int curMax = Math.max(w, h);

        if (curMax <= maxDimension) {
            return src;
        }

        float ratio = (float) maxDimension / curMax;
        int targetW = Math.max(1, Math.round(w * ratio));
        int targetH = Math.max(1, Math.round(h * ratio));

        Paint paint = new Paint();
        paint.setAntiAlias(true);
        paint.setFilterBitmap(true);
        paint.setDither(true);

        Bitmap current = src;
        int curW = w;
        int curH = h;

        // تقليص متدرج 50% عند التصغير الكبير للحفاظ التام على حِدة الحروف العربية والأرقام
        while (curW * 0.5f > targetW && curH * 0.5f > targetH) {
            int nextW = Math.max(targetW, Math.round(curW * 0.5f));
            int nextH = Math.max(targetH, Math.round(curH * 0.5f));
            Bitmap step = Bitmap.createBitmap(nextW, nextH, Bitmap.Config.ARGB_8888);
            Canvas stepCanvas = new Canvas(step);
            stepCanvas.drawBitmap(current, null, new Rect(0, 0, nextW, nextH), paint);
            if (current != src) {
                current.recycle();
            }
            current = step;
            curW = nextW;
            curH = nextH;
        }

        Bitmap result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        canvas.drawColor(0xFFFFFFFF);
        canvas.drawBitmap(current, null, new Rect(0, 0, targetW, targetH), paint);
        if (current != src) {
            current.recycle();
        }
        return result;
    }

    // حفظ مباشر ومضمون للصور داخل مجلد Daghta/Images المشترك دون الاعتماد على التخزين الداخلي للتطبيق
    private SavedResult saveImageToPhoneGallery(byte[] bytes, String fileName) throws Exception {
        return saveToDaghtaFolder(bytes, fileName, "Images", "image/jpeg", true);
    }

    // حذف ملفات جلسة التصوير المؤقتة بأمان
    private void clearDocCaptureSession() {
        for (String path : capturedDocPaths) {
            if (path != null && !path.isEmpty()) {
                try {
                    File f = new File(path);
                    if (f.exists()) f.delete();
                } catch (Exception ignored) {}
            }
        }
        capturedDocPaths.clear();
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    // فك تشفير مصغّرة آمنة للذاكرة مع احترام اتجاه EXIF لقائمة معاينة الصور الملتقطة
    private Bitmap decodeDocPreviewThumbnail(String path) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);

            int sample = 1;
            int maxSrc = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxSrc / sample > 260) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(path, opts);
            if (bmp == null) return null;

            int rotationDegrees = 0;
            try {
                ExifInterface exif = new ExifInterface(path);
                int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (orientation == ExifInterface.ORIENTATION_ROTATE_90) rotationDegrees = 90;
                else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) rotationDegrees = 180;
                else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) rotationDegrees = 270;
            } catch (Exception ignored) {}

            if (rotationDegrees != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotationDegrees);
                Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (rotated != bmp) bmp.recycle();
                return rotated;
            }
            return bmp;
        } catch (Throwable t) {
            return null;
        }
    }

    // شاشة مراجعة الصور الملتقطة في جلسة الخدمة #5 (مع الحذف والإضافة وخيار دمج PDF عند > 1 صورة)
    private void showDocSessionReviewDialog() {
        if (isFinishing()) return;
        if (activeDocReviewDialog != null && activeDocReviewDialog.isShowing()) {
            try {
                activeDocReviewDialog.dismiss();
            } catch (Exception ignored) {}
        }

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_doc_capture_review);
        dialog.setCancelable(false);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            );
        }

        final TextView tvCount = (TextView) dialog.findViewById(R.id.tv_doc_session_count);
        final LinearLayout listContainer = (LinearLayout) dialog.findViewById(R.id.layout_doc_preview_list);
        final Button btnAddMore = (Button) dialog.findViewById(R.id.btn_doc_add_more);
        final Button btnSaveImages = (Button) dialog.findViewById(R.id.btn_doc_save_images);
        final Button btnMergePdf = (Button) dialog.findViewById(R.id.btn_doc_merge_pdf);
        final View btnClose = dialog.findViewById(R.id.btn_doc_session_close);
        final View btnCancel = dialog.findViewById(R.id.btn_doc_session_cancel);
        final ArrayList<Bitmap> previewBitmaps = new ArrayList<Bitmap>();

        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                for (Bitmap b : previewBitmaps) {
                    if (b != null && !b.isRecycled()) {
                        b.recycle();
                    }
                }
                previewBitmaps.clear();
            }
        });

        final Runnable refreshList = new Runnable() {
            @Override
            public void run() {
                for (Bitmap b : previewBitmaps) {
                    if (b != null && !b.isRecycled()) {
                        b.recycle();
                    }
                }
                previewBitmaps.clear();
                listContainer.removeAllViews();

                int count = capturedDocPaths.size();
                if (count == 0) {
                    tvCount.setText("0 صورة");
                    btnSaveImages.setEnabled(false);
                    btnSaveImages.setAlpha(0.45f);
                    btnSaveImages.setText("حفظ الصور (< 500 KB)");
                    btnMergePdf.setVisibility(View.GONE);

                    TextView emptyTv = new TextView(MainActivity.this);
                    emptyTv.setText("لا توجد صور ملتقطة حالياً. اضغط «+ تصوير صورة أخرى» لالتقاط مستند.");
                    emptyTv.setTextColor(Color.parseColor("#64748B"));
                    emptyTv.setTextSize(11.5f);
                    emptyTv.setGravity(android.view.Gravity.CENTER);
                    emptyTv.setPadding(dpToPx(12), dpToPx(24), dpToPx(12), dpToPx(24));
                    listContainer.addView(emptyTv);
                    return;
                }

                btnSaveImages.setEnabled(true);
                btnSaveImages.setAlpha(1f);
                tvCount.setText(count == 1 ? "1 صورة" : (count == 2 ? "صورتان" : (count + " صور")));

                if (count == 1) {
                    btnSaveImages.setText("حفظ الصورة (< 500 KB)");
                    btnMergePdf.setVisibility(View.GONE); // لا يظهر خيار الدمج عند صورة واحدة فقط
                } else {
                    btnSaveImages.setText("حفظ الصور منفصلة (< 500 KB)");
                    btnMergePdf.setVisibility(View.VISIBLE);
                    btnMergePdf.setText("دمج الصور في ملف PDF (" + count + " صفحات)");
                }

                for (int i = 0; i < count; i++) {
                    final int idx = i;
                    final String path = capturedDocPaths.get(i);

                    LinearLayout row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                    GradientDrawable rowBg = new GradientDrawable();
                    rowBg.setColor(Color.parseColor("#F8FAFC"));
                    rowBg.setCornerRadius(dpToPx(10));
                    rowBg.setStroke(dpToPx(1), Color.parseColor("#E2E8F0"));
                    row.setBackground(rowBg);
                    row.setPadding(dpToPx(8), dpToPx(6), dpToPx(8), dpToPx(6));

                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    );
                    rowLp.bottomMargin = dpToPx(6);
                    row.setLayoutParams(rowLp);

                    // رقم ترتيب الصورة في الجلسة
                    TextView tvNum = new TextView(MainActivity.this);
                    tvNum.setText(String.valueOf(i + 1));
                    tvNum.setTextColor(Color.WHITE);
                    tvNum.setTextSize(11f);
                    tvNum.setTypeface(null, android.graphics.Typeface.BOLD);
                    tvNum.setGravity(android.view.Gravity.CENTER);
                    GradientDrawable numBg = new GradientDrawable();
                    numBg.setShape(GradientDrawable.OVAL);
                    numBg.setColor(Color.parseColor("#8A6512"));
                    tvNum.setBackground(numBg);
                    LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(dpToPx(24), dpToPx(24));
                    numLp.setMarginEnd(dpToPx(8));
                    tvNum.setLayoutParams(numLp);
                    row.addView(tvNum);

                    // مصغّرة معاينة الصورة
                    ImageView ivThumb = new ImageView(MainActivity.this);
                    ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    GradientDrawable thumbBg = new GradientDrawable();
                    thumbBg.setColor(Color.parseColor("#E2E8F0"));
                    thumbBg.setCornerRadius(dpToPx(6));
                    ivThumb.setBackground(thumbBg);
                    Bitmap thumb = decodeDocPreviewThumbnail(path);
                    if (thumb != null) {
                        previewBitmaps.add(thumb);
                        ivThumb.setImageBitmap(thumb);
                    } else {
                        ivThumb.setImageResource(R.drawable.ic_camera_white);
                    }
                    LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dpToPx(44), dpToPx(56));
                    thumbLp.setMarginEnd(dpToPx(10));
                    ivThumb.setLayoutParams(thumbLp);
                    row.addView(ivThumb);

                    // وصف الصفحة وحجم الملف الأصلي
                    LinearLayout infoCol = new LinearLayout(MainActivity.this);
                    infoCol.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    infoCol.setLayoutParams(infoLp);

                    TextView tvLabel = new TextView(MainActivity.this);
                    tvLabel.setText("صفحة " + (i + 1));
                    tvLabel.setTextColor(Color.parseColor("#0F2557"));
                    tvLabel.setTextSize(12f);
                    tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
                    infoCol.addView(tvLabel);

                    File f = new File(path);
                    long rawKb = Math.max(1, Math.round(f.length() / 1024.0));
                    TextView tvSize = new TextView(MainActivity.this);
                    tvSize.setText("الحجم قبل الضغط: " + rawKb + " KB");
                    tvSize.setTextColor(Color.parseColor("#64748B"));
                    tvSize.setTextSize(9.8f);
                    infoCol.addView(tvSize);
                    row.addView(infoCol);

                    // زر حذف الصورة قبل الحفظ
                    Button btnDel = new Button(MainActivity.this);
                    btnDel.setText("حذف");
                    btnDel.setTextColor(Color.parseColor("#B91C1C"));
                    btnDel.setTextSize(10.5f);
                    btnDel.setTypeface(null, android.graphics.Typeface.BOLD);
                    GradientDrawable delBg = new GradientDrawable();
                    delBg.setColor(Color.parseColor("#FEE2E2"));
                    delBg.setCornerRadius(dpToPx(8));
                    delBg.setStroke(dpToPx(1), Color.parseColor("#FCA5A5"));
                    btnDel.setBackground(delBg);
                    btnDel.setPadding(dpToPx(10), 0, dpToPx(10), 0);
                    btnDel.setMinWidth(0);
                    btnDel.setMinimumWidth(0);
                    LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        dpToPx(30)
                    );
                    btnDel.setLayoutParams(delLp);

                    final Runnable self = this;
                    btnDel.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (idx >= 0 && idx < capturedDocPaths.size()) {
                                String removed = capturedDocPaths.remove(idx);
                                try {
                                    File rf = new File(removed);
                                    if (rf.exists()) rf.delete();
                                } catch (Exception ignored) {}
                                self.run();
                            }
                        }
                    });
                    row.addView(btnDel);

                    listContainer.addView(row);
                }
            }
        };

        refreshList.run();

        btnAddMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                activeDocReviewDialog = null;
                startDocumentCameraFlow();
            }
        });

        btnSaveImages.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (capturedDocPaths.isEmpty()) return;
                final ArrayList<String> pathsToProcess = new ArrayList<String>(capturedDocPaths);
                capturedDocPaths.clear();
                dialog.dismiss();
                activeDocReviewDialog = null;
                processDocSessionAsSeparateImages(pathsToProcess);
            }
        });

        btnMergePdf.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (capturedDocPaths.size() < 2) return;
                final ArrayList<String> pathsToMerge = new ArrayList<String>(capturedDocPaths);
                capturedDocPaths.clear();
                dialog.dismiss();
                activeDocReviewDialog = null;
                processDocSessionAsMergedPdf(pathsToMerge);
            }
        });

        View.OnClickListener cancelListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                activeDocReviewDialog = null;
                clearDocCaptureSession();
                tvStatus.setText("جاهز لاختيار وضغط الملفات تلقائياً...");
            }
        };
        btnClose.setOnClickListener(cancelListener);
        btnCancel.setOnClickListener(cancelListener);

        activeDocReviewDialog = dialog;
        dialog.show();
    }

    // ضغط صورة مستند واحدة بحد أقصى صارم أقل من 500 KB مع إعادة استخدام أدوات الضغط الموجودة
    private byte[] compressSingleDocumentBytesUnder500Kb(byte[] rawBytes) throws Exception {
        if (rawBytes != null && rawBytes.length > 0 && rawBytes.length <= STRICT_DOC_MAX_BYTES) {
            return rawBytes;
        }
        Bitmap original = (rawBytes != null && rawBytes.length > 0) ? decodeBitmapWithExif(rawBytes) : null;
        if (original == null) {
            throw new Exception("لم يتم استلام صورة صالحة.");
        }

        int currentDim = 2000;
        Bitmap scaled = highQualitySteppedResample(original, currentDim);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int quality = 85;
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);

        // المرحلة 1: خفض تدريجي متوازن للجودة مع الحفاظ على أبعاد عالية لوضوح الحروف والأختام
        while (baos.size() > STRICT_DOC_MAX_BYTES && quality > 65) {
            quality = Math.max(65, quality - 5);
            baos.reset();
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);
        }

        // المرحلة 2: تقليص هندسي هادئ للأبعاد عند الحاجة فقط
        int[] dimQualities = new int[]{72, 65, 58, 50, 42};
        while (baos.size() > STRICT_DOC_MAX_BYTES && currentDim > 960) {
            currentDim = Math.max(960, Math.round(currentDim * 0.88f));
            if (scaled != original) scaled.recycle();
            scaled = highQualitySteppedResample(original, currentDim);
            for (int q : dimQualities) {
                baos.reset();
                scaled.compress(Bitmap.CompressFormat.JPEG, q, baos);
                if (baos.size() <= STRICT_DOC_MAX_BYTES) break;
            }
        }

        // المرحلة 3: خط أمان إضافي لضمان خروج الملف أقل من 500 KB
        int[] safetyDims = new int[]{840, 720};
        for (int sDim : safetyDims) {
            if (baos.size() <= STRICT_DOC_MAX_BYTES) break;
            if (scaled != original) scaled.recycle();
            scaled = highQualitySteppedResample(original, sDim);
            for (int q = 50; q >= 30; q -= 8) {
                baos.reset();
                scaled.compress(Bitmap.CompressFormat.JPEG, q, baos);
                if (baos.size() <= STRICT_DOC_MAX_BYTES) break;
            }
        }

        byte[] finalBytes = baos.toByteArray();
        if (scaled != original) scaled.recycle();
        original.recycle();
        return finalBytes;
    }

    // حفظ صور جلسة الخدمة #5 منفصلة (< 500 KB) داخل Daghta/Images
    private void processDocSessionAsSeparateImages(final List<String> paths) {
        final int total = paths.size();
        tvStatus.setText(total == 1
            ? "⏳ جاري ضغط المستند المصوّر إلى أقل من 500 KB..."
            : "⏳ جاري ضغط وحفظ " + total + " صور داخل Daghta/Images (< 500 KB)...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final ArrayList<SavedResult> savedBatch = new ArrayList<SavedResult>();
                    long totalBytes = 0;

                    for (int i = 0; i < total; i++) {
                        File f = new File(paths.get(i));
                        if (!f.exists() || f.length() == 0) continue;
                        byte[] rawBytes = readAllBytesFromUri(Uri.fromFile(f));
                        byte[] finalBytes = compressSingleDocumentBytesUnder500Kb(rawBytes);
                        String outName = "Daghta_doc_" + System.currentTimeMillis() + "_" + (i + 1) + ".jpg";
                        SavedResult saved = saveImageToPhoneGallery(finalBytes, outName);
                        totalBytes += saved.sizeBytes;
                        savedBatch.add(saved);
                    }

                    if (savedBatch.isEmpty()) {
                        throw new Exception("لا توجد صور صالحة للحفظ.");
                    }

                    final int savedCount = savedBatch.size();
                    final long finalKb = Math.max(1, Math.round(savedBatch.get(savedCount - 1).sizeBytes / 1024.0));
                    final long totalKb = Math.max(1, Math.round(totalBytes / 1024.0));

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            String statusText = savedCount == 1
                                ? "✅ تم تصوير المستند وضغطه وحفظه في Daghta/Images (" + finalKb + " KB)"
                                : "✅ تم حفظ " + savedCount + " صور مضغوطة في Daghta/Images (إجمالي: " + totalKb + " KB)";
                            tvStatus.setText(statusText);
                            String toastMsg = savedCount == 1
                                ? "(تم حفظ المستند - الحجم النهائي: " + finalKb + " KB)"
                                : "(تم حفظ " + savedCount + " صور - إجمالي: " + totalKb + " KB)";
                            showSmartToastWithResults(toastMsg, savedBatch, "image/jpeg");
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            tvStatus.setText("❌ تعذر حفظ الصور: " + e.getMessage());
                            Toast.makeText(MainActivity.this, "تعذر حفظ الصور: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                } finally {
                    for (String p : paths) {
                        try {
                            File f = new File(p);
                            if (f.exists()) f.delete();
                        } catch (Exception ignored) {}
                    }
                }
            }
        }).start();
    }

    // بناء ملف PDF مضغوط صارماً أقل من 500 KB لخدمة #5 مع إعادة استخدام renderBitmapsToDirectJpegPdf دون التأثير على الخدمة 2 أو 3
    private byte[] createStrictDocPdfUnder500Kb(List<Bitmap> bitmaps) throws Exception {
        int count = bitmaps.size();
        int maxDim;
        int quality;
        if (count <= 2) {
            maxDim = 1750;
            quality = 78;
        } else if (count <= 5) {
            maxDim = Math.max(1350, 1580 - (count * 45));
            quality = Math.max(66, 76 - (count * 2));
        } else {
            maxDim = Math.max(1150, 1360 - (count * 25));
            quality = Math.max(58, 70 - count);
        }

        byte[] pdfBytes = renderBitmapsToDirectJpegPdf(bitmaps, maxDim, quality);

        // المرحلة 1: خفض متوازن للجودة مع الحفاظ على مقروئية النصوص
        while (pdfBytes.length > STRICT_DOC_MAX_BYTES && quality > 54) {
            quality = Math.max(50, quality - 6);
            pdfBytes = renderBitmapsToDirectJpegPdf(bitmaps, maxDim, quality);
        }

        // المرحلة 2: تقليص الأبعاد تدريجياً عند الحاجة حتى يصبح أقل من 495 KB
        int[] fallbackDims = new int[]{1200, 1050, 920, 800, 700};
        int[] fallbackQuals = new int[]{60, 52, 44, 38};
        for (int fDim : fallbackDims) {
            if (pdfBytes.length <= STRICT_DOC_MAX_BYTES) break;
            if (fDim >= maxDim) continue;
            for (int fQ : fallbackQuals) {
                pdfBytes = renderBitmapsToDirectJpegPdf(bitmaps, fDim, fQ);
                if (pdfBytes.length <= STRICT_DOC_MAX_BYTES) break;
            }
        }

        // المرحلة 3: خط أمان أخير لضمان النزول تحت 500 KB لعدد كبير من الصفحات
        if (pdfBytes.length > STRICT_DOC_MAX_BYTES) {
            int[] lastDims = new int[]{620, 540, 480};
            for (int lDim : lastDims) {
                if (pdfBytes.length <= STRICT_DOC_MAX_BYTES) break;
                for (int lQ = 36; lQ >= 24; lQ -= 6) {
                    pdfBytes = renderBitmapsToDirectJpegPdf(bitmaps, lDim, lQ);
                    if (pdfBytes.length <= STRICT_DOC_MAX_BYTES) break;
                }
            }
        }

        return pdfBytes;
    }

    // دمج صور جلسة الخدمة #5 بنفس ترتيب التقاطها في ملف PDF واحد (< 500 KB) وحفظه في Daghta/PDF
    private void processDocSessionAsMergedPdf(final List<String> paths) {
        final int total = paths.size();
        tvStatus.setText("⏳ جاري دمج " + total + " صور في ملف PDF مضغوط (< 500 KB)...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArrayList<Bitmap> bitmaps = new ArrayList<Bitmap>();
                try {
                    for (int i = 0; i < total; i++) {
                        File f = new File(paths.get(i));
                        if (!f.exists() || f.length() == 0) continue;
                        byte[] raw = readAllBytesFromUri(Uri.fromFile(f));
                        Bitmap bmp = decodeBitmapWithExif(raw);
                        if (bmp != null) {
                            bitmaps.add(bmp);
                        }
                    }

                    if (bitmaps.isEmpty()) {
                        throw new Exception("تعذر قراءة الصور الملتقطة للدمج.");
                    }

                    final int pageCount = bitmaps.size();
                    byte[] pdfBytes = createStrictDocPdfUnder500Kb(bitmaps);

                    for (Bitmap b : bitmaps) {
                        if (b != null && !b.isRecycled()) b.recycle();
                    }
                    bitmaps.clear();

                    final SavedResult saved = saveBytesToStorage(pdfBytes, "Daghta_doc_merged", ".pdf", "application/pdf");
                    final long finalKb = Math.max(1, Math.round(saved.sizeBytes / 1024.0));

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            tvStatus.setText("✅ تم دمج " + pageCount + " صفحات في PDF وحفظه في Daghta/PDF (" + finalKb + " KB)");
                            showSmartToast("(تم حفظ PDF - الحجم النهائي: " + finalKb + " KB)", saved, "application/pdf");
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            tvStatus.setText("❌ تعذر دمج الصور في PDF: " + e.getMessage());
                            Toast.makeText(MainActivity.this, "تعذر دمج الصور في PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                } finally {
                    for (Bitmap b : bitmaps) {
                        if (b != null && !b.isRecycled()) b.recycle();
                    }
                    for (String p : paths) {
                        try {
                            File f = new File(p);
                            if (f.exists()) f.delete();
                        } catch (Exception ignored) {}
                    }
                }
            }
        }).start();
    }

    // ==================== 2. دمج مجموعة صور في ملف PDF واحد (< 500 KB) وحفظه تلقائياً ====================
    private void mergeSelectedImagesToPdf(List<Uri> imageUris) throws Exception {
        final ArrayList<Bitmap> bitmaps = new ArrayList<Bitmap>();
        for (Uri imgUri : imageUris) {
            byte[] raw = readAllBytesFromUri(imgUri);
            Bitmap bmp = decodeBitmapWithExif(raw);
            if (bmp != null) {
                bitmaps.add(bmp);
            }
        }

        if (bitmaps.isEmpty()) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    tvStatus.setText("❌ تعذر قراءة الصور المحددة.");
                }
            });
            return;
        }

        final int pageCount = bitmaps.size();
        byte[] pdfBytes = createStrictOptimizedPdf(bitmaps, 2000, 84);

        for (Bitmap b : bitmaps) {
            if (b != null && !b.isRecycled()) b.recycle();
        }

        final SavedResult saved = saveBytesToStorage(pdfBytes, "Daghta_merged", ".pdf", "application/pdf");
        final long finalKb = Math.max(1, saved.sizeBytes / 1024);

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                tvStatus.setText("✅ تم دمج " + pageCount + " صور في PDF وحفظه في Daghta/PDF (" + finalKb + " KB)");
                showSmartToast("(تم الحفظ - الحجم: " + finalKb + " KB)", saved, "application/pdf");
            }
        });
    }

    // ==================== 3. ضغط ملف PDF قائم (< 500 KB) وحفظه تلقائياً ====================
    private void compressAndSavePdf(Uri uri) throws Exception {
        byte[] inputBytes = readAllBytesFromUri(uri);
        byte[] finalPdfBytes;

        // 1. إذا كان الملف بالفعل أقل من الحد المستهدف نحتفظ به كاملاً بنصوصه الفيكتورية القابلة للبحث دون تشويه
        int targetPdfLimit = computeTargetBytes(getTargetPdfKb());
        if (inputBytes.length <= targetPdfLimit) {
            finalPdfBytes = inputBytes;
        } else {
            ArrayList<Bitmap> pageBitmaps = new ArrayList<Bitmap>();
            ParcelFileDescriptor pfd = null;
            PdfRenderer renderer = null;
            File tempPdfFile = null;
            try {
                try {
                    pfd = getContentResolver().openFileDescriptor(uri, "r");
                } catch (Exception ex) {
                    tempPdfFile = File.createTempFile("temp_render_", ".pdf", getCacheDir());
                    FileOutputStream fos = new FileOutputStream(tempPdfFile);
                    fos.write(inputBytes);
                    fos.close();
                    pfd = ParcelFileDescriptor.open(tempPdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
                }

                if (pfd != null) {
                    renderer = new PdfRenderer(pfd);
                    int pageCount = renderer.getPageCount();
                    int renderMax = pageCount <= 2 ? 1900 : (pageCount <= 5 ? 1650 : 1400);
                    for (int i = 0; i < pageCount; i++) {
                        PdfRenderer.Page page = renderer.openPage(i);
                        int pw = page.getWidth();
                        int ph = page.getHeight();
                        int targetWidth;
                        int targetHeight;
                        if (pw >= ph) {
                            targetWidth = renderMax;
                            targetHeight = Math.max(1, Math.round((float) ph / pw * renderMax));
                        } else {
                            targetHeight = renderMax;
                            targetWidth = Math.max(1, Math.round((float) pw / ph * renderMax));
                        }
                        Bitmap pageBmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888);
                        pageBmp.eraseColor(0xFFFFFFFF);
                        page.render(pageBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
                        pageBitmaps.add(pageBmp);
                        page.close();
                    }
                }
            } finally {
                if (renderer != null) {
                    try { renderer.close(); } catch (Exception ignored) {}
                }
                if (pfd != null) {
                    try { pfd.close(); } catch (Exception ignored) {}
                }
                if (tempPdfFile != null && tempPdfFile.exists()) {
                    tempPdfFile.delete();
                }
            }

            if (!pageBitmaps.isEmpty()) {
                finalPdfBytes = createStrictOptimizedPdf(pageBitmaps, 1850, 82);
                for (Bitmap b : pageBitmaps) {
                    if (b != null && !b.isRecycled()) b.recycle();
                }
            } else {
                finalPdfBytes = inputBytes;
            }
        }

        final SavedResult saved = saveBytesToStorage(finalPdfBytes, "Daghta_pdf", ".pdf", "application/pdf");
        final long finalKb = Math.max(1, saved.sizeBytes / 1024);

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                tvStatus.setText("✅ تم حفظ ملف PDF في Daghta/PDF بنجاح (" + finalKb + " KB)");
                showSmartToast("(تم الحفظ - الحجم: " + finalKb + " KB)", saved, "application/pdf");
            }
        });
    }

    // ==================== مربع حوار تأكيد الحفظ المركزي (3 ثوانٍ مع × وتعديل الاسم وفتح الملف) ====================
    private void cancelAutoHideTimer() {
        activeDialogToken++;
        if (hideToastRunnable != null) {
            toastHandler.removeCallbacks(hideToastRunnable);
            hideToastRunnable = null;
        }
    }

    private void hideKeyboardFromDialog() {
        try {
            if (etDialogFilename != null) {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(etDialogFilename.getWindowToken(), 0);
                }
            }
        } catch (Exception ignored) {}
    }

    private void dismissSaveConfirmationDialog() {
        cancelAutoHideTimer();
        isEditingDialogFilename = false;
        hideKeyboardFromDialog();
        if (layoutSaveDialogOverlay != null && layoutSaveDialogOverlay.getVisibility() == View.VISIBLE) {
            layoutSaveDialogOverlay.setVisibility(View.GONE);
        }
    }

    private void showSmartToast(String message, final SavedResult saved, final String mimeType) {
        if (saved == null) return;
        showSmartToastWithResults(message, Collections.singletonList(saved), mimeType);
    }

    private void showSmartToastWithResults(String message, List<SavedResult> results, final String mimeType) {
        if (results == null || results.isEmpty()) return;

        currentDialogResults.clear();
        for (SavedResult r : results) {
            if (r == null) continue;
            boolean hasContentUri = r.contentUri != null;
            boolean hasSavedFile = r.file != null && r.file.exists() && r.file.length() > 0;
            if (hasContentUri || hasSavedFile) {
                currentDialogResults.add(r);
            }
        }
        if (currentDialogResults.isEmpty()) return;

        SavedResult latest = currentDialogResults.get(currentDialogResults.size() - 1);
        lastSavedFile = latest.file;
        lastSavedUri = latest.contentUri;
        lastSavedMime = mimeType;

        final boolean isImage = mimeType != null && mimeType.startsWith("image/");
        String rawName = latest.displayName != null ? latest.displayName : (isImage ? "Daghta_img.jpg" : "Daghta_doc.pdf");
        int dotIdx = rawName.lastIndexOf('.');
        currentDialogExt = dotIdx > 0 ? rawName.substring(dotIdx) : (isImage ? ".jpg" : ".pdf");

        final String locationText = isImage
            ? "تم الحفظ في مجلد Daghta/Images بنجاح"
            : "تم الحفظ في مجلد Daghta/PDF بنجاح";

        tvDialogLocation.setText(locationText);
        tvDialogSize.setText(message != null ? message : ("(الحجم: " + Math.max(1, latest.sizeBytes / 1024) + " KB)"));

        isEditingDialogFilename = false;
        updateDialogFilenamePreview();
        layoutDialogFilenameRow.setVisibility(View.VISIBLE);
        layoutDialogRenameRow.setVisibility(View.GONE);
        btnDialogSaveName.setVisibility(View.GONE);

        cancelAutoHideTimer();
        final int dialogToken = ++activeDialogToken;

        View.OnClickListener enterEditClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                enterDialogRenameMode();
            }
        };
        btnDialogEditName.setOnClickListener(enterEditClick);
        tvDialogFilename.setOnClickListener(enterEditClick);

        etDialogFilename.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    cancelAutoHideTimer();
                }
            }
        });

        etDialogFilename.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    confirmRenameAndSave();
                    return true;
                }
                return false;
            }
        });

        btnDialogSaveName.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmRenameAndSave();
            }
        });

        btnDialogClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissSaveConfirmationDialog();
            }
        });

        layoutSaveDialogOverlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissSaveConfirmationDialog();
            }
        });

        btnDialogOpen.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissSaveConfirmationDialog();
                openSavedResult(lastSavedUri, lastSavedFile, lastSavedMime);
            }
        });

        layoutSaveDialogOverlay.setVisibility(View.VISIBLE);

        hideToastRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isEditingDialogFilename && dialogToken == activeDialogToken && layoutSaveDialogOverlay != null) {
                    layoutSaveDialogOverlay.setVisibility(View.GONE);
                }
            }
        };

        // يختفي تلقائياً خلال 3 ثوانٍ إذا لم يتفاعل المستخدم
        toastHandler.postDelayed(hideToastRunnable, 3000);
    }

    private void updateDialogFilenamePreview() {
        if (currentDialogResults.isEmpty() || tvDialogFilename == null) return;
        SavedResult first = currentDialogResults.get(0);
        String name = first.displayName != null ? first.displayName : "";
        if (currentDialogResults.size() > 1) {
            tvDialogFilename.setText(name + " (+" + (currentDialogResults.size() - 1) + ")");
        } else {
            tvDialogFilename.setText(name);
        }
    }

    private void enterDialogRenameMode() {
        if (currentDialogResults.isEmpty()) return;
        isEditingDialogFilename = true;
        cancelAutoHideTimer();

        SavedResult first = currentDialogResults.get(0);
        String name = first.displayName != null ? first.displayName : ("Daghta" + currentDialogExt);
        int dotIdx = name.lastIndexOf('.');
        String base = dotIdx > 0 ? name.substring(0, dotIdx) : name;
        if (currentDialogResults.size() > 1 && base.endsWith("_1")) {
            base = base.substring(0, base.length() - 2);
        }

        tvDialogExt.setText(currentDialogExt);
        etDialogFilename.setText(base);
        etDialogFilename.setSelection(base.length());

        if (currentDialogResults.size() > 1) {
            tvDialogBatchHint.setText("سيتم حفظ " + currentDialogResults.size() + " صور بنفس الاسم مع الترقيم التلقائي (_1، _2...)");
            tvDialogBatchHint.setVisibility(View.VISIBLE);
        } else {
            tvDialogBatchHint.setVisibility(View.GONE);
        }

        layoutDialogFilenameRow.setVisibility(View.GONE);
        layoutDialogRenameRow.setVisibility(View.VISIBLE);
        btnDialogSaveName.setVisibility(View.VISIBLE);

        etDialogFilename.requestFocus();
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(etDialogFilename, InputMethodManager.SHOW_IMPLICIT);
            }
        } catch (Exception ignored) {}
    }

    private void confirmRenameAndSave() {
        if (currentDialogResults.isEmpty()) return;
        cancelAutoHideTimer();

        String rawInput = etDialogFilename.getText() != null ? etDialogFilename.getText().toString().trim() : "";
        if (rawInput.toLowerCase(Locale.US).endsWith(currentDialogExt.toLowerCase(Locale.US))) {
            rawInput = rawInput.substring(0, rawInput.length() - currentDialogExt.length()).trim();
        }
        String sanitized = rawInput.replaceAll("[\\\\/:*?\"<>|\\r\\n]+", "_");
        sanitized = sanitized.replaceAll("^\\.+|\\.+$", "").trim();

        if (sanitized.isEmpty()) {
            Toast.makeText(this, "يرجى إدخال اسم صالح للملف", Toast.LENGTH_SHORT).show();
            return;
        }

        int total = currentDialogResults.size();
        int renamedCount = 0;
        for (int i = 0; i < total; i++) {
            SavedResult item = currentDialogResults.get(i);
            String targetFullName = (total == 1)
                ? (sanitized + currentDialogExt)
                : (sanitized + "_" + (i + 1) + currentDialogExt);
            if (renameSavedResultInPlace(item, targetFullName, currentDialogExt)) {
                renamedCount++;
            }
        }

        SavedResult latest = currentDialogResults.get(total - 1);
        lastSavedFile = latest.file;
        lastSavedUri = latest.contentUri;

        hideKeyboardFromDialog();
        isEditingDialogFilename = false;
        updateDialogFilenamePreview();
        layoutDialogRenameRow.setVisibility(View.GONE);
        btnDialogSaveName.setVisibility(View.GONE);
        layoutDialogFilenameRow.setVisibility(View.VISIBLE);

        if (renamedCount == total) {
            String savedName = latest.displayName != null ? latest.displayName : (sanitized + currentDialogExt);
            tvStatus.setText("✅ تم الحفظ بالاسم الجديد: " + savedName);
            Toast.makeText(this, "تم الحفظ بالاسم: " + savedName, Toast.LENGTH_SHORT).show();
        } else if (renamedCount > 0) {
            Toast.makeText(this, "تم تحديث اسم " + renamedCount + " من أصل " + total + " ملفات دون فقدان أي ملف", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "تم الاحتفاظ بالملف الأصلي بأمان دون تغيير", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean renameSavedResultInPlace(SavedResult item, String newFullName, String extension) {
        if (item == null || newFullName == null || newFullName.isEmpty()) return false;

        // 1. إعادة التسمية المباشرة في MediaStore بدون إنشاء أي نسخة مكررة أو حذف الأصل
        if (item.contentUri != null) {
            if (newFullName.equals(item.displayName)) {
                return true;
            }
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, newFullName);
                int updated = getContentResolver().update(item.contentUri, values, null, null);
                if (updated > 0) {
                    String actualName = queryDisplayNameFromUri(item.contentUri);
                    item.displayName = (actualName != null && !actualName.isEmpty()) ? actualName : newFullName;
                    return true;
                }
            } catch (Exception ignored) {
                return false;
            }
            return false;
        }

        // 2. إعادة التسمية الذرية للملف المحلي (File.renameTo) دون تكرار ودون حذف الأصل عند الفشل
        if (item.file != null && item.file.exists()) {
            if (newFullName.equals(item.file.getName())) {
                item.displayName = newFullName;
                return true;
            }
            File parent = item.file.getParentFile();
            if (parent == null) return false;

            File target = new File(parent, newFullName);
            if (target.exists() && !target.equals(item.file)) {
                String stem = newFullName.endsWith(extension)
                    ? newFullName.substring(0, newFullName.length() - extension.length())
                    : newFullName;
                int counter = 1;
                while (target.exists() && counter < 100) {
                    target = new File(parent, stem + "_" + counter + extension);
                    counter++;
                }
            }

            String oldPath = item.file.getAbsolutePath();
            boolean renamed = item.file.renameTo(target);
            if (renamed && target.exists() && target.length() > 0) {
                item.file = target;
                item.displayName = target.getName();
                try {
                    MediaScannerConnection.scanFile(
                        this,
                        new String[]{ oldPath, target.getAbsolutePath() },
                        new String[]{ lastSavedMime, lastSavedMime },
                        null
                    );
                } catch (Exception ignored) {}
                return true;
            }
        }
        return false;
    }

    private String queryDisplayNameFromUri(Uri uri) {
        if (uri == null) return null;
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[]{ OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    return cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        return null;
    }

    // فتح الملف فوراً بواسطة مشغل المستندات أو الصور
    private void openSavedResult(Uri contentUri, File file, String mimeType) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            Uri targetUri = contentUri != null ? contentUri : (file != null ? Uri.fromFile(file) : null);
            if (targetUri == null) {
                Toast.makeText(this, "الملف غير متاح", Toast.LENGTH_SHORT).show();
                return;
            }
            intent.setDataAndType(targetUri, mimeType != null ? mimeType : "*/*");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "فتح الملف عبر:"));
        } catch (Exception e) {
            String name = file != null ? file.getName() : "تم الحفظ في التنزيلات";
            Toast.makeText(this, "تم حفظ الملف: " + name, Toast.LENGTH_SHORT).show();
        }
    }

    // دالة إنشاء ملف PDF عالي الجودة مع الحفاظ على الألوان والأختام وضمان حجم أقل من 500 KB
    private byte[] createStrictOptimizedPdf(List<Bitmap> bitmaps, int initialMaxDim, int initialQuality) throws Exception {
        int count = bitmaps.size();
        int maxDim = initialMaxDim;
        int quality = initialQuality;

        // ميزانية ذكية لأبعاد A4 والجودة بحسب عدد الصفحات لضمان أعلى وضوح تحت 500 KB
        if (count == 1) {
            maxDim = 2000;
            quality = 84;
        } else if (count == 2) {
            maxDim = 1750;
            quality = 78;
        } else if (count <= 5) {
            maxDim = Math.max(1400, 1600 - (count * 40));
            quality = Math.max(68, 78 - (count * 2));
        } else {
            maxDim = Math.max(1200, 1400 - (count * 25));
            quality = Math.max(64, 72 - count);
        }

        byte[] pdfBytes = renderBitmapsToDirectJpegPdf(bitmaps, maxDim, quality);

        // حلقة موازنة تدريجية هادئة مع احترام الحد الأدنى لسلامة المستند (Quality Floor >= 64%)
        int attempts = 0;
        int targetPdfLimit = computeTargetBytes(getTargetPdfKb());
        while (pdfBytes.length > targetPdfLimit && attempts < 5) {
            attempts++;
            if (quality > 68) {
                quality = Math.max(64, quality - 5);
            } else if (maxDim > 1200) {
                maxDim = Math.max(1200, Math.round(maxDim * 0.90f));
                quality = 70;
            } else {
                break; // نتوقف عند الحد الأدنى الآمن لحماية وضوح المستند
            }
            pdfBytes = renderBitmapsToDirectJpegPdf(bitmaps, maxDim, quality);
        }

        return pdfBytes;
    }

    private byte[] renderBitmapsToDirectJpegPdf(List<Bitmap> bitmaps, int maxDim, int quality) throws Exception {
        ArrayList<byte[]> jpegList = new ArrayList<byte[]>();
        ArrayList<int[]> dimList = new ArrayList<int[]>();

        for (Bitmap bmp : bitmaps) {
            if (bmp == null || bmp.isRecycled()) continue;

            // 1. تصغير الأبعاد هندسياً أولاً بترشيح متدرج عالي الدقة
            Bitmap scaled = highQualitySteppedResample(bmp, maxDim);

            // 2. ضغط JPEG محكوم بألوان RGB كاملة للحفاظ على الأختام والتوقيعات
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);
            byte[] jpegBytes = baos.toByteArray();

            jpegList.add(jpegBytes);
            dimList.add(new int[]{ scaled.getWidth(), scaled.getHeight() });
            if (scaled != bmp) {
                scaled.recycle();
            }
        }

        // 3. بناء ملف الـ PDF عبر دمج تدفقات JPEG الحقيقية مباشرة (/Filter /DCTDecode)
        return buildPdfFromJpegStreams(jpegList, dimList);
    }

    // بناء هيكل PDF 1.4 قياسي مع احترام اتجاه كل صفحة (أفقي أو رأسي) دون قص أو تشويه
    private byte[] buildPdfFromJpegStreams(List<byte[]> jpegList, List<int[]> dimList) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ArrayList<Long> offsets = new ArrayList<Long>();

        baos.write("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n".getBytes("ISO-8859-1"));

        int pageCount = jpegList.size();

        // 1 0 obj: Catalog
        offsets.add((long) baos.size());
        baos.write("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n".getBytes("ISO-8859-1"));

        // 2 0 obj: Pages
        offsets.add((long) baos.size());
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            kids.append((3 + i * 3)).append(" 0 R ");
        }
        baos.write(("2 0 obj\n<< /Type /Pages /Kids [" + kids.toString() + "] /Count " + pageCount + " >>\nendobj\n").getBytes("ISO-8859-1"));

        float a4Short = 595.28f;
        float a4Long = 841.89f;

        for (int i = 0; i < pageCount; i++) {
            byte[] jpeg = jpegList.get(i);
            int[] dims = dimList.get(i);
            int imgW = dims[0];
            int imgH = dims[1];

            boolean isLandscape = imgW > imgH;
            float pageWidth = isLandscape ? a4Long : a4Short;
            float pageHeight = isLandscape ? a4Short : a4Long;

            int pageObjNum = 3 + i * 3;
            int imgObjNum = 4 + i * 3;
            int contentObjNum = 5 + i * 3;

            // Page Object
            offsets.add((long) baos.size());
            baos.write((pageObjNum + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + pageWidth + " " + pageHeight + "] " +
                "/Resources << /XObject << /Im" + (i + 1) + " " + imgObjNum + " 0 R >> >> " +
                "/Contents " + contentObjNum + " 0 R >>\nendobj\n").getBytes("ISO-8859-1"));

            // Image XObject with direct /Filter /DCTDecode & /DeviceRGB
            offsets.add((long) baos.size());
            baos.write((imgObjNum + " 0 obj\n<< /Type /XObject /Subtype /Image /Width " + imgW + " /Height " + imgH +
                " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + jpeg.length + " >>\nstream\n").getBytes("ISO-8859-1"));
            baos.write(jpeg);
            baos.write("\nendstream\nendobj\n".getBytes("ISO-8859-1"));

            // Content Stream (scaled to fit A4 preserving aspect ratio)
            float margin = 8f;
            float maxW = pageWidth - (margin * 2);
            float maxH = pageHeight - (margin * 2);
            float scale = Math.min(maxW / imgW, maxH / imgH);
            float renderW = imgW * scale;
            float renderH = imgH * scale;
            float posX = margin + (maxW - renderW) / 2f;
            float posY = margin + (maxH - renderH) / 2f;

            String contentStr = String.format(Locale.US, "q\n%.2f 0 0 %.2f %.2f %.2f cm\n/Im%d Do\nQ\n",
                renderW, renderH, posX, posY, (i + 1));
            byte[] contentBytes = contentStr.getBytes("ISO-8859-1");

            offsets.add((long) baos.size());
            baos.write((contentObjNum + " 0 obj\n<< /Length " + contentBytes.length + " >>\nstream\n").getBytes("ISO-8859-1"));
            baos.write(contentBytes);
            baos.write("endstream\nendobj\n".getBytes("ISO-8859-1"));
        }

        long xrefPos = baos.size();
        int totalObjs = 1 + pageCount * 3;
        baos.write(("xref\n0 " + (totalObjs + 1) + "\n0000000000 65535 f \n").getBytes("ISO-8859-1"));
        for (long off : offsets) {
            baos.write(String.format(Locale.US, "%010d 00000 n \n", off).getBytes("ISO-8859-1"));
        }

        baos.write(("trailer\n<< /Size " + (totalObjs + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefPos + "\n%%EOF\n").getBytes("ISO-8859-1"));

        return baos.toByteArray();
    }

    // حفظ آمن ومضمون لملفات PDF داخل مجلد Daghta/PDF المشترك دون الاعتماد على التخزين الداخلي للتطبيق
    private SavedResult saveBytesToStorage(byte[] bytes, String prefix, String extension, String mimeType) throws Exception {
        String filename = prefix + "_" + System.currentTimeMillis() + extension;
        String subFolder = (mimeType != null && mimeType.startsWith("image/")) ? "Images" : "PDF";
        boolean isImage = "Images".equals(subFolder);
        return saveToDaghtaFolder(bytes, filename, subFolder, mimeType, isImage);
    }

    // محرك الحفظ الموحد في المجلد العام المشترك Daghta/<Images|PDF> متوافق مع جميع إصدارات أندرويد (API 21+)
    // ولا يُحذف عند إزالة التطبيق، ولا يعتمد على التخزين الداخلي الخاص بالتطبيق.
    private SavedResult saveToDaghtaFolder(
            byte[] bytes,
            String desiredName,
            String subFolder,
            String mimeType,
            boolean isImage) throws Exception {
        SavedResult res = new SavedResult();
        res.sizeBytes = bytes.length;
        String safeName = desiredName;
        String effectiveMime = mimeType != null ? mimeType : (isImage ? "image/jpeg" : "application/pdf");

        // 1. الكتابة المباشرة في المسار العام /Daghta/<Images|PDF> في أندرويد 5–9 (أو 10 مع legacy، أو 11+ مع إذن كل الملفات)
        boolean tryDirectRoot = (Build.VERSION.SDK_INT <= 29)
            || (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager());
        if (tryDirectRoot) {
            try {
                File rootDaghta = new File(Environment.getExternalStorageDirectory(), "Daghta");
                File targetDir = new File(rootDaghta, subFolder);
                if (!targetDir.exists()) {
                    targetDir.mkdirs();
                }
                if (targetDir.exists() && targetDir.isDirectory() && targetDir.canWrite()) {
                    File targetFile = resolveUniqueFile(targetDir, safeName);
                    FileOutputStream fos = new FileOutputStream(targetFile);
                    fos.write(bytes);
                    fos.flush();
                    fos.close();

                    if (targetFile.exists() && targetFile.length() == bytes.length) {
                        try {
                            MediaScannerConnection.scanFile(
                                this,
                                new String[]{ targetFile.getAbsolutePath() },
                                new String[]{ effectiveMime },
                                null
                            );
                        } catch (Exception ignored) {}
                        res.file = targetFile;
                        res.displayName = targetFile.getName();
                        return res;
                    }
                }
            } catch (Exception ignored) {}
        }

        // 2. مسار Scoped Storage العام لأندرويد 10+ (لا يحتاج أي إذن خاص، ويبقى محفوظاً بعد إزالة التطبيق)
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver resolver = getContentResolver();
            String downloadsRelPath = Environment.DIRECTORY_DOWNLOADS + "/Daghta/" + subFolder;
            SavedResult dlSaved = tryInsertIntoMediaStore(
                resolver,
                Uri.parse("content://media/external/downloads"),
                downloadsRelPath,
                safeName,
                effectiveMime,
                bytes
            );
            if (dlSaved != null) {
                return dlSaved;
            }

            // احتياطي عام للصور فقط إذا رفضت واجهة الجهاز وضع image/jpeg داخل Downloads
            if (isImage) {
                String picsRelPath = Environment.DIRECTORY_PICTURES + "/Daghta/Images";
                SavedResult picSaved = tryInsertIntoMediaStore(
                    resolver,
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    picsRelPath,
                    safeName,
                    effectiveMime,
                    bytes
                );
                if (picSaved != null) {
                    return picSaved;
                }
            }
        }

        // 3. مسار عام احتياطي للأنظمة القديمة (API <= 29) تحت مجلد Downloads/Daghta المشترك فقط
        if (Build.VERSION.SDK_INT <= 29) {
            try {
                File publicDl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                File targetDir = new File(new File(publicDl, "Daghta"), subFolder);
                if (!targetDir.exists()) {
                    targetDir.mkdirs();
                }
                if (targetDir.exists() && targetDir.isDirectory()) {
                    File targetFile = resolveUniqueFile(targetDir, safeName);
                    FileOutputStream fos = new FileOutputStream(targetFile);
                    fos.write(bytes);
                    fos.flush();
                    fos.close();
                    if (targetFile.exists() && targetFile.length() == bytes.length) {
                        try {
                            MediaScannerConnection.scanFile(
                                this,
                                new String[]{ targetFile.getAbsolutePath() },
                                new String[]{ effectiveMime },
                                null
                            );
                        } catch (Exception ignored) {}
                        res.file = targetFile;
                        res.displayName = targetFile.getName();
                        return res;
                    }
                }
            } catch (Exception ignored) {}
        }

        throw new Exception("تعذر حفظ الملف في مجلد Daghta/" + subFolder + " العام. يرجى منح إذن التخزين ثم إعادة المحاولة.");
    }

    private SavedResult tryInsertIntoMediaStore(
            ContentResolver resolver,
            Uri collectionUri,
            String relativePath,
            String desiredName,
            String mimeType,
            byte[] bytes) {
        try {
            String uniqueName = resolveUniqueMediaStoreName(resolver, collectionUri, relativePath, desiredName);
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            values.put("relative_path", relativePath);

            Uri uri = resolver.insert(collectionUri, values);
            if (uri == null) {
                return null;
            }
            OutputStream os = null;
            try {
                os = resolver.openOutputStream(uri);
                if (os == null) {
                    resolver.delete(uri, null, null);
                    return null;
                }
                os.write(bytes);
                os.flush();
            } finally {
                if (os != null) {
                    try { os.close(); } catch (Exception ignored) {}
                }
            }
            if (verifyUriSizeMatches(uri, bytes.length)) {
                SavedResult res = new SavedResult();
                res.contentUri = uri;
                res.sizeBytes = bytes.length;
                String actualName = queryDisplayNameFromUri(uri);
                res.displayName = (actualName != null && !actualName.isEmpty()) ? actualName : uniqueName;
                return res;
            }
            try { resolver.delete(uri, null, null); } catch (Exception ignored) {}
        } catch (Exception ignored) {}
        return null;
    }

    private boolean verifyUriSizeMatches(Uri uri, long expectedBytes) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, new String[]{ OpenableColumns.SIZE }, null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) {
                    return c.getLong(idx) == expectedBytes && expectedBytes > 0;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                try { c.close(); } catch (Exception ignored) {}
            }
        }
        InputStream is = null;
        try {
            is = getContentResolver().openInputStream(uri);
            if (is == null) return false;
            byte[] buf = new byte[8192];
            long total = 0;
            int r;
            while ((r = is.read(buf)) != -1) {
                total += r;
            }
            return total == expectedBytes && expectedBytes > 0;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (is != null) {
                try { is.close(); } catch (Exception ignored) {}
            }
        }
    }

    private File resolveUniqueFile(File dir, String desiredName) {
        File candidate = new File(dir, desiredName);
        if (!candidate.exists()) {
            return candidate;
        }
        int dotIdx = desiredName.lastIndexOf('.');
        String stem = dotIdx > 0 ? desiredName.substring(0, dotIdx) : desiredName;
        String ext = dotIdx > 0 ? desiredName.substring(dotIdx) : "";
        int counter = 1;
        while (candidate.exists() && counter < 500) {
            candidate = new File(dir, stem + "_" + counter + ext);
            counter++;
        }
        return candidate;
    }

    private String resolveUniqueMediaStoreName(
            ContentResolver resolver,
            Uri collectionUri,
            String relativePath,
            String desiredName) {
        if (!mediaStoreNameExists(resolver, collectionUri, relativePath, desiredName)) {
            return desiredName;
        }
        int dotIdx = desiredName.lastIndexOf('.');
        String stem = dotIdx > 0 ? desiredName.substring(0, dotIdx) : desiredName;
        String ext = dotIdx > 0 ? desiredName.substring(dotIdx) : "";
        int counter = 1;
        while (counter < 500) {
            String candidate = stem + "_" + counter + ext;
            if (!mediaStoreNameExists(resolver, collectionUri, relativePath, candidate)) {
                return candidate;
            }
            counter++;
        }
        return desiredName;
    }

    private boolean mediaStoreNameExists(
            ContentResolver resolver,
            Uri collectionUri,
            String relativePath,
            String name) {
        Cursor c = null;
        try {
            c = resolver.query(
                collectionUri,
                new String[]{ MediaStore.MediaColumns._ID },
                MediaStore.MediaColumns.DISPLAY_NAME + "=? AND relative_path LIKE ?",
                new String[]{ name, relativePath + "%" },
                null
            );
            return c != null && c.moveToFirst();
        } catch (Exception ignored) {
            return false;
        } finally {
            if (c != null) {
                try { c.close(); } catch (Exception ignored) {}
            }
        }
    }

    private boolean fileAlreadyExistsInDaghta(String subFolder, String name) {
        if (name == null || name.isEmpty()) return false;
        try {
            File f1 = new File(new File(Environment.getExternalStorageDirectory(), "Daghta"), subFolder + "/" + name);
            if (f1.exists() && f1.length() > 0) return true;
        } catch (Exception ignored) {}
        try {
            File f2 = new File(
                new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Daghta"),
                subFolder + "/" + name
            );
            if (f2.exists() && f2.length() > 0) return true;
        } catch (Exception ignored) {}
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver resolver = getContentResolver();
            if (mediaStoreNameExists(
                    resolver,
                    Uri.parse("content://media/external/downloads"),
                    Environment.DIRECTORY_DOWNLOADS + "/Daghta/" + subFolder,
                    name)) {
                return true;
            }
            if ("Images".equals(subFolder) && mediaStoreNameExists(
                    resolver,
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    Environment.DIRECTORY_PICTURES + "/Daghta/Images",
                    name)) {
                return true;
            }
        }
        return false;
    }

    // نقل آمن للملفات القديمة من مجلد ManzomaLawyer إلى مجلد Daghta/<Images|PDF>
    // - يتحقق من عدم وجود ملف بنفس الاسم لتجنب التكرار أو الاستبدال.
    // - يتحقق من مطابقة حجم النسخة الجديدة قبل حذف النسخة القديمة.
    private boolean legacyMigrationRunning = false;

    private synchronized void migrateLegacyManzomaLawyerFolderAsync() {
        if (legacyMigrationRunning) return;
        legacyMigrationRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    migrateLegacyFilesFromFileSystem();
                    if (Build.VERSION.SDK_INT >= 29) {
                        migrateLegacyImagesFromMediaStore();
                    }
                } catch (Throwable ignored) {
                } finally {
                    legacyMigrationRunning = false;
                }
            }
        }).start();
    }

    private void migrateLegacyFilesFromFileSystem() {
        try {
            File oldDir = new File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "ManzomaLawyer"
            );
            if (!oldDir.exists() || !oldDir.isDirectory()) return;
            File[] files = oldDir.listFiles();
            if (files == null || files.length == 0) return;

            for (File oldFile : files) {
                if (oldFile == null || !oldFile.isFile() || oldFile.length() <= 0) continue;
                String name = oldFile.getName();
                String lower = name.toLowerCase(Locale.US);
                boolean isPdf = lower.endsWith(".pdf");
                boolean isImg = lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                    || lower.endsWith(".png") || lower.endsWith(".webp");
                if (!isPdf && !isImg) continue;

                String subFolder = isPdf ? "PDF" : "Images";
                String mime = isPdf ? "application/pdf" : "image/jpeg";

                // عدم الاستبدال أو إنشاء نسخ مكررة إذا وُجد ملف بالاسم نفسه مسبقاً
                if (fileAlreadyExistsInDaghta(subFolder, name)) {
                    continue;
                }

                try {
                    byte[] raw = readAllBytesFromUri(Uri.fromFile(oldFile));
                    if (raw.length != oldFile.length() || raw.length <= 0) continue;

                    SavedResult migrated = saveToDaghtaFolder(raw, name, subFolder, mime, isImg);
                    boolean verified = (migrated != null && migrated.sizeBytes == raw.length)
                        && ((migrated.file != null && migrated.file.exists() && migrated.file.length() == raw.length)
                            || (migrated.contentUri != null && verifyUriSizeMatches(migrated.contentUri, raw.length)));
                    if (verified) {
                        oldFile.delete();
                    }
                } catch (Exception ignored) {}
            }

            File[] remaining = oldDir.listFiles();
            if (remaining != null && remaining.length == 0) {
                oldDir.delete();
            }
        } catch (Exception ignored) {}
    }

    private void migrateLegacyImagesFromMediaStore() {
        Cursor c = null;
        try {
            ContentResolver resolver = getContentResolver();
            Uri collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            c = resolver.query(
                collection,
                new String[]{
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.MIME_TYPE,
                    "relative_path"
                },
                "relative_path LIKE ?",
                new String[]{ "%ManzomaLawyer%" },
                null
            );
            if (c == null) return;
            while (c.moveToNext()) {
                long id = c.getLong(0);
                String name = c.getString(1);
                long size = c.getLong(2);
                String mime = c.getString(3);
                if (name == null || name.isEmpty() || size <= 0) continue;
                if (fileAlreadyExistsInDaghta("Images", name)) continue;

                Uri oldUri = Uri.withAppendedPath(collection, String.valueOf(id));
                try {
                    byte[] raw = readAllBytesFromUri(oldUri);
                    if (raw.length <= 0 || raw.length != size) continue;
                    String effectiveMime = (mime != null && !mime.isEmpty()) ? mime : "image/jpeg";
                    SavedResult migrated = saveToDaghtaFolder(raw, name, "Images", effectiveMime, true);
                    boolean verified = (migrated != null && migrated.sizeBytes == raw.length)
                        && ((migrated.file != null && migrated.file.exists() && migrated.file.length() == raw.length)
                            || (migrated.contentUri != null && verifyUriSizeMatches(migrated.contentUri, raw.length)));
                    if (verified) {
                        resolver.delete(oldUri, null, null);
                    }
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                try { c.close(); } catch (Exception ignored) {}
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (activeDocReviewDialog != null && activeDocReviewDialog.isShowing()) {
            try {
                activeDocReviewDialog.dismiss();
            } catch (Exception ignored) {}
            activeDocReviewDialog = null;
        }
        if (hideToastRunnable != null) {
            toastHandler.removeCallbacks(hideToastRunnable);
            hideToastRunnable = null;
        }
        super.onDestroy();
    }
}
