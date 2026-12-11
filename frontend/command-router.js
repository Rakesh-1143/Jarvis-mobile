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
    function detectEverydayTool(text) {
        if (/\b(time|what time|samayam)\b/i.test(text)) return "time";
        if (/\b(weather|temperature|varsham)\b/i.test(text)) return "weather";
        if (/\b(timer|countdown|alarm)\b/i.test(text)) return "timer";
        if (/\b(dice|roll|coin|flip|heads?|tails?)\b/i.test(text)) return "dice";
        if (/\b(joke|funny)\b/i.test(text)) return "joke";
        if (/\b(motivat\w*|inspir\w*|quotes?)\b/i.test(text)) return "motivation";
        if (/\b(tech news|ai news)\b/i.test(text)) return "techNews";
        if (/\b(translate|telugu lo)\b/i.test(text)) return "translate";
        if (/\b(currency|convert|exchange rate|rupees?|inr|dollar)\b/i.test(text)) return "currency";
        if (/\b(meaning|define|dictionary)\b/i.test(text)) return "meaning";
        if (/\b(password)\b/i.test(text)) return "password";
        if (/\b(wikipedia|wiki)\b/i.test(text)) return "wikipedia";
        if (/\b(open|launch)\s+(youtube|yt)\b/i.test(text)) return "openYouTube";
        if (/\b(open|launch)\s+google\b/i.test(text)) return "openGoogle";
        if (/\byoutube\b.*\b(song|search|play)\b|\b(play|search)\b.*\b(on|in)\s+youtube\b/i.test(text)) return "youtubeSearch";
        if (/\b(bitcoin|btc)\b/i.test(text)) return "bitcoin";
        return null;
    }

    // Normalize common English–Telugu (and Telugu transliteration) phrases before routing.
    function normalizeCommand(text) {
        return text.trim()
            .replace(/\b(chey|cheyyi|cheyyandi|kavali)\b/gi, "do")
            .replace(/\b(teruvu|open\s+chey|open\s+cheyyi)\b/gi, "open")
            .replace(/\b(pampu|pampinch(u|andi)?|send\s+chey)\b/gi, "send")
            .replace(/\b(cheppu|chepp(u|andi)?|teliyajey)\b/gi, "tell me")
            .replace(/\b(latest)\s+AI\s+(news|vishayalu)\b/gi, "search latest AI news")
            .replace(/\s+/g, " ").trim();
    }

    function isExplicitAction(text) {
        return /\b(open|launch|start|send|reply|message|tell|search|find|create|add|schedule|show|read|do)\b/i.test(text)
            || /చెప్పు|పంపు|చూడు|వెతుకు|తెరువు|చేయి|చెయ్/i.test(text);
    }

    // Same verb list as the backend (backend/everyday-tools.js explicit()), so tool
    // buttons like "Give me motivation" or "Roll a dice" reach the backend.
    const QUERY_TOOLS = new Set(["weather", "currency", "meaning", "wikipedia", "bitcoin", "techNews", "translate"]);
    const TIMER_LENGTH = /\b\d+(?:\.\d+)?\s*(?:seconds?|secs?|minutes?|mins?|hours?|hrs?)\b/i;
    function isExplicitToolRequest(text, tool) {
        // Short lookups like "weather in Hyderabad" are clear enough on their own.
        if (QUERY_TOOLS.has(tool) && String(text).trim().split(/\s+/).length <= 6) return true;
        // "set a timer for 5 minutes", "timer for 2 minutes": a timer with a length is clear on its own.
        if (tool === "timer" && TIMER_LENGTH.test(text)) return true;
        return /\b(show|tell|give|check|search|find|open|start|roll|flip|translate|convert|define|meaning|generate|play|launch|look|what|how|motivate|inspire)\b|చెప్పు|చూడు|తెరువు|చేయి|వెతుకు|పంపు/i.test(text);
    }

    // "send WhatsApp to Ravi saying hello", "open whatsapp sending hello ravi", ...
    // -> opens the chat with the message already typed. The user taps Send in
    // WhatsApp; Jarvis never sends by itself. Returns candidate {to, message}
    // pairs, best guess first (the Android app checks which name is a contact).
    function parseWhatsAppSend(command) {
        let c = String(command).replace(/^(?:hey\s+)?(?:kalki|jarvis)[,\s]+/i, "").replace(/[.!]+$/, "").replace(/\s+/g, " ").trim();
        if (!/\bwhats?\s?app\b/i.test(c)) return null;
        const sep = "(?:saying|that|says|with message|message|:)";
        let m = c.match(new RegExp(`^(?:please\\s+)?(?:send\\s+(?:a\\s+)?)?whats?app(?:\\s+(?:message|msg))?\\s+to\\s+(.+?)\\s+${sep}\\s*(.+)$`, "i"))
            || c.match(new RegExp(`^(?:please\\s+)?(?:send\\s+(?:a\\s+)?)?(?:message|msg|text)\\s+(?:to\\s+)?(.+?)\\s+on\\s+whats?app\\s*${sep}?\\s*(.+)$`, "i"));
        if (m) return [{ to: m[1].trim(), message: m[2].trim() }];
        m = c.match(/^(?:please\s+)?send\s+(.+?)\s+to\s+(.+?)\s+on\s+whats?app$/i);
        if (m) return [{ to: m[2].trim(), message: m[1].trim() }];
        // Looser phrasing: drop "open whatsapp (and)" / "on whatsapp", then a send verb.
        c = c.replace(/^(?:please\s+)?(?:open|launch|start)\s+(?:the\s+)?whats?\s?app\s*(?:and\s+|then\s+|,\s*)?/i, "")
            .replace(/\s+(?:on|in|via|through|using)\s+whats?\s?app$/i, "")
            .replace(/^whats?\s?app\s+/i, "").trim();
        const verb = c.match(/^(send(?:ing)?|message|msg|text|tell|say)\s+(?:(?:a\s+)?(?:whats?\s?app\s+)?(?:message|msg)\s+)?(.+)$/i);
        if (!verb) return null;
        const tellFirst = /^(tell|message|msg|text)/i.test(verb[1]);
        let body = verb[2].replace(/^(?:a\s+)?(?:whats?\s?app\b\s*)?(?:(?:message|msg)\b\s*)?/i, "").trim();
        if (!body) return null;
        m = body.match(new RegExp(`^(?:to\\s+)?(.+?)\\s+${sep}\\s+(.+)$`, "i"));
        if (m) return [{ to: m[1].trim(), message: m[2].trim() }];
        m = body.match(/^(.+?)\s+to\s+(\S+(?:\s+\S+)?)$/i);
        if (m) return [{ to: m[2].trim(), message: m[1].trim() }, { to: m[2].split(" ")[0], message: m[1].trim() }];
        m = body.match(/^to\s+(\S+)\s+(.+)$/i);
        if (m) return [{ to: m[1], message: m[2].trim() }];
        const phone = body.match(/\+?\d[\d\s-]{8,}\d/);
        if (phone) {
            const message = body.replace(phone[0], " ").replace(/\s+/g, " ").replace(/^to\s+/i, "").trim();
            return message ? [{ to: phone[0], message }] : null;
        }
        const words = body.split(" ");
        if (words.length < 2) return null;
        const last = { to: words[words.length - 1], message: words.slice(0, -1).join(" ") };
        const first = { to: words[0], message: words.slice(1).join(" ") };
        return tellFirst ? [first, last] : [last, first];
    }

    const api = { SKILL_REGISTRY, detectSkill, normalizeVoiceStopPhrase, detectEverydayTool, normalizeCommand, isExplicitAction, isExplicitToolRequest, parseWhatsAppSend };
    if (typeof module === "object" && module.exports) module.exports = api;
    else root.KalkiRouter = api;
})(typeof window !== "undefined" ? window : globalThis);
