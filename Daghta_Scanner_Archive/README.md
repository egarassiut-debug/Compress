# Daghta_Scanner_Archive — أرشيف مشروع الماسح الضوئي المستقل (تطبيق ضغطة)

يحتوي هذا الأرشيف المستقل على **كامل الأعمال والأكواد والموارد والاعتماديات** الخاصة بخدمة تصوير المستندات وتحسينها وضغطها (Document Scanner) في تطبيق **«ضغطة» (Daghta)**، وذلك كما كانت تماماً قبل فصلها عن نسخة الإطلاق الرسمية `Daghta_Launch`.

---

## 1. محتويات الأرشيف (Inventory)

### أ) مكونات Android Native (`android/`)
1. **ملفات Java (`android/java/com/example/legal_file_compressor/`)**:
   - `DocumentScannerActivity.java` — شاشة التصوير والمراجعة والقص اليدوي والتدوير والتوقيع والطابع الزمني والتصدير (`< 500 KB`).
   - `DocumentScannerEngine.java` — محرك كشف الحدود التلقائي، تصحيح المنظور (Homography)، ومعالجة الفلاتر (أصلي، تحسين ذكي، رمادي، أبيض وأسود) وضغط الصور.
   - `CropOverlayView.java` — واجهة سحب نقاط القص الأربع مع عدسة التكبير.
   - `ScannerOverlayView.java` — طبقة الإطار التوجيهي المباشر للكاميرا (فردي، دفعة، كتب، بطاقة، QR).
   - `ScannerOfflineCodeReader.java` — قارئ الرموز المدمج داخل السكانر (ZXing `MultiFormatReader`).
   - `SignaturePadView.java` — لوحة رسم التوقيع الإلكتروني (أزرق، أسود، أحمر).
   - `SignaturePlacementView.java` — تحديد موضع وحجم التوقيع على المستند.
2. **ملفات XML والموارد (`android/res/`)**:
   - `layout/activity_document_scanner.xml`
   - `drawable/bg_scanner_pill_active.xml`
   - `drawable/bg_scanner_pill_dark.xml`
   - `drawable/bg_scanner_shutter.xml`
   - `drawable/ic_service_scanner.xml`
3. **إعدادات مرجعية (`android/config/`)**:
   - `AndroidManifest.xml` (يتضمن تسجيل `.DocumentScannerActivity` وأذونات الكاميرا والتخزين).
   - `strings.xml` (يتضمن `service_4_title` و`service_4_desc`).
   - `build.gradle` (يتضمن الاعتمادية `com.google.zxing:core:3.5.3` وإعدادات SDK).

### ب) مكونات الويب والمحاكي (`web/`)
- `web/src/components/DocumentScannerView.tsx` — واجهة السكانر الكاملة لمحاكي الويب (كاميرا، قص، فلاتر، تصدير صور وPDF).
- `web/src/utils/documentScanner.ts` — محرك معالجة المستندات وكشف الحواف والتحويل لـ PDF في المتصفح.
- `web/src/components/DevScannerSimulator.tsx` — محاكي بيئة التطوير المعزولة.
- `web/src/types/flutterScannerDevCode.ts` — أكواد وحزمة التطوير التجريبية.

### ج) حزم ومصادر التطوير (`dev-scanner/`)
- نسخة كاملة من مجلد `dev-scanner/` (ملفات `android-app` و`flutter-app` و`apk`).

---

## 2. الاعتماديات المطلوبة عند الاستعادة
- **Android**:
  - `implementation 'com.google.zxing:core:3.5.3'` في `app/build.gradle`.
  - إذن `android.permission.CAMERA` وخصائص الكاميرا في `AndroidManifest.xml`.
  - معالجات Android القياسية (`PdfRenderer`, `ExifInterface`, `MediaStore`) دون أي مكتبات ثقيلة خارجية.
- **Web Simulator**:
  - `pdf-lib` (`^1.17.1`), `pdfjs-dist` (`^3.11.174`), `lucide-react`, `react`.

---

## 3. خطوات استعادة السكانر في التحديث المستقبلي
1. **استعادة ملفات Android**:
   - انسخ جميع ملفات `android/java/com/example/legal_file_compressor/*.java` إلى `android-native-app/app/src/main/java/com/example/legal_file_compressor/`.
   - انسخ `android/res/layout/activity_document_scanner.xml` وملفات `android/res/drawable/*.xml` إلى المسارات المقابلة في `android-native-app/app/src/main/res/`.
   - أضف `<activity android:name=".DocumentScannerActivity" android:label="@string/service_4_title" android:exported="false" android:screenOrientation="portrait" />` إلى `AndroidManifest.xml`.
   - أعد إضافة `service_4_title` و`service_4_desc` في `strings.xml` واربط البطاقة المطلوبة في `activity_main.xml` و`MainActivity.java` لفتح `DocumentScannerActivity.class`.
2. **استعادة واجهة الويب (اختياري للمحاكي)**:
   - انسخ `DocumentScannerView.tsx` و`documentScanner.ts` إلى `src/components/` و`src/utils/` وأضف خيار السكانر في `PhoneSimulator.tsx`.
3. **التحقق من السلامة**:
   - راجع ملف `SHA256SUMS.txt` داخل هذا الأرشيف للتأكد من تطابق البصمات مع النسخة الأصلية بنسبة 100%.
