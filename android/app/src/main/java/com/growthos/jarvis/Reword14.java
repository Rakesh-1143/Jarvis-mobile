package com.growthos.jarvis;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fourteenth look at a sentence, found by saying everyday Telugu and Hindi to the app: "whatsapp lo ravi ki hi ani message
 * chey", "loan emi aido tareekhu kattali gurtu cheyyi" (a date said with its Telugu number, or in the middle), "page refresh
 * karo", "video ka link copy karo". Each rule gives a sentence the parser already knows. Plain Java (Reword14Test).
 */
final class Reword14 {
    private Reword14() { }

    private static final String CHEY = "(?:chey|cheyi|cheyyi|cheyyandi|cheyandi|chesey|cheseyi|cheyyava|cheyava|cheyyu)", KARO = "(?:karo|kar do|kardo|kar de|kar dena|karna|kijiye|kar)", DO = "(?:" + KARO + "|" + CHEY + ")";
    private static final String SEND = "(?:pampu|pampinchu|pampandi|pampey|pampinchandi|bhejo|bhej do|bhej de|bhej dena|share " + DO + "|send " + DO + ")", NAME = "([a-z]{2,}?(?:\\s(?!ko\\b|ki\\b|ku\\b)[a-z]{2,}?)?)";
    private static final String CLIP = "(video|reel|song|post|link|short|article|page|product|channel|tweet)";

    private static final String CHALAO = "(?:chalao|chala\\s+do|bajao|baja\\s+do|lagao|laga\\s+do|play\\s+" + DO + "|pettu|pettandi|veyyi|vey|sunao|suna\\s+do)";
    private static final String NEWS = "(?:news|khabar(?:ein|en)?|samachar|vaa?rth?alu)", ABOUT = "(?!aaj|ee\\b|ivv?ala|nedu|today|roz|kal|repu|taaza|mukhya|ravi\\b)([a-z]{3,}(?:\\s(?!ki\\b|ka\\b|ke\\b|mein\\b|me\\b|lo\\b|vi\\b|di\\b)[a-z]{2,})?)";
    private static final String CHAT_APP = "(whatsapp|telegram|gmail|instagram|insta|facebook|messenger|snapchat|sms|signal|teams|slack)";
    private static final String TO_SAY = "(?:batao|bata\\s+do|bataiye|cheppu|cheppandi|kya\\s+hai|entha|enti|kya\\s+hua\\s+hai|kya\\s+ho\\s+raha\\s+hai)", HOME = "(?:(?:ghar|phone|home|inti|office)\\s+(?:ka|ki|ke|lo)\\s+|(?:my|the|home|house|office|mera|meri|naa|na|inti)\\s+)";

    private static final String LIKHO = "(?:likho|likh\\s+do|likh\\s+lo|likhna|raayi|rayi|raasi\\s+pettu|raasuko|rasuko|raayandi)";

    private static final Pattern COMPOSE = Pattern.compile("^(?=.*\\b(?:essay|nibandh|nibandham|vyasam|application|letter|patra|poem|poetry|kavith?a|shayari|story|kahani|katha|speech|bhashan|paragraph|caption|bio|resume|article|script|slogan|quotes?|lyrics|blog|invitation|wish(?:es)?|summary|report)\\b).*\\b(?:likho|likh\\s+(?:do|ke\\s+do|kar\\s+do)|likhna|raayi|rayi|raasi\\s+ivvu|rasi\\s+ivvu|raayandi)\\b.*");
    /** "cow par essay likho", "leave letter raayi": words to think up, not to type as they are ("cow par essay"), and nobody called "chutti" to send them to. */
    static boolean compose(String t, VoiceCommand c) { return (c.type == VoiceCommand.Type.TYPE || c.type == VoiceCommand.Type.SEND_MESSAGE) && COMPOSE.matcher(t).matches(); }

