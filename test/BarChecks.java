package com.hezric.headphonebadge;
import android.bluetooth.BluetoothClass;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import java.util.Map;
import java.util.TreeMap;

class BarChecks {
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

    private static int pick(int[] types, int[] majors, boolean[] hasClass,
            boolean[] ignored, boolean callRoute, boolean inCall) {
        java.util.List<Integer> candidates = new java.util.ArrayList<>();
        for (int i = 0; i < types.length; i++) candidates.add(i);
        Integer selected = Badge.firstOutput(candidates, i -> Badge.acceptableOutput(
                types[i], majors[i], hasClass[i], ignored[i], callRoute, inCall));
        return selected == null ? -1 : selected;
    }

    public static void main(String[] args) {
        check(android.os.IBinder.class.isAssignableFrom(Bar.class), "Shizuku constructs a Binder");
        String dump = "  mIcons=\n"
                + "  remote_spen -> StatusBarIcon(icon=Icon(typ=RESOURCE pkg=com.hezric.headphonebadge id=0x7f080170) visible user=0 )\n"
                + "  mode -> null\n"
                + "  felica_lock -> StatusBarIcon(icon=Icon(typ=RESOURCE pkg=com.other.app id=0x7f0700ed) visible user=0 )\n"
                + "  wifi -> StatusBarIcon(icon=Icon(typ=RESOURCE pkg=android id=0x1) visible user=0 )\n"
                + "  mCurrentRequestAddTilePackages=[\n";
        check(Bar.hasIconData("  mIcons=\n  mCurrentRequestAddTilePackages=[\n  ]"), "complete empty AOSP icon map");
        check(!Bar.hasIconData("  mIcons=\n  unknown\n  mCurrentRequestAddTilePackages=["), "malformed AOSP map");
        check(Bar.emptyHolder("  4:(headset) holder=null ", "headset"), "free AOSP headset");
        check(!Bar.emptyHolder("4:(headset) holder=null | 1 subSlots: other", "headset"), "headset in use");
        check(!Bar.emptyHolder("4:(headset) holder=StatusBarIconHolder", "headset"), "occupied headset");
        check(!Bar.hasIconData(dump.substring(0,dump.indexOf("  mCurrent"))), "truncated dump");
        check("?".equals(Bar.slotOwner("mode -> StatusBarIcon(icon=Icon(typ=BITMAP)) pkg=com.hezric.headphonebadge", "mode")), "ignore description");
        check("?".equals(Bar.slotOwner("mode -> unknown pkg=com.hezric.headphonebadge", "mode")), "unknown owner");
        check(Bar.hasIconData(dump), "icon data detected");
        check("com.hezric.headphonebadge".equals(Bar.slotOwner(dump, "remote_spen")), "own owner");
        check("".equals(Bar.slotOwner(dump, "mode")), "explicit free slot");
        check("com.other.app".equals(Bar.slotOwner(dump, "felica_lock")), "other owner");
        check(Bar.slotOwner(dump, "bt") == null, "absent slot");
        check(!Bar.hasIconData("dumpsys failed"), "missing icon data");
        check(Bar.isKnownSlot("remote_spen") && Bar.isKnownSlot("felica_lock")
                && Bar.isKnownSlot("mode"), "known slots");
        check(!Bar.isKnownSlot("wifi"), "reject unknown slot");
        check(Bar.emptyHolder("        30:(remote_spen) holder=null ", "remote_spen"), "One UI free pen slot");
        check(Bar.emptyHolder("        26:(mode) holder=null ", "mode"), "One UI free mode slot");
        check(!Bar.emptyHolder("26:(mode) holder=null", "remote_spen"), "wrong slot");
        check(!Bar.emptyHolder("30:(remote_spen) holder=StatusBarIconHolder", "remote_spen"), "busy slot");
        for(int n=0;n<256;n++){
            String address=String.format(java.util.Locale.ROOT,"%02X:",n).repeat(5)+"AF";
            check(Forms.validAddress(address), "valid address");
            check(!Forms.validAddress(address.toLowerCase(java.util.Locale.ROOT)), "lowercase");
            check(!Forms.validAddress(address+"0"), "extra digit");
        }
        for(String form:Forms.IDS) check(Forms.validForm(form), "manual form");
        check(!Forms.validForm("auto") && !Forms.validForm(null), "reject non-manual forms");
        check(Badge.supportedOutput(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP), "a2dp output");
        check(Badge.supportedOutput(AudioDeviceInfo.TYPE_BLE_HEADSET), "le audio output");
        check(Badge.supportedOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO), "sco output");
        check(Badge.supportedOutput(AudioDeviceInfo.TYPE_HEARING_AID), "hearing aid output");
        check(!Badge.supportedOutput(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER), "speaker excluded");
        check(Badge.mediaOutput(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP), "a2dp media");
        check(Badge.mediaOutput(AudioDeviceInfo.TYPE_BLE_HEADSET), "le media");
        check(Badge.mediaOutput(AudioDeviceInfo.TYPE_HEARING_AID), "hearing aid media");
        check(!Badge.mediaOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO), "sco not media");
        check(Badge.callOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO), "sco call");
        check(!Badge.callOutput(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP), "a2dp not call");
        check(Badge.audioMajor(BluetoothClass.Device.Major.AUDIO_VIDEO), "audio major");
        check(Badge.audioMajor(BluetoothClass.Device.Major.UNCATEGORIZED), "uncategorized major");
        check(Badge.audioMajor(BluetoothClass.Device.Major.MISC), "misc major");
        int[] nonAudio = {
                BluetoothClass.Device.Major.WEARABLE,
                BluetoothClass.Device.Major.PHONE,
                BluetoothClass.Device.Major.COMPUTER,
                BluetoothClass.Device.Major.HEALTH,
                BluetoothClass.Device.Major.PERIPHERAL,
                BluetoothClass.Device.Major.IMAGING,
                BluetoothClass.Device.Major.TOY,
                BluetoothClass.Device.Major.NETWORKING
        };
        for (int major : nonAudio) {
            check(!Badge.audioMajor(major), "non-audio major");
            check(!Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, major,
                    true, false, false, false), "class filter excludes non-audio");
        }
        check(Badge.inCall(AudioManager.MODE_IN_CALL), "mode in call");
        check(Badge.inCall(AudioManager.MODE_IN_COMMUNICATION), "mode in communication");
        check(!Badge.inCall(AudioManager.MODE_NORMAL), "normal not in call");
        check(!Badge.inCall(AudioManager.MODE_RINGTONE), "ringtone not in call");
        int audioMajor = BluetoothClass.Device.Major.AUDIO_VIDEO;
        int unknownMajor = BluetoothClass.Device.Major.UNCATEGORIZED;
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, audioMajor,
                true, false, false, false) == false, "sco rejected on media route");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, audioMajor,
                true, false, true, false) == false, "sco rejected outside a call");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, audioMajor,
                true, false, true, true) == true, "sco accepted on call route");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                BluetoothClass.Device.Major.WEARABLE, true, false, true, true) == false,
                "wearable sco rejected during a call");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, unknownMajor,
                false, false, true, true) == true, "unknown class uses protocol");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, audioMajor,
                true, true, true, true) == false, "ignored sco rejected during a call");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, audioMajor,
                true, true, false, false) == false, "ignored media rejected");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, unknownMajor,
                false, false, false, false) == true, "unknown media accepted");
        check(Badge.acceptableOutput(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, unknownMajor,
                false, false, false, false) == false, "speaker never accepted");
        check(Badge.firstOutput(java.util.Arrays.asList(null, "first", "later"), candidate -> {
            if (!candidate.equals("first")) throw new AssertionError("scan continued after selection");
            return true;
        }).equals("first"), "skip null and stop at the first supported output");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP},
                new int[]{BluetoothClass.Device.Major.WEARABLE, audioMajor},
                new boolean[]{true, true}, new boolean[]{false, false}, false, false) == 1,
                "skip wearable and show headset");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{audioMajor}, new boolean[]{true}, new boolean[]{false},
                false, false) == -1, "misreported sco watch stays hidden idle");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP},
                new int[]{audioMajor, audioMajor}, new boolean[]{true, true},
                new boolean[]{false, false}, false, false) == 1,
                "idle scan skips sco watch and picks media headset");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP},
                new int[]{audioMajor, audioMajor}, new boolean[]{true, true},
                new boolean[]{true, false}, false, false) == 1,
                "ignored device falls back to another headset");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_A2DP},
                new int[]{audioMajor}, new boolean[]{true}, new boolean[]{true},
                false, false) == -1, "sole ignored device clears badge");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{BluetoothClass.Device.Major.WEARABLE}, new boolean[]{true},
                new boolean[]{false}, true, true) == -1,
                "wearable sco stays hidden during a call");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{audioMajor}, new boolean[]{true}, new boolean[]{false},
                true, true) == 0, "non-watch sco shows during a call");
        check(Forms.validForm(Forms.IGNORE), "ignore form");
        check(Forms.isIgnored(Forms.IGNORE), "ignore helper");
        check(!Forms.isIgnored("tws") && !Forms.isIgnored(null), "normal not ignored");
        check(!Forms.validForm("ignored") && !Forms.validForm("auto"), "reject unknown forms");
        Map<String, Object> oldExport = new TreeMap<>();
        oldExport.put(address(0xAA, 1), "tws");
        oldExport.put(address(0xAA, 2), "overear");
        TreeMap<String, String> oldExpected = new TreeMap<>();
        oldExpected.put(address(0xAA, 1), "tws");
        oldExpected.put(address(0xAA, 2), "overear");
        check(EarshotSettings.choices(oldExport).equals(oldExpected),
                "old settings export map accepted");
        Map<String, Object> ignoredExport = new TreeMap<>(oldExport);
        ignoredExport.put(address(0xAA, 3), Forms.IGNORE);
        TreeMap<String, String> parsed = EarshotSettings.choices(ignoredExport);
        check(Forms.IGNORE.equals(parsed.get(address(0xAA, 3))),
                "ignored choice accepted in settings map");
        check(EarshotSettings.choices(parsed).equals(parsed),
                "settings map round trips unchanged");
        Map<String, Object> bad = new TreeMap<>();
        bad.put(address(0xAA, 1).toLowerCase(java.util.Locale.ROOT), "tws");
        checkRejected(() -> EarshotSettings.choices(bad), "reject lowercase address");
        bad.clear();
        bad.put(address(0xAA, 1), "auto");
        checkRejected(() -> EarshotSettings.choices(bad), "reject non-form setting");
        bad.clear();
        bad.put(address(0xAA, 1), 7);
        checkRejected(() -> EarshotSettings.choices(bad), "reject non-string setting");
        checkRejected(() -> EarshotSettings.choices(null), "reject missing devices");
        Map<String, Object> full = new TreeMap<>();
        for (int i = 0; i < Forms.MAX_DEVICES; i++)
            full.put(String.format(java.util.Locale.ROOT, "02:%02X:00:00:00:00", i), "tws");
        check(EarshotSettings.choices(full).size() == Forms.MAX_DEVICES,
                "accept full settings map");
        full.put(address(0x03, 0), "tws");
        checkRejected(() -> EarshotSettings.choices(full), "reject oversized settings map");
        check(Devices.pairedVisible(BluetoothClass.Device.Major.MISC, true, null, false),
                "misc paired visible");
        check(Devices.pairedVisible(BluetoothClass.Device.Major.UNCATEGORIZED, true, null, false),
                "uncategorized paired visible");
        check(!Devices.pairedVisible(BluetoothClass.Device.Major.WEARABLE, true, null, false),
                "wearable hidden from paired list");
        check(!Devices.pairedVisible(BluetoothClass.Device.Major.PHONE, true, "tws", false),
                "non-ignored manual does not bypass major class");
        check(!Devices.pairedVisible(BluetoothClass.Device.Major.AUDIO_VIDEO, true, null, true),
                "hidden automatic stays hidden");
        check(Devices.pairedVisible(BluetoothClass.Device.Major.AUDIO_VIDEO, true, "tws", true),
                "manual choice overrides hidden flag");
        check(Devices.pairedVisible(BluetoothClass.Device.Major.WEARABLE, true, Forms.IGNORE, true),
                "ignored wearable overrides hidden and class");
        check(Devices.pairedVisible(BluetoothClass.Device.Major.WEARABLE, false, Forms.IGNORE, false),
                "ignored unknown class stays visible");
        check(!Devices.pairedVisible(BluetoothClass.Device.Major.AUDIO_VIDEO, false, null, false),
                "unknown class automatic hidden");
        check(!Devices.pairedVisible(BluetoothClass.Device.Major.AUDIO_VIDEO, false, "tws", false),
                "unknown class non-ignore hidden");
        check(Badge.modeOrNormal(() -> AudioManager.MODE_IN_CALL) == AudioManager.MODE_IN_CALL,
                "mode read succeeds");
        check(Badge.modeOrNormal(() -> {
            throw new RuntimeException("unavailable");
        }) == AudioManager.MODE_NORMAL, "mode failure falls back to normal");
        check(Badge.callFallback(31, true), "api31 call fallback allows sco");
        check(Badge.callFallback(32, true), "api32 call fallback allows sco");
        check(!Badge.callFallback(33, true), "api33 uses voice route");
        check(!Badge.callFallback(31, false), "api31 idle fallback stays media only");
        boolean callFallback = Badge.callFallback(31, true);
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{audioMajor}, new boolean[]{true}, new boolean[]{false},
                callFallback, true) == 0, "api<33 call fallback picks audio major sco");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{BluetoothClass.Device.Major.WEARABLE}, new boolean[]{true},
                new boolean[]{false}, callFallback, true) == -1,
                "api<33 call fallback rejects wearable sco");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{audioMajor}, new boolean[]{true}, new boolean[]{true},
                callFallback, true) == -1, "api<33 call fallback rejects ignored sco");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{audioMajor}, new boolean[]{true}, new boolean[]{false},
                Badge.callFallback(31, false), false) == -1,
                "api<33 idle fallback rejects sco");
        check(pick(new int[]{AudioDeviceInfo.TYPE_BLUETOOTH_SCO},
                new int[]{audioMajor}, new boolean[]{true}, new boolean[]{false},
                Badge.callFallback(33, true), true) == -1,
                "api33 fallback stays media only during calls");
        System.out.println("Bar checks: " + checks + " passed");
    }
}
