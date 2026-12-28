package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** What Jarvis knows by itself (assets/facts.txt): right answers to questions as people say them, none to trick questions. */
public class FactsTest {
    private static final List<String> FILE = KnowledgeLists.lines("src/main/assets/facts.txt");
    static final Facts FACTS = read(FILE); // also for SpokenHelpTest
    private static final Calendar NOW = day(2026, 12, 28);

    private static Facts read(List<String> lines) {
        try { return new Facts().read(new ByteArrayInputStream(String.join("\n", lines).getBytes(StandardCharsets.UTF_8))); }
        catch (IOException e) { throw new AssertionError(e); }
    }

    private static Calendar day(int y, int m, int d) { return new GregorianCalendar(y, m - 1, d, 12, 0); }

    private static String said(String question, Calendar now) {
        Facts.Fact f = FACTS.find(question, now);
        return f == null ? null : f.words;
    }

    /** "Virat" and "Mumbai" said to a phone come in many ways; each line of the list is one, with the words that must be in the answer. */
    @Test public void answersQuestionsAsPeopleSayThem() {
        StringBuilder wrong = new StringBuilder();
        for (String l : KnowledgeLists.read("facts-asked.txt")) {
            boolean changes = l.startsWith("~");
            int eq = l.lastIndexOf(" = ");
            String q = l.substring(changes ? 1 : 0, eq), want = l.substring(eq + 3);
            Facts.Fact f = FACTS.find(q, NOW);
            if (f == null || !f.words.contains(want) || f.stable == changes) wrong.append("\n  ").append(q).append(" -> ").append(f == null ? "nothing" : (f.stable ? "sure: " : "may change: ") + f.words);
        }
        assertEquals("wrong answers:" + wrong, 0, wrong.length());
    }

    @Test public void aQuestionForSomethingElseGetsNoFact() {
        StringBuilder wrong = new StringBuilder();
        for (String q : KnowledgeLists.read("facts-not-asked.txt")) {
            String f = said(q, NOW);
            if (f != null) wrong.append("\n  ").append(q).append(" -> ").append(f);
        }
        assertEquals("answered with the wrong fact:" + wrong, 0, wrong.length());
    }

    @Test public void agesFollowTheDate() {
        assertTrue(said("how old is virat kohli", day(2026, 11, 4)).startsWith("Virat Kohli is 37 years old"));
        assertTrue(said("how old is virat kohli", day(2026, 11, 5)).startsWith("Virat Kohli is 38 years old"));
        assertTrue(said("how old is virat kohli", day(2027, 12, 1)).startsWith("Virat Kohli is 39 years old"));
    }

    @Test public void theWinnerOfAYearIsSaidAndAnUnknownOneIsNot() {
        assertTrue(said("who won ipl last year", day(2027, 6, 30)).contains("won the 2026 IPL"));
        assertNull("2027 isn't in the list", said("who won the ipl this year", day(2027, 6, 30)));
        assertNull(said("who won the ipl in 2027", day(2027, 6, 30)));
        assertNull("before it began", said("who won the ipl in 2005", NOW));
    }

    @Test public void whatEndsIsNotSaidAfterwards() {
        assertNotNull(said("next cricket world cup", NOW));
        assertNull(said("next cricket world cup", day(2028, 3, 1)));
        assertNotNull(said("when is the next solar eclipse", NOW));
        assertNull(said("when is the next solar eclipse", day(2027, 9, 1)));
    }

    @Test public void moreThanFiveThousandFacts() { assertTrue("" + FACTS.size(), FACTS.size() > 5000); }

    // ---------- the file ----------

    private interface Line { void read(String part, String question, String words, String line); }

    /** Every question of the parts written as "question;question=answer". */
    private static void each(Line to) {
        String part = "";
        for (String l : FILE) {
            if (l.startsWith("[")) { part = l.substring(1, l.indexOf(']')); continue; }
            if (!part.equals("fact") && !part.equals("now") && !part.equals("is")) continue;
            int eq = l.indexOf('=');
            assertTrue(l, eq > 0);
            for (String q : l.substring(0, eq).split(";")) to.read(part, q, l.substring(eq + 1), l);
        }
    }

    /** A question whose words change on the way in would never be found. */
    @Test public void everyQuestionInTheFileIsFoundWhenItIsAsked() {
        StringBuilder wrong = new StringBuilder();
        each((part, q, words, l) -> { if (q.isEmpty() || !Facts.key(q).equals(Facts.plainKey(q))) wrong.append("\n  ").append(q).append(" is heard as ").append(Facts.key(q)); });
        assertEquals("never found:" + wrong, 0, wrong.length());
    }

    @Test public void noQuestionHasTwoAnswers() {
        Map<String, String> seen = new HashMap<>();
        StringBuilder wrong = new StringBuilder();
        each((part, q, words, l) -> {
            String was = seen.put(Facts.plainKey(q), words);
            if (was != null && !was.equals(words)) wrong.append("\n  ").append(q).append(": ").append(was).append(" / ").append(words);
        });
        assertEquals("two answers:" + wrong, 0, wrong.length());
    }

    /** A line may replace what the tables of countries, states and elements say only where that is meant. */
    @Test public void noLineHidesATable() {
        StringBuilder tables = new StringBuilder(), wrong = new StringBuilder();
        String part = "";
        for (String l : FILE) {
            if (l.startsWith("[")) part = l.substring(1, l.indexOf(']'));
            if (!part.equals("fact") && !part.equals("now") && !part.equals("is")) tables.append(l).append('\n');
        }
        Facts only = read(java.util.Collections.singletonList(tables.toString()));
        each((p, q, words, l) -> {
            Facts.Fact f = p.equals("fact") ? only.find(q, NOW) : null;
            if (f != null && f.stable && !q.contains("chandigarh") && !q.equals("formula oxygen")) wrong.append("\n  ").append(q).append(": ").append(f.words).append(" / ").append(words);
        });
        assertEquals("hidden:" + wrong, 0, wrong.length());
    }

    /** The answers are spoken: whole sentences, no signs a voice would stumble over, and not too long. */
    @Test public void everyAnswerCanBeSpoken() {
        StringBuilder wrong = new StringBuilder();
        each((part, q, words, l) -> {
            String w = words.replaceFirst(" \\{\\d{4}-\\d{2}\\}$", "");
            boolean ended = part.equals("now") || w.matches(".*[.!?]");
            if (!ended || w.length() > 420 || w.contains("  ") || w.matches(".*[*_<>|\\[\\]{}#].*") || w.contains("http")) wrong.append("\n  ").append(l);
        });
        assertEquals("can't be spoken:" + wrong, 0, wrong.length());
        assertFalse(FILE.isEmpty());
    }
}
