# HTR AI Motion Agent

**An Arabic-first AI design assistant for Alight Motion on Android.**
**مساعد تصميم بالذكاء الاصطناعي لتطبيق Alight Motion، بواجهة عربية أولاً.**

[![Build Android APK](https://github.com/httry990-lgtm/HTR-MOTION-AGENT/actions/workflows/android-apk.yml/badge.svg)](https://github.com/httry990-lgtm/HTR-MOTION-AGENT/actions/workflows/android-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Mobile motion designers in the Arab world have almost no AI tools that speak their language. HTR AI Motion Agent lets a creator write a design brief in Arabic, attach reference images, video or audio (including a screenshot of their Alight Motion project), and get a clear creative plan from Gemini. An optional, user-supervised Accessibility mode can run small, confirmed actions inside Alight Motion, with an always-visible stop button.

> **Status: early (v0.8).** Build-validated in CI; full on-device end-to-end testing is still in progress. See [What works today](#what-works-today) before relying on it.

## What works today

- One-page Arabic (RTL) interface: write a brief, attach up to 3 reference files, get a summary with detailed notes on demand.
- Secure analysis through a Supabase Edge Function that calls Gemini **server-side**. No AI provider key is ever shipped in the APK.
- Email/password sign-in (Supabase Auth). Credentials and session tokens are never sent to Gemini.
- Manually selected screenshots of Alight Motion as references, uploaded only after the user confirms.
- Advanced tools: a bounded action-plan runner (tap, swipe, wait, type, back) through Android Accessibility, limited to Alight Motion, max 40 steps, with a floating stop control.

## Not implemented yet

- Automatic screen capture or visual verification of Alight Motion.
- Fully autonomous design editing or video export.
- Guaranteed compatibility with every Alight Motion version or language.

## Architecture

```
Android app (Java)                Supabase (free tier)              Google
┌──────────────────┐  JWT + HTTPS ┌──────────────────────────┐      ┌────────┐
│ SimpleActivity   │─────────────▶│ Edge Function motion-plan│─────▶│ Gemini │
│ HtrCloud (auth,  │              │ - verify_jwt = true      │      └────────┘
│   uploads)       │              │ - per-user rate limits   │
│ Plan (validator) │              │ Private Storage + RLS    │
│ AgentService     │              └──────────────────────────┘
│ (Accessibility)  │
└──────────────────┘
```

| Path | Purpose |
|---|---|
| `app/src/main/java/com/htr/motionagent/SimpleActivity.java` | Simplified Arabic UI (brief, references, results) |
| `app/src/main/java/com/htr/motionagent/HtrCloud.java` | Supabase auth, uploads and planner calls |
| `app/src/main/java/com/htr/motionagent/Plan.java` | Strict, bounded action-plan validation |
| `app/src/main/java/com/htr/motionagent/AgentService.java` | Scoped Accessibility gestures and stop overlay |
| `app/src/main/java/com/htr/motionagent/MainActivity.java` | Advanced/technical tools |
| `supabase/functions/motion-plan/index.ts` | Server-side Gemini planner |
| `supabase/migrations/` | Database, quotas, storage bucket and RLS policies |
| `docs/` | Backend setup guide (Arabic) and per-version release notes |

## Install (debug APK)

1. Open the [Actions tab](https://github.com/httry990-lgtm/HTR-MOTION-AGENT/actions/workflows/android-apk.yml) and pick the latest successful run.
2. Download the artifact **HTR-MOTION-AGENT-debug-apk**, unzip it, and install `app-debug.apk`.
3. Requirements: Android 8.0+, Alight Motion installed. Accessibility is only needed for the advanced tools and must be enabled manually.

Debug signatures can change between CI runs; uninstall the old build if an update fails to install.

## Build from source

```bash
git clone https://github.com/httry990-lgtm/HTR-MOTION-AGENT.git
cd HTR-MOTION-AGENT
gradle :app:assembleDebug   # JDK 17, Android SDK 35, Gradle 8.11
```

## Run your own backend

The app points at the maintainer's Supabase project by default. To self-host, follow the Arabic guide in [`docs/backend-setup-ar.md`](docs/backend-setup-ar.md): create a free Supabase project, apply the migration, set `GEMINI_API_KEY` as an Edge Function secret, deploy `motion-plan`, then change `BASE_URL` and `PUBLISHABLE_KEY` in `HtrCloud.java`. The publishable key is designed to be public; never put a secret or service-role key in the app.

## Privacy and safety

- Quotas: 2 requests/min/user, 10 requests/day/user, and a global project cap, enforced atomically in the database.
- Reference files (max 3, 6 MiB each, 8 MiB total) go to private storage readable only by their owner, and are sent to Google only after the user confirms analysis.
- The Accessibility service cannot enable itself, only acts while Alight Motion is in the foreground, and can be stopped at any time.
- Do not run action plans from untrusted sources, and avoid screenshots that show personal information.

## Contributing

Contributions are welcome, especially UI translations, Alight Motion compatibility fixes and tests. Please read [CONTRIBUTING.md](CONTRIBUTING.md). Report vulnerabilities privately as described in [SECURITY.md](SECURITY.md).

## License

[MIT](LICENSE) © 2026 httry990-lgtm

*Alight Motion is a trademark of its respective owner. This project is independent and not affiliated with or endorsed by Alight Creative.*
