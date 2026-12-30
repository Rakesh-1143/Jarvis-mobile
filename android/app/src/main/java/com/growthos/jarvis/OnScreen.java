package com.growthos.jarvis;

import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Words that name a button on the screen now: "go to the calls tab", "open my profile", "new chat", "archived". It is pressed
 * at once, so this works without internet and uses none of the AI's free requests. Only a button with exactly that name counts
 * (it may also say what is new on it: "Calls, 2 new"). It is pressed by a "tap ..." command, so Jarvis still asks before anything
 * that sends, calls, shares, pays or deletes, and never presses anything in a bank or payment app.
 * With a chat open, "send hi" types it there and asks before it is sent.
 */
final class OnScreen {
    private OnScreen() { }

    private static final Pattern GO = Pattern.compile("^(?:open|show|see|check|select|choose|go\\s+(?:in)?to|switch\\s+to|change\\s+to|move\\s+to|take\\s+me\\s+to|bring\\s+up)\\s+(?:me\\s+)?(?=\\S)");
    private static final Pattern SMALL = Pattern.compile("^(?:(?:the|my|a|an|on|to)\\s+)+(?=\\S)");
    private static final Pattern THING = Pattern.compile("(?<=\\S)\\s+(?:tab|button|icon|option|section|page)(?:\\s+(?:please|now))?$");
    /** After the name on a tab: "Calls, 2 new notifications", "Home, tab, 1 of 5", "Profile, selected". */
    private static final Pattern STATE = Pattern.compile("(?:\\s+(?:\\d+|new|unread|tab|button|(?:not\\s+)?selected|notifications?|of|items?|messages?))+$");
    private static final int MAX_WORDS = 4, MAX_LABEL = 60;

    private static final Pattern CHAT_APP = Pattern.compile("com\\.whatsapp(?:\\.w4b)?|org\\.telegram\\.messenger(?:\\..*)?|com\\.google\\.android\\.apps\\.(?:messaging|dynamite)|com\\.instagram\\.android"
            + "|com\\.facebook\\.(?:orca|mlite)|com\\.snapchat\\.android|org\\.thoughtcrime\\.securesms|com\\.discord|com\\.Slack|com\\.microsoft\\.teams");
    private static final Pattern SEND = Pattern.compile("^(?:send|text|reply(?:\\s+with)?|write\\s+back)\\s+(.+)$");
    /** What is sent or who gets it, not the words of a message: "send it", "send a photo", "send him my location". */
    private static final Pattern NOT_WORDS = Pattern.compile("^(?:it|this|that|these|those|him|her|them|me|us|everyone|everybody|to|a|an|the|my|your|his|our|some|any|\\d+|money|payment|photos?|pictures?|pics?|images?|videos?"
            + "|voice|audio|location|documents?|files?|contacts?|stickers?|gifs?|e?mails?|sms|links?|invite|feedback|request|message|text)\\b.*|.*\\bto\\s+\\S+$");

    /** The names the button may have in "open a new tab" (new tab), "go to the calls tab" (calls tab, calls), the likelier first; none when the words can't be one. Pure (unit-tested). */
    static List<String> names(String heard) {
        List<String> out = new ArrayList<>();
        String full = SMALL.matcher(GO.matcher(words(heard)).replaceFirst("")).replaceFirst("").trim(), bare = THING.matcher(full).replaceFirst("").trim();
        if (full.isEmpty() || bare.split(" ").length > MAX_WORDS || !full.matches(".*\\p{L}.*")) return out;
        out.add(full);
        if (!bare.equals(full) && !bare.matches("(?:new|next|previous|first|last|other|this|that|close|back)")) out.add(bare);
        if (bare.matches("status(?:es)?|status updates?|stories")) out.add("updates"); // WhatsApp keeps them in its "Updates" tab
        return out;
    }

    /** "Open ...", "go to ...", "the ... tab": the words ask for something on the screen, they don't only happen to be a button's name. */
    static boolean asked(String heard) {
        String t = words(heard);
        return GO.matcher(t).find() || THING.matcher(t).find();
    }

