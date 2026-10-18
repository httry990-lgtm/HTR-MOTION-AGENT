# HTR AI MOTION v0.6 — simplified UI

The new launcher opens a one-page Arabic experience instead of the technical form. Write a design brief, optionally select up to three reference media files, sign in once per app process, request Gemini analysis via the existing Supabase API, and review a concise summary. No JSON copying required.

**Safety/limitations:** the generated plan is NOT autonomous editing. It is user-confirmed before a small trial of at most three non-wait actions, using Android Accessibility within Alight Motion only. The floating stop control is visible. No automated screen perception or verification is deployed: the server-side experimental visual-step code is committed to GitHub but the separate publish action was blocked, so it must not be represented as enabled. APK build success does not imply successful testing on a physical Android phone.

The older technical interface remains available only under «أدوات متقدمة» for troubleshooting. If user declines any trial, no actions are taken. Plan steps are validated by the existing Plan validator.

**Quota and privacy:** 2 requests/min/user, 10 requests/day/user, 100 lifetime requests globally; some provider calls may fail after quota is reserved. Gemini Free Tier must remain without billing. Media sent to Supabase private storage then to Google; consider deleting uploaded objects after tests. Debug signature may change between GitHub Actions runs.
