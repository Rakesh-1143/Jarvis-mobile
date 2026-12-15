package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.Test;

/**
 * Round 12 fourth review: the first-letter rule index never skips a rule that would have matched (brute force over
 * every rule list, with sentences made from the rules themselves), "1.5 hours" is 90 minutes again, and the Extra12
 * answers stay apart from directions and "what day is it".
 */
public class RoundTwelveReview4Test {

    // ---------- RuleFirstChars: filtered lookup == trying every rule ----------

    private static String[] regexes(Class<?> c) throws Exception {
        Field f = c.getDeclaredField("RULES");
        f.setAccessible(true);
        Object[] rules = (Object[]) f.get(null);
        String[] out = new String[rules.length];
        for (int i = 0; i < rules.length; i++) out[i] = (String) ((Object[]) rules[i])[0];
        return out;
    }

    /** Index of the first rule that matches, trying all of them or only the ones the index lists. */
    private static int first(Pattern[] ps, int[] order, String s) {
        for (int i : order) if (ps[i].matcher(s).matches()) return i;
        return -1;
    }

    private static int[] all(int n) {
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = i;
        return a;
    }

    private static void checkSameAsFullScan(String name, String[] res, Set<String> sentences) {
        Pattern[] ps = new Pattern[res.length];
        String[] firsts = new String[res.length];
        for (int i = 0; i < res.length; i++) { ps[i] = Pattern.compile(res[i]); firsts[i] = RuleFirstChars.of(res[i]); }
        int[][] by = RuleFirstChars.index(firsts);
        int[] every = all(res.length);
        for (String s : sentences) {
            assertEquals(name + ": '" + s + "'", first(ps, every, s), first(ps, RuleFirstChars.rulesFor(by, s), s));
        }
        // Each rule's own first letters really cover every sentence that rule matches.
        for (String s : sentences) {
            for (int i = 0; i < ps.length; i++) {
                if (firsts[i] == null || !ps[i].matcher(s).matches()) continue;
                assertTrue(name + " rule " + i + " (" + res[i] + ") matched '" + s + "' but starts are only '" + firsts[i] + "'",
                        !s.isEmpty() && firsts[i].indexOf(s.charAt(0)) >= 0);
            }
        }
    }

    /** Sentences made from the regexes (random choices, kept only when the regex really matches) plus fixed ones. */
    private static Set<String> sentences(String[] res) {
        Set<String> out = new LinkedHashSet<>();
        Random r = new Random(12);
        for (String re : res) {
            Pattern p = Pattern.compile(re);
            for (int k = 0; k < 60; k++) {
                StringBuilder b = new StringBuilder();
                try { Sample.alt(re, 0, re.length(), b, r); } catch (RuntimeException e) { out.add("generator could not read: " + e.getMessage()); continue; }
                String s = b.toString();
                if (p.matcher(s).matches()) out.add(s);
            }
        }
        String[] fixed = {"", " ", "turn on the torch", "call amma", "amma ki call karo", "amma ku phone cheyyi", "5 minutes ka timer",
                "10 baje alarm lagao", "टॉर्च चालू करो", "अम्मा को फ़ोन करो", "అమ్మకి ఫోన్ చెయ్యి", "లైట్ ఆన్ చెయ్యి", "'hi'", "-", "?", "1",
                "hey jarvis call amma", "jarvis torch on", "send message to ravi", "message ravi hi", "what time is it"};
        for (String s : fixed) out.add(s);
        List<String> base = new ArrayList<>(out);
        for (String s : base) {
            if (s.isEmpty()) continue;
            out.add(" " + s);
            out.add(Character.toUpperCase(s.charAt(0)) + s.substring(1));
            out.add("हाँ " + s);
            out.add("1 " + s);
            out.add(", " + s);
        }
        return out;
    }

    @Test public void phrasingsIndexNeverSkipsAMatchingRule() throws Exception {
        String[] res = regexes(Phrasings.class);
        checkSameAsFullScan("Phrasings", res, sentences(res));
    }

    @Test public void spokenEverydayIndexNeverSkipsAMatchingRule() throws Exception {
        String[] res = regexes(SpokenEveryday.class);
        checkSameAsFullScan("SpokenEveryday", res, sentences(res));
    }

    @Test public void teluguIndexNeverSkipsAMatchingRule() throws Exception {
        String[] res = regexes(Spoken.class);
        checkSameAsFullScan("Spoken", res, sentences(res));
    }

