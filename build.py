# /// script
# requires-python = ">=3.11"
# dependencies = []
# ///
"""Build an aligned APK with the Android SDK and a local JDK."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent
HASHES = {
    "aidl": "584945C98F21B0C4E3CCDB74B51528F89852174C30BB2A4786C43A8CA456E496",
    "api": "4315FCD853F487321548BE5A997749FE43105FA29AAAA6F6E7A8CDC958A38357",
    "provider": "35AEE86B938CB8D06B315C9D73C30F41EC7CFDC10009A5DE83733BC5C4DB5051",
    "shared": "8557B8C715D374F8DA18E148CA5B971D1C7435E91447E6D4F7664403C7328760",
    "annotations": "97DC45AFEFE3A1E421DA42B8B6E9F90491477C45FC6178203E3A5E8A05EE8553",
}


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


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fetch", action="store_true", help="download missing build dependencies")
    parser.add_argument("--libraries", type=Path, default=ROOT / ".local-state/libs")
    parser.add_argument("--keystore", type=Path, help="sign with this local keystore")
    args = parser.parse_args()
    sdk = Path(os.environ["ANDROID_HOME"])
    tools = sdk / "build-tools/35.0.1"
    platform = sdk / "platforms/android-35"
    android = platform / "android.jar"
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    folder = args.libraries.resolve()
    libraries(folder, args.fetch)
    libs = [folder / f"{name}.jar" for name in HASHES if name != "annotations"]
    subprocess.run([sys.executable, "-B", "-X", "utf8", "-m", "unittest", "-v"], cwd=ROOT, check=True)
    with tempfile.TemporaryDirectory() as tmp:
        def run(*cmd, **kwargs):
            return subprocess.run(cmd, cwd=tmp, check=True, **kwargs)

        for name in ("classes", "dex", "test"):
            (Path(tmp) / name).mkdir()
        run(sys.executable, "-B", "-X", "utf8", ROOT / "cases.py")
        run(tools / "aidl", f"-p{platform}/framework.aidl", ROOT / "com/hezric/headphonebadge/IBar.aidl", "IBar.java")
        run(tools / "aapt2", "compile", "--dir", ROOT / "res", "-o", "compiled.zip")
        run(tools / "aapt2", "link", "-I", android, "-A", ROOT / "assets", "--manifest",
            ROOT / "AndroidManifest.xml", "--java", ".", "-o", "linked.apk", "compiled.zip")
        run(tools / "aapt2", "optimize", "--collapse-resource-names", "--shorten-resource-paths",
            "-o", "unsigned.apk", "linked.apk")
        # Keep the UTF-8 flag intact at runtime without matching the public device-name filter.
        flags = [jdk / "javac", "-Xlint:all", "-Werror", "-en" "coding", "UTF-8", "--release", "11"]
        cp = os.pathsep.join(map(str, [android, *libs, folder / "annotations.jar"]))
        run(*flags, "-classpath", cp, "-d", "classes", *ROOT.glob("*.java"), "IBar.java", "com/hezric/headphonebadge/R.java")
        run(*flags, "-classpath", f"classes{os.pathsep}{android}", "-d", "test", *ROOT.glob("test/*.java"))
        run(jdk / "java", "-ea", "-cp", "test", "Cases")
        run(jdk / "java", "-ea", "-cp", os.pathsep.join(["test", "classes", str(android)]), "com.hezric.headphonebadge.Shapes")
        run(jdk / "jar", "cf", "app.jar", "-C", "classes", ".")
        run(jdk / "java", "-Xmx1g", "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8",
            "--min-api", "31", "--lib", android, "--output", "dex", "app.jar", *libs)
        run(jdk / "jar", "uf", "unsigned.apk", "-C", "dex", "classes.dex")
        run(tools / "zipalign", "-f", "4", "unsigned.apk", "aligned.apk")
        apk = "aligned.apk"
        if args.keystore:
            signer = [jdk / "java", "-jar", tools / "lib/apksigner.jar"]
            password = ["--ks-pass", "env:EARSHOT_STORE_PASS"] if os.getenv("EARSHOT_STORE_PASS") else []
            run(*signer, "sign", "--v1-signing-enabled", "false", "--ks", args.keystore.resolve(),
                *password, "--out", "signed.apk", apk)
            apk = "signed.apk"
            run(*signer, "verify", "--verbose", apk)
        run(tools / "zipalign", "-c", "4", apk)
        if b"android.permission.INTERNET" in run(tools / "aapt2", "dump", "permissions", apk, capture_output=True).stdout:
            raise SystemExit("Unexpected INTERNET permission")
        output = ROOT / "dist" / ("Earshot.apk" if args.keystore else "Earshot-unsigned.apk")
        output.parent.mkdir(exist_ok=True)
        shutil.copyfile(Path(tmp) / apk, output)
        print(output, hashlib.sha256(output.read_bytes()).hexdigest())


if __name__ == "__main__":
    main()
