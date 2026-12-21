package com.growthos.jarvis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * "Read the screen" / "what's on my screen": the order and grouping of what Jarvis says, kept free of Android so it
 * can be tested on plain int coordinates (ScreenReader walks the tree and fills the pieces). Reads top to bottom, left
 * to right by rows; a list row's texts become one sentence ("Rahul, Coming in 5 min, 10:42 AM"); bottom navigation
 * bars, icons and repeats are skipped; one-time codes are never said aloud.
 */
final class ScreenReading {
    static final int MAX_CHARS = 700, MAX_PIECE = 200;

    private ScreenReading() { }

    /** One bit of text on screen. Rects are {left, top, right, bottom}. */
    static final class Piece {
        final String text;
        final int[] r;
        final int group; // the list row or tappable row it sits in, or -1
        final boolean tap; // inside something tappable (a button, a tab, a row)
        final boolean inline; // a fragment of flowing web text, joined to its neighbours with a space

        Piece(String text, int[] r, int group, boolean tap, boolean inline) {
            this.text = text == null ? "" : text.replaceAll("\\s+", " ").trim();
            this.r = r;
            this.group = group;
            this.tap = tap;
            this.inline = inline;
        }

        int h() { return r[3] - r[1]; }
    }

    // ---------- reading order ----------

    /** True when a and b sit on one line: they overlap by half the smaller height and neither is over 3x as tall. */
    static boolean sameLine(int[] a, int[] b) {
        int ha = a[3] - a[1], hb = b[3] - b[1];
        if (ha <= 0 || hb <= 0) return a[1] == b[1];
        int overlap = Math.min(a[3], b[3]) - Math.max(a[1], b[1]);
        int small = Math.min(ha, hb), big = Math.max(ha, hb);
        return overlap * 2 >= small && big <= small * 3;
    }

