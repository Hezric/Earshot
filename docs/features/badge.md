# Bluetooth audio badge

On Android 13 and later, Earshot prefers the Bluetooth output currently routed for media or calls; otherwise it uses the first supported connected Bluetooth output. A connection does not prove that media is currently playing. Bluetooth changes trigger a second check after 1.6 seconds to let audio routing settle, in addition to the immediate check. Bluetooth state broadcasts, audio route events and Shizuku binder events drive refreshes; the delayed reconciliation is bounded to one follow-up per event. Disconnecting clears the badge. Boot and package replacement trigger a refresh.

Nearby devices access lets Earshot read aliases and Bluetooth classes. A local per-device choice takes precedence over the [catalog](../../res/raw/headphone_catalog.json). With limited information, recognition can be less specific. Automatic mode restores detection.

Direct icons require Shizuku 13 or later in shell mode. The user service accepts icon requests only from the app UID. Shizuku is not required: a silent notification carries the icon whenever it is unavailable or no usable status bar slot exists. Before changing or removing a status bar icon, Earshot inspects the current status bar slots and only uses a free slot or one already owned by Earshot, never overwriting or removing another app's icon. On One UI, Earshot prefers the remote pen slot on devices without pen support. On pen devices it checks NFC-F support before choosing the FeliCa slot or checking whether the mode slot is free. An incomplete icon dump or an unconfirmed free SystemUI holder triggers notification fallback. Firmware can change these internal interfaces. The pen path has not been verified on hardware. Background restrictions can delay updates.

## Controls

At 600 dp and above the stage and controls share equal columns. Narrow windows put remembered devices, access and backup in the bottom sheet. The stage shows only the current output. Four common forms are shortcuts. Open a remembered device for all seven forms. Choosing the detected form restores automatic recognition. Only two devices appear until expanded.

A granted Shizuku shell enables enhancement by default. An explicit off choice persists locally and clears the owned slot. Report the right-hand icon only after the update succeeds. Otherwise show the left-hand notification path or the notification permission prompt. The enhancement switch is local to this installation.

## Managed backups

Settings backup uses the shared Sill codec and transports. Only manual per-device icon choices are exported: an object mapping each uppercase six-octet colon-separated Bluetooth address to one of the seven form IDs, with at most 256 entries. Treat exported files as personal data. The document picker uses a content URI without retaining grants, and the optional shell receiver is gated by `android.permission.DUMP`; no storage permission is requested.

Existing choices migrate on first access. An import replaces every manual choice. A failed validation leaves existing choices intact.

An ordered, explicit broadcast requires a sender with `android.permission.DUMP`. Export once to create the directory. Check each result before continuing. Code 0 means success, 1 means invalid input and 2 means an I/O error. Import consumes `import.json`. Never reuse an earlier output after failure.

```sh
adb shell am broadcast -n com.hezric.headphonebadge/.ConfigBroadcast -a com.hezric.headphonebadge.config.EXPORT
adb pull /sdcard/Android/data/com.hezric.headphonebadge/files/settings.json
adb push settings.json /sdcard/Android/data/com.hezric.headphonebadge/files/import.json
adb shell am broadcast -n com.hezric.headphonebadge/.ConfigBroadcast -a com.hezric.headphonebadge.config.IMPORT
```

On POSIX storage the export uses mode `0640` so the storage group can read the file. Check that `adb pull` succeeds before using the local copy.

## Verification

Run `python build.py` after [setup](../../README.md#build-from-source) to check the catalog, Java classification, manifest, Sill integration and vector geometry. For a device check, connect and disconnect a headset with and without Shizuku, verify notification fallback and clearing, then select a different icon and reopen the app to verify persistence. Check export and import through both the backup row and the shell receiver. On an isolated installation, change a synthetic choice between export and restore, then compare the new export byte for byte. Send the same ordered import from an app without DUMP first and verify that the input remains untouched. Confirm that an invalid form leaves the previous choices intact.
