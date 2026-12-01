package com.growthos.jarvis;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Using the screen like a person, said in one sentence (done on the phone, no Gemini needed):
 *   "type hello in the search bar", "search for biryani here", "press enter", "scroll to the top",
 *   "scroll right", "zoom in", "hide the keyboard", "copy the link", "copy Ravi's number",
 *   "long press the message", "double tap", "refresh", "swipe left", "next photo",
 *   "scroll down to Ravi", "find Wi-Fi on the screen and tap it", "share this", "send it", "like this post",
 * and looking at it (with Gemini): "what am I looking at", "what's in this picture", "describe my screen".
 * Parsing and picking text are plain Java (unit-tested).
 */
final class ScreenControl {
    private ScreenControl() { }

    private static final String FIELD = "(search bar|search box|search field|search|message box|message field|message|text box|text field|comment box|comment|chat box|chat|"
            + "address bar|url bar|address|name field|name|email field|email|caption|title|subject|note|reply box|reply|box|field|[a-z]+ box|[a-z]+ field|[a-z]+ bar)";
    private static final Pattern TYPE_IN = Pattern.compile("^(?:type|write|enter|put|fill in|fill)\\s+(.+?)\\s+(?:in|into|on|inside|in to)\\s+(?:the\\s+|this\\s+|that\\s+)?" + FIELD + "$");
    private static final Pattern SEARCH_HERE = Pattern.compile("^search\\s+(?:for\\s+)?(.+?)\\s+(?:here|in this app|on this page|in here)$|^(?:search|look)\\s+(?:here|in this app)\\s+for\\s+(.+)$");
    /** "press enter" presses the keyboard key; "tap search" still taps the search button (TAP). */
    private static final Pattern ENTER = Pattern.compile("^(?:press|hit)\\s+(?:the\\s+)?(enter|go|done|submit|return)(?:\\s+(?:key|button))?$|^submit(?: it)?$");
    private static final Pattern EDGE = Pattern.compile("^(?:scroll|go|jump|move|take me)\\s+(?:(?:down|up)\\s+)?(?:all the way\\s+)?(?:back\\s+)?(?:to\\s+)?(?:the\\s+)?(top|bottom|end|start|beginning)(?:\\s+of\\s+(?:the\\s+)?(?:page|list|chat|screen|feed))?$|^scroll all the way (up|down)$");
    private static final Pattern SIDE = Pattern.compile("^(?:scroll|move|slide)\\s+(?:to the\\s+)?(left|right)$");
    private static final Pattern ZOOM = Pattern.compile("^zoom\\s+(in|out)(?:\\s+(?:a bit|a little|more))?$|^make (?:it|the (?:text|page|picture|photo|map|image)) (bigger|smaller)$");
    private static final Pattern KEYBOARD = Pattern.compile("^(?:hide|close|dismiss|remove|put away)\\s+(?:the\\s+)?keyboard$");
    private static final Pattern LONG = Pattern.compile("^(?:long press|long-press|long tap|long click|press and hold|tap and hold|touch and hold)(?:\\s+(?:on\\s+)?(?:the\\s+)?(.+?))?(?:\\s+(?:button|icon|message|chat))?$");
    private static final Pattern DOUBLE = Pattern.compile("^(?:double tap|double-tap|double click|double press)(?:\\s+(?:on\\s+)?(?:the\\s+)?(.+?))?$");
    private static final Pattern REFRESH = Pattern.compile("^(?:refresh|reload|pull to refresh|pull down to refresh|swipe down to refresh)(?:\\s+(?:the|this|my))?(?:\\s+(?:page|screen|feed|app|list|it|chats?|inbox|mails?|emails?|website|site))?$");
    /** A finger swipe: "swipe left" brings the next photo/page, like a thumb does. */
    private static final Pattern SWIPE = Pattern.compile("^swipe\\s+(?:to the\\s+)?(left|right)$");
    private static final Pattern NEXT = Pattern.compile("^(?:(?:go to|show(?: me)?) (?:the )?)?(next|previous|prev)\\s+(?:photo|picture|pic|image|slide|card)$");
    /** "scroll down to Ravi", "scroll until you see Settings", "find Wi-Fi on the screen" (+ "and tap it"). */
    private static final Pattern FIND = Pattern.compile("^(?:(?:scroll|swipe)(?:\\s+(?:down|up))?|go (?:down|up)|keep scrolling)\\s+(?:to|till|until|untill)\\s+(?:you\\s+(?:see|find|reach|get to)\\s+|i\\s+see\\s+)?(?:the\\s+)?(.+?)$"
            + "|^(?:find|look for|locate)\\s+(?:the\\s+)?(.+?)\\s+on\\s+(?:the|this|my)\\s+(?:screen|page|list)$|^find and (?:tap|click|open|select)(?: on)?\\s+(?:the\\s+)?(.+)$");
    private static final Pattern AND_TAP = Pattern.compile("^(.+?)\\s+and\\s+(?:tap|click|open|select|press)(?: on)?\\s+(?:it|that|them)$");
    /** Everyday buttons said like a person: "share this", "send it", "like this post". */
    private static final Pattern BUTTON = Pattern.compile("^(share|send|like|save|download|forward|follow|subscribe|unsubscribe|delete)\\s+(?:it|this|that)(?:\\s+(?:post|photo|picture|video|reel|message|song|page|link|channel|account))?$");
    private static final Pattern COPY = Pattern.compile("^copy\\s+(?:the\\s+|this\\s+|that\\s+)?(.+)$");
    private static final Pattern NOT_COPY = Pattern.compile("(?:that|this|it|text|the text|all|everything|all the text)");
    private static final Pattern LOOK = Pattern.compile("^(?:what am i looking at|what(?:'s|s| is) (?:this|that)(?: on (?:my|the) screen)?|describe (?:my|the|this) screen|explain (?:this|the|my) (?:screen|page|picture|photo|image|chart|graph|error|message)"
            + "|what(?:'s|s| is) in (?:this|the) (?:picture|photo|image|pic|screenshot|video)|what does (?:this|it|the screen) say|read (?:this|the) (?:image|picture|photo)"
            + "|what do you see(?: on (?:my|the) screen)?|can you see (?:my|the) screen|look at (?:my|the|this) screen)$|^look at (?:my|the|this) screen and (.+)$|^(?:on|from) (?:my|the|this) screen,? (.+)$");

