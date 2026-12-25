package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns how people really speak into the plain English commands {@link VoiceCommand} understands.
 *
 * 1. Telugu-English ("Teluglish") as the phone's recognizer writes it in Latin letters:
 *    "amma ki call cheyyi" → "call amma", "time entha" → "what time is it", "volume penchu" → "volume up".
 * 2. Numbers said as words: "five minutes" → "5 minutes", "half past six" → "6:30", "half an hour" → "30 minutes".
 *
 * Plain Java (unit-tested). VoiceCommand only uses these rewrites when they produce a command it knows,
 * so a sentence it already understood never changes meaning.
 */
final class Spoken {
    private Spoken() { }

    // Verb endings as the recognizer spells them.
    private static final String DO = "(?:cheyyi|cheyi|chey|cheyyu|cheyu|cheyandi|cheyyandi|chesey|cheseyi|chesi pettu|cheyyara|cheyara|cheyyi ra|chey ra)";
    /** "amma ki call pettu": "put" stands for "make" with a call. */
    static final String PETTU = "pett(?:u|andi|eyi|eyyi|ey|ava|ara)";
    private static final String CALL_DO = "(?:" + DO + "|" + PETTU + ")";
    private static final String PUT = "(?:pettu|pettandi|pettey|petti|pettu boss)";
    private static final String STOP = "(?:aapu|apu|aapandi|aapey|apey|aapeyi|aapesey|aapeyandi|stop " + DO + "|pause " + DO + ")";
    private static final String TAKE = "(?:theeyi|teeyi|tiyyi|thiyyi|theeyu|teeyu|theeyandi|teeyandi|tiyu|click " + DO + ")";
    private static final String READ = "(?:chadhuvu|chaduvu|chadavu|chadhavu|chadivi vinipinchu|chadivi cheppu|cheppu|vinipinchu)";
    private static final String SEND = "(?:pampu|pampandi|pampinchu|pampey|send " + DO + "|" + PUT + ")";
    /** Only "send" words (SEND also has "pettu", which sets alarms and timers). */
    private static final String SEND_ONLY = "(?:pampu|pampandi|pampinchu|pampey|send " + DO + ")";
    private static final String UP = "(?:penchu|pencu|penchandi|ekkuva " + DO + "|peddaga " + DO + "|increase " + DO + ")";
    private static final String DOWN = "(?:thagginchu|tagginchu|taggincu|thaggincu|taggu|thaggu|thaggiinchu|tagginchandi|thagginchandi|takkuva " + DO + "|decrease " + DO + ")";
    /** "konchem" / "inka" (a little / more) before a verb: "volume konchem penchu". */
    private static final String LITTLE = "(?:(?:konchem|koncham|konjam|inka|inkaa|chala|chaala)\\s+)?";
    private static final String GO = "(?:vellu|vellandi|velli|po|pondi)";
    private static final String HOW_MUCH = "(?:entha|enta|enti|entha undi|enta undi|entha ayyindi|enta ayyindi|ayyindi|entha aindi|enta aindi)";
    private static final String HOW_IS = "(?:ela|yela)\\s+(?:undi|vundi|untundi)";
    private static final String TO = "(?:ki|ku|kii|ke)";
    private static final String MINUTES = "(?:nimishalaki|nimishalaku|nimishalu|nimishala|nimushalu|nimishaalu|nimisham|minutes?|mins?)";
    private static final String HOURS = "(?:gantalaki|gantalaku|gantalu|gantala|ganta|gante|hours?|hrs?)";
    private static final String SECONDS = "(?:sekanlu|seconds?|secs?)";

    /** Strong Telugu words; "ki" or "lo" alone are not enough (they could be English names). */
    private static final Pattern TELUGU = Pattern.compile("\\b(?:cheyyi|cheyi|chey|cheyyu|cheyandi|cheyyandi|pettu|pettandi|aapu|apu|aapandi|aapey|theeyi|teeyi|tiyyi|thiyyi|lepu|lepandi|tarvata|taruvata|dagarlo|daggarlo|daggara|dhaggara|teesuko|teesko|unna|unnanu|avutundi|roju|gurtulu|munduki|munduku|dooram|duram|vachinda|vatavaranam|ayindi|padukuntunna|padukuntunnanu|nidrapotunna|"
            + "chadhuvu|chaduvu|chadavu|chadivi|vinipinchu|pampu|pampandi|cheppu|penchu|pencu|thagginchu|tagginchu|taggu|thaggu|vellu|vetuku|vethuku|entha|enta|ela|undi|vundi|"
            + "nimishalu|nimishala|gantalu|gantala|varsham|vatavaranam|dhanyavadalu|venakki|venaki|vinadam|vinatam|gurtu|chupinchu|choopinchu|"
            + "terichu|teruvu|teruchu|teravu|tericu|terachu|aapeyi|aapesey|apeyi|gurthu|teeyandi|theeyandi|teeyu|theeyu|pyki|cheyyara|taggincu|thaggincu|ippudu|ivvala|ivala|poddunna|udayam|sayantram|saayantram|ratri|raatri|pata|paata|patalu|taruvati|taruvatha|"
            + "okati|rendu|moodu|naalugu|aidu|aaru|enimidi|tommidi|padi|pannendu|ani|kharchu|karchu|kharchayindi|pettanu|kosam|ekkada|eppudu|yeppudu|rojulu|enni|nundi|nunchi|emaina|unnaya|pampindi|pampadu|ivvu|javabu|kavali|kaavali|inka|endhuku|enduku|yenduku|aagipoyav|agipoyav|malli|marokasari|inkosari|adi|daanni|danni|deenni|mundula|"
            + "enti|nokku|nokkandi|noku|kindaki|kindiki|kindhaki|paiki|jaruppu|jarupu|emundi|sarlu|saarlu|teesi|theesi|tisi|kanipinche|varaku|daaka|padam|teeseyi|teesey|tiseyi|"
            + "moseyi|mooseyi|dachu|modati|modatidi|okato|rendo|rendava|moodo|mudo|naalugo|aido|anuvadinchu|saramsam|chudu|choodu|unnadi|meeda|mida|rayi|raayi|kottu|ikkada|indulo|"
            + "varthalu|vartalu|daggarlo|daggaralo|dooram|duram|migilindi|konu|konali|pilu|pilavu)\\b");

    static boolean hasTelugu(String t) { return t != null && TELUGU.matcher(t).find(); }

    private static final String[][] TELUGU_NUMBERS = {
            {"okati", "1"}, {"rendu", "2"}, {"moodu", "3"}, {"mudu", "3"}, {"naalugu", "4"}, {"nalugu", "4"}, {"aidu", "5"}, {"aaru", "6"},
            {"enimidi", "8"}, {"tommidi", "9"}, {"padi", "10"}, {"padakondu", "11"}, {"pannendu", "12"}, {"iravai", "20"}, {"muppai", "30"}};

    private static final String[][] TELUGU_ORDINALS = {
            {"modati|modatidi|modatidhi|okato|okatava", "first"}, {"rendo|rendava|rendavadi|rendavadhi", "second"}, {"moodo|mudo|moodava|mudava", "third"},
            {"naalugo|nalugo|naalugava", "fourth"}, {"aido|aidava", "fifth"}};

    // Screen words
    private static final String TAP = "(?:nokku|nokkandi|noku|press\\s+" + DO + "|click\\s+" + DO + "|tap\\s+" + DO + "|touch\\s+" + DO + ")";
    private static final String SCROLL = "(?:scroll\\s+" + DO + "|jaruppu|jarupu|swipe\\s+" + DO + "|" + GO + ")";
    private static final String CLOSE = "(?:close\\s+" + DO + "|teeseyi|teesey|tiseyi|moseyi|mooseyi|dachu|remove\\s+" + DO + ")";
    private static final String TYPE_W = "(?:type\\s+" + DO + "|rayi|raayi|kottu|type|enter\\s+" + DO + ")";
    private static final String THING = "(video|chat|result|link|message|item|product|song|post|contact|option|photo|app|restaurant)";
    private static final String LANG = "(telugu|hindi|english|tamil|kannada|urdu|malayalam|marathi|bengali)";

