import React, { useState, useRef, useEffect } from 'react';
import {
  FileImage,
  FileText,
  Files,
  ArrowRight,
  Download,
  Upload,
  RefreshCw,
  Trash2,
  ExternalLink,
  ShieldCheck,
  FolderDown,
  Gavel,
  Scale,
  Globe,
  Building2,
  Car,
  FileCheck2,
  Users,
  Award,
  ScrollText,
  Share2,
  Check,
  CheckCircle2,
  Send,
  Activity,
  Gauge,
  Minimize2,
  Maximize2,
  SlidersHorizontal,
  ChevronDown,
  ChevronUp,
  X,
  Pencil,
  QrCode,
  Copy,
  Zap,
  ZapOff,
  Camera,
  WifiOff,
} from 'lucide-react';
import {
  MultiFormatReader,
  BarcodeFormat,
  DecodeHintType,
  RGBLuminanceSource,
  BinaryBitmap,
  HybridBinarizer,
  GlobalHistogramBinarizer,
} from '@zxing/library';
import {
  compressImageClient,
  compressMultipleImagesClient,
  compressPdfClient,
  mergeImagesToPdfClient,
  CompressionResult,
  CompressionProgress,
} from '../utils/compression';
import { PDFDocument } from 'pdf-lib';
import confetti from 'canvas-confetti';

type ScreenType =
  | 'home'
  | 'compress_image'
  | 'compress_pdf'
  | 'merge_images'
  | 'qr_scanner';

interface LegalPortal {
  id: string;
  title: string;
  category: string;
  url: string;
  icon: React.ReactNode;
  badgeColor: string;
}

