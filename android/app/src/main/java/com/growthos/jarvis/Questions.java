package com.growthos.jarvis;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Tells a question about the world ("who invented the telephone", "capital of japan", "biryani ela cheyali") from a job for
 * the phone. Questions take the short way to the AI ({@link AskAi}); everything else goes to the brain, which knows the
 * phone's commands. A wrong guess costs a moment, never a wrong action: the AI hands a job back with PHONE, and the brain
 * answers questions too. Plain Java (QuestionsTest).
 */
final class Questions {
    private Questions() { }

    private static final Pattern HELLO = Pattern.compile("^(?:(?:hey|hi|hello|ok|okay|please|so|and|but|well|now|jarvis|boss|um+|uh|actually|by the way|just|can you|could you|do you know|you know|i want to know|i need to know|i would like to know|i'd like to know|i wanna know|let me know|please tell me|tell me|tell us|quickly|exactly|bolo|cheppu|batao)\\s+)+(?=\\S)");
    private static final String MADE = "(?:poem|story|essay|paragraph|speech|slogan|song|caption|shayari|verse|haiku|lyrics|wish|wishes|toast|riddle|joke|quote)";
    /** How a question begins, after "can you tell me". */
    private static final Pattern ASKS = Pattern.compile("^(?:(?:who|whom|whose|who's|whos|what|what's|whats|which|when|when's|where|where's|why|how|how's|explain|describe|define|compare|suggest|recommend|summari[sz]e|solve|about|difference between)\\b"
            + "|(?:something|anything|more|a little|a bit|everything) (?:about|on)\\b|the (?:story|history|meaning|difference|capital|name|names|reason) (?:of|between|for|behind)\\b|some (?:facts|tips|information|info|ideas|names)\\b|teach (?:me|us)\\b|translate\\b|show me (?:how|(?:a |the )?(?:recipe|way|steps))\\b"
            + "|(?:a|an|another|one)(?: \\w+){0,2} " + MADE + "\\b|give me (?:\\w+ ){0,3}(?:recipe|recipes|tips|information|info|details|idea|ideas|advice|example|examples|summary|reasons|plan|diet|names|facts|" + MADE + ")\\b"
            + "|(?:write|make up|compose|create)(?: me)?(?: \\w+){1,3} " + MADE + "s?\\b"
            + "|should (?:i|we|you|one|people|children|kids)\\b|can (?:i|we|people|humans|dogs|cats|babies|children|a |an |the )|do (?:i|we) need\\b|could (?!i\\b|you\\b|we\\b|my\\b)|will (?!i\\b|you\\b|we\\b|my\\b|your\\b)|would it\\b"
            + "|(?:are you|do you (?:know|like|love|think|believe|have|work|need|sleep|eat|drink|dream|feel|speak|get|want|prefer|agree|enjoy|watch)|have you (?:ever|heard|seen))\\b"
            + "|(?:is|are|was|were|does|do|did|has|have|had)\\s+(?!i\\b|you\\b|we\\b|my\\b|your\\b|anyone\\b|anybody\\b|someone\\b))");
    /** "Can you turn …", "will you call …": a job. And what is about the owner's own day. */
    private static final Pattern NOT_ASKS = Pattern.compile("^(?:(?:will you|would you|can you|could you|am i|did i|have i|do i have|where (?:did|do|have|am) i|when (?:did|do|have|is|are) (?:i|my)|(?:what|which|who|where|how)(?:'s| is| are| was| were| did| does) my|how (?:much|many)(?: \\w+){0,2} (?:did (?:i|we)|(?:do|have) i(?! need))|who am i|what an?|how do i look|what (?:did|have|was|were|am) i|what (?:else )?(?:can|should|do) (?:you(?! (?:call|mean by)\\b)|i say))\\b"
            + "|is there (?:a |any |an )?(?:new )?(?:message|call|notification|reminder|alarm)|what(?:'s| is) (?:up|new)$|(?:what|when) did \\w+(?: \\w+)? (?:say|send|reply|write|text)(?: to me| me)?$|(?:did|has|have) \\w+(?: \\w+)? (?:repl(?:y|ied)|sent?|call(?:ed)?|come home|reach(?:ed)?)\\b)");

