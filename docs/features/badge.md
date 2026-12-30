# Bluetooth audio badge

On Android 13 and later, Earshot prefers the Bluetooth output currently routed for media; during a call it also considers the output routed for voice communication. Otherwise it uses the first supported connected media output. A connection does not prove that media is currently playing. Bluetooth changes trigger a second check after 1.6 seconds to let audio routing settle, in addition to the immediate check. Bluetooth state broadcasts, audio route events and Shizuku binder events drive refreshes; the delayed reconciliation is bounded to one follow-up per event. Disconnecting clears the badge. Boot and package replacement trigger a refresh.

Candidate filtering has three layers. When the Bluetooth class is readable, the major class must be audio/video, uncategorized or misc; wearable, phone, computer, networking, peripheral, imaging, toy and health devices are skipped. Media outputs are A2DP, LE headset and hearing aid. A SCO output is accepted only from the voice-communication route while the audio mode is in a call or in communication; idle routing and the connected-output fallback never select SCO alone. A skipped candidate never stops the scan, so a connected headset still shows beside a wearable or ignored device. A per-device Ignore choice skips that address while leaving the paired row in the list marked Ignored; choosing Automatic or another form restores it.

Nearby devices access lets Earshot read aliases and Bluetooth classes. A local per-device choice takes precedence over the [catalog](../../res/raw/headphone_catalog.json). With limited information, recognition can be less specific. Automatic mode restores detection.

Direct icons require Shizuku 13 or later in shell mode. The user service accepts icon requests only from the app UID. When Right is selected and the shell is ready, cancel the notification before attempting the native icon. Report an unavailable slot without posting a second icon. Loss of access suppresses the selected route. Selecting Off during this fallback keeps the icon off even when access returns. Before changing or removing a status bar icon, Earshot inspects the current status bar slots and only uses a free slot or one already owned by Earshot, never overwriting or removing another app's icon. On One UI, Earshot prefers the remote pen slot on devices without pen support. On pen devices it checks NFC-F support before choosing the FeliCa slot or checking whether the mode slot is free. On Google devices Earshot checks the headset slot. An incomplete icon dump or an unconfirmed free SystemUI holder blocks a new icon. A complete empty icon map still requires the SystemUI check. Firmware can change these internal interfaces. The pen path has not been verified on hardware. Background restrictions can delay updates.

## Controls

On narrow screens the top-right gear opens Settings. At 600 dp and above the stage and controls share equal columns. The stage morphs between seven device contours and a surface-container-highest circle when disconnected. Connected artwork uses primary-container and on-primary-container tones. The disconnected icon uses on-surface-variant. The filled shape turns clockwise in 44 seconds and its outline counterclockwise in 70 seconds. Both stop on disconnect. Animation follows system motion settings. The main grid starts with Automatic followed by Earbuds, Over-ear, Open-ear, Neckband, Speaker, Car and Other audio, even when the chosen type matches detection. The selected tile keeps its text metrics. English four-column labels use at most 12sp. Do not repeat the selected type in the heading. A 360 dp pane uses four columns
at default font size. Narrower cells switch to two columns for larger text.
In wide windows, pin the Settings heading and grouped Backup and About rows to the bottom of the right pane, below the status tiles. On compact screens, keep About fixed below the scrolling main content and Backup in the gear sheet. About shows the app icon, numeric version, summary and repository link in a bottom sheet. The sheet spans the trailing half of wide screens and the full width of compact screens. Show the connection badge only while connected. Align View all with the trailing edge of the current badge and dates. Place Off, Left and Right directly below the status title without a subtitle in one equal-width row of 70 dp minimum-height icon tiles. Use the device grid’s spacing and selection motion without an enclosing card or track. Nearby devices and background restrictions have separate actions above the device list.
Blue accents use the Sill calibrated palette.

