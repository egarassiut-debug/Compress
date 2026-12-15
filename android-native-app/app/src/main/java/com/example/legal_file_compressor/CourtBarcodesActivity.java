package com.example.legal_file_compressor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StrictMode;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * الخدمة السادسة المستقلة: «باركود جميع محاكم مصر».
 * - شاشة مستقلة تماماً عن قارئ الباركود وعن قائمة البوابات الرسمية.
 * - تعمل أوفلاين 100% لعرض والبحث وحفظ ومشاركة الباركودات الموثقة المحفوظة.
 * - لا تُنشئ أي باركودات أو روابط وهمية؛ المحاكم غير الموثقة بعد تُعرض بوضوح كـ «غير متاحة حالياً».
 * - لا تمسح الباركود تلقائياً، بل تعرضه بحجم واضح قابل للمسح بكاميرا هاتف آخر.
 */
public class CourtBarcodesActivity extends Activity {

    private static final String CATEGORY_ALL = "all";
    private static final int REQ_SUGGEST_IMAGE = 601;

    private TextView tvSyncInfo;
    private TextView tvCountSummary;
    private TextView tvEmpty;
    private EditText etSearch;
    private LinearLayout layoutCategories;
    private ListView listView;
    private Button btnBack;
    private Button btnUpdate;
    private Button btnSuggest;

    private CourtBarcodeItem.LibrarySnapshot librarySnapshot;
    private final List<CourtBarcodeItem> filteredCourts = new ArrayList<CourtBarcodeItem>();
    private CourtListAdapter listAdapter;
    private String selectedCategoryId = CATEGORY_ALL;
    private String searchQuery = "";

    private LruCache<String, Bitmap> qrThumbCache;
    private final QRCodeWriter qrWriter = new QRCodeWriter();