    /** {type, target, message} or null. Types: TYPE_IN (field, text; field ending "!" = press enter), SCREEN_CMD (op), COPY_TEXT (what), SCREEN_LOOK (question). */
    static String[] parse(String t) {
        Matcher m;
        if ((m = SEARCH_HERE.matcher(t)).matches()) return new String[]{"TYPE_IN", "search!", m.group(1) != null ? m.group(1) : m.group(2)};
        if ((m = TYPE_IN.matcher(t)).matches()) {
            String field = m.group(2);
            return new String[]{"TYPE_IN", field.equals("box") || field.equals("field") ? "" : field.replaceFirst("\\s+(?:box|field|bar)$", ""), m.group(1)};
        }
        if ((m = ENTER.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "enter:" + (m.group(1) == null ? "enter" : m.group(1)), ""};
        if ((m = BUTTON.matcher(t)).matches()) return new String[]{"TAP", m.group(1), ""};
        if ((m = EDGE.matcher(t)).matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            return new String[]{"SCREEN_CMD", w.matches("top|start|beginning|up") ? "scroll_top" : "scroll_bottom", ""};
        }
        String find = find(t);
        if (find != null) return new String[]{"SCREEN_CMD", find, ""};
        if ((m = SIDE.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "scroll_" + m.group(1), ""};
        if ((m = ZOOM.matcher(t)).matches()) {
            String w = m.group(1) != null ? m.group(1) : m.group(2);
            return new String[]{"SCREEN_CMD", w.equals("in") || w.equals("bigger") ? "zoom_in" : "zoom_out", ""};
        }
        if (KEYBOARD.matcher(t).matches()) return new String[]{"SCREEN_CMD", "hide_keyboard", ""};
        if ((m = LONG.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "long:" + (m.group(1) == null || m.group(1).matches("it|this|that|here") ? "" : m.group(1)), ""};
        if ((m = DOUBLE.matcher(t)).matches()) return new String[]{"SCREEN_CMD", "double:" + (m.group(1) == null || m.group(1).matches("it|this|that|here|the screen|screen") ? "" : m.group(1)), ""};
        if (REFRESH.matcher(t).matches()) return new String[]{"SCREEN_CMD", "refresh", ""};
        if ((m = SWIPE.matcher(t)).matches()) return new String[]{"SCREEN_CMD", m.group(1).equals("left") ? "scroll_right" : "scroll_left", ""};
        if ((m = NEXT.matcher(t)).matches()) return new String[]{"SCREEN_CMD", m.group(1).equals("next") ? "scroll_right" : "scroll_left", ""};
        if ((m = LOOK.matcher(t)).matches()) {
            String q = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : "";
            return new String[]{"SCREEN_LOOK", q, ""};
        }
        if ((m = COPY.matcher(t)).matches() && !NOT_COPY.matcher(m.group(1)).matches() && m.group(1).split(" ").length <= 5)
            return new String[]{"COPY_TEXT", m.group(1).replaceFirst("\\s+(?:on|from) (?:the |my |this )?screen$", ""), ""};
        return null;
    }

    /** "find:<words>" or "findtap:<words>" for scroll-until-seen, or null. */
    private static String find(String t) {
        Matcher m = AND_TAP.matcher(t);
        boolean tap = m.matches();
        String inner = tap ? m.group(1) : t;
        if ((m = FIND.matcher(inner)).matches()) {
            String what = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            if (m.group(3) != null) tap = true;
            what = what.replaceFirst("\\s+(?:on|in)\\s+(?:the|this|my)\\s+(?:screen|page|list)$", "").replaceFirst("\\s+(?:button|option|setting|chat)$", "").trim();
            if (what.isEmpty() || what.matches("(?:top|bottom|end|start|beginning|it|this|that)(?: of .*)?")) return null;
            return (tap ? "findtap:" : "find:") + what;
        }
        return null;
    }

    /** Numbers with 4+ digits and e-mail addresses never go to Gemini. */
    static String maskForAi(String s) {
        return s == null ? "" : s.replaceAll("\\d[\\d\\s-]{2,}\\d", "[number]").replaceAll("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+", "[email]");
    }

    private static final Pattern LINK = Pattern.compile("(?:https?://|www\\.)\\S+");
    private static final Pattern PHONE = Pattern.compile("\\+?\\d[\\d\\s-]{6,}\\d");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern CODE = Pattern.compile("\\b\\d{4,8}\\b");

    /** The text to copy for "link", "number", "email", "code", or the shown text that holds all the words. */
    static String pickText(List<String> shown, String what) {
        String w = what.toLowerCase(Locale.ROOT).replaceAll("'s\\b", "").trim();
        Pattern kind = w.matches(".*\\b(?:link|url|website|web address)\\b.*") ? LINK
                : w.matches(".*\\b(?:email|e-mail|mail id|email address)\\b.*") ? EMAIL
                : w.matches(".*\\b(?:number|phone|mobile|contact)\\b.*") ? PHONE
                : w.matches(".*\\b(?:code|otp|pin)\\b.*") ? CODE : null;
        String who = w.replaceAll("\\b(?:web address|email address|e-mail address|mail id|phone number|mobile number|contact number|link|url|website|email|e-mail|number|phone|mobile|contact|address|id|code|otp|pin|the|my|this|that)\\b", " ").replaceAll("\\s+", " ").trim();
        if (kind == CODE) {
            // "Your OTP is 482913" beats the digits inside a phone number.
            String loose = null;
            for (String line : shown) {
                Matcher k = CODE.matcher(line);
                if (!k.find() || PHONE.matcher(line).find()) continue;
                if (line.toLowerCase(Locale.ROOT).matches(".*\\b(?:code|otp|pin|verification|one time password|password)\\b.*")) return k.group();
                if (loose == null) loose = k.group();
            }
            return loose;
        }
        if (kind != null) {
            // With a name ("Ravi's number"): the value next to that name first.
            for (int i = 0; i < shown.size(); i++) {
                Matcher k = kind.matcher(shown.get(i));
                if (!k.find()) continue;
                boolean named = who.isEmpty() || shown.get(i).toLowerCase(Locale.ROOT).contains(who) || (i > 0 && shown.get(i - 1).toLowerCase(Locale.ROOT).contains(who));
                if (named) return k.group().trim();
            }
            return null;
        }
        String best = null;
        for (String s : shown) {
            String l = s.toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String part : w.split(" ")) if (part.length() > 1 && !l.contains(part)) { all = false; break; }
            if (all && (best == null || s.length() < best.length())) best = s;
        }
        return best;
    }
}
