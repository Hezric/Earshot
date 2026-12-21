# Bluetooth audio badge

Earshot checks the first supported Bluetooth output reported by Android. A connection does not prove that media is currently playing. Bluetooth changes trigger a second check after 1.6 seconds to let audio routing settle. Disconnecting clears the badge. Boot and package replacement trigger a refresh.

Nearby devices access lets Earshot read aliases and Bluetooth classes. A local per-device choice takes precedence over the [catalog](../../res/raw/headphone_catalog.json). With limited information, recognition can be less specific. Automatic mode restores detection.

The optional Shizuku service must run as the shell user. On One UI, Earshot prefers the remote pen slot on devices without pen support. On pen devices it checks NFC-F support before choosing the FeliCa slot or checking whether the mode slot is free. Firmware can change these internal interfaces. The pen path has not been verified on hardware. Without a usable slot, a silent notification carries the icon if notifications are allowed. Background restrictions can delay updates.

Run `python build.py` after [setup](../../README.md#build-and-install) to check the catalog, Java classification, manifest and vector geometry. For a device check, connect and disconnect a headset with and without Shizuku, verify notification fallback and clearing, then select a different icon and reopen the app to verify persistence.
