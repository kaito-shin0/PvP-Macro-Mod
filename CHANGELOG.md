# Changelog

## 2.0.1 — stability and performance hardening

- Make pause/title-screen settings-key listeners idempotent across screen reinitialization and weakly track screens to avoid retaining old screen instances.
- Cache HUD text/layout between client ticks, reducing repeated string formatting and font measurement during frame rendering.
- Keep only SHA-256 fingerprints of saved JSON in memory rather than a second full copy of every settings/profile file; retain external-edit protection and write-on-change behavior.
- Create macro snapshots from enabled, reachable steps only; validate profile state before execution.
- Contain action, notification and cleanup runtime failures, attempt each input release independently, clear player/world references, and transfer exceptions to the logger without retaining their stack traces.
- Add low-volume macro lifecycle diagnostics, client-boundary logging for input/menu failures, one-time fail-safe logging for HUD/settings renderer exceptions, and regression coverage for injected failures and a 15-minute virtual idle run.
- Release preview execution state when leaving its screen. Keep existing profiles, actions, keybinds, UI modes, import/export, settings and empty defaults unchanged.

The reported 1–5 minute in-game crash was not reproduced in this environment, and no crash report/latest.log was provided. This release hardens identified code-level risks but does not claim the user's specific crash is confirmed fixed. See `BUILD-VERIFICATION.md` for build and runtime test status.
