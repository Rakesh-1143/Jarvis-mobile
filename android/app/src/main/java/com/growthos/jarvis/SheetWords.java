package com.growthos.jarvis;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What the owner says about his Google Sheet: "open my sales sheet", "fill the sheet with sales 5000", "sheet mein sales 5000 likho",
 * "sheet lo sales 5000 rayi", "remind me to fill the sheet every day at 9 pm". {@link #parse} answers {"INFO", "moto14:sheet",
 * "kind|name|words"}: kind is open, fill, set, new, read, undo, list, use, forget, nodelete, give, tab, setup, remind, remindoff or remindwhen;
 * name is which sheet ("" when none was said).
 *
 * How: the words that stand for the sheet ("in my sales sheet", "sales sheet lo") are found first and become one letter, S (the sheet),
 * I (in, into, to, on the sheet) or O (of, from, for the sheet). The rules below then only look at the verb around it, in any order.
 * Writing for another day ("yesterday's sales") is not taken: Jarvis writes in today's row only, so it would be a wrong number.
 * Plain Java (SheetWordsTest).
 */
final class SheetWords {
    private SheetWords() { }

    static final String TARGET = "moto14:sheet";

    // ---------- the words for the sheet ----------

    private static Set<String> set(String words) { return new HashSet<>(Arrays.asList(words.split(" "))); }

    private static final Set<String> DET = set("the my our a an another this that these your his her their mera meri mere apni apna apne hamari hamara naa na maa ee aa ye yeh yah");
    private static final Set<String> THIS = set("this that these ye yeh yah is ee idi");
    private static final Set<String> NEW_ONE = set("a an another");
    private static final Set<String> INTO = set("in into to on onto inside"), OF = set("from of for at with by about");
    /** After the word sheet: "sheet lo", "sheet mein", "sheet ki" (to, or of), "sheet ni". */
    private static final Set<String> LO = set("lo loki lona mein me main mai men pe par andar ki ku kee"), KA = set("ka ke"), NI = set("ni nu ko");
    /** Words that are never part of a sheet's name when nothing like "the" or "my" stands before it. */
    private static final Set<String> NOT_NAME = set("open show me fill update write add put use forget remove delete undo read see check view launch start what what's whats is are was were which connect setup set up link pair switch change go take "
            + "select choose pick edit correct make here here's remind reminder stop cancel when where who how kal aaj today daily roz roju ivvala ivala ko ki ka ke ku mein se lo ni baje pe par ani pm am every day and then or also send share print close create "
            + "save enter type note log record mark insert likho likh bharo bhar kholo khol do data columns column row rows tab have has does did i you it we get want in into to on from of for at with by about tell say list all complete down out erase clear empty "
            + "kaun kitni kitne kaunsi konsi enni em emi idi idigo no not don't dont karo cheyyi cheyi rayi pettu nimpu ask that's sorry entry entries turn off gantalaki gantalaku nundi nunchi store attach paste keep remember disconnect unlink revert copied copy modify fix install uninstall buy order download search explain find play close fold wash share email mail call message text whatsapp yaad dilana dilao dila gurtu gurthu mujhe naaku naku reminder nahi");
    /** "google sheet", "today's sheet", "new sheet": no name of a sheet. */
    private static final Set<String> NOISE = set("google excel g new kotha kotta nayi naya today today's todays own whole entire full online same wali wala waali vali vala daily's");
    /** Sheets that are no spreadsheet. */
    private static final Set<String> OTHER_SHEETS = set("bed cheat ice music rubber plastic metal steel paper baking rap dope iron glass plywood wooden cookie sun style tin aluminium aluminum asbestos mattress pillow bedroom fitted cotton rain share bottom foam acrylic");

    private static final Pattern SPREAD = Pattern.compile("\\bspread ?sheet"), EXCEL = Pattern.compile("\\bexcel (?:file|document)(s?)\\b"),
            GOOGLE = Pattern.compile("\\bgoogle (?:seat|shit|sheep|cheat|sheath|sit|chit|sheath|shirt)(s?)\\b"), JOINED = Pattern.compile("\\bsheet(lo|loki|ki|ku|ni|nu|lu)\\b");
    private static final Pattern START = Pattern.compile("^(?:(?:we need to|we have to|we want to|we should|you need to|you have to|you should|hey|ok|okay|please|pls|jarvis|kalki|boss|hello|can you|could you|will you|would you|can u|i want to|i want you to|i need to|i have to|i would like to|just|now|so|and|let's|lets|let us|help me to|help me|kindly|zara|jara|mujhe|mujhko|naaku|naku) )+");
    private static final Pattern END = Pattern.compile("(?<!\\b(?:from|to|with|in|for|se|nunchi|nundi))(?: (?:please|pls|jarvis|kalki|boss|for me|yaar|yar|ra|andi|right now|now))+$");
    /** "message ravi saying fill the sheet", "ravi ko bolo sheet bharo": for somebody else. */
    private static final Pattern TO_SOMEONE = Pattern.compile("^(?:send|message|msg|text|whatsapp|call|email|mail|sms|reply|share|forward|translate|search|(?:tell|ask|remind) (?!me\\b))|\\b(?:saying|bolo|bol do|bata do ki|cheppu ani|cheppandi|ani cheppu|cheyyamani cheppu) (?!S)");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final String DONE = "(?:filled|updated|complete|completed|done|empty|ready|open|working|connected)";
    private static final Pattern IS_DONE = Pattern.compile("^is .*\\b" + DONE + "\\b");

    /** One sentence with the sheet found in it. */
    private static final class Said {
        /** The sentence with S, I or O for the sheet. */
        String s = "";
        String name = "", det = "";
        boolean many, google, those, renew;
    }

