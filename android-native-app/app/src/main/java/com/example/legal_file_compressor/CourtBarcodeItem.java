package com.example.legal_file_compressor;

import java.util.List;

/**
 * نموذج بيانات محكمة/جهة قضائية داخل مكتبة «باركود جميع محاكم مصر».
 */
public class CourtBarcodeItem {

    public static final String STATUS_VERIFIED = "verified";
    public static final String STATUS_UNAVAILABLE = "unavailable";

    public static class CategoryDef {
        public final String id;
        public final String label;

        public CategoryDef(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public static class LibrarySnapshot {
        public final String libraryVersion;
        public final String lastUpdated;
        public final boolean fromCache;
        public final List<CategoryDef> categories;
        public final List<CourtBarcodeItem> courts;

        public LibrarySnapshot(
                String libraryVersion,
                String lastUpdated,
                boolean fromCache,
                List<CategoryDef> categories,
                List<CourtBarcodeItem> courts) {
            this.libraryVersion = libraryVersion;
            this.lastUpdated = lastUpdated;
            this.fromCache = fromCache;
            this.categories = categories;
            this.courts = courts;
        }

        public int countVerified() {
            int count = 0;
            for (CourtBarcodeItem item : courts) {
                if (item.isVerified()) {
                    count++;
                }
            }
            return count;
        }

        public int countUnavailable() {
            return courts.size() - countVerified();
        }
    }

    public final String id;
    public final String courtName;
    public final String governorate;
    public final String categoryId;
    public final String categoryLabel;
    public final String relatedAuthority;
    public final String qrPayload;
    public final String officialUrl;
    public final String status;
    public final String source;
    public final String verifiedDate;

    public CourtBarcodeItem(
            String id,
            String courtName,
            String governorate,
            String categoryId,
            String categoryLabel,
            String relatedAuthority,
            String qrPayload,
            String officialUrl,
            String status,
            String source,
            String verifiedDate) {
        this.id = id;
        this.courtName = courtName;
        this.governorate = governorate;
        this.categoryId = categoryId;
        this.categoryLabel = categoryLabel;
        this.relatedAuthority = relatedAuthority;
        this.qrPayload = qrPayload;
        this.officialUrl = officialUrl;
        this.status = status;
        this.source = source;
        this.verifiedDate = verifiedDate;
    }

    public boolean isVerified() {
        return STATUS_VERIFIED.equalsIgnoreCase(status)
            && qrPayload != null
            && !qrPayload.trim().isEmpty();
    }

    public boolean hasValidOfficialUrl() {
        if (officialUrl == null) return false;
        String lower = officialUrl.trim().toLowerCase(java.util.Locale.US);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }
}
