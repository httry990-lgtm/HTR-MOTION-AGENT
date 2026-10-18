// HTR AI Motion: authenticated, bounded, fail-closed Gemini planner.
// Deploy only after verifying BOTH Supabase + Gemini projects are on free plans,
// Gemini billing is not linked, and no paid services are enabled.
// The service NEVER controls Android directly. Plans require confirmation on the phone.
import { withSupabase } from "npm:@supabase/server@1";

type Action = { type: string; [key: string]: unknown };
type Input = { description?: unknown; media_paths?: unknown };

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

// Gemini structured outputs enforce a *shape*, never a guarantee that UI actions are safe.
const PLAN_JSON_SCHEMA = {
  type: "object",
  properties: {
    summary: { type: "string", description: "ملخص التصميم بالعربية مع عناصر الألوان والخطوط والحركة" },
    notes: { type: "string", description: "تسلسل المشاهد والطبقات المقترحة وما يلزم رؤيته على الشاشة قبل التحكم" },
    requires_review: { type: "boolean" },
    steps: {
      type: "array", maxItems: 12,
      description: "قائمة قصيرة لإجراءات مؤكدة فقط. إذا لم تتوفر لقطة للشاشة الحالية فاتركها فارغة.",
      items: {
        anyOf: [
          { type: "object", properties: { type: { type: "string", enum: ["wait"] },
            ms: { type: "integer", minimum: 100, maximum: 10000 } }, required: ["type", "ms"] },
          { type: "object", properties: { type: { type: "string", enum: ["tapText"] },
            text: { type: "string" } }, required: ["type", "text"] },
          { type: "object", properties: { type: { type: "string", enum: ["inputText"] },
            text: { type: "string" } }, required: ["type", "text"] },
          { type: "object", properties: { type: { type: "string", enum: ["tap"] },
            x: { type: "number", minimum: 0, maximum: 1 },
            y: { type: "number", minimum: 0, maximum: 1 } }, required: ["type", "x", "y"] },
          { type: "object", properties: { type: { type: "string", enum: ["swipe"] },
            x1: { type: "number", minimum: 0, maximum: 1 },
            y1: { type: "number", minimum: 0, maximum: 1 },
            x2: { type: "number", minimum: 0, maximum: 1 },
            y2: { type: "number", minimum: 0, maximum: 1 },
            duration: { type: "integer", minimum: 100, maximum: 1500 } },
            required: ["type", "x1", "y1", "x2", "y2", "duration"] },
          { type: "object", properties: { type: { type: "string", enum: ["back"] } },
            required: ["type"] }
        ]
      }
    }
  },
  required: ["summary", "notes", "requires_review", "steps"]
} as const;

const SYSTEM = [
  "أنت مخطط تصميم HTR AI MOTION لتطبيق Alight Motion على Android.",
  "اكتب JSON فقط بالشكل {summary:string,notes:string,requires_review:boolean,steps:[]}.",
  "لا تدّع أنك ترى شاشة الهاتف الحية؛ الملفات المرجعية ليست صورة الشاشة الحالية.",
  "إذا لم تكن متأكدًا من الزر أو الإحداثيات فأرجع steps=[] مع تعليمات في notes.",
  "لا تختلق إحداثيات للشاشات غير المعروفة؛ قم بعمل خطوات محافظة وواضحة فقط.",
  "المطلوب أولاً ملخص إبداعي مفصل للمشاهد والتوقيت والألوان في notes.",
  "في وضع الوصف وحده لا ترى شاشة Alight Motion الحالية، لذلك يجب إرجاع steps=[] عادةً.",
  "إذا لم توجد أزرار مرئية مؤكدة، لا تولّد أوامر لمس تقديرية.",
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
    if (length > 24000) return error(413, "REQUEST_TOO_LARGE");
    let payload: Input;
    try {
      const raw = await req.text();
      if (raw.length > 16000) return error(413, "REQUEST_TOO_LARGE");
      payload = JSON.parse(raw);
    } catch { return error(400, "BAD_JSON"); }
    if (!payload || typeof payload !== "object") return error(400, "BAD_INPUT");
    const description = payload.description;
    if (typeof description !== "string" || description.trim().length < 10 ||
        description.length > 4000) return error(400, "DESCRIPTION_10_TO_4000_CHARS");

    const media = payload.media_paths ?? [];
    if (!Array.isArray(media) || media.length > 3 ||
        !media.every((p) => typeof p === "string" &&
          p.startsWith(uid + "/") &&
          /^[0-9a-f-]{36}\/[-a-zA-Z0-9_.]{1,100}$/.test(p))) {
      return error(400, "INVALID_MEDIA_PATHS");
    }

    // Private RLS-scoped downloads: another user's files are inaccessible.
    const parts: Array<Record<string, unknown>> = [{ text: description }];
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
          systemInstruction: { parts: [{ text: SYSTEM }] },
          contents: [{ role: "user", parts }],
          generationConfig: {
            responseMimeType: "application/json",
            responseJsonSchema: PLAN_JSON_SCHEMA,
            maxOutputTokens: 2304,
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
    if (typeof obj.summary !== "string" || typeof obj.notes !== "string") {
      console.warn("HTR Gemini response missing summary/notes", { model: MODEL });
      return error(502, "INVALID_PLAN");
    }
    // Never interpret malformed actions as gestures, and never fabricate safe steps.
    const validSteps = steps ?? [];
    const rejectedPlan = steps === null;
    const screenUnknown = true;
    const safeNotes = (obj.notes + (rejectedPlan
      ? "\n\nتم استبعاد خطوات لمس غير مطابقة للأوامر المدعومة؛ لم يبدأ أي تنفيذ." : "")
      + (screenUnknown
        ? "\n\nلا يستطيع المخطط تأكيد مواضع الأزرار دون مشاهدة الشاشة الفعلية." : "")
    ).slice(0, 2200);
    return Response.json({
      ok: true,
      model: MODEL,
      summary: obj.summary.slice(0, 1200),
      notes: safeNotes,
      requires_review: true,
      // With no live screen capture, NEVER send coordinate guesses to Android.
      steps: [],
      execution_ready: false,
      automatic_execution: false,
      warning: "هذه خطة إبداعية؛ لا تشغّل خطوات لمس غير مؤكدة بلا مراجعة الشاشة."
    });
  })
};
