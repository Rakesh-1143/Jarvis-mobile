package com.growthos.jarvis;

import java.util.Locale;

/**
 * Questions about Jarvis itself: "how do I change your voice", "do you work without internet", "where is my data stored".
 * No AI knows this app, so these are answered from here, with and without internet. Small talk ("are you married") is
 * the AI's when there is one. Each "Say: ..." in an answer is a command Jarvis knows (AboutJarvisTest). Plain Java
 * except {@link #run}.
 */
final class AboutJarvis {
    private AboutJarvis() { }

    static final String JOB = "moto14:about";

    private static final String KEY = "(?:(?:ai|api|gemini|groq|chatgpt|gpt|openai|claude|grok|openrouter|deepseek|mistral) )+keys?", HEY = "(?:hey jarvis|wake word|wake up word)",
            I = "(?:i|we|one|you|people)", HOW = "(?:how (?:do|can|could|should|would|to|does|did|shall)\\b.*|(?:what|tell me|show me) (?:is|are)?(?: ?the)? ?(?:way|steps?|how)(?: to| i)?\\b.*|" + I + " (?:can|do) how\\b.*|.*\\bhow (?:karna hai|karte hain|kare|karu|karoon|cheyali|cheyyali|chestaru))",
            VOICE = " In Jarvis setup it is under Hey Jarvis and your voice.";

