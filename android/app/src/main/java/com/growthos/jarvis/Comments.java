package com.growthos.jarvis;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Comment nice video", "write a comment super song on this reel", "nice video ani comment chey": opens the comments of what
 * is on the screen (YouTube, Instagram, Facebook...), types the words and posts them after a yes. "Read the comments" opens
 * them and reads the first few. Which words and which buttons is plain Java (CommentsTest).
 */
final class Comments {
    /** The {@link VoiceCommand.Type#SCREEN_CMD} jobs; the words to write are the message. */
    static final String POST = "comment", READ = "comments_read";

    private static final String THING = "(?:video|reel|short|post|photo|pic|picture|song|tweet|story|clip|channel)";
    private static final String HERE = "(?:on|under|below|in|for|to|at)\\s+(?:this|that|the|his|her|their|my)(?:\\s+(?:youtube|instagram|insta|facebook))?\\s+" + THING;
    private static final String WRITE = "(?:(?:write|post|add|leave|put|drop|make|type|give)\\s+(?:(?:a|the|one|my|this)\\s+)?comment|comment)", SAYING = "(?:\\s+(?:saying|that\\s+says|which\\s+says|like|as|with|that))?";
    private static final Pattern THEN_HERE = Pattern.compile("^" + WRITE + SAYING + "\\s+(.+?)\\s+" + HERE + "$"), PLAIN = Pattern.compile("^" + WRITE + "(?:\\s+" + HERE + ")?" + SAYING + "\\s+(.+)$");
    private static final Pattern NONE = Pattern.compile("^" + WRITE + "(?:\\s+" + HERE + ")?(?:\\s+(?:here|now|please|for\\s+me))?$");
    /** "Comment box", "comment section", "a comment to this code": something else. */
    private static final Pattern OTHER = Pattern.compile("(?:on|under|below|in|to|for|about|at|from|of|by|out|and|box|section|field|button|bar|icon|option|likho|likh)\\b.*");
    private static final String IT = "(?:(?:is|iss|ye|yeh|ee|yeah)\\s+" + THING + "\\s+(?:pe|par|ko|ke\\s+neeche|ki|lo|mein|me|meeda|kinda)\\s+)?";
    private static final String DO = "(?:karo|kar\\s*do|karna|likho|likh\\s*do|likhna|da+lo|da+l\\s*do|chey*+[iu]?|chesey|pet+u|ra+y[iu]|vey+i?|post\\s+(?:karo|chey+i?))", ONE = "(?:(?:ek|oka|okka|one)\\s+)?";
    private static final Pattern INDIAN = Pattern.compile("^" + IT + ONE + "comment\\s+" + DO + "(?:\\s+(?:ki|ani|saying))?(?:\\s+(.+))?$"), BEFORE = Pattern.compile("^" + IT + "(.+?)\\s+(?:(?:ani|ane|aisa|likh\\s*ke|likhkar|bol\\s*ke|bolkar)\\s+)?" + ONE + "comment\\s+" + DO + "$");
    private static final Pattern INSIDE = Pattern.compile("^" + IT + "comments?\\s+(?:lo|mein|me|mai)\\s+(.+?)\\s+(?:ani\\s+)?(?:" + DO + "|type\\s+(?:karo|chey+i?))$");
    /** "A good comment": which words is still open. */
    private static final Pattern ANY = Pattern.compile("(?:(?:ek|oka|koi)\\s+)?(?:ac+h+a|manchi|good|nice|mast|badhiya|best|funny)(?:\\s+(?:sa|wala|si))?|ek|oka");
    /** "Write a nice comment kar do": the AI finds the words. */
    private static final Pattern WRITE_A = Pattern.compile("(?:write|add|post|give|tap|click|open|press)\\b.*");
    private static final Pattern READ_THEM = Pattern.compile("^(?:read|tell\\s+me|what\\s+(?:are|do))\\s+(?:me\\s+)?(?:out\\s+)?(?:the\\s+|all\\s+the\\s+|some\\s+|top\\s+|these\\s+|people\\s+say(?:ing)?\\s+in\\s+the\\s+)*comments?(?:\\s+(?:say|saying))?(?:\\s+(?:to\\s+me|aloud|out\\s+loud|for\\s+me))?(?:\\s+(?:on|of|under)\\s+(?:this|the)\\s+" + THING + ")?$"
            + "|^what\\s+(?:are|do)\\s+people\\s+say(?:ing)?(?:\\s+(?:here|in\\s+the\\s+comments|about\\s+this\\s+" + THING + "))?$|^(?:is\\s+" + THING + "\\s+ke\\s+)?comments\\s+(?:padho|padh\\s*do|sunao|suna\\s*do|padhke\\s+sunao|cha[dt]h?uvu|cha[dt]h?ivi\\s+vinipinchu|vinipinchu|cheppu)$");

