# PvP Macro Controller 2.1.0

Client-only Fabric mod. Build and manage keyboard-triggered profiles inside Minecraft. No companion, account service, server installation or custom renderer is required by the mod. Check server rules before using macros.

| Minecraft | Runtime | Fabric Loader | Fabric API | File |
| --- | --- | --- | --- | --- |
| 1.21.1 | Java 21 | 0.20.1 | 0.116.19+1.21.1 | `PvPMacroController-1.21.1.jar` |
| 1.21.11 | Java 21 | 0.20.1 | 0.141.7+1.21.11 | `PvPMacroController-1.21.11.jar` |
| 26.3 | Java 25 | 0.20.1 | 0.169.0+26.3 | `PvPMacroController-26.3.jar` |

Minecraft 1.21.1 is an additional target, not a feature-reduced edition. All three builds share the same macro engine, profile format, parallel-action support and settings; each JAR contains the adapter for its Minecraft/Fabric API generation. Use only the matching target JAR in an instance.

## Install in Zalith Launcher

1. Back up the instance's `config/` and `options.txt`. Remove all previous copies of PvP Macro Controller, including renamed JARs, from that instance's `mods/`. Do not merge this archive into another mod.
2. Choose the exact Java Edition version, matching Java runtime and Fabric installation above. Check whether your particular launcher supports the native libraries required by that Minecraft version. In particular, 26.3 uses SDL instead of GLFW.
3. Copy the matching [Fabric API](https://modrinth.com/mod/fabric-api/versions) and **one** controller JAR into that instance's `mods/`. Don't put the source ZIP, development archives or multiple target JARs there.
4. Restart. Press **B** on the title screen or in a world, or use **Pause > PvP Macro Settings**. There is intentionally no button on the title screen. The editor returns to its previous screen and does not disconnect you.
5. Use **Options > Controls > Key Binds > PvP Macro Controller** to review global bindings. In Zalith, map free keyboard keys with both press and release events. A touch-only gesture that sends no keyboard event cannot activate a profile. A hardware keyboard may help isolate launcher issues. Android, ARM64, Zalith 2.9 and MobileGlues were not tested.

## First macro

New installations start with one **empty, unbound** profile. You won't find a preset combo. Old saved profiles are retained.

1. Choose **Set key** and press a free key. Esc cancels capture. The editor rejects bindings already used elsewhere. A profile with no key can be edited and previewed but won't run. Change an existing assignment by selecting its key.
2. Choose **Add Action**, then **Run One After Another** for a regular step or **Run Together / Parallel Action Group** for a group. For a sequential step, select Hotbar, Mouse, Camera, Timing or Utility, then a step. Tap any step to edit it, set waits or a label, toggle it, duplicate it or remove it. Use the row arrows to reorder. Use `<` / `>` to page on touchscreens, the wheel to scroll or Page Up / Down on a keyboard. Text and number fields use Minecraft input; the numeric editor also has large increment buttons.
3. Tap the profile name to change its name, description, timing, camera defaults, activation mode or enabled state. **Profiles** loads another profile, creates a blank one or imports one. **Manage** opens the selected profile's options. Duplicates have their own actions and start unbound. Reset clears the selected profile only, retaining its name; deletion and reset require confirmation. Deleting the last profile creates a blank one.
4. **Beginner** keeps timing simple. Switch to **Advanced** for hold-to-run, timing variation, new-step defaults and recent activity. Switching modes never rewrites the sequence. Turn on hold-to-run to cancel on key release. It still runs only once per press, with no automatic loop.
5. **Test preview** simulates steps inside the editor. No game input is sent from the preview. Committed edits autosave to disk. Apply checks the binding; Save saves and closes. Back returns to the previous view. Canceling an edited text field asks whether to discard. Inspect any save error before leaving.
6. Close the editor and press the profile's key in a safe test world. The status display shows enabled/idle state, running name, action count, progress and blocked activations. Activations during a run are rejected, not queued. Z stops immediately at the next client input tick. N stops after an ongoing timed action.

### Global shortcuts

| Default | Use |
| --- | --- |
| B | Open settings, including at the title screen |
| Z | Emergency stop for any profile |
| N | Finish the current action and stop |

B replaces the old stop default. Z avoids the vanilla Quick Actions key G. All three live in `options.txt` and can be changed in Controls or this editor. Each profile's activation key lives in its own file. A control reassigned later in vanilla or another mod can cause a conflict. Free it in Controls or choose another profile key. Some system or launcher-reserved keys may not reach the client.

### Action behavior

- Select slots 1 through 9, or step forward/backward with wraparound. Click Attack or Use once, hold for a duration, or set a hold to zero and insert a matching release. Remaining holds are released on exit. Holds require Minecraft's **Hold** rather than **Toggle** for that control. Do not hold the same physical input at the same time. Holding attack is not a rapid-click function. The mod refuses shared, unbound or already-pressed attack/use keys instead of firing unrelated actions. Vanilla targeting, item behavior, cooldowns, permission checks and server rules still apply.
- Turns are **always relative**. Each step adds only the requested vertical and/or horizontal change to the current view, over the configured duration. Positive vertical looks down; positive horizontal turns right. Vertical movement clamps to [-90, 90]. Vertical-only steps never write yaw. Use Restore camera or turn on Restore on finish to restore only axes the macro moved. Cancellation restores moved axes when the original player and world still exist. The mod never writes the old camera into a new player/world.
- Durations and waits are in milliseconds, not frame counts. Typically 20 client ticks per second, not sub-tick precision. Each tick starts at most one top-level step. The profile's start delay, between-step wait, post-use wait and per-step extra wait are independent. Timing variation is optional and does not change the duration of the Wait action itself.
- Notifications are local, never commands or chat. Stop ends the sequence; later steps are skipped. There is no in-world activation button. A menu opening, lost focus, death, world or player replacement and disconnection stop the active sequence.

### Parallel Action Groups

Choose **+ Add Action > Run One After Another** to add a regular step, or **+ Add Action > Run Together / Parallel Action Group** to create a group. Groups can appear any number of times in a profile, with normal sequential steps before or after them. Groups are shown with a **[RUN TOGETHER]** marker; their children are indented and numbered.

Open a group to rename it, add an optional description, set its start wait and its wait after completion, then add members. Groups can be duplicated or removed. Each member can be edited, reordered, duplicated, enabled/disabled or removed like an ordinary action. Member duration and wait-after settings are independent. The macro advances only after every enabled member has finished its action and own wait, then applies the group's completion wait. Empty groups simply wait for their configured start/completion timing.

Compatible members are coordinated on the client tick thread—no worker threads are created. For example, one direct hotbar selection, an item-use input, a camera move on an unused axis and one or more delay timers can start in one group. Two identical direct slot selections are harmless; different or relative selections conflict. Two camera moves can share a group when they use separate axes; overlapping axes conflict. Multiple changes to the same mouse-button state, distinct simultaneous notifications, Stop inside a group, nested groups and indefinite holds are rejected with an explanation and a sequential alternative. A group hold must have a finite duration. Runtime control-key conflicts are also checked before the group starts. Fix the warning in the group or move the actions into sequential steps.

A Run Together group means its compatible members begin during the same **client tick**. Calls still occur in deterministic client code, and client/server processing is not guaranteed to be simultaneous or ordered in any particular way. This feature uses normal Minecraft input/state behavior; it does not fabricate packets or bypass server validation. Nested parallel groups are deliberately unsupported. Emergency stop and world/disconnect cleanup cancel the whole group and release any mod-held inputs.

## Stability diagnostics

The client log records macro start/completion and emergency stops at a low volume, and records unexpected input, execution, cleanup, storage, menu, or renderer exceptions with their stack traces. Routine idle ticks and individual successful steps are not written to the game log. Recoverable action or notification failures are contained by the client-side macro boundary; failed input release or camera restoration is reported as a cleanup error. If custom HUD/settings painting fails, it is disabled for that session after logging so a renderer incompatibility does not repeatedly crash the client. Recent step/status information remains available in the editor's bounded activity view.

This hardening pass cannot identify a specific real-world crash without the affected instance's evidence. If Minecraft still crashes, please provide the complete crash report and `logs/latest.log` from that launch, the exact Minecraft/Java/Fabric/API versions and mod list, and whether it reproduces with only this mod plus Fabric API. For Zalith/MobileGlues, include launcher/runtime and renderer versions. Redact account tokens, private server addresses and personal data. The report is needed to distinguish a mod exception from a renderer, launcher, Java runtime, or other-mod failure.

## Files and migration

- `config/pvpmacro/settings.json`: current selection, master switch, HUD, notifications, mode.
- `config/pvpmacro/profiles/<uuid>.json`: one portable v2 JSON file per profile. Names are not paths. Original v1 `config/pvp-macro-controller.json` is read once on migration, not modified. Check keys after upgrading: the former start key is assigned only to the old active profile, and the global mappings have new IDs.
- `config/pvpmacro/exchange/`: use Profiles > Manage > Export profile to write a unique file here. Put another v2 JSON profile in that directory and choose Profiles > Import profile. Review the confirmation and enable the new copy after checking it. Conflicting or unavailable bindings are cleared on import. Imports never overwrite a profile by name or ID. Files are limited to 4 MiB; unknown types/fields, malformed JSON, duplicate fields, invalid ranges and control text are rejected. No scripts, paths or packet actions are supported.
- Corrupt profiles are skipped and kept for recovery; invalid settings and confirmed deletions are saved as `.bak` files when possible. Quit before editing the files manually. To recover a deleted profile, copy its backup to `exchange/` under a new `.json` filename and import it.

## Build and test

From the extracted archive root (or `fabric-mod/` in the full workspace), install JDKs 21 and 25. Gradle 9.8.2 and Loom 1.19.7 run on **JDK 25**, including the Java 21 target. The wrappers pin the Gradle distribution checksum. On Linux/macOS:

```sh
export JAVA_HOME=/path/to/jdk-25
export PATH="$JAVA_HOME/bin:$PATH"
chmod +x 1.21.1/gradlew 1.21.11/gradlew 26.3/gradlew
./1.21.1/gradlew -p 1.21.1 clean build --no-daemon -Porg.gradle.java.installations.paths=/path/to/jdk-21,/path/to/jdk-25
./1.21.11/gradlew -p 1.21.11 clean build --no-daemon -Porg.gradle.java.installations.paths=/path/to/jdk-21,/path/to/jdk-25
./26.3/gradlew -p 26.3 clean build --no-daemon
python3 verify.py
```

Outputs are `1.21.1/build/libs/PvPMacroController-1.21.1.jar`, `1.21.11/build/libs/PvPMacroController-1.21.11.jar` and `26.3/build/libs/PvPMacroController-26.3.jar`. The two 1.21.x targets use Loom remapping from official Mojang names to intermediary; 26.3 uses the unobfuscated SDL game line with no remapping. Shared logic and tests are under `shared/`; each target supplies only the adapters needed for its key, screen and rendering APIs. Each clean build runs `shared/src/test/java/dev/pvpmacro/ControllerTest.java`. The 1.21.1 adapter retains its legacy string-category, integer key-event and `HudRenderCallback` APIs; later targets use their newer key and HUD APIs. The verifier checks each JAR's class headers, namespace, entrypoint, resources, absence of custom mixins, exact metadata and SHA-256. CI artifacts include a per-JAR `.sha256` file; verify one from the directory containing that JAR, for example with `sha256sum -c PvPMacroController-1.21.1.sha256`.

### GitHub Actions

Under Actions > Build Fabric JARs, choose Run workflow. The workflow builds and tests all three targets independently, then checks that all three downloadable JARs and checksums are present. Open a successful run, scroll to Artifacts and download `PvPMacroController-1.21.1`, `PvPMacroController-1.21.11` or `PvPMacroController-26.3`. Extract each artifact ZIP to get the JAR and its checksum. Tags matching `v*` trigger a release job only after all three target builds and the aggregate artifact check pass. Check `BUILD-VERIFICATION.md` for the status and scope of CI and in-game testing for this version.

### Device and server checks still needed

Start with only the matching API and controller JARs, back up your data, and use a local test world. Verify both entry points, soft keyboard input, controls remapping and profile reload. Test two profiles with different keys; try holding one, interrupting a Wait, changing worlds and disconnecting. Check that held actions release and a vertical turn leaves yaw untouched. Compare the same launcher instance with and without MobileGlues. For multiplayer failures, first compare Fabric + API alone with the same instance plus this mod. Record the exact disconnect text and `logs/latest.log` from startup through the failed attempt. Redact private server addresses, tokens and account data. See `BUILD-VERIFICATION.md` for evidence and limits.