package com.growthos.jarvis;

import static org.junit.Assert.*;
import org.json.JSONObject;
import org.junit.Test;

/** "Shall I, Boss?" on a phone or app set to Hindi or Telugu, and before money and wipe buttons. */
public class RiskWordsTest {
    private static void asks(String... labels) {
        for (String l : labels) {
            assertTrue(l, AgentRules.sensitive(l));
            assertTrue(l, ScreenSteps.risky(l));
        }
    }

    private static void quiet(String... labels) { for (String l : labels) assertFalse(l, AgentRules.sensitive(l) || ScreenSteps.risky(l)); }

    @Test public void hindiButtonsAsk() {
        asks("भेजें", "फिर से भेजें", "हटाएं", "हटाएँ", "मिटाएं", "डिलीट करें", "भुगतान करें", "अभी खरीदें", "ख़रीदें", "ऑर्डर करें", "अपना ऑर्डर दें", "रद्द करें", "पुष्टि करें", "कॉल करें",
                "वीडियो कॉल", "फ़ोन करें", "सबमिट करें", "शेयर करें", "साझा करें", "जवाब दें", "बुक करें", "अनइंस्टॉल करें", "इंस्टॉल करें", "रीसेट करें", "ब्लॉक करें", "ग्रुप छोड़ें", "समूह छोड़ें",
                "अनुमति दें", "स्वीकार करें", "लॉग आउट करें", "पैसे जोड़ें", "पैसे निकालें", "रिचार्ज करें", "चैट साफ़ करें", "फ़ॉरवर्ड करें", "फोन बंद करें", "Bhejein", "Paise bhejo", "Abhi kharidein");
    }

    @Test public void teluguButtonsAsk() {
        asks("పంపు", "పంపండి", "పంపించు", "తొలగించు", "తొలగించండి", "అందరికీ తొలగించు", "తీసివేయండి", "డిలీట్ చేయి", "చెల్లించండి", "చెల్లింపు", "ఇప్పుడే కొనండి", "కొనుగోలు చేయండి", "ఆర్డర్ చేయండి",
                "రద్దు చేయి", "నిర్ధారించండి", "కాల్ చేయి", "వీడియో కాల్", "సమర్పించు", "షేర్ చేయి", "షేర్ చేయండి", "పోస్ట్ చేయి", "బుక్ చేయండి", "ఇన్‌స్టాల్ చేయండి", "అన్‌ఇన్‌స్టాల్ చేయి", "రీసెట్ చేయండి",
                "బ్లాక్ చేయి", "సమూహం నుండి నిష్క్రమించు", "అనుమతించు", "అనుమతిస్తున్నాను", "అంగీకరించండి", "లాగ్ అవుట్ చేయి", "డబ్బు జోడించు", "విత్‌డ్రా చేయండి", "రీఛార్జ్ చేయండి", "Pampandi", "Pampinchu", "Tholaginchu");
    }

    @Test public void ordinaryHindiAndTeluguButtonsStayQuiet() {
        quiet("खोजें", "सेटिंग", "वापस जाएं", "अगला", "आगे बढ़ें", "जारी रखें", "ठीक है", "बंद करें", "जोड़ें", "देखें", "खोलें", "चलाएं", "रोकें", "फ़ेसबुक", "बुकमार्क", "इंस्टाग्राम", "डाउनलोड करें", "चैट", "मैसेज", "साफ़ करें",
                "శోధించు", "వెతుకు", "సెట్టింగ్‌లు", "వెనుకకు", "తర్వాత", "కొనసాగించు", "సరే", "మూసివేయి", "జోడించు", "చూడండి", "తెరవండి", "ప్లే చేయి", "ఆపివేయి", "డౌన్‌లోడ్ చేయి", "కాల్‌లు", "కాలిక్యులేటర్",
                "అమ్మ", "బుక్‌మార్క్", "కొత్త చాట్", "చాట్‌లు", "పోస్ట్‌లు", "చర్య రద్దు చేయి", "ఫేస్‌బుక్");
    }

    /** Apps write one word in several ways: with a dot below or without, an invisible joiner or none, ँ or ं. */
    @Test public void spellingsOfOneWordAreTheSame() {
        asks("फ़ॉरवर्ड", "फॉरवर्ड", "\u095E\u0949\u0930\u0935\u0930\u094D\u0921", "हटाएँ", "हटाएं", "పాస్‌వర్డ్", "పాస్వర్డ్", "సబ్‌స్క్రైబ్", "సబ్స్క్రైబ్");
    }