    /** Nothing understood these. */
    private static final WordRules SAID = new WordRules(new String[][]{
            {"^the\\s+(date|day|time)$", "what is the $1"},
            {"^play\\s+((?:in|on)\\s+(?:my|the|your)\\s+(?!app|phone|background|browser|tv|speaker|car|room|hall|bluetooth).+|(?:back\\s+to|stop\\s+and|stay\\s+with)\\s+\\S+|(?!the\\s|some|a\\s|any)[a-z' ]+\\s+by\\s+(?!itself|one|the\\s+way|voice)[a-z. ]+)$", "play $1 on youtube"},
            {"^(?:ganta\\s+ganta\\s*ki|gantaki\\s+(?:okasari|oka\\s+sari)|ganta\\s+ki\\s+(?:okasari|oka\\s+sari))\\s+(.+?)\\s+(?:gurtu|gurthu|gurthuku|remind)\\s+" + DO + "$", "prathi ganta $1 gurtu chey"},
            // sums, meanings, the time somewhere
            {"^(\\d.*\\d(?:\\s*(?:percent|%).*)?)\\s+(?:ka\\s+|ki\\s+|ni\\s+|ko\\s+)?(?:hisaab\\s+(?:lagao|batao|" + KARO + ")|calculate\\s+" + DO + "|lekkinchu|lekkinchandi|lekka\\s+(?:pettu|cheppu|" + CHEY + ")|total\\s+" + DO + "|jodo|kudu|koodu)$", "$1 kitna hota hai"},
            {"^([a-z]{3,})\\s+(?:ki\\s+|ku\\s+|ka\\s+|ke\\s+|yokka\\s+|ane\\s+padaniki\\s+)?(?:arth?h?am|ardh?am|artham|matlab|meaning)\\s+" + TO_SAY + "$", "what is the meaning of $1"},
            {"^(?!abhi|aaj|kal|repu|match|train|bus|flight|movie|cinema|show|exam|meeting|class|office|school|ippudu|sunrise|sunset)([a-z]{3,}(?:\\s[a-z]{3,})?)\\s+(?:ka\\s+|ki\\s+|mein\\s+|me\\s+|lo\\s+|di\\s+)(?:time|samay|samayam)\\s+(?:ippudu\\s+|abhi\\s+)?" + TO_SAY + "$", "time in $1"},
            {"^(?:raayi|rayi)\\s+(.+)$", "type $1"},
            {"^(?!mujhe\\b|mujhko\\b|naa?ku\\b|aaj\\b|kal\\b|repu\\b|ivala\\b|abhi\\b|the\\b|today)([a-z]{3,}(?:\\s[a-z]{3,})?)\\s+(weather|temperature|mausam|vaathavaranam)\\s+(?:chupinchu|choopinchu|dikhao|dikha\\s+do|sunao)$", "$2 in $1"},
            // the phone
            {"^(turn|switch)\\s+(on|off)\\s+(?:my\\s+|the\\s+)?(?:home|house|office|phone|phone's)\\s+(wifi|wi-fi|bluetooth|data|hotspot|torch)$", "$1 $2 $3"},
            {"^" + HOME + "(wifi|wi-fi|bluetooth|mobile\\s+data|data|hotspot|torch|light)\\s+(?:ko\\s+|ni\\s+)?(on|off|band|bandh|chalu)\\s+" + DO + "$", "$1 $2 karo"},
            {"^(?:selfie\\s+(?:wala|wali|waala)|front\\s+camera\\s+(?:se|tho|to))\\s+(?:photo|picture|pic)\\s+\\S+(?:\\s+do)?$", "take a selfie"},
            {"^zoom\\s+(?:in\\s+)?" + DO + "$", "zoom in"}, {"^zoom\\s+out\\s+" + DO + "$", "zoom out"},
            {"^(?:reels?|shorts?)\\s+(?:agla|agli|next)(?:\\s+(?:karo|dikhao|chalao|pettu|chey|cheyyi))?$", "next reel"},
            {"^(.*?\\d{1,2}(?:[: ]\\d{2})?)\\s*(?:gantaladi|gantalavi|gantala\\s+(?:di|vi))\\s+(alarm\\s+.+)$", "$1 gantala $2"},
            // a message
            {"^(?:block|book|keep|reserve)\\s+(?:my\\s+|the\\s+)?(?:calendar|time|slot)\\s+(?:for\\s+)?(.*?\\b(?:from|between|at)\\s+\\d.*?)(?:\\s+(?:in|on)\\s+(?:my\\s+)?calendar)?$", "add busy $1 to my calendar"},
            {"^(?:add|create|schedule|make|put|set\\s+up|set)\\s+(?:an?\\s+|my\\s+)?((?:(?!(?:reminder|alarm|new|note|to|for)\\b)[a-z]+\\s+){1,2}(?:appointment|meeting|interview|class|event|session)\\s+(?:on|at|tomorrow|today|next|this|from|with)\\b.+)$", "add $1 to my calendar"},
            {"^(?:whatsapp\\s+(?:lo|pe|par|mein)\\s+)?" + NAME + "\\s?(?:ki|ku|ko)\\s+(?:whatsapp\\s+(?:lo|pe|par|mein)\\s+)?(.+?)\\s+(?:ani|ane)\\s+(?:message|msg|whatsapp|text)\\s+" + DO + "$", "message $1 saying $2"},
            // reminders, all of them
            {"^(?:(?:naa?|mere|meri|mera|anni|sab|saare|sare|all)\\s+)*(reminders|notes|alarms)\\s+(?:anni\\s+|sab\\s+|all\\s+)?(?:delete|cancel|clear|remove|erase)\\s+" + DO + "$|^(?:(?:naa?|mere|meri|mera|anni|sab|saare|sare|all)\\s+)*(reminders|notes|alarms)\\s+(?:anni\\s+|sab\\s+)?(?:teesey|teeseyi|teesesey|hatao|hata do|hata dena|mita do)$", "delete all my $1$2"},
            // this page, this video
            {"^(?:ee\\s+|ye\\s+|yeh\\s+|is\\s+|this\\s+)?(?:page|site|website|screen)\\s+(?:ni\\s+|ko\\s+)?(?:refresh|reload)\\s+" + DO + "$|^(?:refresh|reload)\\s+" + DO + "$", "refresh the page"},
            {"^(?:(?:ee|ye|yeh|is|this|the)\\s+)?" + CLIP + "\\s+(?:ka\\s+|ki\\s+|yokka\\s+)?link\\s+(?:ni\\s+|ko\\s+)?copy\\s+" + DO + "$|^link\\s+(?:ni\\s+|ko\\s+)?copy\\s+" + DO + "$", "copy the link"},
            {"^" + CLIP + "\\s+(?:ni\\s+|ko\\s+)?(?!(?:naa?k|mujh))" + NAME + "\\s?(?:ki|ku|ko)\\s+" + SEND + "$", "send this $1 to $2"},
            // music
            {"^(?:idi|ye|yeh)\\s+(?:enti|emiti|kya\\s+hai|kya)\\s+(?:cheppu|cheppandi|chudu|batao|bata\\s+do|dekho|dekh\\s+ke\\s+batao)$", "what is this"},
            {"^(?:inka\\s+|ika\\s+)?chaa?lu(?:\\s+chaa?lu)?$", "stop"},
            {"^(?:chaa?lu|inka chaa?lu|ika chaa?lu|bas|bus)\\s+(?:aapu|aapey|aapandi|karo|kar do)$", "stop"},
            {"^play\\s+(?:me\\s+)?(?:something|anything)\\s+(?:else|different)$|^(?:vere|inko|inkoka|koi aur|dusra|doosra|koi doosra)\\s+(?:song|paata|pata|gaana)\\s+(?:pettu|play\\s+" + DO + "|lagao|laga do|bajao|baja do|veyyi|vey)$|^(?:last|previous|pichla|pichhla)\\s+(?:song|gaana)\\s+(?:se\\s+)?next$", "next song"},
            {"^play\\s+(?:me\\s+)?(?:something|anything)\\s+(new|latest|fresh|old|romantic|sad|happy|slow|relaxing|calm|devotional|energetic|peppy|soothing|nice|good)$", "play $1 songs"},
            {"^(?:last|previous|pichla|pichhla|mundu|venakati)\\s+(?:song|paata|pata|gaana)\\s+(?:play\\s+" + DO + "|bajao|baja do|lagao|laga do|chalao|chala do|pettu|veyyi|vey)$", "previous song"},
            {"^(?:add|save|put)\\s+(?:this|the)\\s+(song|video)\\s+(?:to|in|into|on)\\s+(?:my\\s+|the\\s+)?(?:playlist|library|favou?rites?|liked\\s+songs|watch\\s+later|collection)$|^(?:ee|ye|yeh|is)\\s+(?:song|video|gaana|paata)\\s+(?:ni\\s+|ko\\s+)?(?:playlist\\s+(?:lo|mein|me)\\s+)?(?:save|add)\\s+" + DO + "$", "save this song"},
            {"^(?:please\\s+)?(?:speak|talk|say it)\\s+(?:up|louder|loudly|loud|more loudly)$", "volume up"},
            // money
            {"^(?:what(?:'s|\\s+is)\\s+(?:the\\s+)?)?(usd|dollars?|us dollars?|euros?|eur|pounds?|gbp|dirhams?|aed|riyals?|sar|yen|singapore dollars?|sgd|canadian dollars?|cad|australian dollars?|aud)\\s+(?:to|in|into)\\s+(?:inr|rupees?|indian rupees?)(?:\\s+(?:rate|today|now))?$", "convert 1 $1 to rupees"},
            {"^(.+?)\\s+(?:ki|ku|kosam|ke\\s+liye|par|pe|meeda)\\s+(?:rs\\.?\\s+)?(\\d+)\\s*(?:rs|rupees|rupayalu|rupaye|rupay)?\\s+(?:kharch[ua]?|karchu|khar?cha)\\s*(?:ayindi|aindi|ayyindi|ayyayi|chesanu|chesa|chesaanu|pettanu|ayipoyindi|hua|hue|huye|kiya|kiye|kar diya|ho gaya|ho gaye)?$", "i spent $2 on $1"},
            {"^(\\d+)\\s*(?:rs|rupees|rupayalu|rupaye|rupay)?\\s+(.+?)\\s+(?:ki|ku|kosam|ke\\s+liye|par|pe|meeda)\\s+(?:kharch[ua]?|karchu|khar?cha)\\s*(?:ayindi|aindi|ayyindi|ayyayi|chesanu|chesa|chesaanu|pettanu|ayipoyindi|hua|hue|huye|kiya|kiye|kar diya|ho gaya|ho gaye)?$", "i spent $1 on $2"},
            // the calendar
            {"^(?:set|fix|put|keep|arrange)\\s+(?:up\\s+)?(an?\\s+(?:event|meeting|appointment|interview|calendar event)\\b.+)$", "add $1"},
            {"^(?:put|add|note|save|mark)\\s+(?:a\\s+|an\\s+|the\\s+|my\\s+)?(.+?)\\s+(?:on|in|to|into)\\s+(?:my\\s+|the\\s+)?calendar\\s+(?:for\\s+|on\\s+)?(.+)$", "create event $1 on $2"},
            {"^calendar\\s+(?:mein|me|pe|par|lo)\\s+(.+?)\\s+(meeting|event|appointment)\\s+(?:daalo|dalo|daal do|dal do|likho|lagao|rakho|rakh do|pettu|add\\s+" + DO + "|" + CHEY + ")$", "$1 $2 add karo"},
    });

