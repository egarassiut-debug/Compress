import React, { useEffect, useState } from 'react';
import {
  Smartphone,
  Code2,
  BookOpen,
  Download,
  ShieldCheck,
  Target,
  ArrowUpRight,
  Scale,
  Package,
  Clock,
  Info,
} from 'lucide-react';
import { PhoneSimulator } from './components/PhoneSimulator';
import { CodeViewer } from './components/CodeViewer';
import { SetupGuide } from './components/SetupGuide';
import {
  checkUpdatedApkStatus,
  downloadAndroidNativeProjectZip,
  downloadUpdatedApk,
  NEW_APK_FILENAME,
  UpdatedApkStatus,
} from './utils/zipGenerator';

export default function App() {
  const [activeTab, setActiveTab] = useState<'simulator' | 'code' | 'guide' | 'specs'>('simulator');
  const [isDownloadingZip, setIsDownloadingZip] = useState(false);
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

  const handleDownloadZip = async () => {
    setIsDownloadingZip(true);
    try {
      await downloadAndroidNativeProjectZip();
    } finally {
      setIsDownloadingZip(false);
    }
  };

  const handleApkAction = async () => {
    const started = await downloadUpdatedApk();
    if (!started) {
      setApkStatus({ available: false });
      setApkNotice(
        `ملف البناء الجديد (${NEW_APK_FILENAME}) لم يُنتَج أو يُعتمد بعد. تم منع عرض أو تنزيل ملف app-debug.apk القديم باعتباره الإصدار الجديد.`,
      );
      setTimeout(() => setApkNotice(null), 5000);
    }
  };

  const formatApkSize = (bytes?: number) => {
    if (!bytes || bytes <= 0) return '';
    return ` • ${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col font-['Cairo',sans-serif]">
      {/* الشريط العلوي للعنوان والتحكم */}
      <header className="border-b border-slate-800/80 bg-slate-900/60 backdrop-blur-md sticky top-0 z-40">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 py-3.5 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <img
              src="/assets/aistudio/file_000000003be88210b8ab595d3092ddb5_363c131a.png"
              alt="أيقونة تطبيق ضغطة"
              className="w-11 h-11 rounded-2xl object-cover shadow-lg shadow-blue-950/50 ring-1 ring-amber-400/50 bg-[#060E24]"
            />
            <div>
              <div className="flex items-center gap-2">
                <h1 className="text-base sm:text-lg font-black text-white tracking-tight">
                  ضغطة <span className="text-amber-400 text-xs font-bold">• تصغير حجم الصور والـ PDF</span>
                </h1>
                <span className="text-[10px] bg-teal-500/15 text-teal-300 font-bold px-2 py-0.5 rounded-full border border-teal-500/25 flex items-center gap-1">
                  <span className="w-1.5 h-1.5 rounded-full bg-teal-400" />
                  منظومة النيابة العامة ومصر الرقمية
                </span>
              </div>
              <p className="text-xs text-slate-400 hidden sm:block">
                تطبيق خدمي مخصص للسادة المحامين: معيار موحد أقل من 500 KB للصور وملفات PDF مع ألوان كاملة وترشيح فائق الجودة.
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2.5 flex-wrap">
            <button
              onClick={handleApkAction}
              className={`flex items-center gap-2 px-4 py-2 rounded-xl text-xs sm:text-sm font-bold transition-all active:scale-95 ${
                apkStatus.available
                  ? 'bg-gradient-to-r from-emerald-600 to-teal-600 hover:from-emerald-500 hover:to-teal-500 text-white shadow-lg shadow-emerald-900/30'
                  : 'bg-amber-500/10 hover:bg-amber-500/20 text-amber-300 border border-amber-500/35'
              }`}
            >
              {apkStatus.available ? <Package size={16} /> : <Clock size={16} />}
              <span>
                {apkStatus.available
                  ? `تنزيل APK الجديد (${NEW_APK_FILENAME}${formatApkSize(apkStatus.sizeBytes)})`
                  : `APK الجديد (${NEW_APK_FILENAME}) بانتظار البناء`}
              </span>
            </button>

            <button
              onClick={handleDownloadZip}
              disabled={isDownloadingZip}
              className="flex items-center gap-2 px-4 py-2 bg-gradient-to-r from-blue-700 to-indigo-700 hover:from-blue-600 hover:to-indigo-600 text-white rounded-xl text-xs sm:text-sm font-bold shadow-lg shadow-blue-900/30 transition-all active:scale-95 disabled:opacity-50"
            >
              <Download size={16} />
              <span>{isDownloadingZip ? 'جاري التجهيز...' : 'مشروع Android Native (.ZIP)'}</span>
            </button>
          </div>
        </div>

        {apkNotice && (
          <div className="max-w-7xl mx-auto px-4 sm:px-6 pb-3">
            <div className="bg-amber-950/70 border border-amber-500/30 text-amber-200 rounded-xl px-4 py-2 text-xs flex items-center gap-2">
              <Info size={15} className="text-amber-400 shrink-0" />
              <span>{apkNotice}</span>
            </div>
          </div>
        )}

        {/* شريط التبويبات الرئيسي */}
        <div className="max-w-7xl mx-auto px-4 sm:px-6 flex items-center gap-2 overflow-x-auto py-1">
          <button
            onClick={() => setActiveTab('simulator')}
            className={`flex items-center gap-2 px-4 py-2.5 border-b-2 text-xs sm:text-sm font-bold transition-all shrink-0 ${
              activeTab === 'simulator'
                ? 'border-blue-500 text-blue-400 bg-blue-500/10 rounded-t-xl'
                : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
          >
            <Smartphone size={16} />
            <span>المحاكي التفاعلي المباشر (إصدار الإطلاق)</span>
          </button>

          <button
            onClick={() => setActiveTab('code')}
            className={`flex items-center gap-2 px-4 py-2.5 border-b-2 text-xs sm:text-sm font-bold transition-all shrink-0 ${
              activeTab === 'code'
                ? 'border-blue-500 text-blue-400 bg-blue-500/10 rounded-t-xl'
                : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
          >
            <Code2 size={16} />
            <span>مستعرض الكود المصدري (Android Native Java & XML)</span>
          </button>

          <button
            onClick={() => setActiveTab('guide')}
            className={`flex items-center gap-2 px-4 py-2.5 border-b-2 text-xs sm:text-sm font-bold transition-all shrink-0 ${
              activeTab === 'guide'
                ? 'border-blue-500 text-blue-400 bg-blue-500/10 rounded-t-xl'
                : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
          >
            <BookOpen size={16} />
            <span>دليل التثبيت والتشغيل خطوة بخطوة</span>
          </button>

          <button
            onClick={() => setActiveTab('specs')}
            className={`flex items-center gap-2 px-4 py-2.5 border-b-2 text-xs sm:text-sm font-bold transition-all shrink-0 ${
              activeTab === 'specs'
                ? 'border-blue-500 text-blue-400 bg-blue-500/10 rounded-t-xl'
                : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
          >
            <Target size={16} />
            <span>معايير منظومة النيابة العامة (&lt; 500 KB موحداً للصور والـ PDF)</span>
          </button>
        </div>
      </header>

      {/* المحتوى الرئيسي حسب التبويب */}
      <main className="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-6 py-6 sm:py-8">
        {activeTab === 'simulator' && (
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
            {/* الهاتف الذكي المحاكي */}
            <div className="lg:col-span-5 flex justify-center">
              <PhoneSimulator />
            </div>

            {/* تفاصيل وتوضيحات التطبيق والمميزات */}
            <div className="lg:col-span-7 space-y-6">
              <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6 sm:p-7">
                <div className="flex items-center gap-2 text-teal-400 font-bold text-xs mb-2">
                  <Scale size={16} />
                  <span>تطبيق مهني خدمي متوافق مع بوابة النيابة ومصر الرقمية</span>
                </div>
                <h2 className="text-xl sm:text-2xl font-black text-white mb-3">
                  تطبيق &quot;ضغطة&quot; — تصغير حجم الصور والـ PDF للمنظومة
                </h2>
                <p className="text-xs sm:text-sm text-slate-300 leading-relaxed mb-6">
                  تم تصميم وتطوير التطبيق لخدمة السادة المحامين عند رفع أوراق القضايا، والتوكيلات، وبطاقات الرقم القومي، ومذكرات الدفاع على بوابات العدالة الإلكترونية ومصر الرقمية دون أن ترفض المنظومة المستندات بسبب تجاوز الحجم المسموح.
                </p>

                {/* شرح الميزات الأساسية */}
                <div className="space-y-3">
                  <div className="bg-slate-950/60 border border-slate-800 rounded-2xl p-4 flex items-start gap-3">
                    <div className="w-8 h-8 rounded-xl bg-blue-500/20 text-blue-400 flex items-center justify-center shrink-0 font-bold text-xs">
                      1
                    </div>
                    <div>
                      <h4 className="text-sm font-bold text-white mb-1">
                        فتح فوري مباشر بدون شاشة دخول (Instant Access)
                      </h4>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        يفتح التطبيق مباشرة على لوحة التحكم والأزرار الرئيسية فور تشغيله دون طلب تسجيل دخول أو رقم هاتف أو كود تحقق، ليكون متاحاً للمحامي للاستخدام الفوري بدون أي تعطيل.
                      </p>
                    </div>
                  </div>

                  <div className="bg-slate-950/60 border border-slate-800 rounded-2xl p-4 flex items-start gap-3">
                    <div className="w-8 h-8 rounded-xl bg-purple-500/20 text-purple-400 flex items-center justify-center shrink-0 font-bold text-xs">
                      2
                    </div>
                    <div>
                      <h4 className="text-sm font-bold text-white mb-1">
                        أذونات تخزين متوافقة لجميع إصدارات أندرويد (Zero Crash)
                      </h4>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        تضمين كامل لأذونات التخزين في AndroidManifest.xml (READ/WRITE EXTERNAL STORAGE, MANAGE_EXTERNAL_STORAGE, READ_MEDIA_IMAGES) مع نظام إنقاذ متعدد الطبقات يضمن حفظ الملفات في مجلد التنزيلات (Downloads) بسلاسة تامة دون إغلاق مفاجئ.
                      </p>
                    </div>
                  </div>

                  <div className="bg-slate-950/60 border border-slate-800 rounded-2xl p-4 flex items-start gap-3">
                    <div className="w-8 h-8 rounded-xl bg-teal-500/20 text-teal-400 flex items-center justify-center shrink-0 font-bold text-xs">
                      3
                    </div>
                    <div>
                      <h4 className="text-sm font-bold text-white mb-1">
                        أ) تصغير حجم الصورة بحد أقصى 500 KB وحفظها بالمعرض (Zero Data Loss)
                      </h4>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        تصغير هندسي ذكي لأبعاد A4 وترشيح فائق الجودة مع الحفاظ التام على الألوان والأختام وحِدة الحروف والأرقام، وضمان حجم أقل من 500 KB مع الحفظ الفوري بالمعرض.
                      </p>
                    </div>
                  </div>

                  <div className="bg-slate-950/60 border border-slate-800 rounded-2xl p-4 flex items-start gap-3">
                    <div className="w-8 h-8 rounded-xl bg-orange-500/20 text-orange-400 flex items-center justify-center shrink-0 font-bold text-xs">
                      4
                    </div>
                    <div>
                      <h4 className="text-sm font-bold text-white mb-1">
                        ب) تصغير حجم ملف PDF بحد أقصى 500 KB مع حفظ فوري
                      </h4>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        حماية النصوص الفيكتورية ومعالجة الصفحات المصورة بدقة A4 عالية الألوان حتى تقل عن 500 KB مع حفظ تلقائي فوري ورسالة 3 ثوانٍ تتضمن زر [ فتح ].
                      </p>
                    </div>
                  </div>

                  <div className="bg-slate-950/60 border border-slate-800 rounded-2xl p-4 flex items-start gap-3">
                    <div className="w-8 h-8 rounded-xl bg-emerald-500/20 text-emerald-400 flex items-center justify-center shrink-0 font-bold text-xs">
                      5
                    </div>
                    <div>
                      <h4 className="text-sm font-bold text-white mb-1">
                        ج) دمج الصور في ملف PDF واحد (&lt; 500 KB)
                      </h4>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        تحجيم ذكي لأبعاد صفحة A4 مع الحفاظ التام على الألوان والأختام الرسمية (بدون أبيض وأسود) لضمان ملف موحد لا يتجاوز 500 KB بحِدة تامة.
                      </p>
                    </div>
                  </div>
                  <div className="bg-slate-950/60 border border-slate-800 rounded-2xl p-4 flex items-start gap-3">
                    <div className="w-8 h-8 rounded-xl bg-cyan-500/20 text-cyan-300 flex items-center justify-center shrink-0 font-bold text-xs">
                      6
                    </div>
                    <div>
                      <h4 className="text-sm font-bold text-white mb-1">
                        د) قراءة الباركود وQR Code (دعم QR والباركود الخطي - أوفلاين)
                      </h4>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        قراءة رموز QR Code والباركود الخطي التقليدي عبر الكاميرا مع إطار توجيه وزر فلاش وعرض النتيجة مع أزرار النسخ وفتح الروابط وإجراء مسح جديد.
                      </p>
                    </div>
                  </div>

                  <div className="bg-slate-950/60 border border-slate-800 rounded-2xl p-4 flex items-start gap-3">
                    <div className="w-8 h-8 rounded-xl bg-violet-500/20 text-violet-300 flex items-center justify-center shrink-0 font-bold text-xs">
                      7
                    </div>
                    <div>
                      <h4 className="text-sm font-bold text-white mb-1">
                        هـ) البوابات القانونية الرسمية (10 مواقع)
                      </h4>
                      <p className="text-xs text-slate-400 leading-relaxed">
                        نافذة منبثقة من عمود واحد للوصول المباشر لمنصات النيابة العامة ومحكمة الأسرة وبوابة مصر الرقمية ووزارة العدل وغيرها.
                      </p>
                    </div>
                  </div>
                </div>
              </div>

              {/* بطاقة تأكيد خلو التطبيق من الإعلانات */}
              <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6">
                <div className="flex items-center gap-3">
                  <div className="w-10 h-10 rounded-2xl bg-teal-500/10 border border-teal-500/20 flex items-center justify-center text-teal-400 shrink-0">
                    <ShieldCheck size={22} />
                  </div>
                  <div>
                    <h3 className="text-base font-bold text-white">
                      تطبيق خدمي بدون أي إعلانات نهائياً 🚫📢
                    </h3>
                    <p className="text-xs text-slate-400 leading-relaxed mt-1">
                      تم استبعاد أي أكواد أو حزم إعلانية (Google AdMob) لضمان تجربة عمل سريعة ومريحة للمحامي أثناء الجلسات ومكاتب المحاكم.
                    </p>
                  </div>
                </div>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'code' && <CodeViewer />}

        {activeTab === 'guide' && <SetupGuide />}

        {activeTab === 'specs' && (
          <div className="max-w-4xl mx-auto space-y-6">
            <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6 sm:p-8">
              <h3 className="text-xl sm:text-2xl font-bold text-white mb-3">
                شروط وضوابط الرفع على منظومة النيابة العامة وبوابة مصر الرقمية 🏛️
              </h3>
              <p className="text-sm text-slate-300 leading-relaxed mb-6">
                تضع النيابة العامة المصرية وبوابة مصر الرقمية اشتراطات تقنية دقيقة لقبول العرائض والشكاوى والتوكيلات والطلبات القضائية الإلكترونية:
              </p>

              <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
                <div className="bg-slate-950 p-5 rounded-2xl border border-slate-800">
                  <div className="text-blue-400 font-bold text-sm mb-2">صور التوكيل والبطاقة (&lt; 500 KB موحداً)</div>
                  <p className="text-xs text-slate-400 leading-relaxed">
                    يقوم التطبيق بتحجيم وضغط الصور الفردية لتكون دائماً أقل من 500 KB (توافقاً مع التحديث الجديد لمنصة النيابة العامة) مع الحفاظ التام على الألوان والأختام وحِدة النصوص وحفظها فوراً بالمعرض.
                  </p>
                </div>

                <div className="bg-slate-950 p-5 rounded-2xl border border-slate-800">
                  <div className="text-orange-400 font-bold text-sm mb-2">ملف العريضة أو المذكرة (&lt; 500 KB)</div>
                  <p className="text-xs text-slate-400 leading-relaxed">
                    الحد الأقصى لملفات PDF المرفوعة هو 500 كيلوبايت. يتم ضغط صفحات الـ PDF بدقة متزنة لتناسب الحد الأقصى دون استبعاد أي صفحة مع نافذة حفظ وتسمية ومشاركة فورية.
                  </p>
                </div>

                <div className="bg-slate-950 p-5 rounded-2xl border border-slate-800">
                  <div className="text-emerald-400 font-bold text-sm mb-2">حفظ في المعرض ومشاركة سريعة</div>
                  <p className="text-xs text-slate-400 leading-relaxed">
                    تُحفظ الصور مباشرة في استوديو الصور (Gallery)، وتظهر نافذة مشاركة وحفظ فورية لملفات الـ PDF لإرسالها للمنظومة القضائية أو عبر واتساب بضغطة زر.
                  </p>
                </div>
              </div>
            </div>

            <div className="bg-slate-900/80 border border-slate-800 rounded-3xl p-6">
              <h4 className="text-base font-bold text-white mb-2">
                لماذا معالجة محلية بالكامل أوفلاين؟
              </h4>
              <p className="text-xs text-slate-300 leading-relaxed mb-4">
                أوراق القضايا والتوكيلات تتضمن بيانات شخصية وأسرار موكلين مشمولة بحماية السر المهني؛ لذلك تتم جميع عمليات الضغط والدمج والتحويل محلياً 100% داخل معالج الهاتف دون إرسال أي صورة إلى سيرفرات خارجية أو طرف ثالث.
              </p>
              <div className="flex justify-end">
                <button
                  onClick={() => setActiveTab('code')}
                  className="inline-flex items-center gap-1.5 text-xs text-blue-400 font-bold hover:underline"
                >
                  <span>استعراض ملفات كود المشروع</span>
                  <ArrowUpRight size={14} />
                </button>
              </div>
            </div>
          </div>
        )}
      </main>

      {/* شريط التذييل */}
      <footer className="border-t border-slate-800/80 bg-slate-950 py-6 text-center text-xs text-slate-500">
        <div className="max-w-7xl mx-auto px-4 flex flex-col sm:flex-row items-center justify-between gap-3">
          <div className="flex flex-col items-center sm:items-start leading-tight gap-0.5">
            <span dir="ltr">Al-Hawai Tech</span>
            <span dir="ltr">alhawitech@gmail.com</span>
          </div>
          <div className="flex items-center gap-4 text-[11px] text-slate-400">
            <span>تطبيق ضغطة (&lt; 500 KB)</span>
            <span>•</span>
            <span>فتح فوري بدون تسجيل دخول</span>
            <span>•</span>
            <span>حفظ تلقائي بالمعرض والتنزيلات</span>
          </div>
        </div>
      </footer>
    </div>
  );
}
