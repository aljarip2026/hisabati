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
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // جسر أصلي: JS ينادي AndroidHisabati.saveBackup / printHtml مباشرة
        getBridge().getWebView().addJavascriptInterface(new HisabatiBridge(), "AndroidHisabati");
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

        // 2) طباعة أصلية: تفتح قائمة طباعة الأندرويد (Save as PDF / طابعة) مباشرة
        @JavascriptInterface
        public void printHtml(String html) {
            runOnUiThread(() -> {
                WebView wv = new WebView(MainActivity.this);
                wv.setWebViewClient(new WebViewClient() {
                    @Override
                    public void onPageFinished(WebView view, String url) {
                        PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                        PrintAttributes attrs = new PrintAttributes.Builder()
                                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                .build();
                        pm.print("كشف حساب - حساباتي", view.createPrintDocumentAdapter("kashf"), attrs);
                    }
                });
                wv.loadDataWithBaseURL(null, html, "text/HTML", "UTF-8", null);
            });
        }
    }
}
