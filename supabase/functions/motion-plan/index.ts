// HTR AI Motion: authenticated, bounded, fail-closed Gemini planner.
// Deploy only after verifying BOTH Supabase + Gemini projects are on free plans,
// Gemini billing is not linked, and no paid services are enabled.
// The service NEVER controls Android directly. Plans require confirmation on the phone.
import { withSupabase } from "npm:@supabase/server@1";

type Action = { type: string; [key: string]: unknown };
type Input = {
  description?: unknown;
  media_paths?: unknown;
  mode?: unknown;
  screenshot_jpeg?: unknown;
  history?: unknown;
};

const BUCKET = "htr-references";
// The former 2.5 Flash model is access-limited for newly created Google projects.
// 3.5 Flash-Lite explicitly offers free-tier text/image/video/audio input.
const MODEL = "gemini-3.5-flash-lite";
const MODEL_API =
  "https://generativelanguage.googleapis.com/v1beta/models/" +
  MODEL + ":generateContent";
const MIME = new Set([
  "image/jpeg", "image/png", "image/webp", "video/mp4",
  "audio/mpeg", "audio/wav"
]);
const FILE_ENDINGS: Record<string, string[]> = {
  "image/jpeg": [".jpg", ".jpeg"],
  "image/png": [".png"],
  "image/webp": [".webp"],
  "video/mp4": [".mp4"],
  "audio/mpeg": [".mp3"],
  "audio/wav": [".wav"]
};

function error(status: number, code: string, details?: Record<string, string | number>) {
  // Do not return or log API key, provider's raw body, user prompt, or media content.
  return Response.json({ ok: false, error: code, ...(details ?? {}) }, { status });
}
function fractional(v: unknown): boolean {
  return typeof v === "number" && Number.isFinite(v) && v >= 0 && v <= 1;
}
function validateActions(input: unknown): Action[] | null {
  if (!Array.isArray(input) || input.length > 40) return null;
  const output: Action[] = [];
  for (const raw of input) {
    if (!raw || typeof raw !== "object" || Array.isArray(raw)) return null;
    const s = raw as Record<string, unknown>;
    switch (s.type) {
      case "wait":
        if (typeof s.ms !== "number" || !Number.isInteger(s.ms) || s.ms < 100 || s.ms > 10000) return null;
        output.push({ type: "wait", ms: s.ms });
        break;
      case "tapText":
      case "inputText":
        if (typeof s.text !== "string" || s.text.trim().length < 1 || s.text.length > 250) return null;
        output.push({ type: s.type, text: s.text });
        break;
      case "tap":
        if (!fractional(s.x) || !fractional(s.y)) return null;
        output.push({ type: "tap", x: s.x, y: s.y });
        break;
      case "swipe":
        if (![s.x1, s.y1, s.x2, s.y2].every(fractional) ||
            typeof s.duration !== "number" || !Number.isInteger(s.duration) || s.duration < 100 || s.duration > 1500) return null;
        output.push({ type: "swipe", x1: s.x1, y1: s.y1, x2: s.x2, y2: s.y2, duration: s.duration });
        break;
      case "back":
        output.push({ type: "back" });
        break;
      default:
        return null;
    }
  }
  return output;
}

function toBase64(bytes: Uint8Array): string {
  // Chunk conversion avoids giant spread arguments on Android/cloud memory.
  const chunk = 8192;
  let binary = "";
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunk));
  }
  return btoa(binary);
}

