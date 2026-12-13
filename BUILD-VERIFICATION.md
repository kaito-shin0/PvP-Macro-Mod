# PvP Macro Controller 2.1.0: feature and verification record

## Parallel action feature

- Profile JSON remains schema 2. New parallel-group fields are optional, so profiles created before 2.1.0 still load. Groups store a name, description, start delay, group completion wait, and ordinary child actions. Nested groups are rejected deliberately.
- The tick scheduler launches all enabled group members in one client tick without worker threads. It applies separate action durations/waits, composes orthogonal camera axes, waits for every enabled child, enforces a finite-hold rule and a bounded group timeout, and clears the entire scheduler on cancellation/disconnect/world replacement.
- Compatibility checks run both in the editor and before execution. Direct hotbar writes (identical slot choices are allowed), attack/use state conflicts, overlapping camera axes, stop/nested groups, indefinite holds, distinct notifications, and runtime control-key conflicts produce warnings and sequential alternatives.
- Added JUnit coverage for profile save/load and old-profile compatibility; same-tick action starts; parent waiting; multiple groups with sequential steps around them; independent start/action/group waits; camera progress; compatibility diagnostics; emergency/world cancellation; and post-cancel reuse.
- No real Minecraft client or Android/Zalith/MobileGlues environment is available here. In-game/server timing, touch input, 1.21.11 and 26.3 runtime behavior, and performance soak remain unverified. Same-client-tick starts do not imply simultaneous server processing.

### Verification status