    /** Tricky starts, checked against every short string over a small alphabet (true brute force). */
    @Test public void trickyStartsAgainstEveryShortString() {
        String[] tricky = {"^(?:hey )?jy", "^(?i)ab", "^(?i:a)b", "^\\s*ab", "^[a-c]x", "^अब", "^(?:अ|b)y", "^\\d+a", "^a|b", "^(?:a|)b",
                "^(a?b|c)d", "^(?=a)ab", "^(?!a)[ab]b", "^a{0,2}b", "^(?:a\\s+)*b", "^(?:a)??b", "^(?:(?:a )?b)?y", "^ab|^(?:j|y)?a",
                "^\\.a", "^(?:a|b)+y", "^(?<n>a)b", "^(?:a b|y)"};
        char[] alpha = {'a', 'b', 'y', 'j', ' ', '1', '.', 'A', 'अ', 'ब', 'x', 'c', 'd'};
        List<String> all = new ArrayList<>();
        all.add("");
        List<String> layer = new ArrayList<>(all);
        for (int len = 1; len <= 4; len++) {
            List<String> next = new ArrayList<>();
            for (String s : layer) for (char c : alpha) next.add(s + c);
            all.addAll(next);
            layer = next;
        }
        for (String re : tricky) {
            String f = RuleFirstChars.of(re);
            if (f == null) continue;
            Pattern p = Pattern.compile(re);
            for (String s : all) {
                if (p.matcher(s).matches()) assertTrue(re + " matched '" + s + "' but starts are '" + f + "'", !s.isEmpty() && f.indexOf(s.charAt(0)) >= 0);
            }
        }
        assertNull(RuleFirstChars.of("^(?i)ab"));
        assertNull(RuleFirstChars.of("^\\s*ab"));
        assertEquals("hj", RuleFirstChars.of("^(?:hey )?jy"));
        assertEquals("अ", RuleFirstChars.of("^अब"));
    }

    /** A tiny random sentence maker for the regex subset the rule lists use. */
    private static final class Sample {
        private Sample() { }

        static void alt(String re, int from, int to, StringBuilder b, Random r) {
            List<int[]> parts = new ArrayList<>();
            int depth = 0, start = from;
            boolean inClass = false;
            for (int i = from; i < to; i++) {
                char c = re.charAt(i);
                if (c == '\\') { i++; continue; }
                if (inClass) { if (c == ']') inClass = false; continue; }
                if (c == '[') inClass = true;
                else if (c == '(') depth++;
                else if (c == ')') depth--;
                else if (c == '|' && depth == 0) { parts.add(new int[]{start, i}); start = i + 1; }
            }
            parts.add(new int[]{start, to});
            int[] pick = parts.get(r.nextInt(parts.size()));
            seq(re, pick[0], pick[1], b, r);
        }

        static void seq(String re, int i, int to, StringBuilder b, Random r) {
            while (i < to) {
                int end = itemEnd(re, i);
                int qEnd = end, min = 1, max = 1;
                if (qEnd < to) {
                    char q = re.charAt(qEnd);
                    if (q == '?') { min = 0; max = 1; qEnd++; }
                    else if (q == '*') { min = 0; max = 2; qEnd++; }
                    else if (q == '+') { min = 1; max = 2; qEnd++; }
                    else if (q == '{') {
                        int close = re.indexOf('}', qEnd);
                        String[] nm = re.substring(qEnd + 1, close).split(",", -1);
                        min = Integer.parseInt(nm[0]);
                        max = nm.length == 1 ? min : nm[1].isEmpty() ? min + 2 : Math.min(Integer.parseInt(nm[1]), min + 2);
                        qEnd = close + 1;
                    }
                    if (qEnd > end && qEnd < to && (re.charAt(qEnd) == '?' || re.charAt(qEnd) == '+')) qEnd++;
                }
                int n = min + (max > min ? r.nextInt(max - min + 1) : 0);
                for (int k = 0; k < n; k++) item(re, i, end, b, r);
                i = qEnd;
            }
        }

        static int itemEnd(String re, int i) {
            char c = re.charAt(i);
            if (c == '\\') return re.charAt(i + 1) == 'p' || re.charAt(i + 1) == 'P' ? re.indexOf('}', i) + 1 : i + 2;
            if (c == '[') {
                int j = i + 1;
                if (j < re.length() && re.charAt(j) == '^') j++;
                if (j < re.length() && re.charAt(j) == ']') j++;
                for (; j < re.length(); j++) { if (re.charAt(j) == '\\') { j++; continue; } if (re.charAt(j) == ']') return j + 1; }
                throw new IllegalStateException("class");
            }
            if (c == '(') {
                int depth = 0;
                boolean inClass = false;
                for (int j = i; j < re.length(); j++) {
                    char d = re.charAt(j);
                    if (d == '\\') { j++; continue; }
                    if (inClass) { if (d == ']') inClass = false; continue; }
                    if (d == '[') inClass = true;
                    else if (d == '(') depth++;
                    else if (d == ')' && --depth == 0) return j + 1;
                }
                throw new IllegalStateException("group");
            }
            return i + 1;
        }