const SYSTEM_VISUAL = [
  "أنت وكيل HTR للتعامل مع شاشة Alight Motion الظاهرة في الصورة المرفقة فقط.",
  "أعد JSON فقط: {summary:string,notes:string,confidence:number,done:boolean,steps:[]}.",
  "قيّم الشاشة المرئية الحالية واختر خطوة صغيرة واحدة فقط (بالضبط عنصر واحد في steps) أو أعد [] إذا لم تتأكد.",
  "إذا اكتمل المطلوب أعد done=true وsteps=[] ولا تدّع نجاحًا لم يظهر بالشاشة.",
  "التزم بحقل الوصف الأساسي، ولا تغيّر حسابات أو إعدادات أمنية أو تشتري خدمات أو تحذف مشاريع.",
  "لا تختلق الإحداثيات. tap(x,y) وswipe(...): الإحداثيات نسب من أبعاد الصورة الحالية 0..1.",
  "اختر tapText فقط إذا ظهر نص العنصر واضحًا وقابلًا للضغط. استخدم tap للأيقونات الرسومية.",
  "استخدم inputText فقط إذا كان مربع تحرير النص موجودًا بوضوح. لا تتعامل مع حقول كلمات المرور.",
  "أنواع الخطوة: tap, tapText, inputText, swipe, back, wait؛ لا تتجاوز خطوة واحدة.",
  "إذا كانت الشاشة غير متوافقة أو بها لوحة إعدادات دفع أو بيانات شخصية، أعد steps=[]",
  "إذا كنت غير متأكد فأعد steps=[] وconfidence=0، واشرح في notes لماذا يجب التوقف.",
  "لا تستخدم back إلا عند الضرورة دون مغادرة مشروع قائم، ولا تستخدم تصدير قبل التحقق من التصميم.",
  "لا تعتمد على نتائج قديمة؛ استند إلى الصورة الحالية وحدها. استخدم سجل الخطوات لتجنب الدوران."
].join("\n");

const SYSTEM = [
  "أنت مخطط تصميم HTR AI MOTION لتطبيق Alight Motion على Android.",
  "اكتب JSON فقط بالشكل {summary:string,notes:string,requires_review:boolean,steps:[]}.",
  "لا تدّع أنك ترى شاشة الهاتف الحية؛ الملفات المرجعية ليست صورة الشاشة الحالية.",
  "إذا لم تكن متأكدًا من الزر أو الإحداثيات فأرجع steps=[] مع تعليمات في notes.",
  "لا تختلق إحداثيات للشاشات غير المعروفة؛ قم بعمل خطوات محافظة وواضحة فقط.",
  "الأنواع المسموحة: wait(ms 100..10000), tap(x,y 0..1), swipe(x1,y1,x2,y2,duration 100..1500),",
  "tapText(text), inputText(text), back. لا تتجاوز 40 خطوة.",
  "لا تنفذ أي ضغط على حساب أو إعدادات أمنية أو عمليات شراء.",
  "لا تطلب ميزات مدفوعة. اجعل النتائج تجريبية وقابلة لمراجعة المستخدم."
].join("\n");

