package com.htr.motionagent;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.List;
import org.json.JSONObject;

public class AgentService extends AccessibilityService {
    static volatile AgentService instance;
    private static final String TARGET = "com.alightcreative.motion";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private List<Plan.Step> plan;
    private int index;
    private boolean running;
    private boolean armed;
    private WindowManager manager;
    private TextView stopOverlay;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        setStatus("خدمة التحكم مفعّلة.");
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // No background monitoring or collection. UI tree is accessed only during a user-approved plan.
    }
    @Override public void onInterrupt() { stopPlan("توقفت خدمة إمكانية الوصول."); }

    /**
     * Prepare a plan without reopening the target app.
     * The user switches back to the existing Alight Motion editor and
     * explicitly starts execution with the accessibility overlay.
     */
    public void armPlan(List<Plan.Step> steps) {
        handler.removeCallbacksAndMessages(null);
        this.plan = steps;
        this.index = 0;
        this.running = false;
        this.armed = true;
        setStatus("الخطة جاهزة. ارجع إلى Alight Motion واضغط ▶ تشغيل HTR.");
        showControlOverlay();
    }

    /** Legacy mode: the calling activity launches Alight Motion's home screen. */
    public void startPlan(List<Plan.Step> steps) {
        handler.removeCallbacksAndMessages(null);
        this.plan = steps;
        this.index = 0;
        this.armed = false;
        this.running = true;
        setStatus("تم بدء الخطة...");
        showControlOverlay();
        handler.postDelayed(this::next, 2200);
    }

    public void stopPlan(String reason) {
        running = false;
        armed = false;
        handler.removeCallbacksAndMessages(null);
        hideStopOverlay();
        setStatus(reason);
    }

    private void next() {
        if (!running) return;
        if (plan == null || index >= plan.size()) {
            stopPlan("اكتمل تنفيذ " + index + " خطوة.");
            return;
        }
        Plan.Step step = plan.get(index);
        String type = step.type;
        JSONObject data = step.data;
        setStatus("جاري تنفيذ الخطوة " + (index + 1) + " من " + plan.size() + ": " + type);
        index++;
        try {
            if ("wait".equals(type)) {
                handler.postDelayed(this::next, data.getInt("ms"));
                return;
            }

            AccessibilityNodeInfo root = findTargetRoot();
            if (root == null) {
                stopPlan("أُوقف التنفيذ لأن Alight Motion ليس التطبيق المفتوح.");
                return;
            }

            switch (type) {
                case "tapText": {
                    AccessibilityNodeInfo hit = findLabel(root, data.getString("text"));
                    if (hit == null) {
                        stopPlan("لم أجد الزر: " + data.getString("text"));
                        return;
                    }
                    if (clickNode(hit)) {
                        handler.postDelayed(this::next, 650);
                    } else {
                        Rect rect = new Rect();
                        hit.getBoundsInScreen(rect);
                        if (rect.isEmpty()) stopPlan("لا يمكن لمس العنصر المطلوب.");
                        else gesture(rect.centerX(), rect.centerY(), rect.centerX(), rect.centerY(), 90);
                    }
                    break;
                }
                case "tap": {
                    int w = getResources().getDisplayMetrics().widthPixels;
                    int h = getResources().getDisplayMetrics().heightPixels;
                    gesture((int) (data.getDouble("x") * w), (int) (data.getDouble("y") * h),
                        (int) (data.getDouble("x") * w), (int) (data.getDouble("y") * h), 90);
                    break;
                }
                case "swipe": {
                    int w = getResources().getDisplayMetrics().widthPixels;
                    int h = getResources().getDisplayMetrics().heightPixels;
                    gesture((int) (data.getDouble("x1") * w), (int) (data.getDouble("y1") * h),
                        (int) (data.getDouble("x2") * w), (int) (data.getDouble("y2") * h),
                        data.optInt("duration", 450));
                    break;
                }
                case "inputText": {
                    AccessibilityNodeInfo focused = findEditable(root);
                    if (focused == null || focused.isPassword()) {
                        stopPlan("حدد أولاً مربع نص غير محمي داخل Alight Motion.");
                        return;
                    }
                    Bundle args = new Bundle();
                    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        data.getString("text"));
                    if (!focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                        stopPlan("تعذر كتابة النص في الحقل المحدد.");
                    } else handler.postDelayed(this::next, 650);
                    break;
                }
                case "back": {
                    if (!performGlobalAction(GLOBAL_ACTION_BACK)) stopPlan("تعذر تنفيذ رجوع.");
                    else handler.postDelayed(this::next, 650);
                    break;
                }
                default: stopPlan("أمر غير مسموح.");
            }
        } catch (Exception e) {
            stopPlan("خطأ في الخطة: " + e.getMessage());
        }
    }

    private AccessibilityNodeInfo findLabel(AccessibilityNodeInfo root, String label) {
        String query = label.trim().toLowerCase(java.util.Locale.ROOT);
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int seen = 0;
        while (!queue.isEmpty() && seen++ < 500) {
            AccessibilityNodeInfo node = queue.remove();
            CharSequence text = node.getText();
            CharSequence desc = node.getContentDescription();
            if ((text != null && text.toString().toLowerCase(java.util.Locale.ROOT).contains(query))
                || (desc != null && desc.toString().toLowerCase(java.util.Locale.ROOT).contains(query))) {
                return node;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        return null;
    }

    private AccessibilityNodeInfo findEditable(AccessibilityNodeInfo root) {
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(root);
        AccessibilityNodeInfo candidate = null;
        int candidates = 0;
        int max = 0;
        while (!q.isEmpty() && max++ < 500) {
            AccessibilityNodeInfo node = q.remove();
            if (node.isEditable() && !node.isPassword()) {
                if (node.isFocused()) return node;
                candidate = node;
                candidates++;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) q.add(child);
            }
        }
        // If the app exposes exactly one editable field, safely use it even
        // when switching tasks removed the keyboard's focus indicator.
        return candidates == 1 ? candidate : null;
    }

    private AccessibilityNodeInfo findTargetRoot() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && TARGET.equals(String.valueOf(root.getPackageName()))) return root;
        // The keyboard may be the active window. Search visible app windows
        // without interacting with any unrelated app or keyboard elements.
        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo current = window.getRoot();
                if (current != null && TARGET.equals(String.valueOf(current.getPackageName())))
                    return current;
            }
        }
        return null;
    }

    private boolean clickNode(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = node;
        for (int i = 0; current != null && i < 8; i++) {
            if (current.isClickable() && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            current = current.getParent();
        }
        return false;
    }

    private void gesture(int x1, int y1, int x2, int y2, int duration) {
        if (!running) return;
        Path p = new Path();
        p.moveTo(x1, y1);
        if (x1 != x2 || y1 != y2) p.lineTo(x2, y2);
        GestureDescription.Builder b = new GestureDescription.Builder();
        b.addStroke(new GestureDescription.StrokeDescription(p, 0, duration));
        boolean started = dispatchGesture(b.build(), new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription gestureDescription) {
                handler.postDelayed(AgentService.this::next, 550);
            }
            @Override public void onCancelled(GestureDescription gestureDescription) {
                stopPlan("أُلغيت حركة اللمس.");
            }
        }, handler);
        if (!started) stopPlan("لم يقبل Android حركة اللمس.");
    }

    private void showControlOverlay() {
        hideStopOverlay();
        try {
            manager = (WindowManager) getSystemService(WINDOW_SERVICE);
            stopOverlay = new TextView(this);
            stopOverlay.setText(armed ? "▶ تشغيل HTR" : "■ إيقاف HTR");
            stopOverlay.setTextColor(0xFFFFFFFF);
            stopOverlay.setTextSize(14);
            stopOverlay.setGravity(Gravity.CENTER);
            stopOverlay.setPadding(30, 18, 30, 18);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(armed ? 0xFF008F77 : 0xFFAC243A);
            bg.setCornerRadius(18);
            stopOverlay.setBackground(bg);
            stopOverlay.setOnClickListener(v -> {
                if (armed) {
                    if (findTargetRoot() == null) {
                        setStatus("ارجع إلى شاشة Alight Motion قبل الضغط على تشغيل.");
                        Toast.makeText(this, "افتح مشروع Alight Motion أولاً.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    armed = false;
                    running = true;
                    setStatus("جاري تنفيذ الخطوات داخل المشروع المفتوح...");
                    showControlOverlay();
                    handler.postDelayed(this::next, 500);
                } else if (running) {
                    stopPlan("تم إيقاف التنفيذ من الزر العائم.");
                }
            });
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.END;
            p.y = 135;
            manager.addView(stopOverlay, p);
        } catch (Exception e) {
            stopOverlay = null;
            stopPlan("تعذر عرض زر التحكم العائم. تأكد من إعدادات إمكانية الوصول.");
        }
    }

    private void hideStopOverlay() {
        if (manager != null && stopOverlay != null) {
            try { manager.removeView(stopOverlay); } catch (Exception ignored) { }
        }
        stopOverlay = null;
    }

    private void setStatus(String text) {
        getSharedPreferences("agent", MODE_PRIVATE).edit().putString("status", text).apply();
    }

    @Override public void onDestroy() {
        stopPlan("خدمة التحكم غير متاحة.");
        instance = null;
        super.onDestroy();
    }
}
