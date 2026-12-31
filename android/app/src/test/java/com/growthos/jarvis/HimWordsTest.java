package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Send him a message", "usko bolo ...", "ask Ravi where he is": who is meant, and the words to send. */
public class HimWordsTest {

    private static String p(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        return c.type + "|" + c.target + "|" + c.message;
    }

    private static void check(String[][] cases) { for (String[] c : cases) assertEquals(c[0], c[1], p(c[0])); }

    @Test public void aMessageHasNoWordsYet() { // these sent "a message", "back" or "on whatsapp"
        for (String said : new String[]{"send him a message", "send him a text", "send him a text message", "send him a whatsapp message", "send him a message on whatsapp", "message him on whatsapp", "text him back",
                "write him a message", "write to him", "leave him a message", "drop him a text", "ping him", "message him", "tell him", "tell him something", "please send him a message", "Hey Jarvis, can you send him a message"})
            assertEquals(said, "SEND_MESSAGE|him|", p(said));
        assertEquals("SEND_MESSAGE|her|", p("send her a message"));
        assertEquals("SEND_MESSAGE|them|", p("send them a message"));
    }

    @Test public void theWordsToSend() {
        check(new String[][]{
                {"send him a message I am late", "SEND_MESSAGE|him|i am late"},
                {"send her a whatsapp message that I am coming", "SEND_MESSAGE|her|i am coming"},
                {"write her a message saying I am late", "SEND_MESSAGE|her|i am late"},
                {"whatsapp him I am late", "SEND_MESSAGE|him|i am late"},
                {"send him hi on whatsapp", "SEND_MESSAGE|him|hi"},
                {"send him an sms saying I am late", "SMS|him|i am late"},
                // The words as said: nothing here is a "message" without words.
                {"send him hi", "REPLY||hi"},
                {"tell him I am late", "REPLY||i am late"},
                {"tell him I am on whatsapp", "REPLY||i am on whatsapp"},
                {"text him tomorrow is a holiday", "REPLY||tomorrow is a holiday"},
        });
    }

    @Test public void withATime() {
        for (String[] c : new String[][]{{"send him a message at 5 pm saying hi", "SEND_LATER|him|hi"}, {"text him at 5 pm that I am late", "SEND_LATER|him|i am late"},
                {"send her a message every day at 9 saying good morning", "SEND_LATER|her|good morning"}, {"send her a message in 10 minutes saying call me", "SEND_LATER|her|call me"}}) {
            assertEquals(c[0], c[1], p(c[0]));
            assertFalse(c[0], VoiceCommand.parse(c[0]).when.isEmpty());
        }
        assertEquals("REMINDER|17:00|call him", p("call him at 5 pm"));
    }

    @Test public void hindiAndTelugu() {
        check(new String[][]{
                {"usko message karo", "SEND_MESSAGE|them|"},
                {"usko bolo main aa raha hoon", "SEND_MESSAGE|them|main aa raha hoon"},
                {"use bata do ki main aa raha hoon", "SEND_MESSAGE|them|main aa raha hoon"},
                {"usko puchho kahan hai", "SEND_MESSAGE|them|kahan hai"},
                {"main late ho jaunga usko bolo", "SEND_MESSAGE|them|main late ho jaunga"},
                {"usko call karo", "CALL|him|"},
                {"usko video call karo", "WHATSAPP_CALL|them|video"},
                {"atanki message pettu", "SEND_MESSAGE|them|"},
                {"atanki cheppu nenu vastunna", "SEND_MESSAGE|them|nenu vastunna"},
                {"nenu vastunna ani ameki cheppu", "SEND_MESSAGE|them|nenu vastunna"},
                {"atanki call cheyyi", "CALL|them|"},
                {"उसको बोलो मैं आ रहा हूं", "SEND_MESSAGE|them|मैं आ रहा हूं"},
                {"అతనికి మెసేజ్ పెట్టు", "SEND_MESSAGE|them|"},
        });
        assertEquals("closing something is no message", "CLOSE_APP|usko|", p("usko band karo"));
    }

    @Test public void withAName() {
        check(new String[][]{
                {"drop ravi a message", "SEND_MESSAGE|ravi|"},
                {"write ravi a message", "SEND_MESSAGE|ravi|"}, // was typed into the box on the screen
                {"text ravi back", "SEND_MESSAGE|ravi|"},
                {"message ravi back saying ok", "SEND_MESSAGE|ravi|ok"},
                {"send ravi a message I am late", "SEND_MESSAGE|ravi|i am late"},
                {"send a message to ravi asking if he is coming", "SEND_MESSAGE|ravi|are you coming"},
        });
        assertEquals("the AI writes it", VoiceCommand.Type.UNKNOWN, VoiceCommand.parse("send him a message about the leave").type);
        assertEquals("not a person", VoiceCommand.Type.TYPE, VoiceCommand.parse("type hi to him").type);
    }

