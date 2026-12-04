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
    protected void onStart() {
        super.onStart();
        installBridge(); // الجسر يُثبَّت هنا لأن Bridge يكون جاهزاً تماماً
    }
    @Override
    protected void onResume() {
        super.onResume();
        installBridge();
    }

    public class HisabatiBridge {
        // 1) حفظ النسخة مباشرة في الذاكرة الداخلية: Documents/Hisabati/
        @JavascriptInterface
        public String saveBackup(String json, String fileName) {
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
                // غلّف القطعة في صفحة كاملة بتنسيق الجدول داخلها - بدون هذا تطلع الورقة فاضية
                String full = "<html dir=\"rtl\" lang=\"ar\"><head><meta charset=\"utf-8\">"
                    + "<style>body{font-family:sans-serif;direction:rtl;text-align:right;padding:12px;color:#111;background:#fff}"
                    + "h2{text-align:center}table{width:100%;border-collapse:collapse;margin-top:10px}"
                    + "th,td{border:1px solid #333;padding:8px;font-size:14px;text-align:center}"
                    + "th{background:#020a4a;color:#ffd700}.total{background:#fff7cc;font-weight:bold}</style></head>"
                    + "<body>" + bodyHtml + "</body></html>";
                printWebView = new WebView(MainActivity.this);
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
                        }, 800);
                    }
                });
                printWebView.loadDataWithBaseURL(null, full, "text/HTML", "UTF-8", null);
            });
        }
    }
}
