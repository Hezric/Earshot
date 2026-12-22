# Changelog

## [0.2.0]

Earshot now backs up device icon choices through Sill with a validated settings document, prefers the audio output that is currently routed, and keeps status bar changes safe for other apps. Shizuku remains optional.

### Features

- export and import per-device icon choices through a document picker or the permission-protected receiver
- show the running app version from package metadata
- read the active media or call route before falling back to a connected Bluetooth output
- probe status bar slots before changing icons and fall back to notifications when Shizuku is unavailable or a slot is occupied

## [0.1.0]

Earshot shows which kind of Bluetooth audio device is connected, even when your phone is offline. Pick a different icon for any paired device or leave recognition on automatic. Existing installations can update in place.

### Features

- show bluetooth audio device icons
