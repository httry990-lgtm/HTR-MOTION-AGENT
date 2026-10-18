package com.htr.motionagent;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** HTTPS client: public Supabase key in APK, user-scoped short-lived JWT in memory only.
 *  No Gemini secret appears anywhere in Android code. Never transmit login data to Gemini.
 */
final class HtrCloud {
    static final String BASE_URL = "https://bmdlrkqldcvbgoqjjywr.supabase.co";
    static final String PUBLISHABLE_KEY = "sb_publishable_f5tF_n6Msvg-FvoPF20lHw_nzwwJiSy";
    static final int MAX_ITEM_BYTES = 6 * 1024 * 1024;
    static final int MAX_REQUEST_BYTES = 8 * 1024 * 1024;

    static final class Session {
        final String token;
        final String userId;
        Session(String token, String userId) {
            this.token = token;
            this.userId = userId;
        }
    }
    static final class Media {
        final Uri uri;
        final String name;
        final String mimeType;
        final long bytes;
        Media(Uri uri, String name, String mimeType, long bytes) {
            this.uri = uri;
            this.name = name;
            this.mimeType = mimeType;
            this.bytes = bytes;
        }
    }
    static final class PlanResult {
        final String summary;
        final String notes;
        final String jsonSteps;
        final int count;
        PlanResult(String summary, String notes, String jsonSteps, int count) {
            this.summary = summary;
            this.notes = notes;
            this.jsonSteps = jsonSteps;
            this.count = count;
        }
    }

    private static final String[] ALLOWED = {
        "image/jpeg", "image/png", "image/webp",
        "video/mp4", "audio/mpeg", "audio/wav"
    };

    private static final String[] EXT = {
        ".jpg", ".png", ".webp", ".mp4", ".mp3", ".wav"
    };

    static boolean allowedType(String mime) {
        if (mime == null) return false;
        for (String type : ALLOWED) if (type.equals(mime)) return true;
        return false;
    }
    private static String extension(String mime) {
        for (int i = 0; i < ALLOWED.length; i++)
            if (ALLOWED[i].equals(mime)) return EXT[i];
        throw new IllegalArgumentException("نوع الملف غير مدعوم");
    }

