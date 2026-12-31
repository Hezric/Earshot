from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import re
import subprocess
import tempfile
import unittest
from unittest import mock
from pathlib import Path
from xml.etree import ElementTree

ROOT = Path(__file__).resolve().parent
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
EARSHOT_STATUS_ICONS = ("audio", "car", "earbuds", "headphones", "neckband", "openear", "speaker")
EARSHOT_STATUS_CANVAS_DP = 14.857143  # 39 px at 420 dpi; 24 dp (63 px) doubles the One UI shade shadow
SILL_COMMIT = "64a486da4e6ed4cb6774c7abc45a0c9573edde37"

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
    @classmethod
    def setUpClass(cls):
        with ThreadPoolExecutor(max_workers=2) as pool:
            f_sill = pool.submit(
                subprocess.check_output,
                ["git", "status", "--porcelain=v2", "--branch"],
                cwd=ROOT / "vendor/sill",
                text=True,
            )
            f_files = pool.submit(
                subprocess.check_output,
                ["git", "ls-files", "-z"],
                cwd=ROOT,
            )
            cls._sill_status = f_sill.result().splitlines()
            cls._tracked_files = [n for n in f_files.result().decode().split("\0") if n]

    def test_debug_identity(self):
        import build
        release = build.manifest_for(False)
        debug = build.manifest_for(True)
        self.assertEqual(release.get("package"), "com.hezric.headphonebadge")
        self.assertEqual(debug.get("package"), "com.hezric.earshot.debug")
        self.assertEqual(debug.find("application").get(ANDROID_NS + "label"), "@string/app_debug")
        self.assertEqual(debug.find(".//provider").get(ANDROID_NS + "authorities"),
                         "com.hezric.earshot.debug.shizuku")
        self.assertEqual({a.get(ANDROID_NS + "name") for a in debug.findall(".//action")
                          if ".config." in a.get(ANDROID_NS + "name")},
                         {"com.hezric.earshot.debug.config." + a for a in ("EXPORT", "IMPORT")})
        for element in debug.iter():
            if element.tag in {"application", "activity", "receiver"}:
                self.assertTrue(element.get(ANDROID_NS + "name").startswith("com.hezric.headphonebadge."))

    def test_explicit_off_after_permission_loss(self):
        ui = (ROOT / "Refresh.java").read_text("utf8")
        self.assertTrue("tile.setOnClickListener(v->chooseRoute(route));" in ui,
                        "An already selected Off must still reach persistence")

    def test_debug_labels_are_private_to_debug_builds(self):
        import build
        from io import BytesIO
        from zipfile import ZipFile
        for folder, label in (("values", "Earshot Debug"), ("values-zh-rCN", "耳畔（调试）")):
            with self.subTest(folder=folder):
                path = Path("res") / folder / "strings.xml"
                self.assertIsNone(ElementTree.parse(ROOT / path).find("string[@name='app_debug']"))
                self.assertEqual(ElementTree.parse(ROOT / "debug" / path).findtext("string[@name='app_debug']"), label)
                with ZipFile(BytesIO(), "w") as archive:
                    archive.writestr("AndroidManifest.xml", b"clean")
                    archive.writestr("resources.arsc", bytes(label, "utf-16-le"))
                    with self.assertRaises(SystemExit):
                        build.check_fixture(archive, False)

    def test_fixture_isolation(self):
        import build
        from io import BytesIO
        from zipfile import ZipFile
        def receivers(debug):
            return [node for node in build.manifest_for(debug).findall("application/receiver")
                    if node.get(ANDROID_NS + "name").endswith("FixtureDevices$Receiver")]
        self.assertFalse(receivers(False))
        receiver, = receivers(True)
        self.assertEqual(receiver.get(ANDROID_NS + "permission"), "android.permission.DUMP")
        self.assertEqual(receiver.get(ANDROID_NS + "exported"), "true")
        with ZipFile(BytesIO(), "w") as archive:
            archive.writestr("AndroidManifest.xml", b"clean")
            archive.writestr("classes2.dex", b"Lcom/hezric/headphonebadge/FixtureDevices;")
            with self.assertRaisesRegex(SystemExit, "FixtureDevices"):
                build.check_fixture(archive, False)

    def test_live_review(self):
        ui = (ROOT / "Refresh.java").read_text("utf8")
        grid = ui.split("void buildIcons(", 1)[1].split("void tiles(", 1)[0]
        with self.subTest("selection is announced once"):
            self.assertNotRegex(grid, r"form_auto|form_manual|line[.]addView")
        with self.subTest("permission actions"):
            self.assertIn("Expressive.action(row", ui)
        with self.subTest("fixed status selector"):
            status = ui.split("void buildStatus(){")[1].split("void chooseRoute")[0]
            self.assertFalse("icon_detail" in ui)
            self.assertTrue("screen.settingsAction(header,getString(R.string.section_settings),new View(this))" in ui)
            self.assertLess(ui.index("buildStatus();"), ui.index("screen.pinFooter()"))
            self.assertLess(ui.index("buildProtection();"), ui.index("screen.pinFooter()"))
            self.assertNotIn("settingsHeading", ui)
            self.assertIn("R.id.guard_entry", ui)
            self.assertIn("R.id.guard_summary", ui)
            self.assertIn("new SoundGuardSheet(this).build()", ui)
            self.assertNotIn("SoundGuardActivity", ui)
            self.assertIn("R.id.backup_title", ui)
            self.assertNotRegex(status, r"setting\(|segments\(|setBackground|addIssue|setVisibility")
            self.assertEqual(status.count("Expressive.tile("), 1)
            self.assertEqual(re.findall(r"R.drawable.ic_route_(\w+)", status), ["off", "left", "right"])
            self.assertEqual(re.findall(r"R.string.route_(\w+)", status), ["off", "left", "right"])
            self.assertIn("new LinearLayout.LayoutParams(0,-1,1)", status)
            self.assertIn("cell.setMarginStart(dp(3))", status)
            self.assertIn("route==previousRoute", status)
            for name in ("off", "left", "right"):
                icon = ElementTree.parse(ROOT / f"res/drawable/ic_route_{name}.xml").getroot()
                self.assertEqual(icon.get(ANDROID_NS + "width"), "24dp")
            self.assertIn("permission.POST_NOTIFICATIONS", ui)
            badge = (ROOT / "Badge.java").read_text("utf8")
            self.assertRegex(badge, r"route==RIGHT\)\{\s*manager.cancel")
            self.assertLess(badge.index("route==OFF"), badge.index("manager.notify"))
        with self.subTest("offline About and Shizuku guidance"):
            self.assertIn('"https://github.com/Hezric/Earshot"', ui)
            self.assertIn("Identity.VERSION", ui)
            self.assertNotIn("Toast.makeText(this,R.string.shizuku_unavailable", ui)
        with self.subTest("automatic first"):
            labels = re.findall(r"R.string.(\w+)", ui.split("int[] labels={")[1].split("};")[0])
            self.assertEqual(labels, "standard buds cans open band speaker car form_generic".split())
            self.assertTrue("j==0?null:Forms.IDS[j-1]" in ui and "Forms.UI_ICONS[j-1]" in ui)
        with self.subTest("horizontal device actions"):
            self.assertEqual(ui.count("Expressive.action(actions,"), 2)
            self.assertIn("actions.setOrientation(LinearLayout.HORIZONTAL)", ui)
        with self.subTest("icon crossfade"):
            art = (ROOT / "DeviceArt.java").read_text("utf8")
            self.assertTrue("previous.draw(canvas)" in art and "icon.setAlpha" in art)
        with self.subTest("current badge"):
            self.assertIn("stamp.setBackground", ui)
            self.assertIn("all.setGravity(Gravity.END|Gravity.CENTER_VERTICAL)", ui)
            self.assertNotIn("stamp.setMinWidth(", ui)
            self.assertIn("status.setVisibility(current==null?View.GONE:View.VISIBLE)", ui)
            self.assertIn("R.mipmap.ic_launcher", ui)
            self.assertIn("coverFooter.addView(about", ui)
            self.assertIn("sill_on_tonal", ui.split("TextView stamp=", 1)[1].split("row.addView(stamp)", 1)[0])
        with self.subTest("preview reserves measured space"):
            # Pre-draw must see the old layout mode until its replacement is built.
            resize = ui.split("screen.addOnLayoutChangeListener", 1)[1].split("buildHero();", 1)[0]
            self.assertNotIn("wide=", resize.split("screen.post", 1)[0])
            self.assertIn("wide!=screen.isSplit()", ui.split("boolean fitPreview()", 1)[1])
            self.assertNotIn("wide?5:2", ui)
            self.assertIn("column.getMeasuredHeight()", ui)
            self.assertIn("screen.stage.getMeasuredHeight()", ui)
        with self.subTest("outer spacing budget"):
            self.assertNotIn("wide?4:19", ui)
            self.assertIn("dp(wide?4:10)", ui)
        with self.subTest("English grid inset"):
            self.assertIn("tileTextSize(", ui)

    def test_manifest(self):
        manifest = ElementTree.parse(ROOT / "AndroidManifest.xml").getroot()
        self.assertEqual(manifest.get("package"), "com.hezric.headphonebadge")
        self.assertEqual(manifest.get(ANDROID_NS + "versionCode"), "3")
        self.assertEqual(manifest.get(ANDROID_NS + "versionName"), "0.1.2")
        permissions = {
            node.get(ANDROID_NS + "name") for node in manifest.findall("uses-permission")
        }
        self.assertEqual(permissions, {
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "moe.shizuku.manager.permission.API_V23",
        })
        activities = {
            node.get(ANDROID_NS + "name"): node for node in manifest.findall("application/activity")
        }
        self.assertEqual(set(activities), {".Refresh"})
        self.assertEqual(activities[".Refresh"].get(ANDROID_NS + "exported"), "true")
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

    def test_ui_lint(self):
        import importlib.util

        path = ROOT / "vendor/sill/tools/ui_lint.py"
        spec = importlib.util.spec_from_file_location("sill_ui_lint", path)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        findings = module.lint_paths([ROOT / "res", ROOT / "debug/res"])
        self.assertEqual(findings, [])

    def test_ui_gate_scenario_ids(self):
        ids = {
            node.get("name")
            for node in ElementTree.parse(ROOT / "res/values/ids.xml").getroot()
            if node.get("type") == "id"
        }
        config = set((ROOT / "tools/ui_gate_resources.cfg").read_text("utf8").splitlines())
        scenarios = {
            "main": json.loads((ROOT / "tests/ui_gate/scenario.json").read_text("utf8")),
            "sound_guard": json.loads((ROOT / "tests/ui_gate/sound_guard.json").read_text("utf8")),
        }
        for label, scenario in scenarios.items():
            with self.subTest(scenario=label):
                anchors = {anchor["id"]: anchor for anchor in scenario["anchors"]}
                self.assertLessEqual(set(anchors), ids)
                self.assertLessEqual(
                    {"id/" + anchor + "#no_collapse" for anchor in anchors}, config)
                self.assertEqual(scenario["target_package"], "com.hezric.headphonebadge")
                self.assertNotEqual(scenario["target_package"], scenario["test_package"])
                self.assertEqual(scenario["activity"], "com.hezric.headphonebadge.Refresh")
        for name in ("guard_title", "guard_summary", "backup_title"):
            self.assertEqual(scenarios["main"]["anchors"][
                [a["id"] for a in scenarios["main"]["anchors"]].index(name)]["max_lines"], 1)
        sound_anchors = {anchor["id"]: anchor for anchor in scenarios["sound_guard"]["anchors"]}
        expected_sound = {
            "guard_mute", "guard_limit", "guard_trigger_label", "guard_trigger_value",
            "guard_target_label", "guard_target_value", "guard_cap", "guard_cap_label",
            "guard_cap_value",
        }
        self.assertEqual(set(sound_anchors), expected_sound)
        for name in expected_sound:
            self.assertEqual(sound_anchors[name]["kind"], "text", name)
            self.assertEqual(sound_anchors[name]["max_lines"], 1, name)
        removed = {"guard_back", "guard_page_title", "guard_mute_detail",
                   "guard_limit_detail", "guard_cap_detail"}
        self.assertFalse(removed & ids)
        self.assertFalse({"id/" + name + "#no_collapse" for name in removed} & config)
        self.assertFalse({"string/" + name + "#no_collapse"
                          for name in ("back", "guard_mute_detail", "guard_limit_detail",
                                       "guard_cap_detail")} & config)
        self.assertLessEqual({
            "string/" + name + "#no_collapse"
            for name in ("app", "waiting", "hint", "icons", "standard", "buds",
                         "section_settings", "backup_title", "close",
                         "guard_title", "guard_summary_on", "guard_summary_off",
                         "guard_mute", "guard_limit", "guard_trigger", "guard_target",
                         "guard_cap", "guard_cap_limit")
        }, config)
        self.assertTrue((ROOT / "tests/ui_gate/com/hezric/earshot/gate"
                         / "EarshotGateInstrumentation.java").is_file())

    def test_emulator_profile_name(self):
        import importlib.util

        profile = json.loads((ROOT / "qa/emulator.json").read_text("utf8"))
        self.assertEqual(profile["name"], "Earshot")
        declaration = (ROOT / "qa/project-name").read_text("utf8")
        self.assertEqual(declaration, "Earshot\n")
        runner = (ROOT / "tools/run_ui_gate.py").read_text("utf8")
        self.assertIn("ANDROID_AVD_HOME", runner)
        self.assertIn("ANDROID_ADB_SERVER_PORT", runner)
        self.assertIn("ADB_LOCAL_TRANSPORT_MAX_PORT", runner)
        self.assertIn("TemporaryDirectory", runner)
        self.assertIn("--expected-name", runner)
        self.assertIn("default=5586", runner)
        self.assertNotIn("Earshot_UI", runner)
        self.assertNotIn("gate.capture_screenshot", runner)
        spec = importlib.util.spec_from_file_location(
            "earshot_run_ui_gate", ROOT / "tools/run_ui_gate.py")
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        self.assertEqual(module.gate_spec(ROOT / "qa/emulator.json")["name"], "Earshot")
        self.assertEqual(module.project_name(), "Earshot")
        with tempfile.TemporaryDirectory() as tmp:
            wrong = Path(tmp) / "emulator.json"
            wrong.write_text(json.dumps({**profile, "name": "Earshot_UI"}), "utf8")
            with self.assertRaises(SystemExit):
                module.gate_spec(wrong)

    def test_shield_visual_sources(self):
        art = (ROOT / "DeviceArt.java").read_text("utf8")
        for token in ("shieldShape", "quadTo(0,53,-5,50)", "quadTo(43,32,5,50)",
                      "SHIELD_HALF_WIDTH", "SHIELD_GLYPH_SHIFT", "SHIELD_REST_SCALE",
                      "shieldOn", "shieldT", "shieldChange", "sill_on_primary",
                      "setShield", "areAnimatorsEnabled()", "previous.draw(canvas)"):
            self.assertIn(token, art)
        ui = (ROOT / "Refresh.java").read_text("utf8")
        self.assertIn("art.setShield(DeviceArt.shieldActive(ProtectionStore.load(this).activeCount()));",
                      ui)
        self.assertIn("art.bind(current==null?Contour.OFF:Forms.index(current.form));", ui)
        for path, phrase in ((ROOT / "README.md", "a shield sits behind the main badge silhouette"),
                             (ROOT / "README.zh-CN.md", "设备剪影后会叠出一面盾牌"),
                             (ROOT / "docs/features/badge.md",
                              "filled shield with the centered device silhouette")):
            self.assertIn(phrase, path.read_text("utf8"), path.name)
        sheet = (ROOT / "vendor/sill/ui/com/hezric/sill/AdaptiveScreen.java").read_text("utf8")
        self.assertIn("close.setBackground(Expressive.circleRipple(c, 0, 8))", sheet)
        self.assertNotIn("circleRipple(c, R.color.sill_surface_container_highest, 8)", sheet)
        expressive = (ROOT / "vendor/sill/ui/com/hezric/sill/Expressive.java").read_text("utf8")
        for token in ("if (fillColorRes == 0)", "ripple(c, null, circle)",
                      "new InsetDrawable(transparent, dp(c, inset))"):
            self.assertIn(token, expressive)
        contracts = (ROOT / "vendor/sill/docs/features/contracts.md").read_text("utf8")
        self.assertIn("20 dp close glyph in a 48 dp target with a transparent resting state",
                      contracts)
        self.assertIn("press or focus reveals only a 32 dp circular ripple", contracts)
        gate = (ROOT / "tests/ui_gate/com/hezric/earshot/gate"
                / "EarshotGateInstrumentation.java").read_text("utf8")
        for token in ("checkMainShield", "shieldOn", "shieldT", "screenshot_path",
                      "checkCloseButton", "32dp oval mask", "resting circle",
                      "guard_summary_off", "captureCell"):
            self.assertIn(token, gate)
    def test_sound_guard_sheet_source(self):
        self.assertFalse((ROOT / "SoundGuardActivity.java").exists())
        self.assertFalse((ROOT / "res/drawable/ic_guard_back.xml").exists())
        source = (ROOT / "SoundGuardSheet.java").read_text("utf8")
        for token in ("R.id.guard_mute", "R.id.guard_limit", "R.id.guard_cap",
                      "R.id.guard_trigger_label", "R.id.guard_target_label",
                      "R.id.guard_cap_label", "R.string.guard_cap_limit",
                      "Protection.CAP_STEP", "Earshot.audioReconcile",
                      "Earshot.notifyChanged", "setSingleLine(true)"):
            self.assertIn(token, source)
        ui = (ROOT / "Refresh.java").read_text("utf8")
        self.assertIn("new SoundGuardSheet(this).build()", ui)
        self.assertIn("screen.openPanel(getString(R.string.guard_title)", ui)
        self.assertIn("OvershootInterpolator", ui)
        self.assertIn("decor.animate().translationY(0)", ui)
        self.assertNotIn("SoundGuardActivity", ui)
        for token in ("guard_back", "guard_mute_detail", "guard_limit_detail",
                      "guard_cap_detail"):
            self.assertNotIn(token, source)
            self.assertNotIn(token, ui)
        for folder in ("values", "values-zh-rCN"):
            strings = {
                node.get("name")
                for node in ElementTree.parse(ROOT / "res" / folder / "strings.xml").getroot()
            }
            self.assertFalse({"guard_mute_detail", "guard_limit_detail",
                              "guard_cap_detail", "back"} & strings)

    def test_ui_gate_refuses_non_empty_output(self):
        import importlib.util

        spec = importlib.util.spec_from_file_location(
            "earshot_run_ui_gate", ROOT / "tools/run_ui_gate.py")
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            scenario = root / "Earshot.json"
            scenario.write_text("{}", "utf8")
            for existing in (root / "out-named", root / "out-main"):
                if existing.name == "out-named":
                    (existing / "Earshot").mkdir(parents=True)
                    (existing / "Earshot" / "keep.txt").write_text("keep", "utf8")
                    argv = ["--out-dir", str(existing), "--scenario", str(scenario)]
                else:
                    (existing / "main").mkdir(parents=True)
                    (existing / "main" / "keep.txt").write_text("keep", "utf8")
                    argv = ["--out-dir", str(existing)]
                with self.subTest(out_dir=existing.name):
                    with mock.patch("shutil.rmtree") as rmtree, mock.patch.object(
                            module, "run_scenario", side_effect=AssertionError("gate started")):
                        with self.assertRaisesRegex(
                                SystemExit, "Refusing to overwrite non-empty output directory"):
                            module.main(argv)
                        self.assertEqual(rmtree.call_count, 0)
            self.assertTrue((root / "out-named" / "Earshot" / "keep.txt").is_file())
            self.assertTrue((root / "out-main" / "main" / "keep.txt").is_file())

    def test_import_reconciles_audio_main_thread(self):
        settings = (ROOT / "EarshotSettings.java").read_text("utf8")
        self.assertIn(
            "afterReplace(()->Earshot.notifyChanged(context),()->Earshot.audioReconcile(context))",
            settings)
        earshot = (ROOT / "Earshot.java").read_text("utf8")
        reconcile = earshot.split("static void audioReconcile(Context context){", 1)[1]
        reconcile = reconcile.split("static boolean ignored", 1)[0]
        self.assertIn("Looper.myLooper()==Looper.getMainLooper()", reconcile)
        self.assertIn("main.post", reconcile)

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

    def test_bilingual_ui(self):
        def strings(folder):
            items = ElementTree.parse(ROOT / "res" / folder / "strings.xml").getroot()
            return {e.get("name"): e.text for e in items}

        en, zh = strings("values"), strings("values-zh-rCN")
        self.assertEqual(en.keys(), zh.keys())
        self.assertEqual((en["current"], zh["current"]), ("Current", "当前"))
        for key, value in en.items():
            self.assertTrue(value.strip() and zh[key].strip(), key)
            self.assertEqual(sorted(re.findall(r"%\d+\$[sd]", value)),
                             sorted(re.findall(r"%\d+\$[sd]", zh[key])), key)
        for path in ROOT.glob("*.java"):
            source = path.read_text("utf-8")
            self.assertFalse(set(re.findall(r"(?<!\.)R\.string\.(\w+)", source)) - en.keys(), path)
            self.assertNotRegex(source, r'\bset(?:Text|Title|Hint|Message|ContentDescription)\("\w')
            self.assertNotRegex(source, r'"[^"\n]*[\u4e00-\u9fff]')

    def test_device_labels(self):
        for folder, other, title, auto in (("values", "Other audio", "Device type", "Automatic"),
                                           ("values-zh-rCN", "其他音频", "设备类型", "自动识别")):
            strings = {e.get("name"): e.text for e in
                       ElementTree.parse(ROOT / "res" / folder / "strings.xml").getroot()}
            self.assertEqual([strings[k] for k in ("form_generic", "icons", "standard")],
                             [other, title, auto])
            labels = [strings[k] for k in ("buds", "cans", "open", "band", "speaker", "car",
                                           "form_generic", "standard")]
            self.assertEqual(len(set(labels)), 8)

    def test_sill_integration_sources(self):
        app_java = {p.name: p.read_text("utf-8") for p in ROOT.glob("*.java")}
        self.assertIn("extends com.hezric.sill.ConfigBroadcast", app_java["ConfigBroadcast.java"])
        self.assertIn("implements Settings", app_java["EarshotSettings.java"])
        self.assertIn("SafTransfer", app_java["Refresh.java"])
        self.assertIn("NativeComponents", app_java["Refresh.java"])
        self.assertIn("ShizukuAccess", app_java["Earshot.java"])
        self.assertIn("JsonCodec", app_java["Earshot.java"])
        for component in ("AdaptiveScreen", "screen.openPanel", "Expressive.tile", "Expressive.footer",
                          "Expressive.aboutSheet", "Expressive.shizukuNotice"):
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
        modules = (ROOT / ".gitmodules").read_text("utf-8")
        self.assertIn("https://github.com/Hezric/Sill.git", modules)
        head = ""
        dirty = []
        for line in self._sill_status:
            if line.startswith("# branch.oid "):
                head = line.split(" ", 2)[2].strip()
            elif not line.startswith("# "):
                dirty.append(line)
        self.assertEqual(head, SILL_COMMIT)
        self.assertEqual(dirty, [])

    def test_public_artwork(self):
        from tools.launcher_icon import launcher_svg

        images = ROOT / "docs/images"
        self.assertEqual((images / "icon.svg").read_text("utf8"), launcher_svg(ROOT))
        # Review both themes for private device names before accepting new captures.
        approved = {
            "en": "2fa54ff7dc527b04752aee54da0d3ab5e8cb62e4bce30f293025a6d0d54786be",
            "zh-CN": "5f4294d5af3d04989d9ae590cbabf0b6fc365aee8d71f1c2f59fb4c50474e9b8",
        }
        for locale, digest in approved.items():
            shot = (images / f"status.{locale}.png").read_bytes()
            self.assertEqual(hashlib.sha256(shot).hexdigest(), digest, locale)

    def test_public_inputs(self):
        suspect = re.compile(rb"-----BEGIN [A-Z ]*PRIVATE KEY-----|gh[pousr]_[a-zA-Z0-9]{36}|github_pat_[a-zA-Z0-9_]{82}|(?:[\da-f]{2}:){5}[\da-f]{2}|[A-Z]:\\Users\\", re.I)
        for name in self._tracked_files:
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
                (drawable / source.name).write_text(source.read_text("utf-8"), "utf-8")
            self.assertEqual(list(earshot_canvas_errors(Path(tmp))), [])
            old = drawable / "ic_stat_audio.xml"
            old.write_text(old.read_text("utf-8").replace('height="14.857143dp"', 'height="24dp"')
                           .replace('viewportHeight="14.857143"', 'viewportHeight="24"'), "utf-8")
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
            self.assertNotIn("ic_ui_", (earshot / relative).read_text("utf-8"))
