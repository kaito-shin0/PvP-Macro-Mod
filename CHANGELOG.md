# Changelog

## 2.1.0 — parallel action groups and Minecraft 1.21.1 target

- Add a separately configured Minecraft 1.21.1 Fabric build alongside 1.21.11 and 26.3; retain shared macro/profile behavior while using 1.21.1-specific key, screen, identifier and HUD adapters.
- Build, test and publish three independently verified JARs: `PvPMacroController-1.21.1.jar`, `PvPMacroController-1.21.11.jar` and `PvPMacroController-26.3.jar`.
- Add named, described Run Together groups with configurable start and completion waits; retain ordinary Run One After Another steps before and after any number of groups.
- Add parallel-member editing for add, edit, enable/disable, reorder, duplicate, delete, duration, and per-action wait settings; groups can also be duplicated or removed.
- Coordinate enabled group members on the client tick scheduler without threads. The parent macro waits for every member's duration and independent wait, with bounded finite actions and a group timeout.
- Detect conflicting hotbar writes, same-button mouse states, overlapping camera axes, multiple different notifications, Stop actions, indefinite holds, nested groups, and conflicting runtime key mappings. Show a reason and sequential/compatible alternative before execution.
- Combine orthogonal pitch/yaw movement in one camera update. Compatible item use, hotbar selection, camera actions, and independent delays can share a group.
- Extend the existing profile JSON with optional group fields; older profile files remain readable. Nested groups are intentionally unsupported.
- Add regression tests for same-tick starts, parent waiting, pre/post group waits, multiple groups, conflict messages, cancellation/world replacement, and profile round trips.

Logical same-tick starts are client-side coordination only. Minecraft/server processing order is not guaranteed to be simultaneous. The mod continues to use normal vanilla client input and sends no fabricated packets or validation bypasses.

## 2.0.1 — stability and performance hardening

- Make pause/title-screen settings-key listeners idempotent across screen reinitialization and weakly track screens to avoid retaining old screen instances.
- Cache HUD text/layout between client ticks, reducing repeated string formatting and font measurement during frame rendering.
- Keep only SHA-256 fingerprints of saved JSON in memory rather than a second full copy of every settings/profile file; retain external-edit protection and write-on-change behavior.
- Create macro snapshots from enabled, reachable steps only; validate profile state before execution.
- Contain action, notification and cleanup runtime failures, attempt each input release independently, clear player/world references, and transfer exceptions to the logger without retaining their stack traces.
- Add low-volume macro lifecycle diagnostics, client-boundary logging for input/menu failures, one-time fail-safe logging for HUD/settings renderer exceptions, and regression coverage for injected failures and a 15-minute virtual idle run.
- Release preview execution state when leaving its screen. Keep existing profiles, actions, keybinds, UI modes, import/export, settings and empty defaults unchanged.

The reported 1–5 minute in-game crash was not reproduced in this environment, and no crash report/latest.log was provided. This release hardens identified code-level risks but does not claim the user's specific crash is confirmed fixed. See `BUILD-VERIFICATION.md` for build and runtime test status.
