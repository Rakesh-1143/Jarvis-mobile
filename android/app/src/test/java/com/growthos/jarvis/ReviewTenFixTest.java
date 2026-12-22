package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.Test;

/** Review of PRs 172-175: Reword8 taps and typing, Settings search hops, the phone-test hooks. */
public class ReviewTenFixTest {
    private static VoiceCommand p(String s) { return VoiceCommand.parse(s); }

    private static void notATap(String said) {
        VoiceCommand c = p(said);
        assertNotEquals(said + " -> " + c.target, VoiceCommand.Type.TAP, c.type);
        assertNotEquals(said, VoiceCommand.Type.PLAY_ITEM, c.type);
    }

    private static void typesExactly(String said, String words) {
        VoiceCommand c = p(said);
        assertEquals(said, VoiceCommand.Type.TYPE, c.type);
        assertEquals(said, words, c.message);
    }

    private static void typesNothing(String said) {
        assertNotEquals(said + " -> " + p(said).message, VoiceCommand.Type.TYPE, p(said).type);
    }

    @Test public void questionsForTheAiThatEndInATapWordAreNoTaps() {
        notATap("should i tap");
        notATap("which one should i select");
        notATap("what button do i press");
        notATap("where do i click");
        notATap("where should i click");
        notATap("what should i press");
        notATap("tip on how to save money"); // "tip on" is only a misheard "tap on" when a button name follows
    }

    @Test public void realHindiAndButtonTapsStillWork() {
        assertEquals("settings", p("settings ko click karo").target);
        assertEquals("i agree", p("i agree pe click karo").target);
        assertEquals("do not disturb", p("do not disturb pe click karo").target);
        assertEquals("send", p("send pe click karo").target); // a tap on Send still asks first where it is run
        assertEquals("it", p("us pe click karo").target);
        assertEquals("one on the right", p("right wale pe click karo").target);
        assertEquals("button at the top", p("upar wala button dabao").target);
        assertEquals("continue", p("where it says continue click").target);
        assertEquals("settings", p("tab on settings").target);
    }

    @Test public void writeMyDetailTypesOnlyTheRememberedOne() {
        typesExactly("write my name", "my name"); // replaced by the remembered name when typed (EverydayJobs.mine)
        typesExactly("likho mera naam", "my name");
        typesExactly("write my name here", "my name");
        typesExactly("type my name here", "my name");
        typesExactly("likho mera naam yaha", "my name");
        typesExactly("write my email", "my email");
        typesExactly("likho meri email id", "my email id");
        typesExactly("likho mera pata", "my address");
    }

    @Test public void detailsNothingCanBeRememberedForAreNotTypedAsWords() {
        typesNothing("likho mera pincode"); // was typed as the words "my pincode"
        typesNothing("likho mera pin code");
        typesNothing("write my name and number");
        typesNothing("likho mera naam aur number");
    }

    @Test public void ordinaryTypingIsUnchanged() {
        typesExactly("write thank you", "thank you");
        typesExactly("likho hello", "hello");
        typesExactly("write my name is rakesh", "my name is rakesh"); // a sentence, typed as said
        typesNothing("write a poem about rain");
        typesNothing("write hello to rahul");
        typesNothing("write why the sky is blue"); // a question for the AI
        typesNothing("write what is the capital of france");
        typesNothing("write how to make tea");
        typesExactly("write how are you", "how are you");
    }

    @Test public void afterAHopOnlyARealSearchBoxIsTypedInto() {
        String settings = "com.android.settings";
        assertTrue(SearchHop.focusedCounts(settings, settings, true));
        assertTrue(SearchHop.focusedCounts(null, settings, true));
        assertFalse(SearchHop.focusedCounts(settings, settings, false));
        // The owner switched to Messages (or the tap opened another app): its focused message box is not the search box.
        assertFalse(SearchHop.focusedCounts(settings, "com.google.android.apps.messaging", true));
    }

    @Test public void onlyTestsSetThePhoneTestHooks() throws IOException {
        Path main = Paths.get("src/main/java");
        if (!Files.isDirectory(main)) main = Paths.get("android/app/src/main/java");
        Pattern set = Pattern.compile("TestHooks\\s*\\.\\s*(?:said|answer)\\s*=(?!=)");
        try (Stream<Path> files = Files.walk(main)) {
            files.filter(f -> f.toString().endsWith(".java")).forEach(f -> {
                try {
                    String src = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
                    assertFalse(f + " sets a phone-test hook: an automatic \"yes\" would skip every confirm", set.matcher(src).find());
                } catch (IOException e) { throw new AssertionError(e); }
            });
        }
        assertEquals(null, TestHooks.answer);
    }
}