    /** "Do you know my name": what Jarvis knows about its owner is in the brain's hands. */
    private static final Pattern ABOUT_ME = Pattern.compile("^(?:are|do|have) you\\b.*\\b(?:i|me|my|mine)\\b"), ASKS_MINE = Pattern.compile("^do you think\\b");

    /** Things on the phone, or in the owner's own day. */
    private static final Pattern DEVICE = Pattern.compile("\\b(?:phone|mobile|screen|display|battery|charg(?:e|ed|er|ing)|wi-?fi|bluetooth|hotspot|volume|brightness|torch|flash ?light|alarms?|timers?|stopwatch|reminders?|remind|notifications?|messages?|msgs?|sms|texts?|texted|whatsapp|chats?|calls?|calling|called me|missed|contacts?|photos?|pictures?|pics?|gallery"
            + "|camera|selfie|apps?|settings?|downloads?|storage|files?|folders?|page|button|tabs?|reels?|status|stories|posts?|comments?|playlist|playing|notes?|lists?|calendar|meetings?|appointments?|events?|schedule|to-?do|expenses?|spent|spend|routines?|parcel|package|orders?|delivery|otp|clipboard|keyboard|wallpaper|ringtone|location|parked|steps|unread|inbox|e-?mails?|mails?|gmail"
            + "|unlock|traffic|link|website|video|videos|music|this song|the song|next song|exam|birthday is|anniversary)\\b|\\bwho (?:just )?(?:called|texted|messaged)\\b");
    /** Such a word that means something else here: "list of presidents", "traffic rules", "how to file a complaint", "the neet exam". */
    private static final Pattern BY_CHANCE = Pattern.compile("\\b(?:lists? of|steps? (?:to|of|in|for|involved)|orders? of|charges? of|location of|schedule of|events? (?:in|of|during)|in order to|(?:court|purchase|birth) orders?|traffic (?:rules?|police|signs?|signals?|lights?|fines?)|post (?:office|graduat\\w+|mortem|box)|(?:currency|bank|rupee|musical) notes?"
            + "|(?:do|does|did) (?:you|we|they|people) call|file (?:an? |the |for )?(?:\\w+ ){0,2}(?:complaint|case|fir|rti|returns?|tax(?:es)?|itr|patent|petition|divorce)|(?:do|does) (?!i\\b|we\\b)(?:\\w+ ){1,4}spend|link (?:my |your |the )?(?:aadhaar|aadhar|adhar|pan|voter)|how many steps (?:should|is|are|in|to|does it)|is whatsapp (?:server )?down|(?:cibil|credit|iq) scores?|how to (?:make|create|build|design|develop|start|host|edit|shoot) (?:an? |the |your |my )?(?:own )?(?:\\w+ ){0,2}(?:websites?|apps?|videos?)"
            + "|(?:neet|jee|upsc|ssc|gate|cat|eamcet|eapcet|rrb|ibps|sbi|tspsc|tgpsc|appsc|ctet|tet|dsc|nda|cuet|clat|ielts|toefl|civil services?|group \\d|polycet|icet|ecet|gre|gmat|net|board|inter|intermediate|tenth|10th|12th|railway|police|bank|entrance|competitive|government) (?:\\w+ ){0,2}exams?(?: \\w+)?|(?:prepare|study|crack|pass|clear|apply)(?: for)? (?:an? |the |any )?(?:\\w+ )?exams?|exams? (?:tips|stress|fear|tension|pattern|preparation)"
            + "|(?:gregorian|hindu|lunar|solar|indian|national|telugu|islamic) calendar|(?:carnatic|classical|hindustani|indian|folk) music|music (?:directors?|composers?|therapy)|video games?|(?:bedtime|short|moral|kids|horror|love) stories|marital status|(?:normal|baby|cash on) delivery|tour packages?|call cent(?:re|er)s?"
            + "|(?:ipl|wpl|isl|pkl|match|matches|cricket|football|kabaddi|world cup|t20|odi|test|india|train|exam)(?: \\d{4})? schedule|playing (?:against|for|today|tomorrow|tonight|cricket|football|xi|eleven|11|in the))\\b");
    /** Asked about such a thing in general: "who invented the mobile phone", "how does bluetooth work", "best phone under 20000". */
    private static final Pattern WORLD = Pattern.compile("^(?:who (?:invented|discovered|made|created|founded|owns|started|designed|wrote|sang|composed|directed|acted|(?:is|was) the (?:inventor|founder|owner|ceo|maker|creator|father|first))|when (?:was|were|did) .+ (?:invented|founded|launched|released|made|come out|start|begin)|how (?:does|do|did) (?!i\\b|we\\b).+ (?:work|works|made|earn|make money)"
            + "|what (?:is|are|was) (?:an? |the (?:meaning|full form|difference|best|history|use|purpose|price|cost|capital|population|name) )|what does .+ (?:mean|stand for)|what is \\w+(?: \\w+)?$|which (?:is|are) the (?:best|cheapest|largest|biggest|first|most|top)|which .+ is (?:better|best|cheaper)|why (?:do|does|did|are|is) (?!my\\b|this\\b|the \\w+$)"
            + "|(?:explain|describe|define|compare|summari[sz]e|suggest|recommend|about|difference between|something about|more about)\\b|(?:best|top|cheapest|good) |.+ (?:under|below) (?:rs\\.? ?|₹ ?)?\\d|.+ (?:full form|meaning|vs|versus) ?|(?:give|write)\\b|(?:a|an|another) )");
    private static final Pattern MINE = Pattern.compile("\\b(?:my|mine|me|this|that|these|those|here|left|on it|i have|i got|unread|missed)\\b|^(?:explain|describe|summari[sz]e|compare) (?:the )?(?:photos?|pictures?|pics?|screen|page|messages?|chats?|notifications?|videos?|e-?mails?|files?)\\b");
    private static final Pattern NEAR = Pattern.compile("\\b(?:near me|nearby|near here|around here|around me|close by|close to me|(?:nearest|closest) (?!planet|star|galaxy|country|continent|point))\\b|^how (?:far|long (?:does it take|will it take|would it take|to (?:reach|get|go)))\\b(?!.*\\b(?:moon|sun|mars|venus|jupiter|saturn|mercury|neptune|uranus|pluto|star|galaxy|space)\\b)");
    /** A job in the same sentence: "what is the gold rate and send it to ravi". */
    private static final Pattern AND_DO = Pattern.compile("\\b(?:and|then|aur|phir|mariyu)(?: then| also| please)? (?:open|play|call|send|set|turn|switch|remind|message|text|whatsapp|navigate|add|book|order|share|save|type|note|post|download|bhejo|bajao|pampu)\\b(?! (?:up|off) )");
    private static final Pattern MONEY = Pattern.compile("\\b(?:i|we) (?:spent|spend|paid|owe|lent|earned|earn)\\b|\\bowes? me\\b|^who owes\\b");
    private static final Pattern WEATHER = Pattern.compile("\\b(?:weather|rain(?:ing|y)?(?! ?(?:water|coat|bow|forest|harvest))|umbrella|forecast|humid(?:ity)?|temperature (?:today|outside|now)|(?:hot|cold) (?:today|outside)|what time|the time|time in|what day|which day|what date|date today|today'?s date|sunrise|sunset)\\b");
    private static final Pattern HOW_WEATHER = Pattern.compile("^(?:why|how (?:do|does|to|is .+ (?:formed|made|measured|caused))|what (?:causes?|is an?|makes|is the (?:time )?difference)|explain|did|has|does|write|(?:a|an|another) |give me|tell me|something|about)\\b");

