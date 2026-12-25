package com.growthos.jarvis;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Button words that send, pay, buy, delete or call, on top of the English lists in AgentRules and ScreenSteps: Hindi
 * and Telugu in their own letters and in English letters, and the English money and wipe words both lists missed.
 * On a phone set to Telugu the Send button reads "పంపండి"; as an unknown word it was tapped without "Shall I, Boss?".
 * Like the English lists, this only ever adds a question.
 */
final class RiskWords {
    private RiskWords() { }

    /** Letters and vowel signs. The usual \b is unsure about Indian vowel signs, and phones and tests disagree on them. */
    private static final String LETTER = "[\\p{L}\\p{M}\\p{N}]";

    private static final Pattern ENGLISH = Pattern.compile("(?<!" + LETTER + ")(?:add (?:money|cash|funds?|balance)|top[ -]?up|withdraw(?:al)?|recharge|redeem|invest|sell|(?:place )?bid|auto ?-?pay|mandate"
            + "|(?:start|begin) (?:your |my |a )?(?:free )?trial|renew|upgrade|rent (?:for |from )?(?:₹|rs\\.?|inr|\\$) ?\\d[\\d.,]*|apply (?:now|for)|easy apply|register|sign up|create (?:an? )?(?:new )?account"
            + "|approve|authori[sz]e|unsubscribe|dial|wipe|empty (?:the )?(?:trash|bin|recycle bin)|clear (?:this )?(?:chats?|conversation|messages?|history|storage|call log|everything)"
            + "|leave (?:the |this )?(?:meeting|channel|community|server|chat)|exit (?:community|channel)|power off|shut ?down|reboot|restart (?:phone|device|now))(?!" + LETTER + ")"
            + "|^\\W*(?:₹|rs\\.?|inr|\\$|€|£) ?\\d[\\d.,]*\\W*$"); // a button that is only a price buys

    /** Hindi: words that may go on with any ending (भेजें, भेजो, भेजिए), then whole words and phrases. */
    private static final String HINDI = "(?:भेज|सेंड|अग्रेषित|फॉरवर्ड|फारवर्ड|हटा|मिटा|डिलीट|डिलिट|भुगतान|पेमेंट|पेमेन्ट|खरीद|ऑर्डर|आर्डर|रद्द|कैंसिल|कैंसल|पुष्टि|कन्फर्म|कंफर्म|सबमिट"
            + "|शेयर|साझा|प्रकाशित|रिप्लाई|बुकिंग|आरक्षित|अनुरोध|रिक्वेस्ट|सदस्यता|(?:अन)?सब्सक्राइब|(?:अन)?सब्स्क्राइब|डोनेट|ट्रांसफर|ट्रान्सफर|स्थानांतरित|लौटा|रिफंड|धनवापसी|रिटर्न"
            + "|(?:अन)?इंस्टॉल|(?:अन)?इंस्टाल|रीसेट|रिसेट|फॉर्मैट|फॉर्मेट|अवरोधित|शिकायत|अनफॉलो|अनफ्रेंड|जॉइन|ज्वाइन|स्वीकार|मंजूर|एक्सेप्ट|सहमत|लॉगआउट|लॉगिन|लॉगइन|पासवर्ड|संग्रह[िी]त|आर्काइव"
            + "|निष्क्रिय|डीएक्टिवेट|रिचार्ज|रीचार्ज|निकासी|निवेश|अपग्रेड|चेकआउट|रजिस्टर|रीबूट|शटडाउन)[\\p{L}\\p{M}]*"
            + "|कॉल|डायल|ब्लॉक|रिपोर्ट|पोस्ट|बुक|दान|चुकाएं|चुकाओ|चुकाने|निकालें|निकालो|प्रवेश करें|शट डाउन|(?:पावर|फोन) बंद करें|बेचें|बेचो|जुडें|जुडो|जमा करें|(?:जवाब|उत्तर|अनुमति|इजाजत) (?:दें|दो|दीजिए)|शामिल हों|वापस करें|धन वापसी|पे करें|(?:फोन|दान) (?:करें|करो)"
            + "|(?:लॉग|साइन) (?:इन|आउट|अप)|(?:पैसे|पैसा|राशि|रकम) (?:जोडें|डालें|निकालें|डालो|निकालो|वापस)|(?:ग्रुप|समूह|चैनल|मीटिंग) (?:को )?(?:से )?(?:बाहर )?(?:छोड|निकल)[\\p{L}\\p{M}]*"
            + "|(?:डेटा|चैट|इतिहास|हिस्ट्री|स्टोरेज|संदेश|मैसेज|सब|सभी|सब कुछ) (?:साफ|खाली) (?:करें|करो)|(?:ट्रैश|कचरा|बिन) खाली करें";

