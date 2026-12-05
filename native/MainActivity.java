
package com.aljarb.hisabati;

import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import com.getcapacitor.BridgeActivity;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends BridgeActivity {
    private android.webkit.WebView printWebView; // نثبته كحقل لكي لا تحذفه الذاكرة قبل الطباعة
    private void installBridge() {
        try {
            if (getBridge() != null && getBridge().getWebView() != null) {
                getBridge().getWebView().addJavascriptInterface(new HisabatiBridge(), "AndroidHisabati");
            }
        } catch (Exception e) { /* سيُعاد المحاولة في onStart */ }
    }
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installBridge();
    }
    @Override
    public void onStart() {
        super.onStart();
        installBridge(); // الجسر يُثبَّت هنا لأن Bridge يكون جاهزاً تماماً
    }
    @Override
    public void onResume() {
        super.onResume();
        installBridge();
    }

    // V7: زر رجوع الهاتف يقفل النوافذ/القوائم المفتوحة أولاً
    // JS يدفع حالة (pushState) عند فتح أي نافذة/قائمة، فإذا كان للـ WebView سجل سابق
    // نرجع فيه (فيقفل النافذة عبر popstate) ولا نخرج من التطبيق.
    // وإذا لم يكن هناك سجل (لا نافذة مفتوحة) نتصرف طبيعياً ونخرج من التطبيق.
    @Override
    public void onBackPressed() {
        try {
            android.webkit.WebView wv = (getBridge() != null) ? getBridge().getWebView() : null;
            if (wv != null && wv.canGoBack()) { wv.goBack(); return; }
        } catch (Exception ignored) {}
        super.onBackPressed();
    }

    public class HisabatiBridge {
        // 1) حفظ النسخة بـ MediaStore (الطريقة الرسمية لأندرويد 10+ - تعمل بدون إذن خاص) + بديل File
        @JavascriptInterface
        public String ping() { return "OK"; }
        @JavascriptInterface
        public String saveBackup(String json, String fileName) {
            // أولاً: MediaStore - تظهر فوراً في ملفاتي > المستندات > Hisabati
            try {
                android.content.ContentValues values = new android.content.ContentValues();
                values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/json");
                values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Documents/Hisabati");
                android.net.Uri uri = getContentResolver().insert(android.provider.MediaStore.Files.getContentUri("external"), values);
                if (uri != null) {
                    java.io.OutputStream out = getContentResolver().openOutputStream(uri);
                    out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    out.close();
                    String path = "المستندات / Hisabati / " + fileName;
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "تم الحفظ: " + path, Toast.LENGTH_LONG).show());
                    return "OK:" + path;
                }
            } catch (Exception e) { /* نكمل للبديل */ }
            // بديل: File مباشر
            try {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Hisabati");
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, fileName);
                FileOutputStream out = new FileOutputStream(f);
                out.write(json.getBytes(StandardCharsets.UTF_8));
                out.close();
                String path = f.getAbsolutePath();
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "تم الحفظ في: " + path, Toast.LENGTH_LONG).show());
                return "OK:" + path;
            } catch (Exception e) {
                return "ERR:" + e.getMessage();
            }
        }

        // 2) طباعة أصلية: صفحة كاملة + انتظار الرسم + تثبيت WebView
        @JavascriptInterface
        public void printHtml(String bodyHtml) {
            runOnUiThread(() -> {
                // V6 FIX: reportHTML ترجع صفحة كاملة - نستخرج ما داخل <body> فقط ونحذف أي <script> داخلها
                // لأن صفحة داخل صفحة = ورقة بيضاء. ثم نغلّف الجدول مرة واحدة فقط.
                String body = bodyHtml;
                try {
                    int b1 = bodyHtml.toLowerCase().indexOf("<body>");
                    int b2 = bodyHtml.toLowerCase().lastIndexOf("</body>");
                    if (b1 >= 0 && b2 > b1) body = bodyHtml.substring(b1 + 6, b2);
                    // احذف أي سكربت داخل الجدول (كان فيه window.print داخلي يتعارض)
                    body = body.replaceAll("(?is)<script.*?</script>", "");
                } catch (Exception ignored) {}
                String full = "<html dir=\"rtl\" lang=\"ar\"><head><meta charset=\"utf-8\">"
                    + "<style>body{font-family:sans-serif;direction:rtl;text-align:right;padding:12px;color:#111;background:#fff}"
                    + "h2{text-align:center}table{width:100%;border-collapse:collapse;margin-top:10px}"
                    + "th,td{border:1px solid #333;padding:8px;font-size:14px;text-align:center}"
                    + "th{background:#020a4a;color:#ffd700}.total{background:#fff7cc;font-weight:bold}</style></head>"
                    + "<body>" + body + "</body></html>";
                printWebView = new WebView(MainActivity.this);
                // مهم جداً: WebView غير المضاف للشاشة لا يحمّل الصفحة في بعض الجوالات ولا يستدعي onPageFinished
                // لذلك نضيفه للشاشة بحجم 1×1 (غير مرئي للمستخدم لكنه يحمّل فعلاً)
                try {
                    android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
                    decor.addView(printWebView, new android.view.ViewGroup.LayoutParams(1, 1));
                } catch (Exception ignored) {}
                printWebView.setWebViewClient(new WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        // انتظر 800ms حتى يُرسم الجدول كاملاً قبل الطباعة - بدون الانتظار تطلع فاضية
                        view.postDelayed(() -> {
                            PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                            PrintAttributes attrs = new PrintAttributes.Builder()
                                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                    .build();
                            pm.print("كشف حساب - حساباتي", view.createPrintDocumentAdapter("kashf"), attrs);
                        }, 1200);
                    }
                });
                printWebView.loadDataWithBaseURL(null, full, "text/HTML", "UTF-8", null);
            });
        }
    }
}
