package com.growthos.jarvis;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The real Google News, Wikipedia, Wiktionary and exchange rates, asked by the app's own code. Every other test uses a
 * pretend web; this one shows that the real sites still answer in the form the app reads. A site that doesn't answer at
 * all is only noted: that isn't the app's doing.
 */
@RunWith(AndroidJUnit4.class)
public class RealLookUpsOnPhoneTest {
    private static final Context ctx = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final List<String> failures = new ArrayList<>();

    private static void report(String line) {
        android.util.Log.i("jarvis-e2e", line);
        Bundle b = new Bundle();
        b.putString("jarvis-e2e", line);
        InstrumentationRegistry.getInstrumentation().sendStatus(0, b);
    }

    private interface Read { String from(String page); }

    private void site(String name, String url, String agent, String mustHave, Read app) {
        String page;
        long start = SystemClock.elapsedRealtime();
        try { page = LookUp.get(url, agent); }
        catch (IOException e) { report("SKIP " + name + ": the site didn't answer (" + e.getMessage() + ")"); return; }
        long took = SystemClock.elapsedRealtime() - start;
        String words = app.from(page).replaceAll("\\s+", " ");
        if (!words.matches(".*(?:" + mustHave + ").*")) { // a busy site sends a short notice instead now and then: once more, a moment later
            report("NOTE " + name + " sent " + page.length() + " characters: " + page.substring(0, Math.min(300, page.length())).replaceAll("\\s+", " "));
            SystemClock.sleep(5000);
            try { page = LookUp.get(url, agent); }
            catch (IOException e) { report("SKIP " + name + ": the site didn't answer (" + e.getMessage() + ")"); return; }
            words = app.from(page).replaceAll("\\s+", " ");
        }
        boolean ok = words.matches(".*(?:" + mustHave + ").*");
        report((ok ? "PASS " : "FAIL ") + name + ", " + page.length() + " characters in " + took + " ms: " + (words.length() > 400 ? words.substring(0, 400) + "…" : words));
        if (!ok) failures.add(name + " answered, but the app read: " + words);
    }

    private void forecast(String name, String kind, int rain, String mustSay) {
        long start = SystemClock.elapsedRealtime();
        String said = SkyInfo.answer(kind, rain, "hyderabad");
        long took = SystemClock.elapsedRealtime() - start;
        if (said.equals(NetAnswer.NO_INTERNET) || said.equals(NetAnswer.TOO_SLOW) || said.equals(NetAnswer.why(new Exception()))) { report("SKIP weather, " + name + ": the service didn't answer (" + said + ")"); return; }
        boolean ok = said.matches(mustSay);
        report((ok ? "PASS " : "FAIL ") + "weather, " + name + " (" + kind + ") in " + took + " ms: " + said);
        if (!ok) failures.add("weather, " + name + " said: " + said);
    }

    /** The real forecast for a day, some hours and a few days, in the words the owner hears. */
    @Test public void theRealForecastForADayAndAnHour() {
        Assume.assumeTrue("no internet on this phone", GeminiClient.online(ctx));
        java.time.LocalDate today = java.time.LocalDate.now();
        String lead = "(?:Yes Boss, rain is likely|Maybe, Boss|Probably not, Boss)\\. ", chance = " (?:an? \\d+ percent|no) chance of rain\\.";
        forecast("three days ahead", "on:" + today.plusDays(3), 0, "Boss, \\w+ in Hyderabad looks [a-z ]+, with a high of \\d+ and a low of \\d+, and" + chance);
        forecast("rain in ten days", "on:" + today.plusDays(10), 1, lead + "\\w+ \\d+ \\w+ in Hyderabad looks [a-z ]+, with a high of \\d+ and a low of \\d+, and" + chance);
        forecast("the last day", "on:" + today.plusDays(WeatherWords.MOST), 0, "Boss, \\w+ \\d+ \\w+ in Hyderabad .*\\d+.*|Boss, there's no forecast for .+");
        forecast("tomorrow evening", "at:" + today.plusDays(1) + " 17-20", 0, "Boss, tomorrow evening in Hyderabad it looks [a-z ]+, around \\d+ degrees, with" + chance);
        forecast("rain at five tomorrow", "at:" + today.plusDays(1) + " 17-17", 1, lead + "Tomorrow at 5 PM in Hyderabad it looks [a-z ]+, around \\d+ degrees, with" + chance);
        forecast("the next three days", "days:" + today.plusDays(1) + ":3", 0, "Boss, the next 3 days in Hyderabad: highs \\d+(?: to \\d+)?, lows \\d+(?: to \\d+)?\\. .+");
        assertTrue(String.join("\n", failures), failures.isEmpty());
    }