    static Media inspect(Context context, Uri uri) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        String mime = resolver.getType(uri);
        if (!allowedType(mime)) throw new IllegalArgumentException("اختر PNG/JPG/WebP/MP4/MP3/WAV فقط.");
        long length = -1;
        String name = "ملف مرجعي";
        try (Cursor cursor = resolver.query(uri, new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIndex >= 0) name = cursor.getString(nameIndex);
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) length = cursor.getLong(sizeIndex);
            }
        }
        if (length > MAX_ITEM_BYTES) throw new IllegalArgumentException("الملف يتجاوز الحد 6 MiB، اضغطه أولًا.");
        return new Media(uri, name, mime, length);
    }

    static Session authenticate(String email, String password, boolean signup) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("email", email);
        payload.put("password", password);
        String endpoint = signup ? "/auth/v1/signup" : "/auth/v1/token?grant_type=password";
        JSONObject response = sendJson("POST", endpoint, payload, null);
        String token = response.optString("access_token", "");
        String uid = response.optJSONObject("user") == null ? "" :
                response.optJSONObject("user").optString("id", "");
        if (token.isEmpty() || uid.isEmpty()) {
            if (signup) throw new IllegalStateException("تم إرسال رسالة لتأكيد البريد. افتح بريدك وأكد الحساب، ثم سجّل الدخول.");
            throw new IllegalStateException("تعذر بدء جلسة المستخدم. تحقق من البريد وكلمة المرور.");
        }
        return new Session(token, uid);
    }

    static PlanResult requestPlan(Context context, Session session,
                                  String description, List<Media> media) throws Exception {
        if (session == null) throw new IllegalStateException("يرجى تسجيل الدخول أولًا.");
        if (description.trim().length() < 10 || description.length() > 4000)
            throw new IllegalArgumentException("الوصف يجب أن يحتوي من 10 إلى 4000 حرف.");
        if (media.size() > 3) throw new IllegalArgumentException("الحد الأقصى 3 مرفقات.");
        JSONArray mediaPaths = new JSONArray();
        int total = 0;
        for (Media item : media) {
            byte[] bytes = readLimited(context, item.uri, MAX_ITEM_BYTES);
            total += bytes.length;
            if (total > MAX_REQUEST_BYTES)
                throw new IllegalArgumentException("مجموع المرفقات يتجاوز 8 MiB.");
            String path = session.userId + "/" + UUID.randomUUID() + extension(item.mimeType);
            upload(path, item.mimeType, bytes, session.token);
            mediaPaths.put(path);
        }
        JSONObject body = new JSONObject();
        body.put("description", description);
        body.put("media_paths", mediaPaths);
        JSONObject response = sendJson("POST", "/functions/v1/motion-plan", body, session.token);
        if (!response.optBoolean("ok", false))
            throw new IllegalStateException("لم تتم الموافقة على الطلب.");
        JSONArray steps = response.optJSONArray("steps");
        if (steps == null) throw new IllegalStateException("الرد لم يتضمن خطوات.");
        JSONObject candidate = new JSONObject();
        candidate.put("steps", steps);
        String planText = candidate.toString(2);
        // The local action validator is the final defense, not model promises.
        List<Plan.Step> verified = Plan.parse(planText);
        return new PlanResult(response.optString("summary", ""),
                response.optString("notes", ""), planText, verified.size());
    }

    private static byte[] readLimited(Context ctx, Uri uri, int max) throws Exception {
        try (InputStream input = ctx.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalArgumentException("تعذر قراءة الملف.");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = input.read(buf)) != -1) {
                if (output.size() + n > max)
                    throw new IllegalArgumentException("حجم الملف أكبر من الحد المجاني 6 MiB.");
                output.write(buf, 0, n);
            }
            return output.toByteArray();
        }
    }

    private static void upload(String path, String mime, byte[] bytes, String token) throws Exception {
        HttpURLConnection con = open("/storage/v1/object/htr-references/" + path,
                "POST", token, mime);
        con.setRequestProperty("x-upsert", "false");
        try {
            con.setDoOutput(true);
            con.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = con.getOutputStream()) { out.write(bytes); }
            int status = con.getResponseCode();
            if (status < 200 || status >= 300)
                throw new IllegalStateException("تعذر رفع أحد المرفقات (" + status + ").");
        } finally { con.disconnect(); }
    }

    private static JSONObject sendJson(String method, String path,
                                      JSONObject payload, String token) throws Exception {
        HttpURLConnection con = open(path, method, token, "application/json");
        try {
            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            con.setDoOutput(true);
            con.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = con.getOutputStream()) { out.write(bytes); }
            int status = con.getResponseCode();
            InputStream input = status >= 400 ? con.getErrorStream() : con.getInputStream();
            String response = "";
            if (input != null) {
                try (InputStream in = input) {
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] data = new byte[4096];
                    int n;
                    while ((n = in.read(data)) != -1 && buffer.size() < 100000)
                        buffer.write(data, 0, Math.min(n, 100000 - buffer.size()));
                    response = buffer.toString("UTF-8");
                }
            }
            if (status < 200 || status >= 300) {
                if (status == 429)
                    throw new IllegalStateException("انتهت الحصة المجانية الحالية؛ توقف الطلب دون إعادة المحاولة.");
                if (status == 401 || status == 403)
                    throw new IllegalStateException("انتهت الجلسة أو لم يتم السماح بالدخول. سجّل الدخول مجددًا.");
                if (status == 503)
                    throw new IllegalStateException("الخادم لم يؤكد جاهزية الحساب المجاني.");
                throw new IllegalStateException("فشل طلب الخادم (HTTP " + status + ").");
            }
            return new JSONObject(response);
        } finally { con.disconnect(); }
    }

    private static HttpURLConnection open(String path, String method,
                                          String token, String mime) throws Exception {
        URL url = new URL(BASE_URL + path);
        if (!"https".equalsIgnoreCase(url.getProtocol()))
            throw new SecurityException("Only HTTPS is allowed");
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod(method);
        con.setConnectTimeout(15000);
        con.setReadTimeout(70000);
        con.setRequestProperty("apikey", PUBLISHABLE_KEY);
        if (token != null && !token.isEmpty())
            con.setRequestProperty("Authorization", "Bearer " + token);
        con.setRequestProperty("Content-Type", mime);
        con.setRequestProperty("Accept", "application/json");
        con.setInstanceFollowRedirects(false);
        return con;
    }
}