    private static Said find(String t) {
        String[] w = t.split(" ");
        int at = -1, last = -1;
        for (int i = 0; i < w.length; i++) if (w[i].equals("sheet") || w[i].equals("sheets")) { if (at < 0) at = i; last = i; }
        if (at < 0) return null;
        if (last > at + 1 && !w[last].equals("sheets") && (w[last - 1].equals("the") || w[last - 1].equals("my")) && INTO.contains(w[last - 2])) at = last; // "write sheet price 50 in the sheet"
        if (at > 0 && OTHER_SHEETS.contains(w[at - 1]) || at + 1 < w.length && (w[at + 1].equals("music") || w[at + 1].equals("of") || w[at + 1].equals("metal"))) return null;
        Said r = new Said();
        r.many = w[at].equals("sheets");
        int from = -1;
        for (int k = at - 1, n = 0; k >= 0 && n < 5; k--, n++) {
            if (DET.contains(w[k])) { from = k; break; }
            if (w[k].equals("is") && n <= 1 && !IS_DONE.matcher(t).find() && (k == 0 || !Pattern.matches("what|which|this|here|when|it|where|there|that|who|how|ye|yeh|.*ly", w[k - 1]))) { from = k; break; }
            if (INTO.contains(w[k]) || OF.contains(w[k]) || Character.isDigit(w[k].charAt(0))) break;
        }
        int name = from + 1;
        if (from < 0) {
            name = at;
            while (name > 0 && at - name < 4 && !NOT_NAME.contains(w[name - 1]) && !Character.isDigit(w[name - 1].charAt(0)) && !INTO.contains(w[name - 1]) && !OF.contains(w[name - 1])) name--;
        } else r.det = w[from];
        int before = from < 0 ? name : from, after = at + 1;
        char mark = 'S';
        if (before > 0 && INTO.contains(w[before - 1])) { mark = 'I'; before--; if (before > 0 && w[before - 1].equals("in") && w[before].equals("to")) before--; }
        else if (before > 0 && OF.contains(w[before - 1])) { mark = 'O'; before--; }
        if (after < w.length && after + 1 == w.length && w[after].equals("lo") && THIS.contains(r.det)) { /* "ye sheet lo": take this sheet */ }
        else if (after < w.length && LO.contains(w[after])) { mark = 'I'; after++; }
        else if (after < w.length && KA.contains(w[after])) { mark = 'O'; after++; if (after < w.length && w[after].equals("andar")) { mark = 'I'; after++; } }
        else if (after < w.length && NI.contains(w[after])) after++;
        String rest = join(w, after, w.length);
        // "notes good day sheet lo rayi": two words or more before it and nothing but the verb after it are what to write, not a name.
        if (from < 0 && mark == 'I' && before == 0 && at - name > 1 && ONLY_VERB.matcher(rest).matches()) { before = at; name = at; }
        if (from < 0 && at - name > 3) { before = at; name = at; }
        StringBuilder b = new StringBuilder();
        for (int i = name; i < at; i++) {
            if (w[i].equals("google") || w[i].equals("g")) r.google = true;
            if (Pattern.matches("new|kotha|kotta|nayi|naya", w[i])) r.renew = true;
            if (!NOISE.contains(w[i])) b.append(b.length() == 0 ? "" : " ").append(w[i]);
        }
        r.name = b.toString();
        r.those = THIS.contains(r.det);
        r.s = (join(w, 0, before) + " " + mark + " " + rest).trim().replace(mark + " ,", String.valueOf(mark)).replace(", " + mark, String.valueOf(mark));
        return r;
    }

    private static String join(String[] w, int from, int to) { return from >= to ? "" : String.join(" ", Arrays.asList(w).subList(from, to)); }

    // ---------- verbs ----------

    private static final String TDO = "(?:cheyyi|cheyi|chey|cheyyu|cheyu|cheyandi|cheyyandi|chesey|cheseyi|cheseyyi|chesi pettu|cheyyara|cheyyava|cheyali|cheyyali|cheddam|cheseddam|chestava|chesthava|chestara|chei)";
    private static final String HDO = "(?:karo|kar do|kardo|kar dena|karna|karna hai|karni hai|kar dijiye|kijiye|kariye|kar de|karde|kar)";
    private static final String DO = "(?:" + TDO + "|" + HDO + ")";
    private static final String ENGLISH_VERB = "(?:add|enter|fill|fill up|note|save|update|write|type|record|log|mark|entry|insert|feed)";
    /** Write it, at the end of a Hindi or Telugu sentence. */
    private static final String WRITE = "(?:likho|likh do|likhdo|likh dena|likhna hai|likhna|likh lo|likh|daalo|dalo|daal do|dal do|daldo|daal dena|dal dena|daal|bharo|bhar do|bhardo|bhar dena|bharna hai|bharni hai|bharna|bhar|daaliye|bharte hain|bhariye|likhiye|lagao|laga do|lagana|jodo|jod do|rakho|rakh do|chadhao|chadha do"
            + "|rayi|raayi|vrayi|vraayi|raasuko|rasuko|raasko|ekkinchu|ekkinchandi|cherchu|nimputava|rayyi|rayee|raay|ray|rai|rayandi|raayandi|raseyi|raaseyi|rasey|raasey|rasi pettu|raasi pettu|rayali|raayali|nimpu|nimpandi|nimpey|nimpeyi|nimpi|nimpo|nimpoo|nimbu|nimpali|pettu|pettandi|pettey|petteyi|veyyi|veyi|vey|veyandi|" + ENGLISH_VERB + " " + DO + ")";
    private static final Pattern ONLY_VERB = Pattern.compile(WRITE);
    private static final String PUT = "(?:add|write down|write|right|put down|put in|put|enter|fill in|fill up|fill out|fill|note down|note|log|record|type in|type|save|insert|update|mark|store|jot down|include|input|feed in|feed)";
    private static final String CHANGE = "(?:change|correct|make|set|edit|modify|replace|fix|alter)";
    /** Change it, at the end of a Hindi or Telugu sentence. */
    private static final String MAKE_IT = "(?:change " + DO + "|correct " + DO + "|edit " + DO + "|badlo|badal do|badaldo|badal dena|badal|sahi " + HDO + "|theek " + HDO + "|thik " + HDO + "|bana do|banao|karo|kar do|kardo|kar dena|marchu|maarchu|marchandi|maarchandi|marcheyi|maarcheyi|marchey|maarchey|" + TDO + ")";
    private static final String SH = "[SIO]";
    private static final String TODAY = "(?: (?:for today|today|aaj (?:ka|ke|ki)|aaj|ivvala|ee ?roju|yet|already))*";

    private static final Pattern DAY_FIRST = Pattern.compile("^(?:aaj (?:ki|ka|ke)|aaj|ivvala|ivala|ivvalti|ivalti|ee ?roju|today's|today) (?=[SI]\\b)");
    /** Another day's row: never written. */
    private static final Pattern OTHER_DAY = Pattern.compile("^(?:yesterday|yesterday's|yesterdays|tomorrow's|ninnati|ninna|monna|kal (?:ka|ki|ke)|kal)\\b|\\b(?:for|from|of|on) (?:the )?(?:yesterday|tomorrow|day before|last |(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b)|\\b(?:yesterday|ninna)$");
    private static final Pattern QUESTION = Pattern.compile("^(?:what|what's|whats|which|who|whom|when|where|why|how|is|are|was|were|do|does|did|can|could|should|tell|show|read|kya|kitna|kitne|kitni|kab|kaun|kahan|entha|enta|enti|emi|eppudu|evaru|ekkada|enduku|open|send|share|search|play|call|message|copy|find|remind|delete|remove|print|download|email|mail|forget|don't|dont|do not|not|a|there|use)\\b");

    // ---------- opening, choosing ----------

