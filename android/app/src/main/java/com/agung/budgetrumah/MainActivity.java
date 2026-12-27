package com.agung.budgetrumah;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private WebView webView;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new AndroidHttpBridge(), "AndroidHttp");
        webView.loadUrl("file:///android_asset/index.html");

        setContentView(webView);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private class AndroidHttpBridge {
        @JavascriptInterface
        public void request(final String reqId, final String method, final String urlStr, final String body) {
            executor.execute(() -> {
                try {
                    String response = executeHttp(method, urlStr, body, 0);
                    deliverResult(reqId, true, response);
                } catch (Exception e) {
                    String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                    deliverResult(reqId, false, msg);
                }
            });
        }

        private void deliverResult(final String reqId, final boolean ok, final String payload) {
            final String js = "window.__onAndroidHttp("
                    + JSONObject.quote(reqId) + ", "
                    + ok + ", "
                    + JSONObject.quote(payload) + ");";
            webView.post(() -> webView.evaluateJavascript(js, null));
        }

        private String executeHttp(String method, String urlStr, String body, int depth) throws Exception {
            if (depth > 6) throw new Exception("Terlalu banyak redirect");

            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod(method);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(25000);
            conn.setReadTimeout(25000);

            if ("POST".equalsIgnoreCase(method) && body != null) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "text/plain;charset=utf-8");
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
            }

            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new Exception("Redirect tanpa Location header (HTTP " + code + ")");
                }
                return executeHttp("GET", location, null, depth + 1);
            }

            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String resp = readAll(is);
            conn.disconnect();

            if (resp.contains("<html") || resp.contains("<!DOCTYPE")) {
                if (resp.contains("accounts.google.com") || resp.contains("Sign in")) {
                    throw new Exception("Apps Script meminta login. Pastikan Deploy -> Who has access = Anyone.");
                }
                throw new Exception("Server mengembalikan HTML (HTTP " + code + "). Pastikan Code.gs sudah di-Deploy ulang sebagai New version.");
            }
            return resp;
        }

        private String readAll(InputStream is) throws Exception {
            if (is == null) return "";
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
            }
            return sb.toString();
        }
    }
}