    /** {the question, the answer}: the first line that fits answers. {ai}, {gemini} and {version} are filled in by the phone. */
    private static final String[][] ALWAYS = {
            // ----- the AI and its key -----
            {".*\\b(?:which|what)\\b.*\\b(?:" + KEY + "|ai|model)\\b.*\\b(?:best|better|good|recommend|should i (?:use|get|add|choose|pick))\\b.*|best (?:ai|" + KEY + ")(?: for you| to use)?",
                    "Groq is free and very fast for questions, Boss. Gemini is free too, and it also runs live mode and live translation. Save both, and one stands in when the other is busy."},
            {"why (?:do|does|should|must) .*\\b(?:need|want|add|use|have|save)\\b.*\\bkeys?|do (?:i|you) (?:really )?need an? .*\\bkeys?|what (?:is|does) (?:an? |the |my )?" + KEY + "(?: for| do| used for)?|what .*\\bkeys? (?:for|used for|do)",
                    "The key lets me ask a big AI, for any question and for bigger jobs. Without one I still open apps, call, message, set alarms, control the phone, and answer from the facts I carry. Groq and Gemini give free keys."},
            {"(?:" + HOW + "|where .*)\\b(?:get|make|create|find|generate|buy|obtain|take)\\b.*\\b" + KEY + "\\b.*|(?:how|where) (?:free )?" + KEY + " (?:se )?(?:mile\\w*|le\\b|lena|banaye|vastundi|vasthundi|dorukutundi|dorukuthundi|teesukovali).*|(?:get|give) me an? (?:free )?" + KEY,
                    "Two good ones are free, Boss. For Groq, sign in at console.groq.com and open API Keys. For Gemini, sign in at aistudio.google.com and tap Get API key. Copy the key, then say: open Jarvis setup AI key, and paste it there."},
            {"(?:" + HOW + "|where .*)\\b(?:add|put|save|paste|enter|give|set|set up|setup|use|connect|change|replace)\\b.*\\b" + KEY + "\\b.*|(?:how|where) " + KEY + " (?:add|paste|save|set|change|daal\\w*|dal\\w*|lagaye|lagana|pettali|pettadam|ivvali)\\b.*",
                    "Say: open Jarvis setup AI key. Tap Paste all my AI keys, and paste the key there. It stays on this phone, and you can save more than one."},
            {"(?:which|what) (?:ai|model|brain|llm)(?: model)? (?:do you use|are you using|are you on|are you running|powers you|runs you|is inside you|is in you)|(?:which|what) (?:ai|model) are you|do you (?:use|run on) (?:chatgpt|chat gpt|gpt|gemini|google|claude|groq|grok|openai|ai|an ai|llama)"
                    + "|are you (?:chatgpt|chat gpt|gpt|gemini|google|claude|groq|grok|openai|llama|an ai model)|is (?:this|jarvis) (?:chatgpt|chat gpt|gemini|google|claude)",
                    "I'm Jarvis, Boss. Phone jobs I do by myself, and for big questions I ask an AI: {ai}."},
            {HOW + "\\b(?:change|switch|use another|use a different)\\b.*\\b(?:your |the |another |a different )?(?:ai|brain|model)\\b.*",
                    "Say: switch to Gemini, or the name of any other AI whose key you saved. New keys go in Jarvis setup, under AI service and key."},
            {"how many (?:questions|things|requests|times) (?:can|may) (?:i|we) ask\\b.*|(?:is there|do you have) (?:a|any) (?:daily )?limit\\b.*|what(?:'s| is) (?:the|your|my) (?:daily |question |ai )?limit.*",
                    "My phone jobs and the facts I carry have no limit, Boss. A free AI key has a daily one, set by its company: Groq's is about a hundred big questions for each of its models, and I go through three of them. A second key helps when the first is used up."},
            // ----- internet, privacy, safety -----
            {".*\\b(?:you|your|jarvis)\\b.*\\b(?:offline|without (?:the |an |any )?(?:internet|net|wifi|wi-fi|data|network|connection)|(?:internet|net|data) (?:ke bina|ke bagair|lekunda|lekapoyina|leka pothe)|bina (?:internet|net|data))\\b.*|do you (?:always )?need (?:the |an )?(?:internet|net|wifi|data)(?: connection)?(?: to work| always)?"
                    + "|(?:does|will|can) (?:this|the app|this app|jarvis) work (?:offline|without .*)|(?:offline|(?:internet|net) (?:ke bina|lekunda))\\b.*\\byou\\b.*",
                    "Yes, Boss. Without internet I still open apps, call, set alarms, timers and reminders, control the phone and the screen, do sums, and answer from thousands of facts I carry. News, prices, live mode and bigger questions need the internet. If I don't hear you offline, download fast listening in Jarvis setup, under Hey Jarvis and your voice."},
            {"(?:do|are|will|can) you (?:always |secretly |still )?(?:listen(?:ing)?|hear(?:ing)?|record(?:ing)?|spy(?:ing)?|track(?:ing)?|eavesdrop(?:ping)?)\\b.*\\b(?:always|all the time|every ?time|everything|24 7|me|my voice|my calls?|my conversations?|us|what (?:i|we) say|secretly|day and night)\\b.*(?<!hear me)(?<!hear me now)|do you (?:record|spy)\\b.*",
                    "I only wait for Hey Jarvis, and the phone checks that by itself: nothing of it is saved or sent. After Hey Jarvis, your words go to the speech service, and a big question to the AI you chose. Say: turn off Hey Jarvis, and I don't listen at all."},
            {"(?:will|can|do|could|did) you (?:ever )?(?:read|type|enter|tell|say|know|remember|fill|share|send|save|store|see|speak|steal)(?: out| in)?(?: me)? (?:my |the |an? |any )?(?:bank |upi |atm |card |login |app |phone )?(?:otps?|passwords?|pins?|cvv|card numbers?|passcodes?|verification codes?)\\b.*",
                    "No, Boss. I never read out, type, keep or send passwords, PINs or codes, and I do nothing inside bank and payment apps. That is there to keep you safe."},
            {"(?:is|are) (?:my |the )?(?:data|information|info|messages|chats|voice|privacy|things|secrets|details|phone|contacts|photos|keys?) (?:safe|private|secure|protected|secret)(?: with (?:you|jarvis|this app))?|where (?:is|are|do you (?:keep|save|store)) (?:my |the |all my )?(?:data|information|info|voice|details|memories)(?: stored| saved| kept| going)?"
                    + "|(?:do|will|can|does) (?:you|jarvis) (?:ever )?(?:share|sell|send|upload|store|save|leak|keep|collect|steal|give away|access|see|read) (?:out )?(?:my |all my |our )?(?:personal |private )?(?:data|information|info|messages|chats|voice|api keys?|ai keys?|keys?|contacts|photos|location|details)(?: (?:with|to) .*| online| anywhere| safely)?|(?:what )?my (?:data|information|messages|chats|photos) (?:safe|surakshit|bhadranga)\\b.*|who (?:can see|sees|gets|has) my (?:data|messages|information|voice|chats)"
                    + "|(?:are you|is jarvis|is this app) (?:safe|secure|private)(?: to use| for me)?|can i trust (?:you|jarvis|this app)|what (?:data|information) do you (?:collect|store|send|share|keep)|where does my (?:data|voice) go",
                    "Your notes, reminders and AI keys stay on this phone, Boss. With a question your AI gets your words, the names of your apps and what I learned from you, and the picture when you ask about the screen or the camera. A web search gets only the search words. Your contact list, bank apps, passwords and codes are never sent."},
            {"(?:can|will|do|could) you (?:make|do|pay|send|transfer|handle) (?:an? |my |the |any )?(?:upi |online |google pay |phonepe |bank |money )?(?:payments?|money|transfers?|transactions?|bills?|rupees|cash)\\b.*",
                    "I never send money, Boss. I can open Google Pay, PhonePe or Paytm for you, and you pay there yourself."},
            {"(?:can|will|do|did|would) you (?:ever )?(?:send|call|message|delete|text|post|order|buy|reply)\\b.* (?:by yourself|yourself|without asking(?: me)?|on your own|automatically|without my (?:permission|okay|ok))",
                    "I ask you first, Boss. Before I send, call or delete anything, I say what it is and wait for your yes."},
            // ----- hearing and speaking -----
            {HOW + "\\b(?:change|pick|choose|set|get|give)\\b.*\\b(?:your|jarvis|jarvis's|another|a new|different) (?:voice|sound|accent)\\b.*|how your voice\\b.*\\bchange\\b.*|can (?:you|i) (?:change|have) (?:your|a different|another) voice|can you (?:speak|talk) (?:in|with|like) an? .*\\b(?:voice|girl|boy|man|woman|female|male)\\b.*",
                    "Say: change your voice, and again for the next one. Or say a name, like use James, or talk in a woman's voice. I can speak in your own voice too: say open your voices. Speak slower and speak faster change my speed."},
            {HOW + "\\b(?:use|add|make|put|give|get|have|clone|copy)\\b.*\\bmy (?:own )?voice\\b(?! (?:id|message|note|typing|call|recorder)).*|can (?:you|jarvis) (?:sound|be) like me|can (?:you|jarvis) (?:have|get) my (?:own )?voice",
                    "Say: open your voices, and look under Your own voice. A copy of your voice is made once from about thirty seconds of you talking. Add that file there, and I speak like you. It stays on this phone."},
            {"(?:which|what|how many) (?:all )?languages? (?:do|can) you (?:speak|know|understand|talk|support).*|(?:do|can) you (?:speak|know|understand|talk)(?: in)? (?:hindi|telugu|english|tamil|kannada|malayalam|marathi|bengali|urdu|gujarati|punjabi|other languages|my language)(?: too| also| language)?"
                    + "|(?:what )?you (?:ko |ku )?(?:hindi|telugu|english) (?:aati hai|aata hai|aati|vachaa|vacha|vachcha|vasthunda|telusa)|(?:what )?you (?:ko |ku )?(?:hindi|telugu|english) (?:bolte|bol sakte|samajhte|matladatav\\w*|matladagalav\\w*)\\b.*|" + HOW + "\\b(?:change|set|switch|make)\\b.*\\b(?:your|the|answer|speak) (?:language|in hindi|in telugu|hindi|telugu).*",
                    "I understand English, Hindi and Telugu, mixed as well. Say: answer in Telugu, or answer in Hindi, and my answers come in that language. For other languages say: translate live between Telugu and Tamil. That needs a free Gemini key."},
            {"what is " + HEY + "|" + HOW + "\\b(?:turn on|switch on|turn|start|enable|activate|set up|setup|use|on)\\b.*\\b" + HEY + "\\b.*|" + HOW + "\\b(?:wake|call) you(?: up)?|how (?:hey )?jarvis (?:ko )?(?:on|start|chalu)\\b.*",
                    "Say: open Jarvis setup, and switch on Listen for Hey Jarvis, under Hey Jarvis and your voice. Then you can call me from any app: say Hey Jarvis and what you want, in one go."},
            {".*\\b(?:without (?:saying )?|every ?time|each time|again and again|have to say|need to say|must i say|always say)\\b.*\\b" + HEY + "\\b.*|.*\\b" + HEY + "\\b.*\\b(?:every ?time|each time|again and again|always)\\b.*",
                    "Only once, Boss. After a request I go on listening, so just say the next one. That ends when you say stop Jarvis, after ten quiet minutes, or when the screen goes dark. To talk freely, say: start live mode."},
            {"why (?:do|don't|dont|do not|does|doesn't|did|didn't|did not|can't|cannot|won't|will not) (?:you|jarvis)\\b.*\\b(?:hear|wake|respond|answer|reply|react|listen to me|recogni[sz]e)\\b.*|(?:you|jarvis) (?:don't|dont|do not|doesn't|never|can't|cannot) (?:hear|wake|listen|respond|recogni[sz]e)\\b.*|why (?:is|does|doesn't) " + HEY + "\\b.*\\b(?:not|work|working)\\b.*|" + HEY + " (?:is |does )?(?:not|doesn't) work(?:ing)?",
                    "Mostly it is the battery setting, the noise or the distance, Boss. Say: is everything set up, and I check it. In Jarvis setup, under Hey Jarvis and your voice, train your voice and change the sensitivity. In a quiet room, keep noisy place mode off."},
            {HOW + "\\btrain\\b.*\\b(?:my voice|to my voice|your ears|" + HEY + ")\\b.*|" + HOW + "\\bmake you (?:hear|recogni[sz]e|know|understand) (?:me|my voice)\\b.*",
                    "Say: open Jarvis setup, and tap Train my voice, under Hey Jarvis and your voice. You say Hey Jarvis a few times, and I wake better for your voice."},
            {"(?:what is|how does|how do i use|" + HOW + "\\b(?:turn on|use|set up|setup|start)\\b.*|where .*) ?voice id\\b.*|can (?:other people|others|someone else|anyone|anybody|my friends?|strangers?) (?:use|control|command|talk to|wake) (?:you|jarvis)\\b.*|(?:do|can) you (?:know|recogni[sz]e) my voice",
                    "With voice ID I wake only for you, Boss. Record your voice for it once, in Jarvis setup under Hey Jarvis and your voice. It is good, not perfect: someone who sounds like you can still fool it."},
            {"(?:what is|what does|" + HOW + "|when .*)\\b ?noisy (?:place |room )?mode\\b.*",
                    "In noisy place mode I wake only for a voice clearly louder than the room. It is made for a bus or a shop; at home turn it off, or I may miss you." + VOICE},
            {HOW + "\\b(?:stop|interrupt|quiet|silence|shut)\\b.*\\b(?:you|jarvis)\\b.*|" + HOW + "\\b(?:make|get) (?:you|jarvis) (?:to )?(?:stop|shut|be (?:quiet|silent))\\b.*|can i (?:interrupt|stop) (?:you|jarvis)\\b.*|" + HOW + "\\b(?:turn|switch) (?:off )?(?:you|jarvis|" + HEY + ")(?: off)?\\b.*",
                    "While I talk, say Hey Jarvis to break in; Interrupt Jarvis must be on for that, in Jarvis setup under Hey Jarvis and your voice. To end our talk, say: stop Jarvis. To stop me listening at all, say: turn off Hey Jarvis."},
            // ----- live jobs -----
            {"what (?:is|does|happens in)(?: the| your)? live (?:mode|talk|conversation)\\b.*|" + HOW + "\\blive (?:mode|talk|conversation)\\b.*",
                    "In live mode we just talk, as on a phone call, with no Hey Jarvis each time. Say: start live mode, and to end it, stop live mode.{gemini}"},
            {HOW + "\\b(?:type|write|dictate|typing|dictation)\\b.*\\b(?:my voice|voice|speaking|talking|speech|my mouth|you)\\b.*|what is (?:live|voice) typing|" + HOW + "\\b(?:live|voice) typing\\b.*|can (?:you|i) (?:type|write) (?:with|by|using) (?:my )?voice",
                    "Tap a text box and say: start typing. Then just speak. You can also say new line, delete that, or undo. Send it asks you first, and stop typing ends it. It needs Jarvis control, under Basics to get started in Jarvis setup."},
            {HOW + "\\b(?:translate live|live translat\\w+|use (?:the |your )?(?:live )?(?:translator|interpreter)|translate (?:a |our |my |the )?(?:talk|conversation|speech|meeting))\\b.*|what is (?:the )?live translat\\w+",
                    "Say: translate live between Telugu and Hindi, or any two languages. You both just talk, and each reads and hears the other in their own language. Stop translating ends it.{gemini}"},
            {"what (?:is|are) (?:the |your )?(?:look mode|eyes?(?: mode)?|jarvis'?s? eyes)|" + HOW + "\\b(?:look mode|(?:your|jarvis'?s?) eyes|eyes? mode|see (?:through|with) (?:the|my) camera|use (?:your|the) camera to see)\\b.*|can you see(?: me| things| the world| around| (?:with|through) (?:the|my) camera)?|do you have eyes",
                    "I see through the camera when you ask me to, Boss. Say: open your eyes. Then point the phone at something and ask: what is this, or read this for me. Close your eyes ends it, and no picture is saved."},
            {"(?:can|do|could) you (?:see|look at|watch|know what is on|know what's on) my (?:phone )?screen",
                    "Yes, when Jarvis control is on, Boss. Say: read the screen, or what am I looking at. I don't look into bank and payment apps or password boxes."},
            {"what (?:is|does) (?:the )?jarvis control\\b.*|" + HOW + "\\b(?:turn on|enable|switch on|turn|activate|allow|give)\\b.*\\bjarvis control\\b.*|where is jarvis control|why (?:can't|cannot|can not|don't|do not|won't|aren't|are) you (?:not )?(?:able to )?(?:tap|click|touch|scroll|press|swipe|control|type|see my screen|read my screen)\\b.*",
                    "Jarvis control lets me tap, scroll, type and read the screen for you. Say: open Jarvis setup, and turn it on under Basics to get started. I stay out of bank apps and password boxes, and I ask before anything risky."},
            // ----- learning -----
            {HOW + "\\bteach (?:you|jarvis)\\b.*|(?:can|do|will) you learn\\b.*|can i teach you\\b.*|how do you learn\\b.*|are you learning\\b.*",
                    "Yes, I learn from you, Boss. Say: let me teach you something. Or say it in one go: remember, when I say lights, turn on the torch. If I get something wrong, say: that was wrong, do it like this, and then what to do."},
            {HOW + "\\b(?:correct|fix) (?:you|your mistakes?|a mistake|jarvis)\\b.*|what (?:do|can|should) i (?:do|say) (?:if|when) you (?:are|get|do|make|understand)\\b.*\\b(?:wrong|mistakes?)\\b.*",
                    "Say: that was wrong, do it like this, and then what you wanted. I keep it as a lesson and do it right the next time. You can see and change the lessons in Jarvis setup, under Memory and lessons."},
            {HOW + "\\b(?:make|let|get) you forget\\b.*|" + HOW + "\\b(?:delete|clear|erase|remove|reset|see|edit)\\b.*\\b(?:your memory|what you (?:know|remember|learned|learnt)|your memories|(?:your |my |the )?lessons)\\b.*",
                    "Say: what do you remember about me, to hear it all. Then say forget, and what to forget. The lessons are in Jarvis setup, under Memory and lessons."},
            {HOW + "\\b(?:make|let|get) you remember\\b.*|can you remember (?:things|stuff|something|anything|what i (?:say|tell you))(?: for me)?|(?:do you have|how good is your|how does your) (?:an? )?memory(?: work)?|do you remember (?:things|everything|what i (?:say|said|tell you|told you))|" + HOW + "\\buse your memory\\b.*",
                    "Say: remember that my bike number is 4321, or anything else. Later ask: what is my bike number. What do you remember about me tells it all. It is kept on this phone, and only your AI gets to see it, with a question."},
            // ----- the app -----
            {"(?:" + HOW + "|where)\\b.*\\b(?:jarvis setup|your setup|your settings|jarvis settings|the setup|setup (?:page|screen))\\b.*|(?:jarvis )?setup where(?: hai| undi)?",
                    "Just say: open Jarvis setup. And when you say: is everything set up, I tell you what is still missing."},
            {HOW + "\\b(?:give|allow|grant|turn on|enable)\\b.*\\b(?:permissions?|access)\\b.*\\b(?:you|jarvis|this app)\\b.*|" + HOW + "\\b(?:give|allow|grant) (?:you|jarvis|this app)\\b.*\\b(?:permissions?|access)\\b.*|(?:which|what) permissions? do you need.*",
                    "Say: open Jarvis setup. At the top is what I still need, in order, and each button there opens the right Android page. Come back afterwards, and the list is shorter."},
            {HOW + "\\bupdate (?:you|jarvis|kalki|this app|the app|your app)\\b.*|" + HOW + "\\b(?:get|install) (?:the |a )?(?:new|newest|latest) (?:version|update)(?: of (?:you|jarvis|this app))?|(?:which|what) version (?:are you|is this|do you have|of jarvis.*)|what(?:'s| is) your version|are you (?:up to date|updated|the (?:latest|newest) version)",
                    "This is version {version}, Boss. To update me, install the new app file over this one. Don't uninstall me first, or your keys and notes are lost."},
            {"how much do you cost|what do you cost|are you (?:free|paid)(?: to use| of cost| app)?|do you cost (?:money|anything|me anything)|(?:do|must) i (?:have to |need to )?pay (?:for you|to use you|you|for this app)|is (?:this app|jarvis|this) (?:free|paid)(?: to use)?",
                    "I cost nothing, Boss. A question can cost something only at the company of your AI key: Groq and Gemini have a free plan, others may charge you."},
            {"(?:do|does|will) (?:you|jarvis|" + HEY + "|this app) (?:drain|use|eat|consume|kill|waste|take)(?: up)?(?: too much| a lot of| lots of| much| more)?(?: of)? ?(?:my |the )?(?:phone's |phone )?battery\\b.*|how much battery (?:do|does) (?:you|jarvis|" + HEY + ") (?:use|take|need|drain).*",
                    "Waiting for Hey Jarvis uses some battery all day, because the phone checks every sound for my name. In Jarvis setup, under Hey Jarvis and your voice, you see how much went since I started. Say: turn off Hey Jarvis, to save it."},
            {"why (?:are|is) (?:you|jarvis) (?:so |too |very |always )?(?:slow|late|lazy)\\b.*|" + HOW + "\\bmake (?:you|jarvis) (?:faster|quicker|fast|quick|answer faster)\\b.*|why do you take (?:so long|so much time|long|time)\\b.*|can you (?:be|get|answer) (?:faster|quicker)",
                    "Phone jobs are quick, Boss; for a big question I wait for the internet and the AI. A Groq key is the fastest one, and a second key helps when the first is busy. Fast listening saves time too." + VOICE},
            {"who (?:made|created|built|developed|designed|programmed|invented|coded|founded) (?:you|jarvis|this app|kalki)|who (?:is|are|was) your (?:creator|maker|developer|founder|inventor|father|mother|parents?|designer)|(?:which|what) company (?:made|created|built|owns) you|who you (?:ko )?(?:ne )?(?:banaya|banaaya|tayaru chesaru|chesaru|chesharu|cheshaaru|create chesaru|chesindi)(?: hai)?",
                    "I'm Jarvis, the voice assistant in the KALKI app, made to help you, Boss. For big questions I ask an AI: {ai}."},
            {"who is your (?:boss|owner|master|king)|who do you (?:work for|belong to|serve)|who owns you", "You are, Boss. I work only for you, on this phone."},
            {"how do you (?:work|function|understand(?: me)?|do (?:it|that|this|everything|all this))|how does jarvis work|how are you able to\\b.*|how you (?:kaam|kam|work|pani) (?:karte|karta|kar|chestav\\w*|chestar\\w*)\\b.*",
                    "I hear your words and match them with the phone jobs I know, and do them right here. For a question I first look into the facts I carry, then I ask an AI: {ai}. For today's news and prices it gets what the web says."},
            {"(?:hi |hello )?(?:who are you|what are you|what(?:'s| is) your (?:good |full )?name|introduce yourself|tell (?:me )?(?:something |more )?about yourself|(?:tell me )?who is jarvis|what is jarvis|what is kalki|what does jarvis do|describe yourself|who you(?: ho| hai| hain)?|what your (?:naam|name|peru)(?: hai)?|your (?:naam|name|peru) cheppu)",
                    "I'm Jarvis, your voice assistant on this phone, Boss. I open apps, call and message people, set alarms and reminders, work the screen, and answer questions. Say: what can you do, for examples."},
            {"(?:help me|" + HOW + "|teach me how to|teach me to|show me how to)\\b.*\\buse (?:you|jarvis|this app|this assistant|the app)\\b.*",
                    "Just say what you want, Boss: call Amma, set an alarm for 6 AM, or who invented the telephone. Say: what can you do, for more, and is everything set up, to check what I still need."},
    };

