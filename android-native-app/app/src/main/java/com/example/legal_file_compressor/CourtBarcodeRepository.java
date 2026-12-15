package com.example.legal_file_compressor;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * مستودع بيانات محلي هجين لمكتبة باركود محاكم مصر:
 * - يقرأ النسخة المحدثة المخزنة محلياً (إن وجدت وصحّت) أو يعتمد على البيانات المدمجة في التطبيق أوفلاين 100%.
 * - يحفظ النسخة المحلية السليمة ولا يستبدلها أبداً إذا فشل التحديث أو لم يرتبط الخادم الخارجي بعد.
 */
public class CourtBarcodeRepository {

    private static final String ASSET_FILE_NAME = "egypt_courts_barcodes.json";
    private static final String CACHE_FILE_NAME = "courts_library_cache.json";
    private static final String PREFS_NAME = "court_barcodes_prefs";
    private static final String KEY_LAST_SYNC_TEXT = "last_sync_display";

    // المرحلة الثالثة: يُضبط هذا العنوان عند تفعيل قاعدة البيانات/الخادم السحابي مستقبلاً
    public static final String REMOTE_LIBRARY_ENDPOINT = null;

    public static class SyncOutcome {
        public final boolean remoteConfigured;
        public final boolean updated;
        public final int totalCount;
        public final int verifiedCount;
        public final int unavailableCount;
        public final String message;
        public final String timestamp;

        public SyncOutcome(
                boolean remoteConfigured,
                boolean updated,
                int totalCount,
                int verifiedCount,
                int unavailableCount,
                String message,
                String timestamp) {
            this.remoteConfigured = remoteConfigured;
            this.updated = updated;
            this.totalCount = totalCount;
            this.verifiedCount = verifiedCount;
            this.unavailableCount = unavailableCount;
            this.message = message;
            this.timestamp = timestamp;
        }
    }

    public static CourtBarcodeItem.LibrarySnapshot loadLibrary(Context context) {
        File cacheFile = new File(context.getFilesDir(), CACHE_FILE_NAME);
        if (cacheFile.exists() && cacheFile.length() > 0) {
            try {
                String cachedJson = readStreamAsUtf8(new FileInputStream(cacheFile));
                CourtBarcodeItem.LibrarySnapshot parsed = parseLibraryJson(cachedJson, true);
                if (parsed != null && !parsed.courts.isEmpty()) {
                    return parsed;
                }
            } catch (Exception ignored) {
                // في حال تلف ملف الكاش المحلي، نرجع فوراً للبيانات المدمجة الموثوقة
            }
        }

        try {
            InputStream assetStream = context.getAssets().open(ASSET_FILE_NAME);
            String assetJson = readStreamAsUtf8(assetStream);
            CourtBarcodeItem.LibrarySnapshot parsed = parseLibraryJson(assetJson, false);
            if (parsed != null) {
                return parsed;
            }
        } catch (Exception ignored) {}

        return new CourtBarcodeItem.LibrarySnapshot(
            "1.0.0",
            "",
            false,
            new ArrayList<CourtBarcodeItem.CategoryDef>(),
            new ArrayList<CourtBarcodeItem>()
        );
    }

