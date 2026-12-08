import React, { useEffect, useMemo, useState } from 'react';
import {
  Copy,
  Check,
  Download,
  FileCode,
  FolderTree,
  Package,
  Clock,
  Info,
} from 'lucide-react';
import {
  ANDROID_NATIVE_SOURCE_FILES,
  AndroidNativeSourceFile,
} from '../utils/androidNativeProject';
import {
  checkUpdatedApkStatus,
  downloadAndroidNativeProjectZip,
  downloadUpdatedApk,
  NEW_APK_FILENAME,
  UpdatedApkStatus,
} from '../utils/zipGenerator';

type CategoryFilter = 'الكل' | AndroidNativeSourceFile['category'];

const CATEGORIES: CategoryFilter[] = [
  'الكل',
  'Java',
  'Manifest & Gradle',
  'Layouts',
  'Resources',
  'CI/CD',
];

export const CodeViewer: React.FC = () => {
  const [selectedCategory, setSelectedCategory] = useState<CategoryFilter>('الكل');
  const [activePath, setActivePath] = useState<string>(
    ANDROID_NATIVE_SOURCE_FILES[0]?.path || '',
  );
  const [copied, setCopied] = useState(false);
  const [isZipping, setIsZipping] = useState(false);
  const [apkStatus, setApkStatus] = useState<UpdatedApkStatus>({ available: false });
  const [apkNotice, setApkNotice] = useState<string | null>(null);

  useEffect(() => {
    let mounted = true;
    checkUpdatedApkStatus().then((status) => {
      if (mounted) {
        setApkStatus(status);
      }
    });
    return () => {
      mounted = false;
    };
  }, []);

  const filteredFiles = useMemo(() => {
    if (selectedCategory === 'الكل') return ANDROID_NATIVE_SOURCE_FILES;
    return ANDROID_NATIVE_SOURCE_FILES.filter((f) => f.category === selectedCategory);
  }, [selectedCategory]);

  const activeFile: AndroidNativeSourceFile | undefined = useMemo(() => {
    return (
      filteredFiles.find((f) => f.path === activePath) ||
      filteredFiles[0] ||
      ANDROID_NATIVE_SOURCE_FILES[0]
    );
  }, [filteredFiles, activePath]);

  const handleCopy = () => {
    if (!activeFile) return;
    navigator.clipboard.writeText(activeFile.content);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const handleDownloadZip = async () => {
    setIsZipping(true);
    try {
      await downloadAndroidNativeProjectZip();
    } finally {
      setIsZipping(false);
    }
  };

  const handleApkAction = async () => {
    const started = await downloadUpdatedApk();
    if (!started) {
      setApkStatus({ available: false });
      setApkNotice(
        `ملف البناء الجديد (${NEW_APK_FILENAME}) لم يُنتَج أو يُعتمد بعد. تم إيقاف عرض أو تنزيل ملفات APK القديمة كنسخة جديدة لحين تنفيذ البناء المعتمد.`,
      );
      setTimeout(() => setApkNotice(null), 5000);
    }
  };

  const formatSizeMb = (bytes?: number) => {
    if (!bytes || bytes <= 0) return '';
    return ` • ${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  };

  const getLanguageBadgeStyle = (lang: AndroidNativeSourceFile['language']) => {
    switch (lang) {
      case 'java':
        return 'bg-amber-500/20 text-amber-300';
      case 'gradle':
      case 'properties':
        return 'bg-emerald-500/20 text-emerald-300';
      case 'yaml':
        return 'bg-purple-500/20 text-purple-300';
      default:
        return 'bg-sky-500/20 text-sky-300';
    }
  };

  return (
    <div className="bg-slate-900 border border-slate-800 rounded-3xl overflow-hidden shadow-2xl flex flex-col h-[760px]">
      {/* الشريط العلوي */}
      <div className="bg-slate-950/80 border-b border-slate-800 px-6 py-4 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-blue-500/10 border border-blue-500/20 flex items-center justify-center text-blue-400">
            <FileCode size={20} />
          </div>
          <div>
            <div className="flex items-center gap-2 flex-wrap">
              <h3 className="text-base font-bold text-white">
                مستعرض الكود المصدري الفعلي — Android Native
              </h3>
              <span className="text-[10px] bg-emerald-500/15 text-emerald-300 px-2 py-0.5 rounded-md font-mono border border-emerald-500/25">
                Java 8 • Android XML • Gradle 8.6
              </span>
            </div>
            <p className="text-xs text-slate-400 mt-0.5">
              قراءة مباشرة للملفات الفعلية داخل مجلد{' '}
              <span className="font-mono text-slate-300" dir="ltr">
                android-native-app/
              </span>{' '}
              المعتمد لإصدار الإطلاق v3.2.0 ({ANDROID_NATIVE_SOURCE_FILES.length} ملفاً).
            </p>
          </div>
        </div>

        {/* أزرار التحميل والنسخ */}
        <div className="flex items-center gap-2 flex-wrap">
          <button
            onClick={handleApkAction}
            className={`flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-bold transition-all active:scale-95 ${
              apkStatus.available
                ? 'bg-emerald-700 hover:bg-emerald-600 text-white shadow-md'
                : 'bg-amber-500/10 hover:bg-amber-500/20 text-amber-300 border border-amber-500/30'
            }`}
          >
            {apkStatus.available ? <Package size={14} /> : <Clock size={14} />}
            <span>
              {apkStatus.available
                ? `تنزيل ${NEW_APK_FILENAME} (v3.2.0${formatSizeMb(apkStatus.sizeBytes)})`
                : `${NEW_APK_FILENAME} بانتظار البناء`}
            </span>
          </button>

          <button
            onClick={handleCopy}
            className="flex items-center gap-1.5 px-3.5 py-2 bg-slate-800 hover:bg-slate-700 text-slate-200 rounded-xl text-xs font-semibold transition-all border border-slate-700 active:scale-95"
          >
            {copied ? (
              <>
                <Check size={14} className="text-emerald-400" />
                <span className="text-emerald-400">تم النسخ بنجاح!</span>
              </>
            ) : (
              <>
                <Copy size={14} />
                <span>نسخ الملف الحالي</span>
              </>
            )}
          </button>

          <button
            onClick={handleDownloadZip}
            disabled={isZipping}
            className="flex items-center gap-2 px-4 py-2 bg-gradient-to-r from-blue-600 to-indigo-600 hover:from-blue-500 hover:to-indigo-500 text-white rounded-xl text-xs font-bold transition-all shadow-lg shadow-blue-500/20 active:scale-95 disabled:opacity-50"
          >
            <Download size={14} />
            <span>{isZipping ? 'جاري تحزيم المشروع...' : 'تنزيل مشروع Android Native (.ZIP)'}</span>
          </button>
        </div>
      </div>

      {apkNotice && (
        <div className="bg-amber-950/70 border-b border-amber-500/30 px-6 py-2.5 text-xs text-amber-200 flex items-center gap-2">
          <Info size={15} className="text-amber-400 shrink-0" />
          <span>{apkNotice}</span>
        </div>
      )}

      {/* شريط تصنيف الملفات */}
      <div className="bg-slate-950/60 border-b border-slate-800/80 px-4 py-2 flex items-center gap-1.5 overflow-x-auto">
        {CATEGORIES.map((category) => {
          const isSelected = selectedCategory === category;
          return (
            <button
              key={category}
              onClick={() => setSelectedCategory(category)}
              className={`px-3 py-1 rounded-lg text-[11px] font-bold transition-all shrink-0 ${
                isSelected
                  ? 'bg-blue-600/25 text-blue-300 border border-blue-500/40'
                  : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/60 border border-transparent'
              }`}
            >
              {category}
            </button>
          );
        })}
      </div>

      {/* منطقة العرض: شجرة الملفات + محتوى الكود */}
      <div className="flex-1 flex flex-col md:flex-row overflow-hidden">
        {/* شريط قائمة الملفات */}
        <div className="w-full md:w-80 bg-slate-950/50 border-b md:border-b-0 md:border-l border-slate-800 p-3 overflow-y-auto">
          <div className="text-[11px] font-bold text-slate-400 uppercase tracking-wider px-3 py-2 flex items-center justify-between">
            <span className="flex items-center gap-1.5">
              <FolderTree size={14} className="text-blue-400" />
              <span>ملفات android-native-app/</span>
            </span>
            <span className="font-mono text-[10px] text-slate-500">{filteredFiles.length}</span>
          </div>

          <div className="space-y-1">
            {filteredFiles.map((file) => {
              const isActive = activeFile?.path === file.path;
              return (
                <button
                  key={file.path}
                  onClick={() => setActivePath(file.path)}
                  className={`w-full text-right px-3 py-2.5 rounded-xl text-xs flex flex-col gap-1 transition-all ${
                    isActive
                      ? 'bg-blue-600/15 border border-blue-500/30 text-blue-300 font-bold'
                      : 'text-slate-400 hover:bg-slate-800/60 hover:text-slate-200 border border-transparent'
                  }`}
                >
                  <div className="flex items-center justify-between w-full gap-2">
                    <span className="font-mono text-[11px] ltr truncate" dir="ltr">
                      {file.name}
                    </span>
                    <span className={`text-[9px] px-1.5 py-0.5 rounded shrink-0 ${getLanguageBadgeStyle(file.language)}`}>
                      {file.language}
                    </span>
                  </div>
                  <span className="text-[10px] text-slate-500 line-clamp-1">
                    {file.description}
                  </span>
                </button>
              );
            })}
          </div>
        </div>

        {/* محرر الكود المصدري */}
        <div className="flex-1 flex flex-col bg-slate-950/90 overflow-hidden">
          {activeFile && (
            <>
              {/* شريط مسار الملف الحالي */}
              <div className="bg-slate-900/60 border-b border-slate-800/80 px-4 py-2 flex items-center justify-between gap-3 text-xs">
                <div className="flex items-center gap-1 font-mono text-slate-400 text-[11px] truncate" dir="ltr">
                  <span className="text-blue-400 font-bold">
                    {activeFile.path.startsWith('.github/') ? '' : 'android-native-app/'}
                  </span>
                  <span className="text-slate-200 truncate">{activeFile.path}</span>
                </div>
                <span className="text-[11px] text-slate-500 hidden lg:inline shrink-0">
                  {activeFile.description}
                </span>
              </div>

              {/* محتوى الكود */}
              <div
                className="flex-1 overflow-auto p-4 font-mono text-xs text-slate-300 leading-relaxed selection:bg-blue-600 selection:text-white"
                dir="ltr"
              >
                <pre className="whitespace-pre">
                  <code>{activeFile.content}</code>
                </pre>
              </div>
            </>
          )}
        </div>
      </div>

      {/* الشريط السفلي */}
      <div className="bg-slate-950 border-t border-slate-800 px-6 py-2.5 flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-500">
        <div className="flex items-center gap-4">
          <span className="flex items-center gap-1.5">
            <span className="w-2 h-2 rounded-full bg-emerald-500" />
            <span dir="ltr">com.example.legal_file_compressor</span>
          </span>
          <span className="hidden sm:inline" dir="ltr">
            v3.2.0 (versionCode 5) • compileSdk 34 / targetSdk 33 / minSdk 21
          </span>
        </div>
        <div className="flex items-center gap-2">
          <span className="text-teal-400 font-semibold">
            مصدر APK الحقيقي • حفظ آمن بالمعرض والتنزيلات • بدون إعلانات
          </span>
        </div>
      </div>
    </div>
  );
};