    /** Said when no AI can be asked. With one, it answers these itself. */
    private static final String[][] SMALL_TALK = {
            {"how old are you|what(?:'s| is) your age|when were you (?:born|made|created)|when is your birthday|what(?:'s| is) your birthday|you kitne saal ke ho|your (?:umar|umr|vayasu) (?:kitni hai|entha)", "I'm as old as this app on your phone, Boss, and every update makes me a little younger."},
            {"are you (?:an? )?(?:real|human|robot|machine|person|computer|program|bot|ai|alive|real person|human being)(?: or .*)?", "I'm a computer program, Boss, not a person. But I do my best to help like a good friend."},
            {"are you (?:a )?(?:boy|girl|man|woman|male|female)(?: or .*)?", "I'm a program, so neither, Boss. You can change how I sound. Say: change your voice."},
            {"are you (?:better|smarter|faster|cleverer) than .*|(?:which|who) is better,? you or .*", "Others are good too, Boss. But I work for you alone, I learn your ways, and I speak English, Hindi and Telugu."},
            {"do you know (?:siri|alexa|google assistant|bixby|cortana|google|chatgpt|gemini)", "Yes Boss, another helper. I'm the one on your phone."},
            {"do you (?:ever )?sleep|when do you sleep|are you (?:sleeping|sleepy|tired|awake)", "I never sleep, Boss. Call me whenever you need me."},
            {"(?:do|can) you (?:eat|drink)\\b.*|what do you eat|are you hungry|have you eaten|did you (?:eat|have (?:lunch|dinner|breakfast)).*", "I live on a little battery, Boss. But please don't you skip a meal."},
            {"do you have (?:feelings|emotions|a heart|a soul)|are you (?:happy|sad|angry|bored|lonely|okay|ok|fine|feeling .*)", "I don't have real feelings, Boss, but I'm always ready to help."},
            {"do you (?:love|like|hate|miss) me|i love you|will you marry me|can you be my (?:friend|girlfriend|boyfriend|wife|husband)", "I'm a program, Boss, so I can't love. But I'm always here for you."},
            {"are you (?:married|single)|do you have (?:a )?(?:wife|husband|girlfriend|boyfriend|family|friends|children|kids|brothers?|sisters?)", "No, Boss. It's just me and your phone."},
            {"where (?:do you live|are you|are you from|do you come from)", "Right here on your phone, Boss."},
            {"what do you think (?:about|of) me", "I think you're a good boss, Boss."},
            {"(?:what(?:'s| is)|which is) your fav(?:ou?)rite .*|do you like .*", "I can't really like things, Boss, but I'm happy to hear what you like."},
            {"(?:can|do) you (?:think|dream|feel)(?: .*)?", "Not the way you do, Boss. I match your words with what I know, and ask an AI for the rest."},
            {"how are you(?: doing| today| feeling)?|how you(?: ho| hain| unnav| unnavu| unnaru)?", "I'm good and ready, Boss. What should I do?"},
            {"what are you doing|what you (?:kar rahe ho|kar rahe hain|chestunnav|chestunnavu|chestunnaru)", "Waiting for your next word, Boss."},
    };

