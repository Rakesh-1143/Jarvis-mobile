package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Buttons that are only a picture, said the way people see them: "the hamburger", "three lines", "three dots",
 * "back arrow", "magnifying glass", "send arrow", "the cross", "plus", "pencil". Also sentences that point at one:
 * "on top there are three lines, can you click on it", "open the side menu". Plain Java, unit-tested.
 */
final class IconWords {
    private IconWords() { }

    private static final String END = "(?:\\s+(?:icon|button|symbol|sign|menu))?";
    private static final Pattern MENU = Pattern.compile("(?:the\\s+)?(?:(?:two|three|2|3)\\s+(?:horizontal\\s+)?(?:lines?|bars?|stripes?)(?:\\s+icon)?|line icon|hamburger"
            + "|(?:side\\s*|main\\s+|navigation\\s+|nav\\s+)?menu|side\\s*bar|(?:navigation\\s+|nav\\s+|side\\s+)?drawer|navigation)" + END);
    private static final Pattern MORE = Pattern.compile("(?:the\\s+)?(?:(?:three|3)\\s+(?:vertical\\s+)?dots?|dots|more|more options|options|kebab|overflow)" + END);
    private static final Pattern BACK = Pattern.compile("(?:the\\s+)?(?:back|back arrow|go back arrow|left arrow|navigate up)" + END);
    private static final Pattern SEND = Pattern.compile("(?:the\\s+)?(?:send|send arrow|arrow|up arrow|paper plane)" + END);
    private static final Pattern SEARCH = Pattern.compile("(?:the\\s+)?(?:search|magnifying glass|magnifier|search glass)" + END);
    private static final Pattern CLOSE = Pattern.compile("(?:the\\s+)?(?:close|cross|x|cancel cross)" + END);
    private static final Pattern PLUS = Pattern.compile("(?:the\\s+)?(?:plus|add|\\+)" + END);
    private static final Pattern NEW_CHAT = Pattern.compile("(?:the\\s+)?(?:new chat|new conversation|start new chat|start a new chat|compose)" + END);
    private static final Pattern EDIT = Pattern.compile("(?:the\\s+)?(?:pencil|edit|pen)" + END);

    private static final Pattern CAPTIONS = Pattern.compile("(?:the\\s+)?(?:(?:closed\\s+)?captions?|subtitles?|cc)" + END);
    private static final Pattern FULL = Pattern.compile("(?:the\\s+)?full\\s*screen(?:\\s+mode)?" + END);

    /**
     * {labels apps give the icon..., corner to fall back to} or null. The corner is "" when guessing by place would be
     * unsafe (only the menu, three dots and back arrow sit in fixed corners of a toolbar).
     */
    static String[] icon(String words) {
        String w = AppMatcher.norm(words);
        if (MENU.matcher(w).matches()) return new String[]{"menu", "open menu", "main menu", "navigation menu", "open navigation drawer", "open drawer", "drawer", "navigation drawer",
                "open sidebar", "sidebar", "side menu", "toggle sidebar", "show sidebar", "hamburger", "open navigation menu", "top-left"};
        if (MORE.matcher(w).matches()) return new String[]{"more options", "more", "options", "more actions", "overflow", "top-right"};
        if (BACK.matcher(w).matches()) return new String[]{"navigate up", "back", "go back", "up", "top-left"};
        if (SEND.matcher(w).matches()) return new String[]{"send", "send message", "send button", "submit", ""};
        if (SEARCH.matcher(w).matches()) return new String[]{"search", "search button", "search icon", "find", ""};
        if (CLOSE.matcher(w).matches()) return new String[]{"close", "dismiss", "close button", "cancel", "clear", ""};
        if (PLUS.matcher(w).matches()) return new String[]{"add", "plus", "new", "create", "add files", "attach", "add attachment", ""};
        if (NEW_CHAT.matcher(w).matches()) return new String[]{"new chat", "start new chat", "new conversation", "compose", "new message", "start a new chat", ""};
        if (EDIT.matcher(w).matches()) return new String[]{"edit", "compose", "new chat", "write", "pencil", ""};
        if (CAPTIONS.matcher(w).matches()) return new String[]{"captions", "subtitles", "closed captions", "subtitles cc", "turn on captions", "turn off captions", "cc", ""};
        if (FULL.matcher(w).matches()) return new String[]{"full screen", "fullscreen", "enter fullscreen", "enter full screen", "exit fullscreen", "exit full screen", "toggle fullscreen", "fullscreen button", ""};
        return null;
    }

    /**
     * Where to tap when no label matched: the icon's own corner, turned by a said place ("three dots at the bottom" →
     * bottom-right), or the said place alone for "the icon at the top right". "" = don't guess.
     */
    private static final Pattern BARE = Pattern.compile("(?:(?:the\\s+)?(?:icon|button|one|thing|symbol))?");

