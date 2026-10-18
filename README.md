# HTR Motion Agent (Android MVP)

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
5. Preview and explicitly approve the step count. The app launches Alight Motion and performs the limited plan. Touch **■ إيقاف HTR** to stop immediately.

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
