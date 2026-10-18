# HTR AI Motion Agent (Android MVP v0.3)

An Android application for **user-supervised** interaction with Alight Motion. It uses Android's Accessibility Service, activated manually by the phone owner. An always-visible red **Stop** button is shown during execution whenever the system permits accessibility overlays.

**Current scope:** open Alight Motion, wait, tap an accessible label, tap normalized coordinates, swipe, go back and set text in a focused, non-password field. All action steps run locally. Foreground checks limit actions to Alight Motion (`com.alightcreative.motion`). No hidden screen recording, networking or API keys.

**Not yet implemented:** autonomous AI design generation, visual screenshot understanding, guaranteed compatibility with every Alight Motion release or localization, exporting finished videos, cloud agent orchestration. The design brief is stored as a local note only; it does not magically become an executable design.

## Build and download APK

1. Open the repository's **Actions** tab.
2. Open **Build Android APK** (starts on push to main, or choose **Run workflow**).
3. After a successful run, download the artifact **HTR-MOTION-AGENT-debug-apk**.
4. Extract the artifact ZIP and install `app-debug.apk` on your own phone. This is a development/debug-signed build.

Requirements: Android 8.0+, Alight Motion installed, manual Accessibility Service consent.

## Quick start

1. Install the debug APK.
2. Open HTR Motion Agent, tap **تفعيل التحكم من إمكانية الوصول** and explicitly enable its accessibility service.
3. Enter actions using Arabic lines:
   - `انتظر 1800`
   - `اضغط على +`
   - `اكتب مرحباً`
   - `رجوع`
4. Or use a JSON plan for precise coordinates (0..1 of screen width/height):
   ```json
   {"steps":[{"type":"wait","ms":1800},{"type":"tap","x":0.5,"y":0.85},{"type":"swipe","x1":0.8,"y1":0.5,"x2":0.2,"y2":0.5,"duration":450}]}
   ```
5. For a fresh project, use the launch option.
6. To keep the current project or editor state, select **تجهيز التنفيذ داخل المشروع المفتوح**. The app **does not relaunch** Alight Motion.
7. Switch to Alight Motion using Android Recent Apps and return to the exact edit screen. Tap the floating **▶ تشغيل HTR** button to start the armed plan. Tap **■ إيقاف HTR** to cancel.
8. When editing text, the keyboard may come and go during app switching; if a text-edit field is not exposed via Android Accessibility, input will stop with an error. The automation does not force text into unsupported widgets.

**Important behavior change in v0.2:** launching an app by its launcher intent may show its home page even if an editor is open. Use the new existing-project mode to avoid that reset. When using the new mode, the Accessibility Service only starts actions after you press the floating play button inside Alight Motion.

**Important:** coordinates and element labels are UI-dependent. Start with a harmless test and inspect what the app does. Do not run recipes received from untrusted parties. No Accessibility Service can guarantee flawless interaction with every interface.

## Architecture

- `MainActivity.java`: dark RTL configuration interface, user consent, launch logic.
- `Plan.java`: strict bounded action plan validation.
- `AgentService.java`: scoped gestures, optional accessible-node tapping and stop overlay.
- `.github/workflows/android-apk.yml`: GitHub Actions debug APK build, no repository secrets.

## Privacy and safeguards

- No `INTERNET` permission.
- No screenshots, media projection or data transfer.
- Accessibility must be turned on explicitly in system Settings; the agent cannot grant itself permission.
- No action dispatch when the active application is not Alight Motion.
- Max 40 steps, bounded waits/durations and normalized touch coordinates.
- Immediate visible stop control (overlay, plus the button in the activity).

For a future AI phase, introduce a **separate authenticated server-side planner** that returns a validated action plan, with visual feedback and explicit user authorization; never embed provider secrets in the Android application.

## v0.3 Gemini Bridge web planning (no Android API endpoint)

- The **فتح مخطط HTR Gemini Bridge** button opens the existing secured /motion page in a browser. Authentication and file upload happen on that website, not inside the APK.
- **نسخ وصف التصميم وتعليمات خطة التنفيذ** copies the local description plus the HTR JSON action schema to the clipboard. Paste it into the planner as a request for an action plan.
- Copy the resulting JSON from the website. Tap **استيراد خطة Gemini من الحافظة** in HTR. The plan is parsed and bounded, and a separate confirmation is required to import.
- The app executes only after a second approval and then only inside Alight Motion. The existing-editor mode has an additional floating Start button.
- No native media upload, no Android-to-Gemini background requests, no claim of full autonomous AI editing. The server hasn't exposed a documented Android-authenticated direct API endpoint.
- No Android INTERNET permission and no Gemini API key in the APK. The site owner must keep the server on the free tier without enabled billing. The 2/min, 10/day, 100-total limits are reported by the Sites project and have not been exhaustively verified from Android.
- To deliver native automation in a future release, the server needs an authenticated, documented endpoint with scoped user tokens, strict quotas and secure upload semantics, plus iterative screen feedback from Android.
