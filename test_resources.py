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
        self.assertGreater(int(manifest.get(ANDROID_NS + "versionCode")), 0)
        self.assertRegex(manifest.get(ANDROID_NS + "versionName"), r"^\d+\.\d+(?:\.\d+)?$")
        self.assertNotIn("android.permission.INTERNET", [
            node.get(ANDROID_NS + "name") for node in manifest.findall("uses-permission")
        ])

    def test_ready_icon(self):
        panel = ElementTree.parse(ROOT / "res/layout/part_panels.xml")
        icon = panel.find(f".//ImageView[@{ANDROID_NS}src='@drawable/ic_check']")
        self.assertEqual(icon.get(ANDROID_NS + "scaleType"), "center")
        styles = ElementTree.parse(ROOT / "res/values/themes.xml")
        for attr, value in (("layout_width", "40dp"), ("layout_height", "40dp"), ("layout_marginEnd", "16dp")):
            self.assertEqual(icon.get(ANDROID_NS + attr), value)
            self.assertEqual(styles.findtext(f".//style[@name='Earshot.Tile']/item[@name='android:{attr}']"), value)

    def test_public_inputs(self):
        files = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT).decode().split("\0")
        suspect = re.compile(rb"-----BEGIN [A-Z ]*PRIVATE KEY-----|gh[pousr]_[a-zA-Z0-9]{36}|github_pat_[a-zA-Z0-9_]{82}|(?:[\da-f]{2}:){5}[\da-f]{2}|[A-Z]:\\Users\\", re.I)
        for name in filter(None, files):
            path = ROOT / name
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
        for relative in ("Forms.java", "Refresh.java", "res/layout/part_hero.xml"):
            self.assertNotIn("ic_ui_", (earshot / relative).read_text(encoding="utf-8"))