    /** True when the words end in "tab", "button" or the like: a thing on the screen, never an app. Pure (unit-tested). */
    static boolean thing(String words) { return words != null && THING.matcher(words(words)).find(); }

    /** True when the button's label is the name said: "Calls, 2 new notifications" and "calls", "Message" and "messages". Pure (unit-tested). */
    static boolean same(String label, String name) {
        String l = AppMatcher.norm(label), n = AppMatcher.norm(name);
        if (l.isEmpty() || n.isEmpty()) return false;
        if (l.equals(n)) return true;
        l = STATE.matcher(l).replaceFirst("");
        return l.equals(n) || l.equals(n + "s") || n.equals(l + "s");
    }

    private static String words(String heard) {
        return heard == null ? "" : VoicePatterns.stripRepeated(VoicePatterns.WAKE_START.matcher(VoicePatterns.plain(heard)).replaceFirst(""), VoiceCommand.POLITE_START).replaceFirst("(?:\\s+(?:please|now))+$", "").trim();
    }

    /**
     * "Tap" the button on the screen that these words name, or null. openMic: heard without "Hey Jarvis", so it may be talk in the
     * room; then a bare name ("new chat") only counts for a small button, never for a row in a list.
     */
    static VoiceCommand tap(String heard, boolean openMic) {
        WhatsAppSender s = WhatsAppSender.instance;
        List<String> names = s == null ? new ArrayList<>() : names(heard);
        AccessibilityNodeInfo root = names.isEmpty() ? null : s.appRoot();
        if (root == null) return null;
        boolean strict = openMic && !asked(heard);
        String said = names.get(0);
        if (strict && !said.contains(" ") && said.length() < 6 && !RequestWords.action(said)) return null;
        for (String name : names) {
            String label = find(root, name, strict ? s.getResources().getDisplayMetrics() : null, 0);
            if (label != null) return VoiceCommand.tap(label);
        }
        return null;
    }

    private static String find(AccessibilityNodeInfo n, String name, DisplayMetrics small, int depth) {
        if (n == null || depth > 40) return null;
        AccessibilityNodeInfo press = n.isClickable() ? n : n.getParent() != null && n.getParent().isClickable() ? n.getParent() : null;
        if (press != null && n.isVisibleToUser() && !n.isPassword() && !n.isEditable() && (small == null || small(press, small)))
            for (CharSequence l : new CharSequence[]{n.getText(), n.getContentDescription()})
                if (l != null && l.length() <= MAX_LABEL && same(l.toString(), name)) return AppMatcher.norm(l.toString());
        for (int i = 0; i < n.getChildCount(); i++) { String hit = find(n.getChild(i), name, small, depth + 1); if (hit != null) return hit; }
        return null;
    }

    private static boolean small(AccessibilityNodeInfo n, DisplayMetrics d) {
        Rect r = new Rect(); n.getBoundsInScreen(r);
        return !r.isEmpty() && r.width() < d.widthPixels * 0.6f && r.height() < d.heightPixels * 0.12f;
    }

    /** "Send hi" with a chat open: typed into its box and sent after a yes. Null when no chat is open or no words of a message were said. */
    static VoiceCommand send(String heard) {
        String text = message(heard), app = text == null ? null : WhatsAppSender.foregroundApp();
        if (app == null || !CHAT_APP.matcher(app).matches() || !box(WhatsAppSender.controlRoot(), 0)) return null;
        VoiceCommand c = VoiceCommand.parse("type " + text + " and send it");
        return c.type == VoiceCommand.Type.TYPE_IN ? c : null;
    }

    /** The words to send in "send hi", "reply with ok"; null for "send it", "send a photo", "send hi to ravi". Pure (unit-tested). */
    static String message(String heard) {
        Matcher m = SEND.matcher(words(heard));
        return m.matches() && !NOT_WORDS.matcher(m.group(1)).matches() ? m.group(1) : null;
    }

    private static boolean box(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 40) return false;
        if (n.isEditable() && n.isVisibleToUser() && !n.isPassword() && !(n.getViewIdResourceName() + " " + n.getHintText() + " " + n.getText()).toLowerCase(Locale.ROOT).contains("search")) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (box(n.getChild(i), depth + 1)) return true;
        return false;
    }
}
