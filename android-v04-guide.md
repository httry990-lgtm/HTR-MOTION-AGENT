# HTR AI Motion v0.4 native Gemini client

This Android release uses the Supabase project `bmdlrkqldcvbgoqjjywr` directly, via HTTPS and a **publishable** API key (intentionally public).

- Email/password registration and login are handled through Supabase Auth endpoints. With email confirmation enabled, click the verification link and log in again.
- The user JWT is kept **in memory only**, never copied to files or logs. Password is cleared from the UI on each authentication attempt. The displayed email is stored for convenience.
- Optional images/audio/video selected via Android's file picker are sent to the user's private `htr-references` bucket; all uploaded media are transmitted by the function to Google Gemini, within the caps of 6 MiB/file, 8 MiB combined and three files per request.
- Users must explicitly approve the analysis request. The resulting plan is checked on the device, displayed for review, and requires **another** explicit approval before local execution in Alight Motion.
- No live video / screenshots / vision loop yet, no guarantee of end-to-end autonomous editing. The existing browser planner remains as a fallback.
- The server currently uses `gemini-2.5-flash` and will refuse any requests when `HTR_FREE_TIER_CONFIRMED` is not `yes`. There is no automatic upgrade to a paid model.
- The backend returns 429 when per-user or project lifetime quota is reached and does not automatically retry. Uploaded media are not automatically removed in this version; delete old reference objects from Supabase Storage.
- GitHub-hosted debug builds may be signed with different keys, so Android might require uninstalling earlier builds and re-enabling Accessibility.

**Testing still required:** a real Android login, storage upload and authenticated Gemini request. CI success is not proof of API functionality.
