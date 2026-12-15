# قواعد ProGuard / R8 الجاهزة لبناء Release / AAB مستقبلاً
-keep public class com.example.legal_file_compressor.MainActivity
-keep public class com.example.legal_file_compressor.QrScannerActivity
-keep enum com.google.zxing.BarcodeFormat { *; }
-dontwarn com.google.zxing.**