Preview the complete rows that fit below the type grid after reserving settings on wide screens or the stage and About row on narrow screens. On narrow screens, scroll the device rows independently above About. View all opens the full list in a separate sheet. Reset and Delete share a horizontal action row. Reset clears the override. Ignore stores the ignore choice in the same per-device record; the row stays visible and a connected or remembered device can be restored to Automatic or any form. Remembered devices include audio/video, uncategorized and misc majors, plus ignored paired devices. An explicit choice or Ignore keeps an address visible even when history marked it hidden, and importing settings clears hidden marks for imported addresses. Delete also removes the local history and hides the row until a new connection, without unpairing. The connections preference file records the local date when a new output is observed. Both lists show Current in a tonal capsule for the active output and MM-dd only for known dates on other devices. This history stays outside backups and the existing manual choice store.

Off is the default. Left requires notifications and Right requires a ready Shizuku shell. When Right needs access, show a dialog with setup instructions or a permission request action. A denied or canceled request retains the previous choice. Persist only the local choice, never grants. Migrate explicit legacy preferences to Right when enabled or Left when disabled, subject to access. Cancel the notification before publishing Right and clear the owned slot before posting Left. Off clears both. Report the right-hand icon only after the update succeeds.

## Sound guard

Two optional sound guards use the existing audio route and Bluetooth broadcasts; they add no permission and no network access. Both are enabled by default. The connect guard triggers at or above its configured percentage (60–100, default 100) and lowers to its target percentage (0–50, default 20).

The active media route is the routed output for media usage on Android 13 and later. On earlier versions, or when that query fails, a connected Bluetooth media output wins, then an external wired or USB output, otherwise the built-in speaker. Bluetooth media includes A2DP, LE headset, LE speaker, LE broadcast and hearing aid outputs. Wired and USB outputs are never treated as the phone speaker, and SCO alone is not a media route.

When an active Bluetooth media route drops to the built-in speaker, the guard starts a 1.5-second settle window at the first observed speaker route, waits for routing to settle, then sets media volume to index 0 once. A Bluetooth or wired route arriving within that window cancels the drop; Bluetooth-to-Bluetooth and Bluetooth-to-wired transitions never arm it. A disconnect with no Bluetooth route beforehand never arms it, and unrelated Bluetooth broadcasts do not cancel a pending drop; only a real route change, disabling the guard, or completing the mute does. If a Bluetooth media output is still connected when the delay ends, the speaker route is treated as a manual media move and is not muted. Once applied, the guard does not remember a forced zero, so a later manual volume change is left untouched.

When a new Bluetooth media route appears, including a different device or a reconnect after leaving, the guard reads media volume and its maximum once. If volume is at or above the rounded-up trigger index and above the rounded-down target index, it sets volume to the target index once. High-volume detection runs only for that connection episode: leaving the same device connected, raising volume later, or repeated route callbacks never lower it again. Toggling the setting on while already connected does not revisit the connection. The last observed route kind and Bluetooth address persist across process restarts so a cold-start broadcast can distinguish a real disconnect from an already handled connection; opening the app without a Bluetooth event only refreshes that baseline.

Android's Safe Media Volume and One UI's Media volume limit remain the system-wide safeguards for ongoing listening. Earshot adds the connection-time high-volume drop and the disconnect-to-speaker zero described here; it does not continuously enforce a ceiling.

## Debug isolation

The release ID remains `com.hezric.headphonebadge`. The debug ID is
`com.hezric.earshot.debug`. Both use the same production UI. The manifest,
Shizuku provider authority, status icon ownership and configuration actions
use the installed ID. Android isolates their permissions, channels and data.
Use the debug package with the fully qualified receiver class for debug ADB
checks. Only debug builds include the explicit DUMP-protected
FixtureDevices receiver. AUDIO_FIXTURE accepts off, single, multi or real
and an optional form ID. Each command replaces the synthetic state. Multi supplies eight rows. Simulated connections exercise the same icon route as real devices. Device
edits stay in a separate fixture store. SAF and shell backups use only the active store. Real clears the fixture store without changing real choices. The build
checks the compiled receiver and sample data in both APKs. Never restore a release backup into a debug installation.