export const PhoneSimulator: React.FC = () => {
  // يفتح التطبيق مباشرة على الشاشة الرئيسية فوراً بدون أي تسجيل دخول
  const [currentScreen, setCurrentScreen] = useState<ScreenType>('home');

  // حالة ضغط الصور (صورة أو أكثر < 500 KB)
  const [selectedImagesForCompress, setSelectedImagesForCompress] = useState<File[]>([]);
  const [selectedImage, setSelectedImage] = useState<File | null>(null);
  const [imagePreview, setImagePreview] = useState<string | null>(null);
  const [imageResult, setImageResult] = useState<CompressionResult | null>(null);
  const [isProcessingImage, setIsProcessingImage] = useState(false);

  // حالة ضغط الـ PDF (<500KB)
  const [selectedPdf, setSelectedPdf] = useState<File | null>(null);
  const [pdfResult, setPdfResult] = useState<CompressionResult | null>(null);
  const [isProcessingPdf, setIsProcessingPdf] = useState(false);

  // حالة دمج الصور إلى PDF (<500KB)
  const [selectedImages, setSelectedImages] = useState<File[]>([]);
  const [mergedPdfResult, setMergedPdfResult] = useState<CompressionResult | null>(null);
  const [isProcessingMerge, setIsProcessingMerge] = useState(false);

  // مؤشر التقدم التفاعلي والشفاف لعملية الضغط (صغير، جانبي، واختياري للمحامي)
  const [isProgressIndicatorEnabled, setIsProgressIndicatorEnabled] = useState<boolean>(true);
  const [isProgressExpanded, setIsProgressExpanded] = useState<boolean>(true);
  const [currentProgress, setCurrentProgress] = useState<CompressionProgress | null>(null);
  const [showProgressWidget, setShowProgressWidget] = useState<boolean>(false);

  // مربع حوار تأكيد الحفظ المركزي (3 ثوانٍ تلقائياً مع إغلاق يدوي × وتعديل الاسم وزر حفظ وفتح الملف)
  const [smartToast, setSmartToast] = useState<{
    show: boolean;
    message: string;
    sizeDetail?: string;
    fileType?: 'image' | 'document';
    fileUrl?: string;
    fileName?: string;
    savedItems?: CompressionResult[];
  }>({ show: false, message: '' });
  const [isEditingSaveName, setIsEditingSaveName] = useState(false);
  const [saveNameBaseInput, setSaveNameBaseInput] = useState('');
  const [saveNameExt, setSaveNameExt] = useState('.pdf');
  const smartToastTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const dialogTokenRef = useRef<number>(0);

  const cancelSaveAutoDismiss = () => {
    dialogTokenRef.current += 1;
    if (smartToastTimerRef.current) {
      clearTimeout(smartToastTimerRef.current);
      smartToastTimerRef.current = null;
    }
  };

  const dismissSaveConfirmationDialog = () => {
    cancelSaveAutoDismiss();
    setIsEditingSaveName(false);
    setSmartToast({ show: false, message: '' });
  };

  useEffect(() => {
    return () => {
      if (smartToastTimerRef.current) {
        clearTimeout(smartToastTimerRef.current);
      }
    };
  }, []);

  const showSmartToast = (
    sizeDetail: string,
    fileUrl?: string,
    fileName?: string,
    fileType: 'image' | 'document' = 'document',
    savedItems?: CompressionResult[]
  ) => {
    if (!fileUrl) return;
    if (smartToastTimerRef.current) {
      clearTimeout(smartToastTimerRef.current);
      smartToastTimerRef.current = null;
    }
    const token = ++dialogTokenRef.current;
    const locationMessage =
      fileType === 'image'
        ? 'تم الحفظ في الاستوديو بنجاح'
        : 'تم الحفظ في مجلد التنزيلات (Downloads) بنجاح';

    setIsEditingSaveName(false);
    setSmartToast({
      show: true,
      message: locationMessage,
      sizeDetail,
      fileType,
      fileUrl,
      fileName: fileName || (fileType === 'image' ? 'Daghta_img.jpg' : 'Daghta_doc.pdf'),
      savedItems,
    });

    smartToastTimerRef.current = setTimeout(() => {
      if (dialogTokenRef.current === token) {
        setSmartToast({ show: false, message: '' });
      }
    }, 3000); // يختفي تلقائياً خلال 3 ثوانٍ إذا لم يتفاعل المستخدم
  };

  const startEditingSaveFilename = () => {
    cancelSaveAutoDismiss();
    const currentName = smartToast.fileName || (smartToast.fileType === 'image' ? 'Daghta_img.jpg' : 'Daghta_doc.pdf');
    const dotIdx = currentName.lastIndexOf('.');
    const ext = dotIdx > 0 ? currentName.slice(dotIdx) : (smartToast.fileType === 'image' ? '.jpg' : '.pdf');
    let base = dotIdx > 0 ? currentName.slice(0, dotIdx) : currentName;
    if (smartToast.savedItems && smartToast.savedItems.length > 1 && base.endsWith('_1')) {
      base = base.slice(0, -2);
    }
    setSaveNameExt(ext);
    setSaveNameBaseInput(base);
    setIsEditingSaveName(true);
  };

  const handleConfirmSaveRename = () => {
    cancelSaveAutoDismiss();
    let cleanBase = saveNameBaseInput.trim();
    if (cleanBase.toLowerCase().endsWith(saveNameExt.toLowerCase())) {
      cleanBase = cleanBase.slice(0, -saveNameExt.length).trim();
    }
    cleanBase = cleanBase.replace(/[\\/:*?"<>|\r\n]+/g, '_').replace(/^\.+|\.+$/g, '').trim();
    if (!cleanBase) {
      showFlutterToast('يرجى إدخال اسم صالح للملف');
      return;
    }

    const items = smartToast.savedItems && smartToast.savedItems.length > 0 ? smartToast.savedItems : [];
    let primaryNewName = `${cleanBase}${saveNameExt}`;

    if (items.length > 1) {
      const updatedItems = items.map((item, idx) => ({
        ...item,
        name: `${cleanBase}_${idx + 1}${saveNameExt}`,
      }));
      primaryNewName = updatedItems[0].name;
      updatedItems.forEach((item) => triggerDownload(item.blob, item.name));
      setSmartToast((prev) => ({
        ...prev,
        fileName: primaryNewName,
        savedItems: updatedItems,
      }));
    } else if (items.length === 1) {
      const updated = { ...items[0], name: primaryNewName };
      triggerDownload(updated.blob, updated.name);
      setSmartToast((prev) => ({
        ...prev,
        fileName: primaryNewName,
        savedItems: [updated],
      }));
    } else {
      setSmartToast((prev) => ({
        ...prev,
        fileName: primaryNewName,
      }));
    }

    setIsEditingSaveName(false);
    showFlutterToast(`✅ تم الحفظ بالاسم الجديد: ${primaryNewName}`);
  };

  // إعدادات الحجم المستهدف القابلة للتعديل والمحفوظة محلياً
  // المعيار الموحد الجديد للنيابة العامة: الصور 500KB • الـ PDF 500KB
  const [targetImageKB, setTargetImageKB] = useState<number>(() => {
    if (typeof window !== 'undefined') {
      try {
        const saved = localStorage.getItem('manzoma_target_image_kb_v2');
        if (saved) {
          const parsed = parseInt(saved, 10);
          if (!isNaN(parsed) && parsed > 0) return parsed;
        }
      } catch (_) {}
    }
    return 500; // القيمة الافتراضية الموحدة 500KB
  });

  const [targetPdfKB, setTargetPdfKB] = useState<number>(() => {
    if (typeof window !== 'undefined') {
      try {
        const saved = localStorage.getItem('manzoma_target_pdf_kb');
        if (saved) {
          const parsed = parseInt(saved, 10);
          if (!isNaN(parsed) && parsed > 0) return parsed;
        }
      } catch (_) {}
    }
    return 500; // القيمة الافتراضية 500KB
  });

  // حالة نافذة تعديل الحجم المستهدف
  const [targetEditModal, setTargetEditModal] = useState<{
    isOpen: boolean;
    type: 'image' | 'pdf';
    inputValue: string;
    error?: string;
  }>({
    isOpen: false,
    type: 'image',
    inputValue: '500',
  });

  const openTargetEditor = (type: 'image' | 'pdf', e?: React.MouseEvent) => {
    if (e) e.stopPropagation();
    const currentVal = type === 'image' ? targetImageKB : targetPdfKB;
    setTargetEditModal({
      isOpen: true,
      type,
      inputValue: currentVal.toString(),
      error: undefined,
    });
  };

  const handleSaveTargetKB = () => {
    const parsed = parseInt(targetEditModal.inputValue.trim(), 10);
    if (isNaN(parsed) || parsed <= 0) {
      setTargetEditModal((prev) => ({
        ...prev,
        error: 'يرجى إدخال رقم صحيح موجب أكبر من صفر (مثال: 350 أو 500)',
      }));
      return;
    }

    if (targetEditModal.type === 'image') {
      setTargetImageKB(parsed);
      try {
        localStorage.setItem('manzoma_target_image_kb_v2', parsed.toString());
      } catch (_) {}
      showFlutterToast(`✅ تم تعديل الحجم المستهدف للصور إلى ${parsed} KB`);
    } else {
      setTargetPdfKB(parsed);
      try {
        localStorage.setItem('manzoma_target_pdf_kb', parsed.toString());
      } catch (_) {}
      showFlutterToast(`✅ تم تعديل الحجم المستهدف للـ PDF إلى ${parsed} KB`);
    }

    setTargetEditModal((prev) => ({ ...prev, isOpen: false }));
  };

  const handleResetTargetDefault = () => {
    if (targetEditModal.type === 'image') {
      setTargetImageKB(500);
      try {
        localStorage.removeItem('manzoma_target_image_kb_v2');
      } catch (_) {}
      showFlutterToast('✅ استعادة القيمة الافتراضية للصور (500 KB)');
    } else {
      setTargetPdfKB(500);
      try {
        localStorage.removeItem('manzoma_target_pdf_kb');
      } catch (_) {}
      showFlutterToast('✅ استعادة القيمة الافتراضية للـ PDF (500 KB)');
    }
    setTargetEditModal((prev) => ({ ...prev, isOpen: false }));
  };

  // إشعار سناك بار فلاتر
  const [snackBarMessage, setSnackBarMessage] = useState<string | null>(null);

  // نافذة مشاركة وحفظ الـ PDF المباشرة (Save/Share Sheet)
  const [pdfShareModal, setPdfShareModal] = useState<{
    name: string;
    url: string;
    size: number;
    blob: Blob;
  } | null>(null);

  // نافذة مشاركة التطبيق مع الزملاء + نافذة البوابات القانونية المدمجة
  const [isShareAppModalOpen, setIsShareAppModalOpen] = useState(false);
  const [isPortalsModalOpen, setIsPortalsModalOpen] = useState(false);
  const [copiedShareText, setCopiedShareText] = useState(false);

  const imageInputRef = useRef<HTMLInputElement>(null);
  const pdfInputRef = useRef<HTMLInputElement>(null);
  const multiImagesInputRef = useRef<HTMLInputElement>(null);
  const docCameraInputRef = useRef<HTMLInputElement>(null);
  const [homeStatusText, setHomeStatusText] = useState<string>('جاهز لاختيار وضغط الملفات تلقائياً...');
  const [capturedDocItems, setCapturedDocItems] = useState<Array<{ id: string; file: File; previewUrl: string }>>([]);
  const [isDocReviewOpen, setIsDocReviewOpen] = useState(false);
  const [isProcessingDocSession, setIsProcessingDocSession] = useState(false);

  // ==================== حالة قارئ الباركود وQR Code (يدعم QR والباركود الخطي أوفلاين) ====================
  const qrVideoRef = useRef<HTMLVideoElement>(null);
  const qrStreamRef = useRef<MediaStream | null>(null);
  const qrScanTimerRef = useRef<ReturnType<typeof setInterval> | null>(null);
  const qrImageInputRef = useRef<HTMLInputElement>(null);
  const qrCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const zxingReaderRef = useRef<MultiFormatReader | null>(null);
  const [qrPermissionState, setQrPermissionState] = useState<'idle' | 'granted' | 'denied' | 'unsupported'>('idle');
  const [qrFlashOn, setQrFlashOn] = useState(false);
  const [qrResult, setQrResult] = useState<{ text: string; kind: string; url: string | null } | null>(null);
  const [qrCopied, setQrCopied] = useState(false);

  const getZxingReader = (): MultiFormatReader => {
    if (!zxingReaderRef.current) {
      const reader = new MultiFormatReader();
      const hints = new Map<DecodeHintType, unknown>();
      hints.set(DecodeHintType.CHARACTER_SET, 'UTF-8');
      hints.set(DecodeHintType.TRY_HARDER, true);
      hints.set(DecodeHintType.POSSIBLE_FORMATS, [
        BarcodeFormat.QR_CODE,
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.CODE_128,
        BarcodeFormat.CODE_39,
        BarcodeFormat.CODE_93,
        BarcodeFormat.ITF,
        BarcodeFormat.CODABAR,
      ]);
      reader.setHints(hints);
      zxingReaderRef.current = reader;
    }
    return zxingReaderRef.current;
  };

  const extractValidUrl = (text: string): string | null => {
    const match = text.trim().match(/((?:https?:\/\/|www\.)[^\s]+)/i);
    if (!match || !match[1]) return null;
    const raw = match[1].toLowerCase().startsWith('www.') ? `https://${match[1]}` : match[1];
    try {
      const parsed = new URL(raw);
      if ((parsed.protocol === 'http:' || parsed.protocol === 'https:') && parsed.hostname.includes('.')) {
        return parsed.toString();
      }
    } catch (_) {}
    return null;
  };

  const formatBarcodeLabel = (format?: BarcodeFormat | string): string => {
    if (format === BarcodeFormat.QR_CODE || format === 'qr_code') return 'QR Code';
    if (format === BarcodeFormat.EAN_13 || format === 'ean_13') return 'باركود خطي (EAN-13)';
    if (format === BarcodeFormat.EAN_8 || format === 'ean_8') return 'باركود خطي (EAN-8)';
    if (format === BarcodeFormat.UPC_A || format === 'upc_a') return 'باركود خطي (UPC-A)';
    if (format === BarcodeFormat.UPC_E || format === 'upc_e') return 'باركود خطي (UPC-E)';
    if (format === BarcodeFormat.CODE_128 || format === 'code_128') return 'باركود خطي (Code 128)';
    if (format === BarcodeFormat.CODE_39 || format === 'code_39') return 'باركود خطي (Code 39)';
    if (format === BarcodeFormat.CODE_93 || format === 'code_93') return 'باركود خطي (Code 93)';
    if (format === BarcodeFormat.ITF || format === 'itf') return 'باركود خطي (ITF)';
    if (format === BarcodeFormat.CODABAR || format === 'codabar') return 'باركود خطي (Codabar)';
    return 'باركود / رمز';
  };

  const classifyBarcodeResult = (text: string, format?: BarcodeFormat | string): string => {
    const badge = formatBarcodeLabel(format);
    const lower = text.toLowerCase();
    if (extractValidUrl(text)) return `${badge} • رابط إلكتروني`;
    if (lower.startsWith('wifi:')) return `${badge} • شبكة واي فاي`;
    if (lower.startsWith('begin:vcard') || lower.startsWith('mecard:')) return `${badge} • جهة اتصال`;
    if (/^\d{6,20}$/.test(text)) return `${badge} • رقم مرجعي / تسلسلي`;
    return `${badge} • نص / بيانات`;
  };

  const decodeCanvasWithZxing = (
    canvas: HTMLCanvasElement,
    w: number,
    h: number,
  ): { text: string; format: BarcodeFormat } | null => {
    const ctx = canvas.getContext('2d', { willReadFrequently: true });
    if (!ctx) return null;
    const imgData = ctx.getImageData(0, 0, w, h);
    const reader = getZxingReader();

    const rgbaToLuminance = (rgba: Uint8ClampedArray, sw: number, sh: number): Uint8ClampedArray => {
      const size = sw * sh;
      const lum = new Uint8ClampedArray(size);
      for (let i = 0, p = 0; i < size; i++, p += 4) {
        lum[i] = (rgba[p] + (rgba[p + 1] << 1) + rgba[p + 2]) >> 2;
      }
      return lum;
    };

    const trySource = (rgba: Uint8ClampedArray, sw: number, sh: number) => {
      const lum = rgbaToLuminance(rgba, sw, sh);
      const source = new RGBLuminanceSource(lum, sw, sh);
      try {
        const res = reader.decodeWithState(new BinaryBitmap(new HybridBinarizer(source)));
        if (res && res.getText()) return res;
      } catch (_) {
      } finally {
        reader.reset();
      }
      try {
        const res = reader.decodeWithState(new BinaryBitmap(new GlobalHistogramBinarizer(source)));
        if (res && res.getText()) return res;
      } catch (_) {
      } finally {
        reader.reset();
      }
      return null;
    };

    let result = trySource(imgData.data, w, h);
    if (!result) {
      const rotCanvas = document.createElement('canvas');
      rotCanvas.width = h;
      rotCanvas.height = w;
      const rCtx = rotCanvas.getContext('2d', { willReadFrequently: true });
      if (rCtx) {
        rCtx.translate(h / 2, w / 2);
        rCtx.rotate(Math.PI / 2);
        rCtx.drawImage(canvas, -w / 2, -h / 2);
        const rotData = rCtx.getImageData(0, 0, h, w);
        result = trySource(rotData.data, h, w);
      }
    }

    if (result && result.getText()) {
      return { text: result.getText().trim(), format: result.getBarcodeFormat() };
    }
    return null;
  };

  const stopQrCamera = () => {
    if (qrScanTimerRef.current) {
      clearInterval(qrScanTimerRef.current);
      qrScanTimerRef.current = null;
    }
    if (qrStreamRef.current) {
      qrStreamRef.current.getTracks().forEach((t) => t.stop());
      qrStreamRef.current = null;
    }
    setQrFlashOn(false);
  };

  const applyDecodedResult = (decodedText: string, format?: BarcodeFormat | string) => {
    if (!decodedText) return;
    stopQrCamera();
    setQrResult({
      text: decodedText,
      kind: classifyBarcodeResult(decodedText, format),
      url: extractValidUrl(decodedText),
    });
  };

  const startQrCamera = async () => {
    stopQrCamera();
    setQrResult(null);
    setQrCopied(false);

    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      setQrPermissionState('unsupported');
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } },
        audio: false,
      });
      qrStreamRef.current = stream;
      setQrPermissionState('granted');
      if (qrVideoRef.current) {
        qrVideoRef.current.srcObject = stream;
        await qrVideoRef.current.play().catch(() => {});
      }

      const BarcodeDetectorCtor = (window as unknown as { BarcodeDetector?: any }).BarcodeDetector;
      const nativeDetector = BarcodeDetectorCtor
        ? new BarcodeDetectorCtor({
            formats: [
              'qr_code',
              'ean_13',
              'ean_8',
              'upc_a',
              'upc_e',
              'code_128',
              'code_39',
              'code_93',
              'itf',
              'codabar',
            ],
          })
        : null;

      qrScanTimerRef.current = setInterval(async () => {
        const vid = qrVideoRef.current;
        if (!vid || vid.readyState < 2 || vid.videoWidth === 0) return;
        try {
          if (nativeDetector) {
            const codes = await nativeDetector.detect(vid);
            if (codes && codes.length > 0 && codes[0].rawValue) {
              applyDecodedResult(String(codes[0].rawValue).trim(), codes[0].format);
              return;
            }
          }
          const canvas = qrCanvasRef.current || document.createElement('canvas');
          qrCanvasRef.current = canvas;
          const sw = Math.min(720, vid.videoWidth);
          const sh = Math.max(1, Math.round((vid.videoHeight * sw) / vid.videoWidth));
          canvas.width = sw;
          canvas.height = sh;
          const ctx = canvas.getContext('2d', { willReadFrequently: true });
          if (ctx) {
            ctx.drawImage(vid, 0, 0, sw, sh);
            const zxingHit = decodeCanvasWithZxing(canvas, sw, sh);
            if (zxingHit && zxingHit.text) {
              applyDecodedResult(zxingHit.text, zxingHit.format);
            }
          }
        } catch (_) {}
      }, 180);
    } catch (_) {
      setQrPermissionState('denied');
    }
  };

  const toggleQrFlash = async () => {
    const track = qrStreamRef.current?.getVideoTracks()?.[0];
    if (!track) return;
    const next = !qrFlashOn;
    try {
      await track.applyConstraints({ advanced: [{ torch: next } as MediaTrackConstraintSet] });
      setQrFlashOn(next);
    } catch (_) {
      showFlutterToast('الفلاش غير مدعوم في هذا المتصفح/الجهاز');
    }
  };

  const handleDecodeQrImageFile = async (file: File) => {
    try {
      const bitmap = await createImageBitmap(file);
      const scale = Math.min(1, 1024 / Math.max(bitmap.width, bitmap.height));
      const w = Math.max(1, Math.round(bitmap.width * scale));
      const h = Math.max(1, Math.round(bitmap.height * scale));
      const canvas = document.createElement('canvas');
      canvas.width = w;
      canvas.height = h;
      const ctx = canvas.getContext('2d', { willReadFrequently: true });
      if (ctx) {
        ctx.fillStyle = '#FFFFFF';
        ctx.fillRect(0, 0, w, h);
        ctx.drawImage(bitmap, 0, 0, w, h);
        const zxingHit = decodeCanvasWithZxing(canvas, w, h);
        if (zxingHit && zxingHit.text) {
          applyDecodedResult(zxingHit.text, zxingHit.format);
          return;
        }
      }

      const BarcodeDetectorCtor = (window as unknown as { BarcodeDetector?: any }).BarcodeDetector;
      if (BarcodeDetectorCtor) {
        const detector = new BarcodeDetectorCtor({
          formats: ['qr_code', 'ean_13', 'ean_8', 'upc_a', 'upc_e', 'code_128', 'code_39', 'code_93', 'itf', 'codabar'],
        });
        const codes = await detector.detect(bitmap);
        if (codes && codes.length > 0 && codes[0].rawValue) {
          applyDecodedResult(String(codes[0].rawValue).trim(), codes[0].format);
          return;
        }
      }
      showFlutterToast('لم يتم العثور على رمز QR أو باركود خطي في الصورة المحددة');
    } catch (_) {
      showFlutterToast('تعذر فحص الصورة المحددة');
    }
  };

  useEffect(() => {
    if (currentScreen === 'qr_scanner') {
      startQrCamera();
    } else {
      stopQrCamera();
    }
    return () => {
      stopQrCamera();
    };
  }, [currentScreen]);

  const showFlutterToast = (msg: string) => {
    setSnackBarMessage(msg);
    setTimeout(() => {
      setSnackBarMessage((prev) => (prev === msg ? null : prev));
    }, 3000);
  };

  const formatFileSize = (bytes: number): string => {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  };

  // قائمة الـ 10 مواقع الرسمية للنيابة ومحكمة الأسرة ومصر الرقمية بنفس الترتيب والروابط
  const legalPortals: LegalPortal[] = [
    {
      id: 'ppo',
      title: 'بوابة النيابة العامة',
      category: 'خدمات العرائض والجنائي',
      url: 'https://ppo.gov.eg/',
      icon: <Gavel size={14} className="text-[#2B5B84]" />,
      badgeColor: '#2B5B84',
    },
    {
      id: 'family',
      title: 'محكمة الأسرة',
      category: 'دعاوى الأسرة والولاية على المال',
      url: 'https://ppo.gov.eg/',
      icon: <Users size={14} className="text-[#1D5F75]" />,
      badgeColor: '#1D5F75',
    },
    {
      id: 'digital_egypt',
      title: 'منصة مصر الرقمية',
      category: 'التوثيق والتوكيلات',
      url: 'https://digital.gov.eg/',
      icon: <FileCheck2 size={14} className="text-[#B85A2A]" />,
      badgeColor: '#B85A2A',
    },
    {
      id: 'moj',
      title: 'بوابة وزارة العدل',
      category: 'إقامة الدعاوى والاستعلام',
      url: 'https://moj.gov.eg/',
      icon: <Scale size={14} className="text-[#2B5B84]" />,
      badgeColor: '#2B5B84',
    },
    {
      id: 'cassation',
      title: 'محكمة النقض المصرية',
      category: 'الطعون والأحكام',
      url: 'https://cc.gov.eg/',
      icon: <Building2 size={14} className="text-[#5E467A]" />,
      badgeColor: '#5E467A',
    },
    {
      id: 'state_council',
      title: 'مجلس الدولة المصري',
      category: 'محاكم القضاء الإداري',
      url: 'https://ecs.gov.eg/',
      icon: <ScrollText size={14} className="text-[#2E7457]" />,
      badgeColor: '#2E7457',
    },
    {
      id: 'const_court',
      title: 'المحكمة الدستورية العليا',
      category: 'الأحكام الدستورية',
      url: 'https://hccourt.gov.eg/',
      icon: <Building2 size={14} className="text-[#5E467A]" />,
      badgeColor: '#5E467A',
    },
    {
      id: 'bar_assoc',
      title: 'نقابة المحامين المصرية',
      category: 'الخدمات النقابية',
      url: 'https://egyls.com/',
      icon: <Award size={14} className="text-[#2B5B84]" />,
      badgeColor: '#2B5B84',
    },
    {
      id: 'notary',
      title: 'الشهر العقاري والتوثيق',
      category: 'حجز المواعيد والمعاملات',
      url: 'https://rso.gov.eg/',
      icon: <FileText size={14} className="text-[#1D5F75]" />,
      badgeColor: '#1D5F75',
    },
    {
      id: 'traffic',
      title: 'نيابات المرور الإلكترونية',
      category: 'تظلمات المخالفات',
      url: 'https://ppo.gov.eg/',
      icon: <Car size={14} className="text-[#B85A2A]" />,
      badgeColor: '#B85A2A',
    },
  ];

  const openPortalUrl = (url: string, title: string) => {
    showFlutterToast(`جاري فتح موقع: ${title}`);
    window.open(url, '_blank', 'noopener,noreferrer');
  };

  const generateSampleImage = async (title: string, sizeKB = 1600): Promise<File> => {
    const canvas = document.createElement('canvas');
    canvas.width = 2200;
    canvas.height = 1600;
    const ctx = canvas.getContext('2d');
    if (ctx) {
      // خلفية الورق الرسمي
      ctx.fillStyle = '#FCFDFE';
      ctx.fillRect(0, 0, 2200, 1600);

      // إطار المستند الرسمي
      ctx.strokeStyle = '#1e3a8a';
      ctx.lineWidth = 14;
      ctx.strokeRect(50, 50, 2100, 1500);

      ctx.strokeStyle = '#b45309';
      ctx.lineWidth = 4;
      ctx.strokeRect(70, 70, 2060, 1460);

      // ترويسة المستند
      ctx.fillStyle = '#1e3a8a';
      ctx.font = 'bold 56px Cairo, Arial';
      ctx.fillText('جمهورية مصر العربية - وزارة العدل - مصلحة الشهر العقاري والتوثيق', 180, 200);
      ctx.font = 'bold 46px Cairo, Arial';
      ctx.fillText(title, 180, 290);

      ctx.fillStyle = '#334155';
      ctx.font = '34px Cairo, Arial';
      ctx.fillText('مستند رسمي معتمد موجه لمنظومة النيابة العامة ومصر الرقمية والمحاكم', 180, 380);
      ctx.fillText(`ألوان وأختام أصلية كاملة 100% • الحجم الأصلي: ~${sizeKB} KB • ضغط دقيق < 500 KB`, 180, 440);

      // خطوط نصوص قانونية واضحة
      ctx.fillStyle = '#0f172a';
      ctx.font = '30px Cairo, Arial';
      ctx.fillText('إنه في يوم الموافق / / قد حضر أمامنا نحن الموثق بالشهر العقاري:', 180, 540);
      ctx.fillText('السيد / المستشار القانوني وقرر توكيل الأستاذ المحامي في كافة القضايا...', 180, 600);

      // 1. رسم ختم النسر الرسمي الدائري بالأحمر القرمزي المعتمد (Red Seal)
      ctx.save();
      ctx.translate(1650, 800);
      ctx.strokeStyle = '#dc2626'; // أحمر قرمزي
      ctx.lineWidth = 6;
      ctx.beginPath();
      ctx.arc(0, 0, 140, 0, Math.PI * 2);
      ctx.stroke();

      ctx.lineWidth = 3;
      ctx.beginPath();
      ctx.arc(0, 0, 120, 0, Math.PI * 2);
      ctx.stroke();

      ctx.fillStyle = '#dc2626';
      ctx.font = 'bold 22px Cairo, Arial';
      ctx.textAlign = 'center';
      ctx.fillText('جمهورية مصر العربية', 0, -60);
      ctx.fillText('★ وزارة العدل ★', 0, 0);
      ctx.fillText('خاتم شعار الجمهورية', 0, 60);
      ctx.restore();

      // 2. توقيع حي بالمداد الأزرق (Blue Ink Signature)
      ctx.save();
      ctx.strokeStyle = '#2563eb';
      ctx.lineWidth = 7;
      ctx.beginPath();
      ctx.moveTo(350, 850);
      ctx.bezierCurveTo(450, 750, 520, 950, 650, 820);
      ctx.bezierCurveTo(720, 780, 800, 890, 890, 800);
      ctx.stroke();

      ctx.fillStyle = '#1d4ed8';
      ctx.font = 'bold 28px Cairo, Arial';
      ctx.fillText('توقيع الموثق الرسمي المعتمد (مداد أزرق)', 380, 930);
      ctx.restore();

      // 3. دمغة نقابة المحامين / الشهر العقاري باللون الأخضر والذهبي
      ctx.save();
      ctx.fillStyle = '#047857';
      ctx.fillRect(180, 1050, 260, 140);
      ctx.fillStyle = '#ffffff';
      ctx.font = 'bold 24px Cairo, Arial';
      ctx.fillText('دمغة محاماة رسمية', 210, 1130);
      ctx.restore();

      // تفاصيل محاكاة الحجم والورق عالي الكثافة
      for (let i = 0; i < 220; i++) {
        ctx.fillStyle = `hsla(${(i * 15) % 360}, 75%, 45%, 0.65)`;
        ctx.beginPath();
        ctx.arc(
          200 + Math.random() * 1800,
          700 + Math.random() * 750,
          Math.random() * 12 + 3,
          0,
          Math.PI * 2
        );
        ctx.fill();
      }
    }

    const blob = await new Promise<Blob>((res) =>
      canvas.toBlob((b) => res(b!), 'image/jpeg', 0.98)
    );
    return new File([blob], `tawkeel_colored_${Date.now()}.jpg`, { type: 'image/jpeg' });
  };

  const triggerDownload = (blob: Blob, filename: string) => {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(url), 10000);
  };

  // إضافة صور ملتقطة (#5) إلى جلسة المراجعة بنفس الترتيب مع إمكانية الإضافة والحذف
  const handleAddCapturedDocFiles = (fileList: FileList | null) => {
    if (!fileList || fileList.length === 0) return;
    const files = Array.from(fileList);
    const additions = files.map((file, idx) => ({
      id: `${Date.now()}_${idx}_${Math.random().toString(36).slice(2, 7)}`,
      file,
      previewUrl: URL.createObjectURL(file),
    }));
    setCapturedDocItems((prev) => {
      const next = [...prev, ...additions];
      setHomeStatusText(`تم التقاط ${next.length} صورة — راجع الصور أو اختر طريقة الحفظ.`);
      return next;
    });
    setIsDocReviewOpen(true);
  };

  const clearCapturedDocSession = () => {
    setCapturedDocItems((prev) => {
      prev.forEach((item) => URL.revokeObjectURL(item.previewUrl));
      return [];
    });
    setIsDocReviewOpen(false);
  };

  const removeCapturedDocItem = (id: string) => {
    setCapturedDocItems((prev) => {
      const target = prev.find((item) => item.id === id);
      if (target) URL.revokeObjectURL(target.previewUrl);
      const next = prev.filter((item) => item.id !== id);
      return next;
    });
  };

  // ضغط صورة مستند واحدة (#5) بحد أقصى صارم أقل من 500 KB دون تعديل آلية الخدمة 1
  const compressSingleDocBlobUnder500Kb = async (file: File): Promise<Blob> => {
    const STRICT_DOC_MAX_BYTES = 495 * 1024;
    const result: CompressionResult = await compressImageClient(file, STRICT_DOC_MAX_BYTES);
    let finalBlob: Blob = result.blob;

    if (finalBlob.size > STRICT_DOC_MAX_BYTES) {
      const dataUrl = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result));
        reader.onerror = () => reject(new Error('تعذر قراءة الصورة المصوّرة'));
        reader.readAsDataURL(file);
      });
      const img = await new Promise<HTMLImageElement>((resolve, reject) => {
        const el = new Image();
        el.onload = () => resolve(el);
        el.onerror = () => reject(new Error('تعذر فك تشفير الصورة المصوّرة'));
        el.src = dataUrl;
      });

      const maxDim = Math.min(Math.max(img.width, img.height), 1800);
      let bestBlob: Blob | null = null;
      const dims = [maxDim, 1440, 1200, 960, 840, 720];
      const quals = [0.72, 0.65, 0.58, 0.50, 0.42, 0.34];

      outer: for (const d of dims) {
        const scale = Math.min(1, d / Math.max(img.width, img.height));
        const w = Math.max(1, Math.round(img.width * scale));
        const h = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext('2d');
        if (!ctx) continue;
        ctx.fillStyle = '#FFFFFF';
        ctx.fillRect(0, 0, w, h);
        ctx.imageSmoothingEnabled = true;
        ctx.imageSmoothingQuality = 'high';
        ctx.drawImage(img, 0, 0, w, h);
        for (const q of quals) {
          const b = await new Promise<Blob | null>((res) =>
            canvas.toBlob((blob) => res(blob), 'image/jpeg', q)
          );
          if (b) {
            bestBlob = b;
            if (b.size <= STRICT_DOC_MAX_BYTES) break outer;
          }
        }
      }
      if (bestBlob) {
        finalBlob = bestBlob;
      }
    }
    return finalBlob;
  };

  // حفظ صور جلسة الخدمة #5 منفصلة (< 500 KB) داخل Daghta/Images
  const handleSaveDocSessionAsImages = async () => {
    if (capturedDocItems.length === 0 || isProcessingDocSession) return;
    const items = [...capturedDocItems];
    setIsProcessingDocSession(true);
    setIsDocReviewOpen(false);
    setHomeStatusText(
      items.length === 1
        ? '⏳ جاري ضغط المستند المصوّر إلى أقل من 500 KB...'
        : `⏳ جاري ضغط وحفظ ${items.length} صور داخل Daghta/Images (< 500 KB)...`
    );

    try {
      const results: CompressionResult[] = [];
      let totalBytes = 0;

      for (let i = 0; i < items.length; i++) {
        const item = items[i];
        const finalBlob = await compressSingleDocBlobUnder500Kb(item.file);
        const finalName = `Daghta_doc_${Date.now()}_${i + 1}.jpg`;
        const finalUrl = URL.createObjectURL(finalBlob);
        totalBytes += finalBlob.size;
        results.push({
          blob: finalBlob,
          url: finalUrl,
          originalSize: item.file.size,
          compressedSize: finalBlob.size,
          reductionPercentage:
            item.file.size > 0 ? Math.max(0, Math.round((1 - finalBlob.size / item.file.size) * 100)) : 0,
          name: finalName,
        });
        triggerDownload(finalBlob, finalName);
      }

      clearCapturedDocSession();
      const totalKb = Math.max(1, Math.round(totalBytes / 1024));
      const singleKb = Math.max(1, Math.round(results[results.length - 1].compressedSize / 1024));
      setHomeStatusText(
        results.length === 1
          ? `✅ تم تصوير المستند وضغطه وحفظه في Daghta/Images (${singleKb} KB)`
          : `✅ تم حفظ ${results.length} صور مضغوطة في Daghta/Images (إجمالي: ${totalKb} KB)`
      );
      showSmartToast(
        results.length === 1
          ? `(الحجم النهائي: ${singleKb} KB)`
          : `(عدد الصور: ${results.length} • إجمالي: ${totalKb} KB)`,
        results[0].url,
        results[0].name,
        'image',
        results
      );
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'خطأ غير معروف';
      setHomeStatusText(`❌ تعذر حفظ الصور: ${msg}`);
      showFlutterToast(`تعذر حفظ الصور: ${msg}`);
    } finally {
      setIsProcessingDocSession(false);
    }
  };

  // دمج صور جلسة الخدمة #5 بنفس ترتيب التقاطها في ملف PDF واحد (< 500 KB) وحفظه في Daghta/PDF
  const handleSaveDocSessionAsPdf = async () => {
    if (capturedDocItems.length < 2 || isProcessingDocSession) return;
    const STRICT_DOC_MAX_BYTES = 495 * 1024;
    const files = capturedDocItems.map((it) => it.file);
    setIsProcessingDocSession(true);
    setIsDocReviewOpen(false);
    setHomeStatusText(`⏳ جاري دمج ${files.length} صور في ملف PDF مضغوط (< 500 KB)...`);

    try {
      let pdfRes: CompressionResult = await mergeImagesToPdfClient(files, STRICT_DOC_MAX_BYTES);
      let finalBlob: Blob = pdfRes.blob;

      // خط أمان إضافي لضمان خروج ملف PDF أقل من 500 KB حتى للصور المزدحمة أو الكثيرة
      if (finalBlob.size > STRICT_DOC_MAX_BYTES) {
        const loadedImgs: HTMLImageElement[] = [];
        for (const f of files) {
          const dataUrl = await new Promise<string>((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(String(reader.result));
            reader.onerror = () => reject(new Error('تعذر قراءة إحدى الصور'));
            reader.readAsDataURL(f);
          });
          const img = await new Promise<HTMLImageElement>((resolve, reject) => {
            const el = new Image();
            el.onload = () => resolve(el);
            el.onerror = () => reject(new Error('تعذر فك تشفير إحدى الصور'));
            el.src = dataUrl;
          });
          loadedImgs.push(img);
        }

        const dims = [1200, 1000, 840, 700, 560, 480];
        const quals = [0.60, 0.50, 0.42, 0.34, 0.26];
        outerPdf: for (const d of dims) {
          for (const q of quals) {
            const pdfDoc = await PDFDocument.create();
            for (const img of loadedImgs) {
              const scale = Math.min(1, d / Math.max(img.width, img.height));
              const w = Math.max(1, Math.round(img.width * scale));
              const h = Math.max(1, Math.round(img.height * scale));
              const canvas = document.createElement('canvas');
              canvas.width = w;
              canvas.height = h;
              const ctx = canvas.getContext('2d');
              if (!ctx) continue;
              ctx.fillStyle = '#FFFFFF';
              ctx.fillRect(0, 0, w, h);
              ctx.imageSmoothingEnabled = true;
              ctx.imageSmoothingQuality = 'high';
              ctx.drawImage(img, 0, 0, w, h);
              const jpgBlob = await new Promise<Blob>((res) =>
                canvas.toBlob((b) => res(b!), 'image/jpeg', q)
              );
              const embedded = await pdfDoc.embedJpg(await jpgBlob.arrayBuffer());
              const isLandscape = img.width > img.height;
              const pageW = isLandscape ? 841.89 : 595.28;
              const pageH = isLandscape ? 595.28 : 841.89;
              const page = pdfDoc.addPage([pageW, pageH]);
              const margin = 8;
              const fit = Math.min((pageW - margin * 2) / embedded.width, (pageH - margin * 2) / embedded.height);
              const drawW = embedded.width * fit;
              const drawH = embedded.height * fit;
              page.drawImage(embedded, {
                x: margin + (pageW - margin * 2 - drawW) / 2,
                y: margin + (pageH - margin * 2 - drawH) / 2,
                width: drawW,
                height: drawH,
              });
            }
            const bytes = await pdfDoc.save();
            const candidate = new Blob([bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer], { type: 'application/pdf' });
            finalBlob = candidate;
            if (candidate.size <= STRICT_DOC_MAX_BYTES) break outerPdf;
          }
        }
      }

      const finalName = `Daghta_doc_merged_${Date.now()}.pdf`;
      const finalUrl = URL.createObjectURL(finalBlob);
      const originalTotal = files.reduce((acc, f) => acc + f.size, 0);
      const mergedResult: CompressionResult = {
        blob: finalBlob,
        url: finalUrl,
        originalSize: originalTotal,
        compressedSize: finalBlob.size,
        reductionPercentage:
          originalTotal > 0 ? Math.max(0, Math.round((1 - finalBlob.size / originalTotal) * 100)) : 0,
        name: finalName,
      };
      triggerDownload(finalBlob, finalName);
      clearCapturedDocSession();
      const finalKb = Math.max(1, Math.round(finalBlob.size / 1024));
      setHomeStatusText(`✅ تم دمج ${files.length} صفحات في PDF وحفظه في Daghta/PDF (${finalKb} KB)`);
      showSmartToast(`(تم حفظ PDF • الحجم النهائي: ${finalKb} KB)`, finalUrl, finalName, 'document', [mergedResult]);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'خطأ غير معروف';
      setHomeStatusText(`❌ تعذر دمج الصور في PDF: ${msg}`);
      showFlutterToast(`تعذر دمج الصور في PDF: ${msg}`);
    } finally {
      setIsProcessingDocSession(false);
    }
  };

  const handleShareApp = async () => {
    const shareData = {
      title: 'تطبيق «ضغطة» لتصغير حجم الصور والـ PDF للمنظومة القضائية',
      text: 'زميلي العزيز المحامي ⚖️\nإليك تطبيق «ضغطة» لتصغير حجم الصور وملفات الـ PDF للمنظومة القضائية بحد أقصى 500 KB لتناسب اشتراطات النيابة ومصر الرقمية.\n• حفظ الصور مباشرة في المعرض (Gallery)\n• حفظ وفتح ملفات الـ PDF في التنزيلات\nAl-Hawai Tech\nalhawitech@gmail.com',
      url: window.location.href,
    };

    if (navigator.share) {
      try {
        await navigator.share(shareData);
        return;
      } catch (e) {
        // Fallback to modal if cancelled or unsupported
      }
    }
    setIsShareAppModalOpen(true);
  };

  const handleCompressImageAction = async () => {
    const filesToCompress = selectedImagesForCompress.length > 0 
      ? selectedImagesForCompress 
      : (selectedImage ? [selectedImage] : []);
    
    if (filesToCompress.length === 0) return;

    setIsProcessingImage(true);
    const totalOriginalBytes = filesToCompress.reduce((acc, f) => acc + f.size, 0);
    const targetImageBytes = Math.round(targetImageKB * 1024 * 0.97);

    if (isProgressIndicatorEnabled) {
      setShowProgressWidget(true);
      setCurrentProgress({
        stage: 'بدء تحليل وفحص الصور...',
        percent: 8,
        originalSize: totalOriginalBytes,
        currentSize: totalOriginalBytes,
        totalPages: filesToCompress.length,
        currentPage: 1,
        targetMax: targetImageBytes * filesToCompress.length,
        detail: `استهداف أقل من ${targetImageKB} KB لكل صورة مع الحفاظ التام على الألوان`,
      });
    }

    try {
      // ضغط الصور لتكون أقل من targetImageKB مع الحفاظ الكامل على الألوان وترشيح عالي الدقة
      const results = await compressMultipleImagesClient(
        filesToCompress,
        targetImageBytes,
        (progress) => {
          if (isProgressIndicatorEnabled) {
            setCurrentProgress(progress);
          }
        }
      );
      
      // حفظ / تنزيل فوري وتلقائي لكافة الصور في المعرض بدون نوافذ معلقة
      results.forEach((res) => {
        triggerDownload(res.blob, res.name);
      });

      if (results.length > 0) {
        setImageResult(results[0]);
      }

      confetti({ particleCount: 35, spread: 60, origin: { y: 0.8 } });

      if (results.length === 1 && results[0]?.url && results[0].compressedSize > 0) {
        const kb = (results[0].compressedSize / 1024).toFixed(1);
        showSmartToast(`(الحجم: ${kb} KB)`, results[0].url, results[0].name, 'image', results);
      } else if (results.length > 1 && results[0]?.url) {
        const totalKb = (results.reduce((acc, r) => acc + r.compressedSize, 0) / 1024).toFixed(1);
        showSmartToast(`(عدد الصور: ${results.length} • إجمالي: ${totalKb} KB)`, results[0].url, results[0].name, 'image', results);
      }

      // إبقاء المؤشر 3 ثوانٍ بعد الاكتمال لعرض الشفافية والنتيجة للمحامي
      setTimeout(() => {
        setShowProgressWidget(false);
      }, 3500);
    } catch (err: any) {
      showFlutterToast(`❌ خطأ: ${err.message || 'فشل ضغط الصورة'}`);
      setShowProgressWidget(false);
    } finally {
      setIsProcessingImage(false);
    }
  };

  const handleCompressPdfAction = async () => {
    if (!selectedPdf) return;

    setIsProcessingPdf(true);
    const targetPdfBytes = Math.round(targetPdfKB * 1024 * 0.97);

    if (isProgressIndicatorEnabled) {
      setShowProgressWidget(true);
      setCurrentProgress({
        stage: 'تحليل مستند الـ PDF واستخراج الصفحات...',
        percent: 10,
        originalSize: selectedPdf.size,
        currentSize: selectedPdf.size,
        targetMax: targetPdfBytes,
        detail: `استهداف أقل من ${targetPdfKB} KB مع الحفاظ على النصوص والأختام`,
      });
    }

    try {
      // ضغط ملف الـ PDF ليكون أقل من targetPdfKB مع حفظ فوري
      const result = await compressPdfClient(
        selectedPdf,
        targetPdfBytes,
        (progress) => {
          if (isProgressIndicatorEnabled) {
            setCurrentProgress(progress);
          }
        }
      );
      setPdfResult(result);
      triggerDownload(result.blob, result.name);

      confetti({ particleCount: 35, spread: 60, origin: { y: 0.8 } });
      if (result?.url && result.compressedSize > 0) {
        const kb = (result.compressedSize / 1024).toFixed(1);
        showSmartToast(`(الحجم: ${kb} KB)`, result.url, result.name, 'document', [result]);
      }

      setTimeout(() => {
        setShowProgressWidget(false);
      }, 3500);
    } catch (err: any) {
      showFlutterToast(`❌ خطأ: ${err.message || 'فشل ضغط ملف PDF'}`);
      setShowProgressWidget(false);
    } finally {
      setIsProcessingPdf(false);
    }
  };

  const handleMergeImagesAction = async () => {
    if (selectedImages.length === 0) return;

    setIsProcessingMerge(true);
    const totalBytes = selectedImages.reduce((acc, f) => acc + f.size, 0);
    const targetPdfBytes = Math.round(targetPdfKB * 1024 * 0.97);

    if (isProgressIndicatorEnabled) {
      setShowProgressWidget(true);
      setCurrentProgress({
        stage: 'تجهيز صور المستند للدمج في PDF موحد...',
        percent: 10,
        originalSize: totalBytes,
        currentSize: totalBytes,
        targetMax: targetPdfBytes,
        totalPages: selectedImages.length,
        currentPage: 1,
        detail: `استهداف أقل من ${targetPdfKB} KB وتطبيق الألوان الكاملة`,
      });
    }

    try {
      // دمج الصور في PDF واحد بالألوان الكاملة وأقل من targetPdfKB مع حفظ فوري
      const result = await mergeImagesToPdfClient(
        selectedImages,
        targetPdfBytes,
        (progress) => {
          if (isProgressIndicatorEnabled) {
            setCurrentProgress(progress);
          }
        }
      );
      setMergedPdfResult(result);
      triggerDownload(result.blob, result.name);

      confetti({ particleCount: 45, spread: 70, origin: { y: 0.8 } });
      if (result?.url && result.compressedSize > 0) {
        const kb = (result.compressedSize / 1024).toFixed(1);
        showSmartToast(`(الحجم: ${kb} KB)`, result.url, result.name, 'document', [result]);
      }

      setTimeout(() => {
        setShowProgressWidget(false);
      }, 3500);
    } catch (err: any) {
      showFlutterToast(`❌ خطأ: ${err.message || 'فشل دمج الصور'}`);
      setShowProgressWidget(false);
    } finally {
      setIsProcessingMerge(false);
    }
  };

  return (
    <div className="flex flex-col items-center">
      {/* إطار الهاتف الذكي التفاعلي */}
      <div className="relative w-[340px] sm:w-[380px] h-[720px] bg-slate-900 rounded-[48px] p-3 shadow-2xl shadow-blue-950/40 border-4 border-slate-700/80 ring-1 ring-slate-600/30 flex flex-col overflow-hidden select-none">
        
        {/* شريط الحالة */}
        <div className="relative z-20 flex items-center justify-between px-6 pt-2 pb-1 text-[11px] font-semibold text-slate-300">
          <span>10:30</span>
          <div className="w-24 h-4 bg-slate-950 rounded-full flex items-center justify-center gap-1.5">
            <div className="w-2.5 h-2.5 rounded-full bg-slate-900 border border-slate-800" />
            <div className="w-1.5 h-1.5 rounded-full bg-teal-500/40" />
          </div>
          <div className="flex items-center gap-1.5">
            <span className="text-[10px]">4G</span>
            <div className="w-5 h-2.5 border border-slate-400 rounded-sm p-0.5 flex items-center">
              <div className="h-full w-full bg-emerald-400 rounded-[1px]" />
            </div>
          </div>
        </div>

        {/* شاشة الهاتف الداخلية */}
        <div className="relative flex-1 bg-slate-50 text-slate-900 rounded-[38px] overflow-hidden flex flex-col">
          
          {/* الهيدر العلوي الموحد في الشاشة الرئيسية (شعار يميناً + ترحيب في المنتصف + مشاركة يساراً) */}
          {currentScreen === 'home' ? (
            <div className="bg-[#0F2557] text-white px-2.5 py-2 flex items-center gap-2 border-b-2 border-[#D4AF37] shadow-sm z-10 shrink-0">
              <img
                src="/assets/brand/mipmap-xxxhdpi/ic_launcher.png"
                alt="شعار تطبيق ضغطة"
                referrerPolicy="no-referrer"
                className="w-[54px] h-[54px] rounded-[11px] object-contain shrink-0"
              />
              <div className="flex-1 min-w-0">
                <div className="flex items-center gap-1">
                  <h3 className="text-[11.5px] font-bold text-white leading-tight truncate">
                    أهلاً بك زميلي المحامي ⚖️
                  </h3>
                  <Scale size={12} className="text-[#FDE047] shrink-0" />
                </div>
                <p className="text-[9px] text-[#DCE8F5] leading-[1.35] mt-0.5">
                  اضغط صورك ومستنداتك بضغطة واحدة، ووفر مساحة على موبايلك، وجهزها لاى موقع
                </p>
              </div>
              <button
                onClick={handleShareApp}
                className="px-2 py-1.5 bg-[#FDE047] hover:bg-[#FACC15] text-[#0F2557] rounded-lg font-bold text-[10px] flex items-center gap-0.5 shadow-xs transition-all active:scale-95 shrink-0"
                title="مشاركة التطبيق"
              >
                <span>مشاركة</span>
                <span aria-hidden="true">↗</span>
              </button>
            </div>
          ) : (
            <>
              {/* شريط التطبيق العلوي للشاشات الفرعية */}
              <div className="bg-[#0F2557] text-white px-3.5 py-2.5 flex items-center justify-between border-b-2 border-[#D4AF37] shadow-sm z-10 shrink-0">
                <button
                  onClick={() => setCurrentScreen('home')}
                  className="px-2 py-1 hover:bg-white/10 rounded-lg text-white flex items-center gap-1.5 text-xs font-bold transition-colors"
                >
                  <ArrowRight size={17} />
                  <span>رجوع</span>
                </button>

                <button
                  onClick={handleShareApp}
                  className="px-2.5 py-1.5 bg-[#FDE047] hover:bg-[#FACC15] text-[#0F2557] rounded-lg font-bold text-[11px] flex items-center gap-1 shadow-xs transition-all active:scale-95 shrink-0"
                  title="مشاركة التطبيق"
                >
                  <Share2 size={12} />
                  <span>مشاركة</span>
                </button>
              </div>

              {/* شريط التحكم السريع بمؤشر الشفافية (للشاشات الفرعية) */}
              <div className="bg-[#0B1D48] text-slate-200 px-3 py-1 flex items-center justify-between text-[10px] border-b border-blue-950 z-10 shrink-0">
                <span className="text-slate-300">منظومة النيابة ومصر الرقمية</span>
                <button
                  onClick={() => {
                    const nextState = !isProgressIndicatorEnabled;
                    setIsProgressIndicatorEnabled(nextState);
                    if (nextState) {
                      setShowProgressWidget(true);
                      if (!currentProgress) {
                        setCurrentProgress({
                          stage: 'جاهز لمراقبة عملية الضغط',
                          percent: 100,
                          originalSize: 1850 * 1024,
                          currentSize: 395 * 1024,
                          targetMax: 470 * 1024,
                          totalPages: 3,
                          currentPage: 3,
                          detail: 'يعرض الحجم اللحظي ونسبة الإنجاز بشفافية',
                        });
                      }
                      showFlutterToast('تم تفعيل مؤشر التقدم الشفاف الجانبي ✓');
                    } else {
                      setShowProgressWidget(false);
                      showFlutterToast('تم إخفاء مؤشر التقدم الجانبي (اختياري)');
                    }
                  }}
                  className={`px-2 py-0.5 rounded-md font-bold flex items-center gap-1 transition-all ${
                    isProgressIndicatorEnabled
                      ? 'bg-teal-500/20 text-teal-200 border border-teal-400/30'
                      : 'bg-slate-800 text-slate-400 border border-slate-700 hover:text-slate-200'
                  }`}
                  title="تفعيل أو إلغاء مؤشر التقدم الجانبي الشفاف"
                >
                  <Activity size={10} className={isProgressIndicatorEnabled ? 'text-teal-300' : 'text-slate-400'} />
                  <span>المؤشر: {isProgressIndicatorEnabled ? 'مفعّل' : 'معطّل'}</span>
                </button>
              </div>
            </>
          )}

          {/* ==================== مؤشر التقدم التفاعلي (صغير وجانبي واختياري) ==================== */}
          {isProgressIndicatorEnabled && showProgressWidget && currentProgress && (
            <div
              className={`absolute top-20 right-2 z-40 transition-all duration-300 ${
                isProgressExpanded ? 'w-[230px]' : 'w-auto'
              }`}
            >
              {isProgressExpanded ? (
                /* البطاقة الجانبية المدمجة (Compact Side Card) */
                <div className="bg-slate-900/95 backdrop-blur-md border border-teal-500/40 rounded-2xl p-3 shadow-2xl text-right text-white space-y-2 animate-fade-in ring-1 ring-white/10">
                  {/* ترويسة المؤشر الجانبي مع أزرار التصغير والإغلاق الاختياري */}
                  <div className="flex items-center justify-between border-b border-slate-800 pb-1.5">
                    <div className="flex items-center gap-1.5">
                      <span className="relative flex h-2 w-2">
                        <span className={`animate-ping absolute inline-flex h-full w-full rounded-full opacity-75 ${
                          currentProgress.percent === 100 ? 'bg-emerald-400' : 'bg-teal-400'
                        }`} />
                        <span className={`relative inline-flex rounded-full h-2 w-2 ${
                          currentProgress.percent === 100 ? 'bg-emerald-500' : 'bg-teal-500'
                        }`} />
                      </span>
                      <span className="font-bold text-[11px] text-teal-300 flex items-center gap-1">
                        <Activity size={11} />
                        <span>مؤشر الشفافية</span>
                      </span>
                    </div>

                    <div className="flex items-center gap-1">
                      {/* زر التصغير لشريط مصغر جانبي */}
                      <button
                        onClick={() => setIsProgressExpanded(false)}
                        className="p-1 hover:bg-slate-800 rounded text-slate-400 hover:text-white transition-colors"
                        title="تصغير المؤشر"
                      >
                        <Minimize2 size={11} />
                      </button>
                      {/* زر الإغلاق الاختياري للمحامي */}
                      <button
                        onClick={() => setShowProgressWidget(false)}
                        className="p-1 hover:bg-slate-800 rounded text-slate-400 hover:text-red-300 transition-colors"
                        title="إخفاء المؤشر (اختياري)"
                      >
                        <X size={11} />
                      </button>
                    </div>
                  </div>

                  {/* النسبة المئوية لإتمام الضغط وشريط التقدم */}
                  <div>
                    <div className="flex items-center justify-between text-[11px] mb-1">
                      <span className="text-slate-300 font-semibold text-[10px]">نسبة الإنجاز:</span>
                      <span className="font-bold font-mono text-teal-300 bg-teal-950/60 px-1.5 py-0.5 rounded border border-teal-500/30 text-[11px]">
                        {currentProgress.percent}%
                      </span>
                    </div>
                    <div className="w-full bg-slate-800 rounded-full h-2 overflow-hidden border border-slate-700/60">
                      <div
                        className={`h-full transition-all duration-300 rounded-full ${
                          currentProgress.percent === 100
                            ? 'bg-gradient-to-r from-emerald-500 to-teal-400'
                            : 'bg-gradient-to-r from-blue-500 via-teal-400 to-emerald-400'
                        }`}
                        style={{ width: `${currentProgress.percent}%` }}
                      />
                    </div>
                  </div>

                  {/* الحجم الحالي للملف مقارنة بالحجم الأصلي (عرض مباشر للشفافية) */}
                  <div className="bg-slate-950/70 border border-slate-800 rounded-xl p-2 space-y-1">
                    <div className="flex items-center justify-between text-[10.5px]">
                      <span className="text-slate-400">الحجم الحالي:</span>
                      <span className="font-bold font-mono text-emerald-400">
                        {formatFileSize(currentProgress.currentSize)}
                      </span>
                    </div>
                    <div className="flex items-center justify-between text-[10px]">
                      <span className="text-slate-500">الحجم الأصلي:</span>
                      <span className="font-mono text-slate-400 line-through">
                        {formatFileSize(currentProgress.originalSize)}
                      </span>
                    </div>
                    <div className="pt-1 border-t border-slate-800/80 flex items-center justify-between text-[9.5px]">
                      <span className="text-slate-400">الحد الأقصى:</span>
                      <span className="text-amber-300 font-semibold font-mono">
                        &lt; {currentProgress.targetMax ? formatFileSize(currentProgress.targetMax) : '500 KB'}
                      </span>
                    </div>
                  </div>

                  {/* مرحلة المعالجة والشفافية الحالية */}
                  <div className="text-[10px] text-slate-300 bg-slate-800/50 p-1.5 rounded-lg border border-slate-700/40">
                    <div className="flex items-center justify-between mb-0.5">
                      <span className="font-bold text-teal-400 truncate max-w-[130px]">
                        {currentProgress.stage}
                      </span>
                      {currentProgress.totalPages && (
                        <span className="text-[9px] bg-slate-700 text-slate-200 px-1 py-0.2 rounded font-mono">
                          {currentProgress.currentPage || 1}/{currentProgress.totalPages}
                        </span>
                      )}
                    </div>
                    {currentProgress.detail && (
                      <p className="text-[9px] text-slate-400 leading-tight">
                        {currentProgress.detail}
                      </p>
                    )}
                  </div>
                </div>
              ) : (
                /* الشريط المصغر الجانبي (Mini Pill) */
                <button
                  onClick={() => setIsProgressExpanded(true)}
                  className="bg-slate-900/95 hover:bg-slate-800 text-white border border-teal-500/50 hover:border-teal-400 rounded-full px-2.5 py-1.5 shadow-xl flex items-center gap-1.5 text-[10.5px] backdrop-blur-md transition-all active:scale-95 animate-fade-in group"
                  title="توسيع مؤشر الشفافية"
                >
                  <span className="w-2 h-2 rounded-full bg-teal-400 animate-pulse" />
                  <span className="font-bold font-mono text-teal-300">{currentProgress.percent}%</span>
                  <span className="text-[10px] font-mono text-emerald-400">
                    {formatFileSize(currentProgress.currentSize)}
                  </span>
                  <ChevronDown size={12} className="text-teal-400 group-hover:translate-y-0.5 transition-transform" />
                </button>
              )}
            </div>
          )}

          {/* زر عائم جانبي لعرض مؤشر التقدم الشفاف في الشاشات الفرعية فقط */}
          {currentScreen !== 'home' && isProgressIndicatorEnabled && (!showProgressWidget || !currentProgress) && (
            <button
              onClick={() => {
                setShowProgressWidget(true);
                if (!currentProgress) {
                  setCurrentProgress({
                    stage: 'جاهز لعرض مؤشر الشفافية',
                    percent: 100,
                    originalSize: 1850 * 1024,
                    currentSize: 395 * 1024,
                    targetMax: 485 * 1024,
                    totalPages: 3,
                    currentPage: 3,
                    detail: 'يعرض الحجم اللحظي ونسبة الإنجاز بدقة A4 فائقة الوضوح',
                  });
                }
              }}
              className="absolute top-24 -right-1 z-30 bg-blue-900/90 hover:bg-blue-800 text-teal-300 border border-teal-500/40 rounded-l-xl px-1 py-2 shadow-lg flex flex-col items-center gap-1 text-[9px] font-bold transition-transform hover:translate-x-0"
              title="عرض مؤشر التقدم الجانبي"
            >
              <Activity size={12} className="text-teal-400 animate-pulse" />
              <span className="[writing-mode:vertical-rl] tracking-tighter">مؤشر التقدم</span>
            </button>
          )}

          {/* محتوى الشاشات */}
          <div className={`flex-1 px-2.5 py-2 text-right ${currentScreen === 'home' ? 'overflow-hidden flex flex-col' : 'overflow-y-auto'}`}>
            
            {/* الشاشة الرئيسية المباشرة فور فتح التطبيق — بالكامل دون تمرير رأسي */}
            {currentScreen === 'home' && (
              <div className="flex-1 flex flex-col animate-fade-in">
                {/* سطر المميزات الأربع بألوان واضحة ومختلفة متناسقة مع هوية التطبيق */}
                <div className="bg-white border border-slate-200 rounded-xl px-1.5 py-1.5 flex items-center justify-between text-[9px] font-bold shadow-2xs mb-1.5">
                  <span className="flex items-center gap-0.5 text-[#1D4ED8] whitespace-nowrap">
                    <WifiOff size={10} className="shrink-0 text-[#1D4ED8]" />
                    <span>بدون إنترنت</span>
                  </span>
                  <span className="w-px h-3 bg-slate-300 shrink-0" />
                  <span className="flex items-center gap-0.5 text-[#C2410C] whitespace-nowrap">
                    <Zap size={10} className="shrink-0 text-[#C2410C]" />
                    <span>بضغطة واحدة</span>
                  </span>
                  <span className="w-px h-3 bg-slate-300 shrink-0" />
                  <span className="flex items-center gap-0.5 text-[#BE123C] whitespace-nowrap">
                    <Download size={10} className="shrink-0 text-[#BE123C]" />
                    <span>خفيف الحجم</span>
                  </span>
                  <span className="w-px h-3 bg-slate-300 shrink-0" />
                  <span className="flex items-center gap-0.5 text-[#0F766E] whitespace-nowrap">
                    <ShieldCheck size={10} className="shrink-0 text-[#0F766E]" />
                    <span>الحفاظ على الجودة</span>
                  </span>
                </div>

                {/* تنبيه مكان حفظ الملفات الموحد (بطاقة مستقلة بخلفية زرقاء فاتحة واضحة) */}
                <div
                  dir="rtl"
                  className="bg-[#EBF3FD] border border-[#BFDBFE] rounded-xl px-2.5 py-2 flex items-start gap-2 text-[8.8px] leading-[1.45] text-[#1E3A5F] mb-1.5"
                >
                  <span className="w-[26px] h-[26px] rounded-lg bg-[#DBEAFE] flex items-center justify-center shrink-0 mt-0.5">
                    <FolderDown size={14} className="text-[#1E40AF]" />
                  </span>
                  <span className="text-right">
                    تُحفظ الصور في Daghta/Images وملفات PDF في Daghta/PDF خارج مساحة التطبيق (داخل مجلد التنزيلات في أندرويد 10+) ولا تُحذف تلقائياً عند إزالة التطبيق؛ يُنصح بالاحتفاظ بمجلد Daghta وملفاته قبل إلغاء التثبيت.
                  </span>
                </div>

                {/* مدخل مخفي لتصوير المستندات مباشرة من الكاميرا (الخدمة 5 — يدعم إضافة عدة صور) */}
                <input
                  type="file"
                  ref={docCameraInputRef}
                  accept="image/*"
                  capture="environment"
                  multiple
                  className="hidden"
                  onChange={(e) => {
                    const files = e.target.files;
                    handleAddCapturedDocFiles(files);
                    e.currentTarget.value = '';
                  }}
                />

                {/* ==================== الخدمات الست رأسياً مباشرة أسفل تنبيه الحفظ ==================== */}
                <div className="flex flex-col gap-1 mb-1.5">
                  <div className="text-[11px] font-bold text-[#0F2557] px-0.5 leading-tight mb-0.5">
                    اضغط على الخدمة التي تريدها
                  </div>

                  {/* 1. الأزرق الهادئ: تصغير حجم الصور */}
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setCurrentScreen('compress_image')}
                    onKeyDown={(e) => e.key === 'Enter' && setCurrentScreen('compress_image')}
                    className="w-full min-h-[54px] bg-[#2B5B84] hover:bg-[#234B6E] border border-[#3D73A1] text-white rounded-2xl px-2.5 py-1.5 flex items-center gap-2 transition-all text-right shadow-xs active:scale-[0.985] cursor-pointer"
                  >
                    <div className="w-[26px] h-[26px] rounded-full bg-white text-[#2B5B84] font-black text-[11.5px] tabular-nums flex items-center justify-center shrink-0 shadow-2xs">
                      1
                    </div>
                    <div className="w-[34px] h-[34px] rounded-xl bg-white/15 flex items-center justify-center text-white shrink-0">
                      <FileImage size={17} />
                    </div>
                    <div className="flex-1 min-w-0">
                      <span className="font-bold text-[11.8px] text-white block truncate leading-tight">تصغير حجم الصور</span>
                      <p className="text-[9.1px] text-[#DCE8F5] leading-tight mt-0.5 line-clamp-2">
                        ضغط صورة أو أكثر بألوان كاملة وحفظها بالمعرض
                      </p>
                    </div>
                    <button
                      type="button"
                      dir="ltr"
                      onClick={(e) => openTargetEditor('image', e)}
                      className="w-[70px] h-[27px] bg-white/20 hover:bg-white/30 border border-white/25 text-white font-bold text-[9.5px] rounded-lg flex items-center justify-center gap-1 shrink-0 transition-colors"
                      title="تعديل الحجم المستهدف للصور"
                    >
                      <span>{targetImageKB} KB</span>
                      <Pencil size={9} />
                    </button>
                    <ArrowRight size={13} className="rotate-180 text-white/80 shrink-0" />
                  </div>

                  {/* 2. البرتقالي المحروق الهادئ: تصغير حجم ملفات PDF */}
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setCurrentScreen('compress_pdf')}
                    onKeyDown={(e) => e.key === 'Enter' && setCurrentScreen('compress_pdf')}
                    className="w-full min-h-[54px] bg-[#B85A2A] hover:bg-[#9E4B21] border border-[#CF7142] text-white rounded-2xl px-2.5 py-1.5 flex items-center gap-2 transition-all text-right shadow-xs active:scale-[0.985] cursor-pointer"
                  >
                    <div className="w-[26px] h-[26px] rounded-full bg-white text-[#A84F22] font-black text-[11.5px] tabular-nums flex items-center justify-center shrink-0 shadow-2xs">
                      2
                    </div>
                    <div className="w-[34px] h-[34px] rounded-xl bg-white/15 flex items-center justify-center text-white shrink-0">
                      <FileText size={17} />
                    </div>
                    <div className="flex-1 min-w-0">
                      <span className="font-bold text-[11.8px] text-white block truncate leading-tight">تصغير حجم ملفات PDF</span>
                      <p className="text-[9.1px] text-[#FDE8DC] leading-tight mt-0.5 line-clamp-2">
                        تقليص العرائض والمذكرات مع الحفاظ على الأختام
                      </p>
                    </div>
                    <button
                      type="button"
                      dir="ltr"
                      onClick={(e) => openTargetEditor('pdf', e)}
                      className="w-[70px] h-[27px] bg-white/20 hover:bg-white/30 border border-white/25 text-white font-bold text-[9.5px] rounded-lg flex items-center justify-center gap-1 shrink-0 transition-colors"
                      title="تعديل الحجم المستهدف لملفات PDF"
                    >
                      <span>{targetPdfKB} KB</span>
                      <Pencil size={9} />
                    </button>
                    <ArrowRight size={13} className="rotate-180 text-white/80 shrink-0" />
                  </div>

                  {/* 3. العنابي الهادئ: دمج الصور في ملف PDF واحد */}
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setCurrentScreen('merge_images')}
                    onKeyDown={(e) => e.key === 'Enter' && setCurrentScreen('merge_images')}
                    className="w-full min-h-[54px] bg-[#8C2D41] hover:bg-[#752536] border border-[#A84156] text-white rounded-2xl px-2.5 py-1.5 flex items-center gap-2 transition-all text-right shadow-xs active:scale-[0.985] cursor-pointer"
                  >
                    <div className="w-[26px] h-[26px] rounded-full bg-white text-[#7A2436] font-black text-[11.5px] tabular-nums flex items-center justify-center shrink-0 shadow-2xs">
                      3
                    </div>
                    <div className="w-[34px] h-[34px] rounded-xl bg-white/15 flex items-center justify-center text-white shrink-0">
                      <Files size={17} />
                    </div>
                    <div className="flex-1 min-w-0">
                      <span className="font-bold text-[11.3px] text-white block truncate leading-tight">دمج الصور في ملف PDF واحد</span>
                      <p className="text-[9.1px] text-[#F8DCE2] leading-tight mt-0.5 line-clamp-2">
                        دمج أوراق المحاضر والحوافظ بدقة A4 حادة
                      </p>
                    </div>
                    <button
                      type="button"
                      dir="ltr"
                      onClick={(e) => openTargetEditor('pdf', e)}
                      className="w-[70px] h-[27px] bg-white/20 hover:bg-white/30 border border-white/25 text-white font-bold text-[9.5px] rounded-lg flex items-center justify-center gap-1 shrink-0 transition-colors"
                      title="تعديل الحجم المستهدف لملفات PDF"
                    >
                      <span>{targetPdfKB} KB</span>
                      <Pencil size={9} />
                    </button>
                    <ArrowRight size={13} className="rotate-180 text-white/80 shrink-0" />
                  </div>

                  {/* 4. البترولي الهادئ: قراءة الباركود و QR Code في سطر واحد مع مربعي الكاميرا والاستوديو */}
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setCurrentScreen('qr_scanner')}
                    onKeyDown={(e) => e.key === 'Enter' && setCurrentScreen('qr_scanner')}
                    className="w-full min-h-[68px] bg-[#1D5F75] hover:bg-[#174E61] border border-[#2F7A94] text-white rounded-2xl px-2 py-1 flex items-center gap-1.5 transition-all text-right shadow-xs active:scale-[0.985] cursor-pointer"
                  >
                    <div className="w-[26px] h-[26px] rounded-full bg-white text-[#1D5F75] font-black text-[11.5px] tabular-nums flex items-center justify-center shrink-0 shadow-2xs">
                      4
                    </div>
                    <div className="w-[34px] h-[34px] rounded-xl bg-white/15 flex items-center justify-center text-white shrink-0">
                      <QrCode size={17} />
                    </div>
                    <div className="flex-1 min-w-0">
                      <span className="font-bold text-[10.4px] text-white block whitespace-nowrap leading-tight">
                        قراءة الباركود و QR Code
                      </span>
                      <p className="text-[8.9px] text-[#D6EFF6] leading-[1.28] mt-0.5 line-clamp-2">
                        مسح رموز QR والباركود الخطي بالكاميرا مع النسخ وفتح الروابط
                      </p>
                    </div>
                    <div className="flex flex-col gap-1 shrink-0">
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setCurrentScreen('qr_scanner');
                        }}
                        className="w-[70px] h-[27px] bg-white/20 hover:bg-white/30 border border-white/25 text-white font-bold text-[9.5px] rounded-lg flex items-center justify-center gap-1 transition-colors"
                        title="تشغيل الكاميرا لقراءة الباركود"
                      >
                        <Camera size={10} />
                        <span>كاميرا</span>
                      </button>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          setCurrentScreen('qr_scanner');
                          setTimeout(() => qrImageInputRef.current?.click(), 120);
                        }}
                        className="w-[70px] h-[27px] bg-white/20 hover:bg-white/30 border border-white/25 text-white font-bold text-[9.5px] rounded-lg flex items-center justify-center gap-1 transition-colors"
                        title="اختيار صورة من الاستوديو لقراءة الباركود"
                      >
                        <FileImage size={10} />
                        <span>استوديو</span>
                      </button>
                    </div>
                    <ArrowRight size={13} className="rotate-180 text-white/80 shrink-0" />
                  </div>

                  {/* 5. الذهبي الملكي الداكن الهادئ (#8A6512): تصوير المستندات وضغطها */}
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => {
                      clearCapturedDocSession();
                      docCameraInputRef.current?.click();
                    }}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        clearCapturedDocSession();
                        docCameraInputRef.current?.click();
                      }
                    }}
                    className="w-full min-h-[54px] bg-[#8A6512] hover:bg-[#75550E] border border-[#B08728] text-white rounded-2xl px-2.5 py-1.5 flex items-center gap-2 transition-all text-right shadow-xs active:scale-[0.985] cursor-pointer"
                  >
                    <div className="w-[26px] h-[26px] rounded-full bg-white text-[#70520C] font-black text-[11.5px] tabular-nums flex items-center justify-center shrink-0 shadow-2xs">
                      5
                    </div>
                    <div className="w-[34px] h-[34px] rounded-xl bg-white/15 flex items-center justify-center text-white shrink-0">
                      <Camera size={17} />
                    </div>
                    <div className="flex-1 min-w-0">
                      <span className="font-bold text-[11.8px] text-white block truncate leading-tight">
                        تصوير المستندات وضغطها
                      </span>
                      <p className="text-[9.1px] text-[#FDF3D1] leading-[1.28] mt-0.5 line-clamp-2">
                        صوّر مستنداتك واضغطها تلقائيًا إلى أقل من 500 KB بضغطة واحدة.
                      </p>
                    </div>
                    <ArrowRight size={13} className="rotate-180 text-white/80 shrink-0" />
                  </div>

                  {/* 6. البنفسجي المطفّي الهادئ: عنوان متوازن في سطرين */}
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => setIsPortalsModalOpen(true)}
                    onKeyDown={(e) => e.key === 'Enter' && setIsPortalsModalOpen(true)}
                    className="w-full min-h-[56px] bg-[#5E467A] hover:bg-[#4E3966] border border-[#765B96] text-white rounded-2xl px-2.5 py-1.5 flex items-center gap-2 transition-all text-right shadow-xs active:scale-[0.985] cursor-pointer"
                  >
                    <div className="w-[26px] h-[26px] rounded-full bg-white text-[#5E467A] font-black text-[11.5px] tabular-nums flex items-center justify-center shrink-0 shadow-2xs">
                      6
                    </div>
                    <div className="w-[34px] h-[34px] rounded-xl bg-white/15 flex items-center justify-center text-white shrink-0">
                      <Globe size={17} />
                    </div>
                    <div className="flex-1 min-w-0">
                      <span className="font-bold text-[11.2px] text-white block leading-[1.28]">
                        منظومة النيابة ومحكمة الأسرة
                        <br />
                        وإيداع القضايا عن بعد ومصر الرقمية
                      </span>
                      <p className="text-[9.1px] text-[#EAE3F5] leading-tight mt-0.5 truncate">
                        النيابة العامة ومحكمة الأسرة ومصر الرقمية (10 مواقع)
                      </p>
                    </div>
                    <ArrowRight size={13} className="rotate-180 text-white/80 shrink-0" />
                  </div>
                </div>

                {/* نص الحالة الموجز */}
                <div className="bg-white border border-slate-200 rounded-xl px-2.5 py-1.5 text-[10px] text-slate-700 truncate mb-1">
                  {homeStatusText}
                </div>

                {/* التذييل الرسمي الهادئ: Al-Hawai Tech + البريد وعبارة التواصل */}
                <div className="mt-auto text-center pt-1 pb-0.5 text-[9px] font-normal text-slate-400/90 border-t border-slate-200/60 leading-tight">
                  <div dir="ltr">Al-Hawai Tech</div>
                  <a
                    href={`mailto:alhawitech@gmail.com?subject=${encodeURIComponent('مراسلة مطور تطبيق ضغطة')}`}
                    className="block text-slate-500 hover:text-[#0F2557] transition-colors cursor-pointer"
                  >
                    <div dir="ltr">alhawitech@gmail.com</div>
                    <div className="text-[8.5px] text-slate-500/90">
                      للتواصل مع المطور وإرسال المشكلات والمقترحات
                    </div>
                  </a>
                </div>
              </div>
            )}

            {/* د) خدمة قراءة الباركود وQR Code (يدعم QR والباركود الخطي أوفلاين) */}
            {currentScreen === 'qr_scanner' && (
              <div className="space-y-3 animate-fade-in">
                <input
                  type="file"
                  ref={qrImageInputRef}
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => {
                    const file = e.target.files?.[0];
                    if (file) handleDecodeQrImageFile(file);
                    e.target.value = '';
                  }}
                />

                <div className="bg-gradient-to-r from-[#1D5F75] to-[#174E61] text-white rounded-2xl p-3 shadow-xs border border-[#2F7A94]/50 flex items-center justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-1.5">
                      <QrCode size={16} className="text-[#FDE047]" />
                      <h3 className="font-bold text-xs">قراءة الباركود وQR Code</h3>
                    </div>
                    <p className="text-[10px] text-[#D6EFF6] mt-0.5">
                      دعم QR Code والباركود الخطي (أوفلاين)
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={toggleQrFlash}
                    className={`px-2.5 py-1.5 rounded-xl text-[10.5px] font-bold flex items-center gap-1 border transition-colors ${
                      qrFlashOn
                        ? 'bg-[#FDE047] text-[#0F2557] border-[#FDE047]'
                        : 'bg-slate-900/50 text-white border-white/25 hover:bg-slate-900/70'
                    }`}
                  >
                    {qrFlashOn ? <Zap size={12} /> : <ZapOff size={12} />}
                    <span>{qrFlashOn ? 'فلاش: تشغيل' : 'فلاش: إيقاف'}</span>
                  </button>
                </div>

                {!qrResult ? (
                  <div className="relative rounded-2xl overflow-hidden bg-slate-950 border border-slate-800 aspect-[4/5] flex items-center justify-center">
                    <video
                      ref={qrVideoRef}
                      autoPlay
                      playsInline
                      muted
                      className="w-full h-full object-cover"
                    />

                    {/* إطار توجيه واضح لرموز QR والباركود الخطي */}
                    <div className="absolute inset-0 pointer-events-none flex flex-col items-center justify-center p-4">
                      <div className="w-52 h-40 rounded-2xl border-2 border-[#D4AF37] bg-[#1D5F75]/15 shadow-[0_0_0_9999px_rgba(9,24,59,0.52)] relative flex items-center justify-center">
                        <div className="w-44 h-[2px] bg-[#FDE047]/70 rounded-full" />
                      </div>
                      <span className="mt-4 bg-[#0F2557]/95 text-white border border-[#D4AF37]/70 text-[10px] font-bold px-3 py-1.5 rounded-xl">
                        وجّه الكاميرا نحو رمز QR أو الباركود الخطي
                      </span>
                    </div>

                    {(qrPermissionState === 'denied' || qrPermissionState === 'unsupported') && (
                      <div className="absolute inset-0 bg-[#09183B]/95 flex flex-col items-center justify-center p-4 text-center text-white space-y-3">
                        <QrCode size={32} className="text-[#FDE047]" />
                        <p className="text-xs font-bold leading-relaxed">
                          {qrPermissionState === 'denied'
                            ? 'تم رفض إذن الكاميرا. يرجى السماح بالوصول للكاميرا لتشغيل قارئ الباركود.'
                            : 'كاميرا الويب غير متاحة في هذه الجلسة.'}
                        </p>
                        <button
                          type="button"
                          onClick={startQrCamera}
                          className="px-4 py-2 bg-[#2E7457] hover:bg-[#255F47] text-white rounded-xl text-xs font-bold"
                        >
                          منح إذن الكاميرا
                        </button>
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="bg-white rounded-2xl p-4 border border-[#D4AF37]/80 shadow-md space-y-2.5 text-center">
                    <div className="w-10 h-10 rounded-full bg-emerald-50 border border-emerald-200 text-[#2E7457] flex items-center justify-center mx-auto">
                      <CheckCircle2 size={22} />
                    </div>
                    <div>
                      <h4 className="font-bold text-xs text-[#0F2557]">تمت قراءة الرمز بنجاح</h4>
                      <p className="text-[10.5px] font-bold text-[#1D5F75] mt-0.5">{qrResult.kind}</p>
                    </div>
                    <div className="bg-slate-50 border border-slate-200 rounded-xl p-2.5 text-right max-h-32 overflow-y-auto select-text text-xs text-slate-900 break-all">
                      {qrResult.text}
                    </div>
                    {qrResult.url && (
                      <button
                        type="button"
                        onClick={() => window.open(qrResult.url!, '_blank', 'noopener,noreferrer')}
                        className="w-full py-2 bg-[#1D5F75] hover:bg-[#174E61] text-white rounded-xl text-xs font-bold flex items-center justify-center gap-1.5"
                      >
                        <ExternalLink size={13} />
                        <span>فتح الرابط ↗</span>
                      </button>
                    )}
                    <div className="grid grid-cols-2 gap-2">
                      <button
                        type="button"
                        onClick={async () => {
                          try {
                            await navigator.clipboard.writeText(qrResult.text);
                            setQrCopied(true);
                            showFlutterToast('تم نسخ النتيجة بنجاح');
                            setTimeout(() => setQrCopied(false), 1500);
                          } catch (_) {
                            showFlutterToast('تعذر النسخ التلقائي من المتصفح');
                          }
                        }}
                        className="py-2 bg-[#0F2557] hover:bg-[#16347A] text-white rounded-xl text-xs font-bold flex items-center justify-center gap-1.5"
                      >
                        <Copy size={13} />
                        <span>{qrCopied ? '✓ تم النسخ' : 'نسخ'}</span>
                      </button>
                      <button
                        type="button"
                        onClick={startQrCamera}
                        className="py-2 bg-[#2E7457] hover:bg-[#255F47] text-white rounded-xl text-xs font-bold flex items-center justify-center gap-1.5"
                      >
                        <RefreshCw size={13} />
                        <span>مسح جديد</span>
                      </button>
                    </div>
                  </div>
                )}

                {!qrResult && (
                  <div className="grid grid-cols-3 gap-1.5">
                    <button
                      type="button"
                      onClick={() => qrImageInputRef.current?.click()}
                      className="py-2 px-2 bg-white border border-slate-200 hover:bg-slate-50 text-slate-700 rounded-xl text-[10px] font-bold"
                    >
                      قراءة من صورة
                    </button>
                    <button
                      type="button"
                      onClick={() => applyDecodedResult('https://ppo.gov.eg/case/2025/1480', BarcodeFormat.QR_CODE)}
                      className="py-2 px-2 bg-[#1D5F75]/10 border border-[#1D5F75]/25 hover:bg-[#1D5F75]/15 text-[#1D5F75] rounded-xl text-[10px] font-bold"
                    >
                      تجربة QR
                    </button>
                    <button
                      type="button"
                      onClick={() => applyDecodedResult('6221032450128', BarcodeFormat.EAN_13)}
                      className="py-2 px-2 bg-[#2B5B84]/10 border border-[#2B5B84]/25 hover:bg-[#2B5B84]/15 text-[#2B5B84] rounded-xl text-[10px] font-bold"
                    >
                      تجربة باركود
                    </button>
                  </div>
                )}
              </div>
            )}

            {/* أ) شاشة ضغط الصور (صورة أو أكثر < 500 KB) */}
            {currentScreen === 'compress_image' && (
              <div className="space-y-3 animate-fade-in">
                <input
                  type="file"
                  ref={imageInputRef}
                  accept="image/*"
                  multiple
                  className="hidden"
                  onChange={(e) => {
                    const files = e.target.files ? Array.from(e.target.files) : [];
                    if (files.length > 0) {
                      setSelectedImagesForCompress(files);
                      setSelectedImage(files[0]);
                      setImagePreview(URL.createObjectURL(files[0]));
                      setImageResult(null);
                    }
                  }}
                />

                {!selectedImage && selectedImagesForCompress.length === 0 ? (
                  <div className="border-2 border-dashed border-blue-200 bg-blue-50/40 rounded-2xl p-5 text-center">
                    <div className="w-12 h-12 mx-auto rounded-full bg-blue-100 flex items-center justify-center text-blue-700 mb-2.5">
                      <Upload size={22} />
                    </div>
                    <h4 className="font-bold text-xs text-slate-800 mb-1">
                      اختر صورة أو عدة صور للمستندات
                    </h4>
                    <p className="text-[10px] text-slate-500 mb-3">
                      سيتم ضغطها بدقة فائقة لتصبح <strong>أقل من {targetImageKB} KB</strong> وحفظها فوراً في معرض الصور (Gallery)
                    </p>

                    <div className="flex flex-col gap-2">
                      <button
                        onClick={() => imageInputRef.current?.click()}
                        className="w-full py-2.5 bg-[#1e3a8a] hover:bg-blue-800 text-white rounded-xl text-xs font-bold transition-all shadow-xs flex items-center justify-center gap-1.5"
                      >
                        <Upload size={14} />
                        <span>اختيار صورة أو عدة صور دفعة واحدة</span>
                      </button>
                      <button
                        onClick={async () => {
                          const sample = await generateSampleImage('توكيل رسمي عام في القضايا', 1800);
                          setSelectedImagesForCompress([sample]);
                          setSelectedImage(sample);
                          setImagePreview(URL.createObjectURL(sample));
                          setImageResult(null);
                        }}
                        className="w-full py-2 bg-white border border-blue-200 text-blue-800 rounded-xl text-xs font-semibold hover:bg-blue-50"
                      >
                        ⚡ تجربة نموذج توكيل ملون (ألوان وأختام كاملة)
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="space-y-3">
                    {/* عرض الصور المحددة (صورة واحدة أو أكثر في الأمر الواحد) */}
                    {selectedImagesForCompress.length > 1 ? (
                      <div className="bg-white border border-slate-200 rounded-2xl p-3 shadow-xs space-y-2">
                        <div className="flex items-center justify-between">
                          <span className="text-xs font-bold text-slate-800">
                            الصور المحددة للضغط ({selectedImagesForCompress.length} صور):
                          </span>
                          <span
                            onClick={(e) => openTargetEditor('image', e)}
                            className="text-[10px] bg-blue-100 hover:bg-blue-200 text-blue-800 font-bold px-2 py-0.5 rounded-full cursor-pointer flex items-center gap-1 border border-blue-300/60"
                            title="اضغط لتعديل الحجم المستهدف"
                          >
                            <span>أقل من {targetImageKB} KB</span>
                            <Pencil size={8} className="opacity-70" />
                          </span>
                        </div>
                        <div className="grid grid-cols-3 gap-2 max-h-36 overflow-y-auto p-1 bg-slate-50 rounded-xl border border-slate-100">
                          {selectedImagesForCompress.map((img, idx) => (
                            <div key={idx} className="relative aspect-square rounded-lg overflow-hidden bg-white border border-slate-200">
                              <img
                                src={URL.createObjectURL(img)}
                                alt={`img-${idx}`}
                                className="w-full h-full object-cover"
                              />
                              <span className="absolute bottom-1 right-1 bg-black/70 text-white text-[9px] px-1 rounded">
                                {(img.size / 1024).toFixed(0)} KB
                              </span>
                            </div>
                          ))}
                        </div>
                        <div className="text-[11px] text-slate-500 pt-1 border-t border-slate-100 flex items-center justify-between">
                          <span>إجمالي الحجم الأصلي:</span>
                          <span className="font-bold text-slate-700">
                            {formatFileSize(selectedImagesForCompress.reduce((acc, f) => acc + f.size, 0))}
                          </span>
                        </div>
                      </div>
                    ) : (
                      <div className="bg-white border border-slate-200 rounded-2xl overflow-hidden shadow-xs">
                        {imagePreview && (
                          <div className="relative h-36 bg-slate-100 overflow-hidden">
                            <img
                              src={imageResult ? imageResult.url : imagePreview}
                              alt="preview"
                              className="w-full h-full object-contain"
                            />
                            {imageResult && (
                              <span className="absolute top-2 left-2 bg-teal-600 text-white text-[10px] font-bold px-2 py-0.5 rounded-full shadow">
                                جاهزة ومضغوطة للمنظومة!
                              </span>
                            )}
                          </div>
                        )}

                        <div className="p-3">
                          <div className="text-xs font-bold text-slate-800 truncate mb-1">
                            {selectedImage ? selectedImage.name : 'مستند الصورة'}
                          </div>
                          <div className="grid grid-cols-2 gap-2 text-[11px] pt-1 border-t border-slate-100">
                            <div>
                              <span className="text-slate-400 block text-[10px]">الحجم الأصلي:</span>
                              <span className="font-bold text-slate-700">
                                {selectedImage ? formatFileSize(selectedImage.size) : '0 B'}
                              </span>
                            </div>
                            <div>
                              <span className="text-slate-400 block text-[10px]">الحجم المطلوب:</span>
                              <span
                                onClick={(e) => openTargetEditor('image', e)}
                                className="font-bold text-teal-700 cursor-pointer hover:underline flex items-center gap-1"
                                title="اضغط لتعديل الحجم المطلوب"
                              >
                                <span>{imageResult ? formatFileSize(imageResult.compressedSize) : `أقل من ${targetImageKB} KB`}</span>
                                <Pencil size={9} className="opacity-60" />
                              </span>
                            </div>
                          </div>
                        </div>
                      </div>
                    )}

                    <div className="flex gap-2">
                      <button
                        onClick={() => imageInputRef.current?.click()}
                        className="flex-1 py-2 bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold rounded-xl flex items-center justify-center gap-1"
                      >
                        <RefreshCw size={12} />
                        <span>اختيار صور أخرى</span>
                      </button>
                      <button
                        onClick={() => {
                          setSelectedImage(null);
                          setSelectedImagesForCompress([]);
                          setImagePreview(null);
                          setImageResult(null);
                        }}
                        className="p-2 text-rose-500 hover:bg-rose-50 rounded-xl"
                      >
                        <Trash2 size={16} />
                      </button>
                    </div>

                    <button
                      disabled={isProcessingImage}
                      onClick={handleCompressImageAction}
                      className="w-full py-2.5 bg-[#1e3a8a] hover:bg-blue-800 text-white rounded-xl text-xs font-bold shadow-md shadow-blue-900/25 flex items-center justify-center gap-2 active:scale-[0.98] transition-all disabled:opacity-50"
                    >
                      {isProcessingImage ? (
                        <>
                          <RefreshCw size={14} className="animate-spin" />
                          <span>
                            {selectedImagesForCompress.length > 1
                              ? `جاري ضغط وحفظ ${selectedImagesForCompress.length} صور في المعرض...`
                              : 'جاري الضغط والحفظ في المعرض...'}
                          </span>
                        </>
                      ) : (
                        <>
                          <Download size={14} />
                          <span>
                            {selectedImagesForCompress.length > 1
                              ? `ضغط وحفظ (${selectedImagesForCompress.length} صور) في المعرض (< ${targetImageKB} KB)`
                              : `ضغط وحفظ في المعرض (< ${targetImageKB} KB)`}
                          </span>
                        </>
                      )}
                    </button>
                  </div>
                )}
              </div>
            )}

            {/* ب) شاشة ضغط ملف الـ PDF لأقل من targetPdfKB KB */}
            {currentScreen === 'compress_pdf' && (
              <div className="space-y-3 animate-fade-in">
                <input
                  type="file"
                  ref={pdfInputRef}
                  accept="application/pdf"
                  className="hidden"
                  onChange={(e) => {
                    const f = e.target.files?.[0];
                    if (f) {
                      setSelectedPdf(f);
                      setPdfResult(null);
                    }
                  }}
                />

                {!selectedPdf ? (
                  <div className="border-2 border-dashed border-orange-200 bg-orange-50/40 rounded-2xl p-5 text-center">
                    <div className="w-12 h-12 mx-auto rounded-full bg-orange-100 flex items-center justify-center text-orange-600 mb-2.5">
                      <FileText size={22} />
                    </div>
                    <h4 className="font-bold text-xs text-slate-800 mb-1">
                      اختر ملف PDF لتصغير حجمه
                    </h4>
                    <p className="text-[10px] text-slate-500 mb-3">
                      تقليص صفحات المذكرات والشكاوى لتصبح <strong>أقل من {targetPdfKB} KB</strong>
                    </p>

                    <div className="flex flex-col gap-2">
                      <button
                        onClick={() => pdfInputRef.current?.click()}
                        className="w-full py-2.5 bg-orange-600 hover:bg-orange-700 text-white rounded-xl text-xs font-bold transition-all shadow-xs"
                      >
                        اختيار ملف PDF
                      </button>
                      <button
                        onClick={async () => {
                          const sampleImg = await generateSampleImage('عريضة دعوى وصحيفة استئناف', 1200);
                          const sampleMerged = await mergeImagesToPdfClient([sampleImg], Math.round(targetPdfKB * 1024 * 0.96));
                          const samplePdf = new File([sampleMerged.blob], 'areeda_sample_large.pdf', {
                            type: 'application/pdf',
                          });
                          setSelectedPdf(samplePdf);
                          setPdfResult(null);
                        }}
                        className="w-full py-2 bg-white border border-orange-200 text-orange-700 rounded-xl text-xs font-semibold hover:bg-orange-50"
                      >
                        ⚡ تجربة ملف PDF عريضة دعوى
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="space-y-3">
                    <div className="bg-white border border-slate-200 rounded-2xl p-3 shadow-xs">
                      <div className="flex items-center gap-2.5 mb-2">
                        <div className="w-9 h-9 rounded-xl bg-orange-100 flex items-center justify-center text-orange-600 shrink-0">
                          <FileText size={18} />
                        </div>
                        <div className="flex-1 min-w-0">
                          <div className="text-xs font-bold text-slate-800 truncate">
                            {selectedPdf.name}
                          </div>
                          <div className="text-[11px] text-slate-500">
                            الحجم الحالي: {formatFileSize(selectedPdf.size)}
                          </div>
                        </div>
                      </div>

                      {pdfResult && (
                        <div className="bg-teal-50 border border-teal-200 rounded-xl p-2 flex items-center justify-between text-xs font-bold text-teal-800">
                          <span>الحجم بعد الضغط:</span>
                          <span>{formatFileSize(pdfResult.compressedSize)} (أقل من {targetPdfKB} KB)</span>
                        </div>
                      )}
                    </div>

                    <div className="flex gap-2">
                      <button
                        onClick={() => pdfInputRef.current?.click()}
                        className="flex-1 py-2 bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold rounded-xl flex items-center justify-center gap-1"
                      >
                        <RefreshCw size={12} />
                        <span>اختيار ملف آخر</span>
                      </button>
                      <button
                        onClick={() => {
                          setSelectedPdf(null);
                          setPdfResult(null);
                        }}
                        className="p-2 text-rose-500 hover:bg-rose-50 rounded-xl"
                      >
                        <Trash2 size={16} />
                      </button>
                    </div>

                    <button
                      disabled={isProcessingPdf}
                      onClick={handleCompressPdfAction}
                      className="w-full py-2.5 bg-orange-600 hover:bg-orange-700 text-white rounded-xl text-xs font-bold shadow-md shadow-orange-500/25 flex items-center justify-center gap-2 active:scale-[0.98] transition-all disabled:opacity-50"
                    >
                      {isProcessingPdf ? (
                        <>
                          <RefreshCw size={14} className="animate-spin" />
                          <span>جاري تقليص الـ PDF وحفظه...</span>
                        </>
                      ) : (
                        <>
                          <Download size={14} />
                          <span>ضغط وحفظ مباشر بالتنزيلات (&lt; {targetPdfKB} KB)</span>
                        </>
                      )}
                    </button>
                  </div>
                )}
              </div>
            )}

            {/* ج) شاشة دمج الصور في ملف PDF واحد (< targetPdfKB KB) */}
            {currentScreen === 'merge_images' && (
              <div className="space-y-3 animate-fade-in">
                <input
                  type="file"
                  ref={multiImagesInputRef}
                  accept="image/*"
                  multiple
                  className="hidden"
                  onChange={(e) => {
                    const files = Array.from(e.target.files || []);
                    if (files.length > 0) {
                      setSelectedImages((prev) => [...prev, ...files]);
                      setMergedPdfResult(null);
                    }
                  }}
                />

                {selectedImages.length === 0 ? (
                  <div className="border-2 border-dashed border-emerald-200 bg-emerald-50/40 rounded-2xl p-5 text-center">
                    <div className="w-12 h-12 mx-auto rounded-full bg-emerald-100 flex items-center justify-center text-emerald-600 mb-2.5">
                      <Files size={22} />
                    </div>
                    <h4 className="font-bold text-xs text-slate-800 mb-1">
                      دمج صور المحضر في ملف PDF واحد
                    </h4>
                    <p className="text-[10px] text-slate-500 mb-3">
                      اختر عدة صور لحافظة المستندات لدمجها في ملف موحد <strong>أقل من {targetPdfKB} KB</strong>
                    </p>

                    <div className="flex flex-col gap-2">
                      <button
                        onClick={() => multiImagesInputRef.current?.click()}
                        className="w-full py-2.5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold transition-all shadow-xs flex items-center justify-center gap-1.5"
                      >
                        <Upload size={14} />
                        <span>اختيار صور من جهازك</span>
                      </button>
                      <button
                        onClick={async () => {
                          const img1 = await generateSampleImage('ورقة محضر جنحة رقم 1', 1100);
                          const img2 = await generateSampleImage('ورقة توكيل رسمي عام رقم 2', 1200);
                          const img3 = await generateSampleImage('شهادة إدارية رسمية رقم 3', 1300);
                          setSelectedImages([img1, img2, img3]);
                          setMergedPdfResult(null);
                        }}
                        className="w-full py-2 bg-white border border-emerald-200 text-emerald-700 rounded-xl text-xs font-semibold hover:bg-emerald-50"
                      >
                        ⚡ إضافة 3 أوراق حافظة مستندات نموذجية
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="space-y-3">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold text-slate-700">
                        الصور المحددة ({selectedImages.length}):
                      </span>
                      <button
                        onClick={() => multiImagesInputRef.current?.click()}
                        className="text-[11px] text-emerald-600 font-bold hover:underline"
                      >
                        + إضافة المزيد
                      </button>
                    </div>

                    <div className="grid grid-cols-3 gap-2 max-h-40 overflow-y-auto p-1 bg-white border border-slate-200 rounded-2xl">
                      {selectedImages.map((img, idx) => (
                        <div
                          key={idx}
                          className="relative aspect-square rounded-xl overflow-hidden bg-slate-100 border border-slate-200 group"
                        >
                          <img
                            src={URL.createObjectURL(img)}
                            alt="thumb"
                            className="w-full h-full object-cover"
                          />
                          <span className="absolute bottom-1 right-1 bg-black/70 text-white text-[9px] px-1 rounded">
                            ورقة {idx + 1}
                          </span>
                          <button
                            onClick={() =>
                              setSelectedImages((prev) => prev.filter((_, i) => i !== idx))
                            }
                            className="absolute top-1 left-1 bg-rose-600 text-white p-0.5 rounded-full shadow"
                          >
                            <Trash2 size={10} />
                          </button>
                        </div>
                      ))}
                    </div>

                    {mergedPdfResult && (
                      <div className="bg-teal-50 border border-teal-200 rounded-xl p-2 flex items-center justify-between text-xs font-bold text-teal-800">
                        <span>تم دمج الـ PDF وحفظه:</span>
                        <span>{formatFileSize(mergedPdfResult.compressedSize)} (&lt; {targetPdfKB} KB)</span>
                      </div>
                    )}

                    <button
                      disabled={isProcessingMerge}
                      onClick={handleMergeImagesAction}
                      className="w-full py-2.5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold shadow-md shadow-emerald-500/25 flex items-center justify-center gap-2 active:scale-[0.98] transition-all disabled:opacity-50"
                    >
                      {isProcessingMerge ? (
                        <>
                          <RefreshCw size={14} className="animate-spin" />
                          <span>جاري الدمج والحفظ بالتنزيلات...</span>
                        </>
                      ) : (
                        <>
                          <Download size={14} />
                          <span>دمج وحفظ في Downloads (&lt; {targetPdfKB} KB)</span>
                        </>
                      )}
                    </button>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* ==================== نافذة تعديل الحجم المستهدف (مباشرة وتفاعلية) ==================== */}
          {targetEditModal.isOpen && (
            <div className="absolute inset-0 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4 z-50 animate-fade-in text-right">
              <div className="w-full max-w-[300px] bg-white rounded-3xl p-4 text-slate-900 space-y-3.5 shadow-2xl border border-slate-200 animate-slide-up">
                {/* الترويسة */}
                <div className="flex items-center justify-between border-b border-slate-100 pb-2">
                  <div className="flex items-center gap-2">
                    <div className={`w-8 h-8 rounded-xl flex items-center justify-center shrink-0 ${
                      targetEditModal.type === 'image' ? 'bg-blue-100 text-blue-700' : 'bg-orange-100 text-orange-600'
                    }`}>
                      {targetEditModal.type === 'image' ? <FileImage size={18} /> : <FileText size={18} />}
                    </div>
                    <div>
                      <h3 className="font-bold text-xs text-slate-900">
                        {targetEditModal.type === 'image' ? 'تعديل حجم الصور المستهدف' : 'تعديل حجم PDF المستهدف'}
                      </h3>
                      <p className="text-[10px] text-slate-400">
                        الافتراضي الموحد: 500 KB
                      </p>
                    </div>
                  </div>
                  <button
                    onClick={() => setTargetEditModal((prev) => ({ ...prev, isOpen: false }))}
                    className="p-1 hover:bg-slate-100 rounded-full text-slate-400 hover:text-slate-600 transition-colors"
                  >
                    <X size={16} />
                  </button>
                </div>

                {/* حقل إدخال الرقم الصحيح الموجب */}
                <div className="space-y-1.5">
                  <label className="text-[11px] font-bold text-slate-700 block">
                    أدخل الحجم المستهدف بالكيلوبايت (KB):
                  </label>
                  <div className="relative">
                    <input
                      type="number"
                      min="1"
                      step="1"
                      autoFocus
                      value={targetEditModal.inputValue}
                      onChange={(e) => setTargetEditModal((prev) => ({ ...prev, inputValue: e.target.value, error: undefined }))}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') handleSaveTargetKB();
                        if (e.key === 'Escape') setTargetEditModal((prev) => ({ ...prev, isOpen: false }));
                      }}
                      className="w-full text-center text-xl font-black font-mono py-2 px-10 bg-slate-50 border-2 border-slate-200 focus:border-blue-600 rounded-xl outline-hidden text-slate-900 transition-colors"
                      placeholder="500"
                    />
                    <span className="absolute left-3 top-1/2 -translate-y-1/2 font-bold text-xs text-slate-400 font-mono">
                      KB
                    </span>
                  </div>
                  {targetEditModal.error && (
                    <p className="text-[10px] font-bold text-red-600">{targetEditModal.error}</p>
                  )}
                </div>

                {/* خيارات سريعة شائعة */}
                <div className="space-y-1">
                  <span className="text-[10px] text-slate-400 block font-semibold">خيارات سريعة:</span>
                  <div className="flex items-center gap-1.5 flex-wrap">
                    {[300, 400, 480, 500].map((preset) => (
                      <button
                        key={preset}
                        type="button"
                        onClick={() => setTargetEditModal((prev) => ({ ...prev, inputValue: preset.toString(), error: undefined }))}
                        className={`px-2 py-1 rounded-lg text-[10px] font-bold font-mono transition-all ${
                          targetEditModal.inputValue === preset.toString()
                            ? targetEditModal.type === 'image' ? 'bg-blue-600 text-white shadow-xs' : 'bg-orange-600 text-white shadow-xs'
                            : 'bg-slate-100 hover:bg-slate-200 text-slate-700'
                        }`}
                      >
                        {preset} KB {preset === 500 && '★'}
                      </button>
                    ))}
                  </div>
                </div>

                {/* أزرار الحفظ والإلغاء والاستعادة */}
                <div className="space-y-1.5 pt-1 border-t border-slate-100">
                  <button
                    onClick={handleSaveTargetKB}
                    className={`w-full py-2.5 text-white rounded-xl text-xs font-bold shadow-xs transition-all active:scale-[0.98] ${
                      targetEditModal.type === 'image' ? 'bg-blue-600 hover:bg-blue-700' : 'bg-orange-600 hover:bg-orange-700'
                    }`}
                  >
                    حفظ وتطبيق الحجم الجديد
                  </button>

                  <div className="flex items-center gap-2">
                    <button
                      onClick={handleResetTargetDefault}
                      className="flex-1 py-1.5 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-xl text-[10.5px] font-semibold transition-all"
                    >
                      استعادة الافتراضي (500 KB)
                    </button>
                    <button
                      onClick={() => setTargetEditModal((prev) => ({ ...prev, isOpen: false }))}
                      className="py-1.5 px-3 bg-white border border-slate-200 hover:bg-slate-50 text-slate-600 rounded-xl text-[10.5px] font-semibold transition-all"
                    >
                      إلغاء
                    </button>
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* شريط الإشعار Snackbar */}
          {snackBarMessage && (
            <div className="mx-3 mb-2 bg-slate-900 text-white text-[11px] p-2.5 rounded-xl shadow-xl border border-slate-800 flex items-center justify-between animate-fade-in z-20">
              <span className="truncate">{snackBarMessage}</span>
              <button
                onClick={() => setSnackBarMessage(null)}
                className="text-blue-400 font-bold text-[10px] ml-2 shrink-0"
              >
                حسناً
              </button>
            </div>
          )}

          {/* ==================== نافذة مشاركة وحفظ الـ PDF المباشرة (Save/Share Sheet) ==================== */}
          {pdfShareModal && (
            <div className="absolute inset-0 bg-slate-950/70 backdrop-blur-xs flex items-end justify-center z-50 animate-fade-in">
              <div className="w-full bg-white rounded-t-3xl p-4 text-slate-900 space-y-3.5 shadow-2xl border-t border-slate-200 animate-slide-up">
                <div className="w-12 h-1 bg-slate-300 rounded-full mx-auto mb-1" />

                <div className="flex items-start justify-between">
                  <div>
                    <span className="inline-flex items-center gap-1 bg-teal-100 text-teal-800 text-[10px] font-bold px-2 py-0.5 rounded-full mb-1">
                      <Check size={11} />
                      <span>جاهز ومضغوط للمنظومة (&lt; 500 KB)</span>
                    </span>
                    <h3 className="font-bold text-xs sm:text-sm text-slate-900">
                      حفظ أو إرسال ملف الـ PDF إلى المنظومة
                    </h3>
                    <p className="text-[10px] text-slate-500 mt-0.5">
                      الحجم النهائي: {formatFileSize(pdfShareModal.size)}
                    </p>
                  </div>
                  <button
                    onClick={() => setPdfShareModal(null)}
                    className="p-1 hover:bg-slate-100 rounded-full text-slate-400 hover:text-slate-600"
                  >
                    ✕
                  </button>
                </div>

                <div className="grid grid-cols-2 gap-2 pt-1">
                  {/* 1. حفظ في ملفات الهاتف */}
                  <button
                    onClick={() => {
                      triggerDownload(pdfShareModal.blob, pdfShareModal.name);
                      showFlutterToast('✅ تم بدء حفظ ملف الـ PDF في جهازك!');
                    }}
                    className="p-2.5 bg-blue-50 hover:bg-blue-100/80 border border-blue-200 text-blue-900 rounded-xl flex flex-col items-center justify-center gap-1.5 transition-all text-center"
                  >
                    <Download size={18} className="text-blue-700" />
                    <span className="text-[11px] font-bold">حفظ في الملفات</span>
                  </button>

                  {/* 2. إرسال عبر واتساب */}
                  <a
                    href={`https://api.whatsapp.com/send?text=${encodeURIComponent(
                      `تم ضغط مستند الـ PDF بنجاح بحجم ${formatFileSize(
                        pdfShareModal.size
                      )} (< 500 KB) جاهزاً للرفع على المنظومة القضائية.`
                    )}`}
                    target="_blank"
                    rel="noreferrer"
                    className="p-2.5 bg-emerald-50 hover:bg-emerald-100/80 border border-emerald-200 text-emerald-900 rounded-xl flex flex-col items-center justify-center gap-1.5 transition-all text-center"
                  >
                    <Send size={18} className="text-emerald-700" />
                    <span className="text-[11px] font-bold">إرسال عبر واتساب</span>
                  </a>
                </div>

                {/* 3. مشاركة النظام المباشرة */}
                <button
                  onClick={async () => {
                    if (navigator.share) {
                      try {
                        const file = new File([pdfShareModal.blob], pdfShareModal.name, {
                          type: 'application/pdf',
                        });
                        await navigator.share({
                          title: 'مستند المنظومة المضغوط',
                          files: [file],
                        });
                        return;
                      } catch (_) {}
                    }
                    triggerDownload(pdfShareModal.blob, pdfShareModal.name);
                    showFlutterToast('✅ تم تنزيل الملف لمشاركته مع التطبيقات!');
                  }}
                  className="w-full py-2.5 bg-gradient-to-r from-[#1e3a8a] to-blue-700 hover:from-blue-900 hover:to-blue-800 text-white rounded-xl text-xs font-bold shadow-md shadow-blue-900/20 flex items-center justify-center gap-2"
                >
                  <Share2 size={14} />
                  <span>مشاركة فورية (System Share Sheet)</span>
                </button>

                <button
                  onClick={() => setPdfShareModal(null)}
                  className="w-full py-1.5 text-slate-500 hover:text-slate-800 text-[11px] font-medium"
                >
                  إغلاق
                </button>
              </div>
            </div>
          )}

          {/* ==================== نافذة مشاركة التطبيق مع الزملاء المحامين ==================== */}
          {/* ==================== نافذة البوابات القانونية المدمجة (عمود واحد • 10 بطاقات) ==================== */}
          {isPortalsModalOpen && (
            <div
              onClick={() => setIsPortalsModalOpen(false)}
              className="absolute inset-0 bg-[#09183B]/70 backdrop-blur-[2px] flex items-center justify-center p-2.5 z-50 animate-fade-in"
            >
              <div
                onClick={(e) => e.stopPropagation()}
                className="w-full max-w-[338px] max-h-[94%] bg-white rounded-2xl p-2.5 text-slate-900 shadow-2xl border border-slate-200 flex flex-col animate-scale-in"
              >
                <div className="flex items-center gap-1.5 pb-1.5 border-b border-slate-200 shrink-0">
                  <Building2 size={15} className="text-[#5E467A] shrink-0" />
                  <h4 className="font-bold text-[12px] text-[#0F2557]">
                    البوابات القانونية الرسمية (10 مواقع)
                  </h4>
                </div>

                {/* عمود واحد فقط — 10 بطاقات صغيرة متتالية */}
                <div className="flex-1 overflow-y-auto py-1.5 flex flex-col gap-1">
                  {legalPortals.map((portal, index) => (
                    <button
                      key={portal.id}
                      type="button"
                      onClick={() => {
                        openPortalUrl(portal.url, portal.title);
                        setIsPortalsModalOpen(false);
                      }}
                      className="w-full bg-[#F4F7FB] hover:bg-[#EBF0F7] border border-[#D6DFEC] rounded-[11px] px-2 py-1 flex items-center gap-2 text-right transition-colors shrink-0 active:scale-[0.99]"
                    >
                      <span
                        className="w-[21px] h-[21px] rounded-full text-white text-[10px] font-bold flex items-center justify-center shrink-0 tabular-nums"
                        style={{ backgroundColor: portal.badgeColor }}
                      >
                        {index + 1}
                      </span>
                      <span className="w-[24px] h-[24px] rounded-lg bg-white border border-slate-200 flex items-center justify-center shrink-0">
                        {portal.icon}
                      </span>
                      <span className="flex-1 min-w-0 leading-tight">
                        <span className="block font-bold text-[10.5px] text-[#0F2557]">
                          {portal.title}
                        </span>
                        <span className="block text-[9px] text-slate-600 mt-0.5">
                          {portal.category}
                        </span>
                      </span>
                      <ArrowRight size={11} className="rotate-180 text-slate-400 shrink-0" />
                    </button>
                  ))}
                </div>

                <button
                  type="button"
                  onClick={() => setIsPortalsModalOpen(false)}
                  className="w-full py-1.5 mt-1.5 bg-[#0F2557] hover:bg-[#16347A] text-white rounded-xl text-xs font-bold shrink-0 transition-colors"
                >
                  إغلاق
                </button>
              </div>
            </div>
          )}

          {/* ==================== نافذة مراجعة صور خدمة #5 (تصوير متعدد + حذف + دمج PDF اختياري عند > 1 صورة) ==================== */}
          {isDocReviewOpen && (
            <div
              className="absolute inset-0 bg-[#09183B]/70 backdrop-blur-[2px] flex items-center justify-center p-2.5 z-50 animate-fade-in"
              dir="rtl"
            >
              <div className="w-full max-w-[338px] max-h-[92%] bg-white rounded-2xl p-3 text-slate-900 shadow-2xl border border-slate-200 flex flex-col animate-scale-in">
                <div className="flex items-center gap-2 pb-2 border-b border-slate-200 shrink-0">
                  <h4 className="flex-1 font-bold text-[13px] text-[#0F2557]">
                    مراجعة المستندات الملتقطة
                  </h4>
                  <span className="px-2 py-0.5 rounded-lg bg-[#DBEAFE] text-[#70520C] text-[10px] font-bold">
                    {capturedDocItems.length === 0
                      ? '0 صورة'
                      : capturedDocItems.length === 1
                      ? '1 صورة'
                      : capturedDocItems.length === 2
                      ? 'صورتان'
                      : `${capturedDocItems.length} صور`}
                  </span>
                  <button
                    type="button"
                    onClick={() => {
                      clearCapturedDocSession();
                      setHomeStatusText('جاهز لاختيار وضغط الملفات تلقائياً...');
                    }}
                    className="w-6 h-6 rounded-full hover:bg-slate-100 text-slate-500 flex items-center justify-center"
                    title="إغلاق"
                  >
                    <X size={15} />
                  </button>
                </div>

                <p className="text-[10px] text-slate-600 leading-[1.4] mt-1.5 mb-2 shrink-0">
                  يمكنك حذف أي صورة غير مرغوبة أو إضافة صور أخرى قبل الحفظ بنفس الترتيب.
                </p>

                <div className="flex-1 min-h-[120px] max-h-[240px] overflow-y-auto space-y-1.5 mb-2.5">
                  {capturedDocItems.length === 0 ? (
                    <div className="text-center text-[10.5px] text-slate-500 py-8 px-3 bg-slate-50 rounded-xl border border-dashed border-slate-300">
                      لا توجد صور ملتقطة حالياً. اضغط «+ تصوير صورة أخرى» لالتقاط مستند.
                    </div>
                  ) : (
                    capturedDocItems.map((item, idx) => (
                      <div
                        key={item.id}
                        className="flex items-center gap-2 bg-slate-50 border border-slate-200 rounded-xl px-2 py-1.5"
                      >
                        <span className="w-5 h-5 rounded-full bg-[#8A6512] text-white text-[10px] font-bold flex items-center justify-center shrink-0 tabular-nums">
                          {idx + 1}
                        </span>
                        <img
                          src={item.previewUrl}
                          alt={`صفحة ${idx + 1}`}
                          className="w-9 h-12 rounded-md object-cover border border-slate-200 bg-slate-200 shrink-0"
                        />
                        <div className="flex-1 min-w-0">
                          <div className="text-[11px] font-bold text-[#0F2557] truncate">
                            صفحة {idx + 1}
                          </div>
                          <div className="text-[9.3px] text-slate-500">
                            الحجم قبل الضغط: {Math.max(1, Math.round(item.file.size / 1024))} KB
                          </div>
                        </div>
                        <button
                          type="button"
                          onClick={() => removeCapturedDocItem(item.id)}
                          className="px-2 py-1 rounded-lg bg-red-50 hover:bg-red-100 border border-red-200 text-red-700 text-[10px] font-bold flex items-center gap-1 shrink-0 transition-colors"
                          title="حذف الصورة"
                        >
                          <Trash2 size={11} />
                          <span>حذف</span>
                        </button>
                      </div>
                    ))
                  )}
                </div>

                <div className="flex flex-col gap-1.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => docCameraInputRef.current?.click()}
                    className="w-full py-2 rounded-xl bg-[#8A6512] hover:bg-[#75550E] text-white text-[11px] font-bold transition-colors"
                  >
                    + تصوير صورة أخرى
                  </button>

                  <button
                    type="button"
                    disabled={capturedDocItems.length === 0 || isProcessingDocSession}
                    onClick={() => void handleSaveDocSessionAsImages()}
                    className="w-full py-2 rounded-xl bg-[#2B5B84] hover:bg-[#234B6E] disabled:opacity-45 text-white text-[11px] font-bold transition-colors"
                  >
                    {capturedDocItems.length <= 1
                      ? 'حفظ الصورة (< 500 KB)'
                      : 'حفظ الصور منفصلة (< 500 KB)'}
                  </button>

                  {/* لا يظهر خيار الدمج إلا عند التقاط أكثر من صورة */}
                  {capturedDocItems.length > 1 && (
                    <button
                      type="button"
                      disabled={isProcessingDocSession}
                      onClick={() => void handleSaveDocSessionAsPdf()}
                      className="w-full py-2 rounded-xl bg-[#8C2D41] hover:bg-[#752536] disabled:opacity-45 text-white text-[11px] font-bold transition-colors"
                    >
                      دمج الصور في ملف PDF ({capturedDocItems.length} صفحات)
                    </button>
                  )}

                  <button
                    type="button"
                    onClick={() => {
                      clearCapturedDocSession();
                      setHomeStatusText('جاهز لاختيار وضغط الملفات تلقائياً...');
                    }}
                    className="w-full py-1 text-slate-500 hover:text-slate-700 text-[10.5px] font-bold transition-colors"
                  >
                    إلغاء وحذف الصور المؤقتة
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* ==================== نافذة مشاركة التطبيق مع الزملاء ==================== */}
          {isShareAppModalOpen && (
            <div className="absolute inset-0 bg-slate-950/70 backdrop-blur-xs flex items-center justify-center p-4 z-50 animate-fade-in">
              <div className="w-full max-w-[320px] bg-white rounded-2xl p-4 text-slate-900 space-y-3 shadow-2xl border border-slate-200 animate-scale-in">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <div className="w-8 h-8 rounded-lg bg-amber-400 text-slate-900 flex items-center justify-center font-bold">
                      <Share2 size={16} />
                    </div>
                    <div>
                      <h4 className="font-bold text-xs text-slate-900">مشاركة التطبيق مع الزملاء</h4>
                      <p className="text-[10px] text-slate-500">Al-Hawai Tech • alhawitech@gmail.com</p>
                    </div>
                  </div>
                  <button
                    onClick={() => setIsShareAppModalOpen(false)}
                    className="p-1 hover:bg-slate-100 rounded-full text-slate-400"
                  >
                    ✕
                  </button>
                </div>

                <div className="bg-slate-50 border border-slate-200 rounded-xl p-2.5 text-[10.5px] text-slate-700 leading-relaxed text-right">
                  تطبيق 'ضغطة' (بحد أقصى 500 KB) للمحامين • فتح فوري بدون تسجيل دخول وبدون إعلانات.
                </div>

                <div className="space-y-2">
                  <a
                    href={`https://api.whatsapp.com/send?text=${encodeURIComponent(
                      `زميلي العزيز المحامي ⚖️\nإليك تطبيق «ضغطة» لتصغير حجم الصور وملفات الـ PDF للمنظومة القضائية (بحد أقصى 500 KB).\n• حفظ مباشر في المعرض\n• نافذة مشاركة سريعة\nAl-Hawai Tech\nalhawitech@gmail.com\n${window.location.href}`
                    )}`}
                    target="_blank"
                    rel="noreferrer"
                    className="w-full py-2 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold flex items-center justify-center gap-2"
                  >
                    <Send size={13} />
                    <span>إرسال عبر واتساب (WhatsApp)</span>
                  </a>

                  <button
                    onClick={() => {
                      navigator.clipboard.writeText(
                        `تطبيق «ضغطة» لتصغير حجم الصور والـ PDF للمنظومة القضائية (بحد أقصى 500 KB)\nAl-Hawai Tech • alhawitech@gmail.com\n${window.location.href}`
                      );
                      setCopiedShareText(true);
                      setTimeout(() => setCopiedShareText(false), 3000);
                    }}
                    className="w-full py-2 bg-slate-100 hover:bg-slate-200 text-slate-800 rounded-xl text-xs font-semibold flex items-center justify-center gap-2"
                  >
                    {copiedShareText ? <Check size={13} className="text-teal-600" /> : <Share2 size={13} />}
                    <span>{copiedShareText ? 'تم نسخ الرابط بنجاح!' : 'نسخ رابط ورسالة التطبيق'}</span>
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* ==================== مربع حوار تأكيد الحفظ في منتصف الشاشة (3 ثوانٍ مع × وفتح الملف) ==================== */}
          {smartToast.show && (
            <div
              onClick={dismissSaveConfirmationDialog}
              className="absolute inset-0 bg-[#09183B]/60 backdrop-blur-[2px] flex items-center justify-center p-4 z-50 animate-fade-in"
            >
              <div
                onClick={(e) => e.stopPropagation()}
                className="w-full max-w-[285px] bg-white rounded-2xl p-4 text-slate-900 shadow-2xl border border-[#D4AF37]/80 animate-scale-in text-center relative"
              >
                <button
                  type="button"
                  onClick={dismissSaveConfirmationDialog}
                  aria-label="إغلاق"
                  className="absolute top-2.5 left-2.5 w-7 h-7 rounded-full bg-slate-100 hover:bg-slate-200 text-slate-500 hover:text-slate-800 flex items-center justify-center transition-colors"
                >
                  <X size={15} />
                </button>

                <div className="w-11 h-11 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-600 flex items-center justify-center mx-auto mb-2.5">
                  <CheckCircle2 size={26} />
                </div>

                <h4 className="font-bold text-[13px] text-[#0F2557] leading-snug px-2">
                  {smartToast.message}
                </h4>

                {smartToast.sizeDetail && (
                  <p className="text-[11px] text-slate-500 mt-1 font-medium">
                    {smartToast.sizeDetail}
                  </p>
                )}

                {/* عرض اسم الملف وبجانبه أيقونة قلم التعديل أو حقل التعديل مع الحفاظ على الامتداد */}
                {!isEditingSaveName ? (
                  <div
                    onClick={startEditingSaveFilename}
                    className="mt-2.5 bg-slate-50 border border-slate-200 rounded-xl px-2.5 py-1.5 flex items-center gap-2 cursor-pointer hover:border-blue-300 transition-colors"
                  >
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        startEditingSaveFilename();
                      }}
                      title="تعديل اسم الملف"
                      className="w-7 h-7 rounded-lg hover:bg-slate-200/70 text-[#0F2557] flex items-center justify-center shrink-0"
                    >
                      <Pencil size={13} />
                    </button>
                    <span
                      dir="ltr"
                      className="flex-1 text-left text-[11px] font-bold text-[#0F2557] truncate"
                    >
                      {smartToast.fileName}
                      {smartToast.savedItems && smartToast.savedItems.length > 1
                        ? ` (+${smartToast.savedItems.length - 1})`
                        : ''}
                    </span>
                  </div>
                ) : (
                  <div className="mt-2.5 space-y-2">
                    <div
                      dir="ltr"
                      className="bg-slate-50 border border-blue-400 rounded-xl px-2.5 py-1 flex items-center gap-1"
                    >
                      <input
                        type="text"
                        autoFocus
                        value={saveNameBaseInput}
                        onFocus={cancelSaveAutoDismiss}
                        onChange={(e) => {
                          cancelSaveAutoDismiss();
                          setSaveNameBaseInput(e.target.value);
                        }}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') handleConfirmSaveRename();
                        }}
                        className="flex-1 bg-transparent text-[11.5px] font-semibold text-slate-900 outline-hidden min-w-0 py-1"
                        placeholder="أدخل اسم الملف"
                      />
                      <span className="text-[11px] font-bold text-slate-500 shrink-0">
                        {saveNameExt}
                      </span>
                    </div>
                    {smartToast.savedItems && smartToast.savedItems.length > 1 && (
                      <p className="text-[10px] text-slate-500">
                        سيتم حفظ {smartToast.savedItems.length} صور بالترقيم التلقائي (_1، _2...)
                      </p>
                    )}
                    <button
                      type="button"
                      onClick={handleConfirmSaveRename}
                      className="w-full py-2 bg-[#047857] hover:bg-[#065F46] text-white rounded-xl text-xs font-bold shadow-xs transition-all active:scale-95"
                    >
                      حفظ
                    </button>
                  </div>
                )}

                {smartToast.fileUrl && (
                  <a
                    href={smartToast.fileUrl}
                    download={smartToast.fileName}
                    target="_blank"
                    rel="noopener noreferrer"
                    onClick={dismissSaveConfirmationDialog}
                    className="mt-2.5 w-full py-2.5 bg-[#0F2557] hover:bg-[#16347A] text-white rounded-xl text-xs font-bold shadow-md flex items-center justify-center gap-1.5 transition-all active:scale-95"
                  >
                    <ExternalLink size={14} className="text-[#FDE047]" />
                    <span>فتح الملف</span>
                  </a>
                )}
              </div>
            </div>
          )}

          {/* شريط التنقل السفلي */}
          <div className="h-5 flex items-center justify-center bg-white border-t border-slate-100">
            <div className="w-24 h-1 bg-slate-300 rounded-full" />
          </div>
        </div>
      </div>
    </div>
  );
};
