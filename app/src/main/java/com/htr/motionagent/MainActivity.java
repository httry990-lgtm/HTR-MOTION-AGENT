package com.htr.motionagent;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

public class MainActivity extends Activity {
    private static final String TARGET = "com.alightcreative.motion";
    private static final String PLANNER_URL = "https://htr-gemini-bridge.elven-titan-1097.chatgpt.site/motion";
    private static final int BG = Color.rgb(8, 17, 32);
    private static final int SURFACE = Color.rgb(17, 32, 52);
    private static final int CYAN = Color.rgb(35, 201, 244);
    private static final int WHITE = Color.rgb(235, 245, 255);
    private EditText briefInput;
    private EditText stepsInput;
    private TextView statusView;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        buildUi();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(28), dp(20), dp(34));
        column.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(column);

        TextView eyebrow = text("HTR  /  MOTION AGENT", 12, CYAN, true);
        eyebrow.setLetterSpacing(0.14f);
        column.addView(eyebrow);
        TextView title = text("صمّم وأنت تشاهد", 28, WHITE, true);
        add(column, title, 8);
        add(column, text("مساعد محلي للتحكم المرئي في Alight Motion. تنفَّذ اللمسات فقط بموافقتك، ويمكن إيقافها من الشاشة.", 14, 0xFF9DB2C9, false), 8);

        LinearLayout stateCard = panel();
        statusView = text("", 14, WHITE, true);
        stateCard.addView(text("حالة التشغيل", 12, CYAN, true));
        add(stateCard, statusView, 8);
        add(column, stateCard, 22);

        Button permission = button("01   تفعيل التحكم من إمكانية الوصول", false);
        permission.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        column.addView(permission);
        add(column, text("افتح إعدادات إمكانية الوصول ثم فعّل HTR Motion Agent يدويًا. يمنح هذا الإذن إمكانية قراءة أزرار الشاشة وتنفيذ اللمس.", 12, 0xFF95AAC3, false), 10);

        LinearLayout goalPanel = panel();
        goalPanel.addView(text("02   وصف التصميم", 16, WHITE, true));
        add(goalPanel, text("هذا الوصف يُحفظ محليًا كمرجع؛ النسخة الحالية لا تحوّله تلقائيًا إلى خطة ذكاء اصطناعي.", 12, 0xFF95AAC3, false), 7);
        briefInput = editor("مثال: إعلان تقني لزيوس، خلفية كحلية، نص أبيض، حركة ناعمة", 110);
        briefInput.setText(getPreferences(0).getString("brief", ""));
        add(goalPanel, briefInput, 10);
        add(column, goalPanel, 18);

        LinearLayout plannerPanel = panel();
        plannerPanel.addView(text("03   تخطيط التصميم باستخدام Gemini", 16, WHITE, true));
        add(plannerPanel, text("يُفتح HTR Gemini Bridge في متصفح آمن لتسجيل الدخول ورفع الصور والفيديوهات. لا يُرسل التطبيق ملفاتك تلقائيًا ولا يحتوي على مفتاح API.", 12, 0xFF95AAC3, false), 7);
        Button planner = button("فتح مخطط HTR Gemini Bridge", true);
        planner.setOnClickListener(v -> openPlanner());
        add(plannerPanel, planner, 10);
        Button prompt = button("نسخ وصف التصميم وتعليمات خطة التنفيذ", false);
        prompt.setOnClickListener(v -> copyPlannerPrompt());
        add(plannerPanel, prompt, 9);
        add(plannerPanel, text("بعد إنتاج خطة JSON من الموقع، انسخها وارجع إلى HTR واستوردها من الحافظة. يجب مراجعتها والموافقة عليها قبل التنفيذ.", 12, 0xFF95AAC3, false), 9);
        add(column, plannerPanel, 18);

        LinearLayout planPanel = panel();
        planPanel.addView(text("04   خطوات التنفيذ", 16, WHITE, true));
        add(planPanel, text("أوامر تجريبية: انتظر 2000 / اضغط على + / اكتب مرحباً / رجوع. للضغط بالإحداثيات أو السحب، استخدم JSON.", 12, 0xFF95AAC3, false), 8);
        stepsInput = editor("انتظر 2000\nاضغط على +", 180);
        stepsInput.setText(getPreferences(0).getString("steps", "انتظر 1800"));
        stepsInput.setTextDirection(View.TEXT_DIRECTION_LTR);
        add(planPanel, stepsInput, 10);
        Button importPlan = button("استيراد خطة Gemini من الحافظة", true);
        importPlan.setOnClickListener(v -> importPlanFromClipboard());
        add(planPanel, importPlan, 10);
        Button sample = button("إدراج نموذج JSON", false);
        sample.setOnClickListener(v -> stepsInput.setText("{\n  \"steps\": [\n    {\"type\":\"wait\",\"ms\":1500},\n    {\"type\":\"tap\",\"x\":0.5,\"y\":0.85}\n  ]\n}"));
        add(planPanel, sample, 10);
        add(column, planPanel, 18);

        add(column, text("للعمل داخل محرر نص أو مشروع مفتوح: جهّز الخطوات، ثم انتقل إلى Alight Motion عبر التطبيقات الحديثة واضغط زر «▶ تشغيل HTR» العائم. لا تفتح Alight Motion من الزر القديم.", 13, 0xFFB9E7F2, false), 6);
        Button resume = button("▶   تجهيز التنفيذ داخل المشروع المفتوح", true);
        resume.setOnClickListener(v -> startPlan(true));
        add(column, resume, 12);
        Button run = button("فتح Alight Motion من البداية وتنفيذ الخطوات", false);
        run.setOnClickListener(v -> startPlan(false));
        add(column, run, 12);
        Button stop = button("■    إيقاف التنفيذ", false);
        stop.setOnClickListener(v -> {
            if (AgentService.instance != null) {
                AgentService.instance.stopPlan("تم الإيقاف بطلبك.");
                refreshStatus();
            } else {
                Toast.makeText(this, "الخدمة غير مفعّلة.", Toast.LENGTH_SHORT).show();
            }
        });
        add(column, stop, 12);

        add(column, text("النسخة 0.3 • Gemini عبر متصفح محمي • التنفيذ محلي بعد موافقتك • لا يوجد مفتاح API داخل التطبيق", 12, 0xFF70869F, false), 18);
        setContentView(scroll);
    }

    private void openPlanner() {
        try {
            // Authentication, media uploads, and Gemini remain inside the trusted
            // browser context of the existing Sites deployment.
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(PLANNER_URL));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح الموقع. افتحه من المتصفح.", Toast.LENGTH_LONG).show();
        }
    }

    private void copyPlannerPrompt() {
        String brief = briefInput.getText().toString().trim();
        if (brief.isEmpty()) {
            briefInput.setError("اكتب وصف التصميم أولًا");
            return;
        }
        String request = "أريد خطة تنفيذ تجريبية لبرنامج Alight Motion بناءً على الفكرة التالية:\n"
            + brief + "\n"
            + "حلل الملفات التي أرفعها داخل هذا الموقع. أعد في النهاية خطة JSON واحدة فقط "
            + "بالمفتاح steps ومصفوفة لا تتجاوز 40 خطوة. الأنواع المسموحة: "
            + "wait مع ms بين 100 و10000، tap مع x,y كنسبة بين 0 و1، "
            + "swipe مع x1,y1,x2,y2,duration، tapText مع text، "
            + "inputText مع text، back. لا تخمن الإحداثيات لشاشات لم تشاهدها؛ "
            + "اذكر حين يلزم التوقف وطلب لقطة شاشة بدل الضغط العشوائي. "
            + "لا تنفذ الضغطات بنفسك. تجنب أي خدمات أو مؤثرات مدفوعة.";
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("HTR Gemini Planner Prompt", request));
        saveInputs();
        Toast.makeText(this, "تم نسخ الطلب. الصقه في مخطط Gemini.", Toast.LENGTH_LONG).show();
    }

    private void importPlanFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            Toast.makeText(this, "الحافظة فارغة.", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return;
        CharSequence received = clip.getItemAt(0).coerceToText(this);
        if (received == null) return;
        String candidate = received.toString().trim();
        if (candidate.length() > 18000) {
            Toast.makeText(this, "الخطة طويلة جدًا.", Toast.LENGTH_LONG).show();
            return;
        }
        if (candidate.startsWith("```")) {
            int firstBreak = candidate.indexOf('\n');
            int closing = candidate.lastIndexOf("```");
            if (firstBreak > 0 && closing > firstBreak)
                candidate = candidate.substring(firstBreak + 1, closing).trim();
        }
        try {
            final List<Plan.Step> steps = Plan.parse(candidate);
            final String verified = candidate;
            new AlertDialog.Builder(this)
                .setTitle("استيراد خطة Gemini؟")
                .setMessage("الخطة تحتوي على " + steps.size()
                    + " خطوة. هذا الاستيراد لا يبدأ التنفيذ. تحقق من الإحداثيات قبل موافقتك.")
                .setPositiveButton("استيراد", (dialog, which) -> {
                    stepsInput.setText(verified);
                    saveInputs();
                    Toast.makeText(this, "استوردت الخطة. راجعها قبل البدء.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("إلغاء", null)
                .show();
        } catch (Exception e) {
            new AlertDialog.Builder(this)
                .setTitle("خطة غير قابلة للتنفيذ")
                .setMessage("يجب أن تحتوي الحافظة على JSON صحيح أو أوامر HTR المدعومة. الخطأ: " + e.getMessage())
                .setPositiveButton("حسنًا", null).show();
        }
    }

    private void startPlan(boolean existingProject) {
        if (AgentService.instance == null) {
            new AlertDialog.Builder(this).setTitle("الخدمة غير مفعلة")
                .setMessage("فعّل خدمة HTR Motion Agent من إعدادات إمكانية الوصول ثم ارجع إلى التطبيق.")
                .setPositiveButton("فتح الإعدادات", (d, w) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("إلغاء", null).show();
            return;
        }
        final List<Plan.Step> plan;
        try {
            plan = Plan.parse(stepsInput.getText().toString());
        } catch (Exception e) {
            new AlertDialog.Builder(this).setTitle("خطأ في الخطوات")
                .setMessage(e.getMessage()).setPositiveButton("حسنًا", null).show();
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(TARGET);
        if (launch == null) {
            new AlertDialog.Builder(this).setTitle("Alight Motion غير متوفر")
                .setMessage("ثبّت Alight Motion أولًا. لا يمكن بدء التحكم في أي تطبيق آخر.")
                .setPositiveButton("حسنًا", null).show();
            return;
        }
        saveInputs();
        new AlertDialog.Builder(this)
            .setTitle("السماح بالتنفيذ؟")
            .setMessage(existingProject
                ? "سيتم تجهيز " + plan.size() + " خطوة فقط، ولن نعيد فتح Alight Motion. ارجع إلى محرر النصوص عبر التطبيقات الحديثة، ثم اضغط زر «▶ تشغيل HTR» العائم بعد التأكد من الشاشة."
                : "سيُفتح Alight Motion من البداية وتُنفذ " + plan.size() + " خطوة. اختر وضع المشروع المفتوح إذا كنت تريد الاستمرار في شاشة التحرير.")
            .setPositiveButton(existingProject ? "جهّز الخطوات" : "ابدأ", (dialog, which) -> {
                try {
                    if (existingProject) {
                        AgentService.instance.armPlan(plan);
                        Toast.makeText(this, "تم تجهيز الخطة. ارجع إلى Alight Motion واضغط ▶ تشغيل HTR العائم.", Toast.LENGTH_LONG).show();
                    } else {
                        AgentService.instance.startPlan(plan);
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(launch);
                    }
                    refreshStatus();
                } catch (Exception e) {
                    if (AgentService.instance != null) AgentService.instance.stopPlan("تعذر بدء التنفيذ.");
                    Toast.makeText(this, "تعذر تنفيذ الأمر: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            })
            .setNegativeButton("إلغاء", null).show();
    }

    @Override protected void onPause() { super.onPause(); saveInputs(); }
    @Override protected void onResume() { super.onResume(); if (statusView != null) refreshStatus(); }

    private void saveInputs() {
        if (briefInput != null && stepsInput != null) {
            getPreferences(0).edit()
                .putString("brief", briefInput.getText().toString())
                .putString("steps", stepsInput.getText().toString()).apply();
        }
    }
    private void refreshStatus() {
        String value = getSharedPreferences("agent", MODE_PRIVATE).getString("status", "جاهز للتحضير");
        String service = AgentService.instance != null ? " • إذن التحكم مفعّل" : " • يحتاج تفعيل إمكانية الوصول";
        statusView.setText(value + service);
    }

    private LinearLayout panel() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        result.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(SURFACE);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), 0xFF23415F);
        result.setBackground(bg);
        return result;
    }

    private EditText editor(String hint, int height) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setTextColor(WHITE);
        field.setHintTextColor(0xFF617E99);
        field.setTextSize(14);
        field.setGravity(Gravity.TOP);
        field.setPadding(dp(12), dp(14), dp(12), dp(14));
        field.setMinHeight(dp(height));
        field.setSingleLine(false);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0A1728);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), 0xFF2C4B65);
        field.setBackground(bg);
        return field;
    }

    private TextView text(String str, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(str);
        view.setTextColor(color);
        view.setTextSize(sp);
        view.setLineSpacing(dp(3), 1f);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14);
        btn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        btn.setTextColor(primary ? 0xFF051525 : WHITE);
        GradientDrawable bg = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            primary ? new int[]{0xFF26D8F7, 0xFF45A4FF} : new int[]{0xFF203D59, 0xFF1A304A});
        bg.setCornerRadius(dp(13));
        btn.setBackground(bg);
        btn.setPadding(dp(12), dp(10), dp(12), dp(10));
        btn.setMinHeight(dp(53));
        return btn;
    }

    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}
