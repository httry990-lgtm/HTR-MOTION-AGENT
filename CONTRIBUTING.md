# Contributing to HTR AI Motion Agent

Thanks for helping! Arabic and English are both welcome in issues and pull requests.
نرحب بالمساهمات باللغتين العربية والإنجليزية.

## Good first contributions

- Compatibility fixes for new Alight Motion versions or UI languages
- Tests for `Plan.java` (action-plan validation)
- UI text, translations and right-to-left layout fixes
- Documentation and setup guides

## Workflow

1. Fork the repo and create a branch from `main`.
2. Build locally with `gradle :app:assembleDebug` (JDK 17, Android SDK 35). CI builds every pull request.
3. Keep pull requests small and describe what you tested, ideally on a real device.
4. Open the pull request against `main`.

## Rules

- Never commit secrets: no Gemini keys, Supabase secret or service-role keys, keystores or `.env` files. The publishable Supabase key is the only key allowed in the app.
- Accessibility actions must stay limited to Alight Motion, bounded, user-confirmed and stoppable.
- Do not claim a feature works unless it was tested; note limitations in the PR.

By contributing you agree that your contributions are licensed under the MIT License.