    @Test public void theRealSitesAnswerInTheFormTheAppReads() {
        Assume.assumeTrue("no internet on this phone", GeminiClient.online(ctx));
        long now = System.currentTimeMillis();
        site("news about cricket", Everyday.newsUrl("india cricket when:8d"), "Mozilla/5.0 (Android) KALKI", "\\d{4}, \\d{1,2}:\\d{2}", p -> String.join(" / ", LookUp.headlines(p, "india cricket match", now, 8)));
        site("the top news", Everyday.newsUrl(""), "Mozilla/5.0 (Android) KALKI", "\\S.+", p -> LookUp.fromNews(LookUp.headlines(p, "news today", now, 2)));
        site("the day's sport", LookUp.section("india cricket"), "Mozilla/5.0 (Android) KALKI", "\\d{4}, \\d{1,2}:\\d{2}", p -> String.join(" / ", LookUp.headlines(p, "india cricket match", now, 3))); // read when a search is turned away
        site("Wikipedia, an office", LookUp.wikiUrl("chief minister of telangana"), LookUp.AGENT, "Telangana", p -> String.join(" / ", LookUp.pages(p, "who is the chief minister of telangana")));
        site("Wikipedia, a person", LookUp.wikiUrl("anirudh ravichander"), LookUp.AGENT, "Anirudh", p -> { List<String> l = LookUp.pages(p, "anirudh ravichander"); return l.isEmpty() ? "" : LookUp.fromPage(l.get(0), "anirudh ravichander"); });
        site("Wiktionary", "https://en.wiktionary.org/api/rest_v1/page/definition/serendipity", LookUp.AGENT, " means: ", p -> FreeAnswers.wiktionaryWords("serendipity", p));
        site("exchange rate", "https://api.frankfurter.dev/v2/rate/USD/INR", LookUp.AGENT, "rupees", p -> FreeAnswers.moneyWords("100", "USD", "INR", p));
        // Together, as a question asks for them; how long it takes counts, the words were checked above.
        for (String q : new String[]{"who is the prime minister of japan", "who won the match yesterday", "gold rate today"}) {
            long start = SystemClock.elapsedRealtime();
            String found = LookUp.find(q, null, "Hyderabad");
            long took = SystemClock.elapsedRealtime() - start;
            report("NOTE for the AI: \"" + q + "\" brought " + found.length() + " characters in " + took + " ms: " + (found.length() > 500 ? found.substring(0, 500) + "…" : found).replace("\n", " "));
            if (took > LookUp.WAIT_MS + 1500) failures.add(q + " kept the owner waiting for " + took + " ms");
        }
        assertTrue(String.join("\n", failures), failures.isEmpty());
    }

    /** What the owner hears for "search …" when no AI answers: only the real words are new here, so they are noted, and their frame is checked. */
    @Test public void whatIsSaidForASearch() {
        Assume.assumeTrue("no internet on this phone", GeminiClient.online(ctx));
        long all = 0, longest = 0;
        String[] asked = {"who won the match yesterday", "cricket score", "gold rate today", "silver rate today", "petrol price today", "sensex today", "latest news about isro", "who is the chief minister of telangana", "who is the governor of kerala", "who is the ceo of microsoft", "python programming language", "taj mahal", "hotels in goa",
                "virat kohli", "rrr director", "who wrote harry potter", "population of hyderabad", "capital of australia", "when is the next ipl", "who won the 2026 fifa world cup", "upi outage today", "pushpa 3 release date", "height of burj khalifa", "dengue symptoms", "what is gst", "narendra modi age", "hyderabad metro news", "bitcoin price today", "best phone under 20000", "biryani recipe"};
        for (String q : asked) {
            SystemClock.sleep(1_000);
            long begun = SystemClock.elapsedRealtime();
            String found = LookUp.find(q, null, "Hyderabad");
            long took = SystemClock.elapsedRealtime() - begun;
            all += took;
            longest = Math.max(longest, took);
            report("NOTE looked up \"" + q + "\" in " + took + " ms: " + (found.length() > 700 ? found.substring(0, 700) + "…" : found).replace("\n", " "));
        }
        report("NOTE " + asked.length + " look-ups took " + all / asked.length + " ms on average, " + longest + " ms at most");
        for (String q : asked) {
            SystemClock.sleep(1_000); // a person asks one thing at a time: many at once are turned away
            long start = SystemClock.elapsedRealtime();
            String said = LookUp.spoken(q, "Hyderabad");
            report("NOTE said for \"" + q + "\" after " + (SystemClock.elapsedRealtime() - start) + " ms: " + (said.isEmpty() ? LookUp.down ? SpokenSearch.NOT_NOW : SpokenSearch.nothing(false) : said));
            if (said.matches("(?is).*(?:from wikipedia|from the news|, says ).*")) failures.add(q + " names where it is from: " + said);
        }
        assertTrue(String.join("\n", failures), failures.isEmpty());
    }
}