    static String said(String t) { return SAID.say(t); }

    /** Understood, but as something else: "save battery" and "what's using my battery" read out the battery level. */
    private static final WordRules SURE = new WordRules(new String[][]{
            // a call to somebody named "chey"; something the owner had said about "alarms"
            {"^(?:(?:malli|wapas|phir\\s+se|tirigi)\\s+)?call\\s*back\\s+" + DO + "$", "call back"},
            {"^(?:what|which)(?:'s|\\s+are|\\s+is|\\s+all)?\\s+(?:(?:are\\s+)?(?:all\\s+)?(?:my|the)\\s+)?alarms?(?:\\s+(?:are\\s+)?(?:set|on|active))?$|^(?:kitne|kaunse|kaun\\s+se)\\s+alarms?\\s+(?:lage|set|on)\\s+(?:hai|hain)$|^(?:enni|e|ye)\\s+alarms?\\s+(?:unnayi|unnai|pettanu|set\\s+chesanu)$", "show my alarms"},
            {"^(?:delete|cancel|remove|turn\\s+off|switch\\s+off)\\s+(?:both|both\\s+the|both\\s+my|all\\s+the|all\\s+my|all\\s+of\\s+my)\\s+alarms$|^(?:dono|donon|sab|sabhi|saare|sare|rendu|anni)\\s+alarms?\\s+(?:(?:delete|cancel|band|off|remove)\\s+" + DO + "|hata\\s*do|hatao|t[ei]+se+y+[ei]*)$", "delete all alarms"},
            // "ravi ki ok ani reply ivvu" would have typed "ravi ki ok"
            {"^" + NAME + "\\s?(?:ki|ku|ko)\\s+(.+?)\\s+(?:ani|ane|ka|bolke|bol\\s?ke|bol\\s?kar|keh\\s?ke|keh\\s?kar)\\s+(?:reply|riply|riplai)\\s+(?:ivvu|ivvandi|iyyi|pettu|pampu|do|dedo|de do|" + DO + ")$", "message $1 saying $2"},
            {"^(.+?)\\s+(?:ani|ane|ka|bolke|bol\\s?ke|bol\\s?kar|keh\\s?ke|keh\\s?kar)\\s+(?:reply|riply|riplai)\\s+(?:ivvu|ivvandi|iyyi|pettu|pampu|do|dedo|de do|" + DO + ")$", "reply $1"},
            // "phir se chalao" looked for an app called "phir se", "agla chalao" for "agla"; "chalu karo" (start) was taken for the Telugu "chaalu" (enough)
            {"^(?:phir\\s+se|fir\\s+se|dobara|dubara|wapas|malli|mallee|inkosari|inko\\s+sari|marosari|once\\s+more)\\s+(?:(?:gaana|gaane|gana|song|paata|pata|video|ye|yeh|wahi|ade|idi)\\s+(?:ko\\s+|ni\\s+)?)?" + CHALAO + "$|^play\\s+(?:again|once\\s+more|one\\s+more\\s+time)$", "play it again"},
            {"^(?:next|agla|agli|tarvata|taruvata)\\s+" + CHALAO + "$", "next song"},
            {"^(?:previous|pichla|pichhla|pichhli|mundudi|venakati)\\s+" + CHALAO + "$", "previous song"},
            {"^(?:chalu|chaalu|shuru|start)\\s+" + DO + "$", "resume"},
            {"^(?:malli|mallee|inkosari|marosari)\\s+(?:cheppu|cheppandi|cheppava)$", "say that again"},
            // "telugu mein news sunao" and "cricket ki news sunao" searched YouTube, "news about play cricket"
            {"^" + ABOUT + "\\s+(?:mein\\s+|me\\s+|lo\\s+|ki\\s+|ka\\s+|ke\\s+|gurinchi\\s+|ke\\s+baare\\s+(?:mein|me)\\s+|vi\\s+|di\\s+)?" + NEWS + "\\s+(?:cheppu|cheppandi|chaduvu|vinipinchu|pettu|batao|bata\\s+do|sunao|suna\\s+do|padho|dikhao|lagao)$", "$1 news"},
            {"^(.+?)\\s+(?:di|vi|yokka)\\s+((?:phone\\s+)?number|address|birthday|songs?|paatalu|paata|photos?|messages?|location)\\s+(\\S+(?:\\s\\S+)?)$", "$1 $2 $3"},
            {"^(.+?)\\s+(?:wale|wala|wali|waale)\\s+(gaane|gaana|songs?|paatalu)\\s+(\\S+(?:\\s\\S+)?)$", "$1 ke $2 $3"},
            // "ravi ko birthday wish bhejo" sent the words "birthday wish"
            {"^" + NAME + "\\s?(?:ki|ku|ko)\\s+(?:oka\\s+|ek\\s+)?(?:happy\\s+)?birthday\\s+(?:wish(?:es)?|message|msg|greetings?)\\s+" + SEND + "$|^(?:send|write|text)\\s+(?:a\\s+|my\\s+)?(?:happy\\s+)?birthday\\s+(?:wish(?:es)?|message|greetings?)\\s+to\\s+" + NAME + "$|^(?:send|write)\\s+(?:a\\s+)?(?:message|wish|text)\\s+to\\s+" + NAME + "\\s+(?:for|on)\\s+(?:his|her|their)\\s+birthday$", "wish $1$2$3 happy birthday"},
            // written down, not typed on the screen
            {"^(?:meri\\s+|mere\\s+|naa\\s+|my\\s+)?(?:diary|notes?|notebook|notepad)\\s+(?:mein|me|lo|pe|par)\\s+" + LIKHO + "\\s+(?:ki\\s+)?(.+)$|^(?:meri\\s+|mere\\s+|naa\\s+|my\\s+)?(?:diary|notes?|notebook|notepad)\\s+(?:mein|me|lo|pe|par)\\s+(.+?)\\s+(?:ani\\s+)?" + LIKHO + "$", "note $1$2"},
            {"^comment\\s+(?:mein|me|lo|box\\s+(?:mein|me|lo))\\s+" + LIKHO + "\\s+(.+)$|^comment\\s+(?:mein|me|lo|box\\s+(?:mein|me|lo))\\s+(.+?)\\s+(?:ani\\s+)?" + LIKHO + "$", "comment $1$2"},
            {"^search\\s+(?:box|bar)\\s+(?:mein|me|lo|pe|par)\\s+" + LIKHO + "\\s+(.+)$|^search\\s+(?:box|bar)\\s+(?:mein|me|lo|pe|par)\\s+(.+?)\\s+(?:ani\\s+)?" + LIKHO + "$", "type $1$2 in the search box"},
            {"^(?:yahan|yaha|idhar|isme|is\\s+box\\s+mein|ikkada|indulo)\\s+" + LIKHO + "\\s+(.+)$|^(?:yahan|yaha|idhar|isme|is\\s+box\\s+mein|ikkada|indulo)\\s+(.+?)\\s+(?:ani\\s+)?" + LIKHO + "$", "type $1$2"},
            {"^" + NAME + "\\s?(?:ki|ku|ko)\\s+" + LIKHO + "\\s+ki\\s+(.+)$", "message $1 saying $2"},
            // an email, and what for
            {"^" + NAME + "\\s?(?:ki|ku|ko)\\s+(?:ek\\s+|oka\\s+)?(?:e-?mail|mail)\\s+" + LIKHO + "\\s+(?:ki\\s+)?(.+?)(?:\\s+ani)?$", "email $1 saying $2"},
            {"^" + NAME + "\\s?(?:ki|ku|ko)\\s+(.+?)\\s+(?:ke\\s+liye|kosam|ke\\s+baare\\s+(?:mein|me)|gurinchi)\\s+(?:ek\\s+|oka\\s+)?(?:e-?mail|mail)\\s+(?:" + LIKHO + "|" + SEND + "|" + DO + ")$", "email $1 about $2"},
            {"^(?:write|send|draft|compose)\\s+(?:an?\\s+)?(?:e-?mail|mail)\\s+to\\s+(\\S+(?:\\s(?!for\\b)\\S+)?)\\s+(?:for|regarding)\\s+(.+)$", "email $1 about $2"},
            {"^(?:open|launch)\\s+my\\s+" + CHAT_APP + "$|^(?:mera|meri|naa|na)\\s+" + CHAT_APP + "\\s+(?:kholo|khol\\s+do|teruvu|open\\s+" + DO + ")$", "open $1$2"},
            {"^jokes?\\s+(?:sunao|suna\\s+do|batao|cheppu|cheppandi|vinipinchu)$", "tell me a joke"},
            // "whatsapp ke message padho" was a message to "ke"
            {"^(?:mere\\s+|meri\\s+|naa\\s+|na\\s+)?" + CHAT_APP + "\\s+(?:ke\\s+|ki\\s+|ka\\s+|vi\\s+|lo\\s+|pe\\s+|par\\s+|mein\\s+|me\\s+|lo\\s+vachina\\s+)?(?:(?:naye?|new|kotha|unread)\\s+)?(?:messages?|msgs?|notifications?|mails?|emails?)\\s+(?:padho|padh\\s+do|padhke\\s+sunao|sunao|suna\\s+do|batao|chaduvu|chadvu|chadivi\\s+(?:vinipinchu|cheppu)|vinipinchu|cheppu)$", "read my $1 notifications"},
            // "isko telugu mein batao" was a message to someone called "is"
            {"^(?:isko|ise|isse|is\\s+ko|iska|ye|yeh|deenni|dinni|dini|idi|ivi)\\s+(hindi|telugu|english|tamil|kannada|malayalam|marathi|bengali|gujarati|urdu|punjabi)\\s*(?:mein|me|main|mai|lo|loki)\\s+(?:batao|bata\\s+do|bolo|bol\\s+do|translate\\s+" + DO + "|anuvad\\s+" + KARO + "|badlo|cheppu|cheppandi|marchu|maarchu)$", "translate this to $1"},
            // "mujhe paani peene ki yaad dilao har 2 ghante mein" was a message to "paani peene"
            {"^(?:mujhe\\s+|muje\\s+)?(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+liye\\s+)?yaad\\s+(?:dilao|dilana|dila\\s+do|dila\\s+dena)\\s+(har\\s+(?:\\d+|ek|do|teen|char|chaar|paanch|chhe|aadhe|din|roz|subah|shaam|raat|hafte|mahine|ghante|somvar|mangalvar|budhvar|guruvar|shukravar|shanivar|ravivar).*)$", "$2 $1 yaad dilana"},
            {"^(?:naa?ku\\s+)?(.+?)\\s+(?:ani\\s+)?gurth?u\\s*" + CHEY + "\\s+((?:prathi|prati)\\s+.+)$", "$2 $1 gurthu chey"},
            {"^(?:ye|yeh|is|ee|this)\\s+(video|post|reel|photo|song|gaana|short|story)\\s+(?:ko\\s+|ni\\s+)?like\\s+" + DO + "$", "like this $1"},
            {"^(?:whatsapp\\s+(?:par|pe|mein|me)\\s+)?(?:kisi\\s+ne|kisne)\\s+(?:mujhe\\s+)?(?:message|msg|whatsapp)\\s+(?:kiya|bheja|kiya\\s+hai|bheja\\s+hai)(?:\\s+kya)?$", "who messaged me"},
            {"^whatsapp\\s+(?:par|pe|mein|me|lo)\\s+(?:koi\\s+|em\\s+|emaina\\s+)?(?:naye?\\s+|kotha\\s+|new\\s+)?(?:messages?|msgs?)\\s+(?:aaya|aaye|hai|hain|aaya\\s+hai|aaye\\s+hain|vachaya|vachayi|vachinda|unnaya|unda)(?:\\s+kya)?$", "read my whatsapp messages"},
            {"^missed\\s+calls?\\s+(?:hai|hain|aaya|aaye|unda|unnaya|vachaya|vachinda)(?:\\s+(?:kya|hai|hain))*$", "any missed calls"},
            {"^(?:malli\\s+|phir\\s+se\\s+|fir\\s+se\\s+)?(?:ide|idhe|ade|adhe|same|yahi|yehi|wahi)\\s+(?:paata|pata|song|gaana)\\s+(?:malli\\s+|phir\\s+se\\s+|fir\\s+se\\s+|dobara\\s+)?(?:pettu|pettandi|veyyi|vey|play\\s+" + DO + "|bajao|baja\\s+do|chalao|chala\\s+do|lagao|laga\\s+do)$", "repeat this song"},
            {"^(?:ee\\s?roju|ivv?ala|nedu|aaj\\s+ki|aaj\\s+ke|aaj|today'?s?)\\s+(?:taaza\\s+|taja\\s+|mukhya\\s+)?(?:vaa?rth?alu|news|khabar(?:ein|en)?|samachar)(?:\\s+(?:cheppu|cheppandi|chaduvu|enti|vinipinchu|batao|bata\\s+do|sunao|suna\\s+do|kya\\s+hai|kya\\s+hain))?$", "tell me the news"},
            {"^(?:please\\s+)?(?:save|preserve|conserve)\\s+(?:my\\s+|the\\s+|some\\s+)?(?:phone(?:'s)?\\s+)?(?:battery|charge|power)(?:\\s+(?:please|now))?$|^battery\\s+(?:bachao|bacha\\s+lo|save\\s+" + DO + "|aada\\s+" + CHEY + ")$", "turn on battery saver"},
            {"^(?:which|what)\\s+apps?\\s+(?:is|are|was|were)\\s+(?:using|draining|eating|consuming|taking)\\s+(?:up\\s+)?(?:the\\s+most\\s+|most\\s+of\\s+|more\\s+|all\\s+|so\\s+much\\s+|too\\s+much\\s+)?(?:my\\s+|the\\s+)?battery(?:\\s+the\\s+most)?$"
                    + "|^what(?:'s|\\s+is)\\s+(?:using|draining|eating|consuming)\\s+(?:up\\s+)?(?:my\\s+|the\\s+)?(?:phone's\\s+)?battery$|^(?:show\\s+(?:me\\s+)?|open\\s+|check\\s+)?(?:my\\s+|the\\s+)?battery\\s+usage$"
                    + "|^(?:why\\s+(?:is|does)\\s+(?:my\\s+|the\\s+)?(?:phone(?:'s)?\\s+)?battery\\s+(?:draining|dying|drain|die|going down|finishing|run out|running out|going)(?:\\s+(?:so|too|very))?(?:\\s+(?:fast|quickly|quick|soon))?)$"
                    + "|^(?:meri\\s+|mera\\s+)?battery\\s+(?:itni\\s+|bahut\\s+)?jaldi\\s+(?:kyun?\\s+|kyo\\s+|kyon\\s+)?(?:khatam|khtm|down|drain)\\s+(?:kyun?\\s+)?(?:ho\\s+(?:rahi|jati|jaati|raha)\\s+hai|hoti\\s+hai)$|^(?:naa\\s+)?battery\\s+(?:enduku\\s+)?(?:chaala\\s+|chala\\s+)?(?:tondaraga|thondaraga|twaraga|fast ga)\\s+(?:enduku\\s+)?(?:aipotundi|aipothundi|ayipotundi|ayipothundi|down avutundi|drain avutundi|thaggipotundi)$"
                    + "|^(?:kaun\\s*sa|konsa|ye|kaunsi)\\s+app\\s+(?:zyada\\s+|sabse\\s+zyada\\s+)?battery\\s+(?:kha|use kar|le)\\s+raha\\s+hai$|^(?:ye|e|ey|ee)\\s+app\\s+(?:ekkuva\\s+)?battery\\s+(?:vaadutundi|vadutondi|tintondi|tintundi)$", "open battery usage page"},
    });

