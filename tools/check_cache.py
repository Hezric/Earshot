# /// script
# requires-python = ">=3.11"
# dependencies = []
# ///
"""Content-addressed local build and verification cache for Earshot."""
import atexit
from hashlib import sha256
import os
from pathlib import Path
import shutil
import sys
import tempfile
import threading

ROOT = Path(__file__).resolve().parents[1]
CACHE_ROOT = Path.home() / ".cache" / "earshot" / "check-cache"
_SELF = Path(__file__).resolve()
_LOCKS_GUARD = threading.Lock()
_STEP_LOCKS: dict[str, threading.Lock] = {}


def enabled() -> bool:
    return os.environ.get("EARSHOT_NO_CACHE") != "1"


def _step_lock(name: str) -> threading.Lock:
    with _LOCKS_GUARD:
        lock = _STEP_LOCKS.get(name)
        if lock is None:
            lock = threading.Lock()
            _STEP_LOCKS[name] = lock
        return lock


def _resolve_tool(path: Path) -> Path:
    found = shutil.which(str(path))
    return Path(found).resolve() if found else path.resolve()


def fingerprint(name: str, *, files=(), dirs=(), tools=(), extra=()) -> str:
    h = sha256()
    h.update(bytes(f"v1|{name}|{os.name}|{sys.version_info[0]}.{sys.version_info[1]}\0", "utf8"))
    for item in extra:
        h.update(bytes(f"E|{item}\0", "utf8"))
    for tool in tools:
        resolved = _resolve_tool(Path(tool))
        st = resolved.stat()
        h.update(bytes(f"T|{resolved}|{st.st_size}|{st.st_mtime_ns}\0", "utf8"))
    seen: dict[str, Path] = {}
    for path in (_SELF, *(Path(p) for p in files)):
        resolved = path.resolve()
        try:
            rel = resolved.relative_to(ROOT).as_posix()
        except ValueError:
            rel = resolved.as_posix()
        seen[rel] = resolved
    for directory in dirs:
        base = Path(directory).resolve()
        if base.is_dir():
            for child in base.rglob("*"):
                if child.is_file():
                    rel = f"D:{base.name}/{child.relative_to(base).as_posix()}"
                    seen[rel] = child
    for rel in sorted(seen):
        data = seen[rel].read_bytes()
        h.update(bytes(f"F|{rel}|{len(data)}\0", "utf8"))
        h.update(data)
    return h.hexdigest()[:24]


def _prune(bucket: Path, keep: str) -> None:
    if not bucket.is_dir():
        return
    for entry in bucket.iterdir():
        if entry.name != keep and not entry.name.startswith("tmp-"):
            shutil.rmtree(entry, ignore_errors=True)


def cached_dir(name: str, key: str, builder) -> Path:
    if not enabled():
        work = Path(tempfile.mkdtemp(prefix=f"earshot-{name}-"))
        atexit.register(shutil.rmtree, work, True)
        builder(work)
        return work
    bucket = CACHE_ROOT / name
    target = bucket / key
    marker = target / ".ok"
    if marker.is_file():
        return target
    with _step_lock(name):
        if marker.is_file():
            return target
        bucket.mkdir(parents=True, exist_ok=True)
        stage = Path(tempfile.mkdtemp(prefix="tmp-", dir=bucket))
        try:
            builder(stage)
            (stage / ".ok").write_text("ok\n", "utf8")
            try:
                stage.rename(target)
            except OSError:
                if not marker.is_file():
                    raise
                shutil.rmtree(stage, ignore_errors=True)
        except BaseException:
            shutil.rmtree(stage, ignore_errors=True)
            raise
        _prune(bucket, key)
        return target


def cached_run(name: str, key: str, runner) -> str:
    if not enabled():
        return runner()
    bucket = CACHE_ROOT / name
    target = bucket / key
    out_file = target / "stdout.txt"
    if out_file.is_file():
        return out_file.read_text("utf8")
    with _step_lock(name):
        if out_file.is_file():
            return out_file.read_text("utf8")
        output = runner()
        bucket.mkdir(parents=True, exist_ok=True)
        stage = Path(tempfile.mkdtemp(prefix="tmp-", dir=bucket))
        try:
            (stage / "stdout.txt").write_text(output, "utf8", newline="\n")
            try:
                stage.rename(target)
            except OSError:
                if not out_file.is_file():
                    raise
                shutil.rmtree(stage, ignore_errors=True)
        except BaseException:
            shutil.rmtree(stage, ignore_errors=True)
            raise
        _prune(bucket, key)
        return output