    private static final Pattern OPEN = Pattern.compile("^(?:open up|open|launch|show me|show|view|see|check|display|bring up|pull up|look at|have a look at|let me see|visit) [SO](?: up| link| file| page| app| (?:in|on|with) (?:the |my )?(?:chrome|browser|google sheets|sheets app|phone|screen|mobile|drive|google drive))?$"
            + "|^(?:go|take me|jump|get) I$"
            + "|^S (?:kholo|khol do|kholdo|khol dena|khol dijiye|kholiye|kholna|khol|dikhao|dikha do|dikhana|dikhaiye|dikha|open " + DO + "|open|teruvu|terichu|teruvandi|teravu|teruchu|tericheyi|chupinchu|choopinchu|chupinchandi|chupinchava|chudali|chudu|choodu|dekhni hai|dekhna hai|show " + DO + ")$"
            + "|^(?:kholo|khol do|dikhao|open " + DO + "|chupinchu|terichu|teruvu) S$");
    private static final Pattern OPEN_AND_FILL = Pattern.compile("^(?:open|go to) S (?:and|then|and then) (?:fill|write|update|add|put|enter|type|mark|note|record|log)(?: in| up| down)?(?: it| that| in it| there)?(?: with)?(?: (.+))?$|^S (?:khol ke|kholke|khol kar|open karke|terichi|open chesi|(?:kholo|khol do|open " + DO + "|open|teruvu) (?:aur|aur phir|phir|mariyu|and|and then|then|tarvata))(?: usme| us me| us mein| isme| andulo)? (?:(.+) )?" + WRITE + "$");
    private static final Pattern USE = Pattern.compile("^(?:use|select|choose|pick|work with|work on|start using) S(?: (?:from now on|from now|from now onwards|instead|today|for this))?$|^(?:switch|change|move|shift|swap|work)(?: over| back)? I$|^(?:change|switch) S$"
            + "|^(?:make|set|keep) S (?:as )?(?:the |my |your )?(?:default|main|current|active)(?: sheet| one)?$"
            + "|^S (?:(?:use|select|choose|pick|change) " + DO + "|vaadu|vadu|vaadandi|vadandi|istemal " + HDO + "|badlo|badal do|marchu|maarchu)$|^I (?:jao|chalo|maaru|maru|marandi|vellu|switch " + DO + ")$");
    private static final Pattern FORGET = Pattern.compile("^(?:forget about|forget|stop using|disconnect|unlink|unpair) S(?: (?:from|in) (?:jarvis|kalki|you|your list|your memory|my phone|here))?$"
            + "|^(?:remove|delete|take|drop|clear|disconnect) S (?:off |from |out of )+(?:jarvis|kalki|your list|your memory|you|here|my jarvis|the list|the app|this app)(?: app| list| memory)?$|^(?:remove|take|drop|disconnect|delete) S from$"
            + "|^S (?:bhool jao|bhul jao|bhool ja|marchipo|marichipo|marchipondi|marichipondi|jarvis (?:se|nunchi|nundi) (?:hatao|hata do|remove " + DO + "|teeseyi|teesey|tiseyi|delete " + DO + "))$");
    private static final Pattern NO_DELETE = Pattern.compile("^(?:delete|remove|erase|clear out|clear|clean|empty|trash|destroy|wipe|reset)(?: (?:everything|all|all data|all the data|the data|data|all rows|all the rows|the rows|the whole|(?:the |my )?(?:[a-z0-9]+ ){1,3}?(?:column|row|rows|tab)|(?:the )?(?:row|column) [a-z0-9]+))? " + SH + "(?: (?:from|in) (?:my )?(?:google )?drive| completely| permanently| fully| forever)?$"
            + "|^" + SH + " (?:delete " + DO + "|hatao|hata do|mita do|mitao|udao|uda do|(?:saaf|clear|khali|remove) " + DO + "|teeseyi|teesey|tiseyi|teesiveyi)$");
    private static final Pattern GIVE_THIS = Pattern.compile("^(?:add|use|take|save|connect|link|keep|remember|attach|store|work with|start using|learn|set up|setup|pair|pick|get|paste) S(?: link)?(?: (?:to (?:jarvis|kalki|you|your list|my sheets|my list|the list|my jarvis|your memory|it)|for (?:you|this|today)|here|from now on|from now|also|too|as my sheet|i copied|which i copied|with (?:jarvis|you)))*$"
            + "|^S (?:yaad rakho|yaad rakh lo|gurth?u pettuko|hai|lo|le lo|lelo|le|teesuko|teesko|tisuko|teeskondi|jodo|jod do|rakho|rakh lo|vaadu|vadu|pettuko|(?:add|use|save|connect|link) " + DO + ")$");
    private static final Pattern GIVE = Pattern.compile("^(?:add|attach|take) S(?: link)?(?: (?:to (?:jarvis|kalki|you|your list|my sheets|the list|my jarvis)|here|for you|also|too|i copied))*$|^(?:save|paste|use|copy|here|add|take) S link(?: i copied| i shared| which i copied)?$"
            + "|^(?:this is|this one is|that is|that's|here is|here's|heres|here|ye|yeh|ye hai|yeh hai|ye lo|yeh lo|idi|idigo|idhi|idhigo) S(?: link)?(?: hai| undi| for you| i copied| (?:i want|that|which|where|to fill|to use|you have to|you should)\\b.*)?$"
            + "|^(?:i|i have|i've|i just|i have just) (?:copied|shared|sent|sent you|given you|given|pasted) S(?: link)?(?: to you| with you)?$|^S link(?: is| has been)?(?: copied| ready| copy kiya| copy chesanu)$"
            + "|^(?:this is|here is|here's|take|use|add|save|paste|i copied|i have copied|copied)(?: the| this| my)? link [OI]$"
            + "|^S (?:lo|le lo|lelo|teesuko|teesko|tisuko|jodo|jod do|(?:add) " + DO + ")$");
    private static final Pattern SETUP = Pattern.compile("^(?:connect|link|pair|set up|setup|set|configure|integrate)(?: up)?(?: (?:my|the) google account)? [SI](?: up| setup)?(?: (?:to|with|in|for|on)(?: (?:jarvis|kalki|you|me|my phone|this phone|the app|my jarvis))?)?$"
            + "|^(?:start |do |open |begin |the )?S (?:setup|set up|connection|connect|pairing)(?: " + DO + "| steps| help| screen| page)?$|^how (?:do i|to|can i|do you|should i) (?:connect|link|pair|set up|setup) S\\b.*$");
    private static final Pattern LIST = Pattern.compile("^(?:what|which|how many)(?: all)? S(?: (?:do|did|have|are|can|is|will|has) .*| connected)?$|^do you (?:have|know|remember) S$"
            + "|^(?:kaun kaun|kaun|kitni|kitne|enni|em|emi|emi emi|konsi|kaunsi)(?: si| se)? S (?:hai|hain|unnayi|unnay|undi|he|connected hai|connect hai|unnayi neeku)$");
    /** Only for "sheets". */
    private static final Pattern LIST_MANY = Pattern.compile("^(?:(?:show me|show|list|tell me|read|say|name|what are|which are|what's|display)(?: all| out| about)*(?: of)? )?(?:all )?S(?: names?| list| you have| you know| are there)?$"
            + "|^S (?:batao|bata do|dikhao|dikha do|(?:kaun kaun )?(?:si |se )?(?:hai|hain)|kitni hai|kitne hain|kaun kaun si hai|list|cheppu|chepu|chupinchu|choopinchu|enni unnayi|unnaya|emi unnayi|em unnayi|enti)$");
    private static final Pattern WHAT_IS_MY = Pattern.compile("^(?:what is|what's|which is|what are) S$");

    private static final String TAB_VERB = "(?:use|open|select|choose|go to|switch to|change to|move to|pick|show me|show|work in|work on)";
    private static final Pattern TAB = Pattern.compile("^" + TAB_VERB + " (?:the |my )?(.+?) tab " + SH + "$|^" + TAB_VERB + " tab (.+?) " + SH + "$|^" + TAB_VERB + " S tab (.+)$"
            + "|^I (?:use |open |go to |switch to |select |choose )?(?:the )?(.+?) tab(?: (?:ni |ko |ki |pe |par )?(?:kholo|khol do|(?:open|use|select|switch) " + DO + "|vaadu|vadu|maaru|maru|jao|chalo|teruvu|terichu|vellu))?$"
            + "|^(?:change|switch|set|move) (?:the )?tab(?: " + SH + ")? to (?:the )?(.+?)(?: tab)?(?: " + SH + ")?$|^(?:change|switch|set) S tab to (?:the )?(.+?)(?: tab)?$");
    private static final Pattern TABS = Pattern.compile("^(?:what|which|how many)(?: all)? tabs? (?:.*)?" + SH + "(?: .*)?$|^(?:show me|show|list|tell me|read|what are|change|switch)(?: all)?(?: the| my)? tabs? " + SH + "$|^change S tab$");
    private static final Pattern SHEET_TWO = Pattern.compile("^(?:use|open|select|choose|go to|switch to) S (?:number )?(\\d|one|two|three|four|five)$|^(?:switch|go|change) I (?:number )?(\\d|one|two|three|four|five)$");