    static String sure(String t) { String s = onSpeaker(t); if (s == null) s = SURE.say(t); return s != null ? s : daily(t); }

    private static final Pattern THEN_SPEAKER = Pattern.compile("^(?:call|ring|phone|dial)\\s+(.+?)\\s+(?:and\\s+|then\\s+|and\\s+then\\s+)?(?:(?:turn|switch|put|keep)\\s+(?:it\\s+|the\\s+call\\s+)?on\\s+(?:the\\s+)?(?:loud\\s*)?speaker|(?:turn|switch)\\s+(?:the\\s+)?(?:loud\\s*)?speaker\\s+on)$"
            + "|^(.+?)\\s?(?:ki|ku|ko)\\s+(?:call|phone)\\s+(?:" + DO + "|chesi|karke|kar\\s*ke|lagao|laga\\s+do)\\s+(?:aur\\s+|mariyu\\s+|phir\\s+)?(?:loud\\s*)?speaker\\s+(?:on\\s+" + DO + "|(?:pe|par|mein|lo)\\s+(?:daalo|dalo|daal\\s+do|rakho|" + KARO + "|pettu|vey|veyyi|petti\\s*(?:cheyyi|chey)?))$");
    /** "call amma and turn on the speaker": the speaker goes on once the call is there, not before it. Null for anything else. */
    static String onSpeaker(String t) {
        Matcher m = THEN_SPEAKER.matcher(t);
        if (!m.matches()) return t.matches("call\\s+back\\s+on\\s+(?:the\\s+)?(?:loud\\s*)?speaker") ? "call back" : null;
        String who = m.group(1) != null ? m.group(1) : m.group(2);
        return who.equals("back") ? "call back" : "call " + who + " on speaker";
    }