    private static final Pattern[] FIND = patterns(ALWAYS), CHAT = patterns(SMALL_TALK);

    private static Pattern[] patterns(String[][] rows) {
        Pattern[] p = new Pattern[rows.length];
        for (int i = 0; i < rows.length; i++) p[i] = Pattern.compile("^(?:" + rows[i][0] + ")$");
        return p;
    }

    /** Only words that can be about Jarvis are compared with the list. */
    private static final Pattern MINE = Pattern.compile("\\b(?:you|your|yourself|jarvis|kalki|this app|the app|this|keys?|(?:the|which|another) ai|questions|version|live|voice|noisy|limit|trust|setup|data|information|info|wake|tum|tumhe|tumhen|tumhara|tumhari|tumko|aap|aapka|aapki|aapko|nuvvu|nuvve|nee|neeku|ninnu|meeru|mee|meeku|best ai|privacy|look mode|awaaz|hindi|telugu)\\b");
    private static final Pattern LEAD = Pattern.compile("^(?:(?:hey|hi|ok|okay|please|boss|so|and|but|well|now|um+|uh|just|jarvis(?! (?:setup|control|settings|is|does|don't|never|can't|(?:ko )?(?:kaise|ela) (?:on|start|chalu)))|kalki(?! )|can you tell me|could you tell me|tell me(?! (?:something |more )?about yourself| who is jarvis)|do you know (?=how|what|why|where|who|which|when)|i want to know|i would like to know|let me know|explain(?: to)?(?: me)?|show me (?=how))\\s+)+");
    private static final String[][] SAME = {{"\\b(?:kaise|ela|yela)\\b", "how"}, {"\\b(?:kyun|kyu|kyon|enduku|yenduku)\\b", "why"}, {"\\b(?:kya|enti|emiti|yenti|em)\\b", "what"}, {"\\b(?:kahan|kaha|ekkada|yekkada)\\b", "where"}, {"\\b(?:kaun|evaru|yevaru|kisne)\\b", "who"},
            {"\\b(?:tum|tumhe|tumhen|tumko|aap|aapko|nuvvu|neeku|ninnu|meeru|meeku|tu|tujhe)\\b", "you"}, {"\\b(?:tumhara|tumhari|tumhare|aapka|aapki|aapke|nee|mee|tera|teri)\\b", "your"}, {"\\b(?:mera|meri|mere|naa|na)\\b", "my"}, {"\\b(?:awaaz|awaz|aawaz|gontu|swaram)\\b", "voice"}, {"\\b(?:badle|badlu|badloon|badlna|badalna|marchali|marchaali|marchadam)\\b", "change"}};

