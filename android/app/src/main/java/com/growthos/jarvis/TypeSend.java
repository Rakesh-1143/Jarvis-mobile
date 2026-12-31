package com.growthos.jarvis;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Typing into the text box on the screen, and sending it when the owner's own words say send:
 * "click on the text box and send hi", "at the bottom there is a text area, click on it and send hi",
 * "type hi and send", "write hello in the message box and send it", "type hi in the chat box", "send hi here".
 * Works in Compose and WebView apps too: a box that ignores ACTION_SET_TEXT gets the words pasted instead.
 * Never a password box, a code/PIN/card box, or words that look like a code or card number.
 * Parsing and picking (box, send button) are plain Java (unit-tested).
 */
final class TypeSend {
    private TypeSend() { }

    /** Marks a TYPE_IN command as this one: target "~" (type), "~send", "~:bottom", "~send:bottom". */
    static final String MARK = "~";

    private static final String BOX = "(?:text\\s*(?:box|area|field|bar|input)|typing\\s+(?:box|area|bar|field)|type\\s+(?:box|area|bar)|message\\s+(?:box|field|bar|area|input)|chat\\s+(?:box|bar|input|field|area)"
            + "|input\\s+(?:box|field|area|bar)|reply\\s+(?:box|field|bar)|comment\\s+(?:box|field)|compose\\s+(?:box|field)|prompt\\s+(?:box|field|bar)|ask\\s+(?:box|bar)|writing\\s+(?:box|area)|box|field)";
    private static final String AT_BOTTOM = "(?:\\s+(?:at|on|in)\\s+the\\s+(?:bottom|end)(?:\\s+of\\s+the\\s+(?:screen|page|chat))?|\\s+below|\\s+down\\s+there|\\s+there)?";
    /** "at the bottom there is a text area", "there's a message box at the bottom", "you will see a text box": said before the ask. */
    private static final Pattern PREAMBLE = Pattern.compile("^(?:(?:at|on|in)\\s+the\\s+(?:bottom|end)(?:\\s+of\\s+the\\s+(?:screen|page|chat))?\\s+)?(?:there\\s+is|there's|theres|there\\s+will\\s+be"
            + "|you\\s+(?:will\\s+|can\\s+)?see|you'll\\s+see|i\\s+see|i\\s+have)\\s+(?:a|an|the|one)\\s+" + BOX + AT_BOTTOM + "\\s+(?:so\\s+|just\\s+|and\\s+)?(?:can\\s+you\\s+|could\\s+you\\s+|please\\s+)?");
    private static final String FOCUS = "(?:click|tap|press|touch|select|go\\s+to|open)(?:\\s+on|\\s+in|\\s+into)?\\s+(?:it|that|there|that\\s+box|(?:the\\s+|this\\s+|that\\s+)?" + BOX + ")" + AT_BOTTOM;
    private static final String THEN = "\\s+(?:and\\s+then|and|then|,)\\s+";
    private static final String SEND_TAIL = "(?:\\s+(?:and\\s+then|and|then)\\s+(?:send|send\\s+it|send\\s+the\\s+message|press\\s+send|hit\\s+send|tap\\s+send|click\\s+send))";
    /** "click on the text box and send hi" / "... and type hi (and send it)". */
    private static final Pattern FOCUS_THEN = Pattern.compile("^" + FOCUS + THEN + "(?:(?:type|write|enter|put)\\s+(.+?)" + SEND_TAIL + "?|send\\s+(.+?))$");
    /** "type hi and send", "write hello in the message box and send it", "type hi in the chat box". */
    private static final Pattern TYPE_THEN = Pattern.compile("^(?:type|write|enter|put)\\s+(.+?)(?:\\s+(?:in|into|on|inside|in\\s+to)\\s+(?:the\\s+|this\\s+|that\\s+)?(" + BOX + ")" + AT_BOTTOM + ")?(" + SEND_TAIL + ")?$");
    /** "send hi here", "send hello in this chat", "send hi in the text box". */
    private static final Pattern SEND_HERE = Pattern.compile("^send\\s+(.+?)\\s+(?:here|in\\s+here|over\\s+here|in\\s+this\\s+chat|in\\s+the\\s+chat|on\\s+this\\s+screen|(?:in|into|on)\\s+(?:the\\s+|this\\s+)?" + BOX + AT_BOTTOM + ")$");
    /** "send a message to ravi saying hi here" is a message to someone, not words for this box. */
    private static final Pattern MESSAGE_TO = Pattern.compile("(?:(?:a|an)\\s+)?(?:message|msg|text|sms|whatsapp|email|mail|money|payment|photo|picture|file|location)\\b.*|.*\\s+to\\s+\\S+(?:\\s+\\S+)?\\s+(?:saying|that)\\b.*");
    private static final Pattern NOT_TEXT = Pattern.compile("(?:it|this|that|them|the message|message|the text|text|something|anything)");

