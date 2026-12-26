package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.junit.Test;

/** Scrolling as people say it. "Scroll on YouTube" searched YouTube for the word "scroll". */
public class ScrollWordsTest {
    private static String said(String s) {
        VoiceCommand c = VoiceCommand.parse(s);
        return c.type + " " + c.target + (c.message.isEmpty() ? "" : " " + c.message);
    }

    @Test public void downAndUp() {
        for (String s : new String[] {"scroll down", "scroll the screen", "scroll karo", "neeche scroll karo", "kindaki scroll cheyyi", "scroll down a little", "scroll down again", "slide down", "scroll the page down please"}) assertEquals(s, "SCROLL down", said(s));
        for (String s : new String[] {"scroll up", "upar scroll karo", "paiki scroll chey", "scroll back up"}) assertEquals(s, "SCROLL up", said(s));
    }

    @Test public void inANamedApp() {
        for (String s : new String[] {"scroll on youtube", "scroll in YouTube", "youtube scroll", "youtube lo scroll cheyyi", "youtube me scroll karo", "scroll down in youtube", "you tube lo kindaki scroll chey"}) assertEquals(s, "SCROLL down youtube", said(s));
        assertEquals("SCROLL up instagram", said("insta mein upar scroll karo"));
        assertEquals("SCROLL down whatsapp", said("scroll whatsapp"));
    }

    @Test public void shortsAndReels() {
        for (String s : new String[] {"next short", "next reel", "skip this reel", "agla short", "go to the next reel", "scroll to the next short"}) assertEquals(s, "SCROLL down shorts", said(s));
        for (String s : new String[] {"previous short", "previous reel", "pichla reel", "go back to the previous reel"}) assertEquals(s, "SCROLL up shorts", said(s));
        for (String s : new String[] {"swipe back", "swipe back please", "swiped back"}) assertEquals(s, "SCROLL up swipe back", said(s));
        for (String s : new String[] {"swipe up", "slide up"}) assertEquals(s, "SCROLL up swipe up", said(s));
    }

    @Test public void stopping() { for (String s : new String[] {"stop scrolling", "don't scroll", "scroll mat karo", "scroll aapu", "stop auto scrolling"}) assertEquals(s, VoiceCommand.Type.CANCEL, VoiceCommand.parse(s).type); }

    /** Every word has to be known, so these keep their own rules. */
    @Test public void otherWordsKeepTheirRules() {
        for (String s : new String[] {"scroll down to ravi", "scroll to the top", "scroll to the bottom", "search scroll saw on youtube", "next song", "previous song", "back", "go back", "go up to the third floor"}) {
            VoiceCommand c = VoiceCommand.parse(s);
            assertFalse(s, c.type == VoiceCommand.Type.SCROLL);
        }
        assertNull(ScrollWords.command(null));
        assertNull(ScrollWords.command("scroll down scroll up"));
    }

    /** "Show me the one before" was read as an app, a place on the map or a search. */
    @Test public void theOneBeforeAndAfter() {
        for (String s : new String[] {"show me the one before", "take me to the previous video", "pichla wala dikhao", "go to the previous one", "open the last one"}) assertEquals(s, "SCROLL up one", said(s));
        for (String s : new String[] {"show me another one", "agla wala chalao", "skip this one"}) assertEquals(s, "SCROLL down one", said(s));
        assertEquals("the player's next one; on Shorts the next short (ScrollJobs.isReel)", "MEDIA next", said("play the next one"));
        for (String s : new String[] {"take me to charminar", "open the last chat", "show me the next train to delhi", "play the previous match highlights"}) assertNotEquals(s, VoiceCommand.Type.SCROLL, VoiceCommand.parse(s).type);
    }

    /** The finger's way: "scroll right" shows what is on the right, so the finger goes left. */
    @Test public void sideways() {
        for (String s : new String[] {"swipe left", "slide left", "slide the photo to the left", "left swipe", "left lo swipe chey", "scroll right", "move right"}) assertEquals(s, "left", ScrollWords.sideways(s));
        for (String s : new String[] {"swipe right", "swipe to the right", "slide right please", "scroll left"}) assertEquals(s, "right", ScrollWords.sideways(s));
        for (String s : new String[] {"swipe", "swipe up", "scroll right now", "turn left", "swipe left or right", "what is left", "left", "", null}) assertNull(s, ScrollWords.sideways(s));
        assertEquals("the screen agent takes it first", "left", AgentRules.swipe("scroll right"));
        assertEquals("SCREEN_CMD scroll_right", said("slide left"));
    }

    @Test public void shortWordsAfterAScroll() {
        VoiceCommand down = VoiceCommand.parse("scroll down"), up = VoiceCommand.parse("scroll up"), item = new VoiceCommand(VoiceCommand.Type.SCROLL, "down", ScrollWords.ITEM);
        for (String s : new String[] {"again", "more", "once more", "one more time", "keep going", "a little more"}) {
            assertEquals(s, "down", ScrollWords.after(s, down).target);
            assertEquals(s, "up", ScrollWords.after(s, up).target);
            assertEquals("the next photo again", ScrollWords.ITEM, ScrollWords.after(s, item).message);
        }
        assertEquals("down", ScrollWords.after("aur neeche", up).target);
        assertEquals("up", ScrollWords.after("back up", down).target);
        assertNull(ScrollWords.after("call ravi", down));
    }
}