    /** Points at something said just before: a question only while the talk goes on. */
    private static final Pattern POINTS = Pattern.compile("\\b(?:he|she|him|his|her|hers|it|its|they|them|their|theirs|this|that|these|those|there|one|same|uska|uski|unka|unki|iska|iski|wahan|vaadi|athani|aame|daani|adi|idi|akkada|ye|yeh|yah|woh|wo|voh)\\b");
    private static final Pattern POINTLESS = Pattern.compile("\\bth(?:is|ese|at) (?:year|week|weekend|month|season|morning|evening|time|days|century|summer|winter)\\b|\\b(?:is|was|are|were|does|did|has|have|will|can|could|would) (?:it|there)\\b|\\blanguages? do they\\b|\\b(?:number|no) one\\b|\\bit (?:is|take|takes|safe|possible|true)\\b|\\b(?:in|for|of|per|with|from|to|is|does) (?:a |an )?one (?!is\\b|are\\b|was\\b|of\\b|better\\b|best\\b)(?=\\w)|\\b(?:is|are) there\\b|\\bthat (?=\\w+ (?:is|are|was|can|has|have)\\b)");
    /** "And his wife?", "why", "tell me more", "by how many runs": goes on with the last answer. */
    private static final Pattern GOES_ON = Pattern.compile("^(?:(?:and|also|ok|okay|so|but|then) )*(?:what about|how about|and|why|how come|how so|really|is that (?:true|right|so)|are you sure|who|when|where|which one|how|since when|by how (?:much|many)|how (?:much|many)|tell me more|more about|more details?|explain (?:more|again|that|it)|say more|go on|continue|what else|for example|an example|give (?:me )?an example|in (?:hindi|telugu|english|simple words|short|detail)"
            + "|aur|aur batao|inka|inkaa|mariyu|enduku|kyun|kaise|ela|the (?:first|second|third|other|last) one|what does (?:it|that) mean|what happened (?:then|next|after)|then what|and then)\\b.*");