    /**
     * {words, bottom "1"/"0", send "1"/"0"} for a sentence that asks to type (and maybe send) into the box on screen,
     * else null. t: lower case, without punctuation. Plain Java (unit-tested).
     */
    static String[] parse(String t) {
        if (t == null) return null;
        String s = t.toLowerCase(Locale.ROOT).replace(",", " ").replaceAll("\\s+", " ").trim();
        boolean bottom = s.matches(".*\\b(?:bottom|below)\\b.*");
        String rest = PREAMBLE.matcher(s).replaceFirst("");
        boolean saidBox = !rest.equals(s);
        Matcher m;
        if ((m = FOCUS_THEN.matcher(rest)).matches()) {
            if (m.group(1) != null) return out(m.group(1), bottom, m.group(0).matches(".*" + SEND_TAIL + "$"));
            return MESSAGE_TO.matcher(m.group(2)).matches() ? null : out(m.group(2), bottom, true);
        }
        if ((m = SEND_HERE.matcher(rest)).matches()) return MESSAGE_TO.matcher(m.group(1)).matches() ? null : out(m.group(1), bottom, true);
        if ((m = TYPE_THEN.matcher(rest)).matches()) {
            boolean send = m.group(3) != null;
            String box = m.group(2);
            // Without send, "type hi" (TYPE) and "type hi in the message box" (TYPE_IN by name) keep their own jobs, unless
            // the box was described first ("there is a text box at the bottom, type hi"). The search bar is always the search job.
            if (!send && !saidBox) return null;
            if (box != null && box.matches("search.*")) return null;
            return out(m.group(1), bottom, send);
        }
        return null;
    }

    private static String[] out(String words, boolean bottom, boolean send) {
        String w = words == null ? "" : words.trim().replaceFirst("^(?:the\\s+(?:message|text|word)s?\\s+|(?:message|text|saying|that\\s+says|as)\\s+)", "")
                .replaceFirst("\\s+(?:please|for me|now|in it|into it|in there|in here)$", "").trim();
        if (w.isEmpty() || NOT_TEXT.matcher(w).matches()) return null; // "click on it and send it" is tapping send, not typing "it"
        return new String[]{w, bottom ? "1" : "0", send ? "1" : "0"};
    }

    /** The TYPE_IN target for a parse: "~send:bottom" and the like. */
    static String target(String[] p) { return MARK + ("1".equals(p[2]) ? "send" : "") + ("1".equals(p[1]) ? ":bottom" : ""); }

    private static final Pattern CODE_LIKE = Pattern.compile("[\\d\\s-]{4,}");

    /** Why these words are never typed (a code, PIN or card/account number), or null. */
    static String refusal(String words) {
        if (words == null || words.trim().isEmpty()) return "empty";
        if (CODE_LIKE.matcher(words.trim()).matches() || AgentRules.saysSecret(words)) return "secret";
        return null;
    }

    private static final Pattern INPUT_WORDS = Pattern.compile("(?i).*\\b(?:message|type|typing|reply|ask|write|chat|comment|compose|text|prompt|say something)\\b.*");

    /** A clickable thing whose label or hint says it is where you type ("Message", "Reply to Claude", "Type a message"). */
    static boolean inputLabel(String label) { return label != null && INPUT_WORDS.matcher(label).matches() && label.length() <= 60; }

    /**
     * Which of the boxes to use: tops/bottoms in pixels, focused flags. bottomSaid: the lowest one. Else the focused one,
     * else the lowest (a chat's box sits at the bottom). -1 when there are none.
     */
    static int pickBox(int[] tops, int[] bottoms, boolean[] focused, boolean bottomSaid) {
        int n = tops == null ? 0 : tops.length;
        if (n == 0) return -1;
        int lowest = 0;
        for (int i = 1; i < n; i++) if (bottoms[i] > bottoms[lowest]) lowest = i;
        if (bottomSaid) return lowest;
        for (int i = 0; i < n; i++) if (focused[i]) return i;
        return lowest;
    }

