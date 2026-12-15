package com.growthos.jarvis;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

/** The computer's free tools on the phone: meaning, money, Bitcoin, a password, a motivational line. */
public class FreeAnswersTest {
    private static String[] f(String w) { return new String[]{"INFO", "moto14:free", w}; }

    @Test public void understandsTheAsks() {
        assertArrayEquals(f("meaning|serendipity"), FreeAnswers.parse("what does serendipity mean"));
        assertArrayEquals(f("meaning|ephemeral"), FreeAnswers.parse("define ephemeral"));
        assertArrayEquals(f("meaning|serendipity"), FreeAnswers.parse("serendipity ka matlab kya hai"));
        assertArrayEquals(f("money|100|USD|INR"), FreeAnswers.parse("convert 100 dollars to rupees"));
        assertArrayEquals(f("money|50|EUR|INR"), FreeAnswers.parse("how much is 50 euros in rupees"));
        assertArrayEquals(f("money|1|USD|INR"), FreeAnswers.parse("dollar rate"));
        assertArrayEquals(f("money|5000|INR|AED"), FreeAnswers.parse("5000 rupees in dirhams"));
        assertArrayEquals(f("coin|bitcoin"), FreeAnswers.parse("bitcoin price"));
        assertArrayEquals(f("coin|ethereum"), FreeAnswers.parse("ethereum price today"));
        assertArrayEquals(f("password|16"), FreeAnswers.parse("generate a strong password"));
        assertArrayEquals(f("password|20"), FreeAnswers.parse("give me a password of 20 characters"));
        assertArrayEquals(f("motivate|"), FreeAnswers.parse("motivate me"));
        for (String x : new String[]{"what does this mean", "what is the meaning of life", "convert 10 km to miles", "what's my password", "100 rupees in rupees", "what time is it"})
            assertNull(x, FreeAnswers.parse(x));
        assertEquals(VoiceCommand.Type.SCREEN_LOOK, VoiceCommand.parse("what does this mean").type);
        assertEquals(VoiceCommand.Type.CONVERT, VoiceCommand.parse("convert 10 km to miles").type);
    }

    @Test public void readsTheSitesAnswers() {
        assertEquals("Boss, serendipity, noun, means: The faculty of making fortunate discoveries by accident.",
                FreeAnswers.meaningWords("serendipity", "[{\"word\":\"serendipity\",\"meanings\":[{\"partOfSpeech\":\"noun\",\"definitions\":[{\"definition\":\"The faculty of making fortunate discoveries by accident.\"}]}]}]"));
        assertEquals("Boss, I could not find the word zzq.", FreeAnswers.meaningWords("zzq", "{\"title\":\"No Definitions Found\"}"));
        assertEquals("Boss, I could not find the word zzq.", FreeAnswers.meaningWords("zzq", null));
        assertEquals("Boss, 100 US dollars is about 8,512 rupees, at the reference rate of 2026-12-14.",
                FreeAnswers.moneyWords("100", "USD", "INR", "{\"amount\":100.0,\"base\":\"USD\",\"date\":\"2026-12-14\",\"rates\":{\"INR\":8512.3}}"));
        assertEquals("Boss, 1 US dollar is about 85.12 rupees.", FreeAnswers.moneyWords("1", "USD", "INR", "{\"rates\":{\"INR\":85.123}}"));
        assertEquals("Boss, the exchange rate service isn't answering right now.", FreeAnswers.moneyWords("1", "USD", "INR", null));
        assertEquals("Boss, Bitcoin is about 85,40,123 rupees right now, from CoinGecko.", FreeAnswers.coinWords("bitcoin", "{\"bitcoin\":{\"inr\":8540123}}"));
        assertEquals("Boss, the price service isn't answering right now.", FreeAnswers.coinWords("bitcoin", "{\"error\":\"rate limited\"}"));
        assertEquals("1,23,45,678", FreeAnswers.money(12345678, "INR"));
        assertEquals("12,345,678", FreeAnswers.money(12345678, "USD"));
    }

    @Test public void passwordsAreStrong() {
        Random r = new Random(7);
        for (int i = 0; i < 200; i++) {
            String p = FreeAnswers.password(16, r);
            assertEquals(16, p.length());
            assertTrue(p, p.matches(".*[A-Z].*") && p.matches(".*[a-z].*") && p.matches(".*[0-9].*") && p.matches(".*[!@#$%&*?\\-_+=].*"));
            assertTrue(p, !p.matches(".*[O0Il1].*")); // no look-alike letters
        }
        assertTrue(FreeAnswers.nextQuote().length() > 10);
    }

    @Test public void wikipediaSummaries() {
        assertArrayEquals(f("wiki|virat kohli"), FreeAnswers.parse("search wikipedia for virat kohli"));
        assertArrayEquals(f("wiki|taj mahal"), FreeAnswers.parse("tell me about taj mahal on wikipedia"));
        assertNull(FreeAnswers.parse("open wikipedia"));
        assertEquals("Virat Kohli", FreeAnswers.title("virat kohli"));
        assertEquals("Boss, from Wikipedia: The Taj Mahal is a mausoleum in Agra. It was built by Shah Jahan.",
                FreeAnswers.wikiWords("taj mahal", "{\"type\":\"standard\",\"extract\":\"The Taj Mahal is a mausoleum in Agra. It was built by Shah Jahan. It is white.\"}"));
        assertTrue(FreeAnswers.wikiWords("mercury", "{\"type\":\"disambiguation\",\"extract\":\"Mercury may refer to:\"}").contains("more than one"));
        assertEquals("Boss, I couldn't find zzq on Wikipedia.", FreeAnswers.wikiWords("zzq", null));
    }
}
