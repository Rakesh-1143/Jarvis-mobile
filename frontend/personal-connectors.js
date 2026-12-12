// Telegram + Notion voice commands, and the "Personal key" box on the Connectors page.
// The personal key is stored only on this phone (localStorage). Real Telegram/Notion secrets stay on the server.
(() => {
    const COMMAND_URL = "https://jarvis-backend-s5xl.onrender.com/api/command";
    const STATUS_URL = "https://jarvis-backend-s5xl.onrender.com/api/google/status";
    const KEY_STORAGE = "kalki.personalKey";
    // A command names Telegram or Notion with an action verb close by ("send telegram to ravi", "search notion for
    // groceries", "tell amma on telegram that..."). A question about them ("how does telegram work") goes to the AI.
    const VERB = "(?:send|message|post|add|save|note|find|search|read|show|list|check|create|write|tell|pampu|bhejo|bhej)";
    const INTENT = new RegExp(`\\b${VERB}\\b(?:\\W+\\w+){0,5}?\\W+(?:telegram|notion)\\b|\\b(?:telegram|notion)\\b(?:\\W+\\w+){0,3}?\\W+${VERB}\\b`, "i");
    const QUESTION = /^\s*(?:how|what|why|is|does|can\s+you\s+explain)\b/i;
    const YES = /^(yes|yeah|yep|yes please|ok|okay|sure|send|send it|confirm|go ahead|haan|ha|avunu|sare|theek hai|bhejo|bhej do|pampu|పంపు|అవును|సరే|హా|హాన్|हाँ|हां|ठीक है)[\s.!।]*$/i;
    const NO = /^(no|nope|cancel|stop|don'?t( send)?|do not send|vaddu|kaadu|nahi|nahin|mat bhejo|mat karo|వద్దు|ఆపు|కాదు|नहीं|मत|मत भेजो|मत करो)[\s.!।]*$/i;
    const isCommand = (t) => INTENT.test(t) && !QUESTION.test(t);
    let pending = null; // { id, expires }

    const getKey = () => { try { return localStorage.getItem(KEY_STORAGE) || ""; } catch (_) { return ""; } };
    const setKey = (v) => { try { v ? localStorage.setItem(KEY_STORAGE, v) : localStorage.removeItem(KEY_STORAGE); } catch (_) { /* storage blocked */ } };

    async function call(body) {
        // backend-fetch.js: a 75 s limit, and a "waking the server" note after 5 s.
        const r = await (window.KalkiBackend ? window.KalkiBackend.fetch : fetch)(COMMAND_URL, {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-Jarvis-Key": getKey() },
            body: JSON.stringify(body)
        });
        const d = await r.json().catch(() => ({}));
        if (!r.ok || !d.ok) throw Object.assign(new Error(d.message || "Server not reachable"), { status: r.status, fromServer: Boolean(d.message) }); // the server's own words are shown
        return d.result || {};
    }

    const isPending = () => Boolean(pending && Date.now() < pending.expires);

    window.KalkiConnectors = {
        // True when this text is a Telegram/Notion command, or a yes/no answer to a waiting message.
        wants(text) {
            const t = String(text || "").trim();
            return (isPending() && (YES.test(t) || NO.test(t))) || isCommand(t);
        },
        async handle(text) {
            const t = String(text || "").trim();
            let result;
            if (isPending() && (YES.test(t) || NO.test(t))) {
                const id = pending.id; pending = null;
                result = await call({ confirmId: id, confirm: YES.test(t) });
            } else {
                pending = null; // a new command cancels an old unconfirmed message
                result = await call({ text: t });
                if (result.needsConfirmation && result.confirmId) {
                    pending = { id: result.confirmId, expires: Date.now() + (result.expiresInSeconds || 120) * 1000 };
                }
            }
            return result;
        }
    };

    // Connectors page: small box to save the personal key on this phone.
    const grid = document.getElementById("connector-grid");
    if (!grid) return;
    const box = document.createElement("section");
    box.className = "connectors-intro";
    box.innerHTML = '<p class="eyebrow">PERSONAL KEY</p>'
        + '<p>Telegram and Notion need your personal key. Paste the same value you set as <b>JARVIS_PERSONAL_KEY</b> on Render. It is saved only on this phone.</p>'
        + '<input id="kalki-personal-key" type="password" autocomplete="off" placeholder="Paste personal key" style="width:100%;padding:10px;margin:8px 0;border-radius:8px;border:1px solid #444;background:#11141b;color:#f1f3f7">'
        + '<button type="button" id="kalki-personal-key-save" class="verify">Save key</button> <span id="kalki-personal-key-status"></span>';
    grid.parentNode.insertBefore(box, grid);
    const input = box.querySelector("#kalki-personal-key");
    const status = box.querySelector("#kalki-personal-key-status");
    status.textContent = getKey() ? "Key saved ✓" : "No key yet";
    // The key is saved, then checked with the server the same way commands send it (X-Jarvis-Key).
    async function checkKey(v) {
        try {
            const r = await (window.KalkiBackend ? window.KalkiBackend.fetch : fetch)(STATUS_URL, { cache: "no-store", headers: { "X-Jarvis-Key": v } });
            if (r.status === 401 || r.status === 403) return "That key was rejected. Check it matches JARVIS_PERSONAL_KEY on Render.";
            return r.ok ? "Key saved ✓" : "Saved, but couldn't check it now.";
        } catch (error) {
            console.warn("Personal key check failed:", error && error.message);
            return "Saved, but couldn't check it now.";
        }
    }
    box.querySelector("#kalki-personal-key-save").addEventListener("click", async () => {
        const v = input.value.trim();
        setKey(v); input.value = "";
        if (!v) { status.textContent = "Key removed"; return; }
        status.textContent = "Checking key…";
        status.textContent = await checkKey(v);
    });
})();
