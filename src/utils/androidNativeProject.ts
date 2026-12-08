export interface AndroidNativeSourceFile {
  name: string;
  path: string;
  language: 'java' | 'xml' | 'gradle' | 'properties' | 'yaml';
  category: 'Java' | 'Manifest & Gradle' | 'Layouts' | 'Resources' | 'CI/CD';
  description: string;
  content: string;
}

export interface AndroidNativeBinaryAsset {
  path: string;
  url: string;
}

const rawJavaFiles = import.meta.glob('../../android-native-app/**/*.java', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

const rawXmlFiles = import.meta.glob('../../android-native-app/**/*.xml', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

const rawGradleFiles = import.meta.glob('../../android-native-app/**/*.gradle', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

const rawPropertiesFiles = import.meta.glob('../../android-native-app/**/*.{properties,pro}', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

const rawWorkflowFiles = import.meta.glob('../../.github/workflows/build_daghta_updated_apk.yml', {
  query: '?raw',
  import: 'default',
  eager: true,
}) as Record<string, string>;

const binaryAssetModules = import.meta.glob('../../android-native-app/**/*.png', {
  query: '?url',
  import: 'default',
  eager: true,
}) as Record<string, string>;

const FILE_DESCRIPTIONS: Record<string, string> = {
  'app/src/main/java/com/example/legal_file_compressor/MainActivity.java':
    'الشاشة الرئيسية، خدمات ضغط الصور وPDF ودمجها (< 500 KB)، ونافذة البوابات القانونية الـ 10.',
  'app/src/main/java/com/example/legal_file_compressor/QrScannerActivity.java':
    'شاشة قراءة الباركود وQR Code أوفلاين عبر ZXing MultiFormatReader مع النسخ وفتح الروابط.',
  'app/src/main/AndroidManifest.xml':
    'بيان تطبيق أندرويد الفعلي: الأذونات (الكاميرا، التخزين، الإنترنت) وتسجيل MainActivity وQrScannerActivity.',
  'app/build.gradle':
    'إعدادات بناء التطبيق: Package ID وversionCode 5 (v3.2.0) ومكتبة com.google.zxing:core:3.5.3.',
  'app/proguard-rules.pro':
    'قواعد ProGuard/R8 المجهزة لبناء Release / AAB المستقبلي.',
  'build.gradle': 'ملف Gradle الرئيسي للمشروع (Android Gradle Plugin 8.3.2).',
  'settings.gradle': 'تعريف اسم المشروع (Daghta) وتضمين وحدة :app.',
  'gradle.properties': 'خصائص ذاكرة البناء وإعدادات Gradle.',
  'app/src/main/res/layout/activity_main.xml':
    'تصميم الواجهة الرئيسية للخدمات الخمس بالألوان الهادئة وتذييل Al-Hawai Tech.',
  'app/src/main/res/layout/activity_qr_scanner.xml':
    'واجهة الكاميرا المخصصة لقراءة QR Code والباركود الخطي مع الفلاش ونتائج الفحص.',
  'app/src/main/res/layout/dialog_legal_portals.xml':
    'تصميم نافذة البوابات القانونية المنبثقة (عمود واحد بـ 10 بطاقات وزر إغلاق سفلي).',
  'app/src/main/res/layout/item_legal_portal_card.xml':
    'قالب البطاقة المدمجة الواحدة داخل نافذة البوابات القانونية.',
  'app/src/main/res/values/strings.xml':
    'النصوص العربية المعتمدة للتطبيق والخدمات الخمس وتذييل Al-Hawai Tech.',
  'app/src/main/res/values/colors.xml': 'لوحة الألوان الهادئة الرسمية لتطبيق ضغطة.',
  'app/src/main/res/values/styles.xml': 'الأنماط والثيم الأساسي للتطبيق.',
  '.github/workflows/build_daghta_updated_apk.yml':
    'مسار البناء الآلي على GitHub Actions لإنتاج daghta-updated.apk والتحقق من مكوناته.',
};

const PRIORITY_ORDER: string[] = [
  'app/src/main/java/com/example/legal_file_compressor/MainActivity.java',
  'app/src/main/java/com/example/legal_file_compressor/QrScannerActivity.java',
  'app/src/main/AndroidManifest.xml',
  'app/build.gradle',
  'app/proguard-rules.pro',
  'app/src/main/res/layout/activity_main.xml',
  'app/src/main/res/layout/activity_qr_scanner.xml',
  'app/src/main/res/layout/dialog_legal_portals.xml',
  'app/src/main/res/layout/item_legal_portal_card.xml',
  'app/src/main/res/values/strings.xml',
  'app/src/main/res/values/colors.xml',
  'app/src/main/res/values/styles.xml',
  'build.gradle',
  'settings.gradle',
  'gradle.properties',
  '.github/workflows/build_daghta_updated_apk.yml',
];

function normalizeAndroidPath(globKey: string): string {
  if (globKey.includes('/.github/')) {
    return globKey.replace(/^.*\/(\.github\/)/, '$1');
  }
  return globKey.replace(/^.*\/android-native-app\//, '');
}

function getFileMetadata(
  relPath: string,
): Pick<AndroidNativeSourceFile, 'language' | 'category' | 'description'> {
  const name = relPath.split('/').pop() || relPath;

  if (relPath.endsWith('.java')) {
    return {
      language: 'java',
      category: 'Java',
      description: FILE_DESCRIPTIONS[relPath] || `كود جافا الأصلي (${name})`,
    };
  }
  if (relPath.endsWith('.gradle')) {
    return {
      language: 'gradle',
      category: 'Manifest & Gradle',
      description: FILE_DESCRIPTIONS[relPath] || `إعدادات بناء Gradle (${name})`,
    };
  }
  if (relPath.endsWith('.properties') || relPath.endsWith('.pro')) {
    return {
      language: 'properties',
      category: 'Manifest & Gradle',
      description: FILE_DESCRIPTIONS[relPath] || `إعدادات المشروع (${name})`,
    };
  }
  if (relPath.endsWith('.yml') || relPath.endsWith('.yaml')) {
    return {
      language: 'yaml',
      category: 'CI/CD',
      description: FILE_DESCRIPTIONS[relPath] || `إعدادات GitHub Actions (${name})`,
    };
  }
  if (relPath.endsWith('AndroidManifest.xml')) {
    return {
      language: 'xml',
      category: 'Manifest & Gradle',
      description: FILE_DESCRIPTIONS[relPath] || 'بيان تطبيق أندرويد',
    };
  }
  if (relPath.includes('/res/layout/')) {
    return {
      language: 'xml',
      category: 'Layouts',
      description: FILE_DESCRIPTIONS[relPath] || `تصميم واجهة أندرويد (${name})`,
    };
  }
  return {
    language: 'xml',
    category: 'Resources',
    description: FILE_DESCRIPTIONS[relPath] || `مورد واجهة / رسم XML (${name})`,
  };
}

function buildSourceFiles(): AndroidNativeSourceFile[] {
  const merged: Record<string, string> = {
    ...rawJavaFiles,
    ...rawXmlFiles,
    ...rawGradleFiles,
    ...rawPropertiesFiles,
    ...rawWorkflowFiles,
  };

  const list: AndroidNativeSourceFile[] = Object.entries(merged).map(([key, content]) => {
    const relPath = normalizeAndroidPath(key);
    const name = relPath.split('/').pop() || relPath;
    const meta = getFileMetadata(relPath);
    return {
      name,
      path: relPath,
      language: meta.language,
      category: meta.category,
      description: meta.description,
      content,
    };
  });

  list.sort((a, b) => {
    const idxA = PRIORITY_ORDER.indexOf(a.path);
    const idxB = PRIORITY_ORDER.indexOf(b.path);
    if (idxA !== -1 && idxB !== -1) return idxA - idxB;
    if (idxA !== -1) return -1;
    if (idxB !== -1) return 1;
    return a.path.localeCompare(b.path);
  });

  return list;
}

export const ANDROID_NATIVE_SOURCE_FILES: AndroidNativeSourceFile[] = buildSourceFiles();

export const ANDROID_NATIVE_BINARY_ASSETS: AndroidNativeBinaryAsset[] = Object.entries(
  binaryAssetModules,
).map(([key, url]) => ({
  path: normalizeAndroidPath(key),
  url,
}));
