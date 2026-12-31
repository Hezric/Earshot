# /// script
# requires-python = ">=3.11"
# dependencies = []
# ///
"""Run Earshot's static UI lint and four-form foldable geometry gate.

Android force-stops the target package when instrumentation finishes, so the gate
instrumentation captures the app screenshot before returning. The Sill gate still
validates geometry, screenshot dimensions/non-blankness, and composes the matrix.
The main screen and Sound guard subpage are separate scenarios, each covering the
four required form factors, for eight cells total.
"""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parent.parent
SILL = ROOT / "vendor/sill"
UI_GATE = SILL / "tools/ui_gate.py"
UI_LINT = SILL / "tools/ui_lint.py"
DEFAULT_APK = ROOT / "dist/Earshot-unsigned.apk"
DEFAULT_SPEC = ROOT / "qa/emulator.json"
DEFAULT_SCENARIO = ROOT / "tests/ui_gate/scenario.json"
DEFAULT_SOUND_GUARD = ROOT / "tests/ui_gate/sound_guard.json"
DEFAULT_TEST_SOURCE = ROOT / "tests/ui_gate"
DEFAULT_SCENARIOS = (("main", DEFAULT_SCENARIO), ("sound_guard", DEFAULT_SOUND_GUARD))
ENV_HOME_VARS = ("ANDROID_AVD_HOME", "ANDROID_USER_HOME", "ANDROID_EMULATOR_HOME",
                 "ANDROID_ADB_SERVER_PORT", "ADB_LOCAL_TRANSPORT_MAX_PORT")


