// How KALKI reads a typed or spoken command: which skill or everyday tool it asks for, Telugu-English normalising,
// and the many ways people phrase "send a WhatsApp message". Plain functions with no page access.
// Works in the browser (window.KalkiRouter) and in Node for the tests (module.exports).
(function (root) {
    "use strict";

    // Skill router: no background actions. A skill runs only after an explicit command.
    const SKILL_REGISTRY = {
        whatsapp: { name: "WhatsApp", keywords: /\b(whatsapp|message|reply|chat)\b/i },
        youtube: { name: "YouTube", keywords: /\b(youtube|video)\b/i },
        search: { name: "Web Search", keywords: /\b(search|google|web|news|weather)\b/i },
        email: { name: "Email", keywords: /\b(email|mail|gmail|outlook)\b/i },
        calendar: { name: "Calendar", keywords: /\b(calendar|schedule|meeting|event)\b/i },
        tasks: { name: "Tasks and Reminders", keywords: /\b(task|reminder|todo)\b/i },
        drive: { name: "Cloud Files", keywords: /\b(drive|file|folder|upload|download)\b/i },
        documents: { name: "Documents", keywords: /\b(pdf|word|docx|excel|xlsx|spreadsheet|powerpoint|pptx)\b/i },
        travel: { name: "Travel", keywords: /\b(flight|hotel|travel|trip)\b/i },
        places: { name: "Places and Restaurants", keywords: /\b(restaurant|place|shop|directions)\b/i },
        prices: { name: "Price Comparison", keywords: /\b(price|cost|cheap|compare|buy)\b/i },
        media: { name: "Image and Media", keywords: /\b(image|photo|picture|edit)\b/i },
        automation: { name: "Multi-step Automation", keywords: /\b(automate|automation|workflow)\b/i },
        memory: { name: "Personal Memory", keywords: /\b(remember|memory|save this)\b/i }
    };

    function detectSkill(text) {
        if (isNoteCommand(text)) return null; // "note buy milk" is a note, not a price lookup ("buy")
        return Object.entries(SKILL_REGISTRY)
            .find(([, skill]) => skill.keywords.test(text))?.[0] || null;
    }
    function normalizeVoiceStopPhrase(text) {
        return String(text || "").normalize("NFC").toLowerCase()
            .replace(/^\s*(?:kalki|కల్కి)[,\s]*/i, "")
            .replace(/[.,!?;:…]+/g, " ")
            .replace(/\s+/g, " ").trim()
            .replace(/\s+(?:please|now)$/i, "").trim();
    }
    // "note buy milk", "note: buy milk", "take a note buy milk", "notes: call the bank". The page has no notes of its own,
    // so these go on to the normal flow (the AI, or the "add an AI key" answer) instead of a shopping search.
    const NOTE_COMMAND = /^\s*(?:(?:hey|ok|okay)\s+)?(?:(?:jarvis|kalki)[,\s]+)?(?:please\s+)?(?:(?:take|make|add|write|save|create)\s+(?:a\s+|this\s+)?note(?:\s+down)?\b|note(?:\s+down)?\s+(?!\d+\b)\S|notes?\s*:)/i; // "note 13 pro price" is a phone
    function isNoteCommand(text) { return NOTE_COMMAND.test(String(text || "")); }

    // Links that work with no AI key and no server: "navigate to MG Road" / "directions to Charminar" open Google Maps
    // directions, "play Believer on Spotify" opens Spotify's search. Only a command that starts this way, so chat such as
    // "how do I navigate to a folder", "way to go", "directions for use" or "take me for a walk" stays chat. Returns { kind, target, url, label, message } or null.
    const LEAD = "^\\s*(?:(?:hey|ok|okay)\\s+)?(?:(?:jarvis|kalki)[,\\s]+)?(?:please\\s+)?(?:(?:can|could|will)\\s+you\\s+)?";
    const MAPS_COMMAND = new RegExp(`${LEAD}(?:navigate|take\\s+me|(?:(?:show|give|get)\\s+(?:me\\s+)?)?(?:the\\s+)?(?:directions|route)|(?:show|tell)\\s+me\\s+the\\s+way)\\s+to\\s+(.+)$`, "i");
    const SPOTIFY_COMMAND = new RegExp(`${LEAD}(?:play|search(?:\\s+for)?|find)\\s+(.+?)\\s+(?:on|in|using|from)\\s+spotify$|${LEAD}search\\s+spotify\\s+for\\s+(.+)$`, "i");
    const TIDY_TARGET = (t) => String(t || "").replace(/[\s.!?]+$/, "").replace(/\s+(?:please|now)$/i, "")
        .replace(/\s+(?:on|in|using|with|via)\s+(?:google\s+)?maps?$/i, "").replace(/\s+/g, " ").trim();
    function quickLink(text) {
        const t = String(text || "").trim().replace(/[.!?]+$/, "");
        if (!t || t.length > 120 || isNoteCommand(t)) return null;
        let m = t.match(MAPS_COMMAND);
        if (m) {
            const target = TIDY_TARGET(m[1]);
            if (!target || /^(?:me|here|there|it|this|that)$/i.test(target)) return null;
            return { kind: "maps", target, label: "Open Google Maps", url: `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(target)}`,
                message: `Opening directions to ${target} in Google Maps.` };
        }
        m = t.match(SPOTIFY_COMMAND);
        const target = m ? TIDY_TARGET(m[1] || m[2]) : "";
        if (!target) return null;
        return { kind: "spotify", target, label: "Open Spotify", url: `https://open.spotify.com/search/${encodeURIComponent(target)}`,
            message: `Opening Spotify search for "${target}". Tap the song to play it.` };
    }

    // Each tool answers only a clear ask, so ordinary questions ("how much time does it take to boil an egg",
    // "tell me a funny story") go to the AI. Same rules as backend/everyday-tools.js (tests check they agree).
    const CURRENCY_WORDS = { dollar: "USD", dollars: "USD", usd: "USD", buck: "USD", bucks: "USD", rupee: "INR", rupees: "INR", rs: "INR", inr: "INR", euro: "EUR", euros: "EUR",
        pound: "GBP", pounds: "GBP", sterling: "GBP", dirham: "AED", dirhams: "AED", yen: "JPY", yuan: "CNY", renminbi: "CNY", riyal: "SAR", riyals: "SAR", ringgit: "MYR",
        "singapore dollar": "SGD", "singapore dollars": "SGD", "australian dollar": "AUD", "australian dollars": "AUD", "canadian dollar": "CAD", "canadian dollars": "CAD" };
    const ISO_CODES = new Set("USD INR EUR GBP AED JPY CNY SAR MYR SGD AUD CAD CHF NZD HKD KRW THB IDR PHP ZAR BRL MXN SEK NOK DKK PLN CZK HUF RON BGN TRY ILS ISK QAR OMR KWD BHD PKR BDT LKR NPR".split(" "));
    const CURRENCY_TERM = "(?:(?:singapore|australian|canadian)\\s+dollars?|dollars?|bucks?|rupees?|rs\\.?|euros?|pounds?|sterling|dirhams?|yen|yuan|renminbi|riyals?|ringgit|[a-z]{3})";
    const CURRENCY_PAIR = new RegExp(`(\\d[\\d,]*(?:\\.\\d+)?)\\s*(${CURRENCY_TERM})\\s+(?:to|in|into|=)\\s+(${CURRENCY_TERM})\\b`, "i");
    function currencyCode(word) { const w = String(word).toLowerCase().replace(/\.$/, "").replace(/\s+/g, " "); return CURRENCY_WORDS[w] || (ISO_CODES.has(w.toUpperCase()) ? w.toUpperCase() : null); }
    function parseCurrency(text) {
        const m = String(text).match(CURRENCY_PAIR); if (!m) return null;
        const amount = Number(m[1].replace(/,/g, "")), from = currencyCode(m[2]), to = currencyCode(m[3]);
        return from && to && Number.isFinite(amount) && amount > 0 && amount < 1e12 ? { amount, from, to } : null;
    }
    const EVERYDAY_RULES = [
        ["time", /\bwhat\s+time\s+is\s+it\b|\bwhat(?:'s|\s+is)\s+(?:the\s+)?(?:current\s+|local\s+)?time\b(?!\s+(?:difference|zone|complexity|travel))|\b(?:current|local)\s+time\b|^\s*(?:(?:the|tell\s+me\s+the)\s+)?time(?:\s+(?:now|right\s+now|please|(?:in|at)\s+[a-z][a-z .'-]*))?\s*[?.!]*$|\btell\s+(?:me\s+)?the\s+time\b|\btime\s+(?:is\s+it\s+)?now\b|\bsamayam\b|సమయం|\btime\s+ent(?:h)?a\b|\bkitne\s+baje\b|టైం\s*ఎంత|టైమ్\s*ఎంత|कितने\s*बजे/i],
        ["weather", /\b(?:weather|varsham|mausam|vathavaranam|vatavaranam)\b|వాతావరణం|मौसम|\btemperature\s+(?:in|at|outside|today|now|right\s+now)\b|\b(?:current|today'?s|outside)\s+temperature\b/i],
        ["timer", /\b(timer|alarm|countdown)\b/i],
        ["dice", /\b(?:roll|throw)\s+(?:a\s+|the\s+|two\s+|2\s+)?(?:dice|die)\b|\bdice\s+roll\b|^\s*(?:roll\s+)?dice\s*[?.!]*$|\b(?:flip|toss)\s+(?:a\s+|the\s+)?coin\b|\bcoin\s+(?:flip|toss)\b|\bheads\s+or\s+tails\b|నాణెం/i],
        ["joke", /\b(?:tell|give|say|crack|share)\s+(?:me\s+|us\s+)?(?:a\s+|another\s+|one\s+more\s+|some\s+)?(?:funny\s+|good\s+|short\s+|silly\s+)?jokes?\b|\bjoke\s+(?:please|cheppu)\b|^\s*(?:any\s+|a\s+)?jokes?\s*(?:please)?\s*[?.!]*$|\bmake\s+me\s+laugh\b/i],
        ["motivation", /\b(?:motivate|inspire)\s+me\b|\b(?:give|tell|share|send)\s+(?:me\s+)?(?:a\s+|some\s+)?(?:motivation(?:al)?|inspiration(?:al)?|inspiring)(?:\s+(?:quotes?|lines?|thoughts?|words?))?\b|\b(?:motivational|inspirational)\s+quotes?\b|\bquote\s+of\s+the\s+day\b|^\s*(?:some\s+)?motivation\s*(?:please)?\s*[?.!]*$/i],
        ["techNews", /\b(tech news|technology news|ai news)\b/i],
        ["translate", /\b(translate|translation|telugu lo)\b/i],
        ["currency", new RegExp(`\\bexchange\\s+rates?\\b|\\bcurrency\\s+(?:rate|converter|conversion)\\b|${CURRENCY_PAIR.source}`, "i")],
        ["meaning", /\b(meaning|define|dictionary)\b/i],
        ["password", /\b(?:generate|create|make|give|suggest)\b.*\bpassword\b|\b(?:strong|random|secure)\s+password\b|\bpassword\s+generator\b/i],
        ["wikipedia", /\b(wikipedia|wiki)\b/i],
        ["openYouTube", /\b(open|launch)\s+(youtube|yt)\b/i],
        ["openGoogle", /\b(open|launch)\s+(google)\b/i],
        ["youtubeSearch", /\byoutube\b.*\b(song|search|play)\b|\b(play|search)\b.*\b(on|in)\s+youtube\b/i],
        ["bitcoin", /\b(bitcoin|btc)\b/i]
    ];
    function detectEverydayTool(text) {
        const hit = EVERYDAY_RULES.find(([tool, rule]) => rule.test(text) && (tool !== "currency" || /exchange\s+rate|currency/i.test(text) || parseCurrency(text)));
        return hit ? hit[0] : null;
    }

    // Normalize common English–Telugu (and Telugu transliteration) phrases before routing.
    function normalizeCommand(text) {
        return text.trim()
            .replace(/\b(chey|cheyyi|cheyyandi|kavali)\b/gi, "do")
            .replace(/\b(teruvu|open\s+chey|open\s+cheyyi)\b/gi, "open")
            .replace(/\b(pampu|pampinch(u|andi)?|send\s+chey)\b/gi, "send")
            .replace(/\b(cheppu|chepp(u|andi)?|teliyajey)\b/gi, "tell me")
            .replace(/\b(latest)\s+AI\s+(news|vishayalu)\b/gi, "search latest AI news")
            .replace(/(\d[\d,]*(?:\.\d+)?\s*[a-z]+)\s+(?:kitne|kitna|enni|entha)\s+(?:rupaye|rupaiye|rupees?|rupayalu)\b/gi, "$1 to rupees") // "100 dollar kitne rupaye"
            .replace(/\s+/g, " ").trim();
    }

    function isExplicitAction(text) {
        return /\b(open|launch|start|send|reply|message|tell|search|find|create|add|schedule|show|read|check|do)\b/i.test(text)
            || /చెప్పు|పంపు|చూడు|వెతుకు|తెరువు|చేయి|చెయ్/i.test(text);
    }

    // Same verb list as the backend (backend/everyday-tools.js explicit()), so tool
    // buttons like "Give me motivation" or "Roll a dice" reach the backend.
    const QUERY_TOOLS = new Set(["time", "weather", "currency", "meaning", "wikipedia", "bitcoin", "techNews", "translate"]);
    const TIMER_LENGTH = /\b\d+(?:\.\d+)?\s*(?:seconds?|secs?|minutes?|mins?|hours?|hrs?)\b/i;
    function isExplicitToolRequest(text, tool) {
        // Short lookups like "weather in Hyderabad" are clear enough on their own.
        if (QUERY_TOOLS.has(tool) && String(text).trim().split(/\s+/).length <= 6) return true;
        // "set a timer for 5 minutes", "timer for 2 minutes": a timer with a length is clear on its own.
        if (tool === "timer" && TIMER_LENGTH.test(text)) return true;
        return /\b(show|tell|give|check|search|find|open|start|roll|flip|toss|translate|convert|define|meaning|generate|play|launch|look|what|how|motivate|inspire)\b|చెప్పు|చూడు|తెరువు|చేయి|వెతుకు|పంపు/i.test(text);
    }

    // "send WhatsApp to Ravi saying hello", "open whatsapp sending hello ravi", ...
    // -> opens the chat with the message already typed. The user taps Send in
    // WhatsApp; Jarvis never sends by itself. Returns candidate {to, message}
    // pairs, best guess first (the Android app checks which name is a contact).
    // A separator between who and what: "saying", "that", "with message", or a colon ("to ravi: running late").
    const WA_SEP = "(?:\\s+(?:saying|that says|says|that|with message|message)\\b|\\s*:(?=\\s|$))";
    // Not a contact's name: a question or helper word first ("is", "why", "can"...), or WhatsApp itself.
    const NOT_A_NAME = /^(?:is|are|was|were|am|do|does|did|why|what|how|when|where|who|which|can|could|will|would|should|shall|has|have|had|may|might|must)\b|whats?\s?app/i;
    // When the person named who but not what: nothing is opened or sent yet.
    const askWhatToSay = (to) => `What should I say to ${to}? For example: "send WhatsApp to ${to} saying I am on the way". Nothing was sent.`;
    function parseWhatsAppDraft(command) {
        let c = String(command).replace(/^(?:hey\s+)?(?:kalki|jarvis)[,\s]+/i, "").replace(/[.!]+$/, "").replace(/\s+/g, " ").trim();
        if (!/\bwhats?\s?app\b/i.test(c)) return null;
        let m = c.match(new RegExp(`^(?:please\\s+)?(?:send\\s+(?:a\\s+)?)?whats?\\s?app(?:\\s+(?:message|msg))?\\s+to\\s+(.+?)${WA_SEP}\\s*(.+)$`, "i"))
            || c.match(new RegExp(`^(?:please\\s+)?(?:send\\s+(?:a\\s+)?)?(?:message|msg|text|tell)\\s+(?:to\\s+)?(.+?)\\s+(?:on|via|in)\\s+whats?\\s?app(?:${WA_SEP})?\\s*(.+)$`, "i"));
        if (m) return [{ to: m[1].trim(), message: m[2].trim() }];
        m = c.match(/^(?:please\s+)?send\s+(.+?)\s+to\s+(.+?)\s+on\s+whats?app$/i);
        if (m) return [{ to: m[2].trim(), message: m[1].trim() }];
        // Looser phrasing: drop "open whatsapp (and)" / "on whatsapp", then a send verb.
        c = c.replace(/^(?:please\s+)?(?:open|launch|start)\s+(?:the\s+)?whats?\s?app\s*(?:and\s+|then\s+|,\s*)?/i, "")
            .replace(/\s+(?:on|in|via|through|using)\s+whats?\s?app\b/gi, "")
            .replace(/^whats?\s?app\s+/i, "").trim();
        const verb = c.match(/^(send(?:ing)?|message|msg|text|tell|say)\s+(?:(?:a\s+)?(?:whats?\s?app\s+)?(?:message|msg)\s+)?(.+)$/i);
        if (!verb) {
            // "whatsapp ravi saying hello": a short name or number, a separator, then the words.
            // The name is a number or at most two words that don't open a question ("is whatsapp working that is weird").
            m = c.match(new RegExp(`^(?:to\\s+)?(\\+?\\d[\\d\\s-]{5,}\\d|\\S+(?:\\s+\\S+)?)${WA_SEP}\\s*(.+)$`, "i"));
            return m && !NOT_A_NAME.test(m[1]) ? [{ to: m[1].trim(), message: m[2].trim() }] : null;
        }
        const tellFirst = /^(tell|message|msg|text)/i.test(verb[1]);
        let body = verb[2].replace(/^(?:a\s+)?(?:whats?\s?app\b\s*)?(?:(?:message|msg)\b\s*)?/i, "").trim();
        if (!body) return null;
        m = body.match(new RegExp(`^(?:to\\s+)?(.+?)${WA_SEP}\\s*(.+)$`, "i"));
        if (m) return [{ to: m[1].trim(), message: m[2].trim() }];
        m = body.match(/^(.+?)\s+to\s+(\S+(?:\s+\S+)?)$/i);
        if (m) return [{ to: m[2].trim(), message: m[1].trim() }].concat(m[2].includes(" ") ? [{ to: m[2].split(" ")[0], message: m[1].trim() }] : []);
        const phone = body.match(/\+?\d[\d\s-]{8,}\d/);
        if (phone) { // "send whatsapp to 9876543210" alone: the chat, and the page asks what to say
            const message = body.replace(phone[0], " ").replace(/\s+/g, " ").replace(/^to\s+/i, "").trim();
            return [{ to: phone[0].trim(), message }];
        }
        m = body.match(/^to\s+(\S+)\s+(.+)$/i);
        if (m) return [{ to: m[1], message: m[2].trim() }];
        m = body.match(/^to\s+(\S+)$/i); // "send whatsapp to ravi": who, but not what yet
        if (m && !NOT_A_NAME.test(m[1])) return [{ to: m[1].trim(), message: "" }];
        const words = body.split(" ");
        if (words.length < 2) return null;
        const last = { to: words[words.length - 1], message: words.slice(0, -1).join(" ") };
        const first = { to: words[0], message: words.slice(1).join(" ") };
        return tellFirst ? [first, last] : [last, first];
    }

    // "whatsapp to ravi at 5:30 saying hi": the time lands in the name. It is cut out of `to` and kept as `scheduled`,
    // so the page never sends "hi" now. Scheduling is done by voice in the app (WhatsAppSender), not by typing.
    // A clock time never stops inside "5:30" (the colon is not a "who: what" separator there).
    const CLOCK = "\\d{1,2}(?:[:.]\\d{2})?(?![:.]?\\d)(?:\\s*(?:am|pm|a\\.m\\.?|p\\.m\\.?))?";
    const SCHEDULE_WORDS = `(?:at\\s+${CLOCK}|at\\s+(?:noon|midnight)|(?:day\\s+after\\s+)?tomorrow|tonight|today|this\\s+(?:morning|afternoon|evening)`
        + "|in\\s+(?:\\d+|an?|one|two|three|five|ten|half\\s+an?)\\s+(?:minutes?|mins?|hours?|hrs?|seconds?|secs?)|every\\s+\\w+|on\\s+(?:mon|tues|wednes|thurs|fri|satur|sun)day)";
    const SCHEDULE_PHRASE = `${SCHEDULE_WORDS}(?:\\s+at\\s+${CLOCK})?`;
    const SCHEDULE_IN_NAME = new RegExp(`(?:^|\\s+)(${SCHEDULE_WORDS}\\b.*)$`, "i");
    const SCHEDULE_FIRST = new RegExp(`^(${SCHEDULE_PHRASE})(?:\\s+(?:saying|that says|says|that|with message)\\s+|\\s*:\\s+|$)(.*)$`, "i");
    // "whatsapp ravi at 5 saying hi": too many words for a name, so the time before "saying" is taken out first.
    const SCHEDULE_BEFORE_WORDS = new RegExp(`\\s+(${SCHEDULE_PHRASE})(?=\\s+(?:saying|that says|says|with message)\\b|\\s*:\\s)`, "i");
    function parseWhatsAppSend(command) {
        const found = parseWhatsAppDraft(command);
        if (!found) {
            const loose = String(command).match(SCHEDULE_BEFORE_WORDS);
            const rest = loose && parseWhatsAppDraft(String(command).replace(loose[0], ""));
            return rest ? rest.map((c) => ({ to: c.to, message: c.message, scheduled: loose[1].trim() })) : null;
        }
        return found.map((c) => {
            const first = String(c.message).match(SCHEDULE_FIRST); // "message ravi on whatsapp tonight saying hi"
            if (first) return { to: String(c.to).trim(), message: first[2].trim(), scheduled: first[1].trim() };
            const m = String(c.to).match(SCHEDULE_IN_NAME);
            if (!m) return c;
            return { to: String(c.to).slice(0, m.index).trim(), message: c.message, scheduled: m[1].trim() };
        });
    }
    /** What the page says for a typed WhatsApp message with a time: nothing is opened or sent now. */
    function scheduleHint(draft, inApp) {
        const example = `'Hey Jarvis, ${draft.scheduled} send ${draft.message || "hi"} to ${draft.to || "Ravi"}'`;
        return `To schedule a message, say it to Jarvis by voice, e.g. ${example}.${inApp ? "" : " Voice scheduling works in the KALKI Android app."} Nothing was sent.`;
    }

    // Typed phone actions ("call amma", "open camera", "battery", "turn on torch", "volume up") are done by the Android app
    // (JarvisNative.runCommand) instead of going to the AI. Only short texts that look like one are passed to it, so
    // ordinary chat never leaves the page, and WhatsApp stays with the page's own draft flow above.
    // "call"/"dial"/"open"/"launch" must come first ("how do I call a function" is chat); device words can be anywhere.
    const PHONE_VERB_FIRST = /^(?:(?:hey|ok|okay)\s+)?(?:(?:jarvis|kalki)[,\s]+)?(?:please\s+)?(?:(?:can|could|will)\s+you\s+)?(?:call|dial|ring|open|launch)\b/i;
    const PHONE_DEVICE_WORD = /\b(?:battery|torch|flash\s?light|alarms?|timers?|volume)\b/i;
    const NOT_PHONE_ACTION = /\bwhats?\s?app\b|\b(?:how\s+(?:do|does|to|can)|why|explain|meaning|invent(?:ed|or)?|what\s+is\s+an?)\b/i;
    // "Call of Duty tips", "call stack overflow", "ring a bell": chat about a call, not a call. The app also refuses
    // anything that is not a phone number or a contact's whole name, so this only keeps obvious chat on the page.
    const CHAT_ABOUT_CALLS = /^(?:call|dial|ring)\s+(?:of\b|stacks?\b|a\s+bell\b|centers?\b|centres?\b|graphs?\b|logs?\b)|\b(?:tips|tricks|guide|tutorial|overflow)\b/i;
    // "play believer on youtube": the app opens YouTube itself and starts the first video. Without the app the server looks it up, as it does for "search cats on youtube".
    const ON_YOUTUBE = /^(?:(?:hey|ok|okay)\s+)?(?:(?:jarvis|kalki)[,\s]+)?(?:please\s+)?(?:(?:can|could|will)\s+you\s+)?(?:play|watch|put\s+on)\s+\S.*\s(?:on|in)\s+(?:you\s?tube|yt)(?:\s+(?:please|now|for\s+me))?[\s.!]*$|^(?:please\s+)?(?:open|launch)\s+(?:you\s?tube|yt)\s+(?:and|then)\s+play\s+\S/i;
    function looksLikePhoneAction(text) {
        const t = String(text || "").trim();
        if (!t || t.length > 100 || t.split(/\s+/).length > 10 || NOT_PHONE_ACTION.test(t) || CHAT_ABOUT_CALLS.test(t)) return false;
        return PHONE_VERB_FIRST.test(t) || PHONE_DEVICE_WORD.test(t);
    }
    // Jobs for the app's screen agent: "agent: open youtube, then tap shorts", "dry run order milk on blinkit", "what did you do
    // last time". The app has the last word (AgentRules.typedGoal, AgentExtras.typed) and leaves the rest to the chat. It would
    // take "agent smith is a film character" or "step by step, how do I cook rice" for a job, so those aren't passed on.
    const TO_JARVIS = /^\s*(?:(?:hey|ok|okay)\s+)?(?:jarvis|kalki)[,\s]+/i;
    const SCREEN_VERB = "(?:open|launch|start|go|tap|click|press|select|choose|pick|type|write|scroll|swipe|search|find|play|pause|add|order|reorder|book|buy|get|track|cancel|return|check|turn|switch|like|subscribe|follow|fill|show|read|close|send|reply|message|set|watch|skip|share|call)";
    const AGENT_JOB = new RegExp(`^(?:please\\s+)?(?:(?:screen\\s+)?agent(?:\\s+mode)?(?:\\s*[:,]\\s*\\S|\\s+(?:(?:and|to|please)\\s+)*${SCREEN_VERB}\\b)|(?:do\\s+(?:it|this)\\s+(?:for\\s+me|on\\s+(?:the\\s+)?screen)|on\\s+(?:the\\s+)?screen|automate)\\s*[:,]\\s*\\S)`, "i");
    const AGENT_ASK = new RegExp("^(?:please\\s+)?(?:(?:do\\s+an?\\s+)?dry\\s+run\\b|what\\s+did\\s+you\\s+do\\s+(?:last\\s+time|just\\s+now|in\\s+(?:the|your)\\s+last\\s+job)|(?:now\\s+)?do\\s+it\\s+for\\s+real"
        + "|what\\s+(?:do|does|will)\\s+(?:you|jarvis|kalki|the\\s+agent)\\s+(?:send|share|upload)\\b|what\\s+leaves\\s+(?:my|the)\\s+phone|which\\s+apps\\s+(?:are\\s+(?:excluded|blocked|private)|can't\\s+you\\s+use))"
        + "|^(?=.*\\b(?:agent|screen|jobs?|tasks?|ai|api)\\b).*\\b(?:history|usage|last|again|privacy\\s+settings|today)\\b", "i");
    // "open youtube then tap shorts then scroll down": an app is opened, and something is done in it.
    const SEVERAL_STEPS = /^(?:please\s+)?(?:open|launch|go\s+to)\s+\S.*?(?:,|\band\b|\bthen\b|\bafter\s+that\b).*?\b(?:tap|click|press|select|choose|pick|type|scroll|swipe|fill|like|subscribe|follow|add\s+to\s+cart)\b/i;
    // "order milk on blinkit", "track my amazon order"
    const SHOP_APP = /\b(?:uber|ola|rapido|blinkit|zepto|swiggy|instamart|zomato|big\s?basket|amazon|flipkart|jiomart|dmart|myntra|meesho|book\s?my\s?show|redbus|irctc|make\s?my\s?trip|domino'?s|pizza\s+hut|kfc|mcdonalds|nykaa|ajio)\b/i;
    const SHOP_JOB = /^(?:please\s+|can\s+you\s+)?(?:i\s+(?:want|need|would\s+like)(?:\s+to)?\s+|help\s+me\s+(?:to\s+)?)?(?:order|reorder|book|buy|get\s+me|add|put|track|cancel|return|check|find\s+(?:me|the\s+cheapest)|where(?:'s|\s+is)\s+my|an?\s+(?:cab|taxi|auto|ride|bike))\b|\b(?:mangwao|mangao|mangwa\s+do|kharido|order\s+(?:karo|kar\s*do|chey\w*)|book\s+(?:karo|kar\s*do|chey\w*))\b/i;
    /** The job for the app's screen agent in a typed text, or "". Plain chat about agents, steps and shops stays here. */
    function screenJob(text) {
        const t = String(text || "").trim().replace(TO_JARVIS, "");
        if (!t || t.length > 300) return "";
        if (AGENT_JOB.test(t)) return t;
        if (/\b(?:how|why|explain|meaning|what\s+is|which\s+is|should\s+i)\b/i.test(t)) return "";
        return (t.length <= 80 && AGENT_ASK.test(t)) || SEVERAL_STEPS.test(t) || (t.length <= 120 && SHOP_APP.test(t) && SHOP_JOB.test(t)) ? t : "";
    }
    /** The app's reply when it did the phone action itself, otherwise "" (old app, not a phone action, or not handled). */
    function tryNativeCommand(text, bridge, hasFile = false) {
        if (hasFile || !bridge || typeof bridge.runCommand !== "function") return "";
        const command = screenJob(text) || (looksLikePhoneAction(text) || ON_YOUTUBE.test(String(text || "").trim()) ? String(text).trim() : "");
        if (!command) return "";
        let result;
        try { result = JSON.parse(String(bridge.runCommand(command) || "{}")); }
        catch (error) { console.warn("Phone command bridge failed; the page handles it:", error && error.message); return ""; }
        if (!result || result.handled !== true) return "";
        return String(result.say || "").trim() || "Done.";
    }

    // "clear history", "can you delete my chat", "history clear karo", "హిస్టరీ క్లియర్ చెయ్యి": the chat on this page is cleared
    // here. The AI can't do that, and said so or pretended to. Another history ("clear my browser history") isn't meant.
    const CHAT_NOUN = "(?:(?:chats?|conversations?)\\s+(?:history|log)|history|chats?|conversations?)";
    const CLEAR_END = "(?:\\s+(?:please|now|completely|fully|karo|kar\\s*d[oe]|karna|cheyy?i|chey|chey+andi|chese?yy?i))*[\\s.!?]*$";
    const CLEAR_CHAT = new RegExp(`${LEAD}(?:i\\s+want\\s+(?:you\\s+)?to\\s+)?(?:clear|delete|erase|wipe|remove|reset)(?:\\s+(?:out|up))?\\s+(?:(?:all|of|my|the|this|that|our|your|full|whole|entire|old|previous)\\s+)*${CHAT_NOUN}(?:\\s+with\\s+you)?${CLEAR_END}`
        + `|${LEAD}(?:(?:my|meri|mera|apni|sari|saari|puri|poori|naa?|motham|all)\\s+)*${CHAT_NOUN}(?:\\s+(?:ko|ni|nu|mott?ham|anni|sab))*\\s+(?:clear|delete|erase|remove|mita(?:\\s*do|o)|hata(?:\\s*do|o)|uda\\s*do|the?eseyy?i|te?eseyy?i|tudich\\w+|cherip\\w+)${CLEAR_END}`, "i");
    const CLEAR_CHAT_SCRIPT = /^\s*(?:\S+\s+){0,2}(?:हिस्ट्री|चैट|बातचीत|హిస్టరీ|హిస్టరీని|చాట్|చాట్‌ని|చాట్‌ను)\s+(?:\S+\s+)?(?:क्लियर|डिलीट|मिटा|मिटाओ|हटा|हटाओ|साफ|क्लीन|క్లియర్|డిలీట్|తీసేయ్|తీసెయ్|తీసేయి|తుడిచేయ్|చెరిపేయ్)(?:\s+\S+){0,2}\s*$/u;
    const CLEAR_NOT = /ना |मत |नहीं|వద్దు|(?:యకు|యొద్దు|యవద్దు)/u; // "చాట్ డిలీట్ చెయ్యకు": don't
    function asksToClear(text) {
        const t = String(text || "").normalize("NFC").trim();
        return t.length <= 80 && (CLEAR_CHAT.test(t) || (CLEAR_CHAT_SCRIPT.test(t) && !CLEAR_NOT.test(t)));
    }

    // Voice mode: a network or busy recognizer would otherwise retry about once a second forever.
    const VOICE_RETRY_LIMIT = 2;
    function voiceErrorKind(code) {
        const c = String(code || "");
        return c === "network" ? "network" : /busy/.test(c) ? "busy" : "";
    }
    /** After `count` network/busy errors in a row, the status to stop with; "" means keep listening. */
    function voiceStopMessage(code, count) {
        const kind = voiceErrorKind(code);
        if (!kind || count < VOICE_RETRY_LIMIT) return "";
        return kind === "network" ? "No internet: voice needs a connection." : "The phone’s speech recognizer is busy. Close other voice apps, then tap the mic to retry.";
    }

    // Errors shown in the chat: plain English, never a raw "Failed to fetch".
    const OFFLINE = "You’re offline. Check your connection and try again.";
    const NETWORK_FAILURE = /failed to fetch|networkerror|network ?error|load failed|network request failed|err_internet|err_network/i;
    const isNetworkFailure = (error) => NETWORK_FAILURE.test(String((error && error.message) || error || ""));
    function isOffline(env) {
        const nav = (env || (typeof navigator !== "undefined" ? { navigator } : {})).navigator;
        return Boolean(nav && nav.onLine === false);
    }
    /** An AI reply failed: the offline text for network failures, else the error's own message. */
    function aiErrorText(error, env) {
        if (isOffline(env) || isNetworkFailure(error)) return OFFLINE;
        return String((error && error.message) || "").trim() || "The AI reply failed. Please try again.";
    }
    /**
     * A backend command failed. When the server answered with a JSON error message (429, 400, 500...), that message is
     * shown as it is. "Waking up" is only for no answer at all (network failure, timeout) or the host's own 502/503/504
     * page, since the free server sleeps. error.fromServer / error.status are set by the page when a response came back.
     */
    function backendErrorText(error, nothing = "Nothing was executed.", env) {
        const message = String((error && error.message) || "").trim();
        if (error && error.fromServer && message) return message;
        if (isOffline(env)) return `${OFFLINE} ${nothing}`;
        const status = Number(error && error.status) || 0;
        if (!status || status === 502 || status === 503 || status === 504)
            return `Server is not reachable right now (it may be waking up, which can take up to a minute). Please try again. ${nothing}`;
        return `The server had a problem (error ${status}). Please try again. ${nothing}`;
    }

    // Sent with each command so the server answers time, timers and weather for this person: their own time zone, and
    // the app's language setting (Settings) or else the browser's. Teluglish is Latin letters, so it gets English replies.
    function requestContext(prefs, env) {
        const g = env || (typeof window !== "undefined" ? window : globalThis);
        let timeZone = "";
        try { timeZone = String((g.Intl || Intl).DateTimeFormat().resolvedOptions().timeZone || ""); } catch (_) { timeZone = ""; }
        const setting = { english: "en", telugu: "te", teluglish: "en-IN" }[prefs && prefs.language];
        return { timeZone, language: setting || String((g.navigator && g.navigator.language) || "en") };
    }

    const api = { SKILL_REGISTRY, detectSkill, normalizeVoiceStopPhrase, detectEverydayTool, parseCurrency, normalizeCommand, isExplicitAction, isExplicitToolRequest, parseWhatsAppSend, askWhatToSay, requestContext,
        scheduleHint, looksLikePhoneAction, screenJob, isNoteCommand, quickLink, tryNativeCommand, asksToClear, voiceErrorKind, voiceStopMessage, aiErrorText, backendErrorText, isNetworkFailure, OFFLINE };
    if (typeof module === "object" && module.exports) module.exports = api;
    else root.KalkiRouter = api;
})(typeof window !== "undefined" ? window : globalThis);