    /** Indexes of rects in reading order: lines from the top, each line left to right. */
    static List<Integer> readingOrder(List<int[]> rects) {
        List<Integer> byTop = new ArrayList<>();
        for (int i = 0; i < rects.size(); i++) byTop.add(i);
        byTop.sort((x, y) -> {
            int[] a = rects.get(x), b = rects.get(y);
            return a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(a[0], b[0]);
        });
        List<List<Integer>> lines = new ArrayList<>();
        for (int i : byTop) {
            List<Integer> home = null;
            for (List<Integer> line : lines) if (sameLine(rects.get(line.get(0)), rects.get(i))) { home = line; break; }
            if (home == null) { home = new ArrayList<>(); lines.add(home); }
            home.add(i);
        }
        List<Integer> out = new ArrayList<>();
        for (List<Integer> line : lines) {
            line.sort((x, y) -> {
                int[] a = rects.get(x), b = rects.get(y);
                return a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]);
            });
            out.addAll(line);
        }
        return out;
    }

    // ---------- what is left out ----------

    /** A view that is navigation chrome by its class or developer name: a bottom bar, tab bar or navigation rail. */
    static boolean chrome(String cls, String viewId) {
        String c = cls == null ? "" : cls.toLowerCase(Locale.ROOT);
        if (c.contains("bottomnavigation") || c.contains("navigationbarview") || c.contains("navigationrail") || c.contains("tablayout")
                || c.contains("tabwidget") || c.contains("bottomappbar")) return true;
        String id = viewId == null ? "" : viewId.toLowerCase(Locale.ROOT);
        id = id.contains("/") ? id.substring(id.lastIndexOf('/') + 1) : id;
        return id.matches(".*(?:bottom_?nav|nav_?bar|navigation_?bar|bottom_?bar|tab_?bar|tab_?layout|bottom_?tabs).*");
    }

    /** Words that only an icon carries (its description), on something icon-sized: not worth saying aloud. */
    static boolean iconSized(int[] r, int screenWidth) {
        int w = r[2] - r[0], h = r[3] - r[1], limit = Math.max(screenWidth, 1) / 6;
        return w <= limit && h <= limit;
    }

    /**
     * Indexes of a bottom navigation bar drawn without telling class names (Compose, web): three or more short
     * tappable words on one line in the bottom eighth of the window.
     */
    static List<Integer> bottomBar(List<Piece> pieces, int[] window) {
        int wh = window[3] - window[1];
        List<Integer> low = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            if (p.tap && p.text.length() <= 14 && wh > 0 && p.r[1] >= window[3] - wh / 8) low.add(i);
        }
        List<Integer> out = new ArrayList<>();
        for (int i : low) {
            // Tabs are separate items; one list row's own words (a name, a label, a time) are not a bar.
            int mates = 0, g = pieces.get(i).group;
            for (int j : low) if ((j == i || g < 0 || pieces.get(j).group != g) && sameLine(pieces.get(i).r, pieces.get(j).r)) mates++;
            if (mates >= 3) out.add(i);
        }
        return out;
    }

    /** True when b sits inside a. */
    static boolean inside(int[] a, int[] b) { return b[0] >= a[0] && b[1] >= a[1] && b[2] <= a[2] && b[3] <= a[3]; }

    static String norm(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim(); }

    private static final Pattern CODE_WORDS = Pattern.compile("(?i).*\\b(?:otp|one[- ]time|verification|code|pin|passcode|password|cvv)\\b.*");
    private static final Pattern CODE = Pattern.compile("(?<![\\d])\\d(?:[\\s-]?\\d){3,7}(?![\\d])");

    /** "Your OTP is 482913" becomes "Your OTP is [code]": one-time codes and PINs are never read out. */
    static String maskCodes(String text) {
        if (text == null) return "";
        return CODE_WORDS.matcher(text).matches() ? CODE.matcher(text).replaceAll("[code]") : text;
    }

    /** True when the text is only a code's digits ("482913", "4829 13"): a code split from its "OTP" words. */
    static boolean bareCode(String text) { return text != null && CODE.matcher(text.trim()).matches(); }

    /** A one- or two-character box (maxLength 1 or 2): one cell of a row of OTP or PIN boxes. Its contents are never read. */
    static boolean codeCell(String typed, int maxLength) { return maxLength > 0 && maxLength <= 2 && typed != null && !typed.trim().isEmpty(); }

    /** A text box whose contents are never read: an OTP, PIN, password, card or account box (by what it is for). */
    static boolean secretBox(String purpose) { return purpose != null && AgentClip.pasteRefusal(purpose, true) != null; }

    // ---------- labels for controls with no words ----------

    /**
     * The words that name a box or switch with none of its own: the nearest short text to its left on the same line,
     * or just above it and overlapping it sideways. "" when nothing is close enough.
     */
    static String nearestLabel(int[] box, List<int[]> rects, List<String> texts) {
        int h = Math.max(1, box[3] - box[1]);
        String best = "";
        long bestGap = Long.MAX_VALUE;
        for (int i = 0; i < rects.size() && i < texts.size(); i++) {
            int[] t = rects.get(i);
            String s = texts.get(i) == null ? "" : texts.get(i).replaceAll("\\s+", " ").trim();
            if (s.isEmpty() || s.length() > 40 || inside(t, box) || inside(box, t)) continue;
            long gap = -1;
            int overlapY = Math.min(t[3], box[3]) - Math.max(t[1], box[1]);
            if (t[2] <= box[0] + 4 && overlapY * 2 >= Math.min(h, t[3] - t[1])) {
                int g = box[0] - t[2];
                if (g <= h * 4) gap = Math.max(0, g);
            } else if (t[3] <= box[1] + 4 && t[0] < box[2] && t[2] > box[0]) {
                int g = box[1] - t[3];
                if (g <= h * 3 / 2) gap = Math.max(0, g);
            }
            if (gap >= 0 && gap < bestGap) { bestGap = gap; best = s; }
        }
        return best;
    }

    // ---------- sentences ----------

    /** What to say, sentence by sentence, from the pieces on screen in the window. */
    static List<String> sentences(List<Piece> all, int[] window) {
        List<Piece> pieces = new ArrayList<>();
        for (Piece p : all) if (p != null && p.r != null && !p.text.isEmpty()) pieces.add(p);
        List<Integer> bar = bottomBar(pieces, window);
        boolean[] drop = new boolean[pieces.size()];
        for (int i : bar) drop[i] = true;
        // A wrapper that already says its children's words (web and Compose rows): keep the wrapper, drop the parts.
        String[] words = new String[pieces.size()];
        for (int i = 0; i < pieces.size(); i++) words[i] = " " + norm(pieces.get(i).text) + " ";
        for (int i = 0; i < pieces.size(); i++) {
            if (drop[i]) continue;
            String small = words[i];
            for (int j = 0; j < pieces.size() && !small.trim().isEmpty(); j++) {
                if (i == j || drop[j]) continue;
                Piece big = pieces.get(j);
                String b = words[j];
                boolean wider = big.text.length() > pieces.get(i).text.length() || (big.text.length() == pieces.get(i).text.length() && j < i);
                if (wider && inside(big.r, pieces.get(i).r) && b.contains(small)) { drop[i] = true; break; }
            }
        }
        // Units: each row group is one unit; every other piece is its own.
        Map<Integer, List<Piece>> groups = new LinkedHashMap<>();
        List<List<Piece>> units = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            if (drop[i]) continue;
            Piece p = pieces.get(i);
            if (p.group < 0) { units.add(Collections.singletonList(p)); continue; }
            List<Piece> g = groups.get(p.group);
            if (g == null) { g = new ArrayList<>(); groups.put(p.group, g); units.add(g); }
            g.add(p);
        }
        List<int[]> boxes = new ArrayList<>();
        for (List<Piece> u : units) boxes.add(union(u));
        List<String> out = new ArrayList<>();
        Map<String, Boolean> said = new HashMap<>();
        Piece prev = null;
        for (int k : readingOrder(boxes)) {
            List<Piece> u = units.get(k);
            String s = u.size() == 1 ? u.get(0).text : row(u, boxes.get(k));
            s = ScreenLine.clip(maskCodes(s), MAX_PIECE);
            Piece one = u.size() == 1 ? u.get(0) : null;
            boolean join = one != null && prev != null && one.inline && prev.inline && one.group < 0 && prev.group < 0 && flows(prev.r, one.r) && !out.isEmpty();
            if (join) {
                out.set(out.size() - 1, maskCodes(out.get(out.size() - 1) + " " + s)); // "Your OTP is" + a bold "482913"
            } else {
                String key = norm(s);
                if (key.isEmpty() || said.containsKey(key)) { prev = null; continue; }
                said.put(key, true);
                String before = out.isEmpty() ? "" : out.get(out.size() - 1);
                // A code on its own beside its "OTP" words, before or after them: never said.
                if (bareCode(s) && CODE_WORDS.matcher(before).matches()) s = "[code]";
                else if (bareCode(before) && CODE_WORDS.matcher(s).matches()) out.set(out.size() - 1, "[code]");
                out.add(s);
            }
            prev = one;
        }
        return out;
    }

    /** True when b follows a in the same run of text: on its line, starting just after it. */
    static boolean flows(int[] a, int[] b) {
        int h = Math.max(a[3] - a[1], b[3] - b[1]);
        return sameLine(a, b) && b[0] >= a[2] - 4 && b[0] - a[2] <= Math.max(8, h * 3 / 5);
    }

    /**
     * One list row as a sentence: its texts in reading order, short ones at its right (a time, an unread count, a
     * switch's state) last, repeats dropped. "Rahul, Coming in 5 min, 10:42 AM".
     */
    static String row(List<Piece> parts, int[] box) {
        List<int[]> rects = new ArrayList<>();
        for (Piece p : parts) rects.add(p.r);
        List<Integer> order = readingOrder(rects);
        int mid = (box[0] + box[2]) / 2;
        List<String> main = new ArrayList<>(), tail = new ArrayList<>(), seen = new ArrayList<>();
        Piece last = null;
        for (int n = 0; n < order.size(); n++) {
            Piece p = parts.get(order.get(n));
            String key = norm(p.text);
            if (key.isEmpty() || seen.contains(key)) continue;
            seen.add(key);
            if (last != null && p.inline && last.inline && flows(last.r, p.r) && !main.isEmpty()) { // a web sentence split by a link
                main.set(main.size() - 1, main.get(main.size() - 1) + " " + p.text);
                last = p;
                continue;
            }
            boolean trailing = n > 0 && p.text.length() <= 12 && p.r[0] >= mid;
            (trailing ? tail : main).add(p.text);
            last = trailing ? null : p;
        }
        main.addAll(tail);
        return String.join(", ", main);
    }

    private static int[] union(List<Piece> u) {
        int[] r = u.get(0).r.clone();
        for (Piece p : u) { r[0] = Math.min(r[0], p.r[0]); r[1] = Math.min(r[1], p.r[1]); r[2] = Math.max(r[2], p.r[2]); r[3] = Math.max(r[3], p.r[3]); }
        return r;
    }

    /** The sentences as one thing to say, at most max characters: "Chats. Rahul, Coming in 5 min, 10:42 AM." */
    static String speak(List<String> sentences, int max) {
        StringBuilder b = new StringBuilder();
        for (String s : sentences) {
            String t = s.replaceAll("[.\\s]+$", "");
            if (t.isEmpty()) continue;
            if (b.length() > 0 && b.length() + t.length() + 2 > max) break;
            if (b.length() > 0) b.append(' ');
            b.append(t);
            if (!t.matches(".*[?!…]$")) b.append('.');
        }
        return b.length() > max ? ScreenLine.clip(b.toString(), max) : b.toString();
    }
}
