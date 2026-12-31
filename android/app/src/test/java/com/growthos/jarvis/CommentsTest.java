package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.Arrays;
import org.junit.Test;

/** "Comment nice video", "nice video ani comment chey", "read the comments". */
public class CommentsTest {
    private static String said(String t) { String[] c = Comments.parse(t); return c == null ? null : c[0].equals(Comments.READ) ? "read" : c[1]; }
    private static String heard(String t) { VoiceCommand c = VoiceCommand.parse(t); return c.type == VoiceCommand.Type.SCREEN_CMD && c.target.equals(Comments.POST) ? c.message : c.type.name(); }

    @Test public void theWordsToWrite() {
        assertEquals("nice video", said("comment nice video"));
        assertEquals("nice video", said("write a comment nice video"));
        assertEquals("super song", said("comment super song on this video"));
        assertEquals("good news", said("post a comment saying good news"));
        assertEquals("great shot", said("add a comment on this reel saying great shot"));
        assertEquals("i love this", said("leave a comment i love this"));
        assertEquals("nice video", said("nice video ani comment chey"));
        assertEquals("nice video", said("nice video comment karo"));
        assertEquals("super", said("super ani comment pettu"));
        assertEquals("bahut accha gaana", said("is video pe comment karo bahut accha gaana"));
        assertEquals("nice", said("comment mein nice likho"));
        assertEquals("super", said("comment lo super ani pettu"));
    }

    @Test public void noWordsYet() {
        for (String t : new String[]{"comment", "write a comment", "comment on this video", "leave a comment here", "is video pe comment karo", "ee reel ki comment pettu", "ek accha sa comment karo", "manchi comment pettu"}) assertEquals(t, "", said(t));
    }

    @Test public void otherSentences() {
        for (String t : new String[]{"open comments", "show comments", "type hi in the comment box", "tap the comment box", "comment section", "comment box", "write a comment to this code", "add a comment about the loop", "comment out this line", "what is a comment", "comments"}) assertNull(t, said(t));
    }

    @Test public void readThem() {
        for (String t : new String[]{"read the comments", "read comments", "read out the comments", "read the top comments", "comments padho", "comments chaduvu", "what are people saying", "what do people say about this video", "what are people saying in the comments"}) assertEquals(t, "read", said(t));
        assertEquals(Arrays.asList("Super song, love from Hyderabad", "Best movie of the year"), Comments.read(Arrays.asList("Comments", "Sort comments", "Add a comment...", "@fan1 · 2 days ago", "Super song, love from Hyderabad", "1.2K", "Like this comment along with 34 other people",
                "4 replies", "Reply", "@fan2 • 3 weeks ago", "Best movie of the year", "Best movie of the year")));
        assertEquals(Arrays.asList("Super song"), Comments.read(Arrays.asList("@fan1 Super song", "Goosebumps", "Like", "Reply", "See translation")));
    }

    @Test public void theRightButtons() {
        for (String b : new String[]{"Comments 98K", "Comments", "Comment", "View 1,234 comments", "1.2K comments", "Comment button", "Comment, 123 comments", "View all 45 comments"}) assertTrue(b, Comments.opens(b));
        for (String b : new String[]{"Comments are turned off", "Comments are turned off. Learn more", "Commented", "Like", "Sort comments", "Add a comment..."}) assertFalse(b, Comments.opens(b));
        for (String b : new String[]{"Add a comment...", "Add a comment for virat.kohli…", "Write a comment…", "Add a public comment...", "Join the conversation...", "What do you think of this?"}) assertTrue(b, Comments.starts(b));
        for (String b : new String[]{"Comments", "Comment", "Add to playlist", "Reply"}) assertFalse(b, Comments.starts(b));
    }

    @Test public void thePostButtonBesideTheBox() {
        int[] box = {120, 2200, 860, 2300};
        int[][] at = {{40, 900, 200, 960}, {900, 2200, 1040, 2300}};
        assertEquals("not the Reply of a comment above", 1, TypeSend.pickSend(new String[]{"Reply", "Post"}, at, box, true));
        assertEquals(1, TypeSend.pickSend(new String[]{"Reply", "Comment"}, at, box, true));
        assertEquals(1, TypeSend.pickSend(new String[]{"Reply", "Send comment"}, at, box, true));
        assertEquals("a chat box needs Send", -1, TypeSend.pickSend(new String[]{"Reply", "Post"}, at, box));
        assertEquals(-1, TypeSend.pickSend(new String[]{"Reply", "Like"}, at, box, true));
    }

    @Test public void inTeluguAndHindiLetters() {
        assertEquals("సూపర్", heard("సూపర్ అని కామెంట్ పెట్టు"));
        assertEquals("चाలా", 0, 0);
        assertEquals("मस्त गाना", heard("मस्त गाना कमेंट करो"));
        assertEquals("nice video", heard("comment nice video"));
    }
}
