package com.growthos.jarvis;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Everyday English words written in Telugu or Devanagari letters ("టర్న్ ఆన్ ద టార్చ్", "व्हाट इज द टाइम"). A speech
 * service that takes the owner's English for Telugu or Hindi writes it that way, and spelled letter by letter it is
 * "tarn on da torch", which no command knows. {@link TeluguScript} and {@link HindiScript} look here after their own
 * lists. Words that mean something else in Telugu or Hindi are left out ("बस", "बाय"), or read as English only in a
 * sentence in English word order ("సెట్ ఏ టైమర్"; {@link #inOrder}). Plain Java (unit-tested).
 */
final class NativeEnglish {
    private NativeEnglish() { }

    private static final Map<String, String> WORDS = new HashMap<>();
    /** Each line: the English word, then its spellings in both scripts. */
    private static void w(String... lines) {
        for (String line : lines) {
            String[] p = line.split(" ");
            for (int i = 1; i < p.length; i++) WORDS.put(key(p[i]), p[0]);
        }
    }
    static {
        w("cover కవర్ कवर", "hotel హోటల్ होटल", "hotels హోటల్స్ होटल्स", "case కేస్ केस", "charger చార్జర్ ఛార్జర్ चार्जर", "earphones ఇయర్‌ఫోన్స్ ईयरफोन");
        w("the ద ది द दि", "turn టర్న్ టర్న టార్న్ टर्न", "up అప్ अप", "down డౌన్ డవున్ डाउन डाऊन", "for ఫర్ ఫార్ फॉर फार", "to టు టూ टू टु", "my మై माय",
                "and అండ్ एंड एण्ड ऐंड", "it ఇట్ इट", "you యు యూ यू", "your యువర్ योर युअर", "is ఈజ్ ఇజ్ ఈస్ इज ईज इस्ज़", "are ఆర్ आर", "what వాట్ వట్ వాట్ట్ व्हाट व्हॉट वॉट वट",
                "what's వాట్స్ व्हाट्स वॉट्स", "how హౌ हाउ हाऊ", "when వెన్ व्हेन वेन", "where వేర్ व्हेयर वेयर", "who హూ हू", "which విచ్ विच", "why व्हाई", "this దిస్ दिस", "that దట్ दैट",
                "from ఫ్రమ్ ఫ్రం ఫ్రొం फ्रॉम", "with విత్ विथ", "at ఎట్ యట్ ऐट", "after ఆఫ్టర్ आफ्टर", "before బిఫోర్ बिफोर", "until అంటిల్ अनटिल", "can కెన్ క్యాన్ कैन", "will విల్ विल",
                "do డు డూ डू", "don't డోంట్ डोंट", "not నాట్ नॉट", "no నో नो", "yes యెస్ यस येस", "all ఆల్ ऑल", "now నౌ नाउ नाऊ", "then దెన్", "later లేటర్ लेटर", "more మోర్", "every ఎవ్రీ ఎవ్రి एवरी एव्री");
        w("one వన్ वन", "three త్రీ త్రి थ्री", "four ఫోర్ फोर", "five ఫైవ్ फाइव", "six సిక్స్ सिक्स", "seven సెవెన్ సెవన్ सेवन", "eight ఎయిట్ एट", "nine నైన్ नाइन", "ten టెన్ टेन",
                "eleven ఎలెవెన్ ఎలెవన్ లెవెన్ इलेवन", "twelve ట్వెల్వ్ ట్వెల్వ ट्वेल्व", "fifteen ఫిఫ్టీన్ ఫిఫ్టిన్ फिफ्टीन", "twenty ట్వంటీ ట్వెంటీ ట్వంటి ట్వెంటి ट्वेंटी", "thirty థర్టీ థర్టి थर्टी",
                "forty ఫార్టీ ఫోర్టీ ఫార్టి फोर्टी फॉर्टी", "fifty ఫిఫ్టీ ఫిఫ్టి फिफ्टी", "sixty సిక్స్టీ సిక్స్టి सिक्सटी सिक्स्टी", "hundred హండ్రెడ్ हंड्रेड", "half హాఫ్ हाफ", "zero జీరో जीरो",
                "am ఏఎం ఏఎమ్ एएम", "pm పీఎం పీఎమ్ पीएम", "o'clock ఓక్లాక్ ओक्लॉक", "hour అవర్ आवर", "hours అవర్స్ आवर्स", "minute మినిట్ మినట్", "minutes మినట్స్ मिनट्स मिनिट्स", "second సెకండ్", "seconds सेकंड्स सेकेंड्स",
                "percent పర్సెంట్ పర్సంట్ परसेंट पर्सेंट", "day డే डे", "days డేస్ डेज", "week వీక్ वीक", "month మంత్ मंथ", "today టుడే టూడే टुडे टूडे", "tomorrow టుమారో టూమారో టుమారౌ టుమోరో टुमारो टूमारो टुमॉरो",
                "tonight టునైట్ టూనైట్ टुनाइट टूनाइट", "yesterday యెస్టర్డే ఎస్టర్డే यस्टरडे येस्टरडे", "evening ఈవెనింగ్ ఈవ్నింగ్ इवनिंग ईवनिंग", "afternoon ఆఫ్టర్నూన్ आफ्टरनून",
                "monday మండే मंडे", "tuesday ట్యూస్డే ట్యూజ్డే ट्यूजडे", "wednesday వెడ్నెస్డే వెన్స్డే वेडनेसडे वेंसडे", "thursday థర్స్డే थर्सडे", "friday ఫ్రైడే फ्राइडे", "saturday సాటర్డే శాటర్డే सैटरडे", "sunday సండే संडे");
        w("remind రిమైండ్ रिमाइंड", "reminders రిమైండర్స్ रिमाइंडर्स", "alarms అలారమ్స్ అలారంస్", "timers టైమర్స్ टाइमर्स", "tell టెల్ टेल", "say సే", "show షో शो", "read రీడ్ रीड", "ask ఆస్క్ आस्क", "make మేక్ मेक", "take టేక్ टेक",
                "start స్టార్ట్", "restart రీస్టార్ట్ रीस्टार्ट", "close క్లోజ్ क्लोज", "find ఫైండ్ फाइंड", "wake వేక్ वेक", "check చెక్ चेक", "switch స్విచ్ स्विच", "press ప్రెస్ प्रेस", "hold హోల్డ్ होल्ड", "swipe స్వైప్ स्वाइप", "select సెలెక్ట్ सेलेक्ट",
                "change చేంజ్ ఛేంజ్ चेंज", "clear క్లియర్ क्लियर", "save సేవ్ सेव", "keep కీప్ कीप", "use యూజ్ यूज", "look లుక్ लुक", "wait వెయిట్ वेट", "help హెల్ప్ हेल्प", "answer ఆన్సర్ आंसर", "create క్రియేట్ क्रिएट", "add యాడ్ ఆడ్ ऐड एड",
                "remove రిమూవ్ रिमूव", "increase ఇంక్రీజ్ ఇన్క్రీజ్ इंक्रीज", "decrease డిక్రీజ్ डिक्रीज", "reduce రెడ్యూస్ రిడ్యూస్ रिड्यूस", "raise రైజ్", "connect కనెక్ట్ कनेक्ट", "disconnect డిస్కనెక్ట్ डिस्कनेक्ट", "navigate నావిగేట్ నేవిగేట్ नेविगेट",
                "translate ట్రాన్స్లేట్ ट्रांसलेट", "remember రిమెంబర్ रिमेंबर", "forget ఫర్గెట్ फॉरगेट", "repeat రిపీట్ रिपीट", "shuffle షఫుల్ షఫిల్ शफल", "resume రెజ్యూమ్ రిజ్యూమ్ रिज्यूम", "skip స్కిప్", "download డౌన్లోడ్ डाउनलोड", "install ఇన్స్టాల్ इंस्टॉल",
                "post పోస్ట్ पोस्ट", "like లైక్ लाइक", "follow ఫాలో फॉलो", "update అప్డేట్ अपडेट", "run రన్ रन", "order ఆర్డర్ ऑर्डर", "book బుక్ बुक", "unlock అన్లాక్ अनलॉक", "unmute అన్మ్యూట్ अनम्यूट", "disturb డిస్టర్బ్ डिस्टर्ब", "record రికార్డ్", "saying సేయింగ్ सेइंग", "coming కమింగ్ कमिंग",
                "call कॉल्ल", "calls कॉल्स", "messages मैसेजेस मेसेजेस मैसेजेज", "send सेंड सैंड", "reply रिप्लाई रिप्लाय", "type टाइप", "tap टैप", "click क्लिक", "cancel कैंसिल कैंसल", "delete डिलीट", "share शेयर", "copy कॉपी", "paste पेस्ट", "mute म्यूट", "text टेक्स्ट", "dial డయల్");
        w("app యాప్ ऐप एप", "apps యాప్స్ ऐप्स एप्स", "button బటన్ बटन", "page పేజ్ पेज", "top टॉप", "bottom బాటమ్ बॉटम", "right రైట్ राइट", "left లెఫ్ట్ लेफ्ट", "first ఫస్ట్ फर्स्ट", "last లాస్ట్ लास्ट", "new న్యూ न्यू", "previous ప్రీవియస్ प्रीवियस", "latest లేటెస్ట్ लेटेस्ट",
                "high హై हाई", "max మ్యాక్స్ मैक्स", "maximum మాక్సిమమ్ मैक्सिमम", "minimum మినిమమ్ मिनिमम", "fast ఫాస్ట్ फास्ट", "slow స్లో स्लो", "free ఫ్రీ फ्री", "name నేమ్ नेम", "group గ్రూప్ ग्रुप", "email ఈమెయిల్ ఇమెయిల్ ईमेल", "chat చాట్ चैट", "voice వాయిస్ वॉइस वॉयस",
                "notes నోట్స్ नोट्स", "note नोट", "list लिस्ट", "history హిస్టరీ हिस्ट्री", "status స్టేటస్ स्टेटस", "password పాస్వర్డ్ पासवर्ड", "notification నోటిఫికేషన్", "calendar క్యాలెండర్ కాలెండర్ कैलेंडर", "event ఈవెంట్ इवेंट", "schedule షెడ్యూల్ స్కెడ్యూల్ शेड्यूल",
                "contact కాంటాక్ట్ कॉन्टैक्ट", "contacts కాంటాక్ట్స్ कॉन्टैक्ट्स", "address అడ్రస్ एड्रेस", "stopwatch స్టాప్వాచ్ स्टॉपवॉच", "clock క్లాక్ क्लॉक", "calculator క్యాలిక్యులేటర్ కాలిక్యులేటర్", "speaker స్పీకర్", "internet ఇంటర్నెట్", "airplane ఎయిర్ప్లేన్ ఏరోప్లేన్", "power పవర్ पावर", "saver సేవర్ सेवर", "sleep స్లీప్ स्लीप",
                "sound साउंड", "dark डार्क", "bill బిల్ बिल", "price ప్రైస్ प्राइस", "score స్కోర్ स्कोर", "match మ్యాచ్ मैच", "news న్యూస్ न्यूज", "weather वेदर", "temperature టెంపరేచర్ टेंपरेचर टेम्परेचर", "date डेट", "traffic ట్రాఫిక్ ट्रैफिक", "train ట్రైన్ ट्रेन", "bus బస్", "cab క్యాబ్ कैब", "auto ఆటో ऑटो",
                "station స్టేషన్ स्टेशन", "airport ఎయిర్పోర్ట్ एयरपोर्ट", "hospital హాస్పిటల్ हॉस्पिटल", "school స్కూల్ स्कूल", "petrol పెట్రోల్ पेट्रोल", "near నియర్ नियर", "nearby నియర్బై नियरबाय", "restaurant రెస్టారెంట్ रेस्टोरेंट", "restaurants రెస్టారెంట్స్", "atm ఏటీఎం एटीएम", "bank బ్యాంక్ బ్యాంకు", "doctor డాక్టర్",
                "birthday బర్త్డే", "happy హ్యాపీ హాపీ", "movie మూవీ मूवी", "movies మూవీస్", "picture పిక్చర్ पिक्चर", "recording రికార్డింగ్ रिकॉर्डिंग", "missed మిస్డ్", "work వర్క్ वर्क", "meaning మీనింగ్ मीनिंग", "joke జోక్ जोक", "story స్టోరీ स्टोरी", "english ఇంగ్లీష్ ఇంగ్లిష్ इंग्लिश", "mom మామ్ मॉम", "dad డాడ్ डैड");
        w("hey హే హేయ్ हे हेय", "hi हाय", "hello हेलो हैलो", "boss బాస్ बॉस", "thanks థాంక్స్ థ్యాంక్స్ थैंक्स", "thank థాంక్ థ్యాంక్ थैंक", "sorry సారీ सॉरी", "okay ఓకేయ్",
                "facebook ఫేస్బుక్ फेसबुक", "telegram టెలిగ్రామ్ టెలిగ్రాం टेलीग्राम", "snapchat స్నాప్చాట్ स्नैपचैट", "netflix నెట్ఫ్లిక్స్ नेटफ्लिक्स", "hotstar హాట్స్టార్ हॉटस्टार", "phonepe ఫోన్పే फोनपे", "paytm పేటీఎం पेटीएम", "amazon అమెజాన్ अमेजन अमेज़ॉन", "flipkart ఫ్లిప్కార్ట్ फ्लिपकार्ट",
                "swiggy స్విగ్గీ స్విగ్గి स्विगी", "zomato జొమాటో జొమాటొ जोमैटो", "uber ఉబర్ ఊబర్ उबर ऊबर", "reels రీల్స్ रील्स", "whatsapp वाट्सप व्हाट्सेप", "instagram इन्स्टाग्राम", "google गूगुल", "play प्लै", "gallery गैलेरी");
        // What people say in the middle of a Telugu or Hindi sentence ("ఈ వీడియోకి కామెంట్ పెట్టు", "लिंक कॉपी करो").
        w("comment కామెంట్ కమెంట్ कमेंट कॉमेंट", "comments కామెంట్స్ కమెంట్స్ कमेंट्स कॉमेंट्स", "page పేజీ", "channel ఛానల్ చానల్ ఛానెల్ चैनल", "subscribe సబ్స్క్రైబ్ सब्सक्राइब", "dislike డిస్లైక్ डिसलाइक", "story స్టోరి",
                "stories స్టోరీస్ स्टोरीज", "profile ప్రొఫైల్ प्रोफाइल", "unfollow అన్ఫాలో अनफॉलो", "delete డిలేట్", "cancel క్యాన్సల్", "forward ఫార్వర్డ్ ఫార్వార్డ్ फॉरवर्ड", "photos फोटोज", "gallery గాలరీ",
                "videos వీడియోస్ వీడియోలు वीडियोज", "charging चार्जिंग", "ringtone రింగ్టోన్ रिंगटोन", "navigation నావిగేషన్ नेविगेशन", "route రూట్ रूट", "hospital अस्पताल", "hotel హోటల్ होटल", "ticket టికెట్ టిక్కెట్ टिकट",
                "college కాలేజ్ కాలేజీ कॉलेज", "class క్లాస్ क्लास", "exam ఎగ్జామ్ एग्जाम", "homework హోంవర్క్ होमवर्क", "cricket క్రికెట్ क्रिकेट", "movies मूवीज", "english अंग्रेजी", "spelling स्पेलिंग", "mail మెయిల్ मेल",
                "contact कांटेक्ट", "sticker స్టిక్కర్ स्टीकर", "emoji इमोजी", "upload అప్లోడ్ अपलोड", "uninstall అన్ఇన్స్టాల్ अनइंस्टॉल", "playlist ప్లేలిస్ట్ प्लेलिस्ट", "subtitles సబ్టైటిల్స్ सबटाइटल्स सबटाइटल",
                "size సైజ్ साइज", "quality క్వాలిటీ क्वालिटी", "shopping షాపింగ్ शॉपिंग", "bill బిల్లు", "recharge రీఛార్జ్ रिचार्ज", "payment పేమెంట్ पेमेंट", "super సూపర్ सुपर", "nice నైస్ नाइस", "report రిపోర్ట్ रिपोर्ट",
                "block బ్లాక్ ब्लॉक", "archive ఆర్కైవ్ आर्काइव", "scan స్కాన్ स्कैन", "document డాక్యుమెంట్ डॉक्यूमेंट", "file ఫైల్ फाइल", "folder ఫోల్డర్ फोल्डर", "storage స్టోరేజ్ स्टोरेज", "memory మెమరీ मेमोरी",
                "clean క్లీన్ क्लीन", "refresh రిఫ్రెష్ रिफ्रेश", "zoom జూమ్ जूम", "rotate రొటేట్ रोटेट", "theme థీమ్ थीम", "wallpaper వాల్పేపర్ वॉलपेपर", "font ఫాంట్ फॉन्ट", "keyboard కీబోర్డ్ कीबोर्ड",
                "language లాంగ్వేజ్ लैंग्वेज", "film ఫిల్మ్ फिल्म", "unsubscribe అన్సబ్స్క్రైబ్ अनसब्सक्राइब", "captions క్యాప్షన్స్ कैप्शन कैप्शंस", "fullscreen ఫుల్స్క్రీన్ फुलस्क्रीन", "website వెబ్సైట్ वेबसाइट",
                "browser బ్రౌజర్ ब्राउज़र", "gmail జిమెయిల్", "tab ట్యాబ్ टैब", "arrow యారో एरो", "menu मेन्यू मेनू", "live లైవ్ लाइव", "trailer ట్రైలర్ ट्रेलर", "album ఆల్బమ్ एल्बम", "shorts షార్ట్స్",
                "expense ఎక్స్పెన్స్ एक्सपेंस", "medicine మెడిసిన్ मेडिसिन", "tablet टैबलेट", "tablets टैबलेट्स", "gym జిమ్ जिम", "water వాటర్ वॉटर", "assignment అసైన్మెంట్ असाइनमेंट", "project ప్రాజెక్ట్ प्रोजेक्ट",
                "interview ఇంటర్వ్యూ इंटरव्यू", "party పార్టీ पार्टी", "dinner డిన్నర్ डिनर", "lunch లంచ్ लंच", "breakfast బ్రేక్ఫాస్ట్ ब्रेकफास्ट", "coffee కాఫీ कॉफी", "salary శాలరీ సాలరీ सैलरी", "emi ఈఎంఐ ईएमआई", "sms एसएमएस",
                "loan లోన్ लोन", "credit క్రెడిట్ क्रेडिट", "card కార్డ్ कार्ड", "otp ఓటీపీ ओटीपी", "summary సమ్మరీ समरी", "detail డీటెయిల్ डिटेल", "details డీటెయిల్స్ डिटेल्स", "address అడ్రెస్", "mic మైక్ माइक",
                "earphones ఇయర్ఫోన్స్ ईयरफोन", "headphones హెడ్ఫోన్స్ हेडफोन", "laptop ల్యాప్టాప్ लैपटॉप", "computer కంప్యూటర్ कंप्यूटर", "printer ప్రింటర్ प्रिंटर", "tv టీవీ टीवी", "fan ఫ్యాన్ फैन", "ac ఏసీ एसी",
                "game గేమ్ गेम", "games గేమ్స్ गेम्स", "quiz క్విజ్ क्विज", "puzzle పజిల్ पजल", "code కోడ్ कोड", "silver సిల్వర్ सिल्वर", "offer ఆఫర్ ऑफर", "delivery డెలివరీ डिलीवरी", "rapido रैपिडो");
    }

    /** One way to write a word: no invisible joiners, no dots under Hindi letters ("फ़ॉर" is "फॉर"). */
    private static String key(String w) {
        String d = Normalizer.normalize(w, Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            char ch = d.charAt(i);
            if (ch != '\u200B' && ch != '\u200C' && ch != '\u200D' && ch != '\u2060' && ch != '\uFEFF' && ch != '\u00AD' && ch != '\u093C') b.append(ch);
        }
        return b.toString();
    }

    /** The English word written in native letters, or null. */
    static String word(String own) { return WORDS.get(key(own)); }

    /** Words that start a command in English word order. */
    private static final Set<String> VERBS = new HashSet<>(Arrays.asList(("turn set take make send start stop play pause open close call show tell read remind create add delete remove "
            + "what what's how when where who which why is are can will do don't search find switch increase decrease reduce raise put mute unmute lock wake navigate go give book order write cancel "
            + "translate ask say check clear save scroll tap click press type share connect disconnect resume skip repeat shuffle reply text record dial restart").split(" ")));
    private static final Set<String> BEFORE = new HashSet<>(Arrays.asList("please", "hey", "hi", "ok", "okay", "jarvis", "boss", "now", "and", "then"));
    /** Telugu and Hindi grammar: with one of these, the sentence isn't in English word order, however it starts. */
    private static final Set<String> NATIVE = new HashSet<>(Arrays.asList(("cheyyi cheyi chey cheyandi cheyyandi cheyu pettu pettandi veyyi vey ivvu pampu pampinchu cheppu chupinchu ki ku lo ani undi "
            + "nunchi gurinchi ko ka ke karo kar karna kardo lagao laga bhejo bhej bolo batao mein hai se par pe").split(" ")));
    /** Short words that are English in such a sentence, and Telugu or Hindi otherwise ("ఏ" is "which", "మీ" is "your"). */
    private static final Map<String, String> SHORT = new HashMap<>();
    static {
        for (String s : new String[]{"ఏ", "ఎ", "అ", "ए", "अ"}) SHORT.put(key(s), "a");
        for (String s : new String[]{"మీ", "మి", "मी", "मि"}) SHORT.put(key(s), "me");
        for (String s : new String[]{"అన్", "యాన్", "एन", "ऐन"}) SHORT.put(key(s), "an");
        for (String s : new String[]{"ఐ", "आई"}) SHORT.put(key(s), "i");
        for (String s : new String[]{"ఎం", "ఎమ్", "एम"}) SHORT.put(key(s), "m");
        for (String s : new String[]{"పీ", "పి", "पी"}) SHORT.put(key(s), "p");
    }
    private static final Set<String> UNITS = new HashSet<>(Arrays.asList(("minutes minute hours hour seconds second am pm o'clock thirty fifteen ten twenty forty fifty percent days times a p").split(" ")));

    private static final Pattern NUMBER = Pattern.compile("\\d.*|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve");

    /** {@code latin}, the words of a sentence, with its short words read as English when the sentence is in English word order. */
    static String[] inOrder(String[] own, String[] latin) {
        int at = 0;
        while (at < latin.length && BEFORE.contains(latin[at])) at++;
        if (at >= latin.length || !VERBS.contains(latin[at])) return latin;
        for (String w : latin) if (NATIVE.contains(w)) return latin;
        for (int i = at + 1; i < latin.length; i++) {
            String small = SHORT.get(key(own[i]));
            if (small != null) latin[i] = small;
        }
        for (int i = at + 1; i < latin.length; i++) {
            // "టూ" is "to" and "two": a number before a unit, or when nothing follows "for" or "at".
            boolean number = i + 1 < latin.length ? UNITS.contains(latin[i + 1]) : "for".equals(latin[i - 1]) || "at".equals(latin[i - 1]);
            if (number && "to".equals(latin[i]) && !"to".equals(own[i])) latin[i] = "two";
            // "एट" is "at" and "eight": "at" before a number ("एट सिक्स", "एट 6").
            else if ("eight".equals(latin[i]) && !"eight".equals(own[i]) && i + 1 < latin.length && NUMBER.matcher(latin[i + 1]).matches()) latin[i] = "at";
        }
        return latin;
    }
}