## Managed backups

In Settings, use Backup → Export or Import. Settings backup uses the shared Sill codec and transports. It exports manual per-device icon choices as an object mapping each uppercase six-octet colon-separated Bluetooth address to one of the seven form IDs or `ignore`, with at most 256 entries, and an optional `protection` object with boolean `muteOnDisconnect` and `limitOnConnect`, integer `triggerPercent` in 60–100 and integer `targetPercent` in 0–50. Every protection field is required when the object is present. Treat exported files as personal data. The document picker uses a content URI without retaining grants, and the optional shell receiver is gated by `android.permission.DUMP`; no storage permission is requested.

Existing choices migrate on first access. An import replaces every manual choice and the sound guard settings in the active store; an older export without `protection` applies the default sound guard values (both switches on, trigger 100, target 20). A failed validation leaves existing settings intact. Failed picker imports show a dismissible error dialog. The stored device value is one of the seven form IDs or `ignore`; the schema version stays 1, so earlier exports remain valid and ignored devices round-trip with the rest.

An ordered, explicit broadcast requires a sender with `android.permission.DUMP`. Export once to create the directory. Check each result before continuing. Code 0 means success, 1 means invalid input and 2 means an I/O error. Import consumes `import.json`. Never reuse an earlier output after failure.

```sh
adb shell am broadcast -n com.hezric.headphonebadge/.ConfigBroadcast -a com.hezric.headphonebadge.config.EXPORT
adb pull /sdcard/Android/data/com.hezric.headphonebadge/files/settings.json
adb push settings.json /sdcard/Android/data/com.hezric.headphonebadge/files/import.json
adb shell am broadcast -n com.hezric.headphonebadge/.ConfigBroadcast -a com.hezric.headphonebadge.config.IMPORT
```

On POSIX storage the export uses mode `0640` so the storage group can read the file. Check that `adb pull` succeeds before using the local copy.

## Verification

For the debug backup regression, start a fresh multi fixture, select Over-ear for Luna Buds and relaunch. Run the following on an isolated emulator with yq. Repeat after exporting through the picker, changing the choice to Speaker and importing that file. Both checks must pass and the UI must show Over-ear again. Import malformed JSON and confirm that the error remains visible until dismissed and the selection is unchanged.

```sh
adb shell am broadcast -n com.hezric.earshot.debug/com.hezric.headphonebadge.ConfigBroadcast -a com.hezric.earshot.debug.config.EXPORT
adb shell cat /sdcard/Android/data/com.hezric.earshot.debug/files/settings.json | yq -e '(.settings.devices | length) == 1 and .settings.devices[] == "overear"'
```

Run `python build.py` after [setup](../../CONTRIBUTING.md#build-from-source) to check the catalog, Java classification, manifest, Sill integration, UI layout lint and vector geometry. The offline checks cover the major-class, media/SCO, call-mode and ignore matrices plus settings map compatibility. `tools/run_ui_gate.py` runs the Sill four-form geometry gate over Earshot's main screen and Sound guard controls, writing its matrix and report outside the checkout; it requires both stepper labels to stay single-line and vertically centered on their −/+ controls. For a device check, connect and disconnect a headset with and without Shizuku, verify switching, denial and clearing, then select a different icon and reopen the app to verify persistence. Connect a device that exposes only call audio and confirm the badge stays clear until a call routes to it, then ignore a device and verify another connected headset still shows. Check export and import through both the backup row and the shell receiver. On an isolated installation, change a synthetic choice between export and restore, then compare the new export byte for byte. Send the same ordered import from an app without DUMP first and verify that the input remains untouched. Confirm that an invalid form leaves the previous choices intact.