    /** Without a question word: "capital of japan", "full form of ipl", "largest ocean", "father of the nation", "india vs australia score". */
    private static final Pattern NOUNS = Pattern.compile("^(?:the )?(?:best|top|cheapest|good) (?!one\\b|video|song|photo).+ (?:under|below|for|in|to|of|between) .+|^(?:the )?(?:capital|currency|population|height|length|depth|area|size|age|birthday|full form|meaning|definition|benefits?|advantages?|disadvantages?|uses?|side effects|symptoms?|causes?|treatment|history|story|founder|owner|ceo|president|prime minister|pm|chief minister|cm|governor|king|queen|captain|author|writer|inventor|director|hero|heroine|father|mother|wife|husband|son|daughter|net worth|winners?|results?|scores?|price|prices"
            + "|rate|cost|recipe|ingredients|formula|symbol|names?|types?|examples?|importance|distance|speed|temperature|colou?rs?|language|religion|flag|cast|places|things|synonyms?|antonyms?|opposite|plural|spelling|translation|summary|biography|life story|moral|(?:customer care|helpline|toll free) number|lists?(?= of)|order(?= of)|events|rules|syllabus|salary|fees?|eligibility|schedule|(?:home )?remed(?:y|ies)|medicines?|exercises?|foods?|diet|books|tips) (?:of|for|between|from|in)\\b.+"
            + "|^(?:places|things|ways|steps|tips|foods?|exercises?|last date) to .+"
            + "|^(?:the |world'?s |india'?s )?(?:(?:second|third|fourth|fifth|2nd|3rd|4th|5th) )?(?:largest|biggest|smallest|tallest|highest|longest|deepest|fastest|slowest|richest|oldest|youngest|heaviest|hottest|coldest|strongest|most|first|national|official) (?!one\\b|video|song|photo|post|comment|item|result|link|app|message|chat|contact|call|picture|file|product|button|tab|story|reel|email|mail|notification|page|option)\\w+.*"
            + "|^(?:calories|proteins?|vitamins?|sugar|fat|iron|calcium|caffeine) in .+|^diet plan for .+|^(?:the )?(?:latest|new|upcoming|top|best|good) (?:\\w+ ){0,3}(?:movies?|films?|bikes?|cars?|books?|web series|serials?|shows?)(?: (?:in|of|on|this|for) .+)?|^.{2,40}? (?:foods?|diet|customer care(?: number)?|helpline(?: number)?|toll free number|capital|currency|population|age|height|net worth|recipe|meaning|full form|history|biography|wife|husband|birthday|release date|scores?|results?|winners?|score card|scorecard|symptoms|side effects|benefits|formula|founder|owner|ceo|record|director|cast|hero|heroine|schedule|syllabus|eligibility|fees?|exam date|recruitment|vacancies|admissions?|cut ?off|harvesting|box office(?: collection)?|vs .+|versus .+|(?:prices?|rates?|cost)(?: (?:in|of|for) .+)?)(?: today| now| in hindi| in telugu| in english| 20\\d\\d)?$|^(?:the )?(?:(?:documents?|papers|things) (?:needed|required)|last date|due date) (?:for|to|of) .+");
    private static final Pattern NOT_NOUNS = Pattern.compile("^(?:open|play|start|stop|show|go|call|send|set|turn|switch|add|delete|remove|save|read|type|write|search|find|check|take|make|put|order(?! of\\b)|book|buy|share|close|scroll|swipe|tap|click|press|remind|note|remember|my|increase|decrease|reduce|pay|transfer|deposit|withdraw|recharge|renew|cancel)\\b");