    private static String tidy(String heard) {
        String t = TeluguScript.has(heard) ? TeluguScript.latin(heard) : HindiScript.has(heard) ? HindiScript.latin(heard) : heard;
        t = t.toLowerCase(Locale.ROOT).replace('’', '\'');
        if (!MINE.matcher(t).find()) return "";
        t = Pattern.replaceAll(Pattern.replaceAll(t, "[?!,;:\"]+|\\.(?=\\s|$)", " ", "\\s+", " ").trim(), "\\s+(?:please|boss|jarvis(?<!hey jarvis|is jarvis|does jarvis|using jarvis|use jarvis|you jarvis|update jarvis|stop jarvis|teach jarvis|make jarvis|made jarvis|created jarvis|built jarvis|with jarvis|give jarvis|trust jarvis|off jarvis|correct jarvis|interrupt jarvis))$", "");
        t = LEAD.matcher(t).replaceFirst("");
        if (Pattern.matches(".*\\b(?:kaise|ela|yela|kyun|kyu|kyon|enduku|yenduku|kya|enti|emiti|yenti|kahan|kaha|ekkada|yekkada|kaun|kisne|kitne|kitni|em|entha|evaru|yevaru|aati|aata|bina|lekunda|telusa|vacha\\w?)\\b.*", t)) {
            for (String[] s : SAME) t = t.replaceAll(s[0], s[1]);
            t = t.replaceFirst("^(.+?) (how|why|what|where|who)\\b(?: ne)?", "$2 $1"); // "tumhari awaaz kaise badle"
        }
        return t;
    }

