import React, { useState } from 'react';
import {
  ShieldCheck,
  CheckCircle2,
  Copy,
  Check,
  FolderDown,
  Gavel,
  HardDrive,
  Compass,
  UploadCloud,
  FileImage,
  SlidersHorizontal,
  Eye,
  Share2,
  Send,
  Sparkles,
  Scale,
  QrCode,
} from 'lucide-react';

export const SetupGuide: React.FC = () => {
  const [copiedText, setCopiedText] = useState<string | null>(null);

  const copyToClipboard = (text: string, id: string) => {
    navigator.clipboard.writeText(text);
    setCopiedText(id);
    setTimeout(() => setCopiedText(null), 2000);
  };

  return (
    <div className="space-y-8 max-w-4xl mx-auto">
      {/* بطاقة المقدمة */}
      <div className="bg-gradient-to-r from-blue-950/60 via-slate-900/80 to-blue-950/60 border border-blue-500/30 rounded-3xl p-6 sm:p-8">
        <div className="flex items-center gap-2 text-teal-400 font-bold text-xs mb-2">
          <Gavel size={16} />
          <span>تطبيق قانوني خدمي للسادة المحامين • Android Native (Java & XML)</span>
        </div>
        <h3 className="text-xl sm:text-2xl font-bold text-white mb-2">
          دليل استخدام وبناء تطبيق &quot;ضغطة&quot; (v3.2.0) خطوة بخطوة ⚖️
        </h3>
        <p className="text-xs sm:text-sm text-slate-300 leading-relaxed">
          دليل عملي لاستخدام الخدمات الخمس المعتمدة في إصدار الإطلاق وبناء المشروع الأصلي في{' '}
          <code className="text-teal-300 font-mono" dir="ltr">
            android-native-app/
          </code>{' '}
          باستخدام Gradle 8.6، مع ضبط أذونات الكاميرا والتخزين الآمن في{' '}
          <code className="text-teal-300 font-mono" dir="ltr">
            AndroidManifest.xml
          </code>{' '}
          دون أي إعلانات أو تسجيل دخول.
        </p>
      </div>

      {/* ==================== قسم كيفية الاستخدام للسادة المحامين ==================== */}
      <div className="bg-gradient-to-b from-slate-900 via-slate-900/95 to-slate-950 border border-amber-500/40 rounded-3xl p-6 sm:p-8 shadow-2xl shadow-amber-950/20">
        <div className="flex items-center justify-between flex-wrap gap-4 mb-6 pb-5 border-b border-slate-800">
          <div className="flex items-center gap-3">
            <div className="w-11 h-11 rounded-2xl bg-amber-500/20 text-amber-400 border border-amber-500/30 flex items-center justify-center font-bold shadow-inner">
              <Compass size={24} />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h4 className="text-lg sm:text-xl font-bold text-white">
                  كيفية الاستخدام (دليل السادة المحامين السريع) ⚖️
                </h4>
                <span className="text-[10px] bg-amber-500/20 text-amber-300 font-bold px-2.5 py-0.5 rounded-full border border-amber-500/30">
                  5 خدمات أساسية
                </span>
              </div>
              <p className="text-xs text-slate-400 mt-1">
                ضغط الصور وملفات PDF، دمج الصور، قراءة الباركود وQR Code، والوصول للبوابات القانونية العشر.
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 text-xs font-semibold text-slate-300 bg-slate-950 px-3.5 py-2 rounded-xl border border-slate-800 shadow-sm">
            <ShieldCheck size={16} className="text-teal-400" />
            <span>معالجة محلية 100% بدون إنترنت وبدون إعلانات</span>
          </div>
        </div>

        {/* شبكة الخطوات الثلاث الرئيسية */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
          {/* 1. اختيار الخدمة والملفات */}
          <div className="bg-slate-950/80 border border-blue-500/30 rounded-2xl p-5 flex flex-col justify-between hover:border-blue-400/50 transition-all group shadow-sm">
            <div>
              <div className="flex items-center justify-between mb-4">
                <div className="w-12 h-12 rounded-2xl bg-blue-500/15 border border-blue-500/30 text-blue-400 flex items-center justify-center shadow-lg group-hover:scale-105 transition-transform">
                  <UploadCloud size={24} />
                </div>
                <span className="text-xs font-black text-blue-400 bg-blue-500/10 px-2.5 py-1 rounded-xl border border-blue-500/20">
                  الخطوة الأولى
                </span>
              </div>

              <h5 className="text-sm font-bold text-white mb-2 flex items-center gap-2">
                <FileImage size={16} className="text-blue-400" />
                <span>اختيار الخدمة من الشاشة الرئيسية</span>
              </h5>

              <ul className="text-[11px] text-slate-400 space-y-2">
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-blue-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">1. تصغير حجم الصور:</strong> اختيار صورة أو أكثر وضغطها لأقل من 500 KB بألوان كاملة.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-blue-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">2. تصغير حجم ملفات PDF:</strong> تقليص حجم العريضة أو المذكرة لأقل من 500 KB.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-blue-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">3. دمج الصور في PDF:</strong> دمج أوراق الحافظة في ملف PDF موحد (&lt; 500 KB).
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-cyan-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">4. قراءة الباركود وQR Code:</strong> مسح رموز QR والباركود الخطي بالكاميرا أوفلاين.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-violet-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">5. البوابات القانونية:</strong> فتح نافذة المواقع الرسمية الـ 10 في عمود واحد.
                  </span>
                </li>
              </ul>
            </div>

            <div className="mt-4 pt-3 border-t border-slate-800/80 flex items-center gap-2 text-[11px] text-blue-300 font-medium">
              <Sparkles size={13} className="text-amber-400" />
              <span>فتح فوري مباشر بدون شاشة تسجيل دخول</span>
            </div>
          </div>

          {/* 2. جودة الضغط وقراءة الباركود */}
          <div className="bg-slate-950/80 border border-teal-500/30 rounded-2xl p-5 flex flex-col justify-between hover:border-teal-400/50 transition-all group shadow-sm">
            <div>
              <div className="flex items-center justify-between mb-4">
                <div className="w-12 h-12 rounded-2xl bg-teal-500/15 border border-teal-500/30 text-teal-400 flex items-center justify-center shadow-lg group-hover:scale-105 transition-transform">
                  <SlidersHorizontal size={24} />
                </div>
                <span className="text-xs font-black text-teal-400 bg-teal-500/10 px-2.5 py-1 rounded-xl border border-teal-500/20">
                  الخطوة الثانية
                </span>
              </div>

              <h5 className="text-sm font-bold text-white mb-2 flex items-center gap-2">
                <Eye size={16} className="text-teal-400" />
                <span>معالجة المستندات وقراءة الرموز</span>
              </h5>

              <ul className="text-[11px] text-slate-400 space-y-2.5">
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-teal-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">الحفاظ الكامل على الألوان:</strong> عدم تحويل المستند للأبيض والأسود للحفاظ على وضوح الأختام والتوقيعات.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-teal-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">المعيار الموحد (&lt; 500 KB):</strong> ضغط وتحجيم هندسي لأبعاد A4 يضمن قبول المستند بالمنظومة.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-teal-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">دعم QR والباركود الخطي:</strong> قراءة فورية في الوضعين الأفقي والرأسي عبر{' '}
                    <code className="text-teal-300 font-mono" dir="ltr">
                      MultiFormatReader
                    </code>{' '}
                    مع زر فلاش وإطار توجيه.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-teal-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">اكتشاف الروابط تلقائياً:</strong> إظهار زر فتح الرابط عند رصد رابط صحيح بجانب النسخ والمسح الجديد.
                  </span>
                </li>
              </ul>
            </div>

            <div className="mt-4 pt-3 border-t border-slate-800/80 flex items-center gap-2 text-[11px] text-teal-300 font-medium">
              <QrCode size={13} className="text-teal-400" />
              <span>قراءة محلية عبر ZXing Core بدون إنترنت</span>
            </div>
          </div>

          {/* 3. الحفظ المباشر والمشاركة */}
          <div className="bg-slate-950/80 border border-emerald-500/30 rounded-2xl p-5 flex flex-col justify-between hover:border-emerald-400/50 transition-all group shadow-sm">
            <div>
              <div className="flex items-center justify-between mb-4">
                <div className="w-12 h-12 rounded-2xl bg-emerald-500/15 border border-emerald-500/30 text-emerald-400 flex items-center justify-center shadow-lg group-hover:scale-105 transition-transform">
                  <Share2 size={24} />
                </div>
                <span className="text-xs font-black text-emerald-400 bg-emerald-500/10 px-2.5 py-1 rounded-xl border border-emerald-500/20">
                  الخطوة الثالثة
                </span>
              </div>

              <h5 className="text-sm font-bold text-white mb-2 flex items-center gap-2">
                <FolderDown size={16} className="text-emerald-400" />
                <span>الحفظ التلقائي ومشاركة الملفات</span>
              </h5>

              <ul className="text-[11px] text-slate-400 space-y-2.5">
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">حفظ الصور بالمعرض:</strong> تُحفظ الصور المضغوطة داخل{' '}
                    <code className="text-emerald-300 font-mono" dir="ltr">
                      Pictures/ManzomaLawyer
                    </code>
                    .
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">حفظ PDF في التنزيلات:</strong> مع نافذة تسمية وحفظ ومشاركة فورية في مجلد{' '}
                    <code className="text-emerald-300 font-mono" dir="ltr">
                      Downloads
                    </code>
                    .
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">نافذة التأكيد مع [ فتح ]:</strong> عرض الحجم النهائي ومسار الحفظ مع فتح الملف أو مشاركته مباشرة.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 size={13} className="text-emerald-400 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-200">مشاركة التطبيق:</strong> زر المشاركة العلوي لإرسال بيانات التطبيق لزملائك المحامين.
                  </span>
                </li>
              </ul>
            </div>

            <div className="mt-4 pt-3 border-t border-slate-800/80 flex items-center gap-2 text-[11px] text-emerald-300 font-medium">
              <Send size={13} className="text-emerald-400" />
              <span>جاهز للرفع المباشر على بوابات العدالة</span>
            </div>
          </div>
        </div>

        {/* شريط الإرشادات القانونية الإضافية */}
        <div className="mt-6 bg-slate-950 p-4 rounded-2xl border border-slate-800 flex flex-col sm:flex-row items-center justify-between gap-3 text-xs text-slate-300">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-xl bg-violet-500/15 text-violet-300 flex items-center justify-center shrink-0">
              <Scale size={16} />
            </div>
            <div>
              <span className="font-bold text-white block">نافذة البوابات القانونية الـ 10 (عمود واحد):</span>
              <span className="text-[11px] text-slate-400">
                من البطاقة الخامسة (البوابات القانونية)، تفتح نافذة منبثقة من عمود واحد تضم بوابة النيابة العامة، محكمة الأسرة، مصر الرقمية، وزارة العدل، محكمة النقض، مجلس الدولة، الدستورية العليا، نقابة المحامين، الشهر العقاري، ونيابات المرور.
              </span>
            </div>
          </div>

          <div
            className="shrink-0 text-[11px] font-bold text-amber-400 bg-amber-400/10 px-3 py-1.5 rounded-xl border border-amber-400/20"
            dir="ltr"
          >
            Al-Hawai Tech • alhawitech@gmail.com
          </div>
        </div>
      </div>

      {/* الخطوة 1: بناء المشروع عبر Gradle */}
      <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6">
        <div className="flex items-center gap-3 mb-4">
          <div className="w-8 h-8 rounded-xl bg-blue-500/20 text-blue-400 flex items-center justify-center font-bold text-sm">
            1
          </div>
          <h4 className="text-base font-bold text-white">
            هيكل مشروع Android Native وبناء الحزمة عبر Gradle
          </h4>
        </div>
        <p className="text-xs text-slate-400 mb-3">
          المصدر الفعلي للتطبيق موجود داخل مجلد{' '}
          <code className="text-teal-300 font-mono" dir="ltr">
            android-native-app/
          </code>{' '}
          (معرف الحزمة{' '}
          <code className="text-slate-200 font-mono" dir="ltr">
            com.example.legal_file_compressor
          </code>{' '}
          • الإصدار{' '}
          <code className="text-slate-200 font-mono" dir="ltr">
            v3.2.0 / versionCode 5
          </code>
          ). لتجميع حزمة APK محلياً باستخدام Gradle 8.6 وJDK 17:
        </p>
        <div className="bg-slate-950 rounded-2xl p-4 border border-slate-800/80 relative font-mono text-xs text-slate-200" dir="ltr">
          <button
            onClick={() =>
              copyToClipboard(`cd android-native-app\ngradle assembleDebug --no-daemon`, 'step1')
            }
            className="absolute top-3 right-3 p-1.5 bg-slate-800 hover:bg-slate-700 rounded-lg text-slate-400 hover:text-white transition-all"
          >
            {copiedText === 'step1' ? <Check size={14} className="text-emerald-400" /> : <Copy size={14} />}
          </button>
          <div className="space-y-1">
            <p className="text-emerald-400"># 1. الدخول إلى مشروع Android الأصلي</p>
            <p>cd android-native-app</p>
            <p className="text-emerald-400 pt-2"># 2. بناء ملف APK (Gradle 8.6 + AGP 8.3.2)</p>
            <p>gradle assembleDebug --no-daemon</p>
          </div>
        </div>
      </div>

      {/* الخطوة 2: ضبط الأذونات في AndroidManifest.xml */}
      <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6">
        <div className="flex items-center gap-3 mb-4">
          <div className="w-8 h-8 rounded-xl bg-teal-500/20 text-teal-400 flex items-center justify-center font-bold text-sm">
            2
          </div>
          <h4 className="text-base font-bold text-white">
            الأذونات والأنشطة المسجلة في AndroidManifest.xml
          </h4>
        </div>

        <div className="space-y-3 text-xs text-slate-300 leading-relaxed">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-1">
            <div className="bg-slate-950 p-4 rounded-2xl border border-slate-800">
              <div className="text-blue-400 font-bold mb-1.5 flex items-center gap-1.5">
                <HardDrive size={15} />
                <span>أذونات التخزين والكاميرا والشبكة</span>
              </div>
              <ul className="text-slate-400 text-[11px] space-y-1 list-disc list-inside">
                <li>
                  <code className="text-teal-300">READ_EXTERNAL_STORAGE</code> و{' '}
                  <code className="text-teal-300">WRITE_EXTERNAL_STORAGE</code>
                </li>
                <li>
                  <code className="text-teal-300">MANAGE_EXTERNAL_STORAGE</code> و{' '}
                  <code className="text-teal-300">READ_MEDIA_IMAGES</code> لأندرويد 11–14
                </li>
                <li>
                  <code className="text-teal-300">android.permission.CAMERA</code> لقراءة الباركود وQR Code في{' '}
                  <code className="text-teal-300 font-mono">QrScannerActivity</code>
                </li>
                <li>
                  <code className="text-teal-300">INTERNET</code> لفتح البوابات القانونية من{' '}
                  <code className="text-teal-300 font-mono">MainActivity</code>
                </li>
              </ul>
            </div>

            <div className="bg-slate-950 p-4 rounded-2xl border border-slate-800">
              <div className="text-emerald-400 font-bold mb-1.5 flex items-center gap-1.5">
                <ShieldCheck size={15} />
                <span>حفظ متوافق عبر MediaStore وDownloads</span>
              </div>
              <p className="text-slate-400 text-[11px] leading-relaxed">
                في{' '}
                <code className="text-teal-300 font-mono" dir="ltr">
                  MainActivity.java
                </code>{' '}
                تُحفظ الصور عبر MediaStore داخل ألبوم{' '}
                <code className="text-teal-300 font-mono" dir="ltr">
                  Pictures/ManzomaLawyer
                </code>
                ، وتُحفظ ملفات PDF في مجلد التنزيلات العام{' '}
                <code className="text-teal-300 font-mono" dir="ltr">
                  Downloads
                </code>{' '}
                مع التوافق الكامل من أندرويد 5 (API 21) حتى أندرويد 14 (API 34).
              </p>
            </div>
          </div>
        </div>
      </div>

      {/* الخطوة 3: جدول الخدمات الخمس المعتمدة */}
      <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6">
        <div className="flex items-center gap-3 mb-4">
          <div className="w-8 h-8 rounded-xl bg-amber-500/20 text-amber-400 flex items-center justify-center font-bold text-sm">
            3
          </div>
          <h4 className="text-base font-bold text-white">
            الخدمات الخمس المعتمدة ومعايير منظومة النيابة العامة
          </h4>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-right text-xs">
            <thead>
              <tr className="border-b border-slate-800 text-slate-400">
                <th className="pb-2 font-bold">الخدمة</th>
                <th className="pb-2 font-bold">المعيار / الميزة</th>
                <th className="pb-2 font-bold">التنفيذ في Android Native</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60 text-slate-300">
              <tr>
                <td className="py-2.5 font-semibold text-white">1. تصغير حجم الصور</td>
                <td className="py-2.5 text-blue-400 font-bold">&lt; 500 KB</td>
                <td className="py-2.5 text-slate-400">
                  تحجيم ذكي لأبعاد A4 مع الحفاظ الكامل على الألوان والأختام والحفظ بالمعرض.
                </td>
              </tr>
              <tr>
                <td className="py-2.5 font-semibold text-white">2. تصغير حجم ملفات PDF</td>
                <td className="py-2.5 text-orange-400 font-bold">&lt; 500 KB</td>
                <td className="py-2.5 text-slate-400">
                  معالجة صفحات الـ PDF مع الحفاظ على وضوح النصوص والأختام والحفظ بالتنزيلات.
                </td>
              </tr>
              <tr>
                <td className="py-2.5 font-semibold text-white">3. دمج الصور في PDF واحد</td>
                <td className="py-2.5 text-emerald-400 font-bold">&lt; 500 KB</td>
                <td className="py-2.5 text-slate-400">
                  دمج متعدد الصور في صفحة A4 بالألوان الكاملة مع تسمية وحفظ ومشاركة فورية.
                </td>
              </tr>
              <tr>
                <td className="py-2.5 font-semibold text-white">4. قراءة الباركود وQR Code</td>
                <td className="py-2.5 text-cyan-300 font-bold">أوفلاين بالكاميرا</td>
                <td className="py-2.5 text-slate-400">
                  عبر <code className="font-mono text-cyan-300">QrScannerActivity</code> وZXing{' '}
                  <code className="font-mono text-cyan-300">MultiFormatReader</code> لقراءة QR والباركود الخطي (EAN-13, EAN-8, UPC, Code 128, Code 39, ITF, Codabar) مع النسخ وفتح الروابط.
                </td>
              </tr>
              <tr>
                <td className="py-2.5 font-semibold text-white">5. البوابات القانونية</td>
                <td className="py-2.5 text-violet-300 font-bold">10 مواقع رسمية</td>
                <td className="py-2.5 text-slate-400">
                  نافذة منبثقة من عمود واحد (<code className="font-mono text-violet-300">dialog_legal_portals.xml</code>) تضم 10 بوابات قضائية وخدمية.
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      {/* الخطوة 4: الحفظ في المعرض ومجلد التنزيلات */}
      <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6">
        <div className="flex items-center gap-3 mb-4">
          <div className="w-8 h-8 rounded-xl bg-purple-500/20 text-purple-400 flex items-center justify-center font-bold text-sm">
            4
          </div>
          <h4 className="text-base font-bold text-white">
            مسارات الحفظ المحلية (المعرض والتنزيلات)
          </h4>
        </div>
        <p className="text-xs text-slate-300 leading-relaxed mb-3">
          تُحفظ الصور في ألبوم{' '}
          <code className="text-teal-300 font-mono bg-slate-950 px-2 py-0.5 rounded-lg" dir="ltr">
            Pictures/ManzomaLawyer
          </code>{' '}
          وملفات الـ PDF في مجلد التنزيلات القياسي:
          <br />
          <code className="text-teal-300 font-mono bg-slate-950 px-2.5 py-1 rounded-lg inline-block mt-1.5" dir="ltr">
            /storage/emulated/0/Download
          </code>
        </p>
        <div className="bg-teal-950/40 border border-teal-500/20 rounded-2xl p-3.5 flex items-start gap-3 text-xs text-teal-200">
          <CheckCircle2 size={16} className="text-teal-400 shrink-0 mt-0.5" />
          <span>
            <strong>بدون إعلانات نهائياً:</strong> تتم كل العمليات محلياً داخل الهاتف لسرعة الأداء وحماية سرية مستندات الموكلين.
          </span>
        </div>
      </div>

      {/* الخطوة 5: مسار البناء السحابي GitHub Actions */}
      <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6">
        <div className="flex items-center gap-3 mb-4">
          <div className="w-8 h-8 rounded-xl bg-emerald-500/20 text-emerald-400 flex items-center justify-center font-bold text-sm">
            5
          </div>
          <h4 className="text-base font-bold text-white">
            مسار البناء الآلي على GitHub Actions والتثبيت على الهاتف
          </h4>
        </div>
        <p className="text-xs text-slate-400 mb-3">
          يتم فحص مكونات Android Native وإنتاج ملف{' '}
          <code className="text-emerald-300 font-mono" dir="ltr">
            daghta-updated.apk
          </code>{' '}
          عبر ملف الـ Workflow المعتمد، أو التثبيت المباشر عبر ADB:
        </p>
        <div className="bg-slate-950 rounded-2xl p-4 border border-slate-800/80 relative font-mono text-xs text-slate-200" dir="ltr">
          <button
            onClick={() =>
              copyToClipboard(
                `# Workflow: .github/workflows/build_daghta_updated_apk.yml\nadb install -r out/daghta-updated.apk`,
                'step5',
              )
            }
            className="absolute top-3 right-3 p-1.5 bg-slate-800 hover:bg-slate-700 rounded-lg text-slate-400 hover:text-white transition-all"
          >
            {copiedText === 'step5' ? <Check size={14} className="text-emerald-400" /> : <Copy size={14} />}
          </button>
          <p className="text-emerald-400"># Workflow المعتمد لبناء daghta-updated.apk</p>
          <p>.github/workflows/build_daghta_updated_apk.yml</p>
          <p className="text-emerald-400 pt-2"># التثبيت على هاتف متصل عبر ADB</p>
          <p>adb install -r out/daghta-updated.apk</p>
        </div>
      </div>
    </div>
  );
};
