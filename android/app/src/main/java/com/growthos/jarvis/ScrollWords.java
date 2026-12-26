package com.growthos.jarvis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Scrolling as people say it: "scroll on YouTube", "youtube lo scroll cheyyi", "Instagram mein neeche scroll karo", "scroll
 * the screen", "next short", "swipe back". "Scroll on YouTube" used to search YouTube for the word "scroll", and most of the
 * others went to the AI or were not understood.
 * Every word has to be known here, so "scroll down to Ravi", "scroll to the top" and "search scroll saw" keep their own rules.
 * Plain Java (ScrollWordsTest).
 */
final class ScrollWords {
    private ScrollWords() { }

    /** The message of a SCROLL that isn't an app's name: the next or previous reel by name, "swipe back", "swipe up". */
    static final String SHORTS = "shorts", SWIPE_BACK = "swipe back", SWIPE_UP = "swipe up";
    /** The next (down) or previous (up) thing of whatever is on screen, as the online AI asks for it. */
    static final String ITEM = "item";
    /** The same said by the owner: what is on screen decides, or the online AI when that doesn't ("show me the one before" in a chat list). */
    static final String ONE = "one";

    private static Set<String> set(String words) { return new HashSet<>(Arrays.asList(words.split(" "))); }

    /** Also as it is misheard. Only counts when every other word fits too. */
    private static final Set<String> SCROLL = set("scroll scrolls scrolled scrolling scroller scrol skroll skrol scrole scrawl stroll squirrel swipe swiping swiped"),
            UP = set("up upar uppar oopar upper above paiki paina paiku meediki meedaki upwards upward pyki previous back"),
            DOWN = set("down neeche niche nichay neechay below kindaki kindiki kindhaki kinda downwards downward next more further"),
            /** Words that say nothing about where or which way. */
            FILLER = set("the a on in at to of it please and this that my now again once also just little bit some slowly fast continue keep start do can you one by through"
                    + " karo kar karna kardo karde do kariye kijiye dijiye mein me main mai par pe pay ko ki ka ke aur thoda thodi zara ek baar side taraf"
                    + " lo loo la ni nu chey cheyyi cheyi cheyu chei cheyyandi cheyandi chesey cheseyi cheseyyi cheseyandi cheyyava cheyava konchem inka inkoka sari okasari jaruppu jarupu"
                    + " screen page feed app list video videos short shorts reel reels comments comment post posts home timeline results here"),
            APPS = set("youtube whatsapp instagram insta facebook fb chrome google browser telegram twitter snapchat flipkart amazon gmail linkedin pinterest reddit spotify hotstar jiohotstar netflix threads quora"
                    + " moj josh sharechat meesho myntra swiggy zomato inshorts news settings");

    private static final String REEL = "(?:youtube\\s+|instagram\\s+|insta\\s+)?(?:shorts?|reels?)", REEL_END = "(?:\\s+(?:please|now|karo|kar do|chalao|lagao|dikhao|play|chey|cheyyi|pettu|petu|choopinchu|chupinchu|ko|ki|pe|par))*$";
    private static final Pattern NEXT_REEL = Pattern.compile("^(?:(?:go|move|skip|swipe|scroll|jump)(?: back)? to|show|play|open|swipe|scroll|skip)?\\s*(?:me\\s+)?(?:the\\s+)?(?:(next|agla|agli|agle|tar[uv]+ata|taruvathi|another|skip(?: this| the)?)|(previous|last|earlier|pichla|pichli|pichle|mundu|munduti|venakati))\\s+" + REEL + REEL_END
            + "|^(?:(skip|change|next)|(go back|swipe back|scroll back))\\s+(?:(?:to|in|on|the|this|that|a|my|one)\\s+)*" + REEL + REEL_END);
    private static final Pattern STOP = Pattern.compile("^(?:stop|don't|dont|do not|no)(?:\\s+(?:the|auto))?\\s+(?:scroll|scrolling)(?:\\s+(?:please|now|it|karo|the screen|the page))*$"
            + "|^(?:auto\\s+)?scroll(?:ing)?\\s+(?:stop|band|bandh|mat|aapu|apu|aapey|apey|aapeyi|vaddu|oddu)(?:\\s+(?:karo|kar do|kar|chey|cheyyi|cheyi))?$");
    private static final Pattern BACK = Pattern.compile("^(?:swipe|swiping|swiped)\\s+(?:it\\s+|the\\s+(?:screen|page)\\s+)?back(?:\\s+(?:please|now|again|karo|kar do|chey|cheyyi))*$|^swipe\\s+(?:to\\s+)?(?:the\\s+)?(?:previous|last)(?:\\s+one)?$|^(?:peeche|venakki|venakku)\\s+swipe(?:\\s+(?:karo|kar do|chey|cheyyi))?$");
    private static final Pattern FINGER_UP = Pattern.compile("^swipe\\s+(?:it\\s+)?(?:up|upwards?)(?:\\s+(?:please|now|again))*$");

