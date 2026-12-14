"""Verify the release archive, including actual bytecode targets, not just the existence of a JAR."""
import hashlib
import json
import sys
import zipfile
from pathlib import Path


def verify(target, jar):
    java, api = {"1.21.1": (21, "0.116.19"), "1.21.11": (21, "0.141.7"), "26.3": (25, "0.169.0")}[target]
    assert jar.name == f"PvPMacroController-{target}.jar"
    with zipfile.ZipFile(jar) as archive:
        assert not archive.testzip()
        meta = json.loads(archive.read("fabric.mod.json"))
        assert meta["schemaVersion"] == 1 and meta["environment"] == "client"
        assert meta["id"] == "pvpmacro" and meta["version"] == f"2.1.0+{target}"
        assert meta["entrypoints"] == {"client": ["dev.pvpmacro.PvpMacroClient"]}
        assert meta["depends"] == {"fabric-api": ">=" + api, "fabricloader": ">=0.20.1",
                                   "minecraft": target, "java": f">={java}"}
        assert "mixins" not in meta and not any("mixin" in p.lower() for p in archive.namelist())
        assert archive.read("assets/pvpmacro/textures/gui/chest.png").startswith(b"\x89PNG")
        assert json.loads(archive.read("assets/pvpmacro/lang/en_us.json"))["key.pvpmacro.settings"]
        for name in ("PvpMacroClient", "engine/MacroEngine", "engine/MacroEngine$ParallelRun",
                     "engine/MacroEngine$ParallelTask", "engine/ActionCompatibility", "engine/CameraController",
                     "engine/MacroProfile", "engine/MacroAction", "Hotkeys", "KeyDefaults", "ClientCompat", "RuntimePlatform",
                     "config/ConfigStore", "config/ProfileJson", "config/GsonCompat", "ui/EditorScreen", "ui/ControllerScreen",
                     "ui/Overlay", "ui/ActionsScreen", "KeyPressHandler", "KeyDefaults$PressKeyMapping"):
            bytecode = archive.read(f"dev/pvpmacro/{name}.class")
            assert bytecode[:4] == bytes.fromhex("cafebabe")
            assert int.from_bytes(bytecode[6:8], "big") == java + 44
        engine = archive.read("dev/pvpmacro/engine/MacroEngine.class")
        assert b"executionCopy" in engine and b"takeFailure" in engine
        assert b"advanceParallel" in engine and b"validateParallelStart" in engine
        compatibility = archive.read("dev/pvpmacro/engine/ActionCompatibility.class")
        assert b"hotbar" in compatibility and b"nested" in compatibility
        macro_action = archive.read("dev/pvpmacro/engine/MacroAction.class")
        assert b"children" in macro_action and b"startDelayMs" in macro_action
        overlay = archive.read("dev/pvpmacro/ui/Overlay.class")
        assert b"update" in overlay and b"drawFrame" in overlay
        controller_screen = archive.read("dev/pvpmacro/ui/ControllerScreen.class")
        key_defaults = archive.read("dev/pvpmacro/KeyDefaults.class")
        gson_compat = archive.read("dev/pvpmacro/config/GsonCompat.class")
        if target == "1.21.1":
            assert b"HudRenderCallback" in controller_screen and b"HudElementRegistry" not in controller_screen
            assert b"key.categories.pvpmacro.controls" in key_defaults
            assert b"setLenient" in gson_compat and b"Strictness" not in gson_compat
        else:
            assert b"HudElementRegistry" in controller_screen and b"HudRenderCallback" not in controller_screen
            assert b"Strictness" in gson_compat
        entry = archive.read("dev/pvpmacro/PvpMacroClient.class")
        compat = archive.read("dev/pvpmacro/ClientCompat.class")
        assert (b"net/minecraft/class_310" if java == 21 else b"net/minecraft/client/Minecraft") in entry
        assert b"ScreenKeyboardEvents" in compat and b"WeakHashMap" in entry and b"method_25404" not in entry
    print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)


if __name__ == "__main__":
    for version in sys.argv[1:] or ["1.21.1", "1.21.11", "26.3"]:
        verify(version, Path(__file__).parent / version / "build" / "libs" / f"PvPMacroController-{version}.jar")