def sha256(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def load_ui_lint():
    spec = importlib.util.spec_from_file_location("sill_ui_lint", UI_LINT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def lint_resources():
    lint = load_ui_lint()
    paths = [ROOT / "res", ROOT / "debug/res"]
    findings = lint.lint_paths(paths)
    if findings:
        for finding in findings:
            print(finding, file=sys.stderr)
        raise SystemExit("UI lint failed")
    print("UI lint passed")


def load_ui_gate():
    spec = importlib.util.spec_from_file_location("sill_ui_gate", UI_GATE)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def capture_instrumented(tools, serial, destination):
    destination = Path(destination)
    cell = destination.stem
    remote = f"/data/local/tmp/earshot-{cell}.png"
    adb = str(tools["adb"])
    pulled = subprocess.run(
        [adb, "-s", serial, "pull", remote, str(destination)],
        capture_output=True, text=True, timeout=60,
    )
    if pulled.returncode != 0 or not destination.is_file():
        raise RuntimeError(
            f"missing in-app screenshot for {cell}: {pulled.stderr.strip() or pulled.stdout.strip()}"
        )
    subprocess.run([adb, "-s", serial, "shell", "rm", "-f", remote],
                   capture_output=True, text=True, timeout=30)
    return destination.read_bytes()


def parser():
    result = argparse.ArgumentParser(description=__doc__)
    result.add_argument("--out-dir", required=True, type=Path)
    result.add_argument("--apk", type=Path, default=DEFAULT_APK)
    result.add_argument("--spec", type=Path, default=DEFAULT_SPEC)
    result.add_argument("--scenario", action="append", type=Path, default=None,
                        help="scenario file; repeatable (default: main and sound_guard)")
    result.add_argument("--test-source", type=Path, default=DEFAULT_TEST_SOURCE)
    result.add_argument("--sdk", default=None)
    result.add_argument("--cores", type=int)
    result.add_argument("--memory", type=int)
    result.add_argument("--port", type=int, default=5586,
                        help="isolated emulator console port (default: 5586)")
    result.add_argument("--allow-software-gpu", action="store_true")
    return result


def gate_spec(raw):
    spec = json.loads(Path(raw).read_text("utf8"))
    if spec.get("name") != "Earshot":
        raise SystemExit("emulator spec must use the Earshot AVD name")
    return spec


def scenario_paths(args):
    if not args.scenario:
        return list(DEFAULT_SCENARIOS)
    paths = []
    for path in args.scenario:
        if not path.is_file():
            raise SystemExit(f"Missing scenario: {path}")
        paths.append((path.stem, path))
    return paths


def prepare_output(out_dir, scenarios):
    out_dir = Path(out_dir)
    if out_dir.exists() or out_dir.is_symlink():
        if not out_dir.is_dir():
            raise SystemExit(f"Refusing to use output path that is not a directory: {out_dir}")
        try:
            existing = sorted(entry.name for entry in out_dir.iterdir())
        except OSError as error:
            raise SystemExit(f"Cannot inspect output directory {out_dir}: {error}") from error
        if existing:
            preview = ", ".join(existing[:3])
            raise SystemExit(
                f"Refusing to overwrite non-empty output directory: {out_dir} ({preview})")
    for label, _ in scenarios:
        target = out_dir / label
        if target.exists() or target.is_symlink():
            raise SystemExit(f"Refusing to overwrite existing scenario output: {target}")


def run_scenario(gate, args, spec_path, scenario_path, out_dir):
    command = [
        "--spec", str(spec_path),
        "--apk", str(args.apk),
        "--test-source", str(args.test_source),
        "--scenario", str(scenario_path),
        "--out-dir", str(out_dir),
    ]
    if args.sdk is not None:
        command.extend(["--sdk", str(args.sdk)])
    for name in ("cores", "memory", "port"):
        value = getattr(args, name)
        if value is not None:
            command.extend(["--" + name, str(value)])
    if args.allow_software_gpu:
        command.append("--allow-software-gpu")
    gate_args = gate.build_parser().parse_args(command)
    original = gate.capture_screenshot
    gate.capture_screenshot = capture_instrumented
    try:
        return gate.run_gate(gate_args)
    finally:
        gate.capture_screenshot = original


def free_port():
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as probe:
        probe.bind(("127.0.0.1", 0))
        return probe.getsockname()[1]


def adb_binary(args):
    sdk = args.sdk or os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    if not sdk:
        return None
    found = shutil.which("adb", path=str(Path(sdk) / "platform-tools"))
    return Path(found) if found else None


def stop_isolated_adb(args, port):
    if port is None:
        return
    adb = adb_binary(args)
    if adb is None:
        return
    environment = dict(os.environ)
    environment["ANDROID_ADB_SERVER_PORT"] = str(port)
    try:
        subprocess.run([str(adb), "-P", str(port), "kill-server"], env=environment,
                       capture_output=True, timeout=30)
    except (OSError, subprocess.SubprocessError):
        pass


def main(argv=None):
    args = parser().parse_args(argv)
    out_dir = args.out_dir.resolve()
    if out_dir == ROOT or out_dir.is_relative_to(ROOT):
        raise SystemExit("--out-dir must be outside the repository")
    scenarios = scenario_paths(args)
    prepare_output(out_dir, scenarios)
    if not args.apk.is_file():
        raise SystemExit(f"Missing APK: {args.apk}. Run python build.py first.")
    if not UI_GATE.is_file() or not UI_LINT.is_file():
        raise SystemExit("Missing vendor/sill tools; initialize the pinned submodule.")
    lint_resources()
    before = sha256(args.apk)
    spec = gate_spec(args.spec)
    gate = load_ui_gate()
    summaries = []
    all_ok = True
    saved_environment = {name: os.environ.get(name) for name in ENV_HOME_VARS}
    adb_server_port = None
    try:
        with tempfile.TemporaryDirectory(prefix="earshot-ui-home-",
                                         ignore_cleanup_errors=True) as home:
            android_home = Path(home) / "android"
            (android_home / "avd").mkdir(parents=True)
            os.environ["ANDROID_USER_HOME"] = str(android_home)
            os.environ["ANDROID_AVD_HOME"] = str(android_home / "avd")
            os.environ["ANDROID_EMULATOR_HOME"] = str(android_home)
            adb_server_port = free_port()
            os.environ["ANDROID_ADB_SERVER_PORT"] = str(adb_server_port)
            # Prevent the isolated adb server from discovering other local emulators.
            os.environ["ADB_LOCAL_TRANSPORT_MAX_PORT"] = "0"
            with tempfile.TemporaryDirectory(prefix="earshot-ui-spec-",
                                             ignore_cleanup_errors=True) as folder:
                spec_path = Path(folder) / "emulator.json"
                spec_path.write_text(json.dumps(spec, indent=2) + "\n", "utf8", newline="\n")
                for label, scenario_path in scenarios:
                    out = out_dir / label
                    returncode = run_scenario(gate, args, spec_path, scenario_path, out)
                    report_path = out / "report.json"
                    matrix_path = out / "app-ui-matrix.png"
                    summary = {
                        "name": label,
                        "scenario": scenario_path.as_posix(),
                        "ok": False,
                        "returncode": returncode,
                        "report": report_path.relative_to(out_dir).as_posix(),
                        "matrix": matrix_path.relative_to(out_dir).as_posix(),
                        "cells": [],
                    }
                    if report_path.is_file():
                        report = json.loads(report_path.read_text("utf8"))
                        summary["ok"] = bool(report.get("ok"))
                        summary["cells"] = [
                            {"name": cell.get("name"), "ok": bool(cell.get("ok"))}
                            for cell in report.get("cells", [])
                        ]
                    summaries.append(summary)
                    if returncode != 0 or not summary["ok"]:
                        all_ok = False
                        break
    finally:
        stop_isolated_adb(args, adb_server_port)
        for name, value in saved_environment.items():
            if value is None:
                os.environ.pop(name, None)
            else:
                os.environ[name] = value
    after = sha256(args.apk)
    if after != before:
        print("UI gate failed: unsigned APK changed during the run", file=sys.stderr)
        all_ok = False
    cells = [cell for summary in summaries for cell in summary["cells"]]
    passed = sum(1 for cell in cells if cell["ok"])
    aggregate = {
        "schema_version": 1,
        "ok": all_ok and len(cells) == 4 * len(scenarios) and passed == len(cells),
        "total_cells": 4 * len(scenarios),
        "passed_cells": passed,
        "scenarios": summaries,
    }
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / "report.json").write_text(
        json.dumps(aggregate, indent=2) + "\n", "utf8", newline="\n")
    if not aggregate["ok"]:
        return 1
    print(f"APK unchanged: {args.apk} sha256={after}")
    print(f"AVD: {spec['name']} (isolated temporary AVD home)")
    for summary in summaries:
        scenario_passed = sum(1 for cell in summary["cells"] if cell["ok"])
        print(f"{summary['name']}: {scenario_passed}/4 PASS "
              f"matrix={out_dir / summary['matrix']} report={out_dir / summary['report']}")
    print(f"UI gate passed: {passed}/{aggregate['total_cells']} cells")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