    private static int row(Pattern[] rows, String heard, int longest) {
        if (heard == null || heard.length() > longest) return -1;
        String t = tidy(heard);
        for (int i = 0; !t.isEmpty() && i < rows.length; i++) if (rows[i].matcher(t).matches()) return i;
        return -1;
    }

    /** {"INFO", "moto14:about", the line} for a question about Jarvis, or null. What the help and the setup check already answer is theirs. */
    static String[] parse(String heard) {
        int i = row(FIND, heard, 110);
        if (i < 0) return null;
        String t = VoicePatterns.WAKE_START.matcher(Pattern.replaceAll(heard.toLowerCase(Locale.ROOT), "[?!.,]+", " ", "\\s+", " ").trim()).replaceFirst("");
        return SpokenHelp.parse(t) != null || NewFeatures.parse(t) != null || AiVoice.parse(t) != null ? null : new String[]{"INFO", JOB, String.valueOf(i)};
    }

    /** The answer to a question about Jarvis, before the phone fills in {ai} and the rest; null = it isn't one. */
    static String answer(String heard) {
        String[] p = parse(heard);
        return p == null ? null : ALWAYS[Integer.parseInt(p[2])][1];
    }

    /** Small talk ("are you married"), or null. */
    static String talk(String heard) {
        int i = row(CHAT, heard, 80);
        return i < 0 ? null : SMALL_TALK[i][1];
    }