- `git diff --check`, Python verifier syntax and resource JSON checks pass.
- Local Gradle build/JUnit execution is unavailable because this workspace has no JDK (`JAVA_HOME` unset and no `java` on `PATH`).
- GitHub Actions run [49085106056](https://github.com/kaito-shin0/PvP-Macro-Mod/actions/runs/49085106056) passed on commit `9b105b766e940db6c9f489212fe187c3c3a695e4`. Both independent 1.21.11 and 26.3 jobs completed `clean build`, the shared JUnit suite, archive/bytecode verification and artifact upload successfully.
- The run uploaded `PvPMacroController-1.21.11` and `PvPMacroController-26.3` artifacts (JAR plus SHA-256 file; 30-day retention). Download them from the run's **Artifacts** section. The tag-only GitHub Release job was skipped, as expected for a pull-request run.
- This verifies compilation, automated tests and archive contents—not live gameplay or server-side simultaneity. No Minecraft client or Android/Zalith/MobileGlues run was performed.

## Earlier 2.0.1 hardening pass

### Code-level findings and changes

- The pause/title shortcut was registered each time a qualifying screen initialized, with no per-screen idempotence guard. Reinitializing the same screen (for example, after a size change) could add duplicate handlers. Registration is now once per weakly tracked screen instance.
- `ConfigStore` retained the complete serialized JSON text for every loaded profile and settings file solely to detect outside edits. It now keeps compact SHA-256 fingerprints and preserves the same overwrite protection; saves remain tied to explicit edits rather than gameplay ticks.
- The HUD rebuilt status/progress strings and measured font widths during every render. It now snapshots state on client ticks and caches the text layout until the state or GUI width changes.
- Macro starts now validate in-memory profile data and copy only enabled, reachable steps through the first Stop action. Runtime exceptions at start/step/cleanup are contained, both input releases are attempted independently, notification errors do not abort the sequence, and world/player references are always cleared during termination.
- Menu/input/macro/rendering exceptions are logged with subsystem labels. Macro lifecycle logs are limited to start/complete/emergency-stop events; per-step events remain in the existing bounded activity log. A custom HUD/settings painter disables itself for the session after a logged runtime failure rather than repeating the same renderer exception every frame. UI preview state is cancelled on screen removal, and the editor clears its parent reference when returning to the prior screen.

These are confirmed implementation defects/risks from source inspection, not proof that they caused the reported delayed crash. The user supplied no current crash report or `latest.log`, and the crash has not been reproduced here. Do not treat this hardening as confirmation that the specific 1–5 minute crash is fixed.

### Tests and environment limits

- Added shared regression checks for corrupt in-memory profiles, executable-only snapshots, simulated action/camera/cleanup exceptions, one-time throwable transfer, and 15 virtual minutes of idle engine ticks.
- This workspace has no Java runtime/compiler, so local Gradle execution was unavailable. GitHub Actions run [49075510924](https://github.com/kaito-shin0/PvP-Macro-Mod/actions/runs/49075510924) completed successfully on commit `b0bd00eb850cfbe6ff57dc3e38a43c8e304aa2b9`: both independent 1.21.11 and 26.3 matrix jobs passed `clean build`, the shared JUnit suite, archive verification and artifact upload.
- The workflow uploaded `PvPMacroController-1.21.11` and `PvPMacroController-26.3` artifacts, each containing a verified JAR and checksum file. Direct artifact transfer into this workspace was blocked when GitHub redirected the download to its external Actions artifact-storage host; download either artifact from the linked run's **Artifacts** section.
- No Minecraft client is available in this workspace. The requested launch, 10–15 minute real world session, repeated GUI/profile actions, emergency stop, world switch, disconnect/re-entry, CPU/memory/GC observation, or Android/Zalith/MobileGlues testing has **not** been run for this patch. The new 15-minute idle test is a virtual engine test, not an in-game soak test.
- Android ARM64, Zalith Launcher and MobileGlues remain unverified. The previous 2.0.0 game-client evidence below does not apply to these new source changes.

## Earlier 2.0.0 baseline record (before this hardening pass)

### Build evidence (2.0.0 baseline only)

Two independent `clean build` runs succeeded on Linux x86-64 with Gradle 9.8.2, Loom 1.19.7 and a Temurin 25 build JVM. Both ran the shared JUnit storage and engine suites (57 checks per target). Expected invalid-data test cases exercise the logger. Gradle 10 deprecation warnings are not compilation failures. Run `python3 verify.py` to repeat archive checks.

| Game | Java toolchain / bytecode | Loader | API | SHA-256 |
| --- | --- | --- | --- | --- |
| 1.21.11 | 21 / 65 | 0.20.1 | 0.141.7+1.21.11 | `45a21001311ec8e175ac5941f1b2ca8b1c4c5084e34fa4337ed5101ad7d5116c` |
| 26.3 | 25 / 69 | 0.20.1 | 0.169.0+26.3 | `5a4e432da765f5db8090e37b8834b64a3fab622c3f32f5da81660a424bf6d24d` |

Both JARs passed ZIP CRC, actual class version, entrypoint, namespace, language asset, texture and exact game/dependency metadata checks. The 1.21.11 archive uses intermediary names; the 26.3 archive uses unobfuscated names. Neither JAR contains any mod-defined mixin or refmap. Both workflow copies passed actionlint 1.7.12; no hosted workflow or GitHub release has been run here.

### Crash investigation recorded for the 2.0.0 baseline

The supplied exception excerpt describes `pvpmacro.mixins.json:TitleScreenMixin` injecting `pvpmacro$settingsKey` into `class_442.method_25404`. Neither that mixin nor the mixin JSON was in the provided source or its previously bundled source archive. The failing binary cannot be assumed to be the checkout. The full crash report, other installed mods, launcher configuration and failed connection log were not supplied.

Using 1.21.11 intermediary and Yarn 1.21.11+build.6 plus Loom's official Mojang mappings, `class_442` is TitleScreen. `method_25404` is `keyPressed(Lnet/minecraft/class_11908;)Z` (the KeyEvent overload). Inspection with `javap -p` shows Screen declares that handler but TitleScreen does not. A method inherited from a parent is not an injection body on the child. A refmap cannot provide an absent override. The missing-refmap text alone is not evidence that adding a refmap fixes it. There is no old handler to edit in this checkout. 2.0 uses Fabric screen events rather than making that injection optional or suppressing its failure. If the exact mixin reappears, verify the actual instance, remove any old controller build and inspect the reported loaded JARs.

### Changed implementation

- `shared/src/main/java/dev/pvpmacro/PvpMacroClient.java` and `Hotkeys.java`: replace the old H editor / B stop dispatch and auto-opening first-run behavior. Use AFTER_INIT, per-screen key events, a pause-only button, Controls bindings, keyboard-only profile mappings and edge filtering. The screen's parent and pause policy are preserved. Inspect `ClientCompat.java`, `KeyDefaults.java` and `ui/ControllerScreen.java` in each target for real GLFW vs SDL, widget and drawing differences.
- `ui/RowsScreen.java`, `FormScreen.java`, `ActionsScreen.java`, `EditorScreen.java` and `Overlay.java`: replace the old fixed overlapping controls and duplicate text drawing. The editor pages its rows based on available scaled height. Test preview uses a simulated platform, never player input.
- `engine/MacroEngine.java`: the old DELAY logged `durationMs` but scheduled only `delayAfterMs`. The new engine schedules real elapsed milliseconds on ticks, uses one snapshot, handles release/stop and checks player/world identity. `RuntimePlatform.java` delivers the click edge Minecraft's handleKeybinds consumes, not merely a held boolean. Only acquired holds are released. `engine/CameraController.java` preserves fractional pitch and untouched axes, and applies incremental relative turns.
- `engine/ControllerConfig.java`, `MacroProfile.java`, `MacroAction.java`, `ActionType.java`, `config/ConfigStore.java` and `ProfileJson.java`: independent data, empty defaults, safe import, separate profile files and legacy migration. Both target metadata files explicitly require the intended game version and use a client-only entrypoint.

### Runtime checks recorded for the 2.0.0 baseline

The production Fabric JARs were loaded using actual Minecraft clients under X11/Xvfb with software rendering on Linux, not an Android emulator. Tests used a local test identity, not a signed-in production account. Realms and user-property authentication warnings were expected in this setup. The initial test launcher had missing vanilla panorama resources; those were supplied before the GUI checks. No game assets or launch credentials are distributed.

- Confirmed title screens without the controller button, B opening the editor, the empty state and profile editing. Confirmed Pause > PvP Macro Settings > Back in both clients without disconnecting. Checked changed bindings and stored profile data after restarting each version. In 1.21.11 changed B to H via vanilla Controls. In 26.3 changed B to K in the editor and checked K in-world. Checked scaled layouts at 960x600 and 640x480 on desktop. This is not physical touchscreen testing.
- 1.21.11: created independent R and J profiles, entered a name containing B, rejected a conflicting R, set an individual wait, switched modes and imported a 26.3 profile into a new disabled copy with the duplicate key cleared. Observed a blocked second activation, emergency stop and subsequent valid activation in a local session. Hotbar changed to slot 4, pitch went from 5 to 20 with yaw 15 unchanged, and the local peer observed a vanilla arm swing. This is not evidence of hit registration on a real server.
- 26.3: created a flat singleplayer world, selected slot 5 via J, opened the editor, navigated through pause and returned. Retested after restarting the client. Duplicated a slot action, changed the copy to slot 8, moved it before slot 5, confirmed deletion and exported the resulting profile. The constrained test host used a reduced render distance for the repeat singleplayer run.
- Unit checks separately cover relative camera interpolation and clamping, restoration, actual waits, disabled actions, holds/releases, conflicts, no overlap or queue, cancellation, focus/world transitions, JSON validation, independent persistence and migration. Not every item, hold or transition was exercised in-game.

### Multiplayer evidence

The mod does not register custom payloads, change protocol selection, register synchronized game content, intercept login/configuration or change authentication. The Fabric play disconnect listener is cleanup only. A transformation failure before the title menu prevents reaching multiplayer, but does not explain a distinct join failure after startup.

The 1.21.11 production client joined a localhost-only `minecraft-protocol` 1.68.0 test peer (protocol 774). The first fixture omitted vanilla tags and produced a registry-loading error, including missing `minecraft:enchantable/armor`. Supplying game tag data in the peer, without a client change, allowed configuration to finish and the connection to reach play. The minimal peer did not serve terrain: the client continued after the chunk waiting timeout. Observed player-loaded, slot, rotation and swing events and stayed connected through the pause/settings round trip. The connection closed normally when the peer stopped. This verifies limited protocol and input behavior, not a full public server session. The fixture failure is not a diagnosis of the user's server.

Not tested: online authentication, Realms, public/third-party servers, 26.3 multiplayer, arbitrary modpacks, physical touch/key delivery, Android ARM64, Zalith Launcher 2.9 or MobileGlues. To investigate a separate join failure provide the exact disconnect text, sanitized `logs/latest.log` covering the attempt and the client/server versions and mod lists. Compare a clean instance containing only the correct Fabric API and this JAR against the same instance without the controller.