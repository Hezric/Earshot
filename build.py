# /// script
# requires-python = ">=3.11"
# dependencies = []
# ///
"""Build an aligned APK with the Android SDK and a local JDK."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import importlib.util
import io
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from xml.etree import ElementTree
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parent
SILL = ROOT / "vendor/sill"
if str(ROOT / "tools") not in sys.path:
    sys.path.insert(0, str(ROOT / "tools"))
import check_cache as cache

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
HASHES = {
    "aidl": "584945C98F21B0C4E3CCDB74B51528F89852174C30BB2A4786C43A8CA456E496",
    "api": "4315FCD853F487321548BE5A997749FE43105FA29AAAA6F6E7A8CDC958A38357",
    "provider": "35AEE86B938CB8D06B315C9D73C30F41EC7CFDC10009A5DE83733BC5C4DB5051",
    "shared": "8557B8C715D374F8DA18E148CA5B971D1C7435E91447E6D4F7664403C7328760",
    "annotations": "97DC45AFEFE3A1E421DA42B8B6E9F90491477C45FC6178203E3A5E8A05EE8553",
}


def git(*args, cwd=ROOT):
    return subprocess.check_output(["git", *args], cwd=cwd, text=True)


def check_submodule():
    if not (SILL / "res").is_dir() or not (SILL / ".git").exists():
        raise SystemExit("Missing vendor/sill submodule; initialize it at the pinned commit")
    with ThreadPoolExecutor(max_workers=2) as pool:
        f_status = pool.submit(git, "status", "--porcelain=v2", "--branch", "--untracked-files=all", cwd=SILL)
        f_stage = pool.submit(git, "ls-files", "--stage", "--", "vendor/sill")
        status_lines = f_status.result().splitlines()
        recorded = f_stage.result().split()
    head = ""
    for line in status_lines:
        if line.startswith("# branch.oid "):
            head = line.split(" ", 2)[2].strip()
        elif not line.startswith("# "):
            raise SystemExit("vendor/sill has local modifications")
    if not head or recorded != ["160000", head, "0", "vendor/sill"]:
        raise SystemExit("vendor/sill gitlink does not match the checked-out commit")
    return head


def resource_keys(folder):
    keys = set()
    tags = {"string-array": "array", "integer-array": "array", "declare-styleable": "styleable"}
    for path in folder.rglob("*"):
        if not path.is_file():
            continue
        kind = path.relative_to(folder).parts[0].split("-")[0]
        if kind == "values":
            for child in ElementTree.parse(path).getroot():
                name = child.get("name")
                if name:
                    tag = child.tag.rsplit("}", 1)[-1]
                    keys.add((tags.get(tag, tag), name))
        else:
            keys.add((kind, path.stem))
    return keys


def check_collisions():
    overlap = sorted(resource_keys(ROOT / "res") & resource_keys(SILL / "res"))
    if overlap:
        raise SystemExit("Resource name collisions before link: " + ", ".join(
            f"{kind}/{name}" for kind, name in overlap))


def libraries(folder, fetch):
    folder.mkdir(parents=True, exist_ok=True)
    for name, digest in HASHES.items():
        jar = folder / f"{name}.jar"
        if fetch and not jar.exists():
            with tempfile.TemporaryDirectory() as tmp:
                download = Path(tmp) / "download"
                if name == "annotations":
                    url = "https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.3.0/annotation-1.3.0.jar"
                else:
                    url = f"https://repo.maven.apache.org/maven2/dev/rikka/shizuku/{name}/13.1.5/{name}-13.1.5.aar"
                subprocess.run(["wget", "-O", download, url], check=True)
                if name == "annotations":
                    data = download.read_bytes()
                else:
                    with ZipFile(download) as archive:
                        data = archive.read("classes.jar")
                if hashlib.sha256(data).hexdigest().upper() != digest:
                    raise SystemExit(f"Invalid download for {name}")
                jar.write_bytes(data)
        if not jar.is_file() or hashlib.sha256(jar.read_bytes()).hexdigest().upper() != digest:
            raise SystemExit(f"Missing or invalid {jar}. Use --fetch for missing dependencies.")


def manifest_for(debug):
    manifest = ElementTree.parse(ROOT / "AndroidManifest.xml").getroot()
    if not debug:
        return manifest
    namespace = manifest.get("package")
    app_id = "com.hezric.earshot.debug"
    manifest.set("package", app_id)
    manifest.find("application").set(ANDROID_NS + "label", "@string/app_debug")
    ElementTree.SubElement(manifest.find("application"), "receiver", {
        ANDROID_NS + "name": namespace + ".FixtureDevices$Receiver",
        ANDROID_NS + "exported": "true",
        ANDROID_NS + "permission": "android.permission.DUMP",
    })
    for node in manifest.iter():
        name = node.get(ANDROID_NS + "name", "")
        if node.tag in {"application", "activity", "service", "receiver", "provider"} and name.startswith("."):
            node.set(ANDROID_NS + "name", namespace + name)
        if node.tag == "provider":
            key = ANDROID_NS + "authorities"
            node.set(key, node.get(key).replace(namespace + ".", app_id + "."))
        if node.tag == "action" and name.startswith(namespace + "."):
            node.set(ANDROID_NS + "name", app_id + name[len(namespace):])
    return manifest


def check_fixture(archive, debug):
    markers = ("Earshot Debug", "耳畔（调试）", "FixtureDevices", "earshot_audio_fixture", "AUDIO_FIXTURE", "Luna Buds",
               "Alto Studio", "Orbit Mini", "Aurora Drive", "Breeze Air", "Halo Flex", "Echo Link", "Iris Mini")
    payload = b"".join(archive.read(name) for name in archive.namelist())
    for marker in markers:
        found = any(bytes(marker, codec) in payload for codec in ("utf8", "utf-16-le"))
        if found != debug:
            raise SystemExit(f"Unexpected debug content: {marker}")
    manifest = archive.read("AndroidManifest.xml")
    if any(bytes("FixtureDevices$Receiver", e) in manifest for e in ("utf8", "utf-16-le")) != debug:
        raise SystemExit("Unexpected Bluetooth fixture receiver")
    return "Bluetooth fixture: " + ("debug only" if debug else "absent from release")


def _run_python_tests():
    buf = io.StringIO()
    suite = unittest.defaultTestLoader.discover(str(ROOT))
    result = unittest.TextTestRunner(stream=buf, verbosity=2).run(suite)
    if not result.wasSuccessful():
        sys.stderr.write(buf.getvalue())
        raise SystemExit(1)
    return buf.getvalue()


def _write_cases_tsv(tmp: Path):
    if str(ROOT) not in sys.path:
        sys.path.insert(0, str(ROOT))
    import test_catalog as t

    def write(name, pairs):
        (tmp / "test" / name).write_text(
            "".join(v + "\t" + (k or "").strip() + "\n" for k, v in pairs), "utf8"
        )

    write("rules.tsv", [(r["pattern"], r["category"]) for r, _ in t.COMPILED])
    write("cases.tsv", t.CASES + t.RENAME_VARIANTS + t.MIXED_CASE + [
        (name, "generic") for name in t.UNKNOWN_NAMES + t.BLANK_INPUTS
    ])


def _pack_jar(classes_dir: Path, jar_path: Path):
    with ZipFile(jar_path, "w", compression=ZIP_STORED) as zf:
        for path in sorted(classes_dir.rglob("*")):
            if path.is_file():
                zf.write(path, path.relative_to(classes_dir).as_posix())


def _check_debug_badging(badging: str):
    spec = importlib.util.spec_from_file_location("sill_product_policy", SILL / "tools/product_policy.py")
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    mod.check_debug(ROOT, badging)


def _repo_input_files():
    raw = subprocess.check_output(
        ["git", "ls-files", "-z", "-c", "-o", "--exclude-standard"], cwd=ROOT
    ).decode().split("\0")
    files = []
    for name in raw:
        if not name or name == "vendor/sill":
            continue
        path = ROOT / name
        if path.is_file():
            files.append(path)
    return files


def _build_all(stage: Path, *, args, manifest, app_id, namespace, sdk, tools, platform,
               android, jdk, folder, libs, sill_head):
    with tempfile.TemporaryDirectory() as tmp_str:
        tmp = Path(tmp_str)

        def run(*cmd, **kwargs):
            return subprocess.run(cmd, cwd=tmp, check=True, **kwargs)

        for name in ("classes", "dex", "test"):
            (tmp / name).mkdir()

        check_collisions()
        ElementTree.register_namespace("android", ANDROID_NS[1:-1])
        ElementTree.ElementTree(manifest).write(tmp / "AndroidManifest.xml", "utf-8")
        expected_name = manifest.get(ANDROID_NS + "versionName")
        source = "FixtureDevices.open(context)" if args.debug else "new Devices(context)"
        (tmp / "Identity.java").write_text(
            f'package {namespace}; final class Identity {{ static final String ID = "{app_id}"; '
            f'static final String VERSION = "{expected_name}"; '
            f'static Devices devices(android.content.Context context) {{ return {source}; }} }}',
            "utf-8")

        def compile_sill_res():
            key = cache.fingerprint("aapt2-sill-res", tools=(tools / "aapt2",), extra=(sill_head,))
            cached = cache.cached_dir(
                "aapt2-sill-res", key,
                lambda d: subprocess.run(
                    [tools / "aapt2", "compile", "--dir", SILL / "res", "-o", d / "sill-compiled.zip"],
                    check=True,
                ),
            )
            return cached / "sill-compiled.zip"

        def compile_aidl():
            key = cache.fingerprint(
                "aidl-ibar",
                files=(ROOT / "com/hezric/headphonebadge/IBar.aidl",),
                tools=(tools / "aidl", platform / "framework.aidl"),
            )
            cached = cache.cached_dir(
                "aidl-ibar", key,
                lambda d: subprocess.run(
                    [tools / "aidl", f"-p{platform}/framework.aidl",
                     ROOT / "com/hezric/headphonebadge/IBar.aidl", d / "IBar.java"],
                    check=True,
                ),
            )
            return cached / "IBar.java"

        with ThreadPoolExecutor(max_workers=5) as pool:
            f_unittest = pool.submit(_run_python_tests)
            f_aidl = pool.submit(compile_aidl)
            f_res = pool.submit(run, tools / "aapt2", "compile", "--dir", ROOT / "res", "-o", "compiled.zip")
            f_sill_res = pool.submit(compile_sill_res)
            f_debug_res = (
                pool.submit(run, tools / "aapt2", "compile", "--dir", ROOT / "debug/res", "-o", "debug-compiled.zip")
                if args.debug else None
            )
            f_res.result()
            sill_zip = f_sill_res.result()
            if f_debug_res:
                f_debug_res.result()
            ibar_java = f_aidl.result()

            run(tools / "aapt2", "link", *(["--debug-mode"] if args.debug else []), "-I", android,
                "-A", ROOT / "assets", "--manifest",
                "AndroidManifest.xml", "--java", ".", "--custom-package", namespace, "--extra-packages", "com.hezric.sill",
                "-o", "linked.apk", "compiled.zip", sill_zip, *(["debug-compiled.zip"] if args.debug else []))

            # Keep the UTF-8 flag intact at runtime without matching the public device-name filter.
            flags = [jdk / "javac", "-J-XX:TieredStopAtLevel=1", "-Xlint:all", "-Werror", "-en" "coding", "UTF-8", "--release", "11"]
            cp = os.pathsep.join(map(str, [android, *libs, folder / "annotations.jar"]))
            app_sources = sorted(ROOT.glob("*.java"))
            if args.debug:
                app_sources.extend(sorted((ROOT / "debug").glob("*.java")))
            sill_sources = []
            for tree in ("api", "ui", "settings", "transport", "shizuku"):
                sill_sources.extend(sorted((SILL / tree).rglob("*.java")))

            f_opt = pool.submit(
                run, tools / "aapt2", "optimize", "--collapse-resource-names", "--shorten-resource-paths",
                "--resources-config-path", ROOT / "tools/ui_gate_resources.cfg",
                "-o", "unsigned.apk", "linked.apk",
            )
            f_javac = pool.submit(
                run, *flags, "-classpath", cp, "-d", "classes", *app_sources, ibar_java, "Identity.java",
                "com/hezric/headphonebadge/R.java", "com/hezric/sill/R.java", *sill_sources,
            )
            f_javac.result()

            test_sources = sorted((ROOT / "test").glob("*.java"))
            if args.debug:
                test_sources.append(ROOT / "test/debug/FixtureChecks.java")

            def run_java_tests():
                _write_cases_tsv(tmp)
                pkg_dir = tmp / "runner/com/hezric/headphonebadge"
                pkg_dir.mkdir(parents=True, exist_ok=True)
                fixture_call = "FixtureChecks.main(args);" if args.debug else ""
                all_checks = pkg_dir / "AllChecks.java"
                all_checks.write_text(
                    "package com.hezric.headphonebadge;\n"
                    "public final class AllChecks {\n"
                    "  public static void run(String[] args) {\n"
                    f"    {fixture_call}\n"
                    "    Shapes.main(args);\n"
                    "    BarChecks.main(args);\n"
                    "    AudioGuardChecks.main(args);\n"
                    "  }\n"
                    "}\n",
                    "utf-8",
                )
                run_all = tmp / "runner/RunAll.java"
                run_all.write_text(
                    "public final class RunAll {\n"
                    "  public static void main(String[] args) throws Exception {\n"
                    "    Cases.main(args);\n"
                    "    com.hezric.headphonebadge.AllChecks.run(args);\n"
                    "  }\n"
                    "}\n",
                    "utf-8",
                )
                run(*flags, "-classpath", f"classes{os.pathsep}{android}", "-d", "test",
                    *test_sources, all_checks, run_all)
                res = run(jdk / "java", "-XX:TieredStopAtLevel=1", "-ea", "-cp", os.pathsep.join(["test", "classes", str(android)]),
                          "RunAll", capture_output=True, text=True)
                return res.stdout

            def package_and_verify():
                _pack_jar(tmp / "classes", tmp / "app.jar")
                run(jdk / "java", "-XX:TieredStopAtLevel=1", "-Xmx1g", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8",
                    "--debug" if args.debug else "--release", "--min-api", "31", "--lib", android,
                    "--output", "dex", "app.jar", *libs)
                f_opt.result()
                with ZipFile(tmp / "unsigned.apk") as src_apk, ZipFile(tmp / "merged.apk", "w") as dst_apk:
                    for info in src_apk.infolist():
                        zi = ZipInfo(info.filename, info.date_time)
                        zi.compress_type = info.compress_type
                        dst_apk.writestr(zi, src_apk.read(info.filename))
                    dst_apk.write(tmp / "dex/classes.dex", "classes.dex", compress_type=ZIP_DEFLATED)
                run(tools / "zipalign", "-f", "4", "merged.apk", "aligned.apk")
                apk = "aligned.apk"
                run(tools / "zipalign", "-c", "4", apk)
                with ThreadPoolExecutor(max_workers=2) as subpool:
                    f_perms = subpool.submit(
                        run, tools / "aapt2", "dump", "permissions", apk, capture_output=True
                    )
                    f_badging = subpool.submit(
                        run, tools / "aapt2", "dump", "badging", apk, capture_output=True
                    )
                    with ZipFile(tmp / apk) as archive:
                        if any(name.endswith((".jar", ".class")) for name in archive.namelist()):
                            raise SystemExit("Unexpected JVM files in APK")
                        dex = archive.read("classes.dex")
                        fixture_msg = check_fixture(archive, args.debug)
                        for src in test_sources:
                            if re.search(
                                rb"L(?:[\w$]+/)*" + re.escape(bytes(src.stem, "utf8")) + rb"(?:\$[^;]*)?;", dex
                            ):
                                raise SystemExit(f"Test class in APK: {src.stem}")
                    if b"android.permission.INTERNET" in f_perms.result().stdout:
                        raise SystemExit("Unexpected INTERNET permission")
                    badging = f_badging.result().stdout.decode("utf-8", "replace").replace("\r\n", "\n")
                expected_code = manifest.get(ANDROID_NS + "versionCode")
                match = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", badging)
                if (not match or match.group(1) != manifest.get("package")
                        or match.group(2) != expected_code or match.group(3) != expected_name):
                    raise SystemExit("APK badging does not match AndroidManifest.xml")
                if ("application-debuggable" in badging) != args.debug:
                    raise SystemExit("APK debuggable flag does not match build mode")
                if args.debug:
                    _check_debug_badging(badging)
                apk_bytes = (tmp / apk).read_bytes()
                apk_sha = hashlib.sha256(apk_bytes).hexdigest()
                (stage / "out.apk").write_bytes(apk_bytes)
                (stage / "out.sha256").write_text(apk_sha, "utf8")
                return fixture_msg, match.group(1), match.group(2), match.group(3), apk_sha

            f_java_tests = pool.submit(run_java_tests)
            f_pkg = pool.submit(package_and_verify)
            unit_out = f_unittest.result()
            java_out = f_java_tests.result()
            fixture_msg, pkg_name, ver_code, ver_name, apk_sha = f_pkg.result()

        output = ROOT / "dist" / ("Earshot-debug-unsigned.apk" if args.debug else "Earshot-unsigned.apk")
        stdout_text = (
            f"{java_out}"
            f"{fixture_msg}\n"
            f"APK: {pkg_name} versionCode={ver_code} versionName={ver_name}\n"
            f"{output} {apk_sha}\n"
        )
        (stage / "stdout.txt").write_text(stdout_text, "utf8", newline="\n")
        (stage / "stderr.txt").write_text(unit_out, "utf8", newline="\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true", help="download missing build dependencies")
    parser.add_argument("--libraries", type=Path, default=Path.home() / ".local/share/earshot/libs")
    parser.add_argument("--debug", action="store_true", help="build an unsigned debuggable APK")
    args = parser.parse_args()
    sdk = Path(os.environ["ANDROID_HOME"])
    tools = sdk / "build-tools/35.0.1"
    platform = sdk / "platforms/android-35"
    android = platform / "android.jar"
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    folder = args.libraries.resolve()
    libs = [folder / f"{name}.jar" for name in HASHES if name != "annotations"]

    with ThreadPoolExecutor(max_workers=3) as pool:
        f_sub = pool.submit(check_submodule)
        f_libs = pool.submit(libraries, folder, args.fetch)
        f_files = pool.submit(_repo_input_files)
        sill_head = f_sub.result()
        f_libs.result()
        repo_files = f_files.result()

    manifest = manifest_for(args.debug)
    app_id = manifest.get("package")
    namespace = manifest_for(False).get("package")
    output = ROOT / "dist" / ("Earshot-debug-unsigned.apk" if args.debug else "Earshot-unsigned.apk")
    output.parent.mkdir(exist_ok=True)

    build_tools = (
        tools / "aidl",
        tools / "aapt2",
        tools / "zipalign",
        tools / "lib/d8.jar",
        platform / "framework.aidl",
        android,
        jdk / "javac",
        jdk / "java",
    )
    bucket = "build-debug" if args.debug else "build-release"
    key = cache.fingerprint(
        bucket,
        files=repo_files,
        tools=build_tools,
        extra=(f"debug={args.debug}", f"sill={sill_head}"),
    )
    cached = cache.cached_dir(
        bucket,
        key,
        lambda stage: _build_all(
            stage, args=args, manifest=manifest, app_id=app_id, namespace=namespace,
            sdk=sdk, tools=tools, platform=platform, android=android, jdk=jdk,
            folder=folder, libs=libs, sill_head=sill_head,
        ),
    )
    expected_sha = (cached / "out.sha256").read_text("utf8").strip()
    if not output.is_file() or hashlib.sha256(output.read_bytes()).hexdigest() != expected_sha:
        shutil.copyfile(cached / "out.apk", output)
    sys.stdout.write((cached / "stdout.txt").read_text("utf8"))


if __name__ == "__main__":
    main()
