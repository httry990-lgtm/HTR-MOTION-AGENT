package com.htr.motionagent;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/**
 * New one-page mobile home. The legacy editor remains accessible from Settings.
 * Claims are deliberately limited: Gemini produces a plan; it does not yet control
 * Alight Motion through a live visual feedback loop.
 */
public class SimpleActivity extends Activity {
    private static final int BG = 0xFF07111F;
    private static final int PANEL = 0xFF12243A;
    private static final int CYAN = 0xFF34D4F2;
    private static final int TEXT = 0xFFF1F7FF;
    private static final int MUTED = 0xFFA7BED3;
    private static final int PICK = 67;
    private static final int PICK_SCREENSHOT = 68;

    private final ArrayList<HtrCloud.Media> files = new ArrayList<>();
    private HtrCloud.Session session;
    private EditText prompt;
    private TextView status, uploadLabel, accountLabel;
    private Button generate, runSample, accountButton;
    private volatile boolean busy;
    private List<Plan.Step> reviewedPlan;

    @Override public void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        showHome();
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setLineSpacing(dp(3), 1.03f);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    private GradientDrawable bg(int color, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }
    private Button button(String label, boolean main) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(main ? 0xFF042133 : TEXT);
        if (main) {
            b.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF2CD9EF, 0xFF4A9FF6}) {{
                    setCornerRadius(dp(14));
                }});
        } else b.setBackground(bg(0xFF223C58, 0, 14));
        b.setMinHeight(dp(56));
        return b;
    }
    private void add(LinearLayout parent, View child, int marginTop) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(marginTop);
        parent.addView(child, params);
    }
    private EditText input(String hint, boolean password) {
        EditText field = new EditText(this);
        field.setTextColor(TEXT);
        field.setHintTextColor(0xFF6887A4);
        field.setHint(hint);
        field.setTextSize(15);
        field.setPadding(dp(15), dp(12), dp(15), dp(12));
        field.setBackground(bg(0xFF09192B, 0xFF2C506C, 12));
        field.setSingleLine(true);
        field.setInputType(password
            ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
            : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        return field;
    }
    private LinearLayout panel() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(18), dp(18), dp(18));
        l.setBackground(bg(PANEL, 0xFF24415F, 22));
        return l;
    }

    private void showHome() {
        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setBackgroundColor(BG);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        screen.setPadding(dp(18), dp(25), dp(18), dp(36));
        scroller.addView(screen);
        TextView brand = text("H T R    /    A I   M O T I O N", 12, CYAN, true);
        add(screen, brand, 0);
        add(screen, text("صمّم فكرتك بسهولة", 28, TEXT, true), 9);
        add(screen, text("فكرتك + ملفاتك + لقطة شاشة اختيارية، ويحضر Gemini تصور التصميم بخطوة واحدة.", 14, MUTED, false), 9);

        LinearLayout editor = panel();
        add(editor, text("فكرة التصميم", 16, TEXT, true), 0);
        prompt = new EditText(this);
        prompt.setTextSize(17);
        prompt.setTextColor(TEXT);
        prompt.setHintTextColor(0xFF7895AB);
        prompt.setHint("مثال: إعلان ZEUS TOP-UP عمودي 9:16، خلفية كحلية، نص واضح، تحريك ناعم...");
        prompt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        prompt.setGravity(Gravity.TOP);
        prompt.setPadding(dp(14), dp(14), dp(14), dp(14));
        prompt.setMinHeight(dp(150));
        prompt.setBackground(bg(0xFF09192B, 0xFF2C506C, 16));
        prompt.setText(getPreferences(0).getString("simple_prompt", ""));
        add(editor, prompt, 12);
        Button attach = button("＋  إضافة صورة / فيديو / موسيقى", false);
        attach.setOnClickListener(v -> selectFile());
        add(editor, attach, 14);
        Button screenshot = button("▣  إضافة لقطة من شاشة Alight Motion", false);
        screenshot.setOnClickListener(v -> selectScreenshot());
        add(editor, screenshot, 9);
        add(editor, text("لتوضيح وضع المحرر: افتح Alight Motion، التقط صورة للشاشة بنفسك، ثم اخترها هنا. لا يتم تصوير الشاشة تلقائيًا.", 12, MUTED, false), 8);
        uploadLabel = text("", 12, MUTED, false);
        add(editor, uploadLabel, 8);
        Button clearFiles = button("مسح المرفقات", false);
        clearFiles.setOnClickListener(v -> { files.clear(); refreshUploads(); });
        add(editor, clearFiles, 7);
        add(screen, editor, 21);
        refreshUploads();

        LinearLayout accountPanel = panel();
        accountPanel.addView(text("الحساب والاتصال", 15, TEXT, true));
        accountLabel = text(session == null ? "غير متصل • سجل الدخول مرة واحدة لكل تشغيل" : "تم الاتصال بحسابك", 12, session == null ? MUTED : CYAN, false);
        add(accountPanel, accountLabel, 7);
        accountButton = button(session == null ? "تسجيل الدخول" : "تبديل الحساب", false);
        accountButton.setOnClickListener(v -> showLoginDialog());
        add(accountPanel, accountButton, 9);
        Button access = button("إذن التحكم في Alight Motion", false);
        access.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        add(accountPanel, access, 8);
        add(screen, accountPanel, 15);

        generate = button("✦  حضّر فكرة التصميم", true);
        generate.setOnClickListener(v -> generate());
        add(screen, generate, 20);
        status = text("جاهز. لا يبدأ التحكم بالهاتف إلا بعد موافقتك.", 13, MUTED, false);
        add(screen, status, 12);

        runSample = button("▶  تجربة خطوات التصميم داخل Alight Motion", false);
        runSample.setVisibility(reviewedPlan == null ? View.GONE : View.VISIBLE);
        runSample.setOnClickListener(v -> startReviewedPlan());
        add(screen, runSample, 16);

        add(screen, text("الصور والموسيقى تُرفع بموافقتك إلى Supabase ثم Gemini. لقطات شاشة Android التلقائية والتحكم البصري المستقل غير مفعّلين.", 12, 0xFF829AAE, false), 18);
        Button advanced = button("أدوات متقدمة (اختياري)", false);
        advanced.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
        add(screen, advanced, 14);
        setContentView(scroller);
    }

    private void refreshUploads() {
        if (uploadLabel == null) return;
        StringBuilder x = new StringBuilder(files.size() + " من 3 ملفات (6 MiB لكل ملف)");
        for (HtrCloud.Media file : files) x.append("\n• ").append(file.name);
        uploadLabel.setText(x.toString());
    }
    private void selectFile() {
        if (files.size() >= 3) {
            Toast.makeText(this, "الحد الأقصى 3 ملفات. امسح أحدها.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES,
            new String[]{"image/jpeg","image/png","image/webp","video/mp4","audio/mpeg","audio/wav"});
        startActivityForResult(picker, PICK);
    }
    private void selectScreenshot() {
        if (files.size() >= 3) {
            Toast.makeText(this, "الحد الأقصى 3 مرفقات.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("image/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES,
            new String[]{"image/jpeg", "image/png", "image/webp"});
        startActivityForResult(picker, PICK_SCREENSHOT);
    }

    @Override protected void onActivityResult(int rc, int code, Intent data) {
        super.onActivityResult(rc, code, data);
        if ((rc != PICK && rc != PICK_SCREENSHOT) || code != RESULT_OK ||
            data == null || data.getData() == null) return;
        try {
            HtrCloud.Media item = HtrCloud.inspect(this, data.getData());
            if (rc == PICK_SCREENSHOT && !item.mimeType.startsWith("image/"))
                throw new IllegalArgumentException("اختر لقطة شاشة PNG أو JPG أو WebP.");
            long total = Math.max(0, item.bytes);
            for (HtrCloud.Media existing : files) {
                if (existing.uri.equals(item.uri)) throw new IllegalArgumentException("الملف مضاف مسبقًا.");
                total += Math.max(0, existing.bytes);
            }
            if (total > HtrCloud.MAX_REQUEST_BYTES) throw new IllegalArgumentException("مجموع الملفات تجاوز 8 MiB.");
            files.add(item);
            refreshUploads();
        } catch (Exception e) { alert("تعذر إضافة الملف", e.getMessage()); }
    }
    private void alert(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title)
            .setMessage(message).setPositiveButton("حسنًا", null).show();
    }
    private void showLoginDialog() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(10), dp(18), dp(4));
        EditText email = input("البريد الإلكتروني", false);
        email.setText(getPreferences(0).getString("cloud_email", ""));
        add(content, email, 10);
        EditText password = input("كلمة المرور", true);
        add(content, password, 12);
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("الدخول الآمن إلى HTR")
            .setView(content)
            .setPositiveButton("دخول", null)
            .setNeutralButton("إنشاء حساب", null)
            .setNegativeButton("إلغاء", null)
            .create();
        dialog.setOnShowListener(unused -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                login(email.getText().toString(), password.getText().toString(), false, dialog);
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                login(email.getText().toString(), password.getText().toString(), true, dialog);
            });
        });
        dialog.show();
    }

    private void login(String email, String password, boolean register, AlertDialog dialog) {
        if (busy) return;
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() || password.length() < 6) {
            alert("تحقق من البيانات", "أدخل بريدًا صحيحًا وكلمة مرور من 6 أحرف على الأقل.");
            return;
        }
        busy = true;
        new Thread(() -> {
            try {
                HtrCloud.Session s = HtrCloud.authenticate(email.trim(), password, register);
                runOnUiThread(() -> {
                    session = s; busy = false; dialog.dismiss();
                    getPreferences(0).edit().putString("cloud_email", email.trim()).apply();
                    accountLabel.setText("متصل — حسابك جاهز");
                    accountLabel.setTextColor(CYAN);
                    if (accountButton != null) accountButton.setText("تبديل الحساب");
                    status.setText("تم تسجيل الدخول. اكتب فكرتك واضغط حضّر التصميم.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {busy=false; alert("تعذر الدخول", e.getMessage());});
            }
        }).start();
    }

    private void generate() {
        if (busy) return;
        if (session == null) {showLoginDialog(); return;}
        String idea = prompt.getText().toString().trim();
        if (idea.length() < 10 || idea.length() > 4000) {
            prompt.setError("اكتب وصفًا من 10 إلى 4000 حرف");
            return;
        }
        final ArrayList<HtrCloud.Media> media = new ArrayList<>(files);
        new AlertDialog.Builder(this)
            .setTitle("تحليل الفكرة؟")
            .setMessage("سيُرسل وصفك و" + media.size() +
                " من الملفات المرفقة إلى Gemini عبر Supabase. هذا يستهلك من الحصة المجانية المحدودة. الملفات تُرسل إلى Google وقد تُستخدم لتحسين خدماتها ضمن الشروط المجانية.")
            .setPositiveButton("ابدأ التحليل", (d, w) -> doGenerate(idea, media))
            .setNegativeButton("إلغاء", null).show();
    }
    private void doGenerate(String idea, ArrayList<HtrCloud.Media> media) {
        busy = true;
        generate.setEnabled(false);
        status.setText("Gemini يحلل الفكرة... انتظر قليلًا");
        getPreferences(0).edit().putString("simple_prompt", idea).apply();
        new Thread(() -> {
            try {
                HtrCloud.PlanResult reply = HtrCloud.requestPlan(this, session, idea, media);
                List<Plan.Step> steps = reply.count > 0 ?
                    Plan.parse(reply.jsonSteps) : new ArrayList<>();
                runOnUiThread(() -> {
                    busy = false;
                    generate.setEnabled(true);
                    reviewedPlan = steps.isEmpty() ? null : steps;
                    if (steps.isEmpty()) {
                        status.setText("اكتمل تحليل الفكرة. لا توجد ضغطات آمنة للتنفيذ بعد.");
                        runSample.setVisibility(View.GONE);
                    } else {
                        status.setText("تم تحليل الفكرة وتجهيز " + steps.size() + " خطوات تجريبية للمراجعة.");
                        runSample.setVisibility(View.VISIBLE);
                    }
                    new AlertDialog.Builder(this)
                        .setTitle("اكتمل تحليل فكرتك")
                        .setMessage(reply.summary +
                            "\n\nلا يبدأ التحكم داخل Alight Motion تلقائيًا.")
                        .setPositiveButton("حسنًا", null)
                        .setNeutralButton("عرض التفاصيل", (dialog, which) -> {
                            new AlertDialog.Builder(this)
                                .setTitle("تفاصيل التصميم المقترح")
                                .setMessage(reply.notes + (steps.isEmpty()
                                    ? "\n\nللقرارات الدقيقة أرفق لقطة من شاشة المحرر."
                                    : "\n\nتحتاج خطوات اللمس إلى مراجعة قبل التشغيل."))
                                .setPositiveButton("حسنًا", null).show();
                        }).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    busy = false; generate.setEnabled(true);
                    status.setText("لم يكتمل التحليل: " + e.getMessage());
                });
            }
        }).start();
    }
    private void startReviewedPlan() {
        if (reviewedPlan == null || reviewedPlan.isEmpty()) return;
        if (AgentService.instance == null) {
            new AlertDialog.Builder(this)
                .setTitle("إذن التحكم غير مفعّل")
                .setMessage("فعّل HTR من إعدادات إمكانية الوصول أولًا.")
                .setPositiveButton("فتح الإعدادات", (d, w) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("إلغاء", null).show();
            return;
        }
        // Never let the model run a 24-step script without feedback.
        // Restrict to a short user-observed trial; stop at most after 3 actions.
        ArrayList<Plan.Step> preview = new ArrayList<>();
        int actions = 0;
        for (Plan.Step step : reviewedPlan) {
            if (actions >= 3) break;
            preview.add(step);
            if (!"wait".equals(step.type)) actions++;
        }
        new AlertDialog.Builder(this)
            .setTitle("تجربة محدودة — لا تنفيذ كامل")
            .setMessage("سنجرب أول " + actions + " إجراءات فقط داخل Alight Motion. لن نصدر أو نحذف شيئًا عمدًا. ستنتقل إلى التطبيق عبر التطبيقات الحديثة وتضغط ▶ تشغيل HTR العائم. أوقف فورًا عند أي خطوة غير مناسبة.")
            .setPositiveButton("تجهيز التجربة", (d, w) -> {
                AgentService.instance.armPlan(preview);
                status.setText("جاهز. افتح Alight Motion من التطبيقات الحديثة واضغط ▶ تشغيل HTR.");
            })
            .setNegativeButton("إلغاء", null).show();
    }

    @Override protected void onPause() {
        super.onPause();
        if (prompt != null) getPreferences(0).edit()
            .putString("simple_prompt", prompt.getText().toString()).apply();
    }
    @Override protected void onResume() {
        super.onResume();
        if (status != null && AgentService.instance != null) {
            String agentStatus = getSharedPreferences("agent", MODE_PRIVATE).getString("status", "");
            if (agentStatus.startsWith("تم") || agentStatus.startsWith("أُوقف"))
                status.setText(agentStatus);
        }
    }
}
