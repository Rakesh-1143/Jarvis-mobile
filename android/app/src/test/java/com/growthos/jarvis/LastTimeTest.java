package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import org.json.JSONArray;
import org.junit.Test;

public class LastTimeTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23); // a Wednesday

    private static String payload(String said) {
        VoiceCommand v = VoiceCommand.parse(said);
        assertEquals(said, "moto14:life", v.target);
        assertTrue(said + " -> " + v.message, v.message.startsWith("last|"));
        return v.message.substring(5);
    }

    private static String say(JSONArray a, String said, LocalDate day) throws Exception { return LastTime.apply(a, payload(said), day); }

    @Test public void aChoreIsNotedAndFoundAgain() throws Exception {
        JSONArray a = new JSONArray();
        assertEquals("Boss, you haven't told me about that yet. When it's done, just say: I changed the gas cylinder.", say(a, "when did i last change the gas cylinder", TODAY));
        assertEquals("Noted, Boss. You changed the gas cylinder today.", say(a, "i changed the gas cylinder", TODAY.minusDays(34)));
        assertEquals("Boss, you told me you changed the gas cylinder 34 days ago, on 19 November.", say(a, "when did i last change the gas cylinder", TODAY));
        assertEquals("Noted, Boss. You changed the gas cylinder yesterday. The time before was on 19 November.", say(a, "i replaced the gas cylinder yesterday", TODAY));
        assertEquals("Boss, you told me you changed the gas cylinder yesterday.", say(a, "how long has it been since i changed the gas cylinder", TODAY));
    }

    @Test public void hindiAndTeluguFindTheSameNote() throws Exception {
        JSONArray a = new JSONArray();
        say(a, "maine gas cylinder badla", TODAY.minusDays(2));
        assertEquals("Boss, you told me you changed the gas cylinder 2 days ago, on 21 December.", say(a, "nenu gas cylinder eppudu marchanu", TODAY));
        assertEquals("Boss, you told me you changed the gas cylinder 2 days ago, on 21 December.", say(a, "maine gas cylinder kab badla tha", TODAY));
        say(a, "maine kal bijli ka bill bhara", TODAY);
        assertEquals("Boss, you told me you paid the electricity bill yesterday.", say(a, "when did i last pay the electricity bill", TODAY));
    }

    @Test public void streaksAndCounts() throws Exception {
        JSONArray a = new JSONArray();
        say(a, "i went to the gym", TODAY.minusDays(30));
        say(a, "i went to the gym", TODAY.minusDays(3));
        say(a, "aaj maine gym kiya", TODAY.minusDays(2));
        assertEquals("Noted, Boss. Gym done today. That's 3 days in a row.", say(a, "nenu gym ki vellanu", TODAY.minusDays(1)));
        assertEquals("Boss, your gym streak is 3 days. You haven't told me about today yet.", say(a, "what's my gym streak", TODAY));
        assertEquals("Boss, there's no gym streak right now. The last one was 2 days ago, on 22 December.", say(a, "what's my gym streak", TODAY.plusDays(1)));
        assertEquals("Boss, you told me about gym 3 times this month. The last was yesterday.", say(a, "how many times did i go to the gym this month", TODAY));
        assertEquals("Boss, you told me about gym once last month. The last was yesterday.", say(a, "how many times did i go to the gym last month", TODAY));
        assertEquals("Boss, you told me about gym 2 times this week. The last was yesterday.", say(a, "how many times did i go to the gym this week", TODAY));
        assertEquals("Boss, you told me about gym 4 times so far. The last was yesterday.", say(a, "how many times have i gone to the gym", TODAY));
        assertEquals("Deleted the note about gym, Boss.", say(a, "delete the last log", TODAY));
        assertEquals(3, a.length());
    }

    @Test public void oneThingIsNeverTakenForAnother() throws Exception {
        JSONArray a = new JSONArray();
        say(a, "i washed the car", TODAY);
        assertTrue(say(a, "when did i last wash the bike", TODAY).contains("haven't told me"));
        assertTrue(say(a, "when did i last service the car", TODAY).contains("haven't told me"));
    }

    @Test public void theListStaysSmall() throws Exception {
        JSONArray a = new JSONArray();
        for (int i = 0; i < LastTime.MAX + 5; i++) say(a, "i went to the gym", TODAY);
        assertEquals(LastTime.MAX, a.length());
    }

    @Test public void talkIsNotNoted() {
        for (String t : new String[]{"i changed my mind", "i went to goa with friends", "i did something wrong", "i got a new phone", "i cleaned the house on monday", "i paid ravi 500",
                "i cut my finger", "i fixed it", "when did i last call ravi", "when did ravi last call me", "i did it because i was tired", "i had a running nose", "i changed the password", "maine khana kha liya"}) {
            VoiceCommand v = VoiceCommand.parse(t);
            assertNotEquals(t + " -> " + v.message, true, "moto14:life".equals(v.target) && v.message.startsWith("last|"));
        }
        assertEquals(VoiceCommand.Type.EXPENSE_ADD, VoiceCommand.parse("i paid 500 for lunch").type);
        assertTrue(VoiceCommand.parse("i took my bp tablet").message.startsWith("med|"));
    }
}