    static String fallbackCorner(String[] icon, String words, String place) {
        String p = place == null ? "" : place;
        boolean bare = words == null || BARE.matcher(words.trim()).matches();
        if (icon == null) return bare && !p.isEmpty() ? p : "";
        String c = icon[icon.length - 1];
        if (c.isEmpty()) return "";
        if (p.isEmpty() || p.contains("-")) return p.isEmpty() ? c : p;
        String v = p.matches("top|bottom") ? p : c.replaceAll("-.*", "");
        String h = p.matches("left|right") ? p : c.replaceAll(".*-", "");
        return v + "-" + h;
    }

    /**
     * Which small button to tap in a corner: index into the boxes {left, top, right, bottom}, or -1. Buttons with no
     * words (iconOnly) win over ones with words; then the one nearest the corner. The menu at "top-left" is the first
     * icon in the toolbar.
     */
    static int pickCorner(String corner, int[][] boxes, boolean[] iconOnly, float w, float h) {
        if (corner == null || corner.isEmpty() || boxes == null) return -1;
        float cx = corner.contains("right") ? w : corner.contains("left") ? 0 : w / 2f, cy = corner.contains("bottom") ? h : 0;
        int best = -1; boolean bestIcon = false; double bestD = Double.MAX_VALUE;
        for (int i = 0; i < boxes.length; i++) {
            int[] b = boxes[i];
            float x = (b[0] + b[2]) / 2f, y = (b[1] + b[3]) / 2f;
            if (!ScreenControl.inPlace(corner, x, y, w, h)) continue;
            boolean ic = iconOnly != null && i < iconOnly.length && iconOnly[i];
            double d = Math.hypot(x - cx, y - cy);
            if (best < 0 || ic && !bestIcon || ic == bestIcon && d < bestD) { best = i; bestIcon = ic; bestD = d; }
        }
        return best;
    }

    private static final String PLACE = "(?:(?:on|at|in)\\s+(?:the\\s+)?(?:very\\s+)?)?(top|bottom|upper|lower)(?:\\s+(left|right))?(?:\\s+(?:side|corner|of the screen))?";
    private static final String SEE = "(?:there\\s+(?:is|are|s)|theres|there's|i\\s+(?:can\\s+)?see|you\\s+(?:can\\s+)?see|we\\s+have|it\\s+has|there\\s+(?:is|are)\\s+(?:a|an|some))";
    private static final String ACT = "(?:,?\\s*(?:and|so)\\s+)?(?:(?:can|could|will|would)\\s+you\\s+|please\\s+|just\\s+)?(?:click|tap|press|touch|hit|select|open)(?:\\s+on)?\\s+(?:it|that|them|those|this|that one|it once)(?:\\s+please)?";
    /** "on top there are three lines can you click on it" / "there are three lines on top, tap it". */
    private static final Pattern POINTED = Pattern.compile("^(?:" + PLACE + "\\s+)?" + SEE + "\\s+(?:a\\s+|an\\s+|the\\s+|some\\s+)?(.+?)(?:\\s+" + PLACE + ")?\\s+" + ACT + "$");
    private static final Pattern OPEN_MENU = Pattern.compile("^(?:open|show|pull out|bring up|expand)(?:\\s+up)?\\s+(?:the\\s+|my\\s+)?"
            + "(side\\s*menu|side\\s*bar|navigation drawer|navigation menu|nav drawer|nav menu|drawer|hamburger(?: menu)?|main menu|(?:two|three|2|3) lines?(?: menu)?)$");

    private static final Pattern PUNCT = Pattern.compile("[,?.!]"), SPACES = Pattern.compile("\\s+");
    private static final Pattern KIND_END = Pattern.compile("\\s+(?:icon|button|symbol|sign)$");
    private static final Pattern CALLED = Pattern.compile("^(?:button|icon|option|link|tab)\\s+(?:called|named|saying|that says)\\s+");

    /** The tap target for a sentence that points at a button, or null: "on top there are three lines can you click on it" → "three lines at the top". */
    static String tapPhrase(String said) {
        String t = SPACES.matcher(PUNCT.matcher(AppMatcher.norm(said)).replaceAll(" ")).replaceAll(" ").trim();
        Matcher m = OPEN_MENU.matcher(t);
        if (m.matches()) return m.group(1);
        m = POINTED.matcher(t);
        if (!m.matches()) return null;
        String what = CALLED.matcher(KIND_END.matcher(m.group(3)).replaceFirst("")).replaceFirst("").trim();
        if (what.isEmpty() || what.split(" ").length > 5) return null;
        String v = m.group(1) != null ? m.group(1) : m.group(4), h = m.group(1) != null ? m.group(2) : m.group(5);
        if (v == null) return what;
        v = v.replace("upper", "top").replace("lower", "bottom");
        return what + " at the " + v + (h == null ? "" : " " + h);
    }
}