    private static final String LOCAL_ASK = "(?:kaun|kon|kaunsa|kaunsi|kya|kab|kahan|kaha|kyun|kyu|kyon|kaise|kaisa|kaisi|kitna|kitne|kitni|kis|kisne|kiska|kiski|kisko|evaru|yevaru|evaro|evari|enti|emiti|emitti|yenti|eppudu|yeppudu|ekkada|yekkada|enduku|yenduku|ela|yela|entha|enta|enni|yenni|edi|yedi|eninti|matlab|ante|arth|artham|emi? (?:cheyali|cheyyali|jarigindi|jarugutundi|jarugutondi|avutundi|ayindi|ayyindi|tinali|tinakudadu|tagali)|(?:gharelu )?(?:upay|upaay|nuskha|nuskhe|ilaj|ilaaj))";
    private static final Pattern LOCAL = Pattern.compile("\\b" + LOCAL_ASK + "\\b");
    /** Hindi or Telugu that is about the phone or the owner, not about the world. */
    private static final Pattern LOCAL_MINE = Pattern.compile("\\b(?:mera|meri|mere|mujhe|mujhko|main|hum|hamara|naa|naaku|naku|nenu|(?<!gana )mana|maa|tum|tumhara|tumhari|aap|aapka|aapki|tera|teri|nuvvu|nuvu|nee|neeku|meeru|mee|time|samay|tareekh|tarikh|date|mausam|barish|baarish|vaatavaranam|varsham|vaana|charge|charging|kar rahe|kar raha|chestunnav|chestunnavu|chestunnaru|unnav|unnavu|unnaru|haal|ho gaya)\\b|\\b(?:aaj|ee roju|ivala).*\\b(?:din|roju|vaaram)\\b(?!.*\\bkitne\\b)");

    /** "Google enti", "sachin evaru": two words are enough. */
    private static final Pattern SHORT_LOCAL = Pattern.compile("\\w{3,} (?:enti|emiti|evaru|kaun|ante)");

    private static String tidy(String heard) {
        String t = heard == null ? "" : TeluguScript.has(heard) ? TeluguScript.latin(heard) : HindiScript.has(heard) ? HindiScript.latin(heard) : heard;
        return t.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[?!,;:\"]+|\\.(?=\\s|$)", " ").replaceAll("\\s+", " ").trim();
    }

    /** True for a question in Hindi or Telugu, in their own letters or in Latin ones: the AI answers it in that language. */
    static boolean local(String heard) {
        return heard != null && (TeluguScript.has(heard) || HindiScript.has(heard) || LOCAL.matcher(tidy(heard)).find());
    }

