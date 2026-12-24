# Changelog

## [0.1.2]

About now shows the app version and a link to GitHub. If a backup cannot be read or the status icon needs Shizuku access, Earshot explains what to do in a dialog.

### Fixes

- Keep status and settings within reach. On narrow screens, scroll through remembered devices while About stays at the bottom. On wide screens, find Backup and About together in the right pane.
- Prevent a crash when folding the screen with remembered devices in view.

## [0.1.1]

Keep non-audio Bluetooth connections such as watches out of the status bar, and let a device be ignored until it is needed again.

### Fixes

- Filter Bluetooth outputs by audio major class and protocol, refresh when call mode changes, and add a per-device Ignore choice with backup support.

## [0.1.0]

See which Bluetooth audio device is connected at a glance. Earshot recognizes devices on your phone, with no internet permission.

### Features

- Start with Automatic or choose one of seven device types. Edit remembered devices in place or open the full list without leaving the app.
- See the device and its controls side by side on wide screens. On narrow screens, open Settings with the top-right gear.
- Choose Off (the default), Left for a silent notification or Right for a native icon on supported phones with Shizuku in ADB mode.
- Back up and restore your icon choices from a file.
