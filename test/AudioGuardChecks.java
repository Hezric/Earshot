package com.hezric.headphonebadge;

import android.media.AudioDeviceInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

class AudioGuardChecks {
    private static int checks;

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }

    private static void checkRejected(Runnable action, String label) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            checks++;
            return;
        }
        throw new AssertionError(label);
    }

    private static String address(int first, int last) {
        return String.format(java.util.Locale.ROOT, "%02X:BB:CC:DD:EE:%02X", first, last);
    }

    private static Protection settings(boolean mute, boolean limit, int trigger, int target) {
        return new Protection(mute, limit, trigger, target,
                Protection.DEFAULT_CAP, Protection.DEFAULT_CAP_PERCENT);
    }

    private static Protection capSettings(boolean mute, boolean limit, int trigger, int target,
                                           boolean cap, int capPercent) {
        return new Protection(mute, limit, trigger, target, cap, capPercent);
    }

    private static AudioGuard.Action route(AudioGuard guard, AudioGuard.Route route,
                                            int volume, int max, Protection settings) {
        return guard.onRoute(route, volume, max, settings);
    }

    private static boolean none(AudioGuard.Action action) {
        return action.type == AudioGuard.ActionType.NONE;
    }

    private static void disconnectToSpeakerMutesOnce() {
        String a = address(0xA1, 1);
        AudioGuard guard = new AudioGuard();
        Protection defaults = Protection.DEFAULTS;
        check(none(route(guard, AudioGuard.Route.bluetooth(a), 6, 15, defaults)),
                "normal Bluetooth connect is quiet");
        check(none(route(guard, AudioGuard.Route.SPEAKER, 12, 15, defaults)),
                "disconnect waits for routing to settle");
        check(guard.pendingMute(), "disconnect arms one-shot mute");
        check(none(route(guard, AudioGuard.Route.SPEAKER, 12, 15, defaults)),
                "duplicate callback keeps single pending mute");
        check(guard.pendingMute(), "pending mute remains armed");
        AudioGuard.Action mute = guard.confirmMute(AudioGuard.Route.SPEAKER, defaults);
        check(mute.type == AudioGuard.ActionType.MUTE, "speaker route mutes after settle");
        check(!guard.pendingMute(), "mute is consumed once");
        check(guard.last().equals(AudioGuard.Route.SPEAKER), "last route is speaker");
        check(none(guard.confirmMute(AudioGuard.Route.SPEAKER, defaults)),
                "second confirmation does nothing");
        check(none(route(guard, AudioGuard.Route.SPEAKER, 15, 15, defaults)),
                "manual raise after mute is untouched");
        check(none(route(guard, AudioGuard.Route.SPEAKER, 4, 15, defaults)),
                "later speaker volume changes are untouched");
        check(!guard.pendingMute(), "no re-arming without Bluetooth");
        check(none(guard.confirmMute(AudioGuard.Route.SPEAKER, defaults)),
                "confirmation stays silent");
    }

    private static void disconnectDisabledOrTurnedOffMidway() {
        String a = address(0xA2, 1);
        AudioGuard guard = new AudioGuard();
        Protection off = settings(false, true, 100, 20);
        route(guard, AudioGuard.Route.bluetooth(a), 6, 15, off);
        check(none(route(guard, AudioGuard.Route.SPEAKER, 6, 15, off)),
                "disabled mute ignores disconnect");
        check(!guard.pendingMute(), "disabled mute does not arm");
        check(none(guard.confirmMute(AudioGuard.Route.SPEAKER, off)),
                "disabled mute never fires");
        check(guard.last().equals(AudioGuard.Route.SPEAKER), "speaker recorded synchronously");

        AudioGuard second = new AudioGuard();
        route(second, AudioGuard.Route.bluetooth(a), 6, 15, Protection.DEFAULTS);
        route(second, AudioGuard.Route.SPEAKER, 6, 15, Protection.DEFAULTS);
        check(second.pendingMute(), "default mute arms");
        check(none(second.confirmMute(AudioGuard.Route.SPEAKER, off)),
                "turning mute off mid-settle cancels");
        check(!second.pendingMute(), "cancelled mute clears pending");
        check(second.last().equals(AudioGuard.Route.SPEAKER), "cancelled mute still records route");
    }

    private static void bluetoothToBluetoothOrWiredDoesNotMute() {
        String a = address(0xB1, 1);
        String b = address(0xB2, 2);
        AudioGuard guard = new AudioGuard();
        Protection defaults = Protection.DEFAULTS;
        route(guard, AudioGuard.Route.bluetooth(a), 6, 15, defaults);
        check(none(route(guard, AudioGuard.Route.bluetooth(b), 6, 15, defaults)),
                "switching directly to another Bluetooth output does not mute");
        check(!guard.pendingMute(), "Bluetooth switch leaves no pending mute");
        check(guard.last().equals(AudioGuard.Route.bluetooth(b)), "new Bluetooth address recorded");
        check(none(route(guard, AudioGuard.Route.OTHER, 6, 15, defaults)),
                "wired switch does not mute");
        check(!guard.pendingMute(), "wired switch leaves no pending mute");
        check(none(route(guard, AudioGuard.Route.SPEAKER, 6, 15, defaults)),
                "wired to speaker is not a Bluetooth drop");
        check(!guard.pendingMute(), "wired drop does not arm");
        check(!guard.last().equals(AudioGuard.Route.bluetooth(b)), "wired route updated last state");
    }

    private static void bluetoothSwitchLoweringStillWorksWithoutMute() {
        String a = address(0xB3, 1);
        String b = address(0xB4, 2);
        AudioGuard guard = new AudioGuard();
        Protection defaults = Protection.DEFAULTS;
        route(guard, AudioGuard.Route.bluetooth(a), 6, 15, defaults);
        AudioGuard.Action action = route(guard, AudioGuard.Route.bluetooth(b), 15, 15, defaults);
        check(action.type == AudioGuard.ActionType.LOWER && action.index == 3,
                "new Bluetooth device at full volume lowers to safe target");
        check(!guard.pendingMute(), "new Bluetooth device has no speaker mute pending");
    }

    private static void noBluetoothNeverMutes() {
        Protection defaults = Protection.DEFAULTS;
        AudioGuard fresh = new AudioGuard();
        check(none(route(fresh, AudioGuard.Route.SPEAKER, 10, 15, defaults)),
                "speaker at start does not mute");
        check(!fresh.pendingMute(), "no pending mute at start");
        check(none(route(fresh, AudioGuard.Route.SPEAKER, 15, 15, defaults)),
                "speaker change does not mute");
        AudioGuard wired = new AudioGuard();
        route(wired, AudioGuard.Route.OTHER, 10, 15, defaults);
        check(none(route(wired, AudioGuard.Route.SPEAKER, 10, 15, defaults)),
                "wired unplug does not mute");
        check(!wired.pendingMute(), "wired to speaker leaves no pending");
        check(none(route(new AudioGuard(), AudioGuard.Route.NONE, 10, 15, defaults)),
                "missing route does nothing");
    }

    private static void reconnectCancelsOrRestartsEpisode() {
        String a = address(0xC1, 1);
        String b = address(0xC2, 2);
        Protection defaults = Protection.DEFAULTS;
        AudioGuard guard = new AudioGuard();
        route(guard, AudioGuard.Route.bluetooth(a), 5, 15, defaults);
        route(guard, AudioGuard.Route.SPEAKER, 10, 15, defaults);
        check(guard.pendingMute(), "drop arms pending mute");
        AudioGuard.Action lower = route(guard, AudioGuard.Route.bluetooth(a), 15, 15, defaults);
        check(lower.type == AudioGuard.ActionType.LOWER && lower.index == 3,
                "reconnect within settle is a new connection episode");
        check(!guard.pendingMute(), "reconnect cancels pending mute");
        check(none(guard.confirmMute(AudioGuard.Route.SPEAKER, defaults)),
                "canceled pending does not later mute");

        AudioGuard second = new AudioGuard();
        route(second, AudioGuard.Route.bluetooth(a), 5, 15, defaults);
        route(second, AudioGuard.Route.SPEAKER, 10, 15, defaults);
        check(none(route(second, AudioGuard.Route.bluetooth(b), 4, 15, defaults)),
                "another device within settle cancels mute without lowering normal volume");
        check(!second.pendingMute(), "Bluetooth replacement cancels pending mute");

        AudioGuard third = new AudioGuard();
        route(third, AudioGuard.Route.bluetooth(a), 5, 15, defaults);
        route(third, AudioGuard.Route.SPEAKER, 10, 15, defaults);
        check(third.confirmMute(AudioGuard.Route.SPEAKER, defaults).type
                == AudioGuard.ActionType.MUTE, "true disconnect mutes");
        AudioGuard.Action again = route(third, AudioGuard.Route.bluetooth(a), 15, 15, defaults);
        check(again.type == AudioGuard.ActionType.LOWER && again.index == 3,
                "reconnect after mute is a new protected connection");
    }

    private static void connectLimitMatrix() {
        String a = address(0xD1, 1);
        Protection defaults = Protection.DEFAULTS;
        AudioGuard full = new AudioGuard();
        AudioGuard.Action action = route(full, AudioGuard.Route.bluetooth(a), 15, 15, defaults);
        check(action.type == AudioGuard.ActionType.LOWER && action.index == 3,
                "full volume on connect lowers to 20%");
        check(none(route(full, AudioGuard.Route.bluetooth(a), 15, 15, defaults)),
                "manual raise after lowering is not pressed down again");
        check(none(route(full, AudioGuard.Route.bluetooth(a), 15, 15, defaults)),
                "repeated callbacks stay quiet");

        AudioGuard normal = new AudioGuard();
        check(none(route(normal, AudioGuard.Route.bluetooth(a), 6, 15, defaults)),
                "40% on connect is left alone");
        AudioGuard belowDefault = new AudioGuard();
        check(none(route(belowDefault, AudioGuard.Route.bluetooth(a), 8, 15, defaults)),
                "volume below the default 60% trigger is left alone");
        AudioGuard atDefault = new AudioGuard();
        AudioGuard.Action atSixty = route(atDefault, AudioGuard.Route.bluetooth(a), 9, 15, defaults);
        check(atSixty.type == AudioGuard.ActionType.LOWER && atSixty.index == 3,
                "60% on connect lowers to the default 20% target");
        check(none(route(normal, AudioGuard.Route.bluetooth(a), 15, 15, defaults)),
                "manual raise after normal connect is not guarded later");

        AudioGuard disabled = new AudioGuard();
        Protection off = settings(true, false, 100, 20);
        check(none(route(disabled, AudioGuard.Route.bluetooth(a), 15, 15, off)),
                "connect protection switch off does nothing");
        check(none(route(disabled, AudioGuard.Route.bluetooth(a), 15, 15, defaults)),
                "enabling later while connected does not revisit the connection");

        AudioGuard threshold = new AudioGuard();
        Protection custom = settings(true, true, 80, 25);
        check(none(route(threshold, AudioGuard.Route.bluetooth(a), 11, 15, custom)),
                "below custom trigger is left alone");
        AudioGuard atThreshold = new AudioGuard();
        AudioGuard.Action lowered = route(atThreshold, AudioGuard.Route.bluetooth(a), 12, 15, custom);
        check(lowered.type == AudioGuard.ActionType.LOWER && lowered.index == 3,
                "at custom trigger lowers to custom target");

        AudioGuard lowMax = new AudioGuard();
        AudioGuard.Action scaled = route(lowMax, AudioGuard.Route.bluetooth(a), 10, 10, defaults);
        check(scaled.type == AudioGuard.ActionType.LOWER && scaled.index == 2,
                "target scales with device volume steps");

        AudioGuard invalid = new AudioGuard();
        check(none(route(invalid, AudioGuard.Route.bluetooth(a), 0, 0, defaults)),
                "unknown volume range is ignored");
        check(none(route(new AudioGuard(), AudioGuard.Route.bluetooth(a), -1, 15, defaults)),
                "invalid volume reading is ignored");
    }

    private static void indexMathAndStateRestore() {
        check(AudioGuard.thresholdIndex(15, 100) == 15, "ceil full trigger is max");
        check(AudioGuard.thresholdIndex(15, 80) == 12, "ceil 80 percent of 15 is 12");
        check(AudioGuard.thresholdIndex(15, 90) == 14, "ceil 90 percent of 15 is 14");
        check(AudioGuard.thresholdIndex(10, 70) == 7, "exact trigger stays exact");
        check(AudioGuard.targetIndex(15, 20) == 3, "floor 20 percent of 15 is 3");
        check(AudioGuard.targetIndex(30, 20) == 6, "floor 20 percent of 30 is 6");
        check(AudioGuard.targetIndex(15, 10) == 1, "floor 10 percent of 15 is 1");
        check(AudioGuard.targetIndex(15, 0) == 0, "zero target is silence");
        check(AudioGuard.targetIndex(15, 50) == 7, "floor 50 percent of 15 is 7");
        check(AudioGuard.thresholdIndex(0, 100) == 0, "zero max stays zero");

        String a = address(0xE1, 1);
        AudioGuard restored = new AudioGuard();
        restored.restore(AudioGuard.Route.bluetooth(a));
        check(none(route(restored, AudioGuard.Route.bluetooth(a), 15, 15, Protection.DEFAULTS)),
                "cold start on same connected device does not re-lower user volume");
        AudioGuard disconnected = new AudioGuard();
        disconnected.restore(AudioGuard.Route.bluetooth(a));
        check(none(route(disconnected, AudioGuard.Route.SPEAKER, 10, 15, Protection.DEFAULTS)),
                "cold disconnect from saved Bluetooth route arms mute");
        check(disconnected.pendingMute(), "restored disconnect pending");
        check(disconnected.confirmMute(AudioGuard.Route.SPEAKER, Protection.DEFAULTS).type
                == AudioGuard.ActionType.MUTE, "restored disconnect mutes");
        AudioGuard fresh = new AudioGuard();
        fresh.restore(AudioGuard.Route.SPEAKER);
        AudioGuard.Action action = route(fresh, AudioGuard.Route.bluetooth(a), 15, 15,
                Protection.DEFAULTS);
        check(action.type == AudioGuard.ActionType.LOWER, "fresh Bluetooth connection is guarded");
        check(new AudioGuard.Route(AudioGuard.Kind.BLUETOOTH, "AA:00")
                .equals(AudioGuard.Route.bluetooth("aa:00")), "addresses compare case-insensitively");
    }

    private static void protectionParsingAndBackupCompatibility() {
        Protection defaults = Protection.DEFAULTS;
        check(defaults.muteOnDisconnect && defaults.limitOnConnect,
                "sound guard defaults are enabled");
        check(!defaults.capOnBluetooth, "volume cap is off by default");
        check(defaults.triggerPercent == 60 && defaults.targetPercent == 20,
                "sound guard defaults are 60 to 20");
        check(defaults.capPercent == 60, "volume cap defaults to 60 percent");
        check(defaults.activeCount() == 2, "default active guard count is two");
        Protection closedLoop = defaults.withCap(true);
        check(closedLoop.capOnBluetooth && closedLoop.triggerPercent == 60
                && closedLoop.targetPercent == 20 && closedLoop.capPercent == 60,
                "default 60% trigger and 60% cap form a closed loop");
        AudioGuard loop = new AudioGuard();
        AudioGuard.Action loopConnect = route(loop, AudioGuard.Route.bluetooth(address(0xF0, 2)),
                15, 15, closedLoop);
        check(loopConnect.type == AudioGuard.ActionType.LOWER && loopConnect.index == 3,
                "closed-loop connect lowers below the 60% cap");
        AudioGuard.Action loopCap = loop.onRoute(AudioGuard.Route.bluetooth(address(0xF0, 2)),
                15, 15, closedLoop);
        check(loopCap.type == AudioGuard.ActionType.LOWER && loopCap.index == 9,
                "closed-loop later raise is capped at 60%");
        Protection rounded = capSettings(false, true, 85, 15, true, 45);
        check(rounded.activeCount() == 2, "cap counts as one active guard");
        check(Protection.fromMap(rounded.toMap()).equals(rounded), "protection map round trips");
        check(rounded.withMute(true).muteOnDisconnect, "mute copy");
        check(!rounded.withLimit(false).limitOnConnect, "limit copy");
        check(rounded.withTrigger(90).triggerPercent == 90, "trigger copy");
        check(rounded.withTarget(10).targetPercent == 10, "target copy");
        check(rounded.withCap(false).capOnBluetooth == false, "cap copy");
        check(rounded.withCapPercent(70).capPercent == 70, "cap percent copy");
        Map<String, Object> legacyProtection = new TreeMap<>();
        legacyProtection.put("muteOnDisconnect", false);
        legacyProtection.put("limitOnConnect", true);
        legacyProtection.put("triggerPercent", 85);
        legacyProtection.put("targetPercent", 15);
        Protection legacy = Protection.fromMap(legacyProtection);
        check(legacy.muteOnDisconnect == false && legacy.limitOnConnect,
                "legacy protection keeps its switches");
        check(legacy.triggerPercent == 85 && legacy.targetPercent == 15,
                "legacy protection keeps its thresholds");
        check(!legacy.capOnBluetooth && legacy.capPercent == 60,
                "legacy protection defaults the volume cap");
        Map<String, Object> oldBackup = new TreeMap<>();
        Map<String, Object> devices = new TreeMap<>();
        String address = address(0xF1, 1);
        devices.put(address, "tws");
        oldBackup.put("devices", devices);
        EarshotSettings.Snapshot old = EarshotSettings.parse(oldBackup);
        check(old.devices.get(address).equals("tws"), "old backup keeps device choices");
        check(old.protection.equals(defaults), "old backup fills default sound guard");
        Map<String, Object> newBackup = new TreeMap<>(oldBackup);
        Protection custom = settings(false, true, 90, 10);
        newBackup.put("protection", custom.toMap());
        EarshotSettings.Snapshot parsed = EarshotSettings.parse(newBackup);
        check(parsed.protection.equals(custom), "new backup restores sound guard");
        check(parsed.devices.equals(old.devices), "new backup restores devices");
        check(EarshotSettings.parse(newBackup).protection.toMap().equals(custom.toMap()),
                "backup protection map is stable");

        Map<String, Object> unknown = new TreeMap<>(oldBackup);
        unknown.put("extra", true);
        checkRejected(() -> EarshotSettings.parse(unknown), "reject unknown top-level field");
        Map<String, Object> missing = new TreeMap<>();
        checkRejected(() -> EarshotSettings.parse(missing), "reject missing devices");
        Map<String, Object> badDevices = new TreeMap<>();
        badDevices.put("devices", "not an object");
        checkRejected(() -> EarshotSettings.parse(badDevices), "reject non-object devices");
        Map<String, Object> badProtection = new TreeMap<>(oldBackup);
        badProtection.put("protection", "not an object");
        checkRejected(() -> EarshotSettings.parse(badProtection), "reject non-object protection");
        Map<String, Object> missingField = new TreeMap<>(newBackup);
        Map<String, Object> partial = new TreeMap<>(custom.toMap());
        partial.remove("targetPercent");
        missingField.put("protection", partial);
        checkRejected(() -> EarshotSettings.parse(missingField), "reject missing protection field");
        Map<String, Object> extraField = new TreeMap<>(newBackup);
        Map<String, Object> extra = new TreeMap<>(custom.toMap());
        extra.put("extra", true);
        extraField.put("protection", extra);
        checkRejected(() -> EarshotSettings.parse(extraField), "reject unknown protection field");
        for (String field : new String[]{"muteOnDisconnect", "limitOnConnect"}) {
            Map<String, Object> wrong = new TreeMap<>(custom.toMap());
            wrong.put(field, "true");
            Map<String, Object> backup = new TreeMap<>(oldBackup);
            backup.put("protection", wrong);
            checkRejected(() -> EarshotSettings.parse(backup), "reject non-boolean " + field);
        }
        for (String field : new String[]{"triggerPercent", "targetPercent"}) {
            Map<String, Object> fractional = new TreeMap<>(custom.toMap());
            fractional.put(field, 20.5d);
            Map<String, Object> backup = new TreeMap<>(oldBackup);
            backup.put("protection", fractional);
            checkRejected(() -> EarshotSettings.parse(backup), "reject fractional " + field);
        }
        Map<String, Object> lowTrigger = new TreeMap<>(custom.toMap());
        lowTrigger.put("triggerPercent", Protection.MIN_TRIGGER - 1);
        Map<String, Object> lowBackup = new TreeMap<>(oldBackup);
        lowBackup.put("protection", lowTrigger);
        checkRejected(() -> EarshotSettings.parse(lowBackup), "reject low trigger");
        Map<String, Object> highTrigger = new TreeMap<>(custom.toMap());
        highTrigger.put("triggerPercent", Protection.MAX_TRIGGER + 1);
        Map<String, Object> highBackup = new TreeMap<>(oldBackup);
        highBackup.put("protection", highTrigger);
        checkRejected(() -> EarshotSettings.parse(highBackup), "reject high trigger");
        Map<String, Object> lowTarget = new TreeMap<>(custom.toMap());
        lowTarget.put("targetPercent", Protection.MIN_TARGET - 1);
        Map<String, Object> lowTargetBackup = new TreeMap<>(oldBackup);
        lowTargetBackup.put("protection", lowTarget);
        checkRejected(() -> EarshotSettings.parse(lowTargetBackup), "reject low target");
        Map<String, Object> highTarget = new TreeMap<>(custom.toMap());
        highTarget.put("targetPercent", Protection.MAX_TARGET + 1);
        Map<String, Object> highTargetBackup = new TreeMap<>(oldBackup);
        highTargetBackup.put("protection", highTarget);
        checkRejected(() -> EarshotSettings.parse(highTargetBackup), "reject high target");
        checkRejected(() -> settings(true, true, Protection.MIN_TRIGGER - 1, 0),
                "constructor rejects low trigger");
        checkRejected(() -> settings(true, true, 100, Protection.MAX_TARGET + 1),
                "constructor rejects high target");
        Map<String, Object> missingCap = new TreeMap<>();
        missingCap.put("devices", devices);
        Map<String, Object> partialCap = new TreeMap<>(rounded.toMap());
        partialCap.remove("capPercent");
        missingCap.put("protection", partialCap);
        checkRejected(() -> EarshotSettings.parse(missingCap),
                "reject protection missing capPercent");
        Map<String, Object> badCapSwitch = new TreeMap<>(rounded.toMap());
        badCapSwitch.put("capOnBluetooth", "true");
        Map<String, Object> badCapSwitchBackup = new TreeMap<>(oldBackup);
        badCapSwitchBackup.put("protection", badCapSwitch);
        checkRejected(() -> EarshotSettings.parse(badCapSwitchBackup),
                "reject non-boolean capOnBluetooth");
        Map<String, Object> fractionalCap = new TreeMap<>(rounded.toMap());
        fractionalCap.put("capPercent", 60.5d);
        Map<String, Object> fractionalCapBackup = new TreeMap<>(oldBackup);
        fractionalCapBackup.put("protection", fractionalCap);
        checkRejected(() -> EarshotSettings.parse(fractionalCapBackup),
                "reject fractional capPercent");
        for (int invalid : new int[]{Protection.MIN_CAP - 5, Protection.MAX_CAP + 5, 63}) {
            Map<String, Object> badCap = new TreeMap<>(rounded.toMap());
            badCap.put("capPercent", invalid);
            Map<String, Object> backup = new TreeMap<>(oldBackup);
            backup.put("protection", badCap);
            checkRejected(() -> EarshotSettings.parse(backup),
                    "reject invalid capPercent " + invalid);
        }
        checkRejected(() -> capSettings(true, true, 100, 20, true, 63),
                "constructor rejects cap percent outside five point steps");
    }

    private static void capEnforcementMatrix() {
        String a = address(0xA3, 1);
        Protection capOn = capSettings(true, false, 100, 20, true, 60);
        AudioGuard connect = new AudioGuard();
        AudioGuard.Action capped = route(connect, AudioGuard.Route.bluetooth(a), 15, 15, capOn);
        check(capped.type == AudioGuard.ActionType.LOWER && capped.index == 9,
                "connect above the cap lowers to the cap when connect lowering is off");
        AudioGuard.Action repeatedCapped = route(connect, AudioGuard.Route.bluetooth(a), 15, 15, capOn);
        check(repeatedCapped.type == AudioGuard.ActionType.LOWER && repeatedCapped.index == 9,
                "same-device route callback still enforces the cap");
        AudioGuard repeated = new AudioGuard();
        route(repeated, AudioGuard.Route.bluetooth(a), 6, 15, capOn);
        AudioGuard.Action enforced = repeated.enforceCap(AudioGuard.Route.bluetooth(a), 15, 15, capOn);
        check(enforced.type == AudioGuard.ActionType.LOWER && enforced.index == 9,
                "active Bluetooth volume above the cap is lowered");
        check(none(repeated.enforceCap(AudioGuard.Route.bluetooth(a), 9, 15, capOn)),
                "volume at the cap is left alone");
        check(none(repeated.enforceCap(AudioGuard.Route.bluetooth(a), 4, 15, capOn)),
                "volume below the cap is left alone");
        check(none(repeated.enforceCap(AudioGuard.Route.SPEAKER, 15, 15, capOn)),
                "speaker playback is never capped");
        check(none(repeated.enforceCap(AudioGuard.Route.OTHER, 15, 15, capOn)),
                "wired playback is never capped");
        check(none(repeated.enforceCap(AudioGuard.Route.NONE, 15, 15, capOn)),
                "missing route is never capped");

        Protection capOff = capSettings(true, false, 100, 20, false, 60);
        AudioGuard off = new AudioGuard();
        check(route(off, AudioGuard.Route.bluetooth(a), 6, 15, capOff).type
                == AudioGuard.ActionType.NONE, "cap switch off leaves connect quiet");
        check(none(off.enforceCap(AudioGuard.Route.bluetooth(a), 15, 15, capOff)),
                "cap switch off ignores high Bluetooth volume");

        Protection both = capSettings(true, true, 100, 50, true, 20);
        AudioGuard synergy = new AudioGuard();
        AudioGuard.Action lowered = route(synergy, AudioGuard.Route.bluetooth(a), 15, 15, both);
        check(lowered.type == AudioGuard.ActionType.LOWER && lowered.index == 3,
                "connect lowering never leaves volume above the cap");
        Protection normalTarget = capSettings(true, true, 100, 20, true, 60);
        AudioGuard normal = new AudioGuard();
        AudioGuard.Action safe = route(normal, AudioGuard.Route.bluetooth(a), 15, 15, normalTarget);
        check(safe.type == AudioGuard.ActionType.LOWER && safe.index == 3,
                "connect lowering to a lower target wins over the cap");
        check(AudioGuard.capIndex(15, 60) == 9, "cap index floors sixty percent of fifteen");
        check(AudioGuard.capIndex(15, 20) == 3, "cap index floors twenty percent of fifteen");
        check(none(normal.enforceCap(AudioGuard.Route.bluetooth(a), 15, 0, capOn)),
                "unknown volume range skips the cap");
    }

    private static void capVolumeChangesAndPrime() {
        String a = address(0xA4, 1);
        FakeHost host = new FakeHost();
        host.now = 1000L;
        host.route = AudioGuard.Route.bluetooth(a);
        host.volume = 15;
        host.settings = capSettings(true, true, 100, 20, true, 60);
        AudioSafetyEngine engine = new AudioSafetyEngine(host);
        engine.restore(AudioGuard.Route.NONE);
        engine.prime();
        check(host.volume == 9 && host.sets == 1,
                "priming enforces the cap on an already connected Bluetooth route");
        host.volume = 15;
        engine.volumeChanged();
        check(host.volume == 9 && host.sets == 2,
                "later manual raise above the cap is pulled back");
        host.volume = 15;
        engine.volumeChanged();
        check(host.volume == 9 && host.sets == 3,
                "repeated raises above the cap are each pulled back");
        host.volume = 6;
        engine.volumeChanged();
        check(host.volume == 6 && host.sets == 3,
                "manual volume below the cap is untouched");
        host.settings = capSettings(true, true, 100, 20, false, 60);
        host.volume = 15;
        engine.volumeChanged();
        check(host.volume == 15 && host.sets == 3,
                "turning the cap off stops enforcement");
        host.settings = capSettings(true, true, 100, 20, true, 40);
        host.volume = 12;
        engine.reconcile();
        check(host.volume == 6 && host.sets == 4,
                "changing the cap below the current volume lowers immediately");

        FakeHost speaker = new FakeHost();
        speaker.now = 2000L;
        speaker.route = AudioGuard.Route.SPEAKER;
        speaker.volume = 15;
        speaker.settings = capSettings(true, true, 100, 20, true, 60);
        AudioSafetyEngine speakerEngine = new AudioSafetyEngine(speaker);
        speakerEngine.restore(AudioGuard.Route.NONE);
        speakerEngine.prime();
        speakerEngine.volumeChanged();
        check(speaker.volume == 15 && speaker.sets == 0,
                "phone speaker playback is never capped");
        speaker.route = AudioGuard.Route.OTHER;
        speaker.volume = 15;
        speakerEngine.volumeChanged();
        check(speaker.volume == 15 && speaker.sets == 0,
                "wired output playback is never capped");
    }
    private static void capSkipsUnconfirmedRoute() {
        String a = address(0xA5, 1);
        AudioGuard.Route inferred = AudioGuard.Route.inferredBluetooth(a);
        check(!inferred.confirmedBluetooth(), "connected-output fallback route is unconfirmed");
        check(AudioGuard.Route.bluetooth(a).confirmedBluetooth(),
                "media-route query result is a confirmed Bluetooth route");
        check(inferred.equals(AudioGuard.Route.bluetooth(a)),
                "route identity ignores the confirmation source");
        Protection capOn = capSettings(true, false, 100, 20, true, 60);
        AudioGuard guard = new AudioGuard();
        check(none(guard.enforceCap(inferred, 15, 15, capOn)),
                "unconfirmed Bluetooth route skips the continuous cap");
        check(none(route(guard, inferred, 15, 15, capOn)),
                "unconfirmed route event does not apply the cap");
        Protection both = capSettings(true, true, 100, 50, true, 20);
        AudioGuard connect = new AudioGuard();
        AudioGuard.Action lowered = route(connect, inferred, 15, 15, both);
        check(lowered.type == AudioGuard.ActionType.LOWER && lowered.index == 7,
                "unconfirmed route keeps its connect target without a cap clamp");
        AudioGuard confirmed = new AudioGuard();
        AudioGuard.Action capped = confirmed.enforceCap(AudioGuard.Route.bluetooth(a), 15, 15, capOn);
        check(capped.type == AudioGuard.ActionType.LOWER && capped.index == 9,
                "confirmed active Bluetooth route enforces the cap");

        FakeHost host = new FakeHost();
        host.now = 3000L;
        host.route = inferred;
        host.volume = 15;
        host.settings = capOn;
        AudioSafetyEngine engine = new AudioSafetyEngine(host);
        engine.restore(AudioGuard.Route.NONE);
        engine.prime();
        check(host.sets == 0 && host.volume == 15,
                "priming skips the cap on an unconfirmed Bluetooth route");
        engine.volumeChanged();
        check(host.sets == 0 && host.volume == 15,
                "volume changes skip the cap on an unconfirmed Bluetooth route");
        engine.reconcile();
        check(host.sets == 0 && host.volume == 15,
                "reconcile skips the cap on an unconfirmed Bluetooth route");
        host.route = AudioGuard.Route.bluetooth(a);
        host.volume = 15;
        engine.volumeChanged();
        check(host.sets == 1 && host.volume == 9,
                "confirmed route applies the cap on volume changes");
    }

    private static void importedCapBackupReconcilesAudio() {
        String a = address(0xA6, 1);
        FakeHost host = new FakeHost();
        host.now = 4000L;
        host.route = AudioGuard.Route.bluetooth(a);
        host.volume = 15;
        host.settings = Protection.DEFAULTS;
        AudioSafetyEngine engine = new AudioSafetyEngine(host);
        engine.restore(AudioGuard.Route.NONE);
        engine.prime();
        check(host.sets == 0 && host.volume == 15,
                "cap off before import leaves connected Bluetooth volume untouched");
        Map<String, Object> backup = new TreeMap<>();
        Map<String, Object> devices = new TreeMap<>();
        devices.put(address(0xF2, 1), "tws");
        backup.put("devices", devices);
        backup.put("protection", capSettings(true, true, 100, 20, true, 50).toMap());
        EarshotSettings.Snapshot imported = EarshotSettings.parse(backup);
        List<String> effects = new ArrayList<>();
        EarshotSettings.afterReplace(
                () -> effects.add("changed"),
                () -> {
                    effects.add("audio");
                    host.settings = imported.protection;
                    engine.reconcile();
                });
        check(effects.equals(java.util.Arrays.asList("changed", "audio")),
                "successful import notifies the UI before reconciling audio");
        check(host.volume == 7 && host.sets == 1,
                "imported cap immediately lowers over-cap Bluetooth volume");
        host.volume = 15;
        engine.volumeChanged();
        check(host.volume == 7 && host.sets == 2,
                "imported cap continues guarding later raises above the cap");
    }

    private static void shieldVisualContract() {
        check(DeviceArt.shieldActive(Protection.DEFAULTS.activeCount()),
                "default two active guards render the shield");
        check(DeviceArt.shieldActive(1) && DeviceArt.shieldActive(2) && DeviceArt.shieldActive(3),
                "one to three active guards render the shield");
        check(!DeviceArt.shieldActive(0), "zero active guards retract the shield");
        Protection allOff = new Protection(false, false, 60, 20, false, 60);
        check(!DeviceArt.shieldActive(allOff.activeCount()),
                "all guards off retract the shield");
        check(DeviceArt.SHIELD_GLYPH_HALF <= DeviceArt.SHIELD_HALF_WIDTH,
                "shield glyph fits inside shield width");
        check(-DeviceArt.SHIELD_GLYPH_HALF + DeviceArt.SHIELD_GLYPH_SHIFT
                        > DeviceArt.SHIELD_TOP
                        && DeviceArt.SHIELD_GLYPH_HALF + DeviceArt.SHIELD_GLYPH_SHIFT
                        < DeviceArt.SHIELD_BOTTOM,
                "shield glyph fits inside shield top and bottom with active lift");
        check(DeviceArt.SHIELD_REST_SCALE > 0f && DeviceArt.SHIELD_REST_SCALE < 1f,
                "shield retracts with a subtle scale");
        check(DeviceArt.SHIELD_HALF_WIDTH <= 155f
                        && DeviceArt.SHIELD_TOP >= -120f && DeviceArt.SHIELD_BOTTOM <= 120f,
                "shield stays inside the art viewport");
        check(DeviceArt.iconIndex(Contour.OFF) == 0,
                "waiting state uses the centered earbuds silhouette");
        boolean[] seen = new boolean[Forms.UI_ICONS.length];
        for (int form = 0; form < Forms.IDS.length; form++) {
            int index = DeviceArt.iconIndex(form);
            check(index >= 0 && index < Forms.UI_ICONS.length,
                    "device form maps to a shield glyph icon");
            seen[index] = true;
        }
        seen[DeviceArt.iconIndex(Contour.OFF)] = true;
        for (boolean mapped : seen) check(mapped, "every device glyph is reachable with the shield");
    }

    private static void routeClassification() {
        check(AudioSafety.isBluetoothMedia(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP), "A2DP is Bluetooth media");
        check(AudioSafety.isBluetoothMedia(AudioDeviceInfo.TYPE_BLE_HEADSET), "LE headset is Bluetooth media");
        check(AudioSafety.isBluetoothMedia(AudioDeviceInfo.TYPE_BLE_SPEAKER), "LE speaker is Bluetooth media");
        check(AudioSafety.isBluetoothMedia(AudioDeviceInfo.TYPE_BLE_BROADCAST), "LE broadcast is Bluetooth media");
        check(AudioSafety.isBluetoothMedia(AudioDeviceInfo.TYPE_HEARING_AID), "hearing aid is Bluetooth media");
        check(!AudioSafety.isBluetoothMedia(AudioDeviceInfo.TYPE_BLUETOOTH_SCO), "SCO is call audio only");
        check(AudioSafety.kind(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) == AudioGuard.Kind.SPEAKER,
                "built-in speaker maps to speaker");
        check(AudioSafety.kind(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) == AudioGuard.Kind.BLUETOOTH,
                "A2DP maps to Bluetooth");
        check(AudioSafety.kind(AudioDeviceInfo.TYPE_WIRED_HEADSET) == AudioGuard.Kind.OTHER,
                "wired headset is other");
        check(AudioSafety.kind(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) == AudioGuard.Kind.OTHER,
                "built-in earpiece is other");
        check(AudioSafety.isExternalWired(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
                && AudioSafety.isExternalWired(AudioDeviceInfo.TYPE_USB_HEADSET)
                && AudioSafety.isExternalWired(AudioDeviceInfo.TYPE_HDMI)
                && AudioSafety.isExternalWired(AudioDeviceInfo.TYPE_LINE_ANALOG),
                "wired and USB outputs are external");
        check(!AudioSafety.isExternalWired(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
                && !AudioSafety.isExternalWired(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER),
                "built-in outputs are not external");
    }

    private static final class FakeHost implements AudioSafetyEngine.Host {
        AudioGuard.Route route = AudioGuard.Route.NONE;
        int volume = 10;
        int max = 15;
        boolean anyBluetooth;
        Protection settings = Protection.DEFAULTS;
        long now = 1000L;
        int sets;
        int lastSet = -1;
        Runnable pending;
        long pendingAt = -1L;

        @Override public AudioGuard.Route currentRoute() {
            return route;
        }

        @Override public int volume() {
            return volume;
        }

        @Override public int maxVolume() {
            return max;
        }

        @Override public void setVolume(int index) {
            volume = Math.max(0, index);
            lastSet = index;
            sets++;
        }

        @Override public boolean anyBluetoothOutput() {
            return anyBluetooth;
        }

        @Override public Protection settings() {
            return settings;
        }

        @Override public long now() {
            return now;
        }

        @Override public void postConfirm(Runnable action, long delayMs) {
            pending = action;
            pendingAt = now + delayMs;
        }

        @Override public void cancelConfirm(Runnable action) {
            if (pending == action) {
                pending = null;
                pendingAt = -1L;
            }
        }

        @Override public void persist(AudioGuard.Route route) {
        }

        void advanceTo(long target) {
            now = target;
            if (pending != null && pendingAt <= now) {
                Runnable action = pending;
                pending = null;
                pendingAt = -1L;
                action.run();
            }
        }
    }

    private static AudioSafetyEngine primedGuard(FakeHost host, String address) {
        host.route = AudioGuard.Route.bluetooth(address);
        AudioSafetyEngine engine = new AudioSafetyEngine(host);
        engine.restore(AudioGuard.Route.NONE);
        engine.prime();
        return engine;
    }

    private static void delayedReconcileStartsFullSettleWindow() {
        String a = address(0xF2, 1);
        FakeHost host = new FakeHost();
        host.now = 1000L;
        AudioSafetyEngine engine = primedGuard(host, a);
        host.route = AudioGuard.Route.SPEAKER;
        engine.reconcile();
        check(engine.pendingMute(), "first speaker observation via reconcile arms pending mute");
        check(host.sets == 0, "delayed reconcile does not skip the settle window");
        check(host.pendingAt == 2500L, "settle deadline starts at first observed speaker route");
        host.advanceTo(2499L);
        engine.reconcile();
        check(host.sets == 0, "reconcile before settle end does not mute");
        check(host.pendingAt == 2500L, "early reconcile does not move the settle deadline");
        host.advanceTo(2500L);
        check(host.volume == 0 && host.sets == 1 && host.lastSet == 0,
                "pending mute applies once after the full settle window");
        check(!engine.pendingMute(), "settled pending mute is consumed");
    }

    private static void delayedReconcileWindowCancelsOnRouteLeave() {
        String a = address(0xF3, 1);
        FakeHost reconnect = new FakeHost();
        reconnect.now = 2000L;
        AudioSafetyEngine first = primedGuard(reconnect, a);
        reconnect.route = AudioGuard.Route.SPEAKER;
        first.reconcile();
        check(first.pendingMute(), "delayed reconcile arms pending mute before reconnect");
        reconnect.advanceTo(2400L);
        reconnect.volume = 6;
        reconnect.route = AudioGuard.Route.bluetooth(a);
        first.routeChanged();
        check(!first.pendingMute(), "Bluetooth route during settle cancels pending mute");
        check(reconnect.pendingAt == -1L, "Bluetooth route cancels the settle timer");
        reconnect.advanceTo(5000L);
        check(reconnect.sets == 0, "reconnected route stays unmuted");

        FakeHost wired = new FakeHost();
        wired.now = 3000L;
        AudioSafetyEngine second = primedGuard(wired, a);
        wired.route = AudioGuard.Route.SPEAKER;
        second.reconcile();
        check(second.pendingMute(), "delayed reconcile arms pending mute before wired route");
        wired.advanceTo(3300L);
        wired.route = AudioGuard.Route.OTHER;
        second.routeChanged();
        check(!second.pendingMute(), "wired route during settle cancels pending mute");
        check(wired.pendingAt == -1L, "wired route cancels the settle timer");
        wired.advanceTo(5000L);
        check(wired.sets == 0, "wired route stays unmuted");
    }

    private static void earlyReconcileKeepsFirstObservedSettleStart() {
        String a = address(0xF4, 1);
        FakeHost host = new FakeHost();
        host.now = 5000L;
        AudioSafetyEngine engine = primedGuard(host, a);
        host.route = AudioGuard.Route.SPEAKER;
        engine.routeChanged();
        check(engine.pendingMute() && host.pendingAt == 6500L,
                "route callback starts settle at first observed fallback");
        host.advanceTo(5500L);
        engine.reconcile();
        check(host.sets == 0, "reconcile half-way does not mute or restart the timer");
        check(host.pendingAt == 6500L, "reconcile keeps the original settle deadline");
        host.advanceTo(6499L);
        engine.reconcile();
        check(host.sets == 0, "reconcile just before settle end stays silent");
        host.advanceTo(6500L);
        check(host.volume == 0 && host.sets == 1, "mute fires at the first observed deadline");
    }

    private static void unrelatedBluetoothBroadcastPreservesPendingMute() {
        String a = address(0xF5, 1);
        String b = address(0xF6, 2);
        FakeHost host = new FakeHost();
        host.now = 4000L;
        AudioSafetyEngine engine = primedGuard(host, a);
        host.route = AudioGuard.Route.SPEAKER;
        engine.routeChanged();
        check(engine.pendingMute() && host.pendingAt == 5500L,
                "real disconnect arms pending mute from observed speaker route");
        engine.onBroadcast(false, b);
        check(engine.pendingMute(), "unrelated ACL connect broadcast keeps pending mute");
        check(host.pendingAt == 5500L && host.sets == 0,
                "unrelated ACL connect does not cancel or mute early");
        engine.onBroadcast(true, b);
        check(engine.pendingMute(), "unrelated ACL disconnect broadcast keeps pending mute");
        check(host.pendingAt == 5500L && host.sets == 0,
                "unrelated ACL disconnect does not cancel or mute early");
        engine.onBroadcast(true, a);
        check(engine.pendingMute(), "source Bluetooth disconnect broadcast still keeps pending mute");
        host.advanceTo(5500L);
        check(host.volume == 0 && host.sets == 1 && host.lastSet == 0,
                "pending mute still fires at the original deadline after unrelated broadcasts");
        check(!engine.pendingMute(), "completed mute consumes pending state");
    }

    private static void disablingGuardCancelsPendingMute() {
        String a = address(0xF7, 1);
        String b = address(0xF8, 2);
        FakeHost host = new FakeHost();
        host.now = 6000L;
        AudioSafetyEngine engine = primedGuard(host, a);
        host.route = AudioGuard.Route.SPEAKER;
        engine.routeChanged();
        check(engine.pendingMute() && host.pendingAt == 7500L, "pending mute armed before disabling");
        host.settings = settings(false, true, 100, 20);
        engine.onBroadcast(false, b);
        check(!engine.pendingMute(), "disabling mute guard cancels pending mute");
        check(host.pendingAt == -1L && host.sets == 0,
                "disabling mute guard cancels the settle timer without muting");
        host.advanceTo(9000L);
        check(host.sets == 0, "disabled guard never applies delayed mute");
    }

    private static void connectedBluetoothManualSpeakerStaysUnmuted() {
        String a = address(0xF9, 1);
        FakeHost host = new FakeHost();
        host.now = 7000L;
        AudioSafetyEngine engine = primedGuard(host, a);
        host.route = AudioGuard.Route.SPEAKER;
        engine.routeChanged();
        check(engine.pendingMute() && host.pendingAt == 8500L, "pending mute armed before manual move");
        host.anyBluetooth = true;
        host.advanceTo(8500L);
        check(host.sets == 0, "still-connected Bluetooth speaker move does not mute");
        check(!engine.pendingMute(), "manual speaker move consumes pending mute");
    }

    public static void main(String[] args) {
        disconnectToSpeakerMutesOnce();
        disconnectDisabledOrTurnedOffMidway();
        bluetoothToBluetoothOrWiredDoesNotMute();
        bluetoothSwitchLoweringStillWorksWithoutMute();
        noBluetoothNeverMutes();
        reconnectCancelsOrRestartsEpisode();
        connectLimitMatrix();
        indexMathAndStateRestore();
        protectionParsingAndBackupCompatibility();
        routeClassification();
        delayedReconcileStartsFullSettleWindow();
        delayedReconcileWindowCancelsOnRouteLeave();
        earlyReconcileKeepsFirstObservedSettleStart();
        unrelatedBluetoothBroadcastPreservesPendingMute();
        disablingGuardCancelsPendingMute();
        connectedBluetoothManualSpeakerStaysUnmuted();
        capEnforcementMatrix();
        capVolumeChangesAndPrime();
        capSkipsUnconfirmedRoute();
        importedCapBackupReconcilesAudio();
        shieldVisualContract();
        System.out.println("Audio guard checks: " + checks + " passed");
    }
}