    private static final Pattern OPENS = Pattern.compile("(?:(?:view|see|show|open)\\s+(?:all\\s+)?(?:[\\d.,]+\\s*\\S*\\s+)?comments?.{0,20}|[\\d.,]+\\s*\\S*\\s+comments?.{0,20}|comments?+(?![a-z]|\\s+(?:are|is|turned|off|by|from|on)\\b).{0,45})"), START = Pattern.compile("(?:(?:add|write|leave|post)\\s+(?:a\\s+|your\\s+)?(?:public\\s+|first\\s+)?(?:comment|reply)|comment\\s*(?:…|\\.\\.\\.|as\\s)|join\\s+the\\s+conversation|what\\s+do\\s+you\\s+think|start\\s+the\\s+conversation).{0,40}");
    private static final Pattern OFF = Pattern.compile("comments\\s+(?:are\\s+)?(?:turned\\s+)?off.*|commenting\\s+(?:has\\s+been|is)\\s+(?:turned\\s+)?off.*"), BOX = Pattern.compile("(?i).*\\b(?:comment|repl|conversation|do you think|say something)\\w*\\b.*");
    /** Between the comments: names, times, counts and buttons. */
    private static final Pattern NOISE = Pattern.compile("(?i)@\\S+.*|(?:like|dislike|repl(?:y|ies)|share|close|top|newest|timed|sort|follow|translate|pinned|see|view|show|hide|more|read more|post|send|gif|emoji|comments?|add an?|write an?|you|edited|author|creator|avatar|profile|\\d)\\b.{0,60}|.{0,25}\\b(?:ago|likes?|repl(?:y|ies)|comments?)\\b.{0,12}|\\S+");
    private static final int STEPS = 3, READ_MAX = 5;
    private static final long OPEN_MS = 4000, LOAD_MS = 1500;

    private final WakeWordService s;
    private final String heard, words;
    private final int turn;

    private Comments(WakeWordService s, String heard, String words) { this.s = s; this.heard = heard; this.words = words; turn = s.turn; }

    /** {job, words} for a comment to write ("" when no words were said) or the comments to read; null for other sentences. t = plain small letters. Pure. */
    static String[] parse(String t) {
        if (t == null || !t.contains("comment") && !t.contains("people say")) return null;
        if (READ_THEM.matcher(t).matches()) return new String[]{READ, ""};
        if (NONE.matcher(t).matches()) return new String[]{POST, ""};
        for (Pattern p : new Pattern[]{INDIAN, INSIDE, BEFORE, THEN_HERE, PLAIN}) {
            Matcher m = p.matcher(t);
            if (!m.matches()) continue;
            String w = m.group(1) == null ? "" : m.group(1).trim();
            if (OTHER.matcher(w).matches() || p == BEFORE && WRITE_A.matcher(w).matches()) return null;
            return new String[]{POST, p == BEFORE && ANY.matcher(w).matches() && !t.contains(" ani ") ? "" : w};
        }
        return null;
    }

    static boolean opens(String label) { return label != null && OPENS.matcher(label.trim().toLowerCase(Locale.ROOT)).matches(); }

    static boolean starts(String label) { return label != null && START.matcher(label.trim().toLowerCase(Locale.ROOT)).matches(); }

    /** The comments among the words on the screen, the first ones. Pure. */
    static List<String> read(List<String> shown) {
        List<String> out = new ArrayList<>();
        for (String line : shown) {
            String l = line == null ? "" : line.trim().replaceFirst("^@\\S+\\s+(?:[·•|]\\s*)?(?:\\d+\\s*\\S+(?:\\s+ago)?\\s+)?(?=\\S+\\s+\\S)", "");
            if (l.isEmpty() || NOISE.matcher(l).matches() || out.contains(l)) continue;
            out.add(l.length() > 160 ? l.substring(0, 157) + "..." : l);
            if (out.size() == READ_MAX) break;
        }
        return out;
    }

    static void run(WakeWordService s, String heard, String job, String words) {
        if (job.equals(READ)) { new Comments(s, heard, null).open(0); return; }
        if (!words.isEmpty()) {
            if (TypeSend.refusal(words) != null) s.say("Boss, I don't type codes, PINs or card numbers.", s::endInteraction); else new Comments(s, heard, words).open(0);
            return;
        }
        s.say("What should I write, Boss?", () -> s.listen(r -> {
            String w = r.isEmpty() || r.get(0) == null ? "" : MessageTidy.clean(r.get(0).trim());
            if (w.isEmpty() || VoiceCommand.isNo(w) || VoiceCommand.parse(w).type == VoiceCommand.Type.CANCEL) { s.remember(heard, "no comment written"); s.say("Okay Boss.", s::endInteraction); } else run(s, heard, job, w);
        }));
    }