    private static final Pattern SEND_WORD = Pattern.compile("(?i).*\\bsend\\b.*");
    private static final Pattern NOT_SEND = Pattern.compile("(?i).*\\b(?:pay|buy|delete|remove|order|call|video|voice|record|mic|microphone|attach|camera|photo|gallery|emoji|sticker|gif|add|plus|menu|more|options|search|stop"
            + "|pay\\w*|money|cash|upi|rupees?|transfer|request|gift|invite|location|contact|document|file)\\b.*"); // "Send payment", "Send money": never the send button

    /**
     * The send button for a box: labels[i] = its words (text, description, id); boxes in pixels as {left, top, right, bottom}.
     * A button named "Send" anywhere near the box wins; else an icon with no name to the right of the box on its row (the
     * rightmost). Never a button named pay, delete, call, mic, attach... -1 when there is none.
     */
    static int pickSend(String[] labels, int[][] rects, int[] box) { return pickSend(labels, rects, box, false); }

    /** post: "Post" counts as send, and beside the box "Comment" and "Reply" too (every comment above has a Reply of its own). */
    static int pickSend(String[] labels, int[][] rects, int[] box, boolean post) {
        int named = -1, icon = -1;
        long namedDist = Long.MAX_VALUE;
        for (int i = 0; i < labels.length; i++) {
            String l = labels[i] == null ? "" : labels[i].trim();
            int[] r = rects[i];
            int cy = (r[1] + r[3]) / 2, boxH = Math.max(1, box[3] - box[1]);
            boolean sameRow = cy >= box[1] - boxH && cy <= box[3] + boxH;
            if (!l.isEmpty() && (SEND_WORD.matcher(l).matches() || post && l.matches(sameRow ? "(?i)(?:post|comment|reply|publish)\\b.{0,30}" : "(?i)post\\b.{0,30}")) && !NOT_SEND.matcher(l).matches()) {
                long d = Math.abs((long) cy - (box[1] + box[3]) / 2) + (sameRow ? 0 : 100000L);
                if (d < namedDist) { namedDist = d; named = i; }
                continue;
            }
            if (l.isEmpty() && sameRow && r[0] >= (box[0] + box[2]) / 2 && (icon < 0 || r[0] > rects[icon][0])) icon = i;
        }
        return named >= 0 ? named : icon;
    }

    // ---------- on the phone ----------