    private static final Pattern DAILY = Pattern.compile("^(?:roz|har\\s+roz|rozana|har\\s+din|daily|roju|rojoo|prathi\\s+roju|har(?=\\s+(?:subah|shaam|sham|raat|dopahar)\\b)|prathi(?=\\s+(?:udayam|sayantram|saayantram|ratri)\\b))\\s+"
            + "((?:(?:subah|savere|udayam|poddunna|poddunne|dopahar|madhyahnam|shaam|sham|saayantram|sayantram|raat|raatri|ratri)\\s+)?(?:ko\\s+)?\\d{1,2}(?:[: ]\\d{2})?\\s+(?:baje|ki|ku|gantalaku|gantalaki))\\s+(.+)$");
    private static final java.util.Set<VoiceCommand.Type> EACH_DAY = java.util.EnumSet.of(VoiceCommand.Type.NEWS, VoiceCommand.Type.WEATHER, VoiceCommand.Type.BRIEFING, VoiceCommand.Type.TOGGLE, VoiceCommand.Type.RINGER, VoiceCommand.Type.TORCH, VoiceCommand.Type.OPEN_APP, VoiceCommand.Type.SEARCH, VoiceCommand.Type.MEDIA,
            VoiceCommand.Type.READ_NOTIFICATIONS, VoiceCommand.Type.CALENDAR, VoiceCommand.Type.REMINDER_LIST, VoiceCommand.Type.VOLUME, VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.DND, VoiceCommand.Type.BATTERY);