    private Uri pendingSuggestImageUri = null;
    private TextView pendingSuggestImageStatus = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().build());
        } catch (Throwable ignored) {}

        setContentView(R.layout.activity_court_barcodes);

        qrThumbCache = new LruCache<String, Bitmap>(24);

        tvSyncInfo = (TextView) findViewById(R.id.tv_courts_sync_info);
        tvCountSummary = (TextView) findViewById(R.id.tv_courts_count_summary);
        tvEmpty = (TextView) findViewById(R.id.tv_courts_empty);
        etSearch = (EditText) findViewById(R.id.et_courts_search);
        layoutCategories = (LinearLayout) findViewById(R.id.layout_courts_categories);
        listView = (ListView) findViewById(R.id.lv_courts_list);
        btnBack = (Button) findViewById(R.id.btn_courts_back);
        btnUpdate = (Button) findViewById(R.id.btn_courts_update);
        btnSuggest = (Button) findViewById(R.id.btn_courts_suggest);

        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnUpdate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLibraryUpdateDialog();
            }
        });

        btnSuggest.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSuggestBarcodeDialog(null);
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString() : "";
                applyFilters();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        listAdapter = new CourtListAdapter();
        listView.setAdapter(listAdapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < filteredCourts.size()) {
                    showCourtDetailDialog(filteredCourts.get(position));
                }
            }
        });

        reloadLibraryAndRender();
    }

    @Override
    protected void onDestroy() {
        if (qrThumbCache != null) {
            qrThumbCache.evictAll();
        }
        super.onDestroy();
    }

    private void reloadLibraryAndRender() {
        librarySnapshot = CourtBarcodeRepository.loadLibrary(this);
        String syncDate = CourtBarcodeRepository.getLastSyncDisplay(this, librarySnapshot.lastUpdated);
        tvSyncInfo.setText("مكتبة محلية أوفلاين (v" + librarySnapshot.libraryVersion + ") • آخر مراجعة: " + syncDate);
        buildCategoryChips();
        applyFilters();
    }

    private void buildCategoryChips() {
        layoutCategories.removeAllViews();
        addCategoryChip(CATEGORY_ALL, "الكل");
        for (CourtBarcodeItem.CategoryDef cat : librarySnapshot.categories) {
            addCategoryChip(cat.id, cat.label);
        }
        refreshCategoryChipSelection();
    }

    private void addCategoryChip(final String categoryId, String label) {
        float density = getResources().getDisplayMetrics().density;
        int marginPx = Math.round(4f * density);
        int padHPx = Math.round(12f * density);
        int heightPx = Math.round(34f * density);

        Button chip = new Button(this);
        chip.setTag(categoryId);
        chip.setText(label);
        chip.setTextSize(11.5f);
        chip.setTypeface(null, Typeface.BOLD);
        chip.setAllCaps(false);
        chip.setPadding(padHPx, 0, padHPx, 0);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, heightPx);
        lp.setMargins(marginPx, 0, marginPx, 0);
        chip.setLayoutParams(lp);

        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectedCategoryId = categoryId;
                refreshCategoryChipSelection();
                applyFilters();
            }
        });
        layoutCategories.addView(chip);
    }

    private void refreshCategoryChipSelection() {
        for (int i = 0; i < layoutCategories.getChildCount(); i++) {
            View child = layoutCategories.getChildAt(i);
            if (!(child instanceof Button)) continue;
            Button chip = (Button) child;
            boolean isSelected = selectedCategoryId.equals(chip.getTag());
            chip.setBackgroundResource(isSelected ? R.drawable.bg_card_navy : R.drawable.bg_portal_card);
            chip.setTextColor(isSelected ? Color.WHITE : Color.parseColor("#0F2557"));
        }
    }

    private void applyFilters() {
        filteredCourts.clear();
        String normQuery = CourtBarcodeRepository.normalizeArabic(searchQuery);

        int verifiedInFilter = 0;
        for (CourtBarcodeItem item : librarySnapshot.courts) {
            if (!CATEGORY_ALL.equals(selectedCategoryId) && !selectedCategoryId.equals(item.categoryId)) {
                continue;
            }
            if (!normQuery.isEmpty()) {
                String normName = CourtBarcodeRepository.normalizeArabic(item.courtName);
                String normGov = CourtBarcodeRepository.normalizeArabic(item.governorate);
                String normCat = CourtBarcodeRepository.normalizeArabic(item.categoryLabel);
                String normAuth = CourtBarcodeRepository.normalizeArabic(item.relatedAuthority);
                if (!normName.contains(normQuery)
                        && !normGov.contains(normQuery)
                        && !normCat.contains(normQuery)
                        && !normAuth.contains(normQuery)) {
                    continue;
                }
            }
            filteredCourts.add(item);
            if (item.isVerified()) {
                verifiedInFilter++;
            }
        }

        tvCountSummary.setText(
            "النتائج: " + filteredCourts.size()
            + " جهة/محكمة (موثق بباركود: " + verifiedInFilter
            + " | بانتظار الاعتماد: " + (filteredCourts.size() - verifiedInFilter) + ")"
        );
        tvEmpty.setVisibility(filteredCourts.isEmpty() ? View.VISIBLE : View.GONE);
        listAdapter.notifyDataSetChanged();
    }

    private Bitmap getOrCreateQrBitmap(String payload, int sizePx, boolean useCache) {
        if (payload == null || payload.trim().isEmpty()) {
            return null;
        }
        String key = payload + "_" + sizePx;
        if (useCache && qrThumbCache != null) {
            Bitmap cached = qrThumbCache.get(key);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
        }
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<EncodeHintType, Object>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 2);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);

            BitMatrix matrix = qrWriter.encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
            int w = matrix.getWidth();
            int h = matrix.getHeight();
            int[] pixels = new int[w * h];
            for (int y = 0; y < h; y++) {
                int rowOffset = y * w;
                for (int x = 0; x < w; x++) {
                    pixels[rowOffset + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.setPixels(pixels, 0, w, 0, 0, w, h);
            if (useCache && qrThumbCache != null) {
                qrThumbCache.put(key, bmp);
            }
            return bmp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Bitmap buildShareableQrBitmap(CourtBarcodeItem item) {
        Bitmap qr = getOrCreateQrBitmap(item.qrPayload, 760, false);
        if (qr == null) return null;

        int canvasW = 880;
        int headerH = 120;
        int padding = 60;
        int canvasH = headerH + qr.getHeight() + padding;

        Bitmap out = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.WHITE);

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.parseColor("#0F2557"));
        titlePaint.setTextSize(34f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titlePaint.setTextAlign(Paint.Align.CENTER);

        Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(Color.parseColor("#475569"));
        subPaint.setTextSize(22f);
        subPaint.setTextAlign(Paint.Align.CENTER);

        canvas.drawText(item.courtName, canvasW / 2f, 56f, titlePaint);
        String sub = item.governorate + (item.hasValidOfficialUrl() ? (" • " + item.officialUrl) : "");
        canvas.drawText(sub, canvasW / 2f, 96f, subPaint);

        float qrLeft = (canvasW - qr.getWidth()) / 2f;
        canvas.drawBitmap(qr, qrLeft, headerH, null);
        if (!qr.isRecycled()) {
            qr.recycle();
        }
        return out;
    }

    private void showCourtDetailDialog(final CourtBarcodeItem item) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View root = LayoutInflater.from(this).inflate(R.layout.dialog_court_barcode_detail, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int marginPx = Math.round(28 * getResources().getDisplayMetrics().density);
            dialog.getWindow().setLayout(Math.max(290, screenW - marginPx), WindowManager.LayoutParams.WRAP_CONTENT);
        }

        TextView tvName = (TextView) root.findViewById(R.id.tv_detail_court_name);
        TextView tvAuthority = (TextView) root.findViewById(R.id.tv_detail_authority);
        TextView tvMeta = (TextView) root.findViewById(R.id.tv_detail_meta);
        View qrFrame = root.findViewById(R.id.layout_detail_qr_frame);
        ImageView ivLargeQr = (ImageView) root.findViewById(R.id.iv_detail_qr_large);
        View layoutUnavailable = root.findViewById(R.id.layout_detail_unavailable);
        TextView tvSource = (TextView) root.findViewById(R.id.tv_detail_source);
        Button btnOpenUrl = (Button) root.findViewById(R.id.btn_detail_open_url);
        View layoutImageActions = root.findViewById(R.id.layout_detail_image_actions);
        Button btnSaveQr = (Button) root.findViewById(R.id.btn_detail_save_qr);
        Button btnShareQr = (Button) root.findViewById(R.id.btn_detail_share_qr);
        Button btnSuggestForCourt = (Button) root.findViewById(R.id.btn_detail_suggest_for_court);
        Button btnClose = (Button) root.findViewById(R.id.btn_detail_close);

        tvName.setText(item.courtName);
        tvAuthority.setText(item.relatedAuthority.isEmpty() ? item.categoryLabel : item.relatedAuthority);
        tvMeta.setText(item.governorate + " • " + item.categoryLabel);

        StringBuilder sourceInfo = new StringBuilder();
        sourceInfo.append("المصدر: ").append(item.source.isEmpty() ? "غير محدد" : item.source);
        if (!item.verifiedDate.isEmpty()) {
            sourceInfo.append("\nتاريخ آخر مراجعة: ").append(item.verifiedDate);
        }
        tvSource.setText(sourceInfo.toString());

        if (item.isVerified()) {
            final Bitmap largeQr = getOrCreateQrBitmap(item.qrPayload, 640, false);
            if (largeQr != null) {
                ivLargeQr.setImageBitmap(largeQr);
                qrFrame.setVisibility(View.VISIBLE);
                layoutUnavailable.setVisibility(View.GONE);
                layoutImageActions.setVisibility(View.VISIBLE);
                btnSuggestForCourt.setVisibility(View.GONE);
            } else {
                qrFrame.setVisibility(View.GONE);
                layoutUnavailable.setVisibility(View.VISIBLE);
                layoutImageActions.setVisibility(View.GONE);
            }

            if (item.hasValidOfficialUrl()) {
                btnOpenUrl.setVisibility(View.VISIBLE);
                btnOpenUrl.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openCourtOfficialUrl(item.officialUrl);
                    }
                });
            } else {
                btnOpenUrl.setVisibility(View.GONE);
            }

            btnSaveQr.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    saveCourtBarcodeImage(item);
                }
            });

            btnShareQr.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    shareCourtBarcodeImage(item);
                }
            });
        } else {
            qrFrame.setVisibility(View.GONE);
            layoutUnavailable.setVisibility(View.VISIBLE);
            btnOpenUrl.setVisibility(View.GONE);
            layoutImageActions.setVisibility(View.GONE);
            btnSuggestForCourt.setVisibility(View.VISIBLE);
            btnSuggestForCourt.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    showSuggestBarcodeDialog(item);
                }
            });
        }

        btnClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        dialog.show();
    }

    private void openCourtOfficialUrl(String url) {
        if (url == null || url.trim().isEmpty()) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح الرابط: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private Uri exportQrPngToMediaStore(CourtBarcodeItem item, String folderSubdir) {
        Bitmap exportBmp = buildShareableQrBitmap(item);
        if (exportBmp == null) return null;
        String safeId = (item.id != null && !item.id.isEmpty())
            ? item.id.replaceAll("[^A-Za-z0-9_]", "_")
            : "court_qr";
        String fileName = "Daghta_QR_" + safeId + "_" + System.currentTimeMillis() + ".png";

        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver resolver = getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + folderSubdir);
                Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) return null;
                OutputStream os = null;
                try {
                    os = resolver.openOutputStream(uri);
                    if (os == null) return null;
                    exportBmp.compress(Bitmap.CompressFormat.PNG, 100, os);
                    os.flush();
                } finally {
                    if (os != null) {
                        try { os.close(); } catch (Exception ignored) {}
                    }
                }
                return uri;
            } else {
                File picDir = new File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    folderSubdir
                );
                if (!picDir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    picDir.mkdirs();
                }
                File outFile = new File(picDir, fileName);
                FileOutputStream fos = null;
                try {
                    fos = new FileOutputStream(outFile);
                    exportBmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.flush();
                } finally {
                    if (fos != null) {
                        try { fos.close(); } catch (Exception ignored) {}
                    }
                }
                MediaScannerConnection.scanFile(this, new String[]{ outFile.getAbsolutePath() }, new String[]{ "image/png" }, null);
                return Uri.fromFile(outFile);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (!exportBmp.isRecycled()) {
                exportBmp.recycle();
            }
        }
    }

    private void saveCourtBarcodeImage(CourtBarcodeItem item) {
        Uri savedUri = exportQrPngToMediaStore(item, "Daghta_Courts");
        if (savedUri != null) {
            Toast.makeText(this, "تم حفظ صورة باركود «" + item.courtName + "» في المعرض", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "تعذر حفظ الصورة. يرجى التأكد من أذونات التخزين.", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareCourtBarcodeImage(CourtBarcodeItem item) {
        Uri shareUri = exportQrPngToMediaStore(item, "Daghta_Courts");
        if (shareUri == null) {
            // خطة احتياطية: حفظ في ذاكرة التطبيق المؤقتة للمشاركة
            Bitmap exportBmp = buildShareableQrBitmap(item);
            if (exportBmp != null) {
                try {
                    File tmpFile = new File(getExternalCacheDir() != null ? getExternalCacheDir() : getCacheDir(),
                        "Daghta_Court_QR.png");
                    FileOutputStream fos = new FileOutputStream(tmpFile);
                    exportBmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.close();
                    shareUri = Uri.fromFile(tmpFile);
                } catch (Exception ignored) {
                } finally {
                    if (!exportBmp.isRecycled()) {
                        exportBmp.recycle();
                    }
                }
            }
        }
        if (shareUri == null) {
            Toast.makeText(this, "تعذر تجهيز صورة الباركود للمشاركة", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("image/png");
            shareIntent.putExtra(Intent.EXTRA_STREAM, shareUri);
            String caption = item.courtName + " (" + item.governorate + ")";
            if (item.hasValidOfficialUrl()) {
                caption += "\n" + item.officialUrl;
            }
            shareIntent.putExtra(Intent.EXTRA_TEXT, caption);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "مشاركة باركود المحكمة عبر:"));
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح قائمة المشاركة: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showLibraryUpdateDialog() {
        CourtBarcodeRepository.SyncOutcome outcome = CourtBarcodeRepository.checkLibraryUpdate(this);

        StringBuilder msg = new StringBuilder();
        msg.append("إصدار المكتبة الحالية: ").append(librarySnapshot.libraryVersion).append("\n");
        msg.append("إجمالي المحاكم/الجهات: ").append(outcome.totalCount).append("\n");
        msg.append("• باركودات موثقة وجاهزة: ").append(outcome.verifiedCount).append("\n");
        msg.append("• محاكم بانتظار اعتماد باركودها: ").append(outcome.unavailableCount).append("\n");
        msg.append("آخر مراجعة / تحديث: ").append(outcome.timestamp).append("\n\n");
        msg.append(outcome.message);

        new AlertDialog.Builder(this)
            .setTitle("تحديث مكتبة باركود المحاكم")
            .setMessage(msg.toString())
            .setPositiveButton("حسناً", null)
            .show();
    }

    private void showSuggestBarcodeDialog(CourtBarcodeItem prefillCourt) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View root = LayoutInflater.from(this).inflate(R.layout.dialog_suggest_court_barcode, null);
        dialog.setContentView(root);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int marginPx = Math.round(24 * getResources().getDisplayMetrics().density);
            dialog.getWindow().setLayout(Math.max(290, screenW - marginPx), WindowManager.LayoutParams.WRAP_CONTENT);
        }

        final EditText etCourtName = (EditText) root.findViewById(R.id.et_suggest_court_name);
        final EditText etGovernorate = (EditText) root.findViewById(R.id.et_suggest_governorate);
        final Spinner spCategory = (Spinner) root.findViewById(R.id.sp_suggest_category);
        Button btnPickImage = (Button) root.findViewById(R.id.btn_suggest_pick_image);
        final TextView tvImageStatus = (TextView) root.findViewById(R.id.tv_suggest_image_status);
        final EditText etUrl = (EditText) root.findViewById(R.id.et_suggest_url);
        final EditText etNotes = (EditText) root.findViewById(R.id.et_suggest_notes);
        Button btnSubmit = (Button) root.findViewById(R.id.btn_suggest_submit);
        Button btnCancel = (Button) root.findViewById(R.id.btn_suggest_cancel);

        pendingSuggestImageUri = null;
        pendingSuggestImageStatus = tvImageStatus;

        ArrayAdapter<CourtBarcodeItem.CategoryDef> catAdapter = new ArrayAdapter<CourtBarcodeItem.CategoryDef>(
            this, android.R.layout.simple_spinner_item, librarySnapshot.categories);
        catAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCategory.setAdapter(catAdapter);

        if (prefillCourt != null) {
            etCourtName.setText(prefillCourt.courtName);
            etGovernorate.setText(prefillCourt.governorate);
            for (int i = 0; i < librarySnapshot.categories.size(); i++) {
                if (librarySnapshot.categories.get(i).id.equals(prefillCourt.categoryId)) {
                    spCategory.setSelection(i);
                    break;
                }
            }
        }

        btnPickImage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType("image/*");
                    pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(pick, REQ_SUGGEST_IMAGE);
                } catch (Exception e) {
                    try {
                        Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                        fallback.setType("image/*");
                        startActivityForResult(Intent.createChooser(fallback, "اختر صورة الباركود"), REQ_SUGGEST_IMAGE);
                    } catch (Exception ignored) {
                        Toast.makeText(CourtBarcodesActivity.this, "تعذر فتح منتقي الصور", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });

        btnSubmit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String courtName = etCourtName.getText().toString().trim();
                String governorate = etGovernorate.getText().toString().trim();
                String url = etUrl.getText().toString().trim();
                String notes = etNotes.getText().toString().trim();

                if (courtName.isEmpty() || governorate.isEmpty()) {
                    Toast.makeText(CourtBarcodesActivity.this, "يرجى كتابة اسم المحكمة والمحافظة", Toast.LENGTH_SHORT).show();
                    return;
                }

                CourtBarcodeItem.CategoryDef cat = (CourtBarcodeItem.CategoryDef) spCategory.getSelectedItem();
                String catLabel = cat != null ? cat.label : "أخرى";
                submitCourtSuggestionToAdmin(courtName, governorate, catLabel, url, notes, pendingSuggestImageUri);
                dialog.dismiss();
            }
        });

        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pendingSuggestImageUri = null;
                pendingSuggestImageStatus = null;
                dialog.dismiss();
            }
        });

        dialog.show();
    }

    private void submitCourtSuggestionToAdmin(
            String courtName,
            String governorate,
            String categoryLabel,
            String url,
            String notes,
            Uri imageUri) {
        String adminEmail = getString(R.string.brand_email);
        String subject = "اقتراح باركود محكمة جديد - تطبيق ضغطة";
        StringBuilder body = new StringBuilder();
        body.append("اقتراح باركود محكمة للمراجعة والاعتماد من Al-Hawai Tech:\n\n");
        body.append("• اسم المحكمة: ").append(courtName).append("\n");
        body.append("• المحافظة: ").append(governorate).append("\n");
        body.append("• نوع المحكمة: ").append(categoryLabel).append("\n");
        body.append("• الرابط المرفق: ").append(url.isEmpty() ? "(غير مرفق)" : url).append("\n");
        body.append("• ملاحظات: ").append(notes.isEmpty() ? "(لا توجد)" : notes).append("\n\n");
        body.append("تنبيه: لا يُنشر هذا السجل إلا بعد المراجعة الإدارية والتحقق من المصدر الرسمي.");

        try {
            if (imageUri != null) {
                Intent sendIntent = new Intent(Intent.ACTION_SEND);
                sendIntent.setType("image/*");
                sendIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{ adminEmail });
                sendIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
                sendIntent.putExtra(Intent.EXTRA_TEXT, body.toString());
                sendIntent.putExtra(Intent.EXTRA_STREAM, imageUri);
                sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(Intent.createChooser(sendIntent, "إرسال الاقتراح إلى إدارة Al-Hawai Tech عبر:"));
            } else {
                Uri mailto = Uri.parse("mailto:" + adminEmail
                    + "?subject=" + Uri.encode(subject)
                    + "&body=" + Uri.encode(body.toString()));
                Intent emailIntent = new Intent(Intent.ACTION_SENDTO, mailto);
                emailIntent.putExtra(Intent.EXTRA_EMAIL, new String[]{ adminEmail });
                emailIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
                emailIntent.putExtra(Intent.EXTRA_TEXT, body.toString());
                startActivity(emailIntent);
            }
        } catch (ActivityNotFoundException e) {
            Toast.makeText(
                this,
                "لا يوجد تطبيق بريد مثبت لإرسال الاقتراح إلى (" + adminEmail + ")",
                Toast.LENGTH_LONG
            ).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذر تجهيز الإرسال: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SUGGEST_IMAGE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            pendingSuggestImageUri = data.getData();
            if (pendingSuggestImageStatus != null) {
                pendingSuggestImageStatus.setText("تم إرفاق صورة بنجاح ✓");
                pendingSuggestImageStatus.setTextColor(Color.parseColor("#1B6B4A"));
            }
        }
    }

    private class CourtListAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return filteredCourts.size();
        }

        @Override
        public Object getItem(int position) {
            return filteredCourts.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            if (row == null) {
                row = LayoutInflater.from(CourtBarcodesActivity.this)
                    .inflate(R.layout.item_court_barcode_card, parent, false);
            }

            CourtBarcodeItem item = filteredCourts.get(position);
            ImageView ivThumb = (ImageView) row.findViewById(R.id.iv_court_qr_thumb);
            TextView tvPlaceholder = (TextView) row.findViewById(R.id.tv_court_qr_placeholder);
            TextView tvName = (TextView) row.findViewById(R.id.tv_court_name);
            TextView tvMeta = (TextView) row.findViewById(R.id.tv_court_meta);
            TextView tvStatus = (TextView) row.findViewById(R.id.tv_court_status);
            TextView tvDate = (TextView) row.findViewById(R.id.tv_court_verified_date);

            tvName.setText(item.courtName);
            tvMeta.setText(item.governorate + " • " + item.categoryLabel);

            if (item.isVerified()) {
                Bitmap thumb = getOrCreateQrBitmap(item.qrPayload, 160, true);
                if (thumb != null) {
                    ivThumb.setImageBitmap(thumb);
                    ivThumb.setVisibility(View.VISIBLE);
                    tvPlaceholder.setVisibility(View.GONE);
                } else {
                    ivThumb.setVisibility(View.GONE);
                    tvPlaceholder.setVisibility(View.VISIBLE);
                }
                tvStatus.setText("باركود موثق • جاهز للعرض والمسح");
                tvStatus.setTextColor(Color.parseColor("#1B6B4A"));
                if (!item.verifiedDate.isEmpty()) {
                    tvDate.setVisibility(View.VISIBLE);
                    tvDate.setText("آخر مراجعة: " + item.verifiedDate);
                } else {
                    tvDate.setVisibility(View.GONE);
                }
            } else {
                ivThumb.setImageBitmap(null);
                ivThumb.setVisibility(View.GONE);
                tvPlaceholder.setVisibility(View.VISIBLE);
                tvStatus.setText("غير متاح حالياً — بانتظار اعتماد باركود رسمي");
                tvStatus.setTextColor(Color.parseColor("#9A5A1A"));
                tvDate.setVisibility(View.GONE);
            }

            return row;
        }
    }
}
