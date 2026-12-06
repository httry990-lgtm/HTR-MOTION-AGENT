# HTR AI MOTION v0.8 — simplified visual references

## What works
- One-page design brief and optional reference images/video/audio using Gemini through authenticated Supabase.
- NEW: prominent “إضافة لقطة من شاشة Alight Motion” for a **manually taken screenshot** selected through Android’s secure file picker. This screenshot is a normal media attachment; upload occurs only after user confirms analysis.
- Design result now shows a brief summary first, with detailed notes on demand.
- Explicit email/password Supabase login; credentials and session tokens not sent to Gemini.
- Existing manually approved accessibility control prototype remains available under advanced tools, and must not be used with unknown coordinates.

## What does not work yet
- Automatic background capture of Alight Motion's display, cloud screenshot feedback loops, and automatic full design editing are **not enabled**.
- The attempt to add automated Accessibility screenshot capture and action-verification code was blocked by a safety control; do not claim that feature shipped.
- Supabase `motion-plan` currently returns creative plans with no unverified taps for ordinary brief requests.
- No proof of successful on-device end-to-end v0.8 testing yet; only build validation.

## Security
- User explicitly selects any screenshot. The user should avoid adding screenshots showing account details or sensitive information.
- Files are uploaded to private Supabase Storage and transmitted to Google only after the user approves analysis.
- Stay on Supabase Free + Gemini Free Tier; 2/min/user, 10/24h/user, 100 project lifetime planning requests. No paid fallback.
- Screenshot attachments obey existing 6 MiB per file / 8 MiB combined / max 3 files. They remain in private storage until explicitly deleted in Supabase.
- Debug APK signing may vary across CI builds and require uninstall/reinstall.
