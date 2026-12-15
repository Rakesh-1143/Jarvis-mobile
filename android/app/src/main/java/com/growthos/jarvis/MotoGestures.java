package com.growthos.jarvis;

import android.content.SharedPreferences;
import java.util.regex.Pattern;

/** "which gestures are on", "motorola features": the Motorola-style moves, each with on or off, in one short answer. */
final class MotoGestures {
    private MotoGestures() { }

    private static final Pattern ASK = Pattern.compile("^(?:what|which|show|list|tell me)(?: are| all)?(?: the| my)?\\s+"
            + "(?:gestures|moto actions|moto gestures|motorola features|motorola gestures|motorola actions|phone gestures)"
            + "(?:\\s+(?:are on|are there|do you have|do you know|can i use|you have|on this phone))?$"
            + "|^(?:gestures|moto actions|motorola features)\\s+(?:dikhao|batao|kaun se hain|kaunse hain|chupinchu|cheppu|enti|emiti)$");

    /** {"INFO", "moto14:gestures", ""}, else null. */
    static String[] parse(String t) {
        if (t == null || !(t.contains("gesture") || t.contains("moto"))) return null;
        return ASK.matcher(t).matches() ? new String[]{"INFO", "moto14:gestures", ""} : null;
    }

    /** The answer, from the saved choices. */
    static String words(SharedPreferences p) {
        return "Boss, flip to silence is " + on(p.getBoolean(FlipToSilence.KEY, true))
                + ", pick up to stop ringing is " + on(p.getBoolean(FlipToSilence.KEY_LIFT, true))
                + ", chop for torch is " + on(p.getBoolean(ChopTorch.KEY, false))
                + ", twist for camera is " + on(p.getBoolean(TwistCamera.KEY, false))
                + ", and flip for do not disturb is " + on(p.getBoolean(FlipForDnd.KEY, false))
                + ". Say turn on or turn off with the name.";
    }

    private static String on(boolean b) { return b ? "on" : "off"; }
}