    // ---------- reading ----------

    private static final Pattern READ = Pattern.compile("^(?:read out|read me|read|speak|tell me) S(?: out| aloud| loudly| to me)*" + TODAY + "$"
            + "|^(?:(?:tell me |show me |read )?(?:what's|whats|what is|what was|what all is|what all)|what do i have|what have i got|(?:is there )?anything|what (?:all )?(?:did|have) (?:i|you|we) (?:write|written|wrote|fill|filled|put|add|added|enter|entered|save|saved)|what i (?:wrote|filled|put|added|entered))(?: written| filled| there| saved| entered)?(?: today)? I" + TODAY + "$"
            + "|^(?:did|have|has) (?:i|you|we|jarvis)(?: already)? (?:fill|filled|update|updated|complete|completed|write|written|finish|finished|entered|enter)(?: in| up| anything| data)? " + SH + TODAY + "$|^is S " + DONE + TODAY + "$"
            + "|^(?:what's|whats|what is|what are|what was|how much|how much is|how much was|how many|tell me|show me) (?:today's|todays) .+ [IO]$|^(?:what's|whats|what is|what are|what was|how much is|how much|how many|tell me) .+ [IO] (?:for today|today)$|^(?:how much|how many|what is|what's) .+ today [IO]$|^I" + TODAY + " .+ (?:kitna|kitni|kitne|entha|enta)(?: hai| hain| undi| hua| ayindi)?$"
            + "|^[SI] (?:padho|padh do|padh ke sunao|padhke sunao|padhkar sunao|padh|padhna|sunao|suna do|read " + DO + "|chaduvu|chadavu|chadhuvu|chadivi cheppu|chadivi vinipinchu|chaduvandi|vinipinchu)$"
            + "|^I" + TODAY + " (?:kya kya|kya) (?:hai|he|likha hai|bhara hai|likha|bhara|dala hai)" + TODAY + "$|^(?:kya|kya kya) (?:hai|likha hai) I$"
            + "|^I" + TODAY + " (?:emundi|emi undi|em undi|enti undi|emunnayi|emi unnayi|em unnayi|em unnay|emi rasanu|em rasanu|emi rasavu|em rasav|enti)" + TODAY + "$");
    private static final String LAST_ROW = "(?:last|latest|final|aakhri|akhri|aakhiri|chivari|previous) (?:row|line|entry|record|raw|rows|item)";
    private static final String SAY = "(?:padho|padh do|padh ke sunao|sunao|suna do|batao|bata do|dikhao|kya hai|kya he|kya thi|enti|chaduvu|chadavu|cheppu|chepu|chupinchu|read " + DO + ")";
    private static final Pattern READ_LAST = Pattern.compile("^(?:(?:read out|read me|read|show me|show|tell me|say|what's in|what is in|what was in|what's|whats|what is|what was)(?: the| my)? )?" + LAST_ROW + " " + SH + "$|^" + SH + " " + LAST_ROW + "(?: " + SAY + ")?$"
            + "|^(?:what is|what's|what was) the last (?:thing|one) (?:i|you) (?:wrote|filled|put|added|entered|did) I$|^what did (?:i|you) (?:last|lastly) (?:write|fill|put|add|enter) I$|^what did (?:i|you) (?:write|fill|put|add|enter) last I$");
    private static final Pattern READ_LAST_ALONE = Pattern.compile("^(?:read out|read me|read|what's in|what is in|what's|what is|what was|tell me)(?: the| my)? last row$");
    private static final String COLUMNS = "(?:column names?|columns?|headings?|headers?|coloumns?|colums|column headings?|fields)";
    private static final Pattern READ_COLUMNS = Pattern.compile("^(?:(?:what are|what's|whats|what is|which are|tell me|read out|read me|read|show me|show|list|say|name)(?: all| me)?(?: the| my)? )?" + COLUMNS + "(?: are| that are)?(?: there| present)? " + SH + "$"
            + "|^(?:what|which|how many)(?: all)? " + COLUMNS + "(?: (?:are|is|do|does|has|have|did))?(?: i| we| you)?(?: have| has| there)? " + SH + "(?: have| has| got| contain)?$"
            + "|^" + SH + "(?: (?:kya kya|kya|kaun kaun|kaun|se|si|kitne|kitni|em|emi|enni|ye|all))* " + COLUMNS + "(?: (?:kya|kaun|hai|hain|he|se|batao|bata do|padho|sunao|dikhao|ke naam|enti|emiti|cheppu|chepu|chaduvu|chupinchu|unnayi|unnay|undi|em|emi|enni|kitne))*$");
    private static final Pattern READ_COLUMNS_ALONE = Pattern.compile("^(?:what are|read|read out|tell me|list)(?: all)?(?: the| my) (?:columns|column names)$");

    // ---------- taking back ----------

    private static final String YOU_WROTE = "you(?:'ve| have| had)?(?: just)? (?:wrote|written|added|filled|put|entered|did|done|updated|changed|made)(?: now| just now| last)?";
    private static final Pattern UNDO = Pattern.compile("^(?:undo|revert|take back|reverse|roll back|cancel|remove|delete|erase|clear|take out|get rid of) (?:(?:what|whatever|that|the thing|everything|the thing that|it) " + YOU_WROTE + "|(?:the |my |your |that |this )?(?:last|latest|previous|recent) (?:change|changes|entry|entries|write|writing|update|row|edit|thing|line|record|one|value|raw)(?: " + YOU_WROTE + ")?) " + SH + "$"
            + "|^(?:undo|revert|take back|reverse|roll back)(?: (?:the |my |your )?(?:change|changes|entry|write|writing|update|edit|that|this|it))? " + SH + "(?: (?:change|changes|entry|update|edit|write))?$"
            + "|^" + SH + " (?:undo|revert)(?: " + DO + ")?$|^" + SH + " (?:last|aakhri|akhri|chivari) (?:entry|row|change|line)(?: ko| ni)? (?:undo|delete|cancel|remove|wapas) " + DO + "$|^" + SH + " (?:last|aakhri|akhri|chivari) (?:entry|row|change|line)(?: ko| ni)? (?:hatao|hata do|mita do|mitao|teeseyi|teesey|tiseyi)$"
            + "|^I (?:tumne |aapne )?(?:abhi )?jo (?:tumne |aapne |abhi )?(?:likha|bhara|dala|daala|add kiya)(?: hai| tha| wo| woh| usko)* (?:hatao|hata do|mita do|mitao|nikalo|nikal do|(?:delete|wapas|undo|remove) " + HDO + ")$"
            + "|^I (?:nuvvu |meeru )?(?:rasindi|raasindi|rasinadi|raasinadi|rasinavi|add chesindi|pettindi|nimpindi)(?: ni)? (?:teeseyi|teesey|tiseyi|teesiveyi|(?:delete|undo|remove|cancel) " + TDO + ")$");