    /** Telugu, the same way (పంపు, పంపండి, పంపించు). */
    private static final String TELUGU = "(?:పంప|సెండ్|ఫార్వర్డ్|ఫార్వార్డ్|తొలగ|డిలీట్|తీసివే|తీసేయ|చెరిప|తుడిచి|చెల్లిం|పేమెంట్|కొనుగోలు|కొనుక్కో|కొనడ|కొనేం|ఆర్డర్|(?<!చర్య )(?<!చర్యను )రద్దు|క్యాన్సిల్|క్యాన్సల్|కాన్సిల్|నిర్ధార|ధృవీకర|ధ్రువీకర|కన్ఫర్మ్"
            + "|సమర్పి|సబ్మిట్|షేర్|భాగస్వామ్యం|పంచుకో|ప్రచురి|రిప్లై|ప్రత్యుత్తర|బుకింగ్|రిజర్వ్|అభ్యర్థ|అభ్యర్ధ|రిక్వెస్ట్|(?:అన్)?సబ్స్క్రైబ్|సభ్యత్వ|విరాళ|డొనేట్|బదిలీ|ట్రాన్స్ఫర్|రిటర్న్|వాపసు|రీఫండ్|రిఫండ్"
            + "|(?:అన్ ?)?ఇన్స్టాల్|రీసెట్|రిసెట్|ఫార్మాట్|నివేదిం|ఫిర్యాదు|అన్ఫాలో|అన్ఫ్రెండ్|జాయిన్|అంగీకరి|ఆమోది|యాక్సెప్ట్|అనుమతిం|అనుమతిస్|లాగిన్|లాగౌట్|లాగ్అవుట్|పాస్వర్డ్|ఆర్కైవ్|డీయాక్టివేట్|డియాక్టివేట్|నిష్క్రియ"
            + "|రీఛార్జ్|రీచార్జ్|రిఛార్జ్|విత్డ్రా|ఎరేజ్|నిరోధిం|రీబూట్|షట్డౌన్|ఉపసంహరి|పెట్టుబడి|అప్గ్రేడ్|చెక్అవుట్|చెకౌట్)[\\p{L}\\p{M}]*"
            + "|కాల్|డయల్|బ్లాక్|రిపోర్ట్|పోస్ట్|బుక్|కొను|కొనండి|అమ్ము|అమ్మండి|చేరు|చేరండి|(?:జవాబు|సమాధానం) (?:ఇవ్వు|ఇవ్వండి)|పే చేయి|పే చేయండి|పే చెయ్యండి|భర్తీ చే[\\p{L}\\p{M}]+|షట్ డౌన్|పవర్ ఆఫ్|(?:ఫోన్|కాల్|బుక్|పోస్ట్|బ్లాక్|రిపోర్ట్) చే[\\p{L}\\p{M}]+|ముందుకు (?:సాగ|వెళ్ల|కొనసాగ)[\\p{L}\\p{M}]*"
            + "|(?:లాగ్|సైన్) ?(?:ఇన్|అవుట్|ఔట్)|(?:డబ్బు|డబ్బులు|నగదు|మనీ) (?:జోడి|యాడ్|వేయ|తీయ|డ్రా)[\\p{L}\\p{M}]*|(?:గ్రూప్|గ్రూపు|సమూహం?)(?:ను)? ?(?:నుండి|నుంచి)? ?(?:నిష్క్రమి|వదిలి|వైదొల)[\\p{L}\\p{M}]*"
            + "|(?:డేటా|చాట్|చరిత్ర|స్టోరేజ్|సందేశాలు|అన్నీ|మొత్తం)(?:ను)? (?:క్లియర్|ఖాళీ) చే[\\p{L}\\p{M}]+|(?:ట్రాష్|బిన్)(?:ను)? ఖాళీ చే[\\p{L}\\p{M}]+";

