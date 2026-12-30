# /// script
# requires-python = ">=3.11"
# dependencies = []
# ///
"""Run Earshot's static UI lint and four-form foldable geometry gate.

Android force-stops the target package when instrumentation finishes, so the gate
instrumentation captures the app screenshot before returning. The Sill gate still
validates geometry, screenshot dimensions/non-blankness, and composes the matrix.
"""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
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
DEFAULT_TEST_SOURCE = ROOT / "tests/ui_gate"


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
    result.add_argument("--scenario", type=Path, default=DEFAULT_SCENARIO)
    result.add_argument("--test-source", type=Path, default=DEFAULT_TEST_SOURCE)
    result.add_argument("--sdk", default=None)
    result.add_argument("--cores", type=int)
    result.add_argument("--memory", type=int)
    result.add_argument("--port", type=int)
    result.add_argument("--allow-software-gpu", action="store_true")
    return result


def gate_spec(raw):
    spec = json.loads(Path(raw).read_text(encoding="utf8"))
    name = spec.get("name")
    if not isinstance(name, str) or not name:
        raise SystemExit("emulator spec needs a name")
    spec["name"] = name if name.endswith("_UI") else name + "_UI"
    return spec


def main():
    args = parser().parse_args()
    out_dir = args.out_dir.resolve()
    if out_dir == ROOT or out_dir.is_relative_to(ROOT):
        raise SystemExit("--out-dir must be outside the repository")
    if not args.apk.is_file():
        raise SystemExit(f"Missing APK: {args.apk}. Run python build.py first.")
    if not UI_GATE.is_file() or not UI_LINT.is_file():
        raise SystemExit("Missing vendor/sill tools; initialize the pinned submodule.")
    lint_resources()
    before = sha256(args.apk)
    spec = gate_spec(args.spec)
    gate = load_ui_gate()
    with tempfile.TemporaryDirectory(prefix="earshot-ui-spec-") as folder:
        spec_path = Path(folder) / "emulator.json"
        spec_path.write_text(json.dumps(spec, indent=2) + "\n", encoding="utf8", newline="\n")
        command = [
            "--spec", str(spec_path),
            "--apk", str(args.apk),
            "--test-source", str(args.test_source),
            "--scenario", str(args.scenario),
            "--out-dir", str(out_dir),
        ]
        for name in ("sdk",):
            value = getattr(args, name)
            if value is not None:
                command.extend(["--" + name, str(value)])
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
            returncode = gate.run_gate(gate_args)
        finally:
            gate.capture_screenshot = original
    after = sha256(args.apk)
    if after != before:
        print("UI gate failed: unsigned APK changed during the run", file=sys.stderr)
        return 1
    if returncode != 0:
        return returncode
    report = out_dir / "report.json"
    matrix = out_dir / "app-ui-matrix.png"
    if not report.is_file() or not matrix.is_file():
        print("UI gate failed: missing report.json or app-ui-matrix.png", file=sys.stderr)
        return 1
    print(f"APK unchanged: {args.apk} sha256={after}")
    print(f"AVD: {spec['name']}")
    print(f"Matrix: {matrix}")
    print(f"Report: {report}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
