package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class ScreenControlTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void typingIntoTheRightBox() {
        assertEquals("TYPE_IN [search] [hello]", said("type hello in the search bar"));
        assertEquals("TYPE_IN [message] [i'm on the way]", said("type i'm on the way in the message box"));
        assertEquals("TYPE_IN [comment] [nice photo]", said("write nice photo in the comment box"));
        assertEquals("TYPE_IN [search!] [biryani near me]", said("search for biryani near me here"));
        assertEquals("TYPE_IN [search!] [red shoes]", said("search red shoes in this app"));
        assertEquals("TYPE_IN [email] [ravi@example.com]", said("type ravi@example.com in the email field"));
        assertEquals("TYPE_IN [address] [www.google.com]", said("type www.google.com in the address bar."));
        // Plain typing still types where the cursor is
        assertEquals("TYPE [] [hello]", said("type hello"));
    }

    @Test public void screenMoves() {
        assertEquals("SCREEN_CMD [enter:enter]", said("press enter"));
        assertEquals("SCREEN_CMD [scroll_top]", said("scroll to the top"));
        assertEquals("SCREEN_CMD [scroll_bottom]", said("go to the bottom of the chat"));
        assertEquals("SCREEN_CMD [scroll_top]", said("scroll all the way up"));
        assertEquals("SCREEN_CMD [scroll_right]", said("scroll right"));
        assertEquals("SCREEN_CMD [zoom_in]", said("zoom in"));
        assertEquals("SCREEN_CMD [zoom_out]", said("make the text smaller".replace("text", "picture")));
        assertEquals("SCREEN_CMD [hide_keyboard]", said("hide the keyboard"));
        assertEquals("SCREEN_CMD [long:hello]", said("long press the hello message"));
        assertEquals("SCREEN_CMD [long:ravi]", said("press and hold on ravi"));
        assertEquals("SCREEN_CMD [long:]", said("long press"));
        assertEquals("SCREEN_CMD [double:]", said("double tap"));
        assertEquals("SCREEN_CMD [double:]", said("double tap on the screen"));
        assertEquals("SCREEN_CMD [double:photo]", said("double tap the photo"));
        assertEquals("SCREEN_CMD [refresh]", said("refresh"));
        assertEquals("SCREEN_CMD [refresh]", said("pull down to refresh"));
        assertEquals("SCREEN_CMD [refresh]", said("reload the page"));
        assertEquals("SCREEN_CMD [scroll_right]", said("swipe left"));
        assertEquals("SCREEN_CMD [scroll_left]", said("swipe right"));
        assertEquals("SCREEN_CMD [scroll_right]", said("next photo"));
        assertEquals("SCREEN_CMD [scroll_left]", said("show me the previous picture"));
        // Unchanged
        assertEquals("SCROLL [down]", said("scroll down"));
        assertEquals("SCROLL [down]", said("swipe down"));
        assertEquals("TAP [search]", said("tap search"));
        assertEquals("TAP [copy]", said("click copy"));
    }

    @Test public void findingAndPickingFromLists() {
        assertEquals("SCREEN_CMD [find:ravi]", said("scroll down to ravi"));
        assertEquals("SCREEN_CMD [find:settings]", said("scroll until you see settings"));
        assertEquals("SCREEN_CMD [find:wi-fi]", said("find wi-fi on the screen"));
        assertEquals("SCREEN_CMD [findtap:ravi]", said("scroll down to ravi and open it"));
        assertEquals("SCREEN_CMD [findtap:dark mode]", said("find the dark mode option on the screen and tap it"));
        assertEquals("SCREEN_CMD [findtap:about phone]", said("find and tap about phone"));
        assertEquals("SCREEN_CMD [scroll_bottom]", said("scroll down to the bottom"));
        assertEquals("SCREEN_CMD [scroll_top]", said("scroll up to the top"));
        assertEquals("PLAY_ITEM [1] [chat]", said("open the first chat"));
        assertEquals("PLAY_ITEM [2] [result]", said("select the second result"));
        assertEquals("PLAY_ITEM [3] [product]", said("tap the third product"));
        assertEquals("PLAY_ITEM [2] [one]", said("tap the second one"));
        assertEquals("PLAY_ITEM [2] [video]", said("play the second video"));
        assertEquals("PLAY_ITEM [1] [message]", said("open the first message"));
        assertEquals("TAP [share]", said("share this"));
        assertEquals("TAP [send]", said("send it"));
        assertEquals("TAP [like]", said("like this post"));
        assertEquals("PLAY_ITEM [1] [restaurant]", said("choose the top restaurant"));
        // Still apps and places, not list items or screen searches
        assertEquals("OPEN_APP [settings]", said("open settings"));
        assertEquals("OPEN_APP [messages]", said("open messages"));
        assertEquals(false, VoiceCommand.parse("go to the airport").type.name().startsWith("SCREEN"));
    }

    @Test public void copyAndLook() {
        assertEquals("COPY_TEXT [link]", said("copy the link"));
        assertEquals("COPY_TEXT [ravi's number]", said("copy ravi's number"));
        assertEquals("COPY_TEXT [tracking number]", said("copy the tracking number"));
        assertEquals("TEXT_EDIT [copy]", said("copy that")); // the text box, as before
        assertEquals("SCREEN_LOOK []", said("what am i looking at"));
        assertEquals("SCREEN_LOOK []", said("what's in this picture"));
        assertEquals("SCREEN_LOOK []", said("describe my screen"));
        assertEquals("SCREEN_LOOK [which one is cheapest]", said("look at my screen and which one is cheapest"));
        assertEquals("READ_SCREEN []", said("read the screen")); // reading the text aloud, as before
    }

    @Test public void picksTheRightText() {
        List<String> shown = Arrays.asList("Ravi Kumar", "+91 98765 43210", "Visit https://shop.example.com/order/123 for details", "Mail us at help@shop.example.com", "Order total ₹499", "Your code is 482913");
        assertEquals("https://shop.example.com/order/123", ScreenControl.pickText(shown, "link"));
        assertEquals("+91 98765 43210", ScreenControl.pickText(shown, "ravi's number"));
        assertEquals("help@shop.example.com", ScreenControl.pickText(shown, "email address"));
        assertEquals("482913", ScreenControl.pickText(shown, "code"));
        assertEquals("Order total ₹499", ScreenControl.pickText(shown, "order total"));
        assertNull(ScreenControl.pickText(shown, "tracking id"));
        assertEquals("Call [number] or mail [email]", ScreenControl.maskForAi("Call 98765 43210 or mail ravi@x.com"));
    }
}