    /** "roz subah 7 baje news sunao" searched YouTube for "roz 7 am news": every day at that time. Null for anything else. */
    private static String daily(String t) {
        String n = Reword13.numbers(t);
        Matcher m = DAILY.matcher(n == null ? t : n);
        if (!m.matches() || m.group(2).matches(".*\\b(?:alarm|yaad|gurth?u|jaga\\w*|utha\\w*|lepu|timer|reminder|bhej\\w*|pampu|message|call|phone)\\b.*")) return null;
        String at = Reword12.when(m.group(1));
        return at == null || !EACH_DAY.contains(VoiceCommand.parse(m.group(2)).type) ? null : "every day " + at + " " + m.group(2);
    }

    // ---------- dates ----------

    private static final String[][] ORDINAL = {{"okato|okatava|modati|pehli|pehla", "1"}, {"rendo|rendava|doosri|dusri|do", "2"}, {"moo?do|moodava|teesri|tisri|teen", "3"}, {"naa?lugo|nalugava|chauthi|chaar|char", "4"}, {"aido|aidava|paanchvi|paanch|panch", "5"},
            {"aaro|aarava|aro|chhathi|chhe|che|cheh", "6"}, {"y?edo|yedava|edava|saatvi|saat|sat", "7"}, {"enimido|enimidava|aathvi|aath", "8"}, {"th?ommido|th?ommidava|nauvi|nau", "9"}, {"pado|padava|dasvi|das", "10"}, {"padakondo|padakondava|gyaarah|gyarah", "11"},
            {"pannendo|pannendava|baarah|barah", "12"}, {"padamoo?do|terah", "13"}, {"padh?naa?lugo|chaudah", "14"}, {"padihen[oa]|padihenava|pandrah", "15"}, {"padahaa?ro|solah", "16"}, {"padih[ey]+do|satrah", "17"}, {"paddhenimido|padhenimido|padde?nimido|atharah|athaarah", "18"},
            {"pant?h?ommido|pandommido|unnees|unnis", "19"}, {"iravayyo|iravaiyo|iravayo|iravo|bees|bis", "20"}, {"iravai\\s*okato|ikkees|ikkis", "21"}, {"iravai\\s*rendo|baees|bais", "22"}, {"iravai\\s*moo?do|tees\\s*teen|teis|teyis", "23"}, {"iravai\\s*naa?lugo|chaubees|chaubis", "24"},
            {"iravai\\s*aido|pachees|pachis", "25"}, {"iravai\\s*aaro|chhabbees|chabbis", "26"}, {"iravai\\s*y?edo|sattaees|sattais", "27"}, {"iravai\\s*enimido|atthaees|atthais", "28"}, {"iravai\\s*th?ommido|untees|untis", "29"}, {"muppayyo|muppaiyo|muppayo|tees|tis", "30"}, {"muppai\\s*okato|ikattees|ikattis", "31"}};
    private static final Pattern DATE = Pattern.compile("\\b((?:iravai|muppai)\\s+[a-z]+|[a-z]+)\\s+(?:va\\s+)?(" + LaterDay.DATE_WORD + ")\\b");