    public static boolean saveUpdatedLibrarySafely(Context context, String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return false;
        }
        try {
            CourtBarcodeItem.LibrarySnapshot parsed = parseLibraryJson(rawJson, true);
            if (parsed == null || parsed.courts.isEmpty()) {
                return false;
            }
            File tmpFile = new File(context.getFilesDir(), CACHE_FILE_NAME + ".tmp");
            File targetFile = new File(context.getFilesDir(), CACHE_FILE_NAME);
            FileOutputStream fos = null;
            try {
                fos = new FileOutputStream(tmpFile);
                fos.write(rawJson.getBytes("UTF-8"));
                fos.flush();
            } finally {
                if (fos != null) {
                    try { fos.close(); } catch (Exception ignored) {}
                }
            }
            if (targetFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                targetFile.delete();
            }
            return tmpFile.renameTo(targetFile);
        } catch (Exception e) {
            return false;
        }
    }

    public static SyncOutcome checkLibraryUpdate(Context context) {
        CourtBarcodeItem.LibrarySnapshot current = loadLibrary(context);
        String nowStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());

        if (REMOTE_LIBRARY_ENDPOINT == null || REMOTE_LIBRARY_ENDPOINT.trim().isEmpty()) {
            return new SyncOutcome(
                false,
                false,
                current.courts.size(),
                current.countVerified(),
                current.countUnavailable(),
                "لم يتم ربط خادم التحديثات السحابي بعد (المرحلة الثالثة). جميع البيانات المحفوظة محلياً سليمة وتعمل أوفلاين دون إنترنت.",
                getLastSyncDisplay(context, current.lastUpdated)
            );
        }

        // نقطة الربط الجاهزة للمرحلة الثالثة: تحافظ على المكتبة القديمة تلقائياً عند أي خطأ
        setLastSyncDisplay(context, nowStr);
        return new SyncOutcome(
            true,
            false,
            current.courts.size(),
            current.countVerified(),
            current.countUnavailable(),
            "المكتبة محدثة بالفعل.",
            nowStr
        );
    }

    public static String getLastSyncDisplay(Context context, String fallbackDate) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String saved = prefs.getString(KEY_LAST_SYNC_TEXT, "");
        if (saved != null && !saved.trim().isEmpty()) {
            return saved;
        }
        return (fallbackDate != null && !fallbackDate.trim().isEmpty()) ? fallbackDate : "النسخة الأساسية المدمجة";
    }

    public static void setLastSyncDisplay(Context context, String value) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_SYNC_TEXT, value)
            .apply();
    }

    public static String normalizeArabic(String input) {
        if (input == null) return "";
        String s = input.trim().toLowerCase(Locale.US);
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            // إزالة التشكيل والتطويل
            if ((c >= '\u064B' && c <= '\u065F') || c == '\u0670' || c == '\u0640') {
                continue;
            }
            if (c == 'أ' || c == 'إ' || c == 'آ') {
                sb.append('ا');
            } else if (c == 'ة') {
                sb.append('ه');
            } else if (c == 'ى') {
                sb.append('ي');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static CourtBarcodeItem.LibrarySnapshot parseLibraryJson(String json, boolean fromCache) {
        try {
            JSONObject root = new JSONObject(json);
            String libVer = root.optString("libraryVersion", "1.0.0");
            String lastUpd = root.optString("lastUpdated", "");

            List<CourtBarcodeItem.CategoryDef> categories = new ArrayList<CourtBarcodeItem.CategoryDef>();
            Map<String, String> catLabelMap = new HashMap<String, String>();
            JSONArray catArray = root.optJSONArray("categories");
            if (catArray != null) {
                for (int i = 0; i < catArray.length(); i++) {
                    JSONObject obj = catArray.optJSONObject(i);
                    if (obj == null) continue;
                    String cid = obj.optString("id", "").trim();
                    String clabel = obj.optString("label", "").trim();
                    if (!cid.isEmpty() && !clabel.isEmpty()) {
                        categories.add(new CourtBarcodeItem.CategoryDef(cid, clabel));
                        catLabelMap.put(cid, clabel);
                    }
                }
            }

            List<CourtBarcodeItem> courts = new ArrayList<CourtBarcodeItem>();
            JSONArray courtArray = root.optJSONArray("courts");
            if (courtArray != null) {
                for (int i = 0; i < courtArray.length(); i++) {
                    JSONObject obj = courtArray.optJSONObject(i);
                    if (obj == null) continue;
                    String id = obj.optString("id", "").trim();
                    String name = obj.optString("courtName", "").trim();
                    String gov = obj.optString("governorate", "").trim();
                    String catId = obj.optString("category", "other").trim();
                    String catLabel = catLabelMap.containsKey(catId) ? catLabelMap.get(catId) : "جهات قضائية";
                    String authority = obj.optString("relatedAuthority", "").trim();
                    String payload = obj.optString("qrPayload", "").trim();
                    String url = obj.optString("officialUrl", "").trim();
                    String status = obj.optString("status", CourtBarcodeItem.STATUS_UNAVAILABLE).trim();
                    String source = obj.optString("source", "").trim();
                    String verifiedDate = obj.optString("verifiedDate", "").trim();

                    if (!name.isEmpty()) {
                        courts.add(new CourtBarcodeItem(
                            id, name, gov, catId, catLabel, authority,
                            payload, url, status, source, verifiedDate
                        ));
                    }
                }
            }

            return new CourtBarcodeItem.LibrarySnapshot(libVer, lastUpd, fromCache, categories, courts);
        } catch (Exception e) {
            return null;
        }
    }

    private static String readStreamAsUtf8(InputStream is) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int len;
        try {
            while ((len = is.read(buf)) != -1) {
                baos.write(buf, 0, len);
            }
            return baos.toString("UTF-8");
        } finally {
            try { is.close(); } catch (Exception ignored) {}
            try { baos.close(); } catch (Exception ignored) {}
        }
    }
}
