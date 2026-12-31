package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

/** To the second in a video or song: the number said counts, not the player's own small step. */
public class SeekTest {
    private static String p(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type == VoiceCommand.Type.MEDIA ? c.target : c.type + "|" + c.target; }

    private static void all(String want, String... said) { for (String t : said) assertEquals(t, want, p(t)); }

    @Test public void fromHere() {
        all("seek:+30", "skip 30 seconds", "forward 30 seconds", "skip ahead 30 seconds", "skip the next 30 seconds", "30 second aage karo", "video aage karo 30 second", "30 seconds mundhuku", "video 30 seconds munduku", "వీడియో 30 సెకండ్లు ముందుకు");
        all("seek:+120", "go forward 2 minutes", "2 minute aage badhao", "rendu nimishalu munduku vellu", "वीडियो को दो मिनट आगे करो");
        all("seek:+90", "skip 1 minute 30 seconds");
        all("seek:-30", "go back 30 seconds", "rewind 30 seconds", "go back half a minute", "30 second peeche karo");
        all("seek:-60", "oka nimisham venakki", "ek minute peeche karo", "ఒక నిమిషం వెనక్కి");
    }

    @Test public void toAPlace() {
        all("seek:=300", "go to 5 minutes", "video ko 5 minute se chalao", "5 nimishala nunchi play chey");
        all("seek:=120", "skip to 2 minutes", "play it from 2 minutes", "video ni 2 nimishalaku teesukellu", "video ko 2 minute pe le jao");
        all("seek:=330", "go to 5:30", "go to 5 30 in the video", "go to the 5 30 mark");
        all("seek:=3930", "skip to 1:05:30");
        all("seek:%50", "jump to the middle of the video");
    }

    @Test public void lengthRestAndSpeed() {
        all("length", "how long is this video", "ye video kitna lamba hai", "ee video entha sepu undi", "ये वीडियो कितना लंबा है");
        all("left", "how much time is left in this video", "video kitna bacha hai", "ee video inka entha sepu undi", "when does this movie end");
        all("speed:2", "play it at double speed", "speed 2x", "speed double karo");
        all("speed:1.5", "play at 1.5 speed", "video speed 1.5x lo pettu");
        all("speed:1", "normal speed", "play at normal speed");
        all("speed:+", "speed up the video", "play this faster", "video speed penchu", "वीडियो की स्पीड बढ़ाओ");
        all("speed:-", "slow down the video");
        all("speed:0.5", "play in slow motion");
    }

    @Test public void otherThingsStay() {
        all("forward", "aage karo", "forward the song");
        all("next", "skip this song");
        assertEquals("TIMER|300", p("set a timer for 5 minutes"));
        assertEquals("INFO|timer_left", p("how much time is left"));
        assertEquals("BACK|", p("go back"));
        assertEquals("SCREEN_CMD|scroll_bottom", p("go to the end"));
        assertEquals("REMINDER|+600", p("remind me in 10 minutes to call amma"));
        for (String t : new String[]{"half", "double", "1.5", "speed up", "slow down", "fan speed 2", "how long is the meeting", "5 minutes back what did you say"}) assertTrue(t + ": " + p(t), p(t).startsWith("UNKNOWN"));
    }

    @Test public void whereItGoes() {
        long min = 60_000L;
        assertEquals(5 * min + 30_000, Seek.target("+30", 5 * min, 10 * min));
        assertEquals(0, Seek.target("-60", 20_000, 10 * min));
        assertEquals(2 * min, Seek.target("=120", 9 * min, 10 * min));
        assertEquals(5 * min, Seek.target("%50", 0, 10 * min));
        assertEquals("just before the end", 10 * min - 1000, Seek.target("+60", 10 * min - 5000, 10 * min));
        assertEquals("after the end", -1, Seek.target("=1200", 0, 10 * min));
        assertEquals("its length isn't known", 20 * min, Seek.target("=1200", 0, 0));
        assertEquals("4 minutes and 10 seconds left, Boss.", Seek.words(10 * min, 5 * min + 50_000, true, "9:40 PM"));
        assertEquals("1 hour and 5 minutes left, Boss. It ends at 9:40 PM.", Seek.words(125 * min, 60 * min, true, "9:40 PM"));
        assertEquals("It's 10 minutes long, Boss.", Seek.words(10 * min, 0, false, null));
        assertEquals("The player doesn't say how long it is, Boss.", Seek.words(0, 0, true, null));
        assertEquals(1.25f, Seek.next(1f, true), 0.001f);
        assertEquals(0.75f, Seek.next(1f, false), 0.001f);
        assertEquals(2f, Seek.next(2f, true), 0.001f);
    }

    @Test public void againAndUndo() {
        assertTrue(VoiceCommand.repeatable(new VoiceCommand(VoiceCommand.Type.MEDIA, "seek:+30")));
        assertFalse(VoiceCommand.repeatable(new VoiceCommand(VoiceCommand.Type.MEDIA, "seek:=30")));
    }
}