    /** "aido tareekhu", "paanch tarikh ko": "5 tareekhu", "5 tarikh ko"; null when there is none. */
    static String dates(String t) {
        Matcher m = DATE.matcher(t);
        for (int from = 0; m.find(from); from = m.start() + 1) {
            for (String w : new String[]{m.group(1), m.group(1).replaceFirst("^.*\\s", "")}) for (String[] o : ORDINAL)
                if (w.matches(o[0])) return t.substring(0, m.start(2)).replaceFirst("\\b" + Pattern.quote(w) + "\\s+(?:va\\s+)?$", "") + o[1] + " " + t.substring(m.start(2));
        }
        return null;
    }

    private static final Pattern DATE_FIRST = Pattern.compile("^(?!date\\b)" + LaterDay.DATE_WORD + "\\s+(.*)");
    /** "5 tareekhu loan emi kattali ani gurtu cheyyi", read as "at 5" with "tareekhu loan emi kattali" for the words. */
    static boolean dateAsHour(VoiceCommand c) { return (c.type == VoiceCommand.Type.REMINDER || c.type == VoiceCommand.Type.REMINDER_PLAN) && !c.target.startsWith("monthly:") && !c.target.startsWith("date:") && DATE_FIRST.matcher(c.message).matches(); }

    /** "prathi nela 5 tareekhu rent kattali": without "tareekhu", which belongs to the day. */
    static String withoutDate(String message) { Matcher m = DATE_FIRST.matcher(message); return m.matches() ? m.group(1) : message; }