    /** One step nearer to the box: the comments, then "Add a comment", until there is one to type in. */
    private void open(int step) {
        if (gone()) return;
        if (words == null ? step > 0 && next() != null : box(step > 0) != null) { if (words == null) s.main.postDelayed(this::readOut, LOAD_MS); else type(box(step > 0)); return; }
        AccessibilityNodeInfo next = step >= STEPS ? null : words == null ? find(Comments::opens) : next();
        if (!WhatsAppSender.clickNode(next)) {
            boolean off = find(l -> OFF.matcher(l).matches()) != null;
            s.remember(heard, off ? "comments are off here" : "no comments found on the screen");
            s.say(off ? "Boss, comments are turned off here." : "Boss, I can't find the comments here.", s::endInteraction);
            return;
        }
        WaitUntil.then(s.main, OPEN_MS, () -> gone() || box(true) != null || find(Comments::starts) != null && find(Comments::starts) != next, () -> open(step + 1));
    }

    /** "Add a comment", else the button that opens the comments. */
    private static AccessibilityNodeInfo next() { AccessibilityNodeInfo n = find(Comments::starts); return n != null ? n : find(Comments::opens); }

    /** The box for a comment. sure: the comments are open, so a box low on the screen is the one, whatever its hint says. */
    private static AccessibilityNodeInfo box(boolean sure) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot(), b = root == null ? null : TypeSend.findBox(root, true);
        if (b == null || TypeSend.secret(b)) return null;
        String l = WhatsAppSender.label(b) + " " + (b.getHintText() == null ? "" : b.getHintText());
        Rect r = new Rect(); b.getBoundsInScreen(r);
        return BOX.matcher(l).matches() || sure && r.top > WhatsAppSender.service().getResources().getDisplayMetrics().heightPixels * 0.3f && !l.toLowerCase(Locale.ROOT).contains("search") ? b : null;
    }

    private void type(AccessibilityNodeInfo box) {
        TypeSend.typeInto(box, words, true, () -> !gone(), r -> {
            s.remember(heard, "comment: " + r);
            if (!r.equals("ready")) { s.say("Boss, the comment box didn't take my typing.", s::endInteraction); return; }
            s.say("Comment: " + TypeSend.typed() + ". Post it, Boss?", () -> s.listen(a -> {
                if (!InApp.anyYes(a)) { TypeSend.dropTyped(); s.remember(heard, "comment not posted (no yes)"); s.say("Okay Boss, not posted. It's typed if you want to change it.", s::endInteraction); return; }
                String done = TypeSend.sendTyped(true);
                s.remember(heard, "comment after yes: " + done);
                s.say(done.equals("sent") ? "Posted, Boss." : done.equals("nosend") ? "I typed it, Boss, but I can't find the post button." : "Boss, the comment isn't there any more, so I didn't post it.", s::endInteraction);
            }));
        });
    }

    private void readOut() {
        if (gone()) return;
        List<String> c = read(ScreenGestures.shownText());
        s.remember(heard, "read " + c.size() + " comments");
        s.say(c.isEmpty() ? "Boss, I see no comments yet." : String.join(". ", c).replaceAll("([.!?])\\.", "$1"), s::endInteraction);
    }

    private boolean gone() { return s.mode != WakeWordService.Mode.RESPONDING || turn != s.turn; }

    /** The lowest part of the screen with such a name. */
    private static AccessibilityNodeInfo find(Predicate<String> name) {
        AccessibilityNodeInfo[] best = {null};
        look(WhatsAppSender.controlRoot(), name, best, new int[]{-1}, 0);
        return best[0];
    }

    private static void look(AccessibilityNodeInfo n, Predicate<String> name, AccessibilityNodeInfo[] best, int[] low, int depth) {
        if (n == null || depth > 40 || !n.isVisibleToUser()) return;
        for (CharSequence l : new CharSequence[]{n.getText(), n.getContentDescription()}) {
            if (l == null || n.isEditable() || l.length() > 90 || !name.test(l.toString().trim().toLowerCase(Locale.ROOT))) continue;
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.top > low[0]) { low[0] = r.top; best[0] = n; }
        }
        for (int i = 0; i < n.getChildCount(); i++) look(n.getChild(i), name, best, low, depth + 1);
    }
}
