package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which words are a question about the world, and which are a job for the phone. */
public class QuestionsTest {
    private static void all(String list, boolean talking, boolean want) {
        StringBuilder wrong = new StringBuilder();
        for (String q : KnowledgeLists.read(list)) if (Questions.general(q, talking) != want) wrong.append("\n  ").append(q);
        assertEquals((want ? "not taken for a question:" : "taken for a question:") + wrong, 0, wrong.length());
    }

    @Test public void questionsAboutTheWorld() { all("questions.txt", false, true); }

    @Test public void jobsForThePhoneAndTheOwnersOwnThings() { all("not-questions.txt", false, false); }

    @Test public void aTalkGoesOn() { all("talk-goes-on.txt", true, true); }

    @Test public void aJobRightAfterAnAnswerStaysAJob() { all("talk-new-job.txt", true, false); }

    @Test public void nothingIsNoQuestion() {
        assertFalse(Questions.general("", true));
        assertFalse(Questions.general(null, true));
        StringBuilder long61 = new StringBuilder("what");
        for (int i = 0; i < 60; i++) long61.append(" word");
        assertFalse(Questions.general(long61.toString(), false));
    }

    /** "How old is he": the AI knows who is meant, a search with these words doesn't. */
    @Test public void pointsBack() {
        for (String t : new String[]{"how old is he", "and his wife", "what about pakistan", "what is its capital", "when was she born", "why", "tell me more", "how many goals did he score"}) assertTrue(t, Questions.points(t));
        for (String t : new String[]{"how old is virat kohli", "is it safe to drink tap water in india", "who won the ipl this year", "is there life on mars", "why is the sky blue"}) assertFalse(t, Questions.points(t));
    }

    @Test public void whatNeedsTodaysFacts() {
        for (String t : new String[]{"who won the match yesterday", "gold rate today", "who is the prime minister of india", "what is the latest news about isro", "what's happening in the world", "petrol price in hyderabad", "is pushpa 3 released",
                "how old is shah rukh khan", "who won the 2026 world cup", "best phone under 20000", "who is the ceo of google"}) assertEquals(t, Questions.NEEDED, Questions.fresh(t));
        for (String t : new String[]{"who is virat kohli", "tell me about isro", "virat kohli net worth", "rrr director"}) assertTrue(t, Questions.fresh(t) != Questions.NO);
        for (String t : new String[]{"who invented the telephone", "why is the sky blue", "what is photosynthesis", "write a poem about rain", "how to make tea", "tell me a story", "what is the capital of france", "who are you"}) assertEquals(t, Questions.NO, Questions.fresh(t));
        for (String t : new String[]{"what day is today special", "is today a special day"}) assertTrue(t, Questions.asksNumber(t, "what is special about today"));
        assertFalse("the page itself was asked for", Questions.asksNumber("google what is special about today", "what is special about today"));
        assertFalse(Questions.asksNumber("check pnr status", "pnr status"));
        assertEquals("a score that is no match's", Questions.NO, Questions.fresh("how to check cibil score"));
        // in other languages the AI names the search words
        assertEquals(Questions.NO, Questions.fresh("telangana cm evaru"));
        assertEquals(Questions.NO, Questions.fresh("भारत की राजधानी क्या है"));
    }

    /** Only search words leave the phone for the news and Wikipedia, never a letter or the owner's own day. The AI still asks for a look-up when it needs one. */
    @Test public void privateWordsAndLongTextsAreNotSearchedFor() {
        for (String t : new String[]{"write a leave letter to my teacher because i have fever today", "i have a headache now what should i do", "translate i am not coming today into telugu", "my wife is angry with me now what should i do",
                "our daughter is sick today", "write a poem about today's sunset", "should i buy gold now", "can we win the case against ramesh", "how much gold can we buy now"}) assertEquals(t, Questions.NO, Questions.fresh(t));
        for (String t : new String[]{"who is our prime minister now", "i want to know the gold rate today", "can you tell me who won the match yesterday", "give me the latest news about isro", "did we win yesterday", "will we win the match tomorrow"}) assertEquals(t, Questions.NEEDED, Questions.fresh(t));
        StringBuilder letter = new StringBuilder("What do you think of this? Dear Ravi, today the president of the club resigned.");
        for (int i = 0; i < 12; i++) letter.append(" The latest results came in now.");
        assertEquals(Questions.NO, Questions.fresh(letter.toString()));
        assertTrue(LookUp.noPage(letter.toString()));
        assertEquals(Questions.NO, Questions.fresh(null));
    }

    @Test public void otherLanguages() {
        for (String t : new String[]{"india capital enti", "taj mahal kahan hai", "భారత ప్రధాన మంత్రి ఎవరు", "भारत की राजधानी क्या है"}) assertTrue(t, Questions.local(t));
        for (String t : new String[]{"what is the capital of india", "", null}) assertFalse(Questions.local(t));
    }

    @Test public void aNumberIsSaidAPageIsOpened() {
        assertTrue(Questions.asksNumber("gold rate today", "gold rate today"));
        assertTrue(Questions.asksNumber("what is the cricket score", "cricket score"));
        assertTrue(Questions.asksNumber("aaj ka gold rate", "gold rate today"));
        assertFalse("wants the page", Questions.asksNumber("search gold rate on google", "gold rate"));
        assertFalse("and does something with it", Questions.asksNumber("what is the gold rate and send it to ravi", "gold rate"));
        assertFalse(Questions.asksNumber("gold rate today", null));
        assertFalse(Questions.asksNumber("next long weekend", "next long weekend"));
    }
}