    /**
     * True for a question about the world, or for the next one of a talk. talking = the last thing Jarvis did, a moment ago,
     * was answering a question.
     */
    static boolean general(String heard, boolean talking) {
        String t = tidy(heard);
        int words = t.isEmpty() ? 0 : t.split(" ").length;
        if (words == 0 || words > 60) return false;
        String q = HELLO.matcher(t).replaceFirst("");
        if (talking && words <= 14 && !DEVICE.matcher(q).find() && !NOT_NOUNS.matcher(q).find() && GOES_ON.matcher(t).matches() && !NOT_ASKS.matcher(t).find()) return true;
        if (words == 1 || !ASKS_MINE.matcher(q).find() && ABOUT_ME.matcher(q).find() || NOT_ASKS.matcher(q).find() || q.equals(t) && NOT_ASKS.matcher(t).find()) return false;
        if (NEAR.matcher(q).find() || AND_DO.matcher(q).find() || MONEY.matcher(q).find() || WEATHER.matcher(q).find() && !HOW_WEATHER.matcher(q).find()) return false;
        if (DEVICE.matcher(BY_CHANCE.matcher(q).replaceAll(" ")).find() && (!WORLD.matcher(q).find() || MINE.matcher(q).find())) return false;
        if (!talking && POINTS.matcher(POINTLESS.matcher(q).replaceAll(" ")).find()) return false;
        if (LOCAL.matcher(q).find()) return !LOCAL_MINE.matcher(q).find() && (words >= 3 || SHORT_LOCAL.matcher(q).matches());
        if (ASKS.matcher(q).find()) return words >= 3 || q.matches("(?:who|what|define|explain|about)\\b.*") && q.contains(" ");
        return !NOT_NOUNS.matcher(q).find() && NOUNS.matcher(q).matches();
    }

    /** "How old is he", "and his wife": says something about what came before, so its own words are no good to search with. */
    static boolean points(String heard) {
        String q = HELLO.matcher(tidy(heard)).replaceFirst("");
        return POINTS.matcher(POINTLESS.matcher(q).replaceAll(" ")).find() || q.matches("(?:what about|how about|tell me more|more|why|how|when|where|who|by how (?:much|many)|how (?:much|many))(?: \\w+)?");
    }

    // ---------- does it need today's facts? ----------

    /** What changes from day to day, or from year to year. */
    private static final Pattern TODAY = Pattern.compile("\\b(?:today'?s?|tonight|yesterday'?s?|tomorrow'?s?|now|currently|current|latest|recent(?:ly)?|this (?:week|month|year|season|weekend)|last (?:night|week|month|year|season|match|game)|these days|live|news|headlines?|happening|happened|going on|scores?|won|win|winners?|winning|wins|lost|beat|fixtures?|ipl|wpl|t20|odi|world cup|olympics?"
            + "|elections?|elected|results?|prices?|rates?|costs?|how much (?:is|are|does|do)|shares?|stocks?|sensex|nifty|petrol|diesel|gold rate|bitcoin|released?|releasing|release date|coming out|box office|trending|upcoming|next|still|anymore|alive|dead|married|divorced|arrested|resign(?:ed)?|banned|launch(?:ed|ing)?|update|version|strike"
            + "|president|prime minister|pm|cm|chief minister|minister|governor|mayor|king of|queen of|pope|ceo|chairman|captain|coach|head of|owner|owns|richest|youngest|record|population|how old|age of|net worth|salary|how rich|centuries|wickets|goals|medals|trophies|titles|followers|subscribers|last date|due date|deadline|exam date|schedule|vacanc(?:y|ies)|recruitment|cut ?off|outage|down$|customer care|helpline|toll free|(?:stock|share) market|(?:best|good|cheapest|top|which) .*(?:phone|laptop|car|bike|tv|earbuds|watch|scooter|college|movie|movies|series)|under \\d+)\\b|\\b20(?:2[4-9]|[3-9]\\d)\\b");
    /** What was long settled when the AI learned it. */
    private static final Pattern SETTLED = Pattern.compile("\\b(?:first|invented|discovered|wrote|written|founded|history|ancient|meaning|means?|full form|define|definition|formula|poem|recipe|capital|currency|19\\d\\d|18\\d\\d|200\\d|201\\d|world war|how (?:do|does|to|can|should))\\b|^(?:why|explain|write|suggest a name|should i)\\b|\\b(?:story|poem|essay|joke|riddle)\\b");
    private static final Pattern SURELY_TODAY = Pattern.compile("\\b(?:today'?s?|tonight|yesterday'?s?|now|currently|latest|this (?:week|month|year)|news|scores?|prices?|rates?|20(?:2[5-9]|[3-9]\\d))\\b");
    /** People, films, companies: Wikipedia keeps the AI from making things up about them. */
    private static final Pattern WHO = Pattern.compile("^(?:who(?:'s| is| was| are)\\b|(?:something |more |a little )?about \\w+|.* (?:wife|husband|net worth|age|biography|birthday|director|hero|heroine|cast|founder|songs?)$|(?:wife|husband|son|daughter|father|mother|cast|director|founder|hero|heroine) of\\b)");

