# Project memory

## Product intent & audience

- Android app "Standing From The Edge": overlay edge-gesture/pointer tool with pie menus and AI features; uses Shizuku and Accessibility services.
- User communicates in Arabic and evaluates fixes per feature; expects working, tangible behavior — not just visual changes.
- App currently exists only as an APK for the user; goal is a rebuilt APK installable over the previous version (same signing key via GitHub workflow Releases) without losing settings.

## Brand personality & voice

- Arabic responses required (user's language); user accepts technical terms in English.

## Visual design & UX direction

- Mouse pointer: elegant small white/pearl arrow with thin colored outline, transforms into a gripping hand on touch/press, reverts on release.
- Overlay pointer UI: small sensing dot at bottom with an X (exit/close) button above it; X styled as Material red close button with soft shadow.
- Touch orb slightly enlarged for easier tapping; haptic confirmation on press; blue ripple flash on each click.
- Material Design 3, professional, high-contrast "HD-clear" screens; user rejected an earlier look as empty, washed-out, oversized white.
- Settings sidebar navigation previously felt overly complex — simplify access; settings page styling otherwise acceptable.
- Web landing/download page added using the app's colors (navy + blue) to satisfy deployment platform requirements.

## Decisions, constraints & rationale

- Local APK builds are now possible: Java 17 + Android SDK were installed in this environment; build succeeded producing app-debug.apk (~7 MB).
- Build fixes applied during compilation: explicit color `.toInt()` in X button conditional (mixed Int/Float), missing import in ShizukuBridge, mismatched reference in main UI; `strokeWidth` needs explicit Float typing.
- Preferred distribution path: push to GitHub → workflow builds signed APK → published in Releases → installs over prior version preserving data.
- Bolt deployment platform assumes a web/npm project (`npm run build`, requires `package.json`); since this is a Gradle Android app, a minimal `package.json` plus a download landing page were added so deployment succeeds.
- Landing page download button currently points to a generic GitHub URL — pending the user's actual repo link to point at the Releases page.
- Shizuku compatibility is generic: accept any manager variant (original Shizuku, Shizuku Next, Sui, ADB-based); never gate on a specific package name.
- Mouse interaction model: tap orb = activation point, drag = move pointer, long-press = drag & drop, double-click = scroll mode; tap works via Accessibility even without Shizuku.
- Pointer speed default 2.0× with improved acceleration curve; avoid `OverlayController.isRunning()`-style startup checks; press callbacks must be wired into the controller so clicks actually dispatch.
- User prioritizes fast, responsive pointer behavior over redesign — regressions after Material refactors must be avoided.

## Open questions & assumptions

- Unverified: whether the fixed code builds/passes in the GitHub workflow and behaves correctly on-device — awaiting user build/test feedback.
- Unverified: whether the redeployment (with added package.json/landing page) succeeds.
- Unknown: the user's actual GitHub repo URL for the landing-page download button.
- Unknown: full list of remaining settings screens the user finds overly complex.
- Assumption: the local workspace project is the target for all fixes.