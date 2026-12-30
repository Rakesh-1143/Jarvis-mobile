// What the chat may say about the phone. The chat's AI only writes text: it can't open, tap, scroll, call or send anything.
// On ali's phone it said it had changed the reel when nothing had happened. So its instructions say what it can't do, it reads
// what the app really did as notes from the app, and a reply that claims a phone action nobody has a record of isn't shown.
(function (root) {
    "use strict";

    // ---------- does the user want something done on the phone? ----------
    const LEAD = /^\s*(?:(?:hey|hi|ok|okay|and|now|then|so|also|just|but|yes|yeah|no|please|pls|jarvis|kalki|boss)[,.!\s]+)*(?:(?:can|could|will|would)\s+you\s+|i\s+(?:want|need)\s+(?:you\s+)?to\s+|i\s+(?:said|told\s+you\s+to|asked\s+you\s+to)\s+|go\s+ahead\s+and\s+)?(?:(?:please|just|now)\s+)*/i;
    const GESTURE = /^(?:scroll|swipe|slide|tap|click|press|go\s+(?:back|home|up|down|to\s+(?:the\s+)?(?:next|previous|last|first|top|bottom|home))|move\s+(?:to|up|down)|take\s+me\s+(?:back|to)|next|previous|back|skip|pause|resume|mute|unmute|stop\s+(?:the\s+)?(?:video|song|music|reel|scrolling)|zoom|like\s+(?:this|it|the)|subscribe|follow\s+(?:this|him|her|them|it|the)|show\s+(?:me\s+)?(?:the\s+)?(?:next|previous|last|one\s+before))\b/i;
    const REACH = /^(?:(?:video\s+|whats\s?app\s+)?(?:call|dial|ring)|phone|send|message|msg|text|whats\s?app|reply\s+to|e?mail|forward|share)\s+(?!(?:me|us|of|back)\b)\S/i;
    const ACT = /^(?:open|launch|close|exit|turn\s+(?:on|off|up|down|it|the)|switch\s+(?:on|off|to)|play\s+(?!(?:a\s+|the\s+)?(?:game|role|along|part|riddle|quiz)|with\b)\S+|lock|unlock|restart|reboot|install|uninstall|download|connect|disconnect|enable|disable|order|book|buy|take\s+(?:a\s+|an\s+)?(?:photo|picture|selfie|screen\s?shot|video)|record\s+(?:a\s+)?(?:video|audio|voice|my)|agent)\b/i;
    // Verbs that are as often about a text ("add a verse", "change the tone"): only with something on the phone.
    const MAYBE = /^(?:start|stop|set|put|increase|decrease|raise|lower|reduce|make|delete|remove|clear|search|find|google|add|save|read|check|show|type|write|remind|wake|schedule|cancel|change|copy|paste|select|update|quit|move|pin|silence|do)\b/i;
    const ON_PHONE = /\b(?:app|phone|mobile|screen|volume|brightness|sound|ringtone|wallpaper|wi-?\s?fi|bluetooth|hotspot|(?:mobile\s+)?data|torch|flash\s?light|flight\s+mode|airplane|dnd|do\s+not\s+disturb|silent|vibrat\w*|dark\s+mode|alarms?|timers?|reminders?|calendar|contacts?|notifications?|messages?|chats?|whats\s?app|sms|calls?|photos?|pictures?|selfie|gallery|camera|videos?|reels?|shorts|songs?|music|playlist|you\s?tube|insta(?:gram)?|facebook|telegram|spotify|chrome|browser|maps|gmail|mails?|settings|play\s?store|cart|orders?|tabs?|status|story|channel|shopping\s+list)\b/i;
    const PAST = /^(?:(?:so|and|but|hey|ok|okay)[,\s]+)*(?:what\s+(?:did\s+you\s+do|have\s+you\s+done|happened)|(?:did|have|has|are|were|is|was)\s+(?:you|it|that|the)\b.*\b(?:do|done|open(?:ed)?|scroll(?:ed|ing)?|tap(?:ped)?|swipe[d]?|call(?:ed|ing)?|send|sent|play(?:ed|ing)?|set|turn(?:ed)?|closed?|work(?:ed|ing)?|finish(?:ed)?|changed?|moved?|ordered|booked)\b)|\b(?:not|didn['’]?t|doesn['’]?t|isn['’]?t|never)\b.*\b(?:work(?:ed|ing)?|open(?:ed)?|scroll(?:ed|ing)?|happen(?:ed)?|done|do|moved?|changed?|play(?:ing)?|call(?:ed)?|send|sent)\b|^nothing\s+happened/i;
    const FOLLOW_ON = /^(?:again|once\s+more|one\s+more(?:\s+time)?|do\s+(?:it|that|this)(?:\s+(?:again|now))?|try\s+(?:it\s+)?again|repeat(?:\s+it)?|yes|yeah|yep|ok(?:ay)?|sure|go\s+(?:on|ahead)|continue|more|haan|avunu|sare|phir\s+se|malli)(?:\s+(?:please|now|jarvis|boss))*[\s.!]*$/i;
    // The same in Hindi and Telugu, in Latin letters and in their own scripts.
    const DO = "(?:karo|kar\\s*do|kar\\s*de|karna|kijiye|chey|cheyy?i|chey+andi|chese?y+i?|kottu|pettu|pettandi|ivvu)";
    const INDIC = new RegExp(`\\b(?:kholo|khol\\s+do|chalao|chala\\s+do|bajao|baja\\s+do|bhejo|bhej\\s+do|teruvu|terichi|pampu|pampinchu|aapu|aapey|venakki|kindaki|kindiki|paiki|mundhuki|agl[aei]|pichl[aei]`
        + `|(?:band|chalu|scroll|swipe|open|call|phone|message|play|tap|click|on|off|start|stop|next|back|mute|pause|like|share|close|screenshot|download|install|search|order|book|neeche|upar|aage|peeche|wapas)\\s+(?:${DO}|jao|chalo))\\b`
        + "|(?:खोल|चला[ओ\\s]|बजा[ओ\\s]|भेज|बंद|चालू|स्क्रॉल|स्वाइप|कॉल|फ़?ोन\\s+कर|मैसेज|ओपन|प्ले|नीचे|ऊपर|अगल|पिछल|वापस|दबाओ|ఓపెన్|తెరువు|తెరవ|పంపు|పంపించ|స్క్రోల్|స్వైప్|కాల్|ప్లే|ఆపు|ఆన్|ఆఫ్|కిందకి|పైకి|తర్వాత|వెనక్కి|ముందుకి|నొక్కు|మెసేజ్)", "iu");
    // "how do I scroll", "what does swipe mean", "tell me about": a question for the AI.
    const QUESTION = /^(?:how|why|what|which|who|when|where|explain|tell\s+me\s+(?:about|how|why|what)|write|give\s+me)\b/i;

    const words = (text) => String(text || "").trim().replace(LEAD, "").replace(/[\s.!?]+$/, "");

    /**
     * What the user wants from the phone: { kind, text }, or null for ordinary chat. kind = "gesture", "reach" (calls and messages),
     * "act" or "past" ("did you open it?"). before = the messages before this one: "again" and "do it" mean the last thing asked.
     */
    function asks(text, before = []) {
        const t = words(text), all = String(text || "").trim();
        if (!t || all.length > 300) return null;
        const kind = all.split(/\s+/).length <= 14 && PAST.test(all) ? "past" : QUESTION.test(t) ? "" : GESTURE.test(t) ? "gesture" : REACH.test(t) ? "reach"
            : ACT.test(t) || (MAYBE.test(t) && ON_PHONE.test(t)) || INDIC.test(t) ? "act" : "";
        if (kind) return { kind, text: t };
        if (!FOLLOW_ON.test(all)) return null;
        const last = before.map((m) => m.type).lastIndexOf("user");
        return last < 0 ? null : asks(before[last].text, before.slice(0, last));
    }

    // ---------- does the AI's reply say that something was, is being or will be done on the phone? ----------
    const DID = "opened|launched|closed|tapped|clicked|pressed|scrolled|swiped|moved|switched|changed|skipped|paused|resumed|played|muted|unmuted|locked|unlocked|restarted|installed|uninstalled|removed|deleted|cleared|enabled|disabled|connected|disconnected|increased|decreased|raised|lowered|reduced|called|dial+ed|messaged|texted|replied|forwarded|shared|emailed|posted|liked|subscribed|followed|searched|ordered|booked|added|downloaded|saved|captured|recorded|scheduled|selected|navigated|refreshed|completed|finished|started|stopped|turned|sent|found\\s+and\\s+opened";
    const DOING = "opening|launching|closing|tapping|clicking|pressing|scrolling|swiping|moving|switching|changing|skipping|pausing|resuming|playing|muting|unmuting|locking|unlocking|restarting|installing|uninstalling|removing|deleting|clearing|enabling|disabling|connecting|disconnecting|increasing|decreasing|raising|lowering|reducing|calling|dial+ing|ringing|messaging|texting|replying|forwarding|sharing|posting|liking|subscribing|following|searching|ordering|booking|adding|downloading|saving|capturing|recording|scheduling|selecting|navigating|refreshing|starting|stopping|turning|sending|setting|taking|going|bringing";
    const WILL = "open|launch|close|tap|click|press|scroll|swipe|move|switch|skip|pause|resume|play|mute|unmute|turn|set|lock|install|call|dial|send|message|text|forward|take\\s+(?:you|a|the)|do\\s+(?:it|that|this)|go\\s+(?:back|to|down|up)|get\\s+(?:that|it)\\s+done";
    const SOON = "(?:(?:just|already|now|also|successfully|quickly|(?:gone|went|go)\\s+ahead\\s+and)\\s+)*";
    const START = "(?:^|[.!?…:\\n]\\s*)[^\\p{L}\\p{N}]*(?:(?:ok(?:ay)?|sure(?:\\s+thing)?|done|alright|all\\s+right|got\\s+it|yes|yep|of\\s+course|great|perfect|absolutely|certainly|right\\s+away|no\\s+problem|haan|boss)[,!.\\s—–-]+){0,3}";
    const CLAIMS = [
        new RegExp(`\\bI(?:['’]ve|\\s+have|\\s+did)?\\s+${SOON}(?:${DID}|set|put|took|taken|did\\s+(?:it|that)|done\\s+(?:it|that)|gone|went\\s+(?:back|to)|brought|rang)\\b`, "iu"), // "I've just scrolled down"
        new RegExp(`\\bI(?:['’]m|\\s+am)\\s+${SOON}(?:${DOING})\\b(?!\\s+to\\s+(?!open|launch|close|tap|scroll|swipe|play|call|send|turn|set))`, "iu"), // "I'm opening YouTube"
        new RegExp(`\\b(?:I(?:['’]ll|\\s+will)|let\\s+me|I['’]m\\s+going\\s+to)\\s+${SOON}(?:${WILL})\\b`, "iu"),
        new RegExp(`${START}(?:now\\s+)?(?:${DID}|${DOING})\\b(?!(?:\\s+[^\\s.!?]+){0,4}?\\s+(?:is|are|can|could|would|means|requires?|needs?|helps?|might|may|should|depends|shows?|lets|takes|opens|moves|brings|gives|works|makes)\\b)`, "iu"), // "Opening YouTube…", "Scrolled down!"
        new RegExp(`${START}(?:it['’]s\\s+|all\\s+)?(?:done|all\\s+set|there\\s+you\\s+go|here['’]s\\s+the\\s+(?:next|previous)\\s+(?:reel|video|short|song|one))\\s*(?:[.!,:—–✅👍🎉-]|$)`, "iu"),
        /(?:\b(?:is|are|has\s+been|have\s+been|was|were)|['’]s)\s+(?:(?:now|just|already|successfully|currently)\s+)*(?:open(?:ed)?|launched|closed|playing|paused|muted|unmuted|sent|delivered|on\s+its\s+way|set\s+(?:for|to)|scheduled|scrolled|ringing|(?:turned|switched)\s+(?:on|off)|on\s+now|off\s+now|locked|downloaded|installed|placed|booked)\b/i, // "The message has been sent"
        /\b(?:khol|kar|bhej|chala|laga|badal|baja|daba|hata|mita|band\s+kar|scroll\s+kar)\s*(?:diya|diye|di|raha|rahi|chuka|chuki)\b|\bho\s+(?:gaya|gayi|chuka)\b/i,
        /(?:खोल|कर|भेज|चला|लगा|बदल|बजा|दबा|हटा|मिटा)\s*(?:दिया|दी|दिए|रहा|रही|चुका|चुकी)|हो\s*(?:गया|गई|चुका)/u,
        /\b\w*(?:ch[ei]s[ae]+nu|chesestunnanu|chest?unnanu|chesa|pampa+nu|pampincha+nu|tericha+nu|petta+nu|marcha+nu|ay+indi|ayipoyindi)\b/i,
        /చేశాను|చేసాను|చేశా|చేసేశాను|చేస్తున్నాను|పంపాను|పంపించాను|తెరిచాను|పెట్టాను|మార్చాను|అయింది|అయ్యింది|అయిపోయింది/u
    ];
    const DENIES = /\b(?:I|we)\s*(?:can(?:['’]?t|\s?not)|(?:am|['’]m)\s+(?:not\s+able|unable|only\s+able)|(?:don['’]?t|do\s+not)\s+have|couldn['’]?t|could\s+not|didn['’]?t|did\s+not|haven['’]?t|have\s+not)\b|\bnothing\s+was\s+(?:done|sent|opened|changed)\b|नहीं\s+(?:कर\s+)?सकत|లేను/iu;
    const NOTE = "[Note from the app, not typed by me: ";

    const claims = (reply) => { const r = String(reply || ""); return r.includes(NOTE.slice(0, 18)) || (!DENIES.test(r) && CLAIMS.some((c) => c.test(r))); };

    // ---------- what to say instead ----------
    const canRun = (bridge) => Boolean(bridge && typeof bridge.runCommand === "function");

    /** The app's own answer to a command, or "". */
    function run(bridge, command) {
        try { const r = JSON.parse(String(bridge.runCommand(command) || "{}")); return r.handled === true ? String(r.say || "").trim() : ""; }
        catch (error) { console.warn("Phone command bridge failed:", error && error.message); return ""; }
    }

    /**
     * The true answer when the AI's reply claims something on the phone, else null. ask = what asks() found.
     * doIt: the job for the "Do it on my phone" button, when the app can try it on the screen.
     */
    function honest(ask, reply, bridge = root.JarvisNative) {
        if (!ask || !claims(reply)) return null;
        const say = `“Hey Jarvis” and “${ask.text.replace(/["“”]/g, "").slice(0, 80)}”`;
        if (!canRun(bridge)) return { text: `This page can’t do anything on a phone, so nothing was done. ${ask.kind === "past" ? "" : `In the KALKI Android app, say ${say}.`}`.trim() };
        if (ask.kind === "past") {
            const record = run(bridge, "what did you do last time");
            return { text: record ? `This is the last job I have a record of. ${record}` : "I have no record of doing that on your phone." };
        }
        if (ask.kind === "gesture") return { text: `I can’t scroll, tap or swipe from this chat, so nothing happened on your phone. Open the app, then say ${say}.` };
        if (ask.kind === "reach") return { text: `I can’t call or send anything from this chat, so nothing was sent and nobody was called. Say ${say}.` };
        return { text: `I can’t do that from this chat, so nothing was done on your phone. Say ${say}, or let me do it on the screen now.`, doIt: `agent: ${ask.text}` };
    }

    // ---------- what the AI is told ----------
    /** Part of the AI's instructions. */
    const rules = (bridge = root.JarvisNative) => "You only write text in this chat. You can't open apps, tap, scroll, play, call, message, send, set or change anything on the phone, and you can't see its screen. "
        + "Never say or hint that you did, are doing or will do any of that. What the app itself did is in the notes from the app; only that may be called done. When asked for something on the phone, say in one short sentence that you can't do it from this chat, and that the user can "
        + (canRun(bridge) ? "say \"Hey Jarvis\" and the same words, or type \"agent:\" and the job." : "say \"Hey Jarvis\" and the same words in the KALKI Android app.");

    /**
     * The last messages as the AI gets them. What the app answered or did is a note from the app, so the AI doesn't take it for
     * its own doing; what a screen job told the user stays on the phone. Replies saved before this was marked that claim a
     * phone action are left out.
     */
    function contents(memory, last = 20) {
        return memory.filter((m) => (m.type === "user" || m.type === "ai") && m.sender !== "SYSTEM").slice(-last).map((m) => {
            const turn = (role, text) => ({ role, parts: [{ text }] });
            if (m.type === "user") return turn("user", m.text);
            if (m.from === "job") return turn("user", `${NOTE}a job on the phone's screen ended, and it told me how it went.]`);
            if (m.from === "app") return turn("user", `${NOTE}it answered "${m.text}"]`);
            return turn("model", !m.from && claims(m.text) ? "I can't do that from this chat." : m.text);
        });
    }

    const api = { asks, claims, honest, contents, rules, run };
    if (typeof module === "object" && module.exports) module.exports = api;
    else root.KalkiPhone = api;
})(typeof window !== "undefined" ? window : globalThis);
