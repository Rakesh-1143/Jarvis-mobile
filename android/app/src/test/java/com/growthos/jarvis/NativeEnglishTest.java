package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** English commands that a speech service wrote in Telugu or Hindi letters must work like the English ones. */
public class NativeEnglishTest {

    private static String job(String said) {
        VoiceCommand c = VoiceCommand.parse(said);
        return (c.type + " " + c.target + " " + c.message).trim();
    }

    /** Each sentence does what its English does. */
    private static void same(String english, String... written) {
        for (String w : written) assertEquals(w, job(english), job(w));
    }

    @Test public void switchesAndSound() {
        same("turn on the torch", "టర్న్ ఆన్ ద టార్చ్", "టర్న్ ఆన్ ది టార్చ్", "टर्न ऑन द टॉर्च", "Turn on the టార్చ్");
        same("turn off wifi", "టర్న్ ఆఫ్ వైఫై", "टर्न ऑफ वाईफाई");
        same("please turn on bluetooth", "ప్లీజ్ టర్న్ ఆన్ బ్లూటూత్", "प्लीज़ टर्न ऑन ब्लूटूथ");
        same("volume up", "వాల్యూమ్ అప్", "वॉल्यूम अप");
        same("turn the volume down", "టర్న్ ద వాల్యూమ్ డౌన్", "टर्न द वॉल्यूम डाउन");
        same("increase brightness", "ఇంక్రీజ్ బ్రైట్‌నెస్", "इंक्रीज़ ब्राइटनेस");
    }

    @Test public void clockAndWeather() {
        same("what is the time", "వాట్ ఈజ్ ద టైమ్", "व्हाट इज़ द टाइम");
        same("what's the weather today", "వాట్స్ ద వెదర్ టుడే", "व्हाट्स द वेदर टुडे");
        same("set alarm for 6 am", "సెట్ అలారం ఫర్ సిక్స్ ఏ ఎం", "సెట్ అలారం ఫర్ 6 ఏఎం", "सेट अलार्म फॉर सिक्स एएम", "सेट अलार्म फ़ॉर 6 ए एम");
        same("wake me up at 6", "వేక్ మీ అప్ ఎట్ సిక్స్", "वेक मी अप एट सिक्स");
        same("set a timer for 5 minutes", "సెట్ ఏ టైమర్ ఫర్ ఫైవ్ మినిట్స్", "सेट ए टाइमर फॉर फाइव मिनट्स");
        same("set a timer for 2 minutes", "సెట్ ఏ టైమర్ ఫర్ టూ మినిట్స్", "सेट अ टाइमर फॉर टू मिनट्स");
        same("set alarm for 2 pm", "సెట్ అలారం ఫర్ టూ పీఎం");
    }

    @Test public void appsAndScreen() {
        same("open instagram", "ఓపెన్ ఇన్‌స్టాగ్రామ్", "ओपन इंस्टाग्राम");
        same("scroll down", "స్క్రోల్ డౌన్", "स्क्रॉल डाउन");
        same("take a screenshot", "టేక్ ఏ స్క్రీన్‌షాట్", "टेक अ स्क्रीनशॉट");
        same("lock the phone", "లాక్ ద ఫోన్", "लॉक द फोन");
        same("close all apps", "క్లోజ్ ఆల్ యాప్స్", "क्लोज ऑल ऐप्स");
        same("delete all my notes", "డిలీట్ ఆల్ మై నోట్స్", "डिलीट ऑल माय नोट्स");
        same("tell me a joke", "టెల్ మీ ఏ జోక్", "टेल मी अ जोक");
        same("stop the music", "స్టాప్ ద మ్యూజిక్", "स्टॉप द म्यूजिक");
    }

    /** A message keeps the script the owner said it in; only the command around it is read in Latin letters. */
    @Test public void aMessageKeepsItsOwnWords() {
        VoiceCommand c = VoiceCommand.parse("సెండ్ హాయ్ టు రవి ఆన్ వాట్సాప్");
        assertEquals(VoiceCommand.Type.SEND_MESSAGE, c.type);
        assertEquals("ravi", c.target);
        assertEquals("హాయ్", c.message);
        c = VoiceCommand.parse("रिमाइंड मी टू ड्रिंक वॉटर एट फाइव पीएम");
        assertEquals(VoiceCommand.Type.REMINDER, c.type);
        assertEquals("ड्रिंक वॉटर", c.message);
    }

    /** In Telugu and Hindi word order the short words keep their own meaning ("మీ" is "your", "ఏ" is "which"). */
    @Test public void teluguAndHindiSentencesAreNotReadAsEnglish() {
        assertEquals("mi peru enti", TeluguScript.latin("మీ పేరు ఏంటి"));
        assertEquals("e pata kavali", TeluguScript.latin("ఏ పాట కావాలి"));
        assertEquals("call cheyyi mi amma ki", TeluguScript.latin("కాల్ చెయ్యి మీ అమ్మ కి"));
        assertEquals("wifi on cheyyi", TeluguScript.latin("వైఫై ఆన్ చెయ్యి"));
        assertEquals("tell me a joke", TeluguScript.latin("టెల్ మీ ఏ జోక్"));
        assertEquals("bas karo", HindiScript.latin("बस करो"));
        assertEquals("set the alarm for eight", HindiScript.latin("सेट द अलार्म फॉर एट"));
    }

    @Test public void answersInNativeLetters() {
        for (String yes : new String[]{"हाँ", "हां", "हाँ भेज दो", "जी हाँ", "जी हां", "जी", "ठीक है", "कर दो", "भेज दो", "भेजो", "बिल्कुल", "ओके", "यस", "అవును", "అవును పంపు", "సరే", "చెయ్యి", "చేయి",
                "పంపు", "పంపండి", "సరే, పంపించు.", "యెస్", "ఓకే", "యెస్ సెండ్ ఇట్", "సెండ్ చెయ్యి", "పంపించండి", "అవునండి", "अच्छा", "send karo"}) assertEquals(yes, AnswerYesNo.Answer.YES, AnswerYesNo.read(yes));
        for (String no : new String[]{"नहीं", "नही", "ना", "मत करो", "मत भेजो", "रहने दो", "छोड़ो", "छोड़ दो", "नो", "వద్దు", "వద్దు వద్దు", "వద్దులే", "పంపకు", "లేదు", "కాదు", "ఆగు", "నో", "nahi mat karo", "vaddu vaddu"})
            assertEquals(no, AnswerYesNo.Answer.NO, AnswerYesNo.read(no));
        for (String unclear : new String[]{"हाहा", "కాల్ అమ్మ", "आवाज़"}) assertEquals(unclear, AnswerYesNo.Answer.UNCLEAR, AnswerYesNo.read(unclear));
    }
}