    /**
     * Types the words into the box on screen. done gets ready (typed, waiting for the owner's yes to send: see
     * {@link #sendTyped}) | typed | none | password | secret | notyped | blocked. stillMine: false once the owner moved on.
     */
    static void run(String words, boolean bottom, boolean send, BooleanSupplier stillMine, Consumer<String> done) {
        if (refusal(words) != null) { done.accept("secret"); return; }
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null) { done.accept("blocked"); return; }
        seek(root, bottom, stillMine, box -> { if (box == null) done.accept("none"); else typeInto(box, words, send, stillMine, done); });
    }

    /** The box to type into, or null when the screen has none. */
    static void seek(AccessibilityNodeInfo root, boolean bottom, BooleanSupplier stillMine, Consumer<AccessibilityNodeInfo> found) {
        AccessibilityNodeInfo box = findBox(root, bottom);
        if (box != null) { found.accept(box); return; }
        // No text box yet: Compose and web chat apps often show a "Message" placeholder that becomes one when tapped.
        AccessibilityNodeInfo place = findPlaceholder(root, bottom);
        if (place == null || !WhatsAppSender.clickNode(place)) { found.accept(null); return; }
        WhatsAppSender.main.postDelayed(() -> {
            if (!stillMine.getAsBoolean()) return;
            AccessibilityNodeInfo r = WhatsAppSender.controlRoot(), f = r == null ? null : focused(r);
            found.accept(f != null || r == null ? f : findBox(r, bottom));
        }, 700);
    }

    /** The box the cursor is in, or null. */
    static AccessibilityNodeInfo focused(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        return f != null && f.isEditable() ? f : null;
    }

    /** A box for a password, a code, a PIN or a card number: never typed into. */
    static boolean secret(AccessibilityNodeInfo box) { return box.isPassword() || AgentClip.pasteRefusal(boxLabel(box), true) != null; }

    /** What the box holds; "" when it is empty and shows a hint. */
    static String holds(AccessibilityNodeInfo box) {
        CharSequence t = box.getText();
        return emptyBox(t, box.getHintText(), box.isShowingHintText()) ? "" : t.toString();
    }

    /** Types into this box. done: as for {@link #run}. */
    static void typeInto(AccessibilityNodeInfo box, String words, boolean send, BooleanSupplier stillMine, Consumer<String> done) {
        if (secret(box)) { done.accept("password"); return; }
        String old = holds(box), now = old.isEmpty() ? words : old + " " + words;
        WhatsAppSender.setText(box, now); // click, focus, set the text
        WhatsAppSender.main.postDelayed(() -> {
            if (!stillMine.getAsBoolean()) return;
            if (!has(box, words)) paste(box, words); // Compose / WebView boxes that ignore ACTION_SET_TEXT
            WhatsAppSender.main.postDelayed(() -> {
                if (!stillMine.getAsBoolean()) return;
                if (!has(box, words)) { done.accept("notyped"); return; }
                if (!send) { done.accept("typed"); return; }
                box.refresh();
                ready(box, words, box.getText() == null ? words : box.getText().toString());
                done.accept("ready"); // sending waits for the owner's yes to "Send ..., Boss?" (as every other send)
            }, 450); // the send button often appears only once there is text
        }, 250);
    }

    /** The box that was typed into and waits for a yes to send, its words, and all the text it holds. */
    private static AccessibilityNodeInfo readyBox;
    private static String readyWords = "", readyText = "";

    /** This box waits for the owner's yes to {@link #question}. words = what was typed, text = all it holds. */
    static synchronized void ready(AccessibilityNodeInfo box, String words, String text) {
        readyBox = box;
        readyWords = words;
        readyText = text;
    }

    /** "Send \"hi\", Boss?": the whole text the box holds (a draft that was already there too), so the owner hears what goes. */
    static synchronized String question() { return question(readyText); }

    static String question(String text) {
        String t = text == null ? "" : text.trim();
        if (t.length() > 120) t = t.substring(0, 117) + "...";
        return "Send \"" + t + "\", Boss?";
    }

    /** All that the box waiting for a yes holds. */
    static synchronized String typed() { return readyText.trim(); }

    /** After the owner's yes: taps the send button of the box just typed into, once. sent | nosend | gone. */
    static String sendTyped() { return sendTyped(false); }

    /** post: a comment's box, whose button may be called Post, Comment or Reply. */
    static String sendTyped(boolean post) {
        AccessibilityNodeInfo box; String words;
        synchronized (TypeSend.class) { box = readyBox; words = readyWords; readyBox = null; }
        if (box == null || !has(box, words)) return "gone"; // already sent, or the owner changed the screen
        return tapSend(box, post) ? "sent" : "nosend";
    }

    /** Forgets the typed box (the owner said no): nothing is sent later by mistake. */
    static synchronized void dropTyped() { readyBox = null; }

    /** No text yet: nothing, the hint shown, or (older apps) the hint given back as the text ("Type a message"). */
    static boolean emptyBox(CharSequence text, CharSequence hint, boolean showingHint) {
        if (text == null || text.length() == 0 || showingHint) return true;
        return hint != null && hint.length() > 0 && text.toString().trim().equals(hint.toString().trim());
    }

    private static boolean has(AccessibilityNodeInfo box, String words) {
        box.refresh();
        CharSequence t = box.getText();
        return t != null && !box.isShowingHintText() && t.toString().contains(words);
    }

    /** For a box that ignores ACTION_SET_TEXT: the words go in where the cursor is. */
    static void paste(AccessibilityNodeInfo box, String words) {
        Context c = WhatsAppSender.service();
        ClipboardManager cb = c == null ? null : (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb == null) return;
        ClipData before = null;
        try { before = cb.getPrimaryClip(); } catch (RuntimeException e) { ErrorLog.ignored("TypeSend.paste", e); }
        cb.setPrimaryClip(ClipData.newPlainText("KALKI", words));
        box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        box.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        final ClipData keep = before; // the owner's own clipboard comes back a moment later
        if (keep != null) WhatsAppSender.main.postDelayed(() -> { try { cb.setPrimaryClip(keep); } catch (RuntimeException e) { ErrorLog.ignored("TypeSend.restoreClip", e); } }, 1500);
    }

    private static boolean tapSend(AccessibilityNodeInfo box, boolean post) {
        AccessibilityNodeInfo root = WhatsAppSender.controlRoot();
        if (root == null) return false;
        List<AccessibilityNodeInfo> buttons = new ArrayList<>();
        collectButtons(root, buttons, 0);
        String[] labels = new String[buttons.size()];
        int[][] rects = new int[buttons.size()][];
        for (int i = 0; i < labels.length; i++) {
            AccessibilityNodeInfo b = buttons.get(i);
            String id = b.getViewIdResourceName() == null ? "" : b.getViewIdResourceName().replaceAll(".*/", "").replace('_', ' ');
            labels[i] = (WhatsAppSender.label(b) + " " + id).trim();
            Rect r = new Rect(); b.getBoundsInScreen(r);
            rects[i] = new int[]{r.left, r.top, r.right, r.bottom};
        }
        Rect br = new Rect(); box.getBoundsInScreen(br);
        int pick = pickSend(labels, rects, new int[]{br.left, br.top, br.right, br.bottom}, post);
        if (pick >= 0) return WhatsAppSender.clickNode(buttons.get(pick));
        if (android.os.Build.VERSION.SDK_INT >= 30) { // no button: the keyboard's Send key
            try { return box.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()); }
            catch (RuntimeException e) { ErrorLog.ignored("TypeSend.imeEnter", e); }
        }
        return false;
    }

    private static void collectButtons(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40 || !n.isVisibleToUser()) return;
        if (n.isClickable() && n.isEnabled() && !n.isEditable()) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) collectButtons(n.getChild(i), out, depth + 1);
    }

    private static String boxLabel(AccessibilityNodeInfo b) {
        return WhatsAppSender.label(b) + " " + (b.getHintText() == null ? "" : b.getHintText()) + " "
                + (b.getViewIdResourceName() == null ? "" : b.getViewIdResourceName().replaceAll(".*/", "").replace('_', ' '));
    }

    /** The box to type in: editable (or takes ACTION_SET_TEXT), visible, not a password box. */
    static AccessibilityNodeInfo findBox(AccessibilityNodeInfo root, boolean bottom) {
        List<AccessibilityNodeInfo> boxes = new ArrayList<>();
        collectBoxes(root, boxes, 0);
        int[] tops = new int[boxes.size()], bottoms = new int[boxes.size()];
        boolean[] focused = new boolean[boxes.size()];
        for (int i = 0; i < boxes.size(); i++) {
            Rect r = new Rect(); boxes.get(i).getBoundsInScreen(r);
            tops[i] = r.top; bottoms[i] = r.bottom; focused[i] = boxes.get(i).isFocused();
        }
        int i = pickBox(tops, bottoms, focused, bottom);
        return i < 0 ? null : boxes.get(i);
    }

    private static void collectBoxes(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40) return;
        if (n.isVisibleToUser() && !n.isPassword() && (n.isEditable() || "android.widget.EditText".contentEquals(n.getClassName() == null ? "" : n.getClassName())
                || n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT))) { out.add(n); return; }
        for (int i = 0; i < n.getChildCount(); i++) collectBoxes(n.getChild(i), out, depth + 1);
    }

    /** A tappable "Message" / "Type a message" / "Reply" placeholder, the lowest one. */
    private static AccessibilityNodeInfo findPlaceholder(AccessibilityNodeInfo root, boolean bottom) {
        List<AccessibilityNodeInfo> all = new ArrayList<>();
        collectButtons(root, all, 0);
        AccessibilityNodeInfo best = null;
        int bestBottom = -1;
        for (AccessibilityNodeInfo b : all) {
            String l = boxLabel(b) + " " + (b.getText() == null ? "" : b.getText());
            if (!inputLabel(l.trim()) || ScreenSteps.risky(l) || AgentRules.sensitive(l)) continue;
            Rect r = new Rect(); b.getBoundsInScreen(r);
            if (r.bottom > bestBottom) { bestBottom = r.bottom; best = b; }
        }
        return best;
    }
}
