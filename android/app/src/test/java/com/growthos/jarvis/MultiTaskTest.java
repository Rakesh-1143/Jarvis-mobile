package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** One sentence that asks for several jobs is cut into each job, and sentences that are one job stay whole. */
public class MultiTaskTest {
    private static void parts(String text, String... expected) {
        assertEquals(text, Arrays.asList(expected), MultiTask.parts(text));
    }

    private static void whole(String text) {
        assertEquals(text, Collections.emptyList(), MultiTask.parts(text));
    }

    @Test public void fourJobsInOneSentence() {
        parts("turn on the torch and set a timer for 5 minutes and open youtube and call amma",
                "turn on the torch", "set a timer for 5 minutes", "open youtube", "call amma");
    }

    @Test public void commasAndThen() {
        parts("set an alarm for 6 am, turn off wifi, lower the brightness and play believer",
                "set an alarm for 6 am", "turn off wifi", "lower the brightness", "play believer");
        parts("open whatsapp and send hi to ravi and then turn on dnd", "open whatsapp", "send hi to ravi", "turn on dnd");
    }

    @Test public void sharedVerbIsBorrowed() {
        parts("turn on wifi and bluetooth", "turn on wifi", "turn on bluetooth");
    }

    @Test public void shortJobsWithoutVerbs() {
        parts("volume up and brightness down", "volume up", "brightness down");
    }

    @Test public void unknownMiddleJobIsKeptForTheAi() {
        List<String> p = MultiTask.parts("turn off wifi and tell me a joke and set a timer for 2 minutes");
        assertEquals(Arrays.asList("turn off wifi", "tell me a joke", "set a timer for 2 minutes"), p);
    }

    @Test public void oneJobSentencesStayWhole() {
        whole("send message to ravi saying lets meet and have lunch");
        whole("add milk, eggs and bread to my shopping list");
        whole("when i say good night turn on dnd and set an alarm for 6 am");
        whole("search tom and jerry on youtube");
        whole("send hi to ravi and call me later");
        whole("remind me at 7 to call amma and buy milk");
    }

    /** Only the contacts know where the name ends in "tell priya hi", so it counted as no job and was left out or sent along. */
    @Test public void aMessageWithoutSaying() {
        assertEquals(Arrays.asList("open whatsapp", "tell priya hi"), MultiTask.parts("open whatsapp and tell priya hi"));
        assertEquals(Arrays.asList("open whatsapp", "send priya good morning"), MultiTask.parts("open whatsapp and send priya good morning"));
        assertEquals(Arrays.asList("open whatsapp", "ask priya where she is"), MultiTask.parts("open whatsapp ask priya where she is"));
        assertEquals(Arrays.asList("whatsapp open", "priya ki hi cheppu"), MultiTask.parts("whatsapp open chesi priya ki hi cheppu"));
        assertEquals(Arrays.asList("whatsapp kholo", "priya ko hi bolo"), MultiTask.parts("whatsapp kholke priya ko hi bolo"));
        assertEquals("the app is opened, nobody is called so", 0, Everyday.messageSplits("whatsapp open chesi priya ki hi cheppu").size());
        assertEquals("hi", Everyday.messageSplits("whatsapp priya hi").get(1)[1]);
        assertEquals(Arrays.asList("call amma", "tell priya hi"), MultiTask.parts("call amma and tell priya hi"));
        assertEquals(Arrays.asList("tell priya hi", "turn on the torch"), MultiTask.parts("tell priya hi and turn on the torch"));
        assertEquals(Arrays.asList("open whatsapp", "find sandeep and tell him hi"), MultiTask.parts("open whatsapp and find sandeep and tell him hi"));
        whole("tell priya hi and how are you");
        assertEquals(Arrays.asList("turn on the torch", "tell amma the food is ready"), MultiTask.parts("turn on the torch and tell amma the food is ready"));
        // Something to send, a payment, another app: no words for a WhatsApp message.
        for (String t : new String[]{"take a photo and send priya", "open phonepe and send ravi 200", "open paytm and send priya money", "open gmail and send priya a mail", "open telegram and tell priya hi",
                "open instagram and send priya hi", "search for hotels and send priya the list", "check the weather and tell priya", "open amazon and tell price"}) whole(t);
    }
}
