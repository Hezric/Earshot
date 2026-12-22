import re
import subprocess
import tempfile
import unittest
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parent
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
EARSHOT_STATUS_ICONS = ("audio", "car", "earbuds", "headphones", "neckband", "openear", "speaker")
EARSHOT_STATUS_CANVAS_DP = 14.857143  # 39 px at 420 dpi; 24 dp (63 px) doubles the One UI shade shadow
SILL_COMMIT = "3ce051f5a4b6170af9462749f5b48f93d0f7847c"

def earshot_canvas_errors(earshot):
    drawable = Path(earshot) / "res/drawable"
    expected = {f"ic_stat_{name}.xml" for name in EARSHOT_STATUS_ICONS}
    actual = {path.name for path in drawable.glob("ic_stat_*.xml")}
    if actual != expected:
        yield "status icons differ from expected seven: " + ", ".join(sorted(actual ^ expected))
    for name in sorted(expected & actual):
        path = drawable / name
        try:
            root = ElementTree.parse(path).getroot()
        except (ElementTree.ParseError, OSError):
            yield f"{name}: invalid vector"
            continue
        if root.tag != "vector":
            yield f"{name}: expected vector"
            continue
        height = root.get(ANDROID_NS + "height", "")
        viewport = root.get(ANDROID_NS + "viewportHeight", "")
        try:
            valid_height = height.endswith("dp") and abs(float(height[:-2]) - EARSHOT_STATUS_CANVAS_DP) < 1e-6
            valid_viewport = abs(float(viewport) - EARSHOT_STATUS_CANVAS_DP) < 1e-6
        except ValueError:
            valid_height = valid_viewport = False
        if not valid_height:
            yield f"{name}: height must be {EARSHOT_STATUS_CANVAS_DP}dp"
        if not valid_viewport:
            yield f"{name}: viewportHeight must be {EARSHOT_STATUS_CANVAS_DP}"