    private static final Pattern INDIAN = Pattern.compile("(?<!" + LETTER + ")(?:" + HINDI + "|" + TELUGU + ")(?!" + LETTER + ")");

    /** The same words typed in English letters, as some Indian apps do ("Paise bhejein", "Pampandi"). */
    private static final Pattern LATIN = Pattern.compile("\\b(?:bhej(?:o|e|en|ein|iye|na| do| dijiye| dein)?|kh?ar(?:i|ee)d(?:o|e|en|ein|iye|na)|hata(?:o|ye|yen|yein|iye| do| dein)|mita(?:o|ye|yein|iye| do| dein)|bhugtan|radd (?:karo|kare|karen|karein)"
            + "|pushti|swee?kar|paise (?:dalo|dale|dalen|dalein|jodo|joden|jodein|nikalo|nikale|nikalen|nikalein)|jama (?:karo|karen|karein)"
            + "|pampu|pampandi|pampin?ch(?:u|andi)|pampiyandi|tholagin?ch(?:u|andi)|tolagin?ch(?:u|andi)|th?ee?se(?:yi|yyi|yandi|yyandi)|konandi|konugolu|konukko(?:ndi)?|chellin?ch(?:u|andi)|raddu|nirdh?arin?ch(?:u|andi)|samarpin?ch(?:u|andi)|ang[ie]e?karin?ch(?:u|andi))\\b");

    /** True when a button with these words can send, pay, buy, delete, call or can't be undone. */
    static boolean in(String label) {
        if (label == null || label.isEmpty()) return false;
        String t = plain(label);
        return ENGLISH.matcher(t).find() || LATIN.matcher(t).find() || indian(t) && INDIAN.matcher(t).find();
    }

    /**
     * What the check reads for an element on screen: its label, and when that has no English letters, the developer's
     * name for it too ("send", "delete chat"), which stays English on a phone set to Tamil, Kannada or any other language.
     */
    static String check(String label, CharSequence viewId) {
        if (label == null || label.isEmpty() || LATIN_LETTER.matcher(label).find()) return label == null ? "" : label;
        String id = IdLabel.from(viewId == null ? null : viewId.toString());
        return id.isEmpty() ? label : label + " (" + id + ")";
    }

    private static final Pattern LATIN_LETTER = Pattern.compile("[A-Za-z]");

    /** True for words with no English letters at all ("లైక్", "पसंद"): the English lists say nothing about them. */
    static boolean otherScript(String label) { return !LATIN_LETTER.matcher(label).find() && label.codePoints().anyMatch(Character::isLetter); }

    private static final Pattern MESSAGE_BOX = Pattern.compile("(?i)\\b(?:messages?|sms|chat|comment|reply|post|tweet|caption|status|what'?s (?:happening|on your mind)|(?:say|write) something)\\b"
            + "|मैसेज|संदेश|कमेंट|टिप्पणी|जवाब|మెసేజ్|సందేశ|కామెంట్|వ్యాఖ్య|జవాబు|ప్రత్యుత్తర");
    private static final Pattern SEARCH_BOX = Pattern.compile("(?i)\\b(?:search|find|ask)\\b|खोज|सर्च|వెతు|శోధ|సెర్చ్");

    /** True for a chat, comment or reply box (its hint and names): there the Enter key can send what was typed. */
    static boolean sendsOnEnter(String box) { String t = plain(box); return MESSAGE_BOX.matcher(t).find() && !SEARCH_BOX.matcher(t).find(); }

    /** One spelling for each word: joined vowel signs, and no dots or invisible joiners that apps write or leave out. */
    static String plain(String label) {
        String t = label.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (!indian(t)) return t;
        return Normalizer.normalize(t, Normalizer.Form.NFC).replaceAll("[\\u093C\\u200C\\u200D]", "").replace('\u0901', '\u0902');
    }

    private static boolean indian(String t) {
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '\u0900' && c <= '\u097F' || c >= '\u0C00' && c <= '\u0C7F') return true;
        }
        return false;
    }
}
