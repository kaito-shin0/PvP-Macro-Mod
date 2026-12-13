"""Verify the release archive, including actual bytecode targets, not just the existence of a JAR."""
import hashlib
import json
import sys
import zipfile
from pathlib import Path


def verify(target, jar):
    java, api = {"1.21.11": (21, "0.141.7"), "26.3": (25, "0.169.0")}[target]
    assert jar.name == f"PvPMacroController-{target}.jar"
    with zipfile.ZipFile(jar) as archive:
        assert not archive.testzip()
        meta = json.loads(archive.read("fabric.mod.json"))
        assert meta["schemaVersion"] == 1 and meta["environment"] == "client"
        assert meta["id"] == "pvpmacro" and meta["version"] == f"2.0.1+{target}"
        assert meta["entrypoints"] == {"client": ["dev.pvpmacro.PvpMacroClient"]}
        assert meta["depends"] == {"fabric-api": ">=" + api, "fabricloader": ">=0.20.1",
                                   "minecraft": target, "java": f">={java}"}
        assert "mixins" not in meta and not any("mixin" in p.lower() for p in archive.namelist())
        assert archive.read("assets/pvpmacro/textures/gui/chest.png").startswith(b"\x89PNG")
        assert json.loads(archive.read("assets/pvpmacro/lang/en_us.json"))["key.pvpmacro.settings"]
        for name in ("PvpMacroClient", "engine/MacroEngine", "engine/CameraController", "engine/MacroProfile",
                     "Hotkeys", "ClientCompat", "RuntimePlatform", "config/ConfigStore", "config/ProfileJson",
                     "ui/EditorScreen", "ui/ControllerScreen", "ui/Overlay", "ui/ActionsScreen"):
            bytecode = archive.read(f"dev/pvpmacro/{name}.class")
            assert bytecode[:4] == bytes.fromhex("cafebabe")
            assert int.from_bytes(bytecode[6:8], "big") == java + 44
        engine = archive.read("dev/pvpmacro/engine/MacroEngine.class")
        assert b"executionCopy" in engine and b"takeFailure" in engine
        overlay = archive.read("dev/pvpmacro/ui/Overlay.class")
        assert b"update" in overlay and b"drawFrame" in overlay
        entry = archive.read("dev/pvpmacro/PvpMacroClient.class")
        assert (b"net/minecraft/class_310" if java == 21 else b"net/minecraft/client/Minecraft") in entry
        assert b"ScreenKeyboardEvents" in entry and b"WeakHashMap" in entry and b"method_25404" not in entry
    print(hashlib.sha256(jar.read_bytes()).hexdigest(), jar.name)


if __name__ == "__main__":
    for version in sys.argv[1:] or ["1.21.11", "26.3"]:
        verify(version, Path(__file__).parent / version / "build" / "libs" / f"PvPMacroController-{version}.jar")