    // ---- "The one before", "agla wala" ----

    private static final String NEXT = "next|another|other|agla|agli|agle|tar[uv]+ath?a|tarwatha?|inko|inkoka|vere", PREVIOUS = "previous|prev|last|earlier|pichla|pichli|pichle|peechla|peechli|mundu|munupati|venakati";
    private static final String THING = "(?:ones?|videos?|vedio|clips?|reels?|shorts?|posts?|story|stories|status|wal[aeiy]|vaal[aei]|waal[aei]|di|dhi|daani?ki|danni)";
    private static final String TO = "(?:(?:please|now|just)\\s+)*(?:(?:(?:go|move|skip|jump|get|swipe|scroll|switch|come|return|change|take(?: me| us| it)?|bring(?: me| us| it)?)(?:\\s+back)?(?:\\s+(?:to|on))?|show(?: me| us)?|play|open|see|watch|give me|let me see|i want(?: to (?:see|watch))?)\\s+)?(?:the\\s+|that\\s+|my\\s+)?";
    private static final String DO = "(?:\\s+(?:please|now|again|for me|dikhao|dikha do|dikhana|chalao|chala do|lagao|laga do|pe jao|par jao|ko jao|jao|karo|kar do|choopinchu|chupinchu|chupi|choopi|pettu|petu|veyyi|vey|ki|ku|vellu|cheyyi|chey))*$";
    private static final Pattern OTHER_ONE = Pattern.compile("^" + TO + "(?:(" + NEXT + ")|" + PREVIOUS + ")\\s+" + THING + DO
            + "|^" + TO + "one\\s+(?:(after)|before)(?:\\s+(?:this|that|it))?" + DO
            + "|^(?:go|move|skip|jump|swipe)\\s+(?:to\\s+)?(?:the\\s+)?(?:(next|forward)|previous|prev)" + DO
            + "|^(?:(skip|change)|go back(?: to)?)\\s+(?:this|that|the)?\\s*(?:one|video|clip)" + DO
            + "|^(?:go\\s+)?(?:(?:one|1|a)\\s+(?:video\\s+|reel\\s+|short\\s+)?(?:(forward|ahead|aage)|back|before|peeche)|back\\s+(?:one|1)(?:\\s+(?:video|reel|short))?)" + DO
            + "|^(one more)" + DO);
    /** A place, an app or a video named only by where it is on screen: nothing to look for on a map or in YouTube. */
    /** "play it at double speed": how the video plays, not a video called "at double speed". */
    private static final Pattern SPEED = Pattern.compile("^(?:(?:it|this|(?:the|this) video|video)\\s+)?(?:(?:at|in|on|with)\\s+)?(?:double|half|normal|slow|slower|fast|faster|\\d(?:\\.\\d+)?\\s?x?)\\s+speed$");
    private static final Pattern POINTS = Pattern.compile("(?:(?:the|a|an|this|that|these|those|it|its|same|other|another|one|ones|before|after|next|previous|prev|last|first|second|third|earlier|above|below|here|there|back|to|of|me|again"
            + "|video|videos|reel|reels|short|shorts|clip|post|story|photo|picture|page|screen|chat|message|start|beginning|end|top|bottom|middle|please|now)\\s*)+");

    /**
     * "Show me the one before", "take me to the previous video", "pichla wala dikhao": read as an app, a place on the map or a
     * YouTube search before. c = how the rest of the rules read it; anything they understand better stays.
     */
    static VoiceCommand orOther(String text, VoiceCommand c) {
        switch (c.type) { case UNKNOWN: case OPEN_APP: case NAVIGATE: case SEARCH: case TAP: case CLOSE_APP: break; default: return c; }
        if (text == null || text.length() > 80) return c;
        String t = VoicePatterns.WAKE_START.matcher(HeardCleanup.tidy(text)).replaceFirst("");
        Matcher m = OTHER_ONE.matcher(t);
        if (m.matches()) {
            boolean next = false;
            for (int i = 1; i <= m.groupCount(); i++) next |= m.group(i) != null;
            return scroll(next, ONE);
        }
        boolean lost = c.type == VoiceCommand.Type.NAVIGATE && POINTS.matcher(c.target).matches() || c.type == VoiceCommand.Type.SEARCH && c.target.matches("|youtube|instagram") && (POINTS.matcher(c.message).matches() || SPEED.matcher(c.message).matches());
        return lost ? new VoiceCommand(VoiceCommand.Type.UNKNOWN, t) : c;
    }

