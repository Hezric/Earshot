<p align="center"><img src="docs/images/icon.svg" alt="Earshot" width="88"></p>
<h1 align="center">Earshot</h1>
<p align="center">A small sign of where the sound goes.</p>
<p align="center">
  <a href="https://github.com/Hezric/Earshot/releases/latest"><img src="https://img.shields.io/github/v/release/Hezric/Earshot?label=APK" alt="Latest APK"></a>
  <a href="https://github.com/Hezric/Earshot/actions/workflows/ci.yml"><img src="https://github.com/Hezric/Earshot/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="MIT"></a>
</p>
<p align="center"><strong>English</strong> · <a href="README.zh-CN.md">简体中文</a></p>

Earshot shows the kind of Bluetooth audio device connected to your phone. A glance at the status bar tells you whether your earbuds, headphones or car stereo are connected. Recognition and your choices stay on the phone. Earshot has no internet permission.

<p align="center"><img src="docs/images/status.en.png" width="435" alt="Earshot recognizes connected earbuds and reports that setup is complete"></p>

## Install

[Download the latest APK](https://github.com/Hezric/Earshot/releases/latest) for Android 12 or later. Check the APK against `SHA256SUMS` before installing. If Android reports a signing mismatch, keep your current installation and check the source.

### Ask an agent

```text
Download the latest Earshot APK and SHA256SUMS from https://github.com/Hezric/Earshot/releases/latest. Verify the hash and confirm my Android device. Install with adb install -r and check adb shell pm path com.hezric.headphonebadge. Stop on a signature mismatch. Never uninstall or ask for a signing key.
```

## Use

Allow Nearby devices, notifications and background use. Connect a Bluetooth audio device. Tap a paired device to pick one of seven icons or return to automatic recognition.

On supported One UI devices, start [Shizuku](https://shizuku.rikka.app/) in ADB mode and grant Earshot access for a direct status icon. Otherwise a silent notification carries the icon. See [compatibility and recovery](docs/features/badge.md).

## Build from source

Use a Git checkout, Python 3.11+, wget, JDK 17 (`JAVA_HOME`), the Android SDK (`ANDROID_HOME`) and platform-tools. Keep your own single-key keystore outside the checkout and retain it for updates.

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python -B -m unittest
python build.py --fetch --keystore /path/to/your.keystore
adb install -r dist/Earshot.apk
```

Enter the password at the prompt. After the first download, `python build.py` runs the tests and builds an unsigned APK offline. See the [Shizuku API license](assets/licenses/Shizuku-API.txt) for bundled dependencies.
