// KALKI phone automation: reminders, daily routines, alarms, timers, torch and quick settings.
// Time words ("tomorrow at 8 am", "in 10 minutes") are understood by chrono-node (free, MIT),
// loaded from vendor/chrono.min.js. On Android the work is done by window.JarvisAutomation
// (built-in AlarmManager + Clock app). It never opens payment apps, sends money or messages.
(function () {
    "use strict";
    const WEB_KEY = "kalki.automation.web";
    const native = () => window.JarvisAutomation || null;
    const webTimers = new Map();

    function clean(text) {
        return String(text || "")
            .replace(/^\s*(?:hey|hi|ok|okay)?\s*(?:kalki|jarvis)[,!\s]+/i, "")
            .replace(/^\s*please\s+/i, "")
            .replace(/[.!?]+\s*$/, "")
            .replace(/\s+/g, " ")
            .trim();
    }
    function newId() { return "r" + Date.now().toString(36) + Math.random().toString(36).slice(2, 8); }
    function when(ms) {
        return new Date(ms).toLocaleString([], { weekday: "short", day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
    }
    function clock(ms) { return new Date(ms).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" }); }
    function parseTime(text) {
        if (!window.chrono || typeof window.chrono.parse !== "function") return null;
        try {
            const r = window.chrono.parse(text, new Date(), { forwardDate: true })[0];
            return r ? { date: r.start.date(), text: r.text, hasHour: r.start.isCertain("hour") } : null;
        } catch (_) { return null; }
    }
    function parseDuration(text) {
        let total = 0;
        const re = /(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\b/gi;
        let m;
        while ((m = re.exec(text))) {
            const n = parseFloat(m[1]); const u = m[2].toLowerCase();
            total += u.startsWith("h") ? n * 3600 : u.startsWith("m") ? n * 60 : n;
        }
        if (!total && /\bhalf an? hour\b/i.test(text)) total = 1800;
        return Math.round(total);
    }
    function repeatOf(text) {
        if (/\b(every ?day|daily|each day|every (?:morning|night|evening|afternoon))\b/i.test(text)) return "daily";
        if (/\b(weekly|every week|every (?:mon|tues|wednes|thurs|fri|satur|sun)day)\b/i.test(text)) return "weekly";
        return "none";
    }

    // ---------- reminder storage ----------
    function list() {
        const n = native();
        let items = [];
        try { items = n ? JSON.parse(n.listReminders() || "[]") : JSON.parse(localStorage.getItem(WEB_KEY) || "[]"); } catch (_) { items = []; }
        return items.filter((r) => r && r.id).sort((a, b) => a.at - b.at);
    }
    function saveWeb(items) { try { localStorage.setItem(WEB_KEY, JSON.stringify(items)); } catch (_) { /* Storage blocked. */ } }
    function armWeb(r) {
        const delay = r.at - Date.now();
        if (delay <= 0 || delay > 2147000000) return;
        clearTimeout(webTimers.get(r.id));
        webTimers.set(r.id, setTimeout(() => {
            webTimers.delete(r.id);
            saveWeb(list().filter((x) => x.id !== r.id));
            window.dispatchEvent(new CustomEvent("kalki-automation-fired", { detail: r.text }));
            try { if (window.Notification && Notification.permission === "granted") new Notification("KALKI reminder", { body: r.text }); } catch (_) { /* Not allowed. */ }
        }, delay));
    }
    function add(text, at, repeat) {
        const id = newId(); const n = native();
        if (n) {
            let res = {};
            try { res = JSON.parse(n.addReminder(id, text, at, repeat) || "{}"); } catch (_) { res = {}; }
            return res.ok ? { ok: true, exact: res.exact !== false } : { ok: false, error: res.error || "could not save" };
        }
        if (repeat !== "none") return { ok: false, error: "repeat needs the app" };
        const r = { id, text, at, repeat };
        saveWeb(list().concat(r)); armWeb(r);
        try { if (window.Notification && Notification.permission === "default") Notification.requestPermission().catch(() => {}); } catch (_) { /* Ignore. */ }
        return { ok: true, exact: true, web: true };
    }
    function remove(id) {
        const n = native();
        if (n) return n.removeReminder(id);
        clearTimeout(webTimers.get(id)); webTimers.delete(id);
        const items = list(); saveWeb(items.filter((r) => r.id !== id)); return items.some((r) => r.id === id);
    }
    function removeAll() {
        const n = native();
        if (n) return n.removeAllReminders();
        const count = list().length; webTimers.forEach((t) => clearTimeout(t)); webTimers.clear(); saveWeb([]); return count;
    }
    // Browser only: re-arm reminders saved earlier (the page must stay open). One-time reminders that came due while
    // the page was closed are taken out and kept for the chat to show once as "Missed reminder" (takeMissed()).
    let missed = [];
    if (!native()) {
        const now = Date.now(), items = list();
        missed = items.filter((r) => r.at <= now && (r.repeat || "none") === "none");
        if (missed.length) saveWeb(items.filter((r) => !missed.includes(r)));
        items.forEach((r) => { if (!missed.includes(r)) armWeb(r); });
    }
    function takeMissed() { const out = missed; missed = []; return out; }

    // ---------- command handlers (each returns a reply string or null) ----------
    function handleList(c) {
        if (!/^(?:show|list|tell|read|what are|what's|check)?\s*(?:me\s+)?(?:all\s+)?(?:my\s+)?(?:reminders|routines|automations)(?:\s+list)?$/i.test(c)
            && !/^(?:show|list|what are)\s+(?:me\s+)?(?:all\s+)?(?:my\s+)?(?:reminders|routines|automations)\b/i.test(c)) return null;
        const items = list();
        if (!items.length) return 'You have no reminders. Try: "remind me to drink water in 30 minutes" or "every day at 7 am remind me to exercise".';
        return "Your reminders:\n" + items.map((r, i) => `${i + 1}. ${r.text} — ${when(r.at)}${r.repeat !== "none" ? ` (${String(r.repeat).replace(/^(monthly|yearly):.*/, "$1").replace(/^(?:on|nth|each\d+[dwm]):.*/, "repeats")})` : ""}`).join("\n")
            + '\nSay "delete reminder 1" to remove one.';
    }
    // "Delete all reminders" only asks; the next message must be a yes before anything is removed.
    const CONFIRM_MS = 2 * 60 * 1000;
    let pendingDeleteAll = null; // { count, until }
    const YES = /^(?:yes|yeah|yep|yup|sure|confirm|ok|okay|haan|han|do it|go ahead)(?:,?\s+(?:please|delete (?:them|all(?: of them)?)|do it))?$/i;
    function handleConfirm(c) {
        if (!pendingDeleteAll) return null;
        const pending = pendingDeleteAll; pendingDeleteAll = null;
        if (Date.now() > pending.until) return null;
        if (YES.test(c)) { const n = removeAll(); return n ? `Deleted ${n} reminder${n === 1 ? "" : "s"}.` : "You had no reminders."; }
        if (/^(?:no|nope|nah|cancel|stop|don't|do not|keep them|never ?mind)\b/i.test(c)) return "Okay, I kept all your reminders.";
        return null; // Anything else cancels quietly and is handled as a normal message.
    }
    function handleStop(c) {
        if (!/^stop\s+(?:all\s+)?(?:my\s+)?(?:the\s+|this\s+|that\s+)?(?:reminders?|routines?|automations?)(?:\s+(?:number\s+)?\d+)?$/i.test(c)) return null;
        return native()
            ? 'Nothing was deleted. To silence a reminder that is showing, tap "Done" or "Snooze 10 min" on its notification. To remove reminders, say "delete reminder 1" or "delete all reminders".'
            : 'Nothing was deleted. Close the reminder notification to dismiss it. To remove reminders, say "delete reminder 1" or "delete all reminders".';
    }
    function handleRemove(c) {
        let m = c.match(/^(?:cancel|delete|remove|clear)\s+(?:all\s+)?(?:of\s+)?(?:my\s+)?(?:the\s+)?(?:reminders|routines|automations)$/i);
        if (m) {
            const count = list().length;
            if (!count) return "You have no reminders.";
            pendingDeleteAll = { count, until: Date.now() + CONFIRM_MS };
            return `Delete all ${count} reminder${count === 1 ? "" : "s"}? Say "yes" to delete, or "no" to keep them.`;
        }
        m = c.match(/^(?:cancel|delete|remove)\s+(?:the\s+)?(?:reminder|routine|automation)\s+(?:number\s+)?(\d+)$/i);
        if (!m) return null;
        const items = list(); const r = items[Number(m[1]) - 1];
        if (!r) return `There is no reminder number ${m[1]}. You have ${items.length}.`;
        remove(r.id); return `Deleted reminder: ${r.text}.`;
    }
    function handleTorch(c) {
        const m = c.match(/\b(?:turn|switch|put)\s+(on|off)\s+(?:the\s+)?(?:flash ?light|torch)\b|\b(?:turn|switch|put)\s+(?:the\s+)?(?:flash ?light|torch)\s+(on|off)\b|^(?:flash ?light|torch)\s+(on|off)$/i);
        if (!m) return null;
        const on = (m[1] || m[2] || m[3]).toLowerCase() === "on";
        if (!native()) return "The flashlight works only in the KALKI Android app.";
        return native().flashlight(on) ? `Flashlight ${on ? "on" : "off"}.` : "I could not find a flashlight on this phone.";
    }
    function handlePanel(c) {
        const m = c.match(/\b(?:turn|switch)\s+(?:on|off)\s+(?:the\s+)?(wi-?fi|bluetooth|internet|mobile data|data|location|gps|dnd|do not disturb)\b|\b(?:turn|switch)\s+(?:the\s+)?(wi-?fi|bluetooth|internet|mobile data|location|gps)\s+(?:on|off)\b|\bopen\s+(?:the\s+)?(wi-?fi|bluetooth|internet|mobile data|volume|sound|display|brightness|location|gps|battery|dnd|do not disturb)\s+(?:settings|panel)\b/i);
        if (!m) return null;
        const word = (m[1] || m[2] || m[3]).toLowerCase();
        const panel = /wi-?fi/.test(word) ? "wifi" : /internet|data/.test(word) ? "internet" : /volume|sound/.test(word) ? "volume"
            : /display|brightness/.test(word) ? "display" : /location|gps/.test(word) ? "location" : /dnd|disturb/.test(word) ? "dnd" : word;
        if (!native()) return "Phone settings can be opened only in the KALKI Android app.";
        return native().openPanel(panel)
            ? `Opening ${word} settings. Android does not let apps switch this by themselves, so please tap the switch.`
            : `I could not open ${word} settings on this phone.`;
    }
    function handleShowAlarms(c) {
        if (!/^(?:show|open|list|check|see|view)\s+(?:me\s+)?(?:all\s+)?(?:my\s+)?(?:the\s+)?alarms?$|^(?:my\s+)?alarms$|^what alarms\b/i.test(c)) return null;
        const n = native();
        if (!n || typeof n.showAlarms !== "function") return "Alarms live in your phone's Clock app. I can open it from the KALKI Android app.";
        return n.showAlarms() ? "Opening your alarms in the Clock app." : "I could not find a Clock app with alarms.";
    }
    function handleTimer(c) {
        if (!native()) return null; // The website already has its own timer.
        if (!/\b(?:set|start)\s+(?:a\s+)?timer\b|^timer\s+(?:for\s+)?\d/i.test(c)) return null;
        const seconds = parseDuration(c);
        if (!seconds) return 'For how long? Say for example "set a timer for 5 minutes".';
        if (seconds > 86400) return "Timers can be at most 24 hours.";
        const mins = Math.floor(seconds / 60), secs = seconds % 60;
        const label = mins ? `${mins} minute${mins === 1 ? "" : "s"}${secs ? ` ${secs} seconds` : ""}` : `${secs} seconds`;
        return native().setTimer(seconds, "KALKI timer") ? `Timer set for ${label} in your Clock app.` : "I could not find a Clock app for timers.";
    }
    function handleAlarm(c) {
        if (!/\b(?:set|create|add|put)\s+(?:an?\s+|my\s+)?alarm\b|\bwake me(?:\s+up)?\b|^alarm\s+(?:for|at)\b/i.test(c)) return null;
        if (!native()) return "Alarms can be set only in the KALKI Android app. On the web, try a reminder instead.";
        const t = parseTime(c);
        if (!t || !t.hasHour) return 'What time? Say for example "set alarm for 6:30 am".';
        const d = t.date;
        return native().setAlarm(d.getHours(), d.getMinutes(), "KALKI alarm")
            ? `Alarm set for ${clock(d.getTime())} in your Clock app.` : "I could not find a Clock app for alarms.";
    }
    function handleReminder(c) {
        const repeat = repeatOf(c);
        const isReminder = /\bremind me\b|\b(?:set|add|create)\s+(?:a\s+)?(?:reminder|routine)\b|^reminder\b/i.test(c);
        if (!isReminder) return null;
        if (!window.chrono) return "I could not load the time reader. Please check your internet and try again.";
        const t = parseTime(c.replace(/\bevery ?day\b|\bdaily\b|\beach day\b/gi, " "));
        let at = t ? t.date.getTime() : null;
        if (!t && repeat === "daily" && /every morning/i.test(c)) { const d = new Date(); d.setHours(8, 0, 0, 0); at = d.getTime(); }
        if (!at) return 'When should I remind you? Say for example "remind me to drink water in 30 minutes" or "remind me tomorrow at 8 am to pay the bill".';
        if (t && !t.hasHour && repeat === "none" && !/\bin\s+\d/i.test(c)) { const d = new Date(at); d.setHours(9, 0, 0, 0); at = d.getTime(); }
        let what = c;
        if (t) what = what.replace(t.text, " ");
        what = what
            .replace(/\b(?:every ?day|daily|each day|every (?:morning|night|evening|afternoon|week)|weekly)\b/gi, " ")
            .replace(/\b(?:please\s+)?(?:remind me|set (?:a )?reminder|add (?:a )?reminder|create (?:a )?reminder|set (?:a )?routine|create (?:a )?routine|reminder)\b/gi, " ")
            .replace(/^\s*(?:to|about|that|for|of|at|on)\b/i, " ")
            .replace(/\b(?:to|at|on|for|about)\s*$/i, " ")
            .replace(/\s+/g, " ").trim()
            .replace(/^(?:to|about|that|for)\s+/i, "").trim();
        if (!what) what = "Reminder";
        const res = add(what, at, repeat);
        if (!res.ok) {
            if (res.error === "repeat needs the app") return "Daily and weekly routines work only in the KALKI Android app. On the web I can set one-time reminders.";
            if (res.error === "time is in the past") return "That time has already passed. Please give a future time.";
            return "Sorry, I could not save that reminder.";
        }
        let reply = repeat === "none" ? `Okay. I will remind you to "${what}" on ${when(at)}.`
            : `Routine saved. Every ${repeat === "daily" ? "day" : "week"} at ${clock(at)} I will remind you to "${what}".`;
        if (res.web) reply += " Keep this page open for the reminder to show.";
        else if (!res.exact) reply += ' Tip: allow "Alarms & reminders" for KALKI in settings so reminders come exactly on time.';
        return reply;
    }

    const HANDLERS = [handleConfirm, handleList, handleStop, handleRemove, handleShowAlarms, handleTorch, handlePanel, handleTimer, handleAlarm, handleReminder];
    /** Returns a reply string when the text is an automation command, otherwise null. */
    function handle(text) {
        const c = clean(text);
        // Any message, even an empty or a very long one, ends a waiting "delete all" question, so a later "yes" can't delete.
        if (!c || c.length > 300) { pendingDeleteAll = null; return null; }
        for (const h of HANDLERS) {
            try { const reply = h(c); if (reply) return reply; } catch (error) { console.error("KALKI automation error:", error); return "Sorry, that automation failed. Nothing was changed."; }
        }
        return null;
    }
    window.kalkiAutomation = { handle, list, remove, removeAll, parseTime, parseDuration, takeMissed };
})();
