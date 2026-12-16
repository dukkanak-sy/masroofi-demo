package com.masroofi.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebSettings;
import android.widget.Toast;

import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final String APP_URL =
            "https://dukkanak-sy.github.io/masroofi-demo/";
    private static final String PREFS_NAME = "MasroofiData";
    private static final String STATE_KEY = "app_state";
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private static final int CREATE_BACKUP_REQUEST = 1002;

    private WebView webView;
    private ValueCallback<Uri[]> fileChooserCallback;
    private byte[] pendingBackupBytes;
    private String pendingBackupName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView view,
                    WebResourceRequest request
            ) {
                Uri uri = request.getUrl();
                return !"https".equalsIgnoreCase(uri.getScheme())
                        || !"dukkanak-sy.github.io".equalsIgnoreCase(uri.getHost())
                        || uri.getPath() == null
                        || !uri.getPath().startsWith("/masroofi-demo/");
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params
            ) {
                if (fileChooserCallback != null) {
                    fileChooserCallback.onReceiveValue(null);
                }
                fileChooserCallback = callback;

                try {
                    Intent intent = params.createIntent();
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                    return true;
                } catch (Exception error) {
                    fileChooserCallback = null;
                    callback.onReceiveValue(null);
                    showMessage("تعذر فتح نافذة اختيار الملف");
                    return true;
                }
            }
        });

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        setContentView(webView);
        webView.loadUrl(APP_URL);
    }

    public final class AndroidBridge {
        @JavascriptInterface
        public void saveState(String data) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(STATE_KEY, data)
                    .apply();
        }

        @JavascriptInterface
        public String getState() {
            return getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .getString(STATE_KEY, "");
        }

        @JavascriptInterface
        public void clearState() {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .remove(STATE_KEY)
                    .apply();
        }

        @JavascriptInterface
        public void saveBackup(String base64Data, String originalFileName) {
            try {
                byte[] bytes = Base64.decode(base64Data, Base64.DEFAULT);
                String name = safeBackupName(originalFileName);
                runOnUiThread(() -> requestBackupLocation(bytes, name));
            } catch (IllegalArgumentException error) {
                showMessage("تعذر تجهيز النسخة الاحتياطية");
            }
        }
    }

    private String safeBackupName(String requestedName) {
        String name = requestedName == null ? "masroofi-backup.json" : requestedName;
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.isEmpty() || !name.toLowerCase().endsWith(".json")) {
            name = "masroofi-backup.json";
        }
        return name;
    }

    private void requestBackupLocation(byte[] bytes, String fileName) {
        pendingBackupBytes = bytes;
        pendingBackupName = fileName;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        try {
            startActivityForResult(intent, CREATE_BACKUP_REQUEST);
        } catch (Exception error) {
            pendingBackupBytes = null;
            pendingBackupName = null;
            showMessage("تعذر فتح نافذة حفظ النسخة");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == FILE_CHOOSER_REQUEST) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                Uri selected = data.getData();
                if (selected != null) {
                    results = new Uri[]{selected};
                }
            }
            if (fileChooserCallback != null) {
                fileChooserCallback.onReceiveValue(results);
                fileChooserCallback = null;
            }
            return;
        }

        if (requestCode == CREATE_BACKUP_REQUEST) {
            byte[] bytes = pendingBackupBytes;
            pendingBackupBytes = null;
            pendingBackupName = null;

            if (resultCode != RESULT_OK || data == null || data.getData() == null || bytes == null) {
                showMessage("تم إلغاء حفظ النسخة الاحتياطية");
                return;
            }

            try (OutputStream output = getContentResolver().openOutputStream(data.getData())) {
                if (output == null) {
                    throw new java.io.IOException("Could not open destination");
                }
                output.write(bytes);
                output.flush();
                showMessage("تم حفظ النسخة الاحتياطية");
            } catch (Exception error) {
                showMessage("تعذر حفظ النسخة الاحتياطية");
            }
        }
    }

    private void showMessage(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (fileChooserCallback != null) {
            fileChooserCallback.onReceiveValue(null);
            fileChooserCallback = null;
        }
        if (webView != null) {
            webView.removeJavascriptInterface("AndroidBridge");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