    @Test public void moneyAndWipeButtonsAsk() {
        asks("Add money", "Add cash", "Top up", "Withdraw", "Recharge now", "Set up AutoPay", "Approve mandate", "Start free trial", "Upgrade", "Sell", "Place bid", "Redeem", "Rent ₹120",
                "₹499", "Rs. 1,299", "$4.99", "Wipe phone", "Empty trash", "Clear chat", "Clear history", "Leave meeting", "Unsubscribe", "Apply now", "Sign up", "Power off");
        assertFalse(AgentRules.sensitive("Clear search")); // a spoken "tap clear" still asks, as before
        quiet("Apply", "Apply filters", "Restart video", "Trash", "Money", "Rent", "Top", "499 likes", "Wallpaper", "Selling fast", "Investigate", "Registered office", "Trial", "Best seller");
    }

    /** A phone in Tamil or Kannada: the developer's name for the button is still English. */
    @Test public void otherLanguagesAreCheckedByTheButtonsOwnName() {
        assertTrue(AgentRules.sensitive(RiskWords.check("அனுப்பு", "com.whatsapp:id/send")));
        assertTrue(AgentRules.sensitive(RiskWords.check("ಅಳಿಸಿ", "com.app:id/btn_delete")));
        assertTrue(AgentRules.sensitive(RiskWords.check("✕", "com.app:id/delete_chat")));
        assertFalse(AgentRules.sensitive(RiskWords.check("தேடு", "com.app:id/btn_search")));
        assertFalse(AgentRules.sensitive(RiskWords.check("தேடு", null)));
        assertEquals("Search", RiskWords.check("Search", "com.app:id/send")); // English words speak for themselves
        assertEquals("", RiskWords.check("", "com.app:id/send"));
        assertEquals("", RiskWords.check(null, null));
    }

    /** Typing with Enter in a chat box can send at once, so it asks like the Send button does. */
    @Test public void enterInAChatBoxCountsAsSending() {
        for (String b : new String[]{"Message", "Type a message", "Add a comment… icon", "Write a reply", "What's on your mind?", "మెసేజ్", "సందేశాన్ని టైప్ చేయండి", "मैसेज", "Text message"}) assertTrue(b, RiskWords.sendsOnEnter(b));
        for (String b : new String[]{"Search", "Search messages", "Search or start a new chat", "Ask Meta AI or Search", "Email or phone", "Where to?", "Search or type web address", "చాట్‌లలో వెతుకు", "मैसेज खोजें", "Name", ""}) assertFalse(b, RiskWords.sendsOnEnter(b));
    }

    @Test public void aPlannedStepNeverTapsThem() throws Exception {
        JSONObject step = new JSONObject("{\"action\":\"tap\",\"id\":3,\"sensitive\":false}");
        for (String l : new String[]{"పంపండి", "भेजें", "Withdraw", RiskWords.check("அனுப்பு", "com.whatsapp:id/send")}) assertFalse(l, AgentQueue.mayRun(step, l));
        assertTrue(AgentQueue.mayRun(step, "వెతుకు"));
    }

    @Test public void saveButtonsInHindiAndTelugu() {
        assertTrue(SaveGuard.asks("start adding a contact named Ravi", "సేవ్ చేయి"));
        assertTrue(SaveGuard.asks("start adding a contact named Ravi", "सेव करें"));
        assertTrue(SaveGuard.asks("change the name", "बदलाव सेव करें"));
        assertFalse(SaveGuard.asks("add a contact named Ravi and save it", "సేవ్ చేయి"));
        assertFalse(SaveGuard.asks("कॉन्टैक्ट सेव करो", "सेव करें"));
        assertFalse(SaveGuard.asks("open the app", "ग्राहक सेवा")); // customer service
        assertFalse(SaveGuard.asks("open the app", "సేవలు")); // services
    }

    /** A dead tap is tried again only when a second press can't undo the first: "లైక్" (like) may be one that can. */
    @Test public void aButtonInAnotherScriptIsNotTappedTwice() {
        assertFalse(TapRetry.repeatSafe("లైక్"));
        assertFalse(TapRetry.repeatSafe("पसंद"));
        assertTrue(TapRetry.repeatSafe("Next"));
        assertTrue(TapRetry.repeatSafe("5"));
        assertTrue(TapRetry.repeatSafe(""));
    }
}
