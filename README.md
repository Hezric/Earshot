<p align="center"><img src="docs/images/icon.svg" alt="Earshot" width="88"></p>
<h1 align="center">Earshot</h1>
<p align="center">A small sign of where the sound goes.</p>
<p align="center">
  <a href="https://github.com/Hezric/Earshot/releases/latest"><img src="https://img.shields.io/github/v/release/Hezric/Earshot?label=APK" alt="Latest APK"></a>
  <a href="https://github.com/Hezric/Earshot/actions/workflows/ci.yml"><img src="https://github.com/Hezric/Earshot/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="MIT"></a>
</p>
<p align="center"><strong>English</strong> · <a href="README.zh-CN.md">简体中文</a></p>

You’ve put in your earbuds. Is your phone still connected to the car?

**How Earshot differs from a standard Bluetooth indicator**

A standard Bluetooth icon only tells you there’s a connection. Earshot shows **what’s connected** in the status bar, remembers your corrections and switches icons when you change devices.

<p align="center"><img src="docs/images/status.en.png" width="840" alt="Earshot in light and dark mode, with Luna Buds recognized as earbuds and the status icon on the right in a two-column layout"></p>

## Install

On Android 12 or later, we recommend [Obtainium](https://github.com/ImranR98/Obtainium). Add `https://github.com/Hezric/Earshot` to install Earshot and enable automatic updates where supported. Or [download the latest APK](https://github.com/Hezric/Earshot/releases/latest).

## Use

Allow **Nearby devices** to read device names. If updates lag, allow background use.

- **Device type** starts with **Automatic**. To correct a match, choose Earbuds, Over-ear, Open-ear, Neckband, Speaker, Car or Other audio.
- **Remembered devices** shows as many entries as fit. Tap a device to change its icon or reset it to Automatic. Choose Ignore to keep a device out of the status bar; its row stays marked Ignored and can be restored at any time. **View all** opens the full list. Deleting an entry keeps the Bluetooth pairing.
- **Status bar icon** starts **Off**. Choose **Left** for a silent notification, or **Right** for a native icon on [supported phones](docs/features/badge.md). Left needs notification access. Right needs [Shizuku](https://shizuku.rikka.app/) running in ADB mode and your permission.
- **Sound guard** opens from its own row as a bottom sheet anchored to the right pane on wide screens and the bottom of the screen on narrow screens. **Mute speaker on disconnect** is on by default: when Bluetooth audio drops back to the phone speaker, media volume is set to zero once, and raising it yourself afterwards is respected. **Auto-lower volume on connect** is on by default: when a Bluetooth audio device connects, media volume at or above the trigger (60% by default) is lowered once to the target (20% by default), and later changes are left alone. **Cap Bluetooth max volume** is off by default: when on, it holds media volume at or below the cap (60% by default, adjustable from 20% to 90%) while Bluetooth audio is active, even after later volume changes. While any guard is on, a shield sits behind the main badge silhouette; when all are off, the standard badge returns.

## Backup and privacy

Settings is on the right, or behind the top-right gear on narrow screens. Tap **About** at the bottom of the main screen to see the version and GitHub link. Under **Backup**, export your manual icon choices and sound guard settings, or import a file to replace them. Keep the file private because it contains Bluetooth addresses.

Earshot recognizes devices on your phone and has no internet permission.

[Contribute or build from source](CONTRIBUTING.md) · [MIT license](LICENSE)