        static void item(String re, int i, int end, StringBuilder b, Random r) {
            char c = re.charAt(i);
            if (c == '^' || c == '$') return;
            if (c == '.') { b.append('a'); return; }
            if (c == '\\') {
                char e = re.charAt(i + 1);
                if (e == 'd') b.append((char) ('0' + r.nextInt(10)));
                else if (e == 's') b.append(' ');
                else if (e == 'w' || e == 'S' || e == 'p' || e == 'W' || e == 'D') b.append(e == 'D' || e == 'W' ? ' ' : 'a');
                else if (e == 'b' || e == 'B') return;
                else b.append(e);
                return;
            }
            if (c == '[') {
                String body = re.substring(i + 1, end - 1);
                if (body.startsWith("^")) { b.append(r.nextBoolean() ? 'a' : 'k'); return; }
                List<Character> chars = new ArrayList<>();
                for (int j = 0; j < body.length(); j++) {
                    char d = body.charAt(j);
                    if (d == '\\' && j + 1 < body.length()) { char e = body.charAt(++j); chars.add(e == 's' ? ' ' : e == 'd' ? '7' : e == 'p' ? 'a' : e); if (e == 'p') j = body.indexOf('}', j); continue; }
                    if (j + 2 < body.length() && body.charAt(j + 1) == '-') { chars.add((char) (d + r.nextInt(body.charAt(j + 2) - d + 1))); j += 2; continue; }
                    chars.add(d);
                }
                b.append(chars.get(r.nextInt(chars.size())));
                return;
            }
            if (c == '(') {
                int body = i + 1;
                if (re.startsWith("(?=", i) || re.startsWith("(?!", i) || re.startsWith("(?<=", i) || re.startsWith("(?<!", i)) return;
                if (re.startsWith("(?:", i)) body = i + 3;
                else if (re.startsWith("(?<", i)) body = re.indexOf('>', i) + 1;
                else if (re.startsWith("(?", i)) {
                    int colon = re.indexOf(':', i), close = re.indexOf(')', i);
                    if (close < colon || colon < 0) return; // "(?i)" alone
                    body = colon + 1;
                }
                alt(re, body, end - 1, b, r);
                return;
            }
            b.append(c);
        }
    }

    // ---------- Spoken.numbers: "1.5 hours" ----------

    @Test public void oneAndAHalfHoursAsDigitsIsNinetyMinutesAgain() {
        assertEquals("set a timer for 90 minutes", Spoken.numbers("set a timer for 1.5 hours"));
        assertEquals("remind me in 90 minutes to call mom", Spoken.numbers("remind me in 1.5 hours to call mom"));
        assertEquals("set a timer for 90 minutes", Spoken.numbers("set a timer for one and a half hours"));
    }

    @Test public void numbersCacheGivesTheSameAnswerTwice() {
        String a = Spoken.numbers("timer for twenty five minutes"), b = Spoken.numbers("timer for twenty five minutes");
        assertEquals(a, b);
        assertEquals("timer for 25 minutes", b);
    }

    // ---------- Extra12 ----------

    @Test public void untilClockTimeAndDirectionsStayApart() {
        assertEquals("extra12:until", Extra12.parse("how long until 6 pm")[1]);
        assertEquals("6:00|p", Extra12.parse("how long until 6 pm")[2]);
        assertNull(Extra12.parse("how long to reach office"));
        assertNull(Extra12.parse("how long to hyderabad"));
        assertNull(Extra12.parse("how long to get to the airport"));
        assertNull(Extra12.parse("what day is it"));
        assertNull(Extra12.parse("what day is it today"));
    }

    @Test public void clockMinutesAfterTheDotWasTakenOut() {
        assertEquals("5:30|p", Extra12.parse("how much time is left until 5 30 pm")[2]);
        assertEquals("5:30|p", Extra12.parse("how long until 5.30 pm")[2]);
        assertEquals("10:30|", Extra12.parse("how long until 10 30")[2]);
        assertEquals("6:00|p", Extra12.parse("how long until 6 pm")[2]);
    }

    @Test public void yearsAlreadyTurnedIntoTwoNumbers() {
        assertEquals("1947-08-15", Extra12.parse("what day was 15 august 19 47")[2]);
        assertEquals("2028", Extra12.parse("is 20 28 a leap year")[2]);
        assertEquals("2028", Extra12.parse("kya 20 28 leap year hai")[2]);
        assertEquals("1947-08-15", Extra12.parse("what day was fifteenth august nineteen forty seven")[2]);
    }

    @Test public void leapYearsInThePastAndFuture() {
        assertEquals("0", Extra12.parse("is it a leap year")[2]);
        assertEquals("-1", Extra12.parse("was last year a leap year")[2]);
        assertEquals("+1", Extra12.parse("will next year be a leap year")[2]);
        assertTrue(Extra12.leap("2020", 2026).startsWith("Yes, 2020 was a leap year"));
        assertTrue(Extra12.leap("2028", 2026).startsWith("Yes, 2028 will be a leap year"));
        assertTrue(Extra12.leap("2100", 2026).startsWith("No, 2100 won't be a leap year"));
        assertTrue(Extra12.leap("-1", 2026).startsWith("No, 2025 wasn't"));
        assertTrue(Extra12.answer("extra12:leap", "0", LocalDateTime.of(2028, 3, 1, 9, 0)).startsWith("Yes, 2028 is a leap year"));
    }
}
