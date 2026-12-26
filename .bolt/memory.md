# Project memory

## Product intent & audience

- Android app "Standing From The Edge": overlay edge-gesture/pointer tool with pie menus and AI features; uses Shizuku and Accessibility services.
- User communicates in Arabic and evaluates fixes per feature; expects working, tangible behavior — not just visual changes.

## Brand personality & voice

- Arabic responses required (user's language); user accepts technical terms in English.

## Visual design & UX direction

- Mouse pointer: elegant small white/pearl arrow with thin colored outline, transforms into a gripping hand on touch/press (like standard Android touch feedback), reverts on release.
- Overlay pointer UI: small sensing dot at bottom with an X (exit/close) button above it; X styled as Material red close button with soft shadow.
- Touch orb slightly enlarged for easier tapping; haptic confirmation on press; blue ripple flash on each click.
- Material Design 3, professional, high-contrast "HD-clear" screens; user rejected an earlier look as empty, washed-out, oversized white and "not beautiful."
- Settings sidebar/side-panel navigation previously felt hard and overly complex to the user — simplify access and control design; settings page styling otherwise acceptable.

## Decisions, constraints & rationale

- Cannot run Gradle builds in this environment (no Java/Android SDK); user must build locally or via GitHub workflow and report build errors.
- Shizuku compatibility is generic: accept any manager variant (original Shizuku, Shizuku Next, Sui, ADB-based); never gate on a specific package name — original-only binding was a regression the user called a bug.
- Mouse interaction model: tap orb = activation point, drag anywhere = move pointer, long-press = drag & drop, double-click = scroll mode; tap works via Accessibility even without Shizuku.
- Pointer speed default raised 1.6× → 2.0× with improved acceleration curve (slow for precision, fast reaches screen edges).
- Avoid `OverlayController.isRunning()`-style checks that block overlay/tap startup; press callbacks must be wired into the controller so clicks actually dispatch (press was previously non-functional).
- User prioritizes restoring originally fast, responsive pointer behavior over redesign — regressions after Material refactors must be avoided.

## Open questions & assumptions

- Unknown: full list of remaining settings screens the user finds overly complex.
- Unverified: whether the rebuilt pointer/overlay code compiles and behaves correctly on-device — awaiting user build/test feedback.
- Assumption: the local workspace project is the target for all fixes.