export default {
  fetch: withSupabase({ auth: "user" }, async (req, ctx) => {
    if (req.method !== "POST") return error(405, "POST_ONLY");
    // The admin explicitly verifies the Free Tier and sets this flag.
    // It is a deployment guard, NOT a programmatic proof of Google's billing tier.
    if (Deno.env.get("HTR_FREE_TIER_CONFIRMED") !== "yes")
      return error(503, "FREE_TIER_NOT_CONFIRMED");
    const geminiKey = Deno.env.get("GEMINI_API_KEY");
    if (!geminiKey) return error(503, "GEMINI_KEY_MISSING");

    const uid = ctx.userClaims?.id;
    if (typeof uid !== "string" || !/^[0-9a-f-]{36}$/.test(uid))
      return error(401, "AUTH_REQUIRED");

    const length = Number(req.headers.get("content-length") ?? "0");
    if (length > 760000) return error(413, "REQUEST_TOO_LARGE");
    let payload: Input;
    try {
      const raw = await req.text();
      if (raw.length > 740000) return error(413, "REQUEST_TOO_LARGE");
      payload = JSON.parse(raw);
    } catch { return error(400, "BAD_JSON"); }
    if (!payload || typeof payload !== "object") return error(400, "BAD_INPUT");
    const description = payload.description;
    const visual = payload.mode === "visual_step";
    if (payload.mode != null && payload.mode !== "visual_step")
      return error(400, "INVALID_MODE");
    if (typeof description !== "string" || description.trim().length < 10 ||
        description.length > 4000) return error(400, "DESCRIPTION_10_TO_4000_CHARS");
    if (visual) {
      if (typeof payload.screenshot_jpeg !== "string" ||
          payload.screenshot_jpeg.length < 300 ||
          payload.screenshot_jpeg.length > 700000 ||
          !/^[A-Za-z0-9+/]+={0,2}$/.test(payload.screenshot_jpeg)) {
        return error(400, "SCREENSHOT_REQUIRED");
      }
      if (!Array.isArray(payload.history) || payload.history.length > 5 ||
          !payload.history.every((item) => typeof item === "string" &&
            item.length <= 240)) return error(400, "INVALID_HISTORY");
    }

    const media = payload.media_paths ?? [];
    if (!Array.isArray(media) || media.length > 3 ||
        !media.every((p) => typeof p === "string" &&
          p.startsWith(uid + "/") &&
          /^[0-9a-f-]{36}\/[-a-zA-Z0-9_.]{1,100}$/.test(p))) {
      return error(400, "INVALID_MEDIA_PATHS");
    }

    // Private RLS-scoped downloads: another user's files are inaccessible.
    const parts: Array<Record<string, unknown>> = [{ text: description }];
    if (visual) {
      parts.push({
        text: "آخر الإجراءات: " + JSON.stringify(payload.history) +
          "\nالصورة التالية ملتقطة من Alight Motion بعد موافقة المستخدم."
      });
      parts.push({
        inlineData: {
          mimeType: "image/jpeg",
          data: payload.screenshot_jpeg
        }
      });
    }
    let totalBytes = 0;
    for (const path of media as string[]) {
      const { data: blob, error: downloadErr } =
        await ctx.supabase.storage.from(BUCKET).download(path);
      if (downloadErr || !blob) return error(400, "MEDIA_NOT_AVAILABLE");
      const mime = blob.type.split(";")[0].toLowerCase();
      if (!MIME.has(mime) ||
          !FILE_ENDINGS[mime].some(ext => path.toLowerCase().endsWith(ext)))
        return error(400, "MEDIA_TYPE_NOT_ALLOWED");
      const bytes = new Uint8Array(await blob.arrayBuffer());
      totalBytes += bytes.byteLength;
      if (bytes.byteLength > 6291456 || totalBytes > 8388608)
        return error(413, "MEDIA_TOO_LARGE_FOR_FIRST_VERSION");
      parts.push({ inlineData: { mimeType: mime, data: toBase64(bytes) } });
    }

    // Atomic global + per-user hard cap. No retry loops.
    const { data: allowed, error: quotaErr } =
      await ctx.supabaseAdmin.rpc("htr_motion_take_free_slot", { p_user_id: uid });
    if (quotaErr) return error(503, "QUOTA_BACKEND_UNAVAILABLE");
    if (allowed !== true) return error(429, "FREE_QUOTA_REACHED");

    const ac = new AbortController();
    const timeout = setTimeout(() => ac.abort(), 40000);
    let response: Response;
    try {
      response = await fetch(MODEL_API, {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": geminiKey },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: visual ? SYSTEM_VISUAL : SYSTEM }] },
          contents: [{ role: "user", parts }],
          generationConfig: {
            responseMimeType: "application/json",
            maxOutputTokens: visual ? 1100 : 3072,
            temperature: 0.15
          }
        }),
        signal: ac.signal
      });
    } catch {
      return error(502, "GEMINI_CONNECTION_FAILED");
    } finally {
      clearTimeout(timeout);
    }
    if (!response.ok) {
      // Never reflect arbitrary upstream error text. Keep only whitelisted status fields.
      let providerReason = "UNKNOWN";
      let providerStatus = "UNKNOWN";
      try {
        const data = await response.json();
        const upstream = data?.error;
        if (typeof upstream?.status === "string" &&
            /^[A-Z_]{1,48}$/.test(upstream.status)) providerStatus = upstream.status;
        const firstReason = upstream?.details?.find(
          (item: { reason?: unknown }) => typeof item?.reason === "string"
        )?.reason;
        if (typeof firstReason === "string" &&
            /^[A-Z_]{1,60}$/.test(firstReason)) providerReason = firstReason;
      } catch { /* Google may return an HTML or empty response. */ }
      console.warn("HTR provider rejected Gemini request", {
        httpStatus: response.status, providerStatus, providerReason,
        model: MODEL
      });
      if (response.status === 429 || providerStatus === "RESOURCE_EXHAUSTED")
        return error(429, "GEMINI_FREE_LIMIT_REACHED", { provider_status: response.status });
      if (response.status === 401 || providerReason === "API_KEY_INVALID")
        return error(502, "GEMINI_KEY_INVALID", { provider_status: response.status });
      if (response.status === 403 || providerStatus === "PERMISSION_DENIED")
        return error(502, "GEMINI_PERMISSION_DENIED", { provider_status: response.status });
      if (response.status === 404)
        return error(502, "GEMINI_MODEL_NOT_AVAILABLE", { provider_status: response.status });
      if (response.status === 400 && providerStatus === "FAILED_PRECONDITION")
        return error(502, "GEMINI_FREE_TIER_NOT_AVAILABLE", { provider_status: response.status });
      if (response.status === 400)
        return error(502, "GEMINI_BAD_REQUEST", { provider_status: response.status });
      return error(502, "GEMINI_PROVIDER_ERROR", {
        provider_status: response.status, provider_code: providerReason
      });
    }

    let modelResponse: unknown;
    try {
      const result = await response.json();
      const outputText = result.candidates?.[0]?.content?.parts
        ?.filter((v: { text?: unknown }) => typeof v.text === "string")
        ?.map((v: { text: string }) => v.text)?.join("\n");
      modelResponse = JSON.parse(outputText);
    } catch {
      console.warn("HTR Gemini JSON response could not be decoded", { model: MODEL });
      return error(502, "INVALID_GEMINI_OUTPUT");
    }
    if (!modelResponse || typeof modelResponse !== "object")
      return error(502, "INVALID_PLAN");
    const obj = modelResponse as Record<string, unknown>;
    const steps = validateActions(obj.steps);
    if (!steps || typeof obj.summary !== "string" || typeof obj.notes !== "string") {
      console.warn("HTR Gemini plan validation failed", { model: MODEL });
      return error(502, "INVALID_PLAN");
    }
    if (visual) {
      if (steps.length > 1 || typeof obj.done !== "boolean" ||
          typeof obj.confidence !== "number" ||
          !Number.isFinite(obj.confidence) ||
          obj.confidence < 0 || obj.confidence > 1)
        return error(502, "INVALID_VISUAL_DECISION");
      const safeStep = steps[0];
      if (safeStep && (safeStep.type === "tap" || safeStep.type === "swipe")) {
        const ys = safeStep.type === "tap"
          ? [Number(safeStep.y)] : [Number(safeStep.y1), Number(safeStep.y2)];
        if (ys.some(y => y < 0.025 || y > 0.975))
          return error(502, "UNSAFE_SCREEN_COORDINATES");
      }
      return Response.json({
        ok: true, mode: "visual_step", model: MODEL,
        summary: obj.summary.slice(0, 240),
        notes: obj.notes.slice(0, 450),
        confidence: obj.confidence,
        done: obj.done,
        steps: obj.confidence >= 0.70 && !obj.done ? steps : [],
        auto_execution_session: "requires_user_confirmed_accessibility_session"
      });
    }
    return Response.json({
      ok: true,
      model: MODEL,
      summary: obj.summary.slice(0, 1000),
      notes: obj.notes.slice(0, 1500),
      requires_review: true,
      steps,
      automatic_execution: false,
      warning: "راجع الخطة في الهاتف قبل تشغيلها. لا يوجد فهم حي للشاشة في هذه النسخة."
    });
  })
};