    // ---------- writing ----------

    private static final String NEW_ROW = "(?:(?:a|an|one|the) )?(?:(?:brand new|new|another|one more|extra|next|fresh|separate) (?:row|line|entry|record|raw)|row|record)";
    private static final String AFTER_ROW = "(?: (?:with|saying|as|having|and (?:write|put|add|enter|fill)|that has))?";
    private static final Pattern NEW = Pattern.compile("^(?:add|insert|create|make|put|write|start|enter|give)(?: me)? " + NEW_ROW + " " + SH + AFTER_ROW + "(?: (.+))?$|^(?:add|insert|create|make|put|write|start|enter) " + NEW_ROW + AFTER_ROW + " (.+) I$"
            + "|^" + PUT + " (.+) (?:as|in|on|into|to) " + NEW_ROW + " " + SH + "$|^I (?:add|insert|create|make|put|write|start) " + NEW_ROW + AFTER_ROW + "(?: (.+))?$|^(?:new|another) (?:row|line|entry) I" + AFTER_ROW + "(?: (.+))?$"
            + "|^I (?:ek |oka )?(?:nayi|naya|nai|naye|new|kotta|kotha|inko|inkoka|aur ek|ek aur|marokka|maro) (?:row|line|entry)(?: lo| mein| me| ko| ni)?(?: " + WRITE + "| banao| bana do)?(?: (.+?))?(?: " + WRITE + ")?$");
    private static final Pattern NEW_ALONE = Pattern.compile("^(?:add|insert|create|start) (?:a |one )?(?:new |another )row" + AFTER_ROW + "(?: (.+))?$");

    private static final String NO_THING = "(?:something|some data|some values|some details|some entries|data|the data|my data|today data|today's data|todays data|details|the details|today's details|my details|an entry|a entry|entry|entries|one entry|today's entry|today entry|my entry|the entry|a note|values|the values|numbers|the numbers|today's numbers|everything|it|this|that|these|stuff|all|all columns|all the columns|things|the things|my things|em|emi|emaina|edo|kya|kuch|kuch bhi)";
    private static final Pattern GENERIC = Pattern.compile("^" + NO_THING + "$");
    private static final Pattern FILL_BARE = Pattern.compile("^(?:fill in|fill up|fill out|fill|update|complete|finish|do|write in|write|type in|type|enter|feed|add|put) " + SH + "(?: up| in| out)?" + TODAY + "$"
            + "|^(?:" + PUT + "|make|do|give) " + NO_THING + " [IS]" + TODAY + "$|^(?:start|continue) (?:filling|writing|updating)(?: in)? " + SH + "$|^ask me (?:for |about )?(?:the )?(?:values|data|details|numbers) [IO]$|^ask me (?:and|to) fill S$"
            + "|^" + SH + TODAY + " (?:" + WRITE + "|fill|update)" + TODAY + "$|^" + WRITE + TODAY + " [SI]$");
    private static final Pattern FILL_WITH = Pattern.compile("^(?:fill in|fill up|fill out|fill|update|complete) [SI]" + TODAY + "(?: (?:with|as|by|saying|that|to|like|and (?:write|put|add|enter)|by (?:adding|writing|putting)))? (.+)$"
            + "|^(?:bharo|nimpu|fill " + DO + "|update " + DO + ") S (.+)$|^" + SH + TODAY + " (?:bharo|bhar do|nimpu|nimpandi|(?:fill|update) " + DO + ") (.+)$");
    private static final Pattern NOT_WORDS = Pattern.compile("^(?:for|on|in|at|every|and|then|when|if|from|before|after|daily|once|until|later|tomorrow|automatically|myself|by myself|properly|correctly)\\b");
    private static final Pattern PUT_IN = Pattern.compile("^" + PUT + " (.+) I" + TODAY + "$|^I" + TODAY + " " + PUT + "(?: that| down)? (.+)$|^I" + TODAY + " " + WRITE + " (.+)$|^" + WRITE + " (.+) I$|^(.+) " + WRITE + " I$");
    private static final Pattern PUT_END = Pattern.compile("^I" + TODAY + " (.+?) " + WRITE + "$|^(.+) I (?:" + WRITE + ")$");
    /** With no "in" or "lo" said ("sheet sales 5000 add cheyyi"), or no verb ("sales 5000 in the sheet"): only when there is a number. */
    private static final Pattern PUT_NUMBER = Pattern.compile("^S" + TODAY + " (.+?) " + WRITE + "$|^(.+) S " + WRITE + "$|^" + PUT + " (.+) S$|^I" + TODAY + " (.+)$|^(.+) I" + TODAY + "$");
    /** "sales 5000 put in the sheet". */
    private static final Pattern PUT_LAST = Pattern.compile(" (?:(?:and )?(?:put|add|write|enter|fill|save|note|update)(?: it| that| this)?)$");
    private static final Pattern LEAD_WORDS = Pattern.compile("^(?:(?:that|today's|todays|today|aaj ka|aaj ke|aaj ki|aaj|ivvala|ivala|ivvalti|ee ?roju|the|my|me as|me|myself|entry of|an entry of|an entry for|entry|:|,|as|like|down|(?:it|it to|it as)(?= \\d)) )+");
    private static final Pattern TAIL_WORDS = Pattern.compile("(?: (?:for today|for the day|aaj|ivvala|ee ?roju|,|as well|also|too|ani))+$|(?<=\\d) today$");

    private static final Pattern SET_TO = Pattern.compile("^(?:" + CHANGE + "|update) (?:the )?(.+) " + SH + " (?:to|as|into|with|from .+ to) (.+)$");
    private static final Pattern SET = Pattern.compile("^(?:change|correct|set|edit|modify|replace|fix|alter) (.+) [IO]" + TODAY + "$|^make (.*\\d.*|.+ (?:to|as) .+) I" + TODAY + "$|^update (.+ to .+) I" + TODAY + "$"
            + "|^(?:change|correct|edit|modify|fix) " + SH + "(?: and| with| in)? (.+)$|^I" + TODAY + " " + CHANGE + " (.+)$|^I" + TODAY + " update (.+ to .+)$");
    private static final Pattern SET_END = Pattern.compile("^I" + TODAY + " (.+?) " + MAKE_IT + "$|^(.+) I " + MAKE_IT + "$|^(.+) " + MAKE_IT + " I$");
    private static final Pattern SET_BARE = Pattern.compile("^(?:correct|edit|modify|fix|alter) S$|^(?:change|correct|edit|modify|fix) (?:something|a value|the value|an entry|the entry|a number|the data|it) [IO]$|^(?:make|do) (?:a|some) (?:change|changes|correction|corrections) [IO]$");
    private static final Pattern LOOKS = Pattern.compile("^(?:the )?(?:name|colou?r|font|format|title|theme|size|settings|permissions?|access|sharing)\\b");

    /** "add a tab to the sheet": no value. */
    private static final Pattern MAKES = Pattern.compile("^(?:an? |the |new |another |one )+(?:tab|column|chart|graph|formula|filter|picture|photo|image|border|table|heading)s?\\b");
    private static final Pattern TALK = Pattern.compile("\\b(?:what|which|why|how do|how to|tutorial|formula for|function|google sheets|shopping list)\\b");