    @Test public void aQuestionAsItIsAsked() {
        check(new String[][]{
                {"ask ravi where he is", "SEND_MESSAGE|ravi|where are you"},
                {"ask him where he is", "SEND_MESSAGE|him|where are you"},
                {"ask amma what she is doing", "SEND_MESSAGE|amma|what are you doing"},
                {"ask ravi when he will come", "SEND_MESSAGE|ravi|when will you come"},
                {"ask ravi how is he", "SEND_MESSAGE|ravi|how are you"},
                {"ask ravi what he wants", "SEND_MESSAGE|ravi|what do you want"},
                {"ask ravi where he went", "SEND_MESSAGE|ravi|where did you go"},
                {"ask ravi how much money he needs", "SEND_MESSAGE|ravi|how much money do you need"},
                {"ask ravi did he eat", "SEND_MESSAGE|ravi|did you eat"},
                {"ask ravi what his address is", "SEND_MESSAGE|ravi|what his address is"},
                // Somebody else is asked about.
                {"ask amma where he is", "SEND_MESSAGE|amma|where he is"},
                {"ask him where she is", "SEND_MESSAGE|him|where she is"},
                {"ask ravi where are you", "SEND_MESSAGE|ravi|where are you"},
        });
    }

    @Test public void whoIsFilledIn() {
        VoiceCommand later = VoiceCommand.parse("send him a message at 5 pm saying hi"), named = HimWords.named(later, "Ravi Kumar");
        assertTrue(HimWords.unnamed(later));
        assertEquals("Ravi Kumar", named.target);
        assertEquals(later.when, named.when);
        assertFalse(HimWords.unnamed(named));
        assertEquals("nobody known: Jarvis asks", "him", HimWords.named(later, null).target);
        assertEquals("he", VoiceCommand.parse("what did he say").target);
        assertEquals("Ravi", HimWords.named(VoiceCommand.parse("what did he say"), "Ravi").target);
        assertTrue(PeopleActions.noOneNamed("him"));
        assertFalse(PeopleActions.noOneNamed("Hema"));
    }

    /** "Find Sandeep and tell him hi" after a call to Ravi went to Ravi. */
    @Test public void somebodyLookedUpFirst() {
        check(new String[][]{
                {"find sandeep and tell him hi", "SEND_MESSAGE|sandeep|hi"},
                {"search priya in whatsapp and send her hi", "SEND_MESSAGE|priya|hi"},
                {"search for priya in my contacts and call her", "CALL|priya|"},
                {"look for amma in contacts then call her", "CALL|amma|"},
                {"find sandeep's number and message him I am late", "SEND_MESSAGE|sandeep|i am late"},
                {"open sandeep's contact and call him", "CALL|sandeep|"},
                {"find my friend sandeep and ask him where he is", "SEND_MESSAGE|sandeep|where are you"},
        });
        for (String t : new String[]{"find my phone and tell him", "open whatsapp and tell him hi", "find a plumber and call him", "search songs and send him one", "find him and tell her hi"}) assertFalse(t, HimWords.looksUp(t, false));
    }

    /** "Open Priya's chat and tell her hi" after a call to Amma went to Amma. */
    @Test public void whoHimIsFromHereOn() {
        assertEquals("priya", meant("open priya's chat"));
        assertEquals("priya", meant("what's priya's number"));
        assertEquals("priya", meant("open priya's contact"));
        assertEquals("priya", meant("any message from priya"));
        assertEquals("sandeep", meant("add sandeep to my contacts"));
        assertEquals("sandeep", meant("save this number as sandeep"));
        assertEquals("a call alone counts when the contact is found", null, meant("call priya"));
        assertEquals("priya", meant("call priya", "tell her hi"));
        assertEquals("priya", meant("send hi to priya", "turn on the torch", "call her"));
        assertEquals(null, meant("call priya", "message ravi saying hi"));
        assertEquals("he is who he was", null, meant("call him", "tell him hi"));
        assertEquals(null, meant("turn on the torch", "tell him hi"));
        assertEquals("a number is nobody", null, meant("call 9876543210", "tell him hi"));
    }

    private static String meant(String first, String... then) {
        java.util.List<VoiceCommand> next = new java.util.ArrayList<>();
        for (String t : then) next.add(VoiceCommand.parse(t));
        return HimWords.nowMeant(VoiceCommand.parse(first), next);
    }
}
