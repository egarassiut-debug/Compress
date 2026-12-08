import JSZip from 'jszip';
import {
  ANDROID_NATIVE_BINARY_ASSETS,
  ANDROID_NATIVE_SOURCE_FILES,
} from './androidNativeProject';

export const NEW_APK_DOWNLOAD_PATH = '/daghta-updated.apk';
export const NEW_APK_FILENAME = 'daghta-updated.apk';

export interface UpdatedApkStatus {
  available: boolean;
  sizeBytes?: number;
}

/**
 * التحقق الفعلي من توفر ملف APK الجديد المبني والمعتمد (daghta-updated.apk)
 * مع ضمان عدم قبول استجابة HTML البديلة (SPA fallback) أو ملف app-debug.apk القديم.
 */
export async function checkUpdatedApkStatus(): Promise<UpdatedApkStatus> {
  try {
    const cacheBuster = `t=${Date.now()}`;
    const headRes = await fetch(`${NEW_APK_DOWNLOAD_PATH}?${cacheBuster}`, {
      method: 'HEAD',
      cache: 'no-store',
    });
    if (!headRes.ok) {
      return { available: false };
    }

    const contentType = (headRes.headers.get('content-type') || '').toLowerCase();
    if (contentType.includes('text/html') || contentType.includes('application/json')) {
      return { available: false };
    }

    const contentLengthHeader = headRes.headers.get('content-length');
    const parsedLength = contentLengthHeader ? Number(contentLengthHeader) : undefined;

    const rangeRes = await fetch(`${NEW_APK_DOWNLOAD_PATH}?${cacheBuster}`, {
      method: 'GET',
      headers: { Range: 'bytes=0-3' },
      cache: 'no-store',
    });
    if (!rangeRes.ok) {
      return { available: false };
    }

    const rangeContentType = (rangeRes.headers.get('content-type') || '').toLowerCase();
    if (rangeContentType.includes('text/html')) {
      return { available: false };
    }

    const buf = await rangeRes.arrayBuffer();
    const bytes = new Uint8Array(buf);
    const isApkZipHeader =
      bytes.length >= 4 &&
      bytes[0] === 0x50 &&
      bytes[1] === 0x4b &&
      bytes[2] === 0x03 &&
      bytes[3] === 0x04;

    if (!isApkZipHeader) {
      return { available: false };
    }

    return {
      available: true,
      sizeBytes:
        typeof parsedLength === 'number' && Number.isFinite(parsedLength) && parsedLength > 0
          ? parsedLength
          : undefined,
    };
  } catch {
    return { available: false };
  }
}

/**
 * تنزيل ملف البناء الجديد (daghta-updated.apk) فقط بعد إنتاجه واعتماده.
 * لا يسمح بتنزيل أي نسخة APK قديمة كبديل.
 */
export async function downloadUpdatedApk(): Promise<boolean> {
  const status = await checkUpdatedApkStatus();
  if (!status.available) {
    return false;
  }

  const a = document.createElement('a');
  a.href = `${NEW_APK_DOWNLOAD_PATH}?v=3.2.0&t=${Date.now()}`;
  a.download = NEW_APK_FILENAME;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  return true;
}

/**
 * تنزيل حزمة المشروع الفعلي Android Native (Java + XML + Gradle + Workflow) بصيغة ZIP.
 */
export async function downloadAndroidNativeProjectZip(): Promise<void> {
  const zip = new JSZip();
  const root = zip.folder('daghta_android_native');
  if (!root) return;

  for (const file of ANDROID_NATIVE_SOURCE_FILES) {
    if (file.path.startsWith('.github/')) {
      root.file(file.path, file.content);
    } else {
      root.file(`android-native-app/${file.path}`, file.content);
    }
  }

  await Promise.all(
    ANDROID_NATIVE_BINARY_ASSETS.map(async (asset) => {
      try {
        const res = await fetch(asset.url);
        if (res.ok) {
          root.file(`android-native-app/${asset.path}`, await res.arrayBuffer());
        }
      } catch (err) {
        console.warn(`Could not fetch ${asset.path} for ZIP:`, err);
      }
    }),
  );

  // تضمين APK الجديد فقط إذا كان مبنياً ومتوفراً بالفعل في public/daghta-updated.apk
  const apkStatus = await checkUpdatedApkStatus();
  if (apkStatus.available) {
    try {
      const apkRes = await fetch(`${NEW_APK_DOWNLOAD_PATH}?t=${Date.now()}`, { cache: 'no-store' });
      if (apkRes.ok) {
        root.file(`APK_DOWNLOAD/${NEW_APK_FILENAME}`, await apkRes.arrayBuffer());
      }
    } catch (err) {
      console.warn('Could not bundle daghta-updated.apk into ZIP:', err);
    }
  }

  root.file(
    'README.md',
    `# تطبيق «ضغطة» (Daghta) — المشروع الأساسي الموحد (Android Native)

تطبيق أندرويد أصلي (Java + Android XML) مخصص للسادة المحامين لتجهيز المستندات والملفات وفق معايير منظومة النيابة العامة وبوابة مصر الرقمية (< 500 KB).

## معلومات الإصدار المعتمد
- **Package ID:** \`com.example.legal_file_compressor\`
- **versionCode:** \`5\`
- **versionName:** \`3.2.0\`
- **البيئة:** Android Native (Java 8 • Gradle 8.6 • AGP 8.3.2 • ZXing Core 3.5.3)

## الخدمات الخمس في إصدار الإطلاق
1. **تصغير حجم الصور** (< 500 KB) بالألوان الكاملة والحفظ في المعرض (\`Pictures/ManzomaLawyer\`).
2. **تصغير حجم ملفات PDF** (< 500 KB) والحفظ في التنزيلات (\`Downloads\`).
3. **دمج الصور في ملف PDF واحد** (< 500 KB) بأبعاد A4 متوازنة.
4. **قراءة الباركود وQR Code** أوفلاين بالكاميرا عبر \`QrScannerActivity\` و\`MultiFormatReader\` (يدعم QR والباركود الخطي EAN-13 / EAN-8 / UPC / Code 128 / Code 39 وغيرها مع النسخ وفتح الروابط).
5. **البوابات القانونية** في نافذة منبثقة بعمود واحد تضم 10 بوابات قضائية وخدمية رسمية.

## مسار البناء السحابي
- \`.github/workflows/build_daghta_updated_apk.yml\` (المخرج النهائي: \`daghta-updated.apk\`)

---
Al-Hawai Tech
alhawitech@gmail.com
`,
  );

  const blob = await zip.generateAsync({ type: 'blob' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'daghta_android_native_project.zip';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