    // ---------- the parser ----------

    /** {"INFO", "moto14:sheet", "kind|name|words"}, or null for any other sentence. */
    static String[] parse(String t) {
        if (t == null || !(t.contains("sheet") || t.contains(" row") || t.contains(" column") || t.contains("google s") || t.contains("google c") || t.contains("excel f")) || t.length() > 240) return null;
        String s = t.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replace('|', ' ');
        s = Pattern.replaceAll(s, "\\b([ap])\\.\\s?m\\b\\.?", "$1m", "[.?!]+(?= |$)", "", ",(?= |$)", " ,", "\\bthees", "tees", "\\btiseyyi\\b", "tiseyi", "\\s+", " ").trim();
        s = END.matcher(START.matcher(s).replaceFirst("")).replaceFirst("");
        if (TO_SOMEONE.matcher(s).find()) return null;
        if (!s.contains("sheet") && !s.contains("google ") && !s.contains("excel ")) {
            if (READ_LAST_ALONE.matcher(s).matches()) return answer("read", "", "last");
            if (READ_COLUMNS_ALONE.matcher(s).matches()) return answer("read", "", "columns");
            Matcher m = NEW_ALONE.matcher(s);
            return m.matches() ? answer("new", "", words(first(m))) : null;
        }
        s = EXCEL.matcher(SPREAD.matcher(s).replaceAll("sheet")).replaceAll("excel sheet$1");
        s = JOINED.matcher(GOOGLE.matcher(s).replaceAll("google sheet$1")).replaceAll("sheet $1");
        Said r = find(s);
        if (r == null) return null;
        // "open google sheets", "update sheets": the app, not his sheet.
        boolean app = r.many && r.det.isEmpty() && r.name.isEmpty();
        boolean asks = REMIND.matcher(r.s).find();
        if (asks || REPEATS.matcher(r.s).find()) {
            String[] a = app && !asks ? null : remind(r, asks);
            if (a != null || asks && !(r.s.startsWith("I ") || WRITES_FIRST.matcher(r.s).find())) return a;
        }
        return app ? app(r) : sheet(r);
    }

    /** "google sheets" with no "my" or "the": only connecting, listing and writing in it are about Jarvis. */
    private static String[] app(Said r) {
        if (r.s.contains("I")) { // "write sales 5000 in google sheets"
            String[] a = sheet(r);
            if (a != null && Pattern.matches("(?:fill|set|new)\\|.*", a[2])) return a;
        }
        if (SETUP.matcher(r.s).matches()) return answer("setup", "", "");
        return LIST.matcher(r.s).matches() && !r.google || LIST_MANY.matcher(r.s).matches() && !r.google && r.s.length() > 1 && !r.s.startsWith("show") ? answer("list", "", "") : null;
    }

    private static String[] sheet(Said r) {
        String s = r.s, n = r.name;
        boolean fresh = NEW_ONE.contains(r.det) || r.renew && n.isEmpty();
        Matcher m;
        if (UNDO.matcher(s).matches()) return answer("undo", n, "");
        if (FORGET.matcher(s).matches()) return answer("forget", n, "");
        if (NO_DELETE.matcher(s).matches()) return answer("nodelete", n, "");
        if (r.those && GIVE_THIS.matcher(s).matches() || GIVE.matcher(s).matches()) return answer("give", n, "");
        if (r.many && n.isEmpty() && (s.length() > 1 || !r.det.isEmpty()) && LIST_MANY.matcher(s).matches() || LIST.matcher(s).matches() || n.isEmpty() && !fresh && !r.det.isEmpty() && WHAT_IS_MY.matcher(s).matches()) return answer("list", "", "");
        if ((m = SHEET_TWO.matcher(s)).matches()) return answer("tab", n, "sheet" + Spoken.numbers(first(m)));
        if (TABS.matcher(s).matches()) return answer("tab", n, "");
        if ((m = TAB.matcher(s)).matches()) return answer("tab", n, first(m).trim());
        if (SETUP.matcher(s).matches()) return answer("setup", n, "");
        if (!fresh && OPEN.matcher(s).matches()) return answer("open", n, "");
        if ((m = OPEN_AND_FILL.matcher(s)).matches()) return fill(n, first(m));
        if (!fresh && !(r.many && n.isEmpty()) && USE.matcher(s).matches()) return answer("use", n, "");
        if (READ_COLUMNS.matcher(s).matches()) return fresh ? null : answer("read", n, "columns");
        if (READ_LAST.matcher(s).matches()) return answer("read", n, "last");
        if (!fresh && READ.matcher(DAY_FIRST.matcher(s).replaceFirst("")).matches()) return answer("read", n, "today");
        s = DAY_FIRST.matcher(s).replaceFirst("");
        if ((m = NEW.matcher(s)).matches()) { String w = first(m); return OTHER_DAY.matcher(w).find() ? null : answer("new", n, words(w)); }
        if (FILL_BARE.matcher(s).matches()) return answer("fill", n, "");
        if (SET_BARE.matcher(s).matches()) return answer("set", n, "");
        if ((m = SET_TO.matcher(s)).matches()) return write("set", n, m.group(1) + " to " + m.group(2));
        if ((m = SET.matcher(s)).matches()) return LOOKS.matcher(first(m)).find() ? null : write("set", n, first(m));
        if ((m = FILL_WITH.matcher(s)).matches()) return NOT_WORDS.matcher(first(m)).find() ? null : fill(n, first(m));
        if ((m = PUT_IN.matcher(s)).matches() || (m = PUT_END.matcher(s)).matches()) return asks(s, first(m)) ? null : fill(n, first(m));
        if ((m = SET_END.matcher(s)).matches()) return asks(s, first(m)) ? null : write("set", n, first(m));
        if ((m = PUT_NUMBER.matcher(s)).matches()) { String w = PUT_LAST.matcher(first(m)).replaceFirst(""); return number(w) && !QUESTION.matcher(w).find() ? fill(n, w) : null; }
        return null;
    }

    /** The sentence itself begins as a question or another job ("play songs sheet lo ..."); words to write may begin as they like. */
    private static boolean asks(String s, String w) { return s.startsWith(w) && QUESTION.matcher(w).find(); }

    private static boolean number(String w) { return DIGIT.matcher(w).find() || DIGIT.matcher(Spoken.numbers(w)).find() || NumberWords.digits(w) != null; }

    private static String[] fill(String name, String w) { return write("fill", name, w); }

    private static String[] write(String kind, String name, String w) {
        if (OTHER_DAY.matcher(w).find() || MAKES.matcher(w).find() || TALK.matcher(w).find()) return null;
        return answer(kind, name, words(w));
    }

    /** What is to be written, without "today's" and the like; "" for "something" or "the data". */
    private static String words(String w) {
        w = w.trim();
        if (GENERIC.matcher(w).matches()) return "";
        w = TAIL_WORDS.matcher(LEAD_WORDS.matcher(w).replaceFirst("")).replaceFirst("").trim();
        return GENERIC.matcher(w).matches() ? "" : w.replace(" ,", ",");
    }

