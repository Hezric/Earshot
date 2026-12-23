package com.hezric.headphonebadge;
import android.media.AudioDeviceInfo;

class BarChecks {
    private static int checks;

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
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
        System.out.println("Bar checks: " + checks + " passed");
    }
}
