package com.htr.motionagent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Plan {
    static final class Step {
        final String type;
        final JSONObject data;
        Step(String type, JSONObject data) { this.type = type; this.data = data; }
    }

    static List<Step> parse(String script) throws JSONException {
        String raw = script == null ? "" : script.trim();
        if (raw.isEmpty()) throw new IllegalArgumentException("أدخل خطوات التنفيذ أولاً.");
        JSONArray array;
        if (raw.startsWith("{")) {
            array = new JSONObject(raw).getJSONArray("steps");
        } else if (raw.startsWith("[")) {
            array = new JSONArray(raw);
        } else {
            array = parseLines(raw);
        }

        if (array.length() == 0 || array.length() > 40)
            throw new IllegalArgumentException("الخطة يجب أن تحتوي من 1 إلى 40 خطوة.");

        List<Step> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.getJSONObject(i);
            String type = o.getString("type").trim();
            switch (type) {
                case "wait":
                    int ms = o.getInt("ms");
                    if (ms < 100 || ms > 10000) throw new IllegalArgumentException("الانتظار بين 100 و10000 ملي ثانية.");
                    break;
                case "tapText":
                case "inputText":
                    String txt = o.getString("text");
                    if (txt.trim().isEmpty() || txt.length() > 250)
                        throw new IllegalArgumentException("النص يجب أن يكون بين 1 و250 حرفًا.");
                    break;
                case "tap":
                    validateFraction(o.getDouble("x"));
                    validateFraction(o.getDouble("y"));
                    break;
                case "swipe":
                    for (String key : new String[]{"x1", "y1", "x2", "y2"}) validateFraction(o.getDouble(key));
                    int duration = o.optInt("duration", 450);
                    if (duration < 100 || duration > 1500)
                        throw new IllegalArgumentException("مدة السحب بين 100 و1500 ملي ثانية.");
                    break;
                case "back":
                    break;
                default:
                    throw new IllegalArgumentException("أمر غير مدعوم: " + type);
            }
            result.add(new Step(type, o));
        }
        return result;
    }

    private static void validateFraction(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 1)
            throw new IllegalArgumentException("الإحداثيات يجب أن تكون بين 0 و1.");
    }

    private static JSONArray parseLines(String raw) throws JSONException {
        JSONArray array = new JSONArray();
        for (String item : raw.split("\\r?\\n")) {
            String line = item.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            JSONObject obj = new JSONObject();
            String normalized = line.toLowerCase(Locale.ROOT);
            if (normalized.startsWith("انتظر") || normalized.startsWith("wait")) {
                String digits = line.replaceAll("[^0-9]", "");
                obj.put("type", "wait").put("ms", digits.isEmpty() ? 1000 : Integer.parseInt(digits));
            } else if (normalized.equals("رجوع") || normalized.equals("back")) {
                obj.put("type", "back");
            } else if (normalized.startsWith("اضغط على ")) {
                obj.put("type", "tapText").put("text", line.substring("اضغط على ".length()).trim());
            } else if (normalized.startsWith("انقر على ")) {
                obj.put("type", "tapText").put("text", line.substring("انقر على ".length()).trim());
            } else if (normalized.startsWith("اكتب ")) {
                obj.put("type", "inputText").put("text", line.substring("اكتب ".length()));
            } else if (normalized.startsWith("tap ")) {
                obj.put("type", "tapText").put("text", line.substring(4).trim());
            } else {
                throw new IllegalArgumentException("تعذر فهم السطر: " + line + ". استعمل الأوامر الموضحة أو JSON.");
            }
            array.put(obj);
        }
        return array;
    }
}