    /** The first group that took part, "" when none did. */
    private static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return "";
    }

    private static String[] answer(String kind, String name, String words) { return new String[]{"INFO", TARGET, kind + "|" + name + "|" + words}; }

    // ---------- reminders ----------

    private static final Pattern REMIND = Pattern.compile("\\b(?:remind|reminds|reminding|reminder|reminders|remainder|remainders|yaad(?! rakh)|gurth?u(?! pettuk)|gurtuku|ask me|alert me|notify me|remember me)\\b");
    private static final Pattern REPEATS = Pattern.compile("\\b(?:every|everyday|daily|each|roz|rozana|roj|roju|har|prati|prathi|weekdays|nightly)\\b");
    private static final Pattern WRITES_FIRST = Pattern.compile("^" + PUT + " (?!(?:an? |the |my )?(?:daily )?(?:reminder|remainder|alert)\\b)(?!S )");
    private static final String REMINDER = "(?:reminders?|remainders?|alerts?|notifications?)";
    private static final Pattern REMIND_OFF = Pattern.compile("^(?:stop|cancel|delete|remove|turn off|switch off|disable|clear|end|no more|erase|close)(?: all)?(?: the| my)?(?: daily| everyday| every day)? S " + REMINDER + "$|^(?:turn|switch) S " + REMINDER + " off$"
            + "|^(?:stop|cancel|delete|remove|turn off|switch off|disable|clear|end)(?: the| my)?(?: daily)? " + REMINDER + "(?: (?:to|for|about|of))*(?: (?:fill|filling|update|updating|write|fill in|write in))? " + SH + "$"
            + "|^(?:stop|don't|dont|do not|no need to|quit|never) (?:remind|reminding)(?: me)?(?: daily| every day| everyday)?(?: (?:to|about|for|of))?(?: (?:fill in|fill|filling|update|updating|write in|write))? " + SH + "(?: (?:every day|everyday|daily|anymore|any more|again))*$"
            + "|^" + SH + " " + REMINDER + "(?: ni| ko)? (?:band " + HDO + "|band|hatao|hata do|(?:cancel|off|stop|delete|remove) " + DO + "|aapu|apu|aapeyi|aapey|aapandi|aapesey|teeseyi|teesey|tiseyi|vaddu|vadhu|nahi chahiye|mat do|off|stop|cancel)$"
            + "|^" + SH + " .*\\b(?:yaad mat (?:dilana|dilao|dila)|gurt(?:h)?u (?:cheyyaku|cheyaku|cheyyoddu|cheyyakandi|cheyoddu))$");
    private static final Pattern REMIND_WHEN = Pattern.compile("^(?:when|when's|what time|at what time|what|what's)(?: is| are)?(?: the| my)?(?: daily)? S " + REMINDER + "(?: (?:set|on|time|for|at))*$|^(?:when|what time|at what time|which time) (?:will|do|would|are|is|did|have) (?:you|jarvis|i)\\b.*\\b(?:remind|reminding|reminder|reminded)\\b.*" + SH + "(?: " + REMINDER + ")?$"
            + "|^(?:when|what time) is(?: the| my)? " + REMINDER + "(?: (?:to|for|about|of))*(?: (?:fill|update|filling))? " + SH + "$|^(?:do i have|is there|have i set|did i set|did you set|have you set|show me|show|tell me|check|read|is)(?: an?| my| the| any)? S " + REMINDER + "(?: (?:on|set|there|time|working|active))*$"
            + "|^" + SH + " " + REMINDER + " (?:kab|kitne|eppudu|epudu|enni|ennintiki|time|kya time|ye time|ee time)\\b.*$");

    /** Every other word a fill-the-sheet reminder may have; one more word ("send", "ravi", "tomorrow") and it is a reminder for something else. */
    private static final Set<String> MAY = set("what remember remind reminds me reminder remainder reminders remainders alert notify ask tell set a an one put create add make keep start turn on give want i need to for about of that should have must and or the my it its fill filling filled fills in up out "
            + "update updating write writing complete completing do enter entering data details entry entries values today's at by around time please jarvis kalki boss every day daily change move shift reschedule yaad dilana dilao dila dena do dilaana dijiye dilwana karwana karana kara rakhna "
            + "karna karne karni karo kar kardo bharna bharne bharni bharo bhar likhna likhne likho daalna dalna mujhe muje mujhko ko ki ke ka liye hai mein me se na lagao laga lagana rakho rakh lo par pe gurtu gurthu gurtuku cheyyi cheyi chey cheyandi cheyyandi cheyyali cheyali cheyyamani cheyamani "
            + "cheyyalani cheyalani cheyyadaniki cheyadaniki cheyyadam cheyadam cheyyi ani naaku naku nannu nimpu nimpali nimpamani nimpadaniki nimpalani nimpadam nimpe rayali rayamani rayadaniki raayali raayamani rayalani rayi pettu pettandi pettu ku ni lo ivvu adugu adagandi puchna pucho puchho puchna then "
            + "baje bajey baj o'clock oclock gantalaki gantalaku gantala gantalu ganta gantaku intiki sharp ok okay back everyday then from now onwards will you can also");
    /** "change the sheet reminder to 8 pm", never "remind me to change the sheets". */
    private static final Pattern MOVES = Pattern.compile("\\b(?:change|move|shift|reschedule|keep|put|make|turn|give)\\b"), REMINDER_SAID = Pattern.compile("\\b" + REMINDER + "\\b");
    private static final Set<String> TIME_MAY = set("at around by for to on ko ki ku ke ka baje bajey baj gantalaki gantalaku gantala gantalu ganta gantaku intiki o'clock oclock sharp every day daily everyday please remind me boss jarvis set it say make keep in the okay ok yes haan avunu roz roju roj prati har din pe par "
            + "ani then time put be is it's its and i want think maybe like about yeah ya ha a every night tell ask cheyyi cheyi karo kar do gurtu gurthu yaad dilana pettu rakho lagao hmm um each exactly only just");
    private static final Pattern FILLS = Pattern.compile("\\b(?:fill|filling|filled|update|updating|write|writing|complete|completing|enter|entering|bhar\\w*|likh\\w*|nimp\\w*|ray\\w*|raay\\w*)\\b");

    private static String[] remind(Said r, boolean asks) {
        if (r.name.equals("daily") || r.name.equals("everyday")) r.name = ""; // "the daily sheet reminder"
        if (MOVES.matcher(r.s).find() && !REMINDER_SAID.matcher(r.s).find()) return null;
        if (asks && REMIND_OFF.matcher(r.s).matches()) return answer("remindoff", r.name, "");
        if (asks && REMIND_WHEN.matcher(r.s).matches()) return answer("remindwhen", r.name, "");
        if (!asks && !FILLS.matcher(r.s).find()) return null;
        String s = Pattern.replaceAll(r.s, "(?<= |^)[SIO](?= |$)", "", "\\b(?:prathi|prathee|pratee)\\b", "prati", "\\b(?:har roj|roj|rojuu|rojoo)\\b", "roz", "\\bnightly\\b", "daily night",
                "\\b(?:every|each|har|prati) (morning|evening|night|afternoon|subah|shaam|sham|raat|ratri|raatri|dopahar|udayam|poddunna|sayantram|saayantram)s?\\b", "daily $1",
                "\\bmon\\b", "monday", "\\b(?:tue|tues)\\b", "tuesday", "\\bwed\\b", "wednesday", "\\b(?:thu|thurs|thur)\\b", "thursday", "\\bfri\\b", "friday", "\\bsat\\b", "saturday", "\\bsun\\b", "sunday");
        String days = "daily";
        String[] on = MoreRepeats.weekDays(" " + s + " ");
        if (on != null) { days = days(on[0]); s = on[1]; }
        At at = At.in(s);
        for (String w : at.rest.split(" ")) if (!w.isEmpty() && !MAY.contains(w)) return null;
        if (!asks && (on == null || at.time == null && !days.equals("daily"))) return null; // "fill the sheet every day at 9 pm" is one too, and "update google sheet every day" (he is asked the time)
        if (at.wrong) return null;
        return answer("remind", r.name, at.time != null ? at.time + ";" + days : days.equals("daily") ? "" : ";" + days);
    }

    /** "1234567" is daily, "12345" weekdays, "135" mon,wed,fri. */
    private static String days(String digits) {
        if (digits.length() == 7) return "daily";
        if (digits.equals("12345")) return "weekdays";
        StringBuilder b = new StringBuilder();
        for (char c : digits.toCharArray()) b.append(b.length() == 0 ? "" : ",").append(Reminders.DAYS[c - '1'], 0, 3);
        return b.toString();
    }

    /** "21:00" from the answer to "What time should I remind you?" ("9 pm", "raat 9 baje", "ratri 9 gantalaki"); null when it is no time, or holds other words. */
    static String time(String said) {
        if (said == null) return null;
        String s = said;
        if (TeluguScript.has(s)) s = TeluguScript.latin(s); else if (HindiScript.has(s)) s = HindiScript.latin(s);
        s = Pattern.replaceAll(s.toLowerCase(Locale.ROOT), "\\b([ap])\\s?\\.\\s?m\\b\\.?", "$1m", "[?!,]+|\\.(?!\\d)", " ", "\\s+", " ").trim();
        At at = At.in(s);
        if (at.time == null || at.wrong) return null;
        for (String w : at.rest.split(" ")) if (!w.isEmpty() && !TIME_MAY.contains(w)) return null;
        return at.time;
    }

    /**
     * A clock time in a sentence, and the sentence without it. With no "am", "morning", "subah" and the like, 1 to 11 is the
     * evening (he fills the sheet after work: "at 9" is 9 PM, "at 6" is 6 PM) and 12 is noon; "raat 1 baje" to "raat 4 baje" is after midnight.
     */
    private static final class At {
        String time, rest;
        boolean wrong;

        /** 1 to 12 in Telugu, and in Hindi ("do", "das" are only hours right before "baje", or after "raat" or "saade"). */
        private static final String[][] NUMBERS = {{"okati", "ek"}, {"rendu", "do"}, {"moodu|mudu", "teen"}, {"naalugu|nalugu", "chaa?r"}, {"aidu|ayidu", "paa?nch"}, {"aaru|aru", "chhe|chhah|cheh|che"},
                {"edu|yedu", "saat"}, {"enimidi|yenimidi", "aath"}, {"tommidi|thommidi", "nau"}, {"padi", "das"}, {"padakondu|padkondu", "gya+rah?"}, {"pannendu|panendu", "ba+rah?"}};
        private static final Pattern[] WORD = new Pattern[NUMBERS.length];
        static {
            for (int i = 0; i < NUMBERS.length; i++) WORD[i] = Pattern.compile("\\b(?:" + NUMBERS[i][0] + ")(?= |$|n?nn?ara|n?tiki|ki\\b|ku\\b|inti)|\\b(?:" + NUMBERS[i][1] + ")(?= (?:baje|bajey|baj)\\b)"
                    + "|(?<=\\b(?:raat|shaam|subah|saade|sade|sava|paune) )(?:" + NUMBERS[i][1] + ")\\b");
        }
        private static final Pattern CLOCK = Pattern.compile("(?<![\\d.:])(\\d{1,2})(?:[.: ]([0-5]\\d))?(?: ?(am|pm|a m|p m))?(?![\\d:.])(?= |$)");
        private static final Pattern PART = Pattern.compile("\\b(?:(?:in the|at|this|late|early) )?(morning|subah|subha|savere|udayam|poddunna|podduna|poddunne|noon|afternoon|dopahar|dopeher|madhyahnam|madhyanam|evening|shaam|sham|sayantram|saayantram|sayankalam|night|raat|ratri|raatri|rathri|raathri)\\b(?: (?:ko|ki|ku|ke|lo)\\b)?");

        static At in(String said) {
            At r = new At();
            String s = Spoken.numbers(said);
            for (int i = 0; i < WORD.length; i++) s = WORD[i].matcher(s).replaceAll(String.valueOf(i + 1));
            s = Pattern.replaceAll(s, "\\b(?:dedh|ded) (?=baje)", "1:30 ", "\\b(?:dhai|dhaai|adhai) (?=baje)", "2:30 ", "\\b(\\d{1,2}) ?(?:unnara|innara|n?nn?ara|n?ara)(?:ki|ku)?\\b", "$1:30", "\\b(\\d{1,2})(?:n?tiki|inti ?ki|ki|ku)\\b", "$1 ki",
                    "\\b(?:saade|sade|saadhe|sadhe|saare) (\\d{1,2})\\b(?!:)", "$1:30", "\\b(?:sava|sawa|savva) (\\d{1,2})\\b(?!:)", "$1:15", "(?<![\\d.:,])(\\d{1,2})([0-5]\\d)(?= ?(?:am|pm|a m|p m|baje|gantala\\w*)\\b| |$)", "$1:$2",
                    "\\bmidnight\\b", "12 am", "(?<!after|12 )\\bnoon\\b", "12 pm", "\\b(\\d{1,2})(?::00)? o'? ?clock\\b", "$1");
            Matcher q = PAUNE.matcher(s);
            if (q.find()) { int h = Integer.parseInt(q.group(1)) - 1; s = s.substring(0, q.start()) + (h == 0 ? 12 : h) + ":45" + s.substring(q.end()); }
            String part = "";
            Matcher m = PART.matcher(s);
            if (m.find()) { part = m.group(1); s = MonthlyReminder.cut(s, m).trim(); if ((m = PART.matcher(s)).find()) s = MonthlyReminder.cut(s, m).trim(); }
            m = CLOCK.matcher(s);
            if (m.find()) {
                int h = Integer.parseInt(m.group(1)), mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
                String half = m.group(3);
                if (half != null) { if (h == 12) h = half.startsWith("a") ? 0 : 12; else if (half.startsWith("p") && h < 12) h += 12; }
                else if (Pattern.matches("morning|sub.*|sav.*|uda.*|pod.*", part)) { if (h == 12) h = 0; }
                else if (Pattern.matches("night|ra.*", part)) { if (h == 12) h = 0; else if (h > 4 && h < 12) h += 12; }
                else if (h > 0 && h < 12) h += 12;
                if (h > 23 || Integer.parseInt(m.group(1)) == 0 && m.group(1).length() == 1) r.wrong = true;
                else r.time = String.format(Locale.ROOT, "%02d:%02d", h, mi);
                s = MonthlyReminder.cut(s, m);
            }
            r.rest = s.trim();
            return r;
        }

        private static final Pattern PAUNE = Pattern.compile("\\b(?:paune|pone) (\\d{1,2})\\b");
    }
}