    /** SCROLL down or up (message = the app that was named, or one of the words above), CANCEL for "stop scrolling", or null. */
    static VoiceCommand command(String t) {
        if (t == null) return null;
        t = t.replaceAll("\\b(scroll|swipe)(down|up|back)\\b", "$1 $2").replace("you tube", "youtube").replace("whats app", "whatsapp").replace("what's app", "whatsapp").replace("face book", "facebook");
        t = t.replaceFirst("^(?:slide|flick)\\b(?=.*\\b(?:up|down|back)\\b)", "swipe");
        if (STOP.matcher(t).matches()) return new VoiceCommand(VoiceCommand.Type.CANCEL, "");
        Matcher m = NEXT_REEL.matcher(t);
        if (m.matches()) return scroll(m.group(1) != null || m.group(3) != null, SHORTS);
        if (BACK.matcher(t).matches()) return scroll(false, SWIPE_BACK);
        if (FINGER_UP.matcher(t).matches()) return scroll(false, SWIPE_UP);
        String[] w = t.split(" ");
        if (w.length < 2 || w.length > 9) return null; // "scroll" alone has its rule
        int scrolls = 0, ups = 0, downs = 0;
        String app = "";
        for (String x : w) {
            if (SCROLL.contains(x)) scrolls++;
            else if (UP.contains(x)) ups++;
            else if (DOWN.contains(x)) downs++;
            else if (APPS.contains(x)) { if (!app.isEmpty()) return null; app = x.equals("insta") ? "instagram" : x.equals("fb") ? "facebook" : x; }
            else if (!FILLER.contains(x)) return null;
        }
        return scrolls != 1 || ups > 0 && downs > 0 ? null : scroll(ups == 0, app);
    }

    private static final Set<String> FINGER = set("swipe swiping swiped slide sliding flick"), LOOK = set("scroll scrolling scrolled move moving"),
            LEFT = set("left leftside baaye baayen baayein bayen edama"), RIGHT = set("right rightside daaye daayen daayein dayen kudi"),
            SIDE_FILLER = set("photo photos picture pictures pic image images story stories card cards direction towards hand finger with your tab tabs");

    /**
     * The way the finger goes, "left" or "right", for "swipe left", "slide the photo to the right", "left lo swipe chey". "Scroll
     * right" shows what is on the right, so there the finger goes left. Null for anything else.
     */
    static String sideways(String text) {
        if (text == null) return null;
        String[] w = text.trim().toLowerCase(java.util.Locale.ROOT).replace("right now", "now").split("[\\s,]+");
        if (w.length < 2 || w.length > 9) return null;
        int finger = 0, look = 0, left = 0, right = 0;
        for (String x : w) {
            if (FINGER.contains(x)) finger++;
            else if (LOOK.contains(x)) look++;
            else if (LEFT.contains(x)) left++;
            else if (RIGHT.contains(x)) right++;
            else if (!FILLER.contains(x) && !SIDE_FILLER.contains(x)) return null;
        }
        return finger + look != 1 || left + right != 1 ? null : (finger == 1) == (left == 1) ? "left" : "right";
    }

    private static VoiceCommand scroll(boolean down, String message) { return new VoiceCommand(VoiceCommand.Type.SCROLL, down ? "down" : "up", message); }

    private static final Pattern SAME = Pattern.compile("^(?:(?:do|scroll)\\s+(?:it\\s+)?)?(?:again|more|once more|one more|one more time|(?:a\\s+)?(?:little|bit|little bit) more|some more|further|keep going|go on|continue|aur|aur thoda|thoda aur|aur ek baar|ek baar aur|phir se|inka|inka konchem|konchem inka|malli|inkosari)$");
    private static final Pattern DOWN_NOW = Pattern.compile("^(?:(?:go|move|more|aur|thoda|inka|konchem)\\s+)*(?:down|below|neeche|niche|kindaki|kindiki)(?:\\s+(?:more|again|please|jao|vellu))?$");
    private static final Pattern UP_NOW = Pattern.compile("^(?:(?:go|move|more|aur|thoda|inka|konchem|back)\\s+)*(?:up|upar|uppar|paiki|pyki)(?:\\s+(?:more|again|please|jao|vellu))?$|^(?:the )?other way$|^(?:the )?previous one$|^(?:scroll|swipe) back$");

    /** Short words right after a scroll: "again", "more", "down", "aur neeche", "back up". Null when they mean something else. */
    static VoiceCommand after(String t, VoiceCommand last) {
        String how = ITEM.equals(last.message) ? ITEM : ""; // the next photo again, not down the page
        if (SAME.matcher(t).matches()) return scroll(!"up".equals(last.target), how);
        if (!how.isEmpty() && UP_NOW.matcher(t).matches()) return scroll(false, how);
        if (DOWN_NOW.matcher(t).matches()) return scroll(true, "");
        return UP_NOW.matcher(t).matches() ? scroll(false, "") : null;
    }
}
