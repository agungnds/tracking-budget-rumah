package com.agung.budgetrumah;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class ApiClient {

    private static final int TIMEOUT_MS = 20000;

    public static JSONObject getList(String baseUrl, String token) throws Exception {
        String sep = baseUrl.contains("?") ? "&" : "?";
        String urlStr = baseUrl + sep + "action=list";
        if (token != null && !token.isEmpty()) {
            urlStr += "&token=" + URLEncoder.encode(token, "UTF-8");
        }
        String body = executeGet(urlStr, 0);
        return parseJson(body);
    }

    public static JSONObject postAction(String baseUrl, String token, JSONObject payload) throws Exception {
        if (token != null && !token.isEmpty()) {
            payload.put("token", token);
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl).openConnection();
        conn.setRequestMethod("POST");
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

        byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(bytes);
        }

        int code = conn.getResponseCode();
        String body;
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
            String location = conn.getHeaderField("Location");
            conn.disconnect();
            if (location == null || location.isEmpty()) {
                throw new Exception("Redirect tanpa Location header (HTTP " + code + ")");
            }
            body = executeGet(location, 1);
        } else {
            body = readStream(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
            conn.disconnect();
        }
        return parseJson(body);
    }

    private static String executeGet(String urlStr, int depth) throws Exception {
        if (depth > 5) {
            throw new Exception("Terlalu banyak redirect");
        }
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);

        int code = conn.getResponseCode();
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
            String location = conn.getHeaderField("Location");
            conn.disconnect();
            if (location == null || location.isEmpty()) {
                throw new Exception("Redirect tanpa Location header (HTTP " + code + ")");
            }
            return executeGet(location, depth + 1);
        }

        String body = readStream(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
        conn.disconnect();
        return body;
    }

    private static String readStream(InputStream is) throws Exception {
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

    private static JSONObject parseJson(String body) throws Exception {
        if (body == null || body.trim().isEmpty()) {
            throw new Exception("Respons kosong dari server");
        }
        try {
            JSONObject obj = new JSONObject(body);
            if (!obj.optBoolean("ok", false)) {
                throw new Exception(obj.optString("error", "Operasi gagal"));
            }
            return obj;
        } catch (Exception e) {
            if (body.contains("<html") || body.contains("<!DOCTYPE")) {
                throw new Exception("Server mengembalikan HTML (cek URL Web App & izin akses 'Anyone')");
            }
            throw e;
        }
    }
}
