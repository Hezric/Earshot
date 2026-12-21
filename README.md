# Earshot

[简体中文](README_zh-Hans.md) · [![CI](https://github.com/Hezric/Earshot/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Hezric/Earshot/actions/workflows/ci.yml) [![MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

*A small sign of where the sound goes.*

Earshot puts a Bluetooth audio icon in your Android status bar. It knows seven kinds of devices, from earbuds to car stereos. Tap a paired device to choose its icon or go back to automatic recognition. Your choices stay on your phone. Earshot has no internet permission.

## Build and install

Download [Earshot 1.0.0](https://github.com/Hezric/Earshot/releases/tag/v1.0.0) and verify `Earshot-1.0.0.apk` against `SHA256SUMS.txt` before installing. Keep using the same signing key for updates. For a personal build, follow the steps below.

For Android 12 or later, designed for Samsung One UI. Build from a Git checkout with Python 3.11+, wget, JDK 17 (`JAVA_HOME`), Android SDK (`ANDROID_HOME`) and platform-tools. With the SDK command-line tools on your path, run:

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python build.py --fetch --keystore /path/to/your.keystore
adb install -r dist/Earshot.apk
```

Use your own single-key keystore outside the checkout. To create one, run `keytool -genkeypair -keystore /path/to/your.keystore -alias earshot -keyalg RSA -validity 10000`. Keep it for updates. Enter the password when prompted or supply `EARSHOT_STORE_PASS`. If the existing signature differs, stop and keep the installed app.

Open Earshot, allow Nearby devices and notifications, and allow background use. For a direct status icon, start [Shizuku](https://shizuku.rikka.app/) in ADB mode and grant access. Otherwise, allow a silent notification. [Compatibility and behavior](docs/features/badge.md)

## Use with an agent

Copy this into your agent:

```text
Build https://github.com/Hezric/Earshot using the README. Confirm the target device and my local keystore. Run python build.py --fetch --keystore <path> and adb install -r dist/Earshot.apk. Stop on signature mismatch. Never uninstall or print secrets. Verify with adb shell pm path com.hezric.headphonebadge.
```

## Tests

Run `python -B -m unittest` for the catalog and resources. Run `python build.py --fetch` for Java tests and an unsigned APK. After the first download, `python build.py` works offline. Unsigned APKs need signing before installation.

[Contributing](CONTRIBUTING.md) · [MIT](LICENSE) · [Shizuku API license](assets/licenses/Shizuku-API.txt)