    /** Rules applied in order; the first that matches the whole sentence wins. */
    private static final Object[][] RULES = {
            // Thanks
            {"^(?:dhanyavadalu|thanks|thank you|thank u)(?:\\s+boss|\\s+jarvis|\\s+kalki)?$", "thank you"},
            // Context: "malli cheyyi" (again), "adi off cheyyi" (turn that off), "mundu la cheyyi" (like before: undo)
            {"^(?:malli|marokasari|inkosari|inko sari)(?:\\s+" + DO + ")?$", "do it again"},
            {"^(?:adi|daanni|danni|idi|deenni)\\s+(on|off)\\s+" + DO + "$", "turn it $1"},
            {"^(?:mundu la|mundhu la|munupati la|mundula)\\s+" + DO + "$", "undo that"},
            // Everyday jobs: "storage entha undi", "news cheppu", "daggaralo petrol bunk ekkada", "ravi ki email pampu", "airport ki uber book cheyyi"
            {"^(?:phone\\s+)?(?:storage|space)\\s+" + HOW_MUCH + "(?:\\s+(?:undi|migilindi|unnadi|free))?$", "how much storage is left"},
            {"^(?:news|varthalu|vartalu|headlines)\\s+(?:" + READ + "|chupinchu)$", "what's the news"},
            {"^(.+?)\\s+(?:news|varthalu|vartalu)\\s+(?:" + READ + "|chupinchu)$", "$1 news"},
            {"^(?:daggarlo|daggaralo|daggara|ikkada daggara)\\s+(.+?)\\s+(?:ekkada|chupinchu|choopinchu|vetuku|vethuku|undi|unda|unnaya)(?:\\s+undi)?$", "find $1 near me"},
            {"^(.+?)\\s+(?:ki|ku)\\s+(?:entha|enta)\\s+(?:dooram|duram|distance)(?:\\s+undi)?$", "how far is $1"},
            {"^(.+?)\\s+" + TO + "\\s+(?:email|e-mail|mail)\\s+" + SEND + "$", "send an email to $1"},
            {"^(?:na\\s+|naa\\s+)?(?:emails?|mails?|inbox|gmail)\\s+(?:" + READ + "|chudu|choodu|check\\s+" + DO + ")$", "read my emails"},
            {"^(?:ee|aa)\\s+(?:e-?mail|mail)\\s+(?:motham\\s+|full\\s+|anthaa\\s+)?" + READ + "$", "read this mail"},
            {"^(first|second|third|fourth|fifth|okati|modati|rendo|rendu|moodo|mudo|nalugo|aido)\\s+(?:e-?mail|mail)\\s+(?:open\\s+" + DO + "|terichu|teruvu|open|" + READ + ")$", "open the $1 mail"},
            {"^(.+?)\\s+(?:nundi|nunchi|di|dhi)\\s+(?:vachina\\s+)?(?:e-?mail|mail)\\s+(?:open\\s+" + DO + "|terichu|teruvu|open|" + READ + ")$", "open the mail from $1"},
            {"^(?:(?:naaku|naku|maaku|maku)\\s+)?(.+?)\\s+" + TO + "\\s+(uber|ola|rapido)\\s+(?:book\\s+" + DO + "|pilu|pilavu)$", "book an $2 to $1"},
            {"^(.+?)\\s+" + TO + "\\s+(?:cab|taxi|auto)\\s+(?:book\\s+" + DO + "|pilu|pilavu)$", "book a cab to $1"},
            {"^(swiggy|zomato|amazon|flipkart|blinkit|zepto|instamart|bigbasket|myntra)\\s+lo\\s+(.+?)\\s+(?:order\\s+" + DO + "|konu|konali|order)$", "order $2 from $1"},
            {"^(.+?)\\s+wi-?fi\\s+(?:ki\\s+)?connect\\s+" + DO + "$", "connect to $1 wifi"},
            {"^(?:naa\\s+)?(.+?)\\s+(?:ki\\s+)?connect\\s+" + DO + "$", "connect my $1"},
            {"^(?:screen|naa screen)\\s+record\\s+" + DO + "$", "record my screen"},
            {"^(?:voice|audio|sound)\\s+record\\s+" + DO + "$", "record audio"},
            {"^(?:oka\\s+)?video\\s+(?:record\\s+" + DO + "|" + TAKE + ")$", "record a video"},
            {"^wallpaper\\s+(?:marchu|change\\s+" + DO + ")$", "change the wallpaper"},
            {"^(?:qr|qr code)\\s+scan\\s+" + DO + "$", "scan a qr code"},
            // "akka ki phone kottu", "amma ki oka call cheyyi" (a call, not typing "akka ki phone")
            {"^(?!(?:whatsapp|whats|speaker|loudspeaker|loud|malli|tirigi|thirigi|missed|last|ee|aa)\\b)([a-z]+(?:\\s+[a-z]+)?)\\s+" + TO + "\\s+(?:oka\\s+)?(?:call|phone|fone|kall)\\s+(?:kottu|kottandi|kotti)$", "call $1"},
            // Screen, like a person: "kindaki scroll cheyyi", "search bar lo biryani type cheyyi", "screen lo emundi", "ravi chat open cheyyi"
            {"^(?:kindaki|kindiki|kinda ki|kindhaki|kinda)\\s+" + SCROLL + "$", "scroll down"},
            {"^(?:paiki|pai ki|paiku|paina|meediki|pyki|paiko)\\s+" + SCROLL + "$", "scroll up"},
            {"^scroll\\s+" + DO + "$", "scroll down"},
            {"^(?:pai|paina|top|modalu|modatiki)\\s+(?:varaku|daaka|daka|ki)\\s+" + SCROLL + "$", "scroll to the top"},
            {"^(?:kinda|kindi|chivari|chivaraku|chivariki|bottom)\\s+(?:varaku|daaka|daka|ki)\\s+" + SCROLL + "$", "scroll to the bottom"},
            {"^(.+?)\\s+(?:kanipinche|kanipinchetanta|kanipinchedaka|vachhe|vache|dorike)\\s*(?:varaku|daaka|daka)?\\s+(?:" + SCROLL + "|vetuku|vethuku)$", "scroll down to $1"},
            {"^(?:right|kudi|kudi vaipu|kudiki)\\s+(?:ki\\s+)?(?:swipe|scroll)\\s+" + DO + "$", "swipe right"},
            {"^(?:left|edama|edama vaipu|edamaki)\\s+(?:ki\\s+)?(?:swipe|scroll)\\s+" + DO + "$", "swipe left"},
            {"^(?:next|taruvati|taruvatha|vere)\\s+(photo|pic|picture|image|slide)(?:\\s+(?:chupinchu|choopinchu|" + PUT + "))?$", "next $1"},
            {"^(first|second|third|fourth|fifth)\\s+" + THING + "\\s+(?:open\\s+" + DO + "|play\\s+" + DO + "|" + PUT + "|" + TAP + "|terichu|teruvu|open)$", "open the $1 $2"},
            {"^(first|second|third|fourth|fifth)\\s+(?:di|dhi|danni|daanni|one)\\s+(?:open\\s+" + DO + "|play\\s+" + DO + "|" + PUT + "|" + TAP + "|terichu|open)$", "open the $1 one"},
            {"^(?:naa\\s+)?(.+?)\\s+(?:tho\\s+)?(?:chat|chatting|whatsapp chat)\\s+(?:open\\s+" + DO + "|terichu|teruvu|chupinchu|choopinchu|open)$", "open $1's chat"},
            {"^(.+?)\\s+(?:nundi|nunchi)?\\s*(?:message|msg|notification)\\s+(?:open\\s+" + DO + "|terichu|teruvu)$", "open the notification from $1"},
            {"^(?:ikkada|ee app lo|indulo|deentlo)\\s+(.+?)\\s+(?:vetuku|vethuku|search\\s+" + DO + ")$", "search for $1 here"},
            {"^(.+?)\\s+(?:lo|loki)\\s+(.+?)\\s+" + TYPE_W + "$", "type $2 in the $1"},
            {"^(.+?)\\s+" + TYPE_W + "$", "type $1"},
            {"^(?:anta|antha|motham|mottam|all|text|idi|adi)?\\s*copy\\s+" + DO + "$", "copy"},
            {"^(.+?)\\s+copy\\s+" + DO + "$", "copy the $1"},
            {"^(.+?)\\s+(?:lo|loki)\\s+paste\\s+" + DO + "$", "paste it in the $1"},
            {"^(?:idi|adi|ikkada)?\\s*paste\\s+" + DO + "$", "paste"},
            {"^(?:anta|antha|motham|all)?\\s*select\\s+(?:all\\s+)?" + DO + "$", "select all"},
            {"^(?:chivari|last)\\s+(?:padam|word|maata|mata)\\s+(?:delete\\s+" + DO + "|teeseyi|teesey|tiseyi)$", "delete the last word"},
            {"^(?:chivari|last|okka)\\s+(?:letter|aksharam)\\s+(?:delete\\s+" + DO + "|teeseyi|teesey|tiseyi)$", "backspace"},
            {"^(search bar|search box|search|message box|text box|box)\\s+(?:clear|khali)\\s+" + DO + "$", "clear the $1"},
            {"^(?:text|rasindi|raasindi)\\s+(?:clear|khali|delete)\\s+" + DO + "$", "clear the text"},
            {"^(?:ee\\s+)?(?:popup|pop up|ad|add|dialog|banner|offer)\\s+" + CLOSE + "$", "close this popup"},
            {"^(?:ad|add|ads)\\s+skip\\s+" + DO + "$", "skip the ad"},
            {"^keyboard\\s+(?:" + CLOSE + "|hide\\s+" + DO + ")$", "hide the keyboard"},
            {"^(?:zoom|zoom in|pedda|peddaga)\\s+" + DO + "$", "zoom in"},
            {"^(?:zoom out|chinna|chinnaga)\\s+" + DO + "$", "zoom out"},
            {"^(?:refresh|reload)\\s+" + DO + "$", "refresh"},
            {"^(?:screen|naa screen|ee screen|ee page|ee photo|ee pic|ee picture|idi|ikkada)\\s+(?:lo\\s+)?(?:emundi|em undi|enti|emiti|emi undi|em unnadi|emi unnadi)$", "what am i looking at"},
            {"^(?:naa\\s+)?screen\\s+(?:chudu|choodu|chusi cheppu|choosi cheppu)$", "what am i looking at"},
            {"^(?:ee\\s+)?(page|chat|article|message|messages|email|mail|post|news|screen)?\\s*(?:summary|summarize|saramsam|saaramsam)\\s+(?:cheppu|ivvu|" + DO + ")$", "summarize this $1"},
            {"^(?:idi|deenni|danni|ee page|ee message|ee text|ee post)\\s+" + LANG + "\\s+(?:lo|loki|ki)\\s+(?:translate\\s+" + DO + "|anuvadinchu|marchu)$", "translate this to $1"},
            {"^(?:idi|deenni|danni)?\\s*translate\\s+" + DO + "$", "translate this"},
            {"^(?:screen|idi|ee page|ee chat|ee message|ee screen)(?:\\s+lo\\s+(?:unnadi|unnavi|unnavanni))?\\s+" + READ + "$", "read the screen"},
            {"^(?:screenshot|screen shot)\\s+(?:teesi|tisi|theesi|tiyyi)\\s+(.+?)\\s+" + TO + "\\s+" + SEND + "$", "send this screen to $1"},
            {"^(?:ee\\s+)?screen\\s+(?:ni\\s+)?(.+?)\\s+" + TO + "\\s+" + SEND + "$", "send this screen to $1"},
            // Calls: "amma ki call cheyyi", "ravi ki video call pettu"
            // WhatsApp calls said with "lo": "whatsapp lo amma ki video call", "whatsapp lo ravi ki call cheyi"
            {"^(?:whatsapp|whats app)\\s+(?:lo|loki)\\s+(.+?)\\s+" + TO + "\\s+video\\s+(?:call|kall)(?:\\s+" + CALL_DO + ")?$", "video call $1 on whatsapp"},
            {"^(?:whatsapp|whats app)\\s+(?:lo|loki)\\s+(.+?)\\s+" + TO + "\\s+(?:voice\\s+)?(?:call|kall)(?:\\s+" + CALL_DO + ")?$", "call $1 on whatsapp"},
            {"^(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+(?:lo\\s+)?)?video\\s+call\\s+" + CALL_DO + "$", "whatsapp video call $1"},
            {"^(?:malli|tirigi|thirigi|missed\\s+call\\s+ki|last\\s+number\\s+ki)\\s+(?:call|phone|fone|kall)\\s+" + CALL_DO + "$", "call back"},
            {"^(.+?)\\s+" + TO + "\\s+(?:malli|tirigi|thirigi)\\s+(?:call|phone|fone|kall)\\s+" + CALL_DO + "$", "call $1"},
            {"^(?:ee|aa)\\s+number\\s+(?:ki\\s+)?(?:call|phone|fone|kall)\\s+" + CALL_DO + "$", "call this number"},
            {"^(.+?)\\s+" + TO + "\\s+whatsapp\\s+(?:lo\\s+)?call\\s+" + CALL_DO + "$", "whatsapp call $1"},
            {"^(?:speaker|loudspeaker|loud speaker)\\s+(?:lo|mode lo)\\s+(.+?)\\s+" + TO + "\\s+(?:call|phone|fone|kall)\\s+" + CALL_DO + "$", "call $1"},
            {"^(.+?)\\s+" + TO + "\\s+(?:oka\\s+)?(?:call|phone|fone|kall)(?:\\s+" + CALL_DO + ")?$", "call $1"},
            {"^(.+?)\\s+" + TO + "\\s+(?:call|phone|fone|kall)\\s+" + DO + "\\s+(?:speaker|loudspeaker|loud speaker)\\s+(?:lo|mode lo|lo petti)$", "call $1"},
            // "suresh ki ok ani reply pampu": the words are "ok"
            {"^(?!\\d)([a-z]+(?:\\s+[a-z]+)?)\\s+" + TO + "\\s+(.+?)\\s+ani\\s+(?:reply|javabu|jawab)\\s+(?:ivvu|ivvandi|" + SEND_ONLY + "|" + DO + ")$", "send message to $1 saying $2"},
            // Messages: "ravi ki hi ani message pampu", "ravi ki message pampu hi", "ravi ki message pampu"
            // Words first: "ela unnav ani ravi ki message pampu", "nenu late ga vastanu ani amma ki cheppu", "amma ki cheppu nenu vastunna ani"
            {"^(.+?)\\s+ani\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+" + TO + "\\s+(?:whatsapp\\s+(?:lo|loki)\\s+)?(?:message|msg|mesage)\\s+" + SEND + "$", "send message to $2 saying $1"},
            {"^(.+?)\\s+ani\\s+([a-z]+(?:\\s+[a-z]+)?)\\s+" + TO + "\\s+(?:cheppu|chepu|cheppandi)$", "send message to $2 saying $1"},
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+" + TO + "\\s+(?:cheppu|chepu|cheppandi)\\s+(.+?)\\s+ani$", "send message to $1 saying $2"},
            {"^(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+(?:lo|loki)\\s+)?(.+?)\\s+ani\\s+(?:whatsapp\\s+)?(?:message|msg|mesage)\\s+" + SEND + "$", "send message to $1 saying $2"},
            {"^(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+)?(?:message|msg|mesage)\\s+" + SEND + "\\s+(.+?)(?:\\s+ani)?$", "send message to $1 saying $2"},
            {"^(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+)?(?:message|msg|mesage)\\s+" + SEND + "$", "send message to $1"},
            // Sending things, not words: "idi ravi ki pampu", "ravi ki location pampu", "ravi ki 500 pampu" (never money), "ravi ki hi pampu"
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:rs\\s*|₹\\s*)?(\\d[\\d,]*)\\s*(?:rupees|rs|rupayalu)?\\s+" + SEND_ONLY + "$", "send $2 to $1"},
            {"^(.+?)\\s+" + TO + "\\s+(?:dabbulu|dabbu|money|paisalu|paisa|amount)\\s+" + SEND_ONLY + "$", "send money to $1"},
            {"^(?:ee|aa)\\s+number\\s+(?:ni\\s+)?(?:save|sev)\\s+" + DO + "$", "save this number"},
            {"^(?:ee|aa)\\s+link\\s+(.+?)\\s+" + TO + "\\s+" + SEND_ONLY + "$", "send this link to $1"},
            {"^(?:idi|adi|deenni|danni|daanni|ee photo|ee pic|ee screen|ee page|ee video|ee post)\\s+(.+?)\\s+" + TO + "\\s+" + SEND_ONLY + "$", "send this to $1"},
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:oka\\s+)?((?:[a-z]+\\s+){0,2}?)emojis?\\s+" + SEND_ONLY + "$", "send a $2emoji to $1"},
            {"^(?:naa\\s+)?(location|live location|voice message|voice note|sticker|document)\\s+(.+?)\\s+" + TO + "\\s+" + SEND_ONLY + "$", "send my $1 to $2"},
            {"^(.+?)\\s+" + TO + "\\s+(?:naa\\s+)?(location|live location|voice message|voice note|sticker|document)\\s+" + SEND_ONLY + "$", "send my $2 to $1"},
            // "ravi ki photo pampu", "ravi ki video pampu": a photo or video is picked in the chat, never sent as the word.
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+(?:lo|loki)\\s+)?(?:naa\\s+|na\\s+|oka\\s+)?(?:last\\s+|latest\\s+|chivari\\s+)?(photo|photos|pic|video|videos|selfie|file|pdf|contact|sticker|gif)\\s+" + SEND_ONLY + "$", "send a $2 to $1"},
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:ee\\s+)?link\\s+" + SEND_ONLY + "$", "send the link to $1"},
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:idi|deenni|danni|ee message|ee photo)\\s+(?:" + SEND_ONLY + "|forward\\s+" + DO + ")$", "send this to $1"},
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+([a-z]+)\\s+(?:number|contact)\\s+" + SEND_ONLY + "$", "send $2's number to $1"},
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:ee\\s+|idi\\s+)?screenshot\\s+(?:teesi\\s+)?" + SEND_ONLY + "$", "send this screenshot to $1"},
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:whatsapp|whats app|msg|text)\\s+" + SEND_ONLY + "$", "send message to $1"}, // "ravi ki whatsapp pampu": no words yet, Jarvis asks
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+(?:lo|loki)\\s+)?(.+?)(?:\\s+ani)?\\s+" + SEND_ONLY + "$", "send message to $1 saying $2"},
            {"^(?!\\d)(.+?)\\s+" + TO + "\\s+(?:whatsapp\\s+(?:lo|loki)\\s+)?(.+?)\\s+ani\\s+(?:cheppu|chepu|cheppandi)$", "send message to $1 saying $2"},
            // Reminders: "medicine veskovali ani 9 ki gurtu cheyyi" (remind me … at 9)
            {"^(.+?)\\s+ani\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*" + TO + "?\\s+gurtu\\s+" + DO + "$", "remind me to $1 at $2"},
            {"^(\\d+)\\s*" + MINUTES + "\\s+(?:tarvata|taruvata|lo)\\s+(.+?)\\s+(?:ani\\s+)?gurtu\\s+" + DO + "$", "remind me to $2 in $1 minutes"},
            {"^(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*" + TO + "?\\s+(.+?)\\s+ani\\s+gurtu\\s+" + DO + "$|^(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*" + TO + "?\\s+gurtu\\s+" + DO + "\\s+(.+?)\\s+ani$", "remind me to $2$4 at $1$3"},
            {"^(?:naaku\\s+|naku\\s+)?(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*" + TO + "?\\s+gurtu\\s+" + DO + "$|^(?:naaku\\s+|naku\\s+)gurtu\\s+" + DO + "\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*" + TO + "?$", "remind me at $1$2"},
            // "repu 5 ki gurtu cheyyi", "repu 9 ki reminder pettu", "amma ki call cheyyali ani repu 10 ki gurtu cheyyi"
            {"^(?:naaku\\s+|naku\\s+)?repu\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + ")?\\s+(?:(?:gurtu|gurthu)\\s+" + DO + "|reminder\\s+(?:" + PUT + "|set\\s+" + DO + "))$", "remind me tomorrow at $1"},
            {"^(.+?)\\s+ani\\s+repu\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + ")?\\s+(?:gurtu|gurthu)\\s+" + DO + "$", "remind me tomorrow at $2 to $1"},
            // Phone lock, volume
            {"^(?:phone|screen|mobile|phone ni)\\s+lock\\s+" + DO + "$", "lock the phone"},
            // "phone silent cheyyi", "silent lo pettu", "vibrate mode lo pettu": the ringer (never a call to "silent")
            {"^(?:(?:phone|mobile)\\s+(?:ni\\s+)?)?(silent|vibrate|vibration|normal)\\s+(?:mode\\s+)?(?:(?:lo|loki|ki)\\s+)?(?:" + DO + "|" + PUT + ")$", "put the phone on $1"},
            {"^(?:(?:konchem|koncham|konjam|inka|inkaa|chala|chaala)\\s+)?(?:phone\\s+|screen\\s+)?(?:volume|sound)\\s+" + LITTLE + UP + "$", "volume up"},
            {"^(?:(?:konchem|koncham|konjam|inka|inkaa|chala|chaala)\\s+)?(?:phone\\s+|screen\\s+)?(?:brightness|velugu|screen velugu)\\s+" + LITTLE + UP + "$", "brightness up"},
            {"^(?:(?:konchem|koncham|konjam|inka|inkaa|chala|chaala)\\s+)?(?:phone\\s+|screen\\s+)?(?:brightness|velugu|screen velugu)\\s+" + LITTLE + DOWN + "$", "brightness down"},
            {"^(?:(?:konchem|koncham|konjam|inka|inkaa|chala|chaala)\\s+)?(?:phone\\s+|screen\\s+)?(?:volume|sound)\\s+" + LITTLE + DOWN + "$", "volume down"},
            {"^(?:volume|sound)\\s+(?:full|max|maximum)\\s+" + DO + "$", "volume max"},
            {"^(?:volume|sound)\\s+(?:off|mute)\\s+" + DO + "$", "mute"},
            // Open: "youtube terichu", "camera open cheyyi" (also handled by VoiceCommand)
            {"^(?!(?:is|are|was|will|when)\\s)(.+?)\\s+(?:open\\s+" + DO + "|terichu|teruvu|terawu|teruchu|teravu|tericu|terachu|teruvandi|open)$", "open $1"},
            // Photos and screenshots: "selfie theeyi"
            {"^(?:oka\\s+)?(photo|selfie|screenshot|pic|picture|foto)\\s+" + TAKE + "$", "take a $1"},
            // Tapping by name, after photos ("photo click cheyyi" takes a photo): "send nokku", "settings meeda click cheyyi"
            {"^(.+?)\\s+(?:meeda|mida|pai|paina)?\\s*" + TAP + "$", "tap $1"},
            // Reading: "notes chadhuvu", "messages chadhuvu"
            {"^(?:na\\s+|naa\\s+)?(notes|notifications|messages)\\s+" + READ + "$", "read my $1"},
            // Media: "music aapu", "next song pettu", "pata pettu"
            {"^(?:music|song|songs|pata|paata|patalu|video)\\s+" + STOP + "$", "pause"},
            {"^(?:pata|paata|song|music)\\s+(?:marchu|maarchu|change\\s+" + DO + ")$", "next song"},
            {"^(?:next|taruvati|taruvatha|tarvata|taruvata|tarvati|vere)\\s+(?:song|pata|paata|video)(?:\\s+(?:" + PUT + "|play\\s+" + DO + "))?$", "next song"},
            {"^(?:previous|mundu|munupati)\\s+(?:song|pata|paata|video)(?:\\s+(?:" + PUT + "|play\\s+" + DO + "))?$", "previous song"},
            {"^(?:(?:edaina|emaina|edoka|oka|manchi|konni)\\s+)?(?:music|song|songs|pata|paata|patalu|paatalu)\\s+(?:" + PUT + "|play\\s+" + DO + "|vinipinchu)$", "play music"},
            {"^(?!.*\\b(?:lo|on|in|pe)\\b)([a-z][a-z ]{1,30}?)\\s+(?:songs|song|patalu|paatalu|pata|paata)\\s+(?:" + PUT + "|play\\s+" + DO + "|vinipinchu)$", "play $1 songs"},
            // "dark mode pettu", "hotspot teeseyi": put on / take off a setting
            {"^(flight mode|airplane mode|dark mode|dnd|do not disturb|battery saver|power saver|hotspot|wifi|bluetooth|torch|mobile data|data|location|night light)\\s+(?:pettu|pettandi|veyyi|veyi|vey)$", "turn on $1"},
            {"^(flight mode|airplane mode|dark mode|dnd|do not disturb|battery saver|power saver|hotspot|wifi|bluetooth|torch|mobile data|data|location|night light)\\s+(?:teeseyi|teesey|teeyi|teesivey|teesiveyi|aapu|apu|aapeyi|apey)$", "turn off $1"},
            // On/off: "torch on cheyyi", "bluetooth off chey", "dnd on cheyyi"
            {"^(.+?)\\s+(on|off)\\s+" + DO + "$", "turn $2 $1"},
            {"^(?:naa\\s+)?(?:location|lokeshan)\\s+(?:pampu|pampinchu|share cheyi)\\s+([a-z]+)\\s+" + TO + "$|^([a-z]+)\\s+" + TO + "\\s+(?:naa\\s+)?(?:location|lokeshan)\\s+(?:pampu|pampinchu|share cheyi)$", "send my location to $1$2"},
            // Time, date, weather
            {"^(?:ippudu\\s+)?(?:time|samayam|tym|taim)\\s+" + HOW_MUCH + "(?:\\s+ayyindi)?$", "what time is it"},
            {"^(?:ee roju|eeroju|ivvala|ivala)?\\s*(?:date|tedi|tareekhu|tarikhu)\\s+(?:enti|entha|enta)$", "what's the date"},
            {"^(?:charge|charging)\\s+" + HOW_MUCH + "$", "battery"},
            {"^(.+?)\\s+lo\\s+(?:weather|vatavaranam|climate)\\s+" + HOW_IS + "$", "weather in $1"},
            {"^(?:ivvala\\s+|ippudu\\s+)?(?:weather|vatavaranam|climate|bayata)\\s+" + HOW_IS + "(?:\\s+(?:ivvala|ippudu))?$", "what's the weather"},
            {"^(?:repu|repo)\\s+varsham\\s+(?:padutunda|vastunda|padtunda|padutundaa|vasthunda)$", "will it rain tomorrow"},
            {"^(?:repu|repo)\\s+(?:weather|vatavaranam|climate)(?:\\s+" + HOW_IS + ")?$", "what's the weather tomorrow"},
            {"^(?!(?:ivala|ivvala|repu|repo|ippudu|ee)\\b)([a-z]+)\\s+(?:lo\\s+)?(?:weather|vatavaranam)\\s+(?:enti|emiti|ela\\s+undi|cheppu|em\\s+undi)$", "what's the weather in $1"},
            {"^(?:ivvala\\s+)?varsham\\s+(?:padutunda|vastunda|padtunda|padutundaa|vasthunda)(?:\\s+ivvala)?$", "will it rain today"},
            // Photos: "selfie teesuko", "oka photo teeyi"
            {"^(?:oka\\s+)?selfie\\s+(?:teesuko|teesko|teeyi|tiyyi|tiyi|teeyandi|kottu)$", "take a selfie"},
            {"^(?:oka\\s+)?(?:photo|foto|pic)\\s+(?:teesuko|teesko|teeyi|tiyyi|tiyi|teeyandi|kottu)$", "take a photo"},
            {"^(?:nenu\\s+)?(?:meeting|class|exam)\\s+lo\\s+(?:unna|unnanu|unnaanu|vunna)$", "meeting mode for 1 hour"},
            {"^(?:nenu\\s+)?(?:padukuntunna|padukuntunnanu|nidrapotunna|padukuntanu)$", "good night"},
            {"^(?:naa\\s+)?(?:phone|mobile)\\s+(?:chala\\s+)?(?:heat|vedi|veedi)\\s+(?:avutundi|ayindi|ekkuva ayindi|ga undi)$", "is my phone hot"},
            // Every day: "roju raatri 9 ki mandulu ani gurtu cheyi", "prati roju 7 ki gurtu cheyi walk"
            {"^(?:prati\\s+|pratee\\s+)?roju\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + ")?\\s+(.+?)\\s+ani\\s+gurtu\\s+" + DO + "$", "remind me to $2 at $1 every day"},
            {"^(?:prati\\s+|pratee\\s+)?roju\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + ")?\\s+gurtu\\s+" + DO + "\\s+(.+)$", "remind me to $2 at $1 every day"},
            // Once: "repu 7 ki gym ki vellali ani gurtu cheyi" ("repu raatri 9" is already "repu 9 pm" here)
            {"^repu\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + ")?\\s+(.+?)\\s+ani\\s+gurtu\\s+" + DO + "$", "remind me tomorrow at $1 to $2"},
            {"^(?:naa\\s+)?(?:gurtulu|reminders)\\s+(?:chupinchu|choopinchu|cheppu)$", "show my reminders"},
            {"^(?:anni\\s+alarms?|alarms?\\s+anni)\\s+(?:teeseyi|teesey|tiseyi|teesi veyi|cancel\\s+" + DO + ")$", "cancel all alarms"},
            {"^(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + "|gantala)?\\s+alarm\\s+(?:teeseyi|teesey|tiseyi|teesi veyi|cancel\\s+" + DO + ")$", "cancel my alarm for $1"},
            {"^(?:video|paata)\\s+(?:(?:\\d{1,3})\\s+(?:seconds?|secs?|sekanlu)\\s+)?(?:venakki|venaki|venukaki)(?:\\s+(?:tippu|jarupu|" + DO + "))?$|^(?:\\d{1,3})\\s+(?:seconds?|secs?|sekanlu)\\s+(?:venakki|venaki|venukaki)(?:\\s+(?:tippu|jarupu|" + DO + "))?$|^(?:venakki|venaki|venukaki)\\s+(?:tippu|jarupu)$", "rewind"},
            {"^(?:video|paata)\\s+(?:(?:\\d{1,3})\\s+(?:seconds?|secs?|sekanlu)\\s+)?(?:munduki|mundu ki|munduku)(?:\\s+(?:tippu|jarupu|" + DO + "))?$|^(?:\\d{1,3})\\s+(?:seconds?|secs?|sekanlu)\\s+(?:munduki|mundu ki|munduku)(?:\\s+(?:tippu|jarupu|" + DO + "))?$|^(?:munduki|mundu ki|munduku)\\s+(?:tippu|jarupu)$", "forward"},
            {"^(?:ivala\\s+|ivvala\\s+)?(?:weather|vatavaranam|vaathavaranam)\\s+(?:cheppu|chepu|ela undi|chupinchu)$", "what's the weather"},
            {"^(?:time|samayam|tym)\\s+(?:cheppu|chepu|entha)$", "what time is it"},
            {"^(?:ivala\\s+|ivvala\\s+)?(?:date|tedi|thedi)\\s+(?:cheppu|chepu)$", "what's the date"},
            {"^(?:oka\\s+)?joke\\s+(?:cheppu|chepu)$", "tell me a joke"},
            {"^(?:ivala\\s+|ivvala\\s+|ee\\s+roju\\s+|ippudu\\s+)?(?:weather|vatavaranam)\\s+(?:enti|emiti|ela\\s+undi|cheppu|em\\s+undi)$", "what's the weather"},
            {"^(?:repu|repo)\\s+(?:weather|vatavaranam)\\s+(?:enti|emiti|ela\\s+undi|ela\\s+untundi|cheppu|em\\s+undi)$", "what's the weather tomorrow"},
            {"^(?:ivala|ivvala|ee roju)\\s+(?:naa\\s+|na\\s+)?calendar\\s+lo\\s+(?:emundi|emi undi|em undi)$|^ivala\\s+(?:naaku\\s+|naku\\s+)?(?:em|emi)\\s+pani\\s+undi$", "what's on my calendar today"},
            {"^repu\\s+(?:naa\\s+|na\\s+)?calendar\\s+lo\\s+(?:emundi|emi undi|em undi)$|^repu\\s+(?:naaku\\s+|naku\\s+)?(?:em|emi)\\s+pani\\s+undi$", "what's on my calendar tomorrow"},
            {"^(?:kotha|new)\\s+(?:mail|email|mails|emails)\\s+(?:vachinda|vachaya|vacchinda|unnaya)$", "any new emails"},
            {"^(?:ikkadi\\s+nundi|ikkada\\s+nundi|ikkadinunchi)\\s+(.+?)\\s+(?:entha|enta)\\s+(?:dooram|duram)$|^(.+?)\\s+(?:entha|enta)\\s+(?:dooram|duram)(?:\\s+undi)?$", "how far is $1$2"},
            {"^repu\\s+" + "(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)" + "\\s*(?:" + TO + ")?\\s+(.+?)\\s+calendar\\s+lo\\s+(?:" + PUT + "|add\\s+" + DO + ")$", "add $2 tomorrow at $1 to my calendar"},
            // "30 nimishala tarvata nannu lepu", "oka ganta tarvata gurtu cheyi"
            {"^(\\d{1,3})\\s+(?:nimishala|nimishalu|nimushala|nimishaala|minutes|minute|mins)\\s+(?:tarvata|taruvata|tarwata|lo)\\s+(?:nannu\\s+)?(?:lepu|lepandi|nidra lepu)$", "wake me in $1 minutes"},
            {"^(\\d{1,2})\\s+(?:gantala|gantalu|gantalaku|hours|hour)\\s+(?:tarvata|taruvata|tarwata|lo)\\s+(?:nannu\\s+)?(?:lepu|lepandi|nidra lepu)$", "wake me in $1 hours"},
            {"^(?:oka\\s+)?(?:ganta|gantalo)\\s*(?:tarvata|taruvata|tarwata|lo)?\\s+(?:nannu\\s+)?(?:lepu|lepandi|nidra lepu)$", "wake me in 1 hour"},
            {"^(\\d{1,3})\\s+(?:nimishala|nimishalu|nimushala|nimishaala|minutes|minute|mins)\\s+(?:tarvata|taruvata|tarwata|lo)\\s+(?:gurtu cheyi|gurtu cheyyi|gurthu cheyi|gurtu chey)$", "remind me in $1 minutes to reminder"},
            {"^(\\d{1,2})\\s+(?:gantala|gantalu|gantalaku|hours|hour)\\s+(?:tarvata|taruvata|tarwata|lo)\\s+(?:gurtu cheyi|gurtu cheyyi|gurthu cheyi|gurtu chey)$", "remind me in $1 hours to reminder"},
            {"^(?:oka\\s+)?(?:ganta|gantalo)\\s*(?:tarvata|taruvata|tarwata|lo)?\\s+(?:gurtu cheyi|gurtu cheyyi|gurthu cheyi|gurtu chey)$", "remind me in 1 hour to reminder"},
            // "dagarlo hospital ekkada undi", "ikkada daggara petrol bunk": the nearest one on the map
            {"^(?:ikkada\\s+|naa\\s+)?(?:dagarlo|daggarlo|daggara|dhaggara|dagara|paksana|pakkana)\\s+(?!(?:em|emi|evaru|ekkada)\\b)([a-z][a-z ]{1,25}?)(?:\\s+(?:ekkada undi|ekkada unnayi|ekkada|chupinchu|undi|unda|kavali))?$", "nearest $1"},
            // Waking up: "repu poddunna 6 ki lepu", "6 gantalaki nannu lepu"
            {"^(?:repu\\s+)?(\\d{1,2}(?:[:.]\\d{2})?(?:\\s+(?:am|pm))?)\\s+(?:ki|ku)\\s+(?:nannu\\s+)?(?:lepu|lepandi|lepu ra)$", "set an alarm for $1"},
            // Alarms: "6 ki alarm pettu", "alarm pettu 6 ki", "poddunna 6 ki alarm pettu"
            {"^(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + "|gantalaki|gantalaku)?\\s+alarm\\s+" + PUT + "$", "set alarm for $1"},
            {"^(?:(?:repu|repo|udayam|poddunna|poddune)\\s+)*alarm\\s+" + PUT + "\\s+(?:(?:repu|repo|udayam|poddunna|poddune)\\s+)*(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + "|gantalaki|gantalaku)?$", "set alarm for $1"},
            {"^(?:(?:repu|repo|udayam|poddunna|poddune)\\s+)*alarm\\s+(\\d{1,2}(?:[:. ]\\d{2})?(?:\\s*(?:am|pm))?)\\s*(?:" + TO + "|gantalaki|gantalaku)?\\s+" + PUT + "$", "set alarm for $1"},
            // Timers: "5 nimishalu timer pettu", "timer pettu 10 nimishalu", "ara ganta timer pettu", "15 nimishala timer set cheyyi"
            {"^(?:ara|arra|ardha)\\s+" + HOURS + "\\s+(?:ki\\s+)?timer(?:\\s+(?:" + PUT + "|(?:set|start)\\s+" + DO + "))?$", "set a timer for 30 minutes"},
            {"^oka\\s+" + HOURS + "\\s+(?:ki\\s+)?timer(?:\\s+(?:" + PUT + "|(?:set|start)\\s+" + DO + "))?$", "set a timer for 1 hours"},
            {"^(\\d+)\\s*" + MINUTES + "\\s+(?:ki\\s+)?timer\\s+(?:set|start)\\s+" + DO + "$", "set a timer for $1 minutes"},
            {"^(\\d+)\\s*" + MINUTES + "\\s+(?:ki\\s+)?timer(?:\\s+" + PUT + ")?$", "set a timer for $1 minutes"},
            {"^(\\d+)\\s*" + HOURS + "\\s+(?:ki\\s+)?timer(?:\\s+" + PUT + ")?$", "set a timer for $1 hours"},
            {"^(\\d+)\\s*" + SECONDS + "\\s+(?:ki\\s+)?timer(?:\\s+" + PUT + ")?$", "set a timer for $1 seconds"},
            {"^timer\\s+" + PUT + "\\s+(\\d+)\\s*" + MINUTES + "$", "set a timer for $1 minutes"},
            {"^timer\\s+" + PUT + "\\s+(\\d+)\\s*" + HOURS + "$", "set a timer for $1 hours"},
            // Navigation and search
            {"^(.+?)\\s+" + TO + "\\s+(?:dari\\s+chupinchu|route\\s+chupinchu|dari\\s+choopinchu|navigate\\s+" + DO + "|teesuku\\s+" + GO + "|tisuku\\s+" + GO + ")$", "navigate to $1"},
            {"^navigate\\s+" + DO + "\\s+(.+?)\\s+" + TO + "$", "navigate to $1"},
            {"^youtube\\s+lo\\s+(.+?)\\s+(?:vetuku|vethuku|search\\s+" + DO + "|" + PUT + "|play\\s+" + DO + ")$", "play $1 on youtube"},
            {"^(spotify|youtube music|jiosaavn|saavn|gaana|wynk)\\s+lo\\s+(.+?)\\s+(?:" + PUT + "|play\\s+" + DO + "|vinipinchu)$", "play $2 on $1"},
            {"^(google|chrome|amazon|flipkart|myntra|meesho|swiggy|zomato|instagram|maps|google maps|play store|playstore)\\s+lo\\s+(.+?)\\s+(?:vetuku|vethuku|search\\s+" + DO + ")$", "search $2 on $1"},
            {"^(.+?)\\s+(?:gurinchi\\s+)?(?:vetuku|vethuku|search\\s+" + DO + "|google\\s+" + DO + ")$", "search $1"},
            // Going back, home, stop listening
            {"^(?:venakki|venaki|back)(?:\\s+" + GO + ")?$", "go back"},
            {"^home\\s*(?:" + TO + ")?\\s+" + GO + "$", "go home"},
            {"^(?:vinadam|vinatam|vinadaniki|listening)\\s+" + STOP + "$", "stop listening"},
            // Lists: "shopping list lo milk add cheyyi", "milk ni shopping list lo pettu", "shopping list chadhuvu"
            {"^(?:naa\\s+)?(.+?)\\s+list\\s+(?:lo|ki)\\s+(.+?)\\s+(?:add\\s+" + DO + "|" + PUT + "|rayi|raayi|add)$", "add $2 to my $1 list"},
            {"^(.+?)\\s+(?:ni\\s+)?(shopping|grocery|to do|todo)\\s+list\\s+(?:lo|ki)\\s+(?:add\\s+" + DO + "|" + PUT + "|rayi|raayi|add)$", "add $1 to my $2 list"},
            {"^(?:naa\\s+)?(.+?)\\s+list\\s+" + READ + "$", "read my $1 list"},
            {"^(?:naa\\s+)?(.+?)\\s+list\\s+(?:clear|khali)\\s+" + DO + "$", "clear my $1 list"},
            // Reply: "vastunna ani reply ivvu", "reply ivvu"
            {"^(.+?)\\s+ani\\s+(?:reply|javabu|jawab)\\s+(?:ivvu|ivvandi|pampu|" + DO + ")$", "reply saying $1"},
            {"^(?:reply|javabu|jawab)\\s+(?:ivvu|ivvandi|pampu|" + DO + ")$", "reply"},
            // Messages from someone: "ravi nundi messages emaina unnaya", "amma em message pampindi"
            {"^(.+?)\\s+(?:nundi|nunchi|daggara nundi)\\s+(?:messages?|msg|message)(?:\\s+(?:emaina|edaina|emanna))?(?:\\s+(?:unnaya|unnaa|vachaya|vachinaya|vachayi|" + READ + "))?$", "read messages from $1"},
            {"^(.+?)\\s+(?:em|emi|emanna)\\s+(?:message\\s+)?(?:pampindi|pampadu|pampaadu|cheppindi|cheppadu|annadu|andi)$", "what did $1 say"},
            // Days until: "christmas ki inka enni rojulu", "amma birthday ki enni rojulu undi"
            {"^(.+?)\\s+(?:ki|ku)\\s+(?:inka\\s+)?(?:enni|entha|enta)\\s+(?:rojulu|days|rojulu undi|rojulu unnayi)(?:\\s+(?:undi|unnayi))?$", "how many days until $1"},
            // Setup: "inka emi kavali", "inka em kavali" (what more is needed)
            {"^(?:inka|inkaa)\\s+(?:emi|em|enti|emaina)\\s+(?:kavali|kaavali)$", "what do you still need"},
            // "endhuku aagipoyav" (why did you stop)
            {"^(?:endhuku|enduku|yenduku)\\s+(?:aagipoyav|aagipoyavu|agipoyav|aagipothunnav|vinadam aapesav)$", "why did you stop listening"},
            // Find the phone: "naa phone ekkada" (before recall, which would look for a saved fact)
            {"^(?:naa\\s+|na\\s+)?(?:phone|mobile)\\s+ekkada(?:\\s+(?:undi|unnadi|pettanu))?$", "where is my phone"},
            {"^(?:alarm)\\s+" + STOP + "$", "stop the alarm"},
            {"^notifications?\\s+(?:clear|teesey|teeseyi)\\s*" + DO + "?$", "clear all notifications"},
            // Recall: "naa keys ekkada", "amma birthday eppudu"
            {"^(?:naa\\s+|na\\s+)?(.+?)\\s+ekkada(?:\\s+(?:unnayi|unnai|undi|pettanu|petta))?$", "where are my $1"},
            {"^(?:naa|na)\\s+(birthday|anniversary)\\s+(?:eppudu|yeppudu|epudu)(?:\\s+(?:undi|vastundi))?$", "when is my $1"},
            {"^(?:naa\\s+|na\\s+)?(.+?\\s+(?:birthday|anniversary))\\s+(?:eppudu|yeppudu)$", "when is my $1"},
            // Spending: "lunch ki 200 kharchu", "petrol ki 500 pettanu", "ivvala entha kharchu ayyindi"
            {"^(.+?)\\s+(?:ki|ku|kosam)\\s+(\\d{1,7}(?:\\.\\d{1,2})?)\\s*(?:rupees|rs)?\\s+(?:kharchu|karchu|kharchayindi|kharchu ayyindi|pettanu|ichanu|katti|kattanu)(?:\\s+ayyindi)?$", "spent $2 on $1"},
            {"^(?:ivvala|ee roju|eeroju)\\s+(?:entha|enta)\\s+(?:kharchu|karchu)(?:\\s+(?:ayyindi|pettanu|chesanu))?$", "how much did i spend today"},
            {"^(?:ee vaaram|ee varam|ee week)\\s+(?:entha|enta)\\s+(?:kharchu|karchu)(?:\\s+(?:ayyindi|pettanu|chesanu))?$", "how much did i spend this week"},
            {"^(?:ee nela|ee month)\\s+(?:entha|enta)\\s+(?:kharchu|karchu)(?:\\s+(?:ayyindi|pettanu|chesanu))?$", "how much did i spend this month"},
            // Maths: "25 into 4 entha"
            {"^(.*\\d.*?)\\s+(?:entha|enta)$", "what is $1"},
    };
    private static final Pattern[] RULE_PATTERNS = new Pattern[RULES.length];
    static { for (int i = 0; i < RULES.length; i++) RULE_PATTERNS[i] = Pattern.compile((String) RULES[i][0]); }
    /** For each first letter, the Telugu rules that can match a sentence starting with it, in order (see RuleFirstChars). */
    private static final int[][] RULES_BY_FIRST;
    static {
        String[] firsts = new String[RULES.length];
        for (int i = 0; i < RULES.length; i++) firsts[i] = RuleFirstChars.of((String) RULES[i][0]);
        RULES_BY_FIRST = RuleFirstChars.index(firsts);
    }

    /** English command for a Telugu-English sentence, or the sentence unchanged when no rule fits. */
    private static final Pattern REPEAT_TE = Pattern.compile("^(?:(\\d|rendu|moodu|mudu|naalugu|aidu)\\s+(?:sarlu|saarlu|sarle|times)\\s+(.+)|(.+?)\\s+(\\d|rendu|moodu|mudu|naalugu|aidu)\\s+(?:sarlu|saarlu|sarle))$");

    /** "rendu sarlu venakki vellu" → "go back 2 times" (then repeated like "go back twice"); otherwise unchanged. */
    static String repeatTelugu(String t) {
        Matcher m = REPEAT_TE.matcher(t);
        if (!m.matches()) return t;
        String n = m.group(1) != null ? m.group(1) : m.group(4), what = m.group(2) != null ? m.group(2) : m.group(3);
        for (String[] w : TELUGU_NUMBERS) if (n.equals(w[0])) n = w[1];
        return telugu(what) + " " + n + " times";
    }

    // Compiled once: telugu() runs on every utterance.
    private static final Pattern[] TELUGU_NUMBER_WORDS = new Pattern[TELUGU_NUMBERS.length];
    private static final Pattern[] TELUGU_ORDINAL_WORDS = new Pattern[TELUGU_ORDINALS.length];
    static {
        for (int i = 0; i < TELUGU_NUMBERS.length; i++) TELUGU_NUMBER_WORDS[i] = Pattern.compile("\\b" + TELUGU_NUMBERS[i][0] + "\\b");
        for (int i = 0; i < TELUGU_ORDINALS.length; i++) TELUGU_ORDINAL_WORDS[i] = Pattern.compile("\\b(?:" + TELUGU_ORDINALS[i][0] + ")\\b");
    }
    private static final Pattern MORNING_AT = Pattern.compile("\\b(?:poddunna|udayam|udhayam|morning)\\s+(\\d{1,2}(?:[:. ]\\d{2})?)\\b(?:\\s*(?:am|pm)\\b)?");
    private static final Pattern EVENING_AT = Pattern.compile("\\b(?:sayantram|saayantram|sayankalam|ratri|raatri|evening|night)\\s+(\\d{1,2}(?:[:. ]\\d{2})?)\\b(?:\\s*(?:am|pm)\\b)?");
    private static final Pattern O_CLOCK_TE = Pattern.compile("\\b(\\d{1,2}(?:[:. ]\\d{2})?)\\s+(?:gantalaki|gantalaku|gantaki)\\b");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern NAAKU = Pattern.compile("^(?:naaku|naku)\\s+(?=\\d)");
    private static final Pattern WHATSAPP_LO = Pattern.compile("^(?:whatsapp|whats app)\\s+lo\\s+(?=.+?\\s+" + TO + "\\s+)(?!.*\\b(?:call|kall)\\b)"); // a WhatsApp call keeps "whatsapp"

    /** Family words heard joined to "ki" ("to"): "ammaki", "nannaki", "akkaki", "tammudiki", "chelliki". */
    private static final Pattern KIN_KI = Pattern.compile("\\b(amma|nanna|akka|anna|chelli|thatha|tatayya|ammamma|nanamma|bava|mama|atta|babai|pinni|vadina|maridi|bammardi)k[iu]\\b");

    static String telugu(String t) {
        if (t == null) return "";
        String s = t;
        for (int i = 0; i < TELUGU_NUMBERS.length; i++) s = TELUGU_NUMBER_WORDS[i].matcher(s).replaceAll(TELUGU_NUMBERS[i][1]);
        for (int i = 0; i < TELUGU_ORDINALS.length; i++) s = TELUGU_ORDINAL_WORDS[i].matcher(s).replaceAll(TELUGU_ORDINALS[i][1]);
        s = MORNING_AT.matcher(s).replaceAll("$1 am");
        s = EVENING_AT.matcher(s).replaceAll("$1 pm");
        s = O_CLOCK_TE.matcher(s).replaceAll("$1 ki");
        s = SPACES.matcher(s).replaceAll(" ").trim();
        s = KIN_KI.matcher(s).replaceAll("$1 ki").replaceAll("\\bt(h?)ammudiki\\b", "t$1ammudu ki"); // "ammaki call cheyi", "nannaki video call cheyi": "amma ki", "nanna ki"
        // "whatsapp lo ravi ki hi pampu": messages go by WhatsApp anyway, and "whatsapp lo" is not part of the name.
        s = WHATSAPP_LO.matcher(s).replaceFirst("");
        s = NAAKU.matcher(s).replaceFirst(""); // "naaku 6 ki alarm pettu": "for me" before a time adds nothing
        for (int i : RuleFirstChars.rulesFor(RULES_BY_FIRST, s)) {
            Matcher m = RULE_PATTERNS[i].matcher(s);
            if (m.matches()) return SPACES.matcher(m.replaceFirst((String) RULES[i][1])).replaceAll(" ").trim();
        }
        return s;
    }

    // ---------- numbers said as words ----------

    private static final String[] UNITS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
    private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
    private static final Pattern COMPOUND = Pattern.compile("\\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)[\\s-]+(one|two|three|four|five|six|seven|eight|nine)\\b");
    private static final Pattern HALF_PAST = Pattern.compile("\\bhalf past (\\d{1,2})\\b");
    private static final Pattern QUARTER_PAST = Pattern.compile("\\bquarter past (\\d{1,2})\\b");
    private static final Pattern QUARTER_TO = Pattern.compile("\\bquarter to (\\d{1,2})\\b");

    private static int index(String[] words, String w) {
        for (int i = 0; i < words.length; i++) if (words[i].equals(w)) return i;
        return -1;
    }

    // Compiled once: numbers() runs on every utterance (several times), so no regex is compiled per call.
    private static final Pattern HOUR_AND_HALF = Pattern.compile(" (?:an|one) hour and a half ");
    private static final Pattern ONE_AND_HALF_HOURS = Pattern.compile(" (?:one and a half|1 and a half|1\\.5) hours? ");
    private static final Pattern HALF_AN_HOUR = Pattern.compile(" half (?:an|a) hour ");
    private static final Pattern QUARTER_HOUR = Pattern.compile(" (?:a )?quarter (?:of )?an hour ");
    private static final Pattern COUPLE = Pattern.compile(" (?:a )?couple (?:of )?(minutes|hours|seconds) ");
    private static final Pattern AN_HOUR = Pattern.compile(" an hour ");
    private static final Pattern A_MINUTE = Pattern.compile(" a minute ");
    /** Any single number word ("zero" … "nineteen", "twenty" … "ninety"), found in one pass instead of one pass per word. */
    private static final Pattern NUMBER_WORD = Pattern.compile("\\b(" + String.join("|", UNITS) + "|" + String.join("|", java.util.Arrays.copyOfRange(TENS, 2, TENS.length)) + ")\\b");
    private static final Pattern A_BIG = Pattern.compile("\\ba (hundred|thousand|lakh)\\b");
    private static final Pattern TIMES_HUNDRED = bigWord("hundred");
    private static final Pattern TIMES_THOUSAND = bigWord("thousand");
    private static final Pattern TIMES_LAKH = bigWord("lakhs?");
    private static final Pattern MINUTE_AND_HALF = Pattern.compile(" (?:a|1) minute and a half ");
    private static final Pattern O_CLOCK = Pattern.compile("\\b(\\d{1,2}) o'? ?clock\\b");
    private static final Pattern OH_DIGIT = Pattern.compile("\\b(\\d{1,2}) (?:oh|o) (\\d)\\b");

    private static Pattern bigWord(String word) { return Pattern.compile("\\b(\\d+) " + word + "\\b(?: and)?(?: (\\d+)\\b)?"); }

    /**
     * The last few answers of {@link #numbers}: one utterance asks for the same text many times (VoiceCommand, reminders,
     * scheduled messages, automations…), and the answer depends only on the text.
     */
    private static final int NUMBERS_CACHE_SIZE = 32;
    private static final java.util.Map<String, String> NUMBERS_CACHE = new java.util.LinkedHashMap<String, String>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) { return size() > NUMBERS_CACHE_SIZE; }
    };

    /** "set a timer for five minutes" → "set a timer for 5 minutes"; "half past six" → "6:30". */
    static String numbers(String t) {
        if (t == null) return "";
        synchronized (NUMBERS_CACHE) {
            String hit = NUMBERS_CACHE.get(t);
            if (hit != null) return hit;
        }
        String s = numbersUncached(t);
        synchronized (NUMBERS_CACHE) { NUMBERS_CACHE.put(t, s); }
        return s;
    }

    private static String numbersUncached(String t) {
        String s = " " + t.toLowerCase(Locale.ROOT) + " ";
        // Idioms first, while they are still words.
        // (Each idiom is only looked for when its key word is in the sentence: the same result, fewer regex passes.)
        boolean half = s.contains("half");
        if (half) s = HOUR_AND_HALF.matcher(s).replaceAll(" 90 minutes ");
        if (half || s.contains("1.5")) s = ONE_AND_HALF_HOURS.matcher(s).replaceAll(" 90 minutes "); // "1.5 hours" has no "half"
        if (half) s = HALF_AN_HOUR.matcher(s).replaceAll(" 30 minutes ");
        if (s.contains("quarter")) s = QUARTER_HOUR.matcher(s).replaceAll(" 15 minutes ");
        if (s.contains("couple")) s = COUPLE.matcher(s).replaceAll(" 2 $1 ");
        if (s.contains(" an hour ")) s = AN_HOUR.matcher(s).replaceAll(" 1 hour ");
        if (s.contains(" a minute ")) s = A_MINUTE.matcher(s).replaceAll(" 1 minute ");
        // twenty five → 25 (every tens word ends in "ty")
        Matcher m = COMPOUND.matcher(s);
        StringBuffer b = new StringBuffer();
        if (s.contains("ty")) {
            while (m.find()) m.appendReplacement(b, String.valueOf(index(TENS, m.group(1)) * 10 + index(UNITS, m.group(2))));
            m.appendTail(b);
            s = b.toString();
        }
        // Each word on its own: the digits put in are never words, so one pass equals one pass per word.
        m = NUMBER_WORD.matcher(s);
        if (m.find()) {
            b = new StringBuffer();
            do {
                int u = index(UNITS, m.group(1));
                m.appendReplacement(b, String.valueOf(u >= 0 ? u : index(TENS, m.group(1)) * 10));
            } while (m.find());
            m.appendTail(b);
            s = b.toString();
        }
        // Big amounts: "2 hundred" → 200, "2 thousand 5 hundred" → 2500, "1 lakh 50 thousand" → 150000.
        s = A_BIG.matcher(s).replaceAll("1 $1");
        s = multiply(s, TIMES_HUNDRED, 100);
        s = multiply(s, TIMES_THOUSAND, 1000);
        s = multiply(s, TIMES_LAKH, 100000);
        // "a minute and a half" = 90 seconds, "2 and a half minutes" = 150 seconds, "3 and a half hours" = 210 minutes.
        if (s.contains("half")) s = MINUTE_AND_HALF.matcher(s).replaceAll(" 90 seconds ");
        s = halves(s);
        // Mixed lengths: "1 hour 30 minutes" → "90 minutes", "2 minutes and 30 seconds" → "150 seconds".
        s = foldUnits(HOURS_MINUTES, s, 60, "minutes");
        s = foldUnits(MINUTES_SECONDS, s, 60, "seconds");
        // Clock idioms, now with digits: "6 o'clock", "6 oh 5", "half past 6", "quarter to 7"
        s = O_CLOCK.matcher(s).replaceAll("$1");
        s = OH_DIGIT.matcher(s).replaceAll("$1:0$2");
        s = replaceClock(HALF_PAST, s, 0, 30);
        s = replaceClock(QUARTER_PAST, s, 0, 15);
        s = replaceClock(QUARTER_TO, s, -1, 45);
        s = minutesPastTo(s);
        return SPACES.matcher(s).replaceAll(" ").trim();
    }

    private static final Pattern AND_A_HALF = Pattern.compile("\\b(\\d{1,3}) and a half (minutes?|mins?|hours?|hrs?)\\b");

    private static String halves(String s) {
        Matcher m = AND_A_HALF.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            boolean hours = m.group(2).startsWith("h");
            m.appendReplacement(b, (n * 60 + 30) + (hours ? " minutes" : " seconds"));
        }
        m.appendTail(b);
        return b.toString();
    }

    /** "at 10 past 6" → "at 6:10", "for 20 to 7" → "for 6:40": only right after a time word, so "add 10 to 7" stays maths. */
    private static final Pattern PAST_TO = Pattern.compile("\\b(at|for|by|alarm|up|till|until) (\\d{1,2}) (?:minutes? )?(past|to) (\\d{1,2})\\b(?!:|\\s*%| (?:minutes?|mins?|hours?|hrs?|seconds?|secs?|days?|weeks?|months?|years?|percent|people|persons?|members?|guests?|times|kg|km|rupees)\\b)");

    static String minutesPastTo(String s) {
        Matcher m = PAST_TO.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int min = Integer.parseInt(m.group(2)), h = Integer.parseInt(m.group(4));
            if (min < 1 || min > 30 || h < 1 || h > 12) { m.appendReplacement(b, Matcher.quoteReplacement(m.group())); continue; }
            boolean past = m.group(3).equals("past");
            int hh = past ? h : (h == 1 ? 12 : h - 1), mm = past ? min : 60 - min;
            m.appendReplacement(b, m.group(1) + " " + hh + ":" + (mm < 10 ? "0" : "") + mm);
        }
        m.appendTail(b);
        return b.toString();
    }

    private static final Pattern HOURS_MINUTES = Pattern.compile("\\b(\\d{1,3}) (?:hours?|hrs?)(?: and)? (\\d{1,3}) (?:minutes?|mins?)\\b");
    private static final Pattern MINUTES_SECONDS = Pattern.compile("\\b(\\d{1,4}) (?:minutes?|mins?)(?: and)? (\\d{1,3}) (?:seconds?|secs?)\\b");

    /** A length in two units, said or typed: "1 hour 30 minutes", "one hour and thirty minutes", "2 mins 10 secs". */
    private static final Pattern MIXED = Pattern.compile("\\b(?:hours?|hrs?)\\s+(?:and\\s+)?(?:\\S+\\s+){1,3}?(?:minutes?|mins?)\\b"
            + "|\\b(?:minutes?|mins?)\\s+(?:and\\s+)?(?:\\S+\\s+){1,3}?(?:seconds?|secs?)\\b");

    /**
     * The text with a length in two units folded into one ("remind me in 1 hour 30 minutes to stretch" → "… in 90 minutes to
     * stretch"), so a reminder does not take "1 hour" and keep "30 minutes" in its message; the text unchanged otherwise.
     */
    static String mixedLengths(String t) {
        if (t == null) return "";
        return MIXED.matcher(t.toLowerCase(Locale.ROOT)).find() ? numbers(t) : t;
    }

    /** "N big (and) M small" → the total in the small unit ({@code factor} small units to one big one). */
    private static String foldUnits(Pattern p, String s, int factor, String unit) {
        Matcher m = p.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, (Long.parseLong(m.group(1)) * factor + Long.parseLong(m.group(2))) + " " + unit);
        m.appendTail(b);
        return b.toString();
    }

    /** "2 thousand 500" → "2500"; "5 hundred and 50" → "550". */
    private static String multiply(String s, Pattern p, int factor) {
        Matcher m = p.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            long rest = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
            if (rest >= factor) rest = 0; // "2 hundred 300" is not one number: keep only the first part
            String tail = m.group(2) != null && rest == 0 && !m.group(2).equals("0") ? " " + m.group(2) : "";
            m.appendReplacement(b, (Long.parseLong(m.group(1)) * factor + rest) + tail);
        }
        m.appendTail(b);
        return b.toString();
    }

    private static String replaceClock(Pattern p, String s, int hourShift, int minute) {
        Matcher m = p.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            int h = Integer.parseInt(m.group(1)) + hourShift;
            if (h <= 0) h += 12;
            m.appendReplacement(b, String.format(Locale.ROOT, "%d:%02d", h, minute));
        }
        m.appendTail(b);
        return b.toString();
    }
}
