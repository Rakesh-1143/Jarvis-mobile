package com.growthos.jarvis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Whether words heard without "Hey Jarvis" sound like a request. While the microphone stays open after a command it also
 * hears people, the TV and the video itself. A short phrase that no rule of Jarvis knows ("go previous", "one more",
 * "peeche jao") goes to the online AI only when one of its words is something people ask a phone to do; "yeah okay" and "ha ha"
 * never do, because every question uses up one of the few free AI requests. The AI can still say that it wasn't meant.
 * English, Hindi and Telugu, in Latin letters and in their own. Plain Java (RequestWordsTest).
 */
final class RequestWords {
    private RequestWords() { }

    private static Set<String> set(String words) { return new HashSet<>(Arrays.asList(words.split(" "))); }

    /** What a phone is asked to do, where to, and with what. */
    private static final Set<String> DO = set("swipe scroll slide flick drag pull push move jump skip go back backward backwards previous prev last next forward another again more less up down left right top bottom"
            + " open close shut show hide start begin stop pause resume play replay rewind restart repeat continue tap click press hold touch hit select choose pick use"
            + " like unlike dislike heart follow unfollow subscribe unsubscribe comment reply share send save download upload delete remove clear edit copy paste cut undo redo type write search find read"
            + " call dial message text mute unmute louder quieter volume sound bright brighter dim turn switch enable disable set change make add check refresh reload update record capture screenshot translate cancel"
            + " accept allow deny reject answer decline rotate zoom fullscreen minimise minimize maximise maximize bigger smaller enlarge shrink expand collapse faster slower"
            + " caption captions subtitle subtitles speed quality settings menu comments profile story stories status reel reels short shorts video videos song songs photo photos page tab chat notification notifications"
            + " wifi bluetooth torch flashlight alarm timer reminder note"
            // Hindi
            + " karo kardo karna chalao chala chalu band kholo khol dikhao dikha bajao baja sunao suna rok roko ruko wapas vapas peeche piche aage agla agli agle pichla pichli pichle upar neeche niche hatao hata mitao mita"
            + " likho padho bhejo bhej lagao badhao kam zyada phir dobara jao dabao bulao"
            // Telugu
            + " cheyyi chey cheyi cheyandi chesey choopinchu chupinchu chupi petti pettu petu aapu apu aapey teruvu teruvandi moosey muyyi venakki venaku mundu munduku tarvata taruvatha tarwata paiki kindaki kindiki malli inka inko"
            + " penchu tagginchu chaduvu pampu veyyi teeyi teesey nokku vellu"
            + " करो कर चलाओ चला चालू बंद खोलो दिखाओ बजाओ सुनाओ रोको वापस पीछे आगे अगला अगली पिछला पिछली ऊपर नीचे हटाओ मिटाओ लिखो पढ़ो भेजो लगाओ बढ़ाओ कम ज्यादा फिर दोबारा जाओ दबाओ"
            + " చెయ్యి చెయ్ చేయి చేయండి చూపించు పెట్టు ఆపు తెరువు మూసేయ్ వెనక్కి వెనక ముందుకు ముందు తర్వాత తరువాత పైకి కిందకి కిందికి మళ్ళీ మళ్లీ ఇంకా ఇంకో పెంచు తగ్గించు చదువు పంపు వెయ్యి తీసేయ్ నొక్కు వెళ్ళు వెళ్లు");

    /** How questions begin or end. */
    private static final Set<String> ASK = set("what what's whats who who's whos where where's when why how how's which whose is are am can could will would should do does did tell explain say"
            + " kya kaun kon kab kahan kaha kaise kaisa kyun kyu kyon kitna kitne kitni konsa kaunsa batao bata bolo enti emiti ento evaru eppudu ekkada ela enduku entha enni cheppu cheppandi"
            + " क्या कौन कब कहाँ कहां कैसे क्यों कितना कितने बताओ ఏమిటి ఏంటి ఎవరు ఎప్పుడు ఎక్కడ ఎలా ఎందుకు ఎంత ఎన్ని చెప్పు");

    /** "Go previous", "wapas jao": something to do on the phone. */
    static boolean action(String heard) { return has(heard, DO); }

    /** That, or a question: worth saying that the AI couldn't be reached. Other talk in the room isn't. */
    static boolean request(String heard) { return has(heard, DO) || has(heard, ASK) || heard != null && heard.trim().endsWith("?"); }

    /** In a longer sentence the word has to be where a request has it: near the start ("please go to …"), or last ("us video ko hatao"). */
    private static boolean has(String heard, Set<String> words) {
        if (heard == null) return false;
        String[] w = heard.toLowerCase(Locale.ROOT).trim().split("[\\s,.!?।]+");
        for (int i = 0; i < w.length; i++) if ((w.length <= 3 || i < 2 || i == w.length - 1) && words.contains(w[i])) return true;
        return false;
    }
}
