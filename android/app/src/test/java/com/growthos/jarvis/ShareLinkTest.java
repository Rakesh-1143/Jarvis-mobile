package com.growthos.jarvis;

import static org.junit.Assert.*;

import org.junit.Test;

/** "Share this video with Ravi" sends its link where the app has one; "send this photo", "send this screen" still a picture. */
public class ShareLinkTest {
    private static final String YOUTUBE = "com.google.android.youtube", INSTAGRAM = "com.instagram.android", CHROME = "com.android.chrome", WHATSAPP = "com.whatsapp";

    private static String p(String said) { VoiceCommand c = VoiceCommand.parse(said); return c.type + "|" + c.target; }

    @Test public void theLinkGoesWhereTheAppHasOne() {
        assertEquals("video", ShareLink.thing("share this with ravi", YOUTUBE));
        assertEquals("song", ShareLink.thing("share this song with ravi", YOUTUBE));
        assertEquals("reel", ShareLink.thing("send this reel to amma", INSTAGRAM));
        assertEquals("post", ShareLink.thing("send this to amma", INSTAGRAM));
        assertEquals("page", ShareLink.thing("send this link to ravi", CHROME));
        assertEquals("page", ShareLink.thing("send this page to ravi", CHROME));
        assertEquals("video", ShareLink.thing("ఈ వీడియో రవికి పంపు", YOUTUBE));
        assertEquals("product", ShareLink.thing("send this to amma", "com.flipkart.android"));
    }

    @Test public void aPictureStaysAPicture() {
        assertNull(ShareLink.thing("send this screen to ravi", YOUTUBE));
        assertNull(ShareLink.thing("send a screenshot to ravi", YOUTUBE));
        assertNull(ShareLink.thing("send this photo to ravi", INSTAGRAM));
        assertNull("a chat has no link", ShareLink.thing("send this to ravi", WHATSAPP));
        assertNull(ShareLink.thing("send this to ravi", null));
    }

    @Test public void theRightButtons() {
        for (String b : new String[]{"Share", "Share this video", "Share…", "Share button", "Share. 1,204 shares", "Share this product with friends"}) assertTrue(b, ShareLink.shares(b, YOUTUBE));
        for (String b : new String[]{"Share your thoughts", "Share location", "Shared album", "Send", "Like", "Screen share", "Share now with followers", ""}) assertFalse(b, ShareLink.shares(b, YOUTUBE));
        assertTrue("Instagram's paper plane", ShareLink.shares("Send post", INSTAGRAM));
        for (String b : new String[]{"Copy link", "Copy Link", "Copy link to post", "Copy URL"}) assertTrue(b, ShareLink.copies(b));
        for (String b : new String[]{"Copy", "Copy text", "Copyright", "Link"}) assertFalse(b, ShareLink.copies(b));
    }

    @Test public void howItIsSaid() {
        for (String t : new String[]{"send this reel to ravi", "share this song with ravi", "share this with ravi", "isko ravi ko bhejo", "ye ravi ko share karo", "ye video ravi ko bhej do", "idi ravi ki share chey", "ee video ravi ki pampinchu",
                "ఈ వీడియో రవికి పంపు", "ये वीडियो रवि को भेजो"}) assertEquals(t, "SHARE_SCREEN|ravi", p(t));
        for (String t : new String[]{"send this link to ravi", "ee link ravi ki pampinchu", "ye link ravi ko bhejo", "ఈ లింక్ రవికి పంపు"}) assertEquals(t, "SHARE_LINK|ravi", p(t));
        assertEquals("SCREEN_CMD|share:whatsapp", p("share this on whatsapp"));
        assertEquals("SCREEN_CMD|share:instagram", p("share this video on instagram"));
        assertEquals("COPY_TEXT|link", p("copy the link"));
        assertEquals("no money", "MONEY", VoiceCommand.parse("send 500 rupees to ravi").type.name());
        assertNotEquals("SHARE_SCREEN", VoiceCommand.parse("ye paise ravi ko bhejo").type.name());
        assertEquals("the words are a message", "SEND_MESSAGE", VoiceCommand.parse("send this is great to ravi").type.name());
    }
}