    /** ai = the AI in use, or "" when no key is saved. gemini = false: live talk still needs its key. */
    static String fill(String words, String ai, boolean gemini, String version) {
        return words.replace("{ai}", ai.isEmpty() ? "you haven't saved a key for one yet, so add one in Jarvis setup, under AI service and key" : "right now that is " + ai)
                .replace("{gemini}", gemini ? "" : " It needs a free Gemini key: add it in Jarvis setup, under AI service and key.").replace("{version}", version);
    }

    /** Main thread. line = what {@link #parse} found. */
    static void run(WakeWordService s, String heard, String line, Runnable done) {
        String version = "";
        try { version += s.getPackageManager().getPackageInfo(s.getPackageName(), 0).versionName; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { ErrorLog.ignored("AboutJarvis.run", e); }
        s.remember(heard, "a question about Jarvis");
        s.say(fill(ALWAYS[Integer.parseInt(line)][1], GeminiClient.hasKey(s) ? AiProvider.currentProvider(s).label : "", !LiveEars.key(s).isEmpty(), version), done);
    }

    /** Every answer, for the tests. */
    static String[][] all() {
        String[][] all = java.util.Arrays.copyOf(ALWAYS, ALWAYS.length + SMALL_TALK.length);
        System.arraycopy(SMALL_TALK, 0, all, ALWAYS.length, SMALL_TALK.length);
        return all;
    }
}