class ResourceTests(unittest.TestCase):
    def test_manifest(self):
        manifest = ElementTree.parse(ROOT / "AndroidManifest.xml").getroot()
        self.assertEqual(manifest.get("package"), "com.hezric.headphonebadge")
        self.assertEqual(manifest.get(ANDROID_NS + "versionCode"), "9")
        self.assertEqual(manifest.get(ANDROID_NS + "versionName"), "0.2.0")
        self.assertNotIn("android.permission.INTERNET", [
            node.get(ANDROID_NS + "name") for node in manifest.findall("uses-permission")
        ])
        self.assertNotIn("android.permission.DUMP", [
            node.get(ANDROID_NS + "name") for node in manifest.findall("uses-permission")
        ])
        receivers = {r.get(ANDROID_NS + "name"): r for r in manifest.findall("application/receiver")}
        control = receivers.get(".ConfigBroadcast")
        self.assertIsNotNone(control)
        self.assertEqual(control.get(ANDROID_NS + "exported"), "true")
        self.assertEqual(control.get(ANDROID_NS + "permission"), "android.permission.DUMP")
        events = {a.get(ANDROID_NS + "name") for a in control.findall("intent-filter/action")}
        self.assertEqual(events, {
            "com.hezric.headphonebadge.config.EXPORT",
            "com.hezric.headphonebadge.config.IMPORT",
        })
        self.assertFalse(manifest.findall("application/service"))

    def test_shared_ui_resources_removed(self):
        for relative in (
            "res/layout/activity_main.xml", "res/layout/part_panels.xml",
            "res/drawable/bg_card.xml", "res/drawable/bg_status.xml",
            "res/drawable/bg_pill.xml", "res/drawable/bg_button_filled.xml",
            "res/drawable/bg_tile.xml", "res/drawable/dot.xml", "res/drawable/dot_neutral.xml",
            "res/values-v31/colors.xml", "res/values-night-v31/colors.xml",
            "res/color/ripple_tonal.xml", "res/color/tile_bg.xml", "res/color/tile_fg.xml",
        ):
            self.assertFalse((ROOT / relative).exists(), relative)
        for path in (ROOT / "res").rglob("*.xml"):
            if path.parent.name.startswith("values"):
                for child in ElementTree.parse(path).getroot():
                    name = child.get("name") or ""
                    self.assertFalse(name.startswith("sill_"), f"{path}: {name}")

    def test_sill_integration_sources(self):
        app_java = {p.name: p.read_text(encoding="utf-8") for p in ROOT.glob("*.java")}
        self.assertIn("extends com.hezric.sill.ConfigBroadcast", app_java["ConfigBroadcast.java"])
        self.assertIn("implements Settings", app_java["EarshotSettings.java"])
        self.assertIn("SafTransfer", app_java["Refresh.java"])
        self.assertIn("NativeComponents", app_java["Refresh.java"])
        self.assertIn("ShizukuAccess", app_java["Earshot.java"])
        self.assertIn("JsonCodec", app_java["Earshot.java"])
        for component in ("AdaptiveScreen", "Expressive.items", "Expressive.access", "Expressive.backup"):
            self.assertIn(component, app_java["Refresh.java"])
        self.assertIn("getAudioDevicesForAttributes", app_java["Badge.java"])
        self.assertIn("slotOwner", app_java["Bar.java"])
        self.assertNotIn("new Binder()", app_java["Earshot.java"])
        self.assertNotIn("ShizukuBinderWrapper", app_java["Earshot.java"])
        for name, source in app_java.items():
            self.assertIsNone(re.search(
                r'(?i)\b(?:\w+_)?version(?:_?name)?\s*=\s*"v?\d+\.\d+\.\d+', source), name)
        self.assertFalse((ROOT / "Config.java").exists())

    def test_pinned_sill_submodule(self):
        modules = (ROOT / ".gitmodules").read_text(encoding="utf-8")
        self.assertIn("https://github.com/Hezric/Sill.git", modules)
        head = subprocess.check_output(
            ["git", "rev-parse", "HEAD"], cwd=ROOT / "vendor/sill", text=True).strip()
        self.assertEqual(head, SILL_COMMIT)
        status = subprocess.check_output(
            ["git", "status", "--porcelain"], cwd=ROOT / "vendor/sill", text=True)
        self.assertEqual(status, "")

    def test_public_inputs(self):
        files = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT).decode().split("\0")
        suspect = re.compile(rb"-----BEGIN [A-Z ]*PRIVATE KEY-----|gh[pousr]_[a-zA-Z0-9]{36}|github_pat_[a-zA-Z0-9_]{82}|(?:[\da-f]{2}:){5}[\da-f]{2}|[A-Z]:\\Users\\", re.I)
        for name in filter(None, files):
            path = ROOT / name
            if not path.is_file():
                continue
            self.assertNotIn(path.suffix.lower(), {".jks", ".keystore", ".p12", ".pem", ".key", ".apk"})
            self.assertFalse(suspect.search(path.read_bytes()), name)

    def test_earshot_status_canvas(self):
        earshot = ROOT
        self.assertEqual(list(earshot_canvas_errors(earshot)), [])
        with tempfile.TemporaryDirectory() as tmp:
            drawable = Path(tmp) / "res/drawable"
            drawable.mkdir(parents=True)
            for name in EARSHOT_STATUS_ICONS:
                source = earshot / "res/drawable" / f"ic_stat_{name}.xml"
                (drawable / source.name).write_text(source.read_text(encoding="utf-8"), encoding="utf-8")
            self.assertEqual(list(earshot_canvas_errors(Path(tmp))), [])
            old = drawable / "ic_stat_audio.xml"
            old.write_text(old.read_text(encoding="utf-8").replace('height="14.857143dp"', 'height="24dp"')
                           .replace('viewportHeight="14.857143"', 'viewportHeight="24"'), encoding="utf-8")
            self.assertEqual(list(earshot_canvas_errors(Path(tmp))),
                             ["ic_stat_audio.xml: height must be 14.857143dp",
                              "ic_stat_audio.xml: viewportHeight must be 14.857143"])
            old.unlink()
            self.assertIn("status icons differ from expected seven: ic_stat_audio.xml",
                          list(earshot_canvas_errors(Path(tmp))))

    def test_earshot_app_icons(self):
        earshot = ROOT
        drawable = earshot / "res/drawable"
        for name in EARSHOT_STATUS_ICONS:
            self.assertTrue((drawable / f"ic_app_{name}.xml").is_file())
            self.assertFalse((drawable / f"ic_ui_{name}.xml").exists())
        for relative in ("Forms.java", "Refresh.java"):
            self.assertNotIn("ic_ui_", (earshot / relative).read_text(encoding="utf-8"))
