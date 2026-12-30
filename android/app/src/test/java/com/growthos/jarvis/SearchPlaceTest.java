package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Where a search goes when no app is named: a question to the web, "search shoes" to the app on screen. */
public class SearchPlaceTest {
    private static void web(boolean want, String... said) {
        for (String t : said) assertEquals(t, want, SearchPlace.web(t));
    }

    @Test public void questionsGoToTheWeb() {
        web(true, "who won the match", "Who won the match yesterday?", "what's the gold rate today", "petrol price in Hyderabad", "cricket score", "train status",
                "find out who won the match", "Dhoni score", "gold rate entha", "sone ka bhav kya hai", "ipl score batao");
    }

    @Test public void askedForOnline() {
        web(true, "google biryani recipe", "Google gold rate today", "find a biryani recipe online", "search the internet for biryani", "google pe biryani recipe dhundo",
                "google lo biryani recipe vethuku");
    }

    @Test public void searchWordsStayInTheApp() {
        web(false, "search shoes", "search for Ravi", "please search red shoes", "find Ravi", "look for shoes", "look up Ravi", "Ravi ko dhundo", "Ravi ko khojo", "Ravi ni vetuku",
                "search", "रवि को खोजो", "రవిని వెతుకు");
        web(false, (String) null);
    }

    @Test public void theParserStillReadsThemAsSearches() {
        for (String t : new String[] {"who won the match", "what's the gold rate today", "cricket score", "search shoes"}) {
            VoiceCommand c = VoiceCommand.parse(t);
            assertEquals(t, VoiceCommand.Type.SEARCH, c.type);
            assertEquals(t, "", c.target);
        }
    }
}