    /** A reminder or calendar question whose date is a word ("har mahine paanch tarikh ko rent bharna yaad dilana"), read with its number; else null. */
    static VoiceCommand worded(String t, java.util.function.Function<String, VoiceCommand> read) {
        String said = dates(t);
        VoiceCommand v = said == null ? null : read.apply(said);
        return v != null && (v.type == VoiceCommand.Type.REMINDER_PLAN || v.type == VoiceCommand.Type.REMINDER || v.type == VoiceCommand.Type.CALENDAR || v.type == VoiceCommand.Type.CAL_ADD) ? v : null;
    }

    private static final Pattern REMIND = Pattern.compile("^(.+?)\\s+((?:ani\\s+)?(?:gurth?u\\s*" + CHEY + "|yaad\\s+(?:dilana|dila dena|dila do|dilao)))$"), DAY = Pattern.compile("\\b(?:repu|kal)\\b");
    /** "loan emi 5 tareekhu kattali gurtu cheyyi": the day said first, where the rules for reminders look for it; null when it is there or there is none. */
    static String dayFirst(String t, LocalDate today) {
        Matcher m = REMIND.matcher(t);
        if (!m.matches()) return null;
        String job = m.group(1), day, rest;
        Matcher near = DAY.matcher(job);
        LaterDay.Day d = LaterDay.find(job, today, 0);
        if (near.find()) { day = near.group(); rest = job.substring(0, near.start()) + job.substring(near.end()); if (near.start() == 0) return null; }
        else if (d != null && d.date != null && d.start > 0) { day = job.substring(d.start, d.end); rest = job.substring(0, d.start) + job.substring(d.end); }
        else return null;
        rest = VoicePatterns.oneSpace(rest).trim().replaceFirst("^(?:naa?ku|naaku|mujhe|muje)\\s+", "");
        return rest.isEmpty() ? null : day + " " + rest + " " + m.group(2);
    }
}
