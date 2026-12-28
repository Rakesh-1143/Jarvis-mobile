package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** "Opposite of hot", "another word for happy", "past tense of go", "plural of mouse". */
public class WordFactsTest {
    @Test public void opposites() {
        assertEquals("The opposite of hot is cold.", WordFacts.answer("opposite of hot"));
        assertEquals("The opposite of cold is hot.", WordFacts.answer("what is the opposite of cold?"));
        assertEquals("The opposite of day is night.", WordFacts.answer("day ka opposite kya hai"));
        assertEquals("The opposite of big is small.", WordFacts.answer("big opposite word"));
        assertEquals("The opposite of brave is cowardly.", WordFacts.answer("antonym of brave"));
        // two meanings, so both are said
        assertEquals("The opposite of right is wrong, and for a side left.", WordFacts.answer("opposite of right"));
        assertEquals("The opposite of old is new, and for people young.", WordFacts.answer("opposite of old"));
    }

    @Test public void otherWords() {
        assertEquals("Other words for happy are glad, cheerful and joyful.", WordFacts.answer("synonym of happy"));
        assertEquals("Other words for happy are glad, cheerful and joyful.", WordFacts.answer("another word for happy"));
        assertEquals("Another word for doctor is physician.", WordFacts.answer("what is another word for doctor"));
    }

    @Test public void pastTense() {
        assertEquals("The past tense of go is went. After have, say gone: have gone.", WordFacts.answer("past tense of go"));
        assertEquals("The past tense of buy is bought. It is the same after have: have bought.", WordFacts.answer("what is the past tense of buy"));
        assertEquals("The past tense of play is played. It is the same after have: have played.", WordFacts.answer("past tense of play"));
        assertEquals("The past tense of carry is carried. It is the same after have: have carried.", WordFacts.answer("past tense of carry"));
        assertEquals("The past tense of eat is ate. After have, say eaten: have eaten.", WordFacts.answer("second form of eat"));
    }

    @Test public void oneAndMany() {
        assertEquals("The plural of mouse is mice.", WordFacts.answer("plural of mouse"));
        assertEquals("The plural of box is boxes.", WordFacts.answer("what is the plural of box"));
        assertEquals("The plural of baby is babies.", WordFacts.answer("plural of baby"));
        assertEquals("The plural of sheep is also sheep.", WordFacts.answer("plural of sheep"));
        assertEquals("The singular of children is child.", WordFacts.answer("singular of children"));
        assertEquals("Children is already the plural of child.", WordFacts.answer("plural of children"));
        assertEquals("There is no plural of water. You count it with other words, like a glass, a piece or a bit of it.", WordFacts.answer("plural of water"));
    }

    /** Nothing is made up for a word that isn't in the lists, and nothing is taken for such a question that isn't one. */
    @Test public void unknownWordsGetNoAnswer() {
        for (String t : new String[]{"opposite of banana", "opposite of ravi", "past tense of whatsapp", "plural of aquarium", "synonym of zebra", "another word", "the shop opposite the bank",
                "open the past papers", "show me similar photos", "what happened in the past", "opposite", "call the other number", "", null}) assertNull(t, WordFacts.answer(t));
    }
}