    /** Something to write, or about the owner ("write a leave letter, I have fever today"): not for a search page. The AI still asks for a look-up when it needs one. */
    private static final Pattern PRIVATE = Pattern.compile("\\b(?:i|i'm|i'll|i've|my|mine|myself)\\b|\\bwe\\b(?! (?:win|won|lose|lost|play|playing)\\b(?!.*\\b(?:case|court|land|property|house|money)\\b))|\\bour (?!(?:prime|chief|cm|pm|president|governor|minister|mayor|mla|mp|country|state|nation|national|team|captain|army|planet|galaxy|sun|solar)\\b)"
            + "|^(?:please )?(?:write|rewrite|translate|compose|make up|correct|reply)\\b|\\b(?:letter|poem|essay|caption|shayari|wishes)\\b");

    static final int NO = 0, HELPS = 1, NEEDED = 2;

    /** More words than this are a text (a letter pasted into the page's chat), not something to search for: it never goes to the news or Wikipedia. */
    static boolean isText(String words) { return words.length() > 240 || words.split("\\s+").length > 32; }

    /** Whether to look it up before the AI is asked: NEEDED = the answer may have changed, HELPS = it keeps the AI honest. English only: for other languages, and for a long text, the AI names the search words. */
    static int fresh(String heard) {
        if (heard == null || isText(heard) || local(heard)) return NO;
        String q = HELLO.matcher(tidy(heard)).replaceFirst("").replaceAll("\\b(?:cibil|credit|iq) scores?\\b", "rating"); // no match's
        if (PRIVATE.matcher(q).find()) return NO;
        if (LookUp.inTheNews(q) && SURELY_TODAY.matcher(q).find()) return NEEDED;
        if (SETTLED.matcher(q).find()) return NO;
        if (TODAY.matcher(q).find()) return NEEDED;
        return WHO.matcher(q).find() && !q.matches(".*\\b(?:you|your|jarvis)\\b.*") ? HELPS : NO;
    }

    private static final Pattern NUMBER = Pattern.compile("\\b(?:rates?|prices?|cost|bhav|daam|dhara|scores?|sensex|nifty|results?|who won|who is winning|share|(?:stock|share) market)\\b");
    private static final Pattern WANTS_PAGE = Pattern.compile("\\b(?:search|google|look up|open|show|find|browser|chrome|website|web|kholo|dikhao|choopinchu|chupinchu|on (?:amazon|flipkart|youtube))\\b");

    /** "Gold rate today", "cricket score": wants the number said, not a page. query = what would be searched. */
    static boolean asksNumber(String heard, String query) {
        String t = tidy(heard);
        return query != null && !WANTS_PAGE.matcher(t).find() && !AND_DO.matcher(t).find() && (NUMBER.matcher(tidy(query) + " " + t).find() || general(heard, false) || general(query, false));
    }

}
