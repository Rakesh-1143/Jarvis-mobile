package com.growthos.jarvis;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everyday Hindi and Telugu said the usual way, turned into the English command Jarvis already knows, so they are
 * answered on the phone at once instead of waiting for the AI: "meri photos dikhao", "kisne call kiya tha",
 * "ravi ko bolo main late hoon", "neeche scroll karo", "100 ka 18 percent kitna hai", "brightness thaggincu".
 * Whole-sentence rules only. Plain Java (unit-tested).
 */
final class Hindi14 {
    private Hindi14() { }

    private static final String DO = "(?:\\s+(?:karo|kar do|kardo|kar dijiye|kar dena|do|de do|dedo|dijiye|dena|kar))?";
    /** A name of one or two words ("ravi", "ravi bhaiya"), never a phone word. */
    private static final String WHO = "((?!(?:phone|mobile|screen|volume|brightness|video|gaana|gana|ye|yeh|is|isko|usko|sab|sabko|mujhe|main)\\b)[a-z]+(?:\\s+(?!(?:ko|ka|ki|ke)\\b)[a-z]+)?)";
    private static final String[][] RULES = {
            {"^(?:screen|phone|mobile)\\s+(?:ki\\s+)?(?:roshni|light|chamak)\\s+(?:badhao|badha do|tez karo|zyada karo)$", "increase brightness"},
            {"^(?:screen|phone|mobile)\\s+(?:ki\\s+)?(?:roshni|light|chamak)\\s+(?:kam karo|kam kar do|ghatao|ghata do)$", "decrease brightness"},
            {"^(?:ek\\s+)?video\\s+(?:record|recording|bana|banao|shoot)" + DO + "$", "record a video"},
            {"^(?:meri|mere|apni|apne)\\s+(?:photos?|tasveer|tasveerein|pics?|pictures?)\\s+(?:dikhao|dikha do|kholo)$", "show me my photos"},
            {"^(?:saare|sare|sab|sabhi|saari)\\s+(?:reminders?)\\s+(?:hatao|hata do|mitao|mita do|delete\\s+karo|delete\\s+kar\\s+do|cancel\\s+karo)$|^(?:anni\\s+reminders|reminders\\s+anni)\\s+(?:teeseyi|teesey|tiseyi|delete\\s+cheyi)$", "delete all reminders"},
            {"^(?:mere|meri)\\s+(?:reminders?|yaad dilane wali baatein)\\s+(?:batao|bata do|dikhao|sunao|padho)$", "what are my reminders"},
            {"^(?:aaj|today)\\s+(?:meri|mere|ki)?\\s*(?:meetings?|events?)\\s+(?:kya|kaun si|kab)\\s+(?:hai|hain|he)$|^(?:aaj|today)\\s+(?:ki\\s+)?(?:meetings?|calendar)\\s+(?:batao|dikhao)$", "what's on my calendar today"},
            {"^kal\\s+(?:meri|mere|ki)?\\s*(?:meetings?|events?)\\s+(?:kya|kaun si|kab)\\s+(?:hai|hain|he)$|^kal\\s+(?:ki\\s+)?(?:meetings?|calendar)\\s+(?:batao|dikhao)$", "what's on my calendar tomorrow"},
            {"^(?:last|pichla|pichli)\\s+call\\s+(?:wapas|vapas|back)" + DO + "$|^(?:wapas|vapas)\\s+call" + DO + "$|^call\\s+back" + DO + "$", "call back"},
            {"^(?:kisne|kis ne)\\s+(?:call|phone)\\s+(?:kiya|kia)(?:\\s+tha)?$|^(?:kiska|kis ka)\\s+(?:call|phone)\\s+(?:aaya|aya)(?:\\s+tha)?$", "who called me"},
            {"^" + WHO + "\\s+(?:ka|ke|ki)\\s+(?:message|messages|msg|sandesh)\\s+(?:padho|padh do|sunao|suna do|batao|bata do|dikhao)$", "what did $1 say", "message|msg|sandesh"},
            // "whatsapp pe ravi ka last message padho", "whatsapp lo ravi message chaduvu", "ravi ka last message padho"
            {"^(?:(?:whatsapp|whats app)\\s+(?:pe|par|lo|mein|me)\\s+)?" + WHO + "\\s+(?:ka|ke|ki\\s+)?\\s*(?:last|latest|aakhri|naya|nayi|new|kotha|chivari)\\s+(?:message|messages|msg)\\s+(?:padho|padh do|sunao|suna do|batao|bata do|dikhao|chaduvu|chadhuvu|chadavu|cheppu|vinipinchu)$", "what did $1 say", "message|msg"},
            {"^(?:whatsapp|whats app)\\s+(?:pe|par|lo|mein|me)\\s+" + WHO + "\\s+(?:ka|ke|ki\\s+)?\\s*(?:message|messages|msg)\\s+(?:padho|padh do|sunao|suna do|batao|bata do|dikhao|chaduvu|chadhuvu|chadavu|cheppu|vinipinchu)$", "what did $1 say", "message|msg"},
            {"^" + WHO + "\\s+ko\\s+(?:bolo|bol do|bata do|batao|kaho|keh do|kah do)\\s+(?:ki\\s+)?(.+)$", "send a message to $1 saying $2", " ko "},
            {"^" + WHO + "\\s+ko\\s+whatsapp\\s+(?:pe\\s+|par\\s+|mein\\s+|me\\s+)?(?:message\\s+|msg\\s+)?(?:karo|kar do|kardo|bhejo|bhej do|bolo|bol do|batao|bata do|likho)\\s+(?:ki\\s+)?(.+)$", "send a whatsapp message to $1 saying $2", " ko "},
            {"^" + WHO + "\\s+ko\\s+ek\\s+(?:message|msg)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do|karo|kar do)$", "send a message to $1", " ko "},
            {"^" + WHO + "\\s+ko\\s+(?:ek\\s+)?whatsapp(?:\\s+message|\\s+msg)?\\s+(?:karo|kar do|kardo|bhejo|bhej do|bhejdo)$", "send a whatsapp message to $1", " ko "},
            // "ravi ko hello bhejo", "amma ko good morning bhej do": the words are the message (never money, files or photos).
            {"^" + WHO + "\\s+(?:ki|ku|ke)\\s+(?:call|phone)\\s+(?:karo|kar do|kardo|lagao|laga do|cheyi|cheyyi|chey)$", "call $1", "call|phone"},
            {"^" + WHO + "\\s+(?:ki|ka|ke|tho)\\s+(?:chat|whatsapp chat)\\s+(?:kholo|khol do|open karo|open kar do|dikhao|open cheyi|terichu)$", "open chat with $1", "chat"},
            {"^" + WHO + "\\s+ko\\s+(?:ek\\s+)?(?:voice message|voice note|audio message)\\s+(?:bhejo|bhej do|bhejdo|send karo)$", "send a voice message to $1", " ko "},
            {"^" + WHO + "\\s+ko\\s+(?:ek\\s+|meri\\s+|meri\\s+last\\s+|last\\s+|ye\\s+|yeh\\s+)?(?:photo|pic|picture|tasveer|screenshot)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$", "send a photo to $1", " ko "},
            {"^" + WHO + "\\s+ko\\s+(?:ek\\s+)?((?:[a-z]+\\s+){0,2}?)emojis?\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$", "send a $2emoji to $1", "emoji"},
            {"^" + WHO + "\\s+ko\\s+(?:ek\\s+)?(sticker|gif|contact)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$", "send a $2 to $1", " ko "},
            {"^" + WHO + "\\s+ko\\s+(?:ye\\s+|yeh\\s+|wo\\s+)?link\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$", "send the link to $1", " ko "},
            {"^" + WHO + "\\s+ko\\s+(?:ye|yeh|isko|ise|ye wala|yeh wala)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do|forward karo)$", "send this to $1", " ko "},
            {"^" + WHO + "\\s+ko\\s+([a-z]+)\\s+(?:ka|ki)\\s+(?:number|contact)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$", "send $2's number to $1", " ko "},
            {"^" + WHO + "\\s+ko\\s+(?:whatsapp\\s+(?:pe|par)\\s+)?(?!(?:ek\\s+)?(?:whatsapp\\s+)?(?:message|msg|sms|whatsapp)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$)(?!\\d)(?!.*\\b(?:photo|photos|pic|pics|tasveer|file|files|video|videos|screenshot|location|paise|paisa|money|rupaye|rupees|rs|payment|otp|password|pin|sticker|stickers|gif|gifs|contact|link|emoji)\\b)(?!(?:ye|yeh|isko|ise|ise\\s+bhi|ye\\s+wala|yeh\\s+wala)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$)(.{2,60}?)\\s+(?:bhejo|bhej do|bhejdo|send karo|send kar do)$", "send a message to $1 saying $2", " ko "},
            {"^" + WHO + "\\s+ko\\s+(?:meri\\s+|apni\\s+)?(?:location|lokeshan|live location)\\s+(?:bhejo|bhej do|send karo|send kar do|share karo)$", "send my location to $1", " ko "},
            {"^(\\d+)\\s+(?:second|seconds|sec)\\s+(?:aage|aage karo|aage kar do|forward karo|skip karo)$", "skip $1 seconds"},
            {"^(\\d+)\\s+(?:second|seconds|sec)\\s+(?:peeche|piche|peeche karo|piche karo|peeche kar do|rewind karo)$", "rewind $1 seconds"},
            {"^(?:peeche|piche|wapas|vapas|back)\\s+(?:jao|chalo|jaao)$", "go back"},
            {"^(?:sab|saare|sare|sabhi|all|anni)\\s+(?:apps?|applications?)\\s+(?:band|bandh|close|clear|muyyi|moosey|musey)(?:\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey))?$", "close all apps"},
            {"^(?:recent|recents|haal ke|pichle|ippati)\\s+apps?\\s+(?:dikhao|dikha do|kholo|chupinchu|chupi)$", "show recent apps"},
            {"^(?:video|gaana|song|music)\\s+(?:chalu|shuru|resume|wapas chalu|start)\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey)$", "resume the video"},
            {"^video\\s+play\\s+(?:cheyi|cheyyi|chey|cheyandi)$", "play the video"},
            {"^(?:meri|mera|apni|naa)\\s+(?:last|aakhri|latest|chivari)\\s+(?:photo|pic|picture|tasveer)\\s+(?:dikhao|dikha do|kholo|chupinchu|chupi)$|^(?:last|latest)\\s+(?:photo|pic)\\s+(?:dikhao|dikha do|kholo|chupinchu)$", "show my last photo"},
            // Facts to remember ("yaad rakho ki meri gaadi level 2 pe hai"); bare "yaad rakho" still saves the screen.
            {"^(?:yaad rakho|yaad rakhna|yaad rakh lo|yad rakho)\\s+(?:ki\\s+)?(?!(?:ye|yeh|isse|ise|isko|is screen ko|ye screen|is page ko)$)(\\S+\\s+.{3,})$", "remember that $1"},
            {"^(?:gurtupettuko|gurthupettuko|gurtu pettuko|gurthu pettuko)\\s+(?!(?:idi|ee screen)$)(\\S+\\s+.{3,})$|^(.{6,}?)\\s+ani\\s+(?:gurtupettuko|gurthupettuko|gurtu pettuko|gurthu pettuko)$", "remember that $1$2", "pettuko"},
            {"^(?:video|gaana|song)\\s+(?:shuru|starting|start)\\s+se\\s+(?:chalao|chala do|lagao|play karo|dikhao)$", "restart the video"},
            {"^comments\\s+(?:kholo|khol do|dikhao|dikha do|open karo|chupinchu)$", "tap comments"},
            {"^(?:awaaz|awaz|aawaz|volume|sound)\\s+(?:bahut\\s+|bohot\\s+|thodi\\s+)?(?:kam|dheemi|dhimi|dheere|halki)\\s+(?:hai|he)$", "volume up"},
            {"^(?:awaaz|awaz|aawaz|volume|sound)\\s+(?:bahut\\s+|bohot\\s+|thodi\\s+)?(?:zyada|jyada|tez|tej|oonchi)\\s+(?:hai|he)$", "volume down"},
            // "call uthao" answers the ringing call (it was read as "call uthao", a person).
            {"^(?:phone|call|fone)\\s+(?:uthao|utha lo|utha do|uthalo|receive karo|pick karo|attend karo|lift karo|ethu|etthu|lift cheyi)$", "answer the call"},
            {"^(?:call|phone)\\s+(?:kisne|kis ne)\\s+(?:kiya|kia)(?:\\s+tha)?$|^(?:koi|kisi ka)\\s+(?:call|phone)\\s+(?:aaya|aya)(?:\\s+tha)?(?:\\s+kya)?$", "who called me"},
            {"^(?:koi\\s+)?(?:message|messages|msg|naya message)\\s+(?:aaya|aya|aaye|aye)(?:\\s+(?:hai|tha))?(?:\\s+kya)?$|^whatsapp\\s+(?:pe|par)\\s+(?:kya|koi message)\\s+(?:aaya|aya)(?:\\s+hai)?$", "catch me up"},
            {"^speaker\\s+(?:pe|par)\\s+(?:daalo|dalo|daal do|karo|rakho)$|^speaker\\s+on\\s+(?:karo|kar do|cheyi)$", "turn on speaker"},
            // "phone garam ho raha hai" was read as "call garam ho raha hai".
            {"^(?:mera\\s+)?phone\\s+(?:bahut\\s+)?(?:garam|hot|heat)\\s+(?:ho raha hai|horaha hai|ho gaya hai|ho gaya|hai|he)$", "is my phone hot"},
            {"^(?:mera\\s+)?phone\\s+(?:kahan|kaha|kidhar)\\s+(?:hai|he)$|^(?:mera\\s+)?phone\\s+(?:dhundo|dhoondo|dhund do|dhoondh do|find karo)$|^naa\\s+phone\\s+ekkada\\s+undi$", "find my phone"},
            {"^phone\\s+(?:restart|reboot)\\s+(?:karo|kar do|kardo|cheyi|cheyyi)$", "open the power menu"},
            {"^phone\\s+(?:ka|ki|ke)\\s+(?:volume|awaaz|awaz)\\s+(?:badhao|badha do|tez karo|zyada karo|full karo)$", "volume up"},
            {"^phone\\s+(?:ka|ki|ke)\\s+(?:volume|awaaz|awaz)\\s+(?:kam karo|kam kar do|ghatao|ghata do|dheere karo)$", "volume down"},
            {"^(?:kya\\s+)?phone\\s+(?:full\\s+)?charge\\s+(?:ho gaya|hua|ho gaya hai)(?:\\s+kya)?$", "battery level"},
            {"^(?:phone\\s+(?:ka\\s+)?)?(?:storage|memory|phone)\\s+full\\s+(?:hai|he|ho gaya|ho gaya hai|ho gayi|ayindi)$", "open storage settings"},
            {"^koi\\s+(?:accha|acha|achha|badhiya|mast|bhi)\\s+(?:gaana|gana|song|music)\\s+(?:chalao|chala do|bajao|baja do|lagao|laga do|sunao)$|^(?:edaina|emaina)\\s+(?:paata|pata|song)\\s+(?:pettu|vinipinchu|play cheyi)$", "play something"},
            {"^(?:aaj\\s+ki\\s+)?(?:khabar|khabarein|khabren|samachar|news)\\s+(?:sunao|suna do|batao|bata do|padho)$|^aaj\\s+ki\\s+(?:khabar|khabarein|samachar|news)$|^(?:vaarthalu|varthalu|news)\\s+(?:cheppu|vinipinchu|chaduvu)$", "tell me the news"},
            {"^(wifi|wi fi|bluetooth)\\s+(?:se\\s+)?(?:connect|jod)\\s+(?:karo|kar do|kardo|cheyi|cheyyi)$", "open $1 settings"},
            {"^(?:ek\\s+|koi\\s+)?(?:fun\\s+|interesting\\s+)?fact\\s+(?:sunao|suna do|batao|bata do)$", "tell me a fun fact"},
            {"^(?:ek\\s+|koi\\s+)?(?:motivational\\s+|achha\\s+|accha\\s+)?(?:quote|thought|suvichar)\\s+(?:sunao|suna do|batao|bata do)$", "tell me a quote"},
            {"^(?:ek\\s+|koi\\s+)?(?:joke|chutkula|chutkule)\\s+(?:sunao|suna do|batao|bata do|cheppu)$", "tell me a joke"},
            {"^(?:ek\\s+|meri\\s+ek\\s+)?(?:photo|foto|pic|picture|tasveer)\\s+(?:kheecho|kheencho|khicho|khinch lo|kheench lo|kheench do|khich lo|le lo|lo|click karo|teesko|tiyi|teeyi)$", "take a photo"},
            {"^(?:ek\\s+)?selfie\\s+(?:le lo|kheecho|khicho|click karo|teesko|tiyi|teeyi)$", "take a selfie"},
            {"^screen\\s+(?:record|recording)\\s+(?:karo|kar do|kardo|shuru karo|start karo|chalu karo|cheyi|start cheyi)$", "start screen recording"},
            {"^(\\d+)\\s+(?:ghante|ghanta|ghanton|gante|gantalu|ganta)\\s+(?:ke liye|tak|varaku|ki)\\s+(?:phone\\s+)?silent(?:\\s+(?:on|mode))?\\s+(?:karo|kar do|kardo|pe daalo|par daalo|cheyi|pettu)$", "silence my phone for $1 hours"},
            {"^(\\d+)\\s+(?:minute|minutes|minat|mins|min|nimishalu|nimishaalu)\\s+(?:ke liye|tak|varaku|ki)\\s+(?:phone\\s+)?silent(?:\\s+(?:on|mode))?\\s+(?:karo|kar do|kardo|pe daalo|par daalo|cheyi|pettu)$", "silence my phone for $1 minutes"},
            {"^(\\d+)\\s+(?:ghante|ghanta|ghanton|gante|gantalu|ganta)\\s+(?:ke liye|tak|varaku|ki)\\s+(?:dnd|do not disturb)(?:\\s+(?:on|mode))?\\s+(?:karo|kar do|kardo|pe daalo|par daalo|cheyi|pettu)$", "turn on do not disturb for $1 hours"},
            {"^(\\d+)\\s+(?:minute|minutes|minat|mins|min|nimishalu|nimishaalu)\\s+(?:ke liye|tak|varaku|ki)\\s+(?:dnd|do not disturb)(?:\\s+(?:on|mode))?\\s+(?:karo|kar do|kardo|pe daalo|par daalo|cheyi|pettu)$", "turn on do not disturb for $1 minutes"},
            {"^(?:tumhe|tujhe|aapko|apko)\\s+(?:mere\\s+baare\\s+(?:mein|me)\\s+)?kya\\s+(?:kya\\s+)?yaad\\s+(?:hai|he)$|^maine\\s+(?:tumhe\\s+|tujhe\\s+)?kya\\s+(?:kya\\s+)?yaad\\s+(?:rakhne|rakhne ko|rakhna)\\s+(?:ko\\s+)?(?:kaha|bola)\\s+tha$|^neeku\\s+(?:emi|em|enti|emaina)\\s+gurtundi$|^nenu\\s+(?:emi|em)\\s+gurtupettukomannanu$", "what do you remember"},
            {"^ghar\\s+(?:jaane|jane|pahunchne|pahuchne|pohochne)\\s+(?:mein|me|main)\\s+kitna\\s+(?:time|samay|der|waqt)\\s+(?:lagega|lagta hai|lagegi|lag jayega)$|^ghar\\s+(?:kitni|kitna)\\s+(?:door|dur)\\s+(?:hai|he)$|^intiki\\s+(?:entha|enta)\\s+(?:time|sepu|dooram|duram)(?:\\s+(?:padutundi|undi))?$", "how long to get home"},
            {"^(?!(?:ghar|ye|yeh|ya|wo|woh|vo|voh|abhi|ab|aur|kya|kitna|kitni|aap|tum|main|mai|hum|phone|battery|wahan|vahan|yahan|usse|isse)\\b)([a-z][a-z ]{1,28}?)\\s+(?:jaane|jane|pahunchne|pahuchne|pohochne)\\s+(?:mein|me|main)\\s+kitna\\s+(?:time|samay|der|waqt)\\s+(?:lagega|lagta hai|lagegi|lag jayega)$", "how long to reach $1", "kitna"},
            {"^(?!(?:ghar|ye|yeh|ya|wo|woh|vo|voh|abhi|ab|aur|kya|kitna|kitni|aap|tum|main|mai|hum|phone|battery|wahan|vahan|yahan|usse|isse)\\b)([a-z][a-z ]{1,28}?)\\s+(?:kitni|kitna)\\s+(?:door|dur)\\s+(?:hai|he)$", "how far is $1", "door|dur"},
            {"^(?:video\\s+|gaana\\s+|song\\s+|isko\\s+|ise\\s+|deenini\\s+)?(pause|play|resume|skip|mute|unmute)\\s+(?:karo|kar do|kardo|kar dijiye|cheyi|cheyyi|chey|cheyandi)$", "$1"},
            {"^(?:video\\s+|is video\\s+|isko\\s+|ise\\s+|ye\\s+|yeh\\s+|ee video\\s+|deenini\\s+)?(?:ko\\s+)?(like|subscribe|share|save|full screen|fullscreen)\\s+(?:karo|kar do|kardo|kar dijiye|cheyi|cheyyi|chey|cheyandi)$", "tap $1"},
            {"^(?:reply|jawab|javab)\\s+(?:karo|kar do|kardo|kar dijiye|do|de do|dedo|likho|bhejo|cheyi|cheyyi|chey|ivvu)$", "reply"},
            // "jawab do rahul ko haan", "rahul ko jawab do haan", "rahul ko reply karo ok": a reply to Rahul saying "haan", not the last chat.
            {"^(?:reply|jawab|javab)\\s+(?:karo|kar do|kardo|kar dijiye|do|de do|dedo|likho|bhejo)\\s+(?!(?:usko|isko|unko|inko|mujhe|mujhko|sabko|use|ise|is|us|ye|yeh|wo|woh|ki|ko|haan|nahi|ok)\\b)([a-z]{2,20})\\s+(?:ko|ku)\\s+(.+)$", "reply to $1 saying $2"},
            {"^(?!(?:usko|isko|unko|inko|mujhe|mujhko|sabko|use|ise|is|us|ye|yeh|wo|woh|ki|ko|haan|nahi|ok)\\b)([a-z]{2,20})\\s+(?:ko|ku)\\s+(?:reply|jawab|javab)\\s+(?:karo|kar do|kardo|kar dijiye|do|de do|dedo|likho|bhejo)\\s+(?:ki\\s+)?(.+)$", "reply to $1 saying $2"},
            {"^(?:reply|jawab|javab)\\s+(?:karo|kar do|kardo|kar dijiye|do|de do|dedo|likho|bhejo|cheyi|cheyyi|chey|ivvu)\\s+(?:ki\\s+)?(.{2,})$", "reply saying $1"},
            {"^(?:send|bhej)\\s+(?:karo|kar do|kardo|do|de do|dedo|cheyi|cheyyi|chey)$|^(?:ab\\s+)?(?:bhejo|bhej do|bhejdo)$|^pampu$|^pampinchu$", "tap send"},
            {"^(copy|paste|cut)\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey)$", "$1"},
            {"^(?:sab|sabh|sabhi|sara|saara|pura|poora|anni|antha|motham)\\s+select\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey)$", "select all"},
            {"^chup(?:\\s+(?:karo|kar jao|ho jao|raho|rahiye|ho))?$|^nishabdanga\\s+undu$|^matladaku$", "be quiet"},
            {"^(?:phir\\s+se|fir\\s+se|dobara|ek\\s+baar\\s+aur|ek\\s+bar\\s+aur|malli|marla|inkosari)(?:\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey))?$", "do it again"},
            {"^(night mode|dark mode)\\s+(?:on|chalu|shuru)\\s*(?:karo|kar do|kardo|cheyi|cheyyi|chey)?$|^light mode\\s+(?:off|band)\\s*(?:karo|kar do|kardo|cheyi|cheyyi|chey)?$", "turn on dark mode"},
            {"^(night mode|dark mode)\\s+(?:off|band)\\s*(?:karo|kar do|kardo|cheyi|cheyyi|chey)?$|^light mode\\s+(?:on|chalu|shuru)\\s*(?:karo|kar do|kardo|cheyi|cheyyi|chey)?$", "turn off dark mode"},
            {"^(?:mujhe\\s+)?(\\d{1,2}(?:[:. ]\\d{2})?)\\s+baje\\s+(?:yaad|yad)\\s+(?:dilana|dila dena|dilaana|dila do|dilao|dila dijiye|karana|kara dena)$|^(?:mujhe\\s+)?(?:yaad|yad)\\s+(?:dilana|dila dena|dilaana|dila do|dilao|dila dijiye|karana|kara dena)\\s+(\\d{1,2}(?:[:. ]\\d{2})?)\\s+baje$", "remind me at $1$2"},
            {"^(?:mujhe\\s+)?(\\d+)\\s+(?:minute|minat|mins|min)\\s+(?:baad|bad|mein|me)\\s+(?:yaad|yad)\\s+(?:dilana|dila dena|dilaana|dila do|dilao|dila dijiye|karana|kara dena)$", "remind me in $1 minutes to reminder"},
            {"^(?:mujhe\\s+)?(\\d+)\\s+(?:ghante|ghanta|gante)\\s+(?:baad|bad|mein|me)\\s+(?:yaad|yad)\\s+(?:dilana|dila dena|dilaana|dila do|dilao|dila dijiye|karana|kara dena)$", "remind me in $1 hours to reminder"},
            {"^(?:har\\s+roz|har\\s+din|roz|rozana|roj|daily|everyday|roju|prati roju|rojuu)\\s+(?:subah\\s+|savere\\s+|udayam\\s+)(\\d{1,2}(?:[:. ]\\d{2})?)\\s+(?:baje|ki|ku)\\s+(?:ka\\s+|ki\\s+)?(?:alarm|alaram)\\s+(?:lagao|laga do|lagado|set karo|set kar do|rakho|pettu|petti|set cheyi)$", "set an alarm for $1 am every day"},
            {"^(?:har\\s+roz|har\\s+din|roz|rozana|roj|daily|everyday|roju|prati roju|rojuu)\\s+(\\d{1,2}(?:[:. ]\\d{2})?)\\s+(?:baje|ki|ku)\\s+(?:ka\\s+|ki\\s+)?(?:alarm|alaram)\\s+(?:lagao|laga do|lagado|set karo|set kar do|rakho|pettu|petti|set cheyi)$", "set an alarm for $1 every day"},
            {"^(?:sab\\s+|saare\\s+|sare\\s+|sari\\s+|anni\\s+)?(?:notification|notifications|notifikeshan)\\s+(?:clear|hatao|hata do|saaf|saf|delete)\\s*(?:karo|kar do|kardo|cheyi|cheyyi|chey)?$", "clear all notifications"},
            {"^(?:kitne|kitni)\\s+(?:message|messages|msg|naye message)\\s+(?:aaye|aye|aaye hain|aaye hai|hain|hai)(?:\\s+kya)?$|^(?:enni|entha)\\s+(?:messages|message)\\s+(?:vachayi|vachindi|vacchayi)$", "catch me up"},
            {"^(?:kitne|kitni)\\s+(?:missed\\s+call|missed\\s+calls|call|calls)\\s+(?:aaye|aye|hain|hai|aaye hain|miss hue|miss hui)(?:\\s+kya)?$|^(?:enni|entha)\\s+(?:missed\\s+)?calls?\\s+(?:vachayi|vachindi|miss ayyayi)$", "who called me"},
            {"^(?:aaj|aj)\\s+(?:ka|ki|mera|meri)\\s+(?:schedule|plan|meetings?|calendar)\\s+(?:batao|bata do|kya hai|dikhao|sunao)$|^(?:aaj|aj)\\s+(?:meri\\s+|koi\\s+)?meeting\\s+(?:hai|he)(?:\\s+kya)?$|^(?:ee roju|ivvala)\\s+(?:naa\\s+)?(?:schedule|meetings?|plan)\\s+(?:enti|emiti|cheppu)$", "what's on my calendar today"},
            {"^(?:kal|kl)\\s+(?:ka|ki|mera|meri)\\s+(?:schedule|plan|meetings?|calendar)\\s+(?:batao|bata do|kya hai|dikhao|sunao)$|^(?:kal|kl)\\s+(?:meri\\s+|koi\\s+)?meeting\\s+(?:hai|he)(?:\\s+kya)?$|^repu\\s+(?:naa\\s+)?(?:schedule|meetings?|plan)\\s+(?:enti|emiti|cheppu)$", "what's on my calendar tomorrow"},
            {"^(?:mera|meri)\\s+(calendar|gallery|camera|contacts|files|notes|clock|settings)\\s+(?:kholo|khol do|dikhao|open karo)$", "open $1"},
            {"^(?:ek\\s+)?note\\s+(?:likho|likh lo|likh do|karo|kar lo|bana lo|banao|rasko|rayi|raasko)\\s+(?:ki\\s+)?(.{3,})$", "take a note $1"},
            {"^(?:ek\\s+)?(?:whatsapp\\s+)?(?:message|msg|sandesh)\\s+(?:bhejo|bhej do|likho|likh do|karna hai|bhejna hai|pampu|pampali)$", "send message to someone"},
            {"^(?:phone\\s+(?:ka|ki)\\s+)?(?:storage|space|jagah|memory card)\\s+(?:kitna|kitni)\\s+(?:bacha|bachi|free|khali)\\s+(?:hai|he)$|^(?:kitna|kitni)\\s+(?:storage|jagah|space)\\s+(?:bacha|bachi|khali|free)\\s+(?:hai|he)$|^(?:phone|storage)\\s+(?:ka\\s+storage\\s+)?full\\s+(?:ho gaya|hai|ho gayi)(?:\\s+kya)?$", "how much storage is left", "storage|jagah|space|full"},
            {"^(?:kya\\s+)?(?:phone|mobile)\\s+charge\\s+(?:ho raha hai|ho rha hai|ho rahi hai)(?:\\s+kya)?$|^charging\\s+(?:ho rahi hai|ho raha hai|chal rahi hai|chalu hai)(?:\\s+kya)?$|^(?:phone\\s+)?charge\\s+(?:avutunda|avtunda|ekkutunda)$", "is my phone charging", "charg"},
            {"^(?:phone\\s+(?:ki\\s+)?)?screen\\s+(?:band|off|bandh)\\s+(?:karo|kar do|kardo)$|^screen\\s+(?:off|aapu|aapey)\\s*(?:cheyi|chey)?$", "turn off the screen", "screen"},
            {"^(?:meri\\s+|mere\\s+|naa\\s+)?(?:notification|notifications|notifikeshan)\\s+(?:dikhao|dikha do|padho|padh do|sunao|batao|chupinchu|chupi|chadavu)$|^(?:kya\\s+)?(?:koi\\s+)?(?:notification|notifications)\\s+(?:aaya|aayi|aaye|hai)(?:\\s+kya)?$", "show notifications", "notif"},
            {"^whatsapp\\s+(?:pe|par|se|lo|mein)\\s+(video\\s+)?call\\s+(?:karo|kar do|lagao|cheyi)\\s+([a-z][a-z ]{0,20}?)\\s+(?:ko|ki|ku)$", "$1call $2 on whatsapp", "whatsapp"},
            {"^(\\d+(?:\\.\\d+)?)\\s+(?:guna|gunaa|into|x)\\s+(\\d+(?:\\.\\d+)?)(?:\\s+(?:kitna|kitne|kya|entha|enta))?(?:\\s+(?:hota hai|hote hain|hai|hoga|avutundi))?$", "what's $1 times $2"},
            {"^(\\d+(?:\\.\\d+)?)\\s+(?:jama|plus|aur|mein|me)\\s+(\\d+(?:\\.\\d+)?)\\s+(?:kitna|kitne|kya|entha|enta)(?:\\s+(?:hota hai|hote hain|hai|hoga|avutundi))?$", "what's $1 plus $2"},
            {"^(\\d+(?:\\.\\d+)?)\\s+(?:minus|ghata|ghatao)\\s+(\\d+(?:\\.\\d+)?)(?:\\s+(?:kitna|kitne|kya|entha|enta))?(?:\\s+(?:hota hai|hote hain|hai|hoga|avutundi))?$", "what's $1 minus $2"},
            {"^(\\d+(?:\\.\\d+)?)\\s+(?:bata|baata|divided by|bhag|by)\\s+(\\d+(?:\\.\\d+)?)(?:\\s+(?:kitna|kitne|kya|entha|enta))?(?:\\s+(?:hota hai|hote hain|hai|hoga|avutundi))?$", "what's $1 divided by $2"},
            {"^(?:sikka|coin)\\s+(?:uchalo|uchhalo|uchaalo|toss karo|flip karo|veyyi|egaraveyi)$|^toss\\s+(?:karo|kar do|cheyi)$", "flip a coin"},
            {"^(?:dice|pasa|paasa)\\s+(?:phenko|feko|daalo|roll karo|veyyi)$", "roll a dice"},
            {"^(?:umbrella|chhata|chata|chatri|godugu)\\s+(?:le jau|le jaun|le ke jau|lena chahiye|le jana chahiye|teesukella|teesukovala)(?:\\s+kya)?$|^(?:should i|do i need to)\\s+(?:take|carry|bring)\\s+(?:an\\s+)?umbrella(?:\\s+today)?$", "will it rain today"},
            {"^(?:mere|mera|meri)\\s+alarms?\\s+(?:dikhao|batao|dikha do)$|^(?:kitne|kitni)\\s+baje\\s+(?:ka\\s+)?alarm\\s+(?:hai|laga hai|set hai)$|^alarm\\s+(?:kitne|kitni)\\s+baje\\s+ka\\s+(?:hai|laga hai)$", "when is my next alarm", "alarm"},
            {"^(about phone|developer options)\\s+(?:kholo|khol do|open karo|dikhao|open cheyi|chupinchu)$", "open $1 settings", "about|developer"},
            {"^(?:mera\\s+|meri\\s+)?(?:phone|mobile)\\s+(?:bahut\\s+|bohot\\s+|kaafi\\s+)?(?:slow|hang|atak|stuck)\\s+(?:hai|ho raha hai|ho gaya hai|ho gaya|chal raha hai|raha hai)$|^(?:phone|mobile)\\s+(?:ki|ka)\\s+speed\\s+(?:badhao|tez karo|fast karo)$|^(?:phone|mobile)\\s+fast\\s+karo$|^ram\\s+(?:clear|khali|saaf|free)\\s+karo$|^phone\\s+(?:slow|hang)\\s+(?:avutundi|aipoyindi|ayyindi)$", "is my phone slow", "slow|hang|atak|stuck|speed|fast|ram"},
            {"^(?:background|piche ke|peeche ke|saare|sare)\\s+apps?\\s+(?:band|close|clear)\\s+(?:karo|kar do|kardo|cheyi)$", "close all apps", "apps"},
            {"^(?:call|mic|mike|microphone|meri awaaz|apni awaaz)\\s+(?:mute|band|off|bandh)\\s+(?:karo|kar do|kardo|cheyi)$", "mute my mic", "mute|band|off|bandh"},
            {"^(?:call|mic|mike|microphone|meri awaaz|apni awaaz)\\s+(?:unmute|on|chalu|wapas on)\\s+(?:karo|kar do|kardo|cheyi)$", "unmute my mic", "unmute|on|chalu"},
            {"^(?:mere\\s+|naa\\s+)?whatsapp\\s+(?:ke\\s+)?(?:messages?|msgs?)\\s+(?:padho|padh do|sunao|batao|chadavu|vinipinchu)$", "read my whatsapp messages", "whatsapp"},
            {"^(?:kisi ka|kisika|koi|koi naya)\\s+(?:message|msg)\\s+(?:aaya|aya|aaya hai|hai)(?:\\s+kya)?$|^(?:last|aakhri|pichla)\\s+(?:message|msg)\\s+(?:kisne|kis ne)\\s+(?:bheja|kiya)(?:\\s+hai)?$|^(?:naaku|naku)\\s+(?:evaraina|evaru)\\s+(?:message|msg)\\s+(?:chesara|chesaru|pampara)$", "any new messages", "message|msg"},
            {"^(?!(?:kisi|kaun|tum|aap|maine|main|usne|isne|sabne)\\b)([a-z][a-z ]{0,20}?)\\s+ne\\s+(?:kya|kya kya)\\s+(?:bola|kaha|bheja|likha|message kiya)(?:\\s+hai)?$", "what did $1 say", "bola|kaha|bheja|likha|kiya"},
            {"^(?:ye|yeh|yah|is|iss|ish|isko|ise|ee|idi|idhi|dinni|dini|deenni|deeni)(?:\\s+(?:photo|pic|picture|screenshot|image|foto|video|reel|post|song|gaana|gana|paata|short|clip|page|article|product|message|msg))?\\s+(?:(?:ko|ni)\\s+)?(?!(?:paisa|paise|paisalu|money|dabbu|dabbulu|rupees|rupaye|number|link|url|app|otp|pin|password|file|location|contact)\\b)([a-z][a-z ]{0,20}?)\\s+(?:ko|ki|ku|ke saath|tho)\\s+(?:bhejo|bhej do|bhejdo|bhejna|send karo|send kar do|send chey+i?|share karo|share kar do|share chey+i?|forward karo|forward kar do|forward chey+i?|pampu|pampinchu|pampandi|pampinchandi|pampey+i?)$", "send this photo to $1", "bhej|pamp|send|share|forward"},
            {"^(?:tumne|aapne|tum ne|aap ne)\\s+kya\\s+(?:bola|kaha)(?:\\s+abhi)?$|^(?:kya|kya kaha|kya bola)\\s*(?:tumne|aapne)?$|^(?:nuvvu|meeru)\\s+(?:emi|em|emannavu)\\s*(?:annavu|annaru|cheppavu|chepparu)?$", "what did you say"},
            {"^(?:app|is app|ye app)\\s+se\\s+(?:bahar|baahar)\\s+(?:niklo|nikal jao|jao|aao)$", "close this app"},
            // Things on screen: "is link ko ravi ko bhejo", "is number pe call karo", "ye number save karo"
            {"^(?:is|iss|ye|yeh|yah|ee)\\s+(?:link|url)\\s+(?:(?:ko|ni)\\s+)?([a-z][a-z ]{0,20}?)\\s+(?:ko|ki|ku|ke saath|tho)\\s+(?:bhejo|bhej do|bhejdo|bhejna|send karo|send kar do|send chey+i?|share karo|share kar do|share chey+i?|forward karo|forward kar do|forward chey+i?|pampu|pampinchu|pampandi|pampinchandi|pampey+i?)$", "send this link to $1"},
            {"^(?:is|iss|ye|yeh)\\s+number\\s+(?:pe|par|ko)?\\s*(?:call|phone|fone)\\s+(?:karo|kar do|lagao|milao)$", "call this number"},
            {"^(?:is|iss|ye|yeh)\\s+number\\s+(?:ko\\s+)?(?:lagao|milao|dial karo)$", "call this number"},
            {"^(?:is|iss|ye|yeh)\\s+number\\s+(?:ko\\s+)?(?:save|sev|contact mein save)\\s+(?:karo|kar do|kar lo)$", "save this number"},
            // Reading the screen and parking: "ye page padho", "ye kya likha hai", "isko hindi mein translate karo", "gaadi b2 pe park ki hai"
            {"^(?:ye|yeh|is|iss)?\\s*(?:page|screen|sab)?\\s*(?:ko\\s+)?(?:padho|padh do|padh ke sunao|padhkar sunao)$|^(?:ye|yeh|yahan|idhar)\\s+kya\\s+likha\\s+(?:hai|he)$", "read this"},
            {"^(?:is|iss|ye|yeh)\\s+(?:page|screen|article)\\s+ka\\s+(?:summary|saar|saransh)\\s+(?:do|batao|bolo|sunao)$", "summarize this page"},
            {"^(?:isko|ise|ye|yeh|is)\\s+(hindi|english|telugu|tamil|kannada|marathi|bengali|urdu)\\s+(?:mein|me|main)\\s+(?:translate|anuvad)\\s+(?:karo|kar do|kardo)$", "translate this to $1"},
            {"^(?:maine\\s+)?(?:meri\\s+)?(?:car|gaadi|gadi|bike|scooty)\\s+(.{1,30}?)\\s+(?:pe|par|mein|me)\\s+park\\s+(?:ki|kiya|kari)\\s+(?:hai|he)$", "remember i parked at $1"},
            {"^(?:maine\\s+)?(?:meri\\s+)?(?:car|gaadi|gadi|bike|scooty)\\s+kahan\\s+park\\s+(?:ki|kiya|kari)\\s+(?:thi|tha|hai)$", "what did i tell you about parked"},
            {"^(?:ek\\s+|meri\\s+)?selfie\\s+(?:khincho|kheencho|khich lo|kheench lo|khinch do|nikalo|le lo|lelo)$", "take a selfie"},
            {"^(?:ek\\s+|meri\\s+)?(?:photo|foto|pic|tasveer|tasvir)\\s+(?:khincho|kheencho|khich lo|kheench lo|khinch do|nikalo|le lo|lelo)$", "take a photo"},
            // Quiet modes: "meeting mein hoon", "focus mode on karo", "meeting khatam", "sone ja raha hoon"
            {"^(?:main\\s+)?(?:meeting|class|exam)\\s+(?:mein|me|main)\\s+(?:hoon|hu|hun)$|^(?:meeting|focus|study|class)\\s+mode\\s+(?:on|chalu|shuru)\\s+(?:karo|kar do|kardo)$", "meeting mode for 1 hour"},
            {"^(?:meeting|focus|study|class|bedtime|sleep)\\s+mode\\s+(?:off|band|bandh)\\s+(?:karo|kar do|kardo)$|^meeting\\s+(?:khatam|khatm|over)(?:\\s+(?:ho\\s+gayi|ho\\s+gaya|hui|hai))?$", "turn off do not disturb"},
            {"^(?:bedtime|sleep)\\s+mode\\s+(?:on|chalu)\\s+(?:karo|kar do|kardo)$", "turn on do not disturb"},
            {"^(?:main\\s+|mai\\s+)?(?:sone|so ne)\\s+(?:ja|jaa)\\s+(?:raha|rahi)\\s+(?:hoon|hu|hun)$", "good night"},
            // Calling back: "missed call wale ko call karo", "dobara call karo", "ravi ko phir se call karo"
            {"^(?:missed\\s+call\\s+wale|jisne\\s+(?:abhi\\s+)?(?:call|phone)\\s+kiya(?:\\s+tha)?|last\\s+caller|aakhri\\s+number|last\\s+number)\\s*(?:ko|pe|par|usko|use)?\\s*(?:wapas\\s+|vapas\\s+)?(?:call|phone)\\s+(?:karo|kar do|lagao|milao)$|^(?:dobara|phir se|fir se|wapas|vapas)\\s+(?:call|phone)\\s+(?:karo|kar do|lagao|milao)$", "call back"},
            {"^([a-z][a-z ]{0,20}?)\\s+ko\\s+(?:dobara|phir se|fir se|wapas|vapas)\\s+(?:call|phone)\\s+(?:karo|kar do|lagao|milao)$", "call $1", "dobara|phir se|fir se|wapas|vapas"},
            {"^(\\d+)\\s+(?:rupaye\\s+|rupees\\s+)?(?:ko\\s+)?(\\d+)\\s+(?:mein|me|main)\\s+(?:baanto|banto|baant do|divide karo)$", "split $1 between $2 people"},
            // Daily reminders: "roz raat 9 baje dawai yaad dilana", "har din subah 7 baje walk ki yaad dilana"
            {"^(?:roz|rozana|roj|har\\s+din|har\\s+roz|daily|everyday)\\s+(?:subah|savere)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+liye\\s+)?(?:yaad\\s+dilana|yaad\\s+dila\\s+dena|yaad\\s+dilao|yaad\\s+karana|remind\\s+karna|remind\\s+karo)$", "remind me to $2 at $1 am every day"},
            {"^(?:roz|rozana|roj|har\\s+din|har\\s+roz|daily|everyday)\\s+(?:sham|shaam|raat|rat|dopahar|dophar)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+liye\\s+)?(?:yaad\\s+dilana|yaad\\s+dila\\s+dena|yaad\\s+dilao|yaad\\s+karana|remind\\s+karna|remind\\s+karo)$", "remind me to $2 at $1 pm every day"},
            {"^(?:roz|rozana|roj|har\\s+din|har\\s+roz|daily|everyday)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:ki\\s+|ka\\s+|ke\\s+liye\\s+)?(?:yaad\\s+dilana|yaad\\s+dila\\s+dena|yaad\\s+dilao|yaad\\s+karana|remind\\s+karna|remind\\s+karo)$", "remind me to $2 at $1 every day"},
            {"^(?:video|gaana|song)\\s+(?:(\\d{1,3})\\s+(?:second|seconds|sec)\\s+)?(?:aage|aagey)\\s+(?:karo|kar do|badhao)(?:\\s+(\\d{1,3})\\s+(?:second|seconds|sec))?$", "forward"},
            {"^(?:video|gaana|song)\\s+(?:(\\d{1,3})\\s+(?:second|seconds|sec)\\s+)?(?:peeche|piche|pichhe)\\s+(?:karo|kar do|le jao)(?:\\s+(\\d{1,3})\\s+(?:second|seconds|sec))?$", "rewind"},
            // Calendar: "kal 3 baje meeting add karo", "aaj sham 6 baje dentist calendar mein daalo"
            {"^kal\\s+(?:subah|savere)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:(?:calendar|calender)\\s+(?:mein|me|main|pe)\\s+)?(?:add\\s+karo|add\\s+kar\\s+do|daalo|dalo|daal\\s+do|likh\\s+lo|schedule\\s+karo)$", "add $2 tomorrow at $1 am to my calendar"},
            {"^kal\\s+(?:sham|shaam|raat|rat|dopahar|dophar)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:(?:calendar|calender)\\s+(?:mein|me|main|pe)\\s+)?(?:add\\s+karo|add\\s+kar\\s+do|daalo|dalo|daal\\s+do|likh\\s+lo|schedule\\s+karo)$", "add $2 tomorrow at $1 pm to my calendar"},
            {"^kal\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:(?:calendar|calender)\\s+(?:mein|me|main|pe)\\s+)?(?:add\\s+karo|add\\s+kar\\s+do|daalo|dalo|daal\\s+do|likh\\s+lo|schedule\\s+karo)$", "add $2 tomorrow at $1 to my calendar"},
            {"^aaj\\s+(?:subah|savere)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:(?:calendar|calender)\\s+(?:mein|me|main|pe)\\s+)?(?:add\\s+karo|add\\s+kar\\s+do|daalo|dalo|daal\\s+do|likh\\s+lo|schedule\\s+karo)$", "add $2 today at $1 am to my calendar"},
            {"^aaj\\s+(?:sham|shaam|raat|rat|dopahar|dophar)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:(?:calendar|calender)\\s+(?:mein|me|main|pe)\\s+)?(?:add\\s+karo|add\\s+kar\\s+do|daalo|dalo|daal\\s+do|likh\\s+lo|schedule\\s+karo)$", "add $2 today at $1 pm to my calendar"},
            {"^aaj\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(.+?)\\s+(?:(?:calendar|calender)\\s+(?:mein|me|main|pe)\\s+)?(?:add\\s+karo|add\\s+kar\\s+do|daalo|dalo|daal\\s+do|likh\\s+lo|schedule\\s+karo)$", "add $2 today at $1 to my calendar"},
            {"^(?:mera\\s+|mere\\s+)?(?:email|emails|mail|mails|inbox)\\s+(?:check\\s+karo|dekho|dikhao)$|^(?:koi\\s+)?(?:naya|nayi)\\s+(?:email|mail)\\s+(?:aaya|aayi|aai)\\s+(?:kya|hai)$", "any new emails"},
            {"^(?:last\\s+|aakhri\\s+)?(?:email|mail)\\s+(?:padho|padh\\s+do|padhkar\\s+sunao)$", "read my last email"},
            {"^(?:aaj\\s+ka\\s+|aaj\\s+)?(?:mausam|weather)\\s+(?:batao|bata do|bolo|kaisa hai|kya hai|kaisa rahega|dikhao|ka haal)$", "what's the weather"},
            {"^kal\\s+(?:ka\\s+)?(?:mausam|weather)\\s+(?:batao|bata do|bolo|kaisa hai|kya hai|kaisa rahega|kaisa hoga|dikhao)$", "what's the weather tomorrow"},
            {"^(?!(?:aaj|kal|abhi|mera|meri|yahan|idhar)\\b)([a-z][a-z ]{1,20}?)\\s+(?:ka|ki|mein|me|main)\\s+(?:mausam|weather)\\s+(?:batao|bata do|bolo|kaisa hai|kya hai|kaisa rahega|dikhao)$", "weather in $1", "mausam|weather"},
            {"^brightness\\s+(?:ko\\s+)?(\\d{1,3})\\s*(?:percent|%)?\\s*(?:pe|par|tak)?\\s*(?:karo|kar do|kardo|rakho|set karo|pettu|cheyi|chey)$", "set brightness to $1", "brightness"},
            {"^(?:volume|awaaz|awaz)\\s+(?:ko\\s+)?(\\d{1,3})\\s*(?:percent|%)?\\s*(?:pe|par|tak)?\\s*(?:karo|kar do|kardo|rakho|set karo|pettu|cheyi|chey)$", "set volume to $1", "volume|awaaz|awaz"},
            {"^(?:brightness|velugu)\\s+(?:full|max|poora|puri)\\s+(?:karo|kar do|cheyi|chey|pettu)$", "brightness full", "brightness|velugu"},
            {"^(?:screen|phone|mobile)\\s+(?:ko\\s+)?(?:bright|tez)\\s+(?:karo|kar do|cheyi)$", "brightness up", "bright|tez"},
            {"^(?:screen|phone|mobile)\\s+(?:ko\\s+)?(?:dim|halka)\\s+(?:karo|kar do|cheyi)$", "brightness down", "dim|halka"},
            {"^(\\d{1,3})\\s+(?:minute|minutes|min|mins)\\s+(?:baad|mein|me)\\s+(?:mujhe\\s+)?(?:uthana|utha dena|utha do|jagana|jaga dena|jaga do)$", "wake me in $1 minutes", "uth|jaga"},
            {"^(\\d{1,2})\\s+(?:ghante|ghanta|ghanton)\\s+(?:baad|mein|me)\\s+(?:mujhe\\s+)?(?:uthana|utha dena|utha do|jagana|jaga dena|jaga do)$", "wake me in $1 hours", "uth|jaga"},
            {"^(?:ek\\s+)?(?:ghante|ghanta)\\s+(?:baad|mein|me)\\s+(?:mujhe\\s+)?(?:uthana|utha dena|utha do|jagana|jaga dena|jaga do)$", "wake me in 1 hour", "uth|jaga"},
            {"^(?:aadhe|aadha|adhe|adha)\\s+(?:ghante|ghanta)\\s+(?:baad|mein|me)\\s+(?:mujhe\\s+)?(?:uthana|utha dena|utha do|jagana|jaga dena|jaga do)$", "wake me in 30 minutes", "uth|jaga"},
            {"^(?:screen|display)\\s+(?:ko\\s+)?(?:on rakho|chalu rakho|on hi rehne do|band mat (?:hone do|karo|hona)|off mat (?:hone do|karo))$|^(?:screen|display)\\s+(?:on lo unchu|aapakandi|off cheyyaku|off cheyaku)$", "screen timeout 30 minutes", "rakho|rehne|mat|unchu|aapakandi|cheyyaku|cheyaku"},
            {"^split\\s+screen\\s+(?:karo|kar do|kholo|on karo|chalu karo|lagao|cheyi|chey|pettu|on cheyi|open cheyi)$|^screen\\s+(?:ko\\s+)?(?:do|2)\\s+(?:hisson|hisso|parts?)\\s+(?:mein|me)\\s+(?:baanto|karo|kar do)$", "split screen", "split|hiss|part"},
            {"^(?:apne\\s+|mere\\s+)?ghar\\s+(?:(?:jaane|jane)\\s+)?(?:ka|ki|ke)\\s+(?:rasta|raasta|route|direction|directions)\\s+(?:batao|bata do|dikhao|dikha do|chalu karo|lagao)$", "navigate home", "ghar"},
            {"^(?!(?:ghar|ye|yeh|is|us)\\b)([a-z][a-z ]{1,25}?)\\s+(?:jaane|jane)\\s+(?:ka|ki|ke)\\s+(?:rasta|raasta|route|direction|directions)\\s+(?:batao|bata do|dikhao|dikha do|chalu karo|lagao)$", "navigate to $1", "jaane|jane"},
            {"^ghar\\s+kitni\\s+der\\s+(?:mein|me)\\s+(?:pahunchunga|pahunchungi|pahuchunga|pahuchungi|pahunchenge|pahunch jaunga|pahunch jaungi)$", "how long to get home", "ghar"},
            {"^(?!(?:ghar|main|hum)\\b)([a-z][a-z ]{1,25}?)\\s+kitni\\s+der\\s+(?:mein|me)\\s+(?:pahunchunga|pahunchungi|pahuchunga|pahuchungi|pahunchenge|pahunch jaunga|pahunch jaungi)$", "how long to reach $1", "kitni der"},
            {"^traffic\\s+(?:kaisa|kaisi)\\s+(?:hai\\s+)?ghar\\s+tak(?:\\s+hai)?$|^ghar\\s+tak\\s+(?:ka\\s+)?traffic\\s+(?:kaisa|kaisi)\\s+hai$", "how long to get home", "traffic"},
            {"^traffic\\s+(?:kaisa|kaisi)\\s+(?:hai\\s+)?([a-z][a-z ]{1,25}?)\\s+tak(?:\\s+hai)?$|^([a-z][a-z ]{1,25}?)\\s+tak\\s+(?:ka\\s+)?traffic\\s+(?:kaisa|kaisi)\\s+hai$", "how long to reach $1$2", "traffic"},
            {"^(?:phone|mobile|battery)\\s+(?:aur\\s+)?kab\\s+tak\\s+(?:chalega|chalegi|chalegaa)$|^(?:phone|mobile|battery|charge)\\s+(?:inka\\s+)?(?:entha sepu|enta sepu)\\s+(?:vastundi|untundi|nadustundi)$", "how long will the battery last", "kab tak|sepu"},
            {"^(?:phone ki|mobile ki|phone ka|mobile ka)\\s+(?:safai|safaai)\\s+(?:karo|kar do)$|^(?:junk|faltu|bekaar)\\s+(?:files?\\s+)?(?:saaf|safai|delete|clear|hatao)\\s*(?:karo|kar do)?$|^(?:clean|clear)\\s+(?:the\\s+|my\\s+)?junk(?:\\s+files)?$|^(?:phone|mobile)\\s+(?:ni\\s+)?clean\\s+cheyi$", "open storage settings", "safai|safaai|junk|faltu|bekaar|clean"},
            {"^(?:memory|storage|space|phone ki memory)\\s+(?:full|bhar gayi|bhar gaya|full ho gayi|full ho gaya)\\s+(?:hai\\s+)?(?:kya|hai)$|^(?:memory|storage)\\s+full\\s+ayyinda$", "is my storage full", "full|bhar"},
            {"^(\\+?\\d[\\d ]{5,15}\\d)\\s+(?:pe|par|ko|ki|ku)\\s+(?:call|phone)\\s+(?:karo|kar do|lagao|laga do|cheyi|chey)$|^(\\+?\\d[\\d ]{5,15}\\d)\\s+(?:dial|milao)\\s+(?:karo)?$", "call $1$2", "call|phone|dial|milao"},
            {"^([a-z][a-z ]{0,25}?)\\s+(?:ko|ki|ku)\\s+(?:speaker|loudspeaker)\\s+(?:pe|par|mein|lo)\\s+(?:call|phone)\\s+(?:karo|kar do|lagao|cheyi|chey)$", "call $1 on speaker", "speaker"},
            {"^(?:speaker|loudspeaker)\\s+(?:pe|par|mein|lo)\\s+([a-z][a-z ]{0,25}?)\\s+(?:ko|ki|ku)\\s+(?:call|phone)\\s+(?:karo|kar do|lagao|cheyi|chey)$", "call $1 on speaker", "speaker"},
            {"^(?:mera|meri|apna)\\s+(?:birthday|janamdin|janmdin|janmadin|janm din|janam din)\\s+(\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?[a-z]+|[a-z]+\\s+\\d{1,2}(?:st|nd|rd|th)?)\\s+(?:ko\\s+)?(?:hai|hota hai|padta hai|aata hai)$", "remember my birthday is $1", "birthday|janam|janm"},
            {"^(?:meri|mera)\\s+(?:shaadi ki\\s+)?(?:anniversary|saalgirah)\\s+(\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?[a-z]+|[a-z]+\\s+\\d{1,2}(?:st|nd|rd|th)?)\\s+(?:ko\\s+)?(?:hai|hoti hai|padti hai|aati hai)$", "remember my anniversary is $1", "anniversary|saalgirah"},
            {"^(?:naa|na)\\s+(?:birthday|puttinaroju|puttina roju)\\s+(\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?[a-z]+|[a-z]+\\s+\\d{1,2}(?:st|nd|rd|th)?)(?:\\s+(?:na|ki|ne|ga))?$", "remember my birthday is $1", "birthday|puttin"},
            {"^(?:naa|na|maa)\\s+(?:anniversary|pelli roju|pelliroju)\\s+(\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?[a-z]+|[a-z]+\\s+\\d{1,2}(?:st|nd|rd|th)?)(?:\\s+(?:na|ki|ne|ga))?$", "remember my anniversary is $1", "anniversary|pelli"},
            {"^(?:mera|meri|apna)\\s+(birthday|anniversary)\\s+kab\\s+(?:hai|aata hai|aati hai|padta hai|padti hai)$", "when is my $1", "birthday|anniversary"},
            // "uber book karo airport ke liye", "ola book karo", "cab book karo station tak"
            {"^(ola|uber|rapido)\\s+(?:book)\\s+(?:karo|kar do|kardo|kar|cheyi|chey|cheyyi|pettu)$", "book $1", "book"},
            {"^(ola|uber|rapido)\\s+(?:book)\\s+(?:karo|kar do|kardo|kar|cheyi|chey|cheyyi|pettu)\\s+(.+?)\\s+(?:ke liye|ki|ku|tak|varaku|ko)$", "book $1 to $2", "book"},
            {"^(?:cab|taxi|gaadi)\\s+(?:book)\\s+(?:karo|kar do|kardo|kar|cheyi|chey|cheyyi|pettu)\\s+(.+?)\\s+(?:ke liye|ki|ku|tak|varaku|ko)$", "book a cab to $1", "book"},
            // "aaj kitna data use hua", "data entha use ayyindi", "phone switch off karo", "general mode pe daalo"
            {"^(?:is mahine|is month|ee nela)\\s+(?:kitna\\s+|entha\\s+)?(?:mobile\\s+|net\\s+|internet\\s+)?data\\s+(?:kitna|entha|enta)?\\s*(?:use|kharch|kharcha|vaadanu|vadanu)\\s*(?:hua|ho gaya|hua hai|kiya|ayyindi|aindi|chesanu)?$", "what's my data usage this month", "data"},
            {"^(?:aaj\\s+|is mahine\\s+|ivvala\\s+|ee roju\\s+)?(?:kitna\\s+)?(?:mobile\\s+|net\\s+|internet\\s+)?data\\s+(?:kitna|entha|enta)?\\s*(?:use|kharch|kharcha|vaadanu|vadanu)\\s*(?:hua|ho gaya|hua hai|kiya|ayyindi|aindi|chesanu)?$|^(?:aaj\\s+)?kitna\\s+data\\s+(?:use|kharch)\\s+(?:hua|ho gaya|kiya)$", "what's my data usage today", "data"},
            {"^(?:phone|mobile|fone)\\s+(?:ko\\s+|ni\\s+)?(?:switch off|swich off|power off|off|band)\\s+(?:karo|kar do|kardo|cheyi|chey|cheyyi|cheyandi)$", "open power menu", "off|band"},
            {"^(?:phone|mobile|fone)\\s+(?:ko\\s+|ni\\s+)?(?:restart|reboot|restat)\\s+(?:karo|kar do|kardo|cheyi|chey|cheyyi|cheyandi)$", "open power menu", "restart|reboot|restat"},
            {"^(?:phone\\s+(?:ko\\s+)?)?(?:general|normal|ring)\\s+mode\\s+(?:pe|par|mein|lo|ki)?\\s*(?:daalo|dalo|karo|kar do|rakho|pettu|cheyi|chey|marchu)$", "normal mode", "mode"},
            {"^(?:ringtone|ring tone)\\s+(?:badlo|badal do|change karo|change cheyi|marchu|maarchu)$", "change ringtone", "ringtone|ring tone"},
            {"^(?:gallery|photos)?\\s*(?:mein|me|lo)?\\s*(?:last|aakhri|latest|chivari|new|nayi|naya)\\s+(?:photo|pic|picture|foto)\\s+(?:dikhao|dikha do|kholo|chupinchu|chupi|open cheyi|open karo)$", "show my last photo", "photo|pic|foto"},
            {"^hotspot\\s+(?:ka|ki)?\\s*password\\s+(?:kya hai|batao|bata do|dikhao|enti|cheppu)$", "open hotspot settings", "hotspot"},
            {"^(?:phone|call|fone)\\s+(?:ko\\s+|ni\\s+)?(?:speaker|loudspeaker|loud speaker)\\s+(?:pe|par|mein|lo)\\s+(?:daalo|dalo|karo|kar do|rakho|pettu|veyyi|cheyi)$|^(?:speaker|loudspeaker)\\s+(?:on karo|chalu karo|on cheyi|pettu)$", "turn on speaker", "speaker"},
            {"^(?:phone|mobile)\\s+(?:charging|charge)\\s+(?:lo\\s+)?(?:undha|unda|avtunda|avuthunda|ho raha hai kya|ho rha hai kya|ho raha hai|lag raha hai kya|lagi hai kya)$", "is my phone charging", "charg"},
            {"^(.+?)\\s+(?:ye|yeh)\\s+((?!(?:mujhe|main|sab|sabko)\\b)[a-z]+(?:\\s+[a-z]+)?)\\s+(?:ko)\\s+(?:bolo|bol do|bata do|batao|keh do|kah do|message karo|message kar do|bhej do)$", "send message to $2 saying $1", "bolo|bata|keh|kah|message|bhej"},
            {"^(?:aaj\\s+)?(?:main|mai)\\s+free\\s+(?:hoon|hu|hun)(?:\\s+kya)?$|^(?:kya\\s+)?aaj\\s+(?:meri\\s+|mera\\s+)?(?:koi\\s+)?(?:meeting|meetings|plan|event)\\s+(?:hai|hain)(?:\\s+kya)?$|^(?:ivvala|ee roju)\\s+(?:nenu\\s+)?free\\s*(?:ga)?\\s+(?:unnana|una|unnaana)$|^(?:ivvala|ee roju)\\s+(?:naaku\\s+)?(?:meeting|meetings)\\s+(?:unnaya|unda|undha)$", "what's on my calendar today", "free|meeting|plan|event"},
            {"^kal\\s+(?:main|mai)\\s+free\\s+(?:hoon|hu|hun|rahunga|rahungi)(?:\\s+kya)?$|^(?:kya\\s+)?kal\\s+(?:meri\\s+|mera\\s+)?(?:koi\\s+)?(?:meeting|meetings|plan|event)\\s+(?:hai|hain)(?:\\s+kya)?$|^repu\\s+(?:nenu\\s+)?free\\s*(?:ga)?\\s+(?:unnana|una|unnaana|untana)$|^repu\\s+(?:naaku\\s+)?(?:meeting|meetings)\\s+(?:unnaya|unda|undha)$", "what's on my calendar tomorrow", "free|meeting|plan|event"},
            {"^(?:whatsapp|whats app)\\s+(?:lo|pe|par|se)\\s+(.+?)\\s+(?:ki|ko|ku|ke)\\s+video\\s+(?:call|kall)(?:\\s+(?:karo|kar do|lagao|cheyi|chey|cheyyi))?$", "video call $1 on whatsapp", "video"},
            // "dusra wala kholo", "teesra video chalao", "rendodi play cheyi": the n-th one on screen
            {"^(?:pehla|pahla|pehle|pehli|modatidi|modati di|modatidhi)(?:\\s+(?:wala|vala|wali|vali|wale))?\\s+(?:kholo|khol do|chalao|chala do|dabao|play karo|open karo|bajao|open cheyi|play cheyi|pettu|nokku)$", "open the first one", "pehla|pahla|pehle|pehli|modatidi|modati di|modatidhi"},
            {"^(?:dusra|doosra|dusre|dusri|doosri|rendodi|rendo di|rendodhi)(?:\\s+(?:wala|vala|wali|vali|wale))?\\s+(?:kholo|khol do|chalao|chala do|dabao|play karo|open karo|bajao|open cheyi|play cheyi|pettu|nokku)$", "open the second one", "dusra|doosra|dusre|dusri|doosri|rendodi|rendo di|rendodhi"},
            {"^(?:teesra|tisra|teesre|teesri|tisri|moododi|moodo di|moododhi)(?:\\s+(?:wala|vala|wali|vali|wale))?\\s+(?:kholo|khol do|chalao|chala do|dabao|play karo|open karo|bajao|open cheyi|play cheyi|pettu|nokku)$", "open the third one", "teesra|tisra|teesre|teesri|tisri|moododi|moodo di|moododhi"},
            {"^(?:chautha|chauthe|chauthi|naalugodi|nalugodi)(?:\\s+(?:wala|vala|wali|vali|wale))?\\s+(?:kholo|khol do|chalao|chala do|dabao|play karo|open karo|bajao|open cheyi|play cheyi|pettu|nokku)$", "open the fourth one", "chautha|chauthe|chauthi|naalugodi|nalugodi"},
            {"^(?:paanchva|panchva|paanchvi|aidodi)(?:\\s+(?:wala|vala|wali|vali|wale))?\\s+(?:kholo|khol do|chalao|chala do|dabao|play karo|open karo|bajao|open cheyi|play cheyi|pettu|nokku)$", "open the fifth one", "paanchva|panchva|paanchvi|aidodi"},
            {"^(?:search bar|search box|search)\\s+(?:mein|me|pe|par)\\s+(.+?)\\s+(?:likho|likh do|type karo|type kar do|daalo|dalo)$", "type $1 in the search bar", "search"},
            {"^" + WHO + "\\s+ko\\s+(?!ki\\b|ke\\b|call\\b|phone\\b|fone\\b|video\\b)(.{2,80}?)\\s+(?:bolo|bol do|keh do|kah do|kehna|bolna)$", "send message to $1 saying $2", "bol|keh|kah"},
            // "instagram kholo aur reels dikhao", "reels chupinchu", "youtube shorts dikhao": that place in the app.
            {"^(?:instagram\\s+(?:pe\\s+|par\\s+|lo\\s+|ki\\s+|ke\\s+)?)?reels?\\s+(?:dikhao|dikha do|kholo|chalao|lagao|dekhni hai|dekhna hai|chupinchu|chupinchandi|open cheyi|open karo|pettu)$", "open instagram reels", "reel"},
            {"^(?:youtube\\s+(?:pe\\s+|par\\s+|lo\\s+|ki\\s+|ke\\s+)?)?shorts\\s+(?:dikhao|dikha do|kholo|chalao|lagao|dekhni hai|dekhna hai|chupinchu|chupinchandi|open cheyi|open karo|pettu)$", "open youtube shorts", "shorts"},
            // "main kahan hoon", "nenu ekkada unnanu": where am I, on the map.
            {"^(?:abhi\\s+|ippudu\\s+)?(?:main|mai|hum)\\s+(?:abhi\\s+)?(?:kahan|kaha|kidhar)\\s+(?:hoon|hun|hu|hain|hai)(?:\\s+abhi)?$|^(?:ippudu\\s+)?(?:nenu|memu)\\s+(?:ippudu\\s+)?(?:ekkada|yekkada|ekada)\\s+(?:unnanu|unna|unnamu|unnam)$", "where am i", "kahan|kaha|kidhar|ekkada|yekkada|ekada"},
            {"^(?:apne\\s+)?ghar\\s+(?:ke\\s+liye|jaane\\s+ke\\s+liye|tak)\\s+(?:ek\\s+)?(?:cab|taxi|auto|gaadi)\\s+(?:book\\s+(?:karo|kar do|kardo)|bulao|bula do|mangao)$", "book a cab to home", "ghar"},
            {"^(?!(?:ek|meri|mere|mera)\\b)([a-z][a-z ]{1,25}?)\\s+(?:ke\\s+liye|jaane\\s+ke\\s+liye|tak)\\s+(?:ek\\s+)?(?:cab|taxi|auto|gaadi)\\s+(?:book\\s+(?:karo|kar do|kardo)|bulao|bula do|mangao)$", "book a cab to $1", "cab|taxi|auto|gaadi"},
            // "cab book karo", "auto pilu": the cab app opens (the fare is checked and booked by hand).
            {"^(?:ek\\s+)?(?:cab|taxi|auto|gaadi)\\s+(?:book\\s+(?:karo|kar do|kardo|cheyi|chey|cheyyi|cheyandi)|bulao|bula do|mangao|pilu|pilavu|pilu chey)$", "book a cab", "book|bula|mangao|pilu|pilavu"},
            // "intiki dari chupinchu", "intiki navigate cheyi": the way home ("intiki" is "to home").
            {"^(?:maa\\s+|naa\\s+)?(?:intiki|imtiki|intike)\\s+(?:velle\\s+|vellali\\s+|vellataniki\\s+)?(?:dari|daari|route|way|navigate|navigation|map)(?:\\s+(?:chupinchu|chupinchandi|chupi|cheppu|cheyi|cheyyi|pettu|start cheyi))?$", "navigate to home", "intiki|imtiki|intike"},
            // "screenshot leke whatsapp pe bhejo", "screenshot teesi share cheyi": the screen's picture, then the share list.
            {"^screen ?shot\\s+(?:le kar|lekar|leke|le ke|lo aur|teesi|teesukoni|tesi)\\s+(?:(?:whatsapp|instagram|telegram)\\s+(?:pe|par|mein|lo)\\s+)?(?:bhejo|bhej do|share karo|share kar do|pampu|share cheyi|pettu)$", "share this screenshot", "screenshot|screen shot"},
            // "last call kisne kiya", "chivari call evaridi": who called; "recent calls dikhao": the list of calls.
            {"^(?:last|aakhri|pichla|pichhla)\\s+(?:call|phone)\\s+(?:kisne kiya|kisne kiya tha|kiska tha|kiska aaya tha|kaun tha)$|^(?:last|chivari|chivaru)\\s+(?:call|phone)\\s+(?:evaridi|evaru chesaru|evaru chesindi)$", "who called me", "kis|kaun|evar"},
            {"^(?:recent calls|call log|call logs|call history)\\s+(?:dikhao|kholo|open karo|chupinchu|open cheyi)$", "open call log", "dikhao|kholo|open|chupinchu"},
            // "ravi ka last message kya tha", "ravi last message enti": what Ravi wrote.
            {"^" + WHO + "\\s+(?:ka|ki|ke)\\s+(?:last\\s+|aakhri\\s+|latest\\s+|naya\\s+)?(?:message|msg)\\s+(?:kya|kya kya)\\s+(?:tha|hai|aaya|aaya tha|aaya hai)$", "what did $1 say", "message|msg"},
            {"^((?!(?:naa|na|nee|mee)\\b)[a-z]+(?:\\s+[a-z]+)??)\\s+(?:last|chivari)\\s+(?:message|msg)\\s+(?:enti|emiti|em undi)$", "what did $1 say", "message|msg"},
            {"^(?!(?:naa|na|nee|mee)\\b)" + WHO + "\\s+(?:message|msg)\\s+(?:enti|emiti|em undi)$", "what did $1 say", "message|msg"},
            {"^(?:screen\\s+)?timeout\\s+(?:ko\\s+)?(\\d{1,2})\\s+(minutes?|mins?|seconds?|secs?)\\s+(?:ka\\s+|ki\\s+)?(?:karo|kar\\s+do|kardo|rakho|set\\s+karo|pettu|cheyi|chey)$", "screen timeout $1 $2", "timeout"},
            {"^(?:screen\\s+)?timeout\\s+(?:ko\\s+)?(\\d{1,2})\\s+(?:nimishalu|nimishala|nimishaalu)\\s+(?:ka\\s+|ki\\s+)?(?:karo|kar\\s+do|kardo|rakho|set\\s+karo|pettu|cheyi|chey)$", "screen timeout $1 minutes", "timeout"},
            {"^(?:take\\s+a\\s+)?(?:three|3)\\s+finger\\s+screenshot$", "take a screenshot", "finger"},
            // "ravi ko reply karo ki ok", "ravi ki reply ivvu ok ani", "koi missed call aaya", "missed calls unnaya"
            {"^" + WHO + "\\s+ko\\s+reply\\s+(?:karo|kar\\s+do|kardo|bhejo|bhej\\s+do)\\s+(?:ki|ke)\\s+(.+)$", "reply to $1 saying $2", "reply"},
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ki|ku)\\s+reply\\s+(?:ivvu|ivu|pampu|cheyi|chey)\\s+(.+?)\\s+ani$", "reply to $1 saying $2", "reply"},
            {"^(?:koi|kya\\s+koi)\\s+missed\\s+call\\s+(?:aaya|aayi|aai|hai|tha)(?:\\s+(?:kya|hai))?$|^missed\\s+calls?\\s+(?:unnaya|unnayi|vachaya|vachinda|enni)$|^(?:kitne|kitni)\\s+missed\\s+calls?\\s+(?:hain|hai|aaye|aayi)$", "any missed calls", "missed"},
            {"^(?:kitne|kitni)\\s+unread\\s+(?:messages|msgs|message)\\s+(?:hain|hai)$|^(?:how many\\s+)?unread\\s+(?:messages|msgs)(?:\\s+(?:enni|unnaya))?$|^(?:how many|do i have(?: any)?)\\s+unread\\s+messages$", "any new messages", "unread"},
            {"^" + WHO + "\\s+ko\\s+(?:ek\\s+|meri\\s+|mera\\s+)?(?:last\\s+|latest\\s+|aakhri\\s+)?(video|videos|file|pdf|selfie)\\s+(?:bhejo|bhej\\s+do|bhejna|send\\s+karo)$", "send a $2 to $1", "video|file|pdf|selfie"},
            {"^(?:driving|drive|car)\\s+mode\\s+(?:on|chalu|start)\\s+(?:karo|kar do|kardo|cheyi|chey|cheyyi|pettu)$|^(?:main|mai)\\s+(?:gaadi|car|bike)\\s+(?:chala|drive\\s+kar)\\s+(?:raha|rahi)\\s+(?:hoon|hu|hun)$|^nenu\\s+(?:drive|driving)\\s+(?:chestunna|chestunnanu|lo\\s+unna)$", "read my messages aloud", "mode|gaadi|car|bike|drive"},
            {"^(?:driving|drive|car)\\s+mode\\s+(?:off|band)\\s+(?:karo|kar do|kardo|cheyi|chey|cheyyi)$", "stop reading messages", "mode"},
            // "phone ki memory kitni bachi hai", "storage kitna hai", "storage entha undi": the storage left
            {"^(?:phone\\s+(?:ki|ka|lo)\\s+|mobile\\s+(?:ki|ka|lo)\\s+)?(?:memory|storage|space|jagah)\\s+(?:kitni|kitna|entha|enta)\\s+(?:bachi|bacha|khali|free|baki)?\\s*(?:hai|he|undi|vundi|migilindi)$|^(?:storage|space)\\s+(?:left|remaining|free)$|^how much (?:space|storage) is (?:left|free) on (?:my|the) phone$", "how much storage is left", "memory|storage|space|jagah"},
            // "silent mode off karo", "ringer normal karo", "agli meeting kab hai", "ivala plan enti"
            {"^(?:silent|silent\\s+mode|vibrate|vibrate\\s+mode)\\s+(?:off|band|hatao|hata\\s+do|teeseyi|tiseyi)(?:\\s+(?:karo|kar\\s+do|kardo|cheyi|chey|cheyyi))?$|^(?:ringer|phone|ringtone)\\s+normal\\s+(?:pe\\s+|lo\\s+)?(?:karo|kar\\s+do|kardo|cheyi|chey|pettu|rakho)$", "ringer normal"},
            {"^(silent|vibrate)\\s+mode\\s+(?:on|chalu|start)\\s+(?:karo|kar\\s+do|kardo|cheyi|chey|cheyyi)$", "$1 mode on", "mode"},
            {"^(?:meri\\s+|mera\\s+)?(?:agli|agla|next)\\s+meeting\\s+(?:kab|kitne\\s+baje)\\s+(?:hai|he)$|^(?:naa\\s+|na\\s+)?(?:next|tarvata)\\s+meeting\\s+(?:eppudu|enni\\s+gantalaki|ennintiki)(?:\\s+undi)?$", "what's my next meeting"},
            {"^(?:ivala|ivvala|ee\\s+roju)\\s+(?:naa\\s+|na\\s+)?plan\\s+(?:enti|emiti|em\\s+undi|emundi)$", "what's on my calendar today"},
            {"^(?:repu|repo)\\s+(?:naa\\s+|na\\s+)?plan\\s+(?:enti|emiti|em\\s+undi|emundi)$|^kal\\s+ka\\s+plan\\s+(?:batao|kya\\s+hai)$", "what's on my calendar tomorrow"},
            // "screenshot lekar ravi ko bhejo", "screenshot chesi ravi ki pampu": take one and share it; "notification band karo": quiet
            {"^(?:ek\\s+)?screenshot\\s+(?:le\\s*kar|lekar|le\\s+ke|leke|lo\\s+aur|tiyyi|teeyi|teesi|tisi|chesi|kottu\\s+mari|teesukoni)\\s+" + WHO + "\\s+(?:ko|ki|ku|kosam)\\s+(?:bhejo|bhej\\s+do|bhejdo|send\\s+karo|pampu|pampandi|pampinchu|send\\s+cheyi)$", "take a screenshot and send it to $1", "screenshot"},
            {"^(?:saare\\s+|sab\\s+|anni\\s+)?(?:notification|notifications|notifs?)\\s+(?:band|off|bandh|silent|aapu|aapeyi|apu)(?:\\s+(?:karo|kar\\s+do|kardo|cheyi|chey|cheyyi))?$|^turn\\s+off\\s+(?:all\\s+)?(?:my\\s+)?notifications$|^silence\\s+all\\s+(?:my\\s+)?notifications$", "turn on do not disturb", "notif"},
            {"^(?:saare\\s+|sab\\s+|anni\\s+)?(?:notification|notifications|notifs?)\\s+(?:on|chalu|wapas\\s+on)(?:\\s+(?:karo|kar\\s+do|kardo|cheyi|chey|cheyyi))?$|^turn\\s+on\\s+(?:all\\s+)?(?:my\\s+)?notifications$", "turn off do not disturb", "notif"},
            // "ravi ko ye message bhejo ki aa jao", "ravi ki ee message pampu aa jao ani": the words after it are the message
            {"^" + WHO + "\\s+(?:ko|ku)\\s+(?:ye|yeh|ek|ik|is|ee|ii|oka)\\s+(?:message|msg|whatsapp|text)\\s+(?:bhejo|bhej\\s+do|bhejdo|send\\s+karo|karo|kar\\s+do)\\s+(?:ki|ke|that)\\s+(.+)$", "message $1 saying $2", "message|msg|whatsapp|text"},
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ki|ku)\\s+(?:whatsapp|whats app|msg|text)\\s+(?:cheyi|cheyyi|chey)$", "send message to $1", "whatsapp|msg|text"},
            {"^([a-z]+(?:\\s+[a-z]+)?)\\s+(?:ki|ku)\\s+(?:ee|ii|oka|ye)\\s+(?:message|msg|whatsapp|text)\\s+(?:pampu|pampandi|pampinchu|send\\s+cheyi)\\s+(.+?)\\s+ani$", "message $1 saying $2", "message|msg|whatsapp|text"},
            // "cricket score batao", "dollar ka rate kya hai", "sone ka bhav", "petrol rate entha": live numbers come from a Google search
            {"^(?:aaj\\s+ka\\s+|ivala\\s+|today'?s\\s+|the\\s+|current\\s+|latest\\s+)?(?:(cricket score|match score|ipl score|live score|dollar rate|usd rate|gold rate|gold price|silver rate|silver price|petrol price|petrol rate|diesel price|diesel rate|sensex|nifty))(?:\\s+(?:today|now|abhi|ippudu))?\\s+(?:kya\\s+hai|kitna\\s+hai|batao|bata\\s+do|enti|entha|cheppu|ela\\s+undi)$|^(?:what'?s|what\\s+is|tell\\s+me)\\s+(?:the\\s+|today'?s\\s+|current\\s+|latest\\s+)?(?:(cricket score|match score|ipl score|live score|dollar rate|usd rate|gold rate|gold price|silver rate|silver price|petrol price|petrol rate|diesel price|diesel rate|sensex|nifty))(?:\\s+(?:today|now|right\\s+now))?$", "google $1$2 today", "score|rate|price|sensex|nifty"},
            {"^(dollar|gold|silver|petrol|diesel)\\s+ka\\s+(?:rate|bhav|daam|price)\\s+(?:kya\\s+hai|kitna\\s+hai|batao)$", "google $1 rate today", "rate|bhav|daam|price"},
            {"^(?:sone|sona)\\s+ka\\s+(?:rate|bhav|daam)\\s+(?:kya\\s+hai|kitna\\s+hai|batao)$|^bangaram\\s+(?:rate|dhara|dara)\\s+(?:entha|enti|cheppu)$", "google gold rate today", "rate|bhav|daam|dhara|dara"},
            {"^(?:mera\\s+|naa\\s+)?phone\\s+(?:ring|ringing|baja\\s+do|bajao)\\s*(?:karo|kar\\s+do|cheyi|chey)?$|^(?:mera\\s+)?phone\\s+(?:dhundo|dhoondo|dhundho)$|^naa\\s+phone\\s+(?:vetuku|vethuku|ekkada\\s+undi)$", "find my phone", "phone"},
            {"^(?:wifi|wi\\s*fi)\\s+(?:ka\\s+)?password\\s+(?:kya\\s+hai|batao|bata\\s+do|dikhao|share\\s+karo|enti|cheppu|chupinchu)$", "open wifi settings", "password"},
            // "ravi ko 5 minute baad call karna yaad dilana", "kal subah amma ko call karne ka reminder", birthdays and things to keep
            {"^" + WHO + "\\s+ko\\s+(\\d{1,3})\\s+(?:minute|minutes|min|mins)\\s+(?:baad|mein|me)\\s+(call|message|msg)\\s+(?:karna|karne\\s+ka)\\s+(?:yaad\\s+(?:dilana|dila\\s+dena|dilao)|reminder\\s+(?:lagao|laga\\s+do|set\\s+karo))$", "remind me in $2 minutes to $3 $1", "yaad|reminder"},
            {"^" + WHO + "\\s+ko\\s+(\\d{1,2})\\s+(?:ghante|ghanta|hour|hours)\\s+(?:baad|mein|me)\\s+(call|message|msg)\\s+(?:karna|karne\\s+ka)\\s+(?:yaad\\s+(?:dilana|dila\\s+dena|dilao)|reminder\\s+(?:lagao|laga\\s+do|set\\s+karo))$", "remind me in $2 hours to $3 $1", "yaad|reminder"},
            {"^kal\\s+subah\\s+" + WHO + "\\s+ko\\s+call\\s+karne\\s+ka\\s+(?:reminder|yaad)(?:\\s+(?:lagao|laga\\s+do|set\\s+karo|dilana))?$", "remind me tomorrow morning to call $1", "reminder|yaad"},
            {"^(?!(?:mera|meri|apna|apni|tumhara|tera)\\b)" + WHO + "\\s+ka\\s+(?:birthday|janamdin|bday)\\s+(?:kab|kis\\s+din)\\s+(?:hai|he|aata\\s+hai)$", "when is $1's birthday", "birthday|janamdin|bday"},
            {"^(?!(?:mera|meri|apna|apni)\\b)" + WHO + "\\s+ka\\s+(?:birthday|janamdin|bday)\\s+(\\d{1,2}\\s+[a-z]+)\\s+(?:ko\\s+)?(?:hai|he)\\s+(?:yaad\\s+(?:rakhna|rakho|rakh\\s+lo|kar\\s+lo))$", "remember that $1's birthday is $2", "birthday|janamdin|bday"},
            {"^(?:mera|meri)\\s+([a-z]+(?:\\s+[a-z]+){0,3}?)\\s+(\\d[\\da-z ]*?)\\s+(?:hai\\s+)?yaad\\s+(?:rakhna|rakho|rakh\\s+lo)$", "remember my $1 is $2", "yaad"},
            {"^(?:gaana|gana|music|song|paata)\\s+(?:thoda\\s+|konchem\\s+)?(?:dheere|dhire|slow\\s+volume|aahista|taggu)(?:\\s+(?:karo|kar\\s+do|cheyi))?$", "volume down", "dheere|dhire|aahista|taggu|slow"},
            {"^whatsapp\\s+(?:pe|par|lo|mein)\\s+status\\s+(?:dekho|dikhao|kholo|chupinchu|choodu|chudu|open\\s+cheyi)$|^whatsapp\\s+status\\s+(?:dekho|dikhao|kholo|chupinchu|choodu|chudu)$", "open whatsapp status", "status"},
            {"^(?:mere\\s+|naa\\s+)?(earphones|earbuds|headphones|airpods|buds|headset)\\s+(?:connect|jodo)\\s*(?:karo|kar\\s+do|cheyi|chey)?$", "connect my $1", "earphones|earbuds|headphones|airpods|buds|headset"},
            // "5 minute aur sone do", "snooze cheyi", "kitna time bacha hai timer mein", "sabhi alarms dikhao", "naa alarms chupinchu"
            {"^(?:\\d{1,2}\\s+(?:minute|minutes|min)\\s+)?(?:aur|or)\\s+(?:sone|sona|sula)\\s+(?:do|de|dena|dijiye)$|^snooze\\s+(?:cheyi|chey|cheyyi|pettu)$|^(?:inko|inka)\\s+(?:\\d{1,2}\\s+nimishalu\\s+)?padukonivvu$", "snooze the alarm", "sone|sona|sula|snooze|padukon"},
            {"^(?:timer\\s+(?:mein|me|lo)\\s+)?(?:kitna|kitni|entha)\\s+(?:time|samay|der|samayam)\\s+(?:bacha|baaki|baki|migilindi|undi)(?:\\s+(?:hai|he))?(?:\\s+timer\\s+(?:mein|me|lo))?$", "how much time is left on the timer", "timer"},
            {"^(?:sabhi|saare|sab|mere|meri|naa|na|anni)\\s+(?:alarms|alarm)\\s+(?:dikhao|batao|bata\\s+do|chupinchu|cheppu|choopinchu)$", "what alarms do i have", "alarm"},
            // "6 baje wala alarm hatao": that alarm goes; "weekdays pe 7 baje alarm": Monday to Friday; "camera se photo khicho"
            {"^(?:subah\\s+)?(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(?:ka|wala|vala|wali)\\s+alarm\\s+(?:hatao|hata\\s+do|cancel\\s+karo|cancel\\s+kar\\s+do|delete\\s+karo|delete\\s+kar\\s+do|nikalo|mitao)$", "cancel my alarm for $1", "alarm"},
            {"^(?:shaam|sham|raat)\\s+(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(?:ka|wala|vala|wali)\\s+alarm\\s+(?:hatao|hata\\s+do|cancel\\s+karo|delete\\s+karo|nikalo|mitao)$", "cancel my alarm for $1 pm", "alarm"},
            {"^(?:weekdays|weekday|har\\s+weekday|somvar\\s+se\\s+shukravar|monday\\s+se\\s+friday)\\s+(?:pe\\s+|ko\\s+|mein\\s+)?(?:subah\\s+)?(\\d{1,2}(?:[:.]\\d{2})?)\\s+baje\\s+(?:ka\\s+)?alarm(?:\\s+(?:lagao|laga\\s+do|set\\s+karo|pettu|lagana))?$", "set an alarm for $1 am on weekdays", "alarm"},
            {"^camera\\s+(?:se|tho)\\s+(?:ek\\s+)?(?:photo|pic|picture|foto)\\s+(?:khicho|kheecho|khinch\\s+lo|lo|le\\s+lo|teeyi|tiyyi|teeyandi)$", "take a photo", "camera"},
            {"^(?:restart|reboot)\\s+(?:karo|kar\\s+do|kardo|cheyi|chey|cheyyi)$", "power menu", "restart|reboot"},
            {"^(?:mere\\s+paas|mujhe)\\s+kitne\\s+(?:messages|message|msgs)\\s+(?:hain|hai|aaye\\s+hain|aaye)$|^naaku\\s+enni\\s+messages\\s+(?:vachayi|unnayi)$", "catch me up", "message|msg"},
            {"^(?!(?:home|ghar|office|school|college|bahar|andar|upar|neeche|niche|peeche|aage|wahan|vahan|yahan|kitchen|room|bazaar|market|mandir)\\b)([a-z][a-z ]{1,20}?)\\s+(?:mein|me|main|pe|par|lo ki|loki)\\s+(?:jao|jaao|chalo|chale jao|vellu|vello|vellandi)$", "open $1", "jao|jaao|chalo|vel"},
            {"^(?!(?:note|message|msg|email|mail|reminder|naam|kuch|ye|yeh|wo|letter|ek)\\b)(.{1,40}?)\\s+(?:likho|likh do|type karo|type kar do|type cheyi|type chey)$", "type $1", "likh|type"},
            {"^(?:ye|yeh|ya)\\s+kya\\s+(?:hai|he)$|^idi\\s+(?:enti|emiti)$", "what is this"},
            {"^(?:ye\\s+|yeh\\s+)?(link|number|address|email|mail id|otp|code|text)\\s+copy\\s+(?:karo|kar do|kardo|kar lo|cheyi|cheyyi|chey)$", "copy the $1"},
            {"^(?:isko|ise|ye|yeh|idi|deenini)\\s+copy\\s+(?:karo|kar do|kardo|kar lo|cheyi|cheyyi|chey)$", "copy this"},
            {"^(?:qr|q r|barcode)(?:\\s+code)?\\s+(?:scan|skan)\\s+(?:karo|kar do|kardo|cheyi|cheyyi|chey|cheyandi)$", "scan a qr code"},
            {"^screenshot\\s+(?:teesko|tisko|teeyi|tiyi|theeyi|teesuko|tesko|teeyandi)$", "take a screenshot"},
            {"^(?:home|home screen)\\s+(?:pe|par)?\\s*(?:jao|chalo|jaao)$", "go home"},
            {"^(?:neeche|niche)\\s+(?:scroll|scroll karo|karo|jao|kar do)$|^(?:neeche|niche)\\s+scroll\\s+(?:karo|kar do)$", "scroll down"},
            {"^(?:upar|oopar)\\s+(?:scroll|scroll karo|karo|jao|kar do)$|^(?:upar|oopar)\\s+scroll\\s+(?:karo|kar do)$", "scroll up"},
            {"^(\\d+(?:\\.\\d+)?)\\s+(?:ka|ke|ki)\\s+(\\d+(?:\\.\\d+)?)\\s+(?:percent|pratishat|%)(?:\\s+(?:kitna|kitne|kya)\\s+(?:hai|hoga|he))?(?:\\s+batao)?$", "what is $2 percent of $1"},
            {"^(?:paas|pass|nazdeek|najdeek)\\s+(?:mein|me|main)\\s+(.+?)\\s+(?:dikhao|dikha do|batao|bata do|dhundo|dhoondo|khojo)$", "find $1 near me"},
            {"^(?:(?:mujhe|mereko|hume|humein)\\s+)?(.+?)\\s+(?:ke liye|tak|ko)\\s+(uber|ola|rapido)\\s+(?:book|bulao|mangao)" + DO + "$", "book an $2 to $1", "uber|ola|rapido"},
            {"^google\\s+(?:pe|par|mein|me)\\s+(?:search|dhundo|khojo)\\s+(?:karo|kar do)\\s+(.{3,})$", "search $1 on google"},
            {"^google\\s+(?:pe|par|mein|me)\\s+(.{3,}?)\\s+(?:search|dhundo|khojo)" + DO + "$", "search $1 on google"},
            {"^(?:meri|mere)\\s+notes?\\s+(?:padho|sunao|dikhao|batao)$", "read my notes"},
            {"^(?:maine\\s+)?(.+?)\\s+(?:pe|par|mein|me)\\s+(\\d+)\\s+(?:rupaye\\s+|rupees\\s+|rs\\s+)?(?:kharch|kharche|kharcha|lagaye|lagaaye|diye)(?:\\s+(?:kiye|kiya|hue|hua|kar diye))?$", "i spent $2 on $1", "kharch|lagaye|lagaaye|diye"},
            {"^(?:aaj|today)\\s+(?:kitna|kitne)\\s+(?:kharch|kharcha|paise)\\s+(?:hua|hue|lage|gaye|kiya|kiye)$", "how much did i spend today"},
            {"^(?:maine\\s+)?(\\d+)\\s+(?:rupaye\\s+|rupees\\s+|rs\\s+|rupay\\s+)?(.+?)\\s+(?:pe|par|mein|me|ke liye)\\s+(?:kharch|kharche|kharcha|lagaye|lagaaye|diye)(?:\\s+(?:kiye|kiya|hue|hua|kar diye))?$", "i spent $1 on $2", "kharch|lagaye|lagaaye|diye"},
            {"^(?:aaj\\s+)?(?:maine\\s+)?(?:aaj\\s+)?(?:kitna|kitne)\\s+(?:paise\\s+)?(?:kharch|kharcha)\\s+(?:kiya|kiye|kar diya|kar diye)$", "how much did i spend today", "kharch"},
            {"^(?:is|iss)\\s+(?:hafte|week)\\s+(?:maine\\s+)?(?:kitna|kitne)\\s+(?:paise\\s+)?(?:kharch|kharcha)\\s+(?:hua|hue|kiya|kiye)$", "how much did i spend this week", "kharch"},
            {"^(?:is|iss)\\s+(?:mahine|month)\\s+(?:maine\\s+)?(?:kitna|kitne)\\s+(?:paise\\s+)?(?:kharch|kharcha)\\s+(?:hua|hue|kiya|kiye)$", "how much did i spend this month", "kharch"},
            {"^(?:(?:awaaz|aawaz|aavaz|awaz|aawaaz|volume)\\s+)?(?:thoda|thodi|thoda sa|thodi si)\\s+(?:tez|zyada|jyada|upar)(?:\\s+(?:karo|kar do|kardo))?$|^(?:awaaz|aawaz|aavaz|awaz|aawaaz)\\s+(?:thoda|thodi)?\\s*(?:tez|zyada|jyada)\\s+(?:karo|kar do|kardo)$", "volume up", "tez|zyada|jyada|upar"},
            {"^(?:(?:awaaz|aawaz|aavaz|awaz|aawaaz|volume)\\s+)?(?:thoda|thodi|thoda sa|thodi si)\\s+(?:kam|dheere|dheema|neeche)(?:\\s+(?:karo|kar do|kardo))?$", "volume down", "kam|dheere|dheema|neeche"},
            {"^(?:full|poora|puri|poori)\\s+(?:volume|awaaz|aawaz)\\s+(?:karo|kar do|kardo|pe karo|chey|cheyi|pettu)$", "full volume", "volume|awaaz|aawaz"},
            // Telugu
            {"^(?:brightness|screen light)\\s+(?:thaggincu|tagginchu|thagginchu|takkuva cheyi|thaggu)$", "decrease brightness"},
            {"^(?:brightness|screen light)\\s+(?:penchu|penchandi|ekkuva cheyi|perugu)$", "increase brightness"},
            {"^(?:time|tym|samayam)\\s+(?:enta|entha|yenta|yentha)(?:\\s+(?:ayindi|aindi|ayyindi))?$", "what's the time"},
            {"^repu\\s+(?:weather|vaatavaranam|vatavaranam)\\s+(?:ela|yela)\\s+(?:untundi|undi|untadi)$", "weather tomorrow"},
            {"^(?:missed\\s+calls?|miss\\s+calls?)\\s+(?:chupinchu|chupinchandi|cheppu|chudu)$|^(?:evaru|yevaru)\\s+(?:call|phone)\\s+(?:chesaru|chesindi|chesadu|chesaaru)$", "who called me"},
            {"^" + WHO + "\\s+(?:message|messages|msg|msgs)\\s+(?:chaduvu|chadavu|chadivi vinipinchu|cheppu)$", "what did $1 say", "msg|message"},
            {"^(amazon|flipkart|myntra|meesho|ajio|nykaa|makemytrip|swiggy|zomato|blinkit|zepto|bigbasket|jiomart|instagram|youtube|spotify|maps|google maps|play store|playstore)\\s+(?:pe|par|mein|me|lo|lu)\\s+(.{2,}?)\\s+(?:search|dhundo|dhoondo|khojo|vethuku|vetuku|dikhao|dikha do|chupinchu)(?:\\s+(?:karo|kar do|kardo|cheyi|cheyyi))?$", "search $2 on $1"},
            {"^(instagram|insta|facebook|twitter|x|linkedin)\\s+(?:pe|par|mein|me|lo)\\s+([a-z][a-z ]{0,25}?)\\s+(?:ki|ka|ke)\\s+(?:profile|account|page|id)\\s+(?:kholo|khol do|dikhao|dikha do|open karo)$", "search $2 on $1"},
            {"^google\\s+(?:lo|lu)\\s+(?:search|vethuku|vetuku)\\s+(?:cheyi|cheyyi|chey)\\s+(.{3,})$", "search $1 on google"},
            {"^google\\s+(?:lo|lu)\\s+(.{3,}?)\\s+(?:search cheyi|search cheyyi|vethuku|vetuku)$", "search $1 on google"},
            {"^(.+?)\\s+(?:ki|ku|varaku)\\s+(?:daari|dari|route|map)\\s+(?:chupinchu|chupinchandi|chupi)$", "navigate to $1", "daari|dari|route|map"},
            {"^(?:naa|na|nā)\\s+(?:reminders?)\\s+(?:chupinchu|cheppu|chudu)$", "what are my reminders"},
            {"^(?:reminder|gurthu|gurtu)\\s+(?:pettu|cheyi)\\s+(\\d+)\\s+(?:nimishallo|nimishala lo|minutes lo|nimishalaki)\\s+(.+)$", "remind me in $1 minutes to $2"},
            {"^note\\s+(?:rasko|raasko|raayi|rayi|raasuko|cheyi|cheyyi)\\s+(.+)$", "take a note $1"},
            {"^(?:volume|sound|sowndu)\\s+(?:thaggincu|tagginchu|thagginchu|takkuva cheyi|thaggu)$", "volume down"},
            // "pehla video chalao", "doosri chat kholo", "rendo video open cheyi": the item by its place on the screen.
            {"^(?:pehla|pehli|pehle|modati|modhati|mudati)\\s+(video|chat|song|link|result|photo|message|post|reel|item|email|mail)\\s+(?:chalao|chala do|kholo|khol do|play karo|lagao|laga do|dikhao|open karo|play cheyi|play cheyyi|open cheyi|open cheyyi|teruvu|teru)$", "open the first $1"},
            {"^(?:open|play|show)\\s+(?:the\\s+)?(?:pehla|pehli|pehle|modati|modhati|mudati)\\s+(video|chat|song|link|result|photo|message|post|reel|item|email|mail)$", "open the first $1"},
            {"^(?:doosra|dusra|doosri|dusri|doosre|rendo|rendava|rendava)\\s+(video|chat|song|link|result|photo|message|post|reel|item|email|mail)\\s+(?:chalao|chala do|kholo|khol do|play karo|lagao|laga do|dikhao|open karo|play cheyi|play cheyyi|open cheyi|open cheyyi|teruvu|teru)$", "open the second $1"},
            {"^(?:open|play|show)\\s+(?:the\\s+)?(?:doosra|dusra|doosri|dusri|doosre|rendo|rendava|rendava)\\s+(video|chat|song|link|result|photo|message|post|reel|item|email|mail)$", "open the second $1"},
            {"^(?:teesra|tisra|teesri|tisri|moodo|mudo|moodava)\\s+(video|chat|song|link|result|photo|message|post|reel|item|email|mail)\\s+(?:chalao|chala do|kholo|khol do|play karo|lagao|laga do|dikhao|open karo|play cheyi|play cheyyi|open cheyi|open cheyyi|teruvu|teru)$", "open the third $1"},
            {"^(?:open|play|show)\\s+(?:the\\s+)?(?:teesra|tisra|teesri|tisri|moodo|mudo|moodava)\\s+(video|chat|song|link|result|photo|message|post|reel|item|email|mail)$", "open the third $1"},
            {"^(?:pehla|pehli|pehle|modati)\\s+(?:gaana|gana|paata|pata)\\s+(?:chalao|chala do|lagao|laga do|bajao|play karo|play cheyi|play cheyyi|pettu)$", "open the first song"},
            {"^(?:doosra|dusra|doosri|dusri|rendo)\\s+(?:gaana|gana|paata|pata)\\s+(?:chalao|chala do|lagao|laga do|bajao|play karo|play cheyi|play cheyyi|pettu)$", "open the second song"},
            {"^(?:teesra|tisra|teesri|moodo)\\s+(?:gaana|gana|paata|pata)\\s+(?:chalao|chala do|lagao|laga do|bajao|play karo|play cheyi|play cheyyi|pettu)$", "open the third song"},
            {"^dislike\\s+(?:this|the|ye|yeh)\\s+(?:video|post|reel|song)$|^(?:ye|yeh|is)\\s+(?:video|post|reel)\\s+(?:ko\\s+)?dislike\\s+(?:karo|kar do)$", "tap dislike"},
    };
    /** Tapping by name: "like pe click karo", "send button dabao", "search meeda tap cheyi" (the screen's own words). Tried only when a tap word is said. */
    private static final String[][] TAP_RULES = {
            {"^(?:the\\s+)?([a-z0-9][a-z0-9 ]{0,28}?)\\s+(?:button\\s+|wale button\\s+|wala button\\s+|icon\\s+)?(?:pe|par|per)\\s+(?:click|tap|touch|press|klik)\\s+(?:karo|kar do|kardo|kijiye|karna|kar)$", "tap $1"},
            {"^([a-z0-9][a-z0-9 ]{0,28}?)\\s+(?:button|wala button|wale button|ka button|icon)\\s+(?:dabao|daba do|dabado|dabaiye|dabana|press karo|press kar do|click karo|tap karo)$", "tap $1"},
            {"^([a-z0-9][a-z0-9 ]{0,28}?)\\s+(?:button\\s+)?(?:meeda|mida|meda|pai|paina|pina)\\s+(?:click|tap|touch|press|nokku)\\s+(?:cheyi|cheyyi|chey|cheyandi|chesey)$", "tap $1"},
    };
    private static final Pattern[] TAP = new Pattern[TAP_RULES.length];
    private static final String[] TAP_WORDS = {"click", "tap", "touch", "press", "klik", "daba", "nokku"};
    private static final Pattern[] PATTERNS = new Pattern[RULES.length];
    /** Rules by first letter, so a command only tries the few rules that can match it (no slowdown). */
    private static final int[][] BY_FIRST;
    /** Words a rule needs (its optional third part), checked before its regex: rules that can start with any word stay cheap. */
    private static final String[][] NEEDS = new String[RULES.length][];
    static {
        String[] firsts = new String[RULES.length];
        for (int i = 0; i < RULES.length; i++) {
            PATTERNS[i] = Pattern.compile(RULES[i][0]); firsts[i] = RuleFirstChars.of(RULES[i][0]);
            if (RULES[i].length > 2) NEEDS[i] = RULES[i][2].split("\\|");
        }
        BY_FIRST = RuleFirstChars.index(firsts);
        for (int i = 0; i < TAP_RULES.length; i++) TAP[i] = Pattern.compile(TAP_RULES[i][0]);
    }

    private static boolean hasAny(String t, String[] words) {
        for (String w : words) if (t.contains(w)) return true;
        return false;
    }

    /** The English command, or null when no rule fits. Expects lowercase, tidied words. */
    // "jab main good night bolu to wifi band karo", "nenu good night ante wifi off cheyi": a routine, read with its commas.
    private static final Pattern ROUTINE_HI = Pattern.compile("^jab\\s+(?:main|mai|me|mein)\\s+(.{2,30}?),?\\s+(?:bolu|bolun|boloon|bolunga|bolungi|kahu|kahun|kahunga|bolta hoon|bolti hoon),?\\s+(?:to|toh|tab|tab tum),?\\s+(.+)$");
    private static final Pattern ROUTINE_HI_AFTER = Pattern.compile("^jab\\s+(?:main|mai|me|mein)\\s+(?:bolu|bolun|boloon|kahu|kahun)\\s+(.{2,30}?),?\\s+(?:to|toh|tab|tab tum),?\\s+(.+)$");
    private static final Pattern ROUTINE_TE = Pattern.compile("^nenu\\s+(.{2,30}?),?\\s+(?:ante|anagane|ani cheppagane|cheppagane),?\\s+(.+)$");

    /** The English "when i say X, Y" for a Hindi or Telugu routine, else the words themselves. */
    static String routineWords(String t) {
        if (t == null || !(t.startsWith("jab ") || t.startsWith("nenu "))) return t;
        Matcher m = ROUTINE_HI.matcher(t);
        if (!m.matches()) m = ROUTINE_HI_AFTER.matcher(t); // "jab main bolu gaming to ...": the name after "bolu"
        if (!m.matches()) { m = ROUTINE_TE.matcher(t); if (!m.matches()) return t; }
        return "when i say " + m.group(1).trim() + ", " + m.group(2).trim();
    }

    static String rewrite(String t) {
        if (t == null || t.isEmpty()) return null;
        String task = AgentRules.hindiTask(t); // "swiggy pe pizza order karo": "order pizza on swiggy"
        if (task != null) return task;
        for (int i : RuleFirstChars.rulesFor(BY_FIRST, t)) {
            if (NEEDS[i] != null && !hasAny(t, NEEDS[i])) continue;
            Matcher m = PATTERNS[i].matcher(t);
            if (m.matches()) return m.replaceFirst(RULES[i][1]).trim();
        }
        for (String w : TAP_WORDS) {
            if (!t.contains(w)) continue;
            for (int i = 0; i < TAP.length; i++) { Matcher m = TAP[i].matcher(t); if (m.matches()) return m.replaceFirst(TAP_RULES[i][1]).trim(); }
            return null;
        }
        return null;
    }
}
