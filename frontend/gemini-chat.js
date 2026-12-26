// AI chat for the web app (the user's own Gemini, Claude or OpenRouter key), with streaming: the reply appears word by word as Google sends it, instead of
// after the whole answer is ready. Falls back to the normal one-shot request when the browser can't stream.
// Works in the browser (window.KalkiGemini) and in Node for the tests (module.exports).
(function (root) {
    "use strict";

    const API_BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    // Fallback models: when the first is busy, the next one is tried.
    const MODEL_NAMES = ["gemini-3.6-flash", "gemini-3.5-flash", "gemini-3.1-flash-lite"];
    // Errors worth trying the next model for. Anything else (bad key, blocked prompt) stops at once.
    const TEMPORARY = /high demand|temporar|quota|rate|unavailable|overload|busy|deprecated|not found/i;
    const noThinkingModels = new Set();
    // No answer, or no new words for this long, counts as a failed request (then the next model is tried).
    const STALL_MS = 20000;
    // The first words of a streamed answer are waited for this long when another saved key can answer instead.
    const HURRY_MS = 10000;

    // Thinking setting per model (Gemini 3: "low"; Gemini 2.5 Flash: off). Unknown models get none.
    function thinkingFor(model) {
        if (/^gemini-3/.test(model)) return { thinkingLevel: "low" };
        if (/^gemini-2\.5-flash/.test(model)) return { thinkingBudget: 0 };
        return null;
    }

    /** The answer's text parts joined, skipping "thought" parts that thinking models may add. */
    function textOf(data) {
        const parts = data?.candidates?.[0]?.content?.parts || [];
        return parts.filter((p) => !p.thought && typeof p.text === "string").map((p) => p.text).join("");
    }

    /**
     * Server-sent events parser. Feed it chunks as they arrive (they may split lines or events anywhere);
     * it returns the JSON objects from every complete "data:" event so far and keeps the rest for later.
     */
    function sseParser() {
        let buffer = "";
        return function feed(chunk, done = false) {
            buffer += chunk.replace(/\r\n?/g, "\n");
            const events = buffer.split("\n\n");
            buffer = done ? "" : events.pop();
            const out = [];
            for (const event of events) {
                const data = event.split("\n").filter((l) => l.startsWith("data:")).map((l) => l.slice(5).replace(/^ /, "")).join("\n");
                if (!data || data === "[DONE]") continue;
                const json = JSON.parse(data); // A broken event is a real error: let the caller fall back.
                if (json?.error) throw new Error(json.error.message || "AI stream failed.");
                out.push(json);
            }
            return out;
        };
    }

    /**
     * Reads a streaming response to the end, calling onPartial with the text so far. Returns the full text.
     * idle() is called after every event so the caller's stall timer starts again. Comments don't count: a service keeps
     * the line of a waiting model open with them (": OPENROUTER PROCESSING").
     */
    async function readStream(response, onPartial, idle = () => {}, extract = textOf) {
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        const feed = sseParser();
        let text = "";
        const take = (events) => {
            const added = events.map(extract).join("");
            if (!added) return;
            text += added;
            onPartial(text);
        };
        try {
            for (;;) {
                const { value, done } = await reader.read();
                if (done) { take(feed(decoder.decode(), true)); break; }
                const events = feed(decoder.decode(value, { stream: true }));
                if (events.length) idle();
                take(events);
            }
        } catch (e) {
            // The user has already seen part of the answer: keep it rather than asking another model from scratch.
            if (text) return `${text} … (the reply was cut off)`;
            throw e;
        }
        return text;
    }

    function canStream(fetchImpl) {
        return fetchImpl === root.fetch && typeof root.ReadableStream === "function" && typeof root.TextDecoder === "function";
    }

    // ---- Claude (the key starts with "sk-ant-") ----
    const CLAUDE_URL = "https://api.anthropic.com/v1/messages";
    const CLAUDE_MODEL = "claude-opus-5-5";

    function isClaudeKey(key) { return typeof key === "string" && key.trim().startsWith("sk-ant-"); }

    /** Gemini-style turns to Claude messages: "model" is "assistant", files become image/PDF blocks, turns alternate. */
    function claudeMessages(contents) {
        const out = [];
        for (const turn of contents || []) {
            const role = turn.role === "model" ? "assistant" : "user";
            const blocks = [];
            for (const p of turn.parts || []) {
                if (typeof p.text === "string" && p.text) blocks.push({ type: "text", text: p.text });
                const d = p.inlineData;
                if (!d) continue;
                const source = { type: "base64", media_type: d.mimeType, data: d.data };
                if (/^image\//.test(d.mimeType)) blocks.push({ type: "image", source });
                else if (d.mimeType === "application/pdf") blocks.push({ type: "document", source });
                else if (/^text\//.test(d.mimeType)) {
                    try { blocks.push({ type: "text", text: decodeURIComponent(escape(atob(d.data))) }); } catch (_) { /* unreadable text file */ }
                }
            }
            if (!blocks.length) continue;
            if (!out.length && role === "assistant") continue; // Claude's first turn must be the user's
            const last = out[out.length - 1];
            if (last && last.role === role) last.content.push(...blocks);
            else out.push({ role, content: blocks });
        }
        while (out.length && out[out.length - 1].role === "assistant") out.pop(); // no prefill
        return out;
    }

    function claudeText(data) {
        return (data?.content || []).filter((b) => b.type === "text").map((b) => b.text).join("");
    }

    /** One streamed event's new words. */
    function claudeDelta(event) {
        return event?.type === "content_block_delta" && event.delta?.type === "text_delta" ? event.delta.text : "";
    }

    async function askClaude({ apiKey, contents, system, onPartial, fetchImpl, streaming, stallMs, firstMs }) {
        const abort = typeof AbortController === "function" ? new AbortController() : null;
        let timer = null;
        const idle = (ms = stallMs) => { clearTimeout(timer); if (abort) timer = setTimeout(() => abort.abort(), ms); };
        try {
            idle(firstMs);
            const response = await fetchImpl(CLAUDE_URL, {
                method: "POST",
                signal: abort?.signal,
                headers: {
                    "Content-Type": "application/json",
                    "x-api-key": apiKey.trim(),
                    "anthropic-version": "2023-06-01",
                    // The key is the user's own and stays in their browser: this page calls Anthropic directly.
                    "anthropic-dangerous-direct-browser-access": "true"
                },
                body: JSON.stringify({
                    model: CLAUDE_MODEL,
                    max_tokens: 4096,
                    system,
                    messages: claudeMessages(contents),
                    output_config: { effort: "low" },
                    ...(streaming ? { stream: true } : {})
                })
            });
            if (!response.ok) {
                const error = await response.json().catch(() => ({}));
                const message = error?.error?.message || "";
                if (response.status === 401 || response.status === 403) throw new Error("Claude key was refused. Paste a new key in Settings.");
                if (/credit balance/i.test(message)) throw new Error("Your Claude account is out of credit. Add credit at console.anthropic.com.");
                if (response.status === 429) throw new Error("Claude is getting too many requests from your key. Try again in a minute.");
                throw new Error(message || `Claude connection failed (${response.status}).`);
            }
            const reply = streaming ? await readStream(response, onPartial, idle, claudeDelta) : claudeText(await response.json());
            if (!reply) throw new Error("Claude sent an empty reply. Please try again.");
            return reply;
        } catch (e) {
            if (abort?.signal.aborted) throw new Error(TIMED_OUT);
            throw networkError(e);
        } finally {
            clearTimeout(timer);
        }
    }

    // ---- OpenRouter (the key starts with "sk-or-"): many companies' models behind one key ----
    const OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions";
    // Free models, so a key without credit works: the usual one, then whichever free model OpenRouter has to spare. The
    // Android app starts with the same two (AiProvider.java).
    const OPENROUTER_MODELS = ["nvidia/nemotron-3.5-super-vl:free", "openrouter/free"];

    function isOpenRouterKey(key) { return typeof key === "string" && key.trim().startsWith("sk-or-"); }

    /** The AI a key belongs to, by the key's shape. */
    function aiName(key) { return isClaudeKey(key) ? "Claude" : isOpenRouterKey(key) ? "OpenRouter" : "Gemini"; }

    /** The same turns in the shape OpenRouter takes: plain text where a turn has no file, pictures and PDFs as data links. */
    function openRouterMessages(system, contents) {
        const file = ({ media_type: type, data }) => `data:${type};base64,${data}`;
        const part = (b) => (b.type === "image" ? { type: "image_url", image_url: { url: file(b.source) } }
            : b.type === "document" ? { type: "file", file: { filename: "file.pdf", file_data: file(b.source) } } : b);
        const turns = claudeMessages(contents).map(({ role, content }) => ({
            role, content: content.every((b) => b.type === "text") ? content.map((b) => b.text).join("\n\n") : content.map(part)
        }));
        return [{ role: "system", content: system }, ...turns];
    }

    const OPENROUTER_BUSY = "OpenRouter's free models are busy right now. Please try again shortly.";
    /** A plain message for an OpenRouter error: status is the HTTP status (0 for an error inside a reply), error its error object. */
    function openRouterErrorText(status, error) {
        const text = String(error?.message || "");
        if (/free-models-per-day/i.test(text)) return "Your OpenRouter key has used up today's free requests. They reset at midnight UTC (5:30 AM in India), and buying $10 of credit raises them to 1,000 a day.";
        if (/free-models-per-min/i.test(text)) return "OpenRouter is getting too many requests from your key. Wait a minute and try again.";
        if (status === 401) return "Your OpenRouter key isn't working. Paste a new key in Settings.";
        if (status === 402) return "Your OpenRouter account is out of credit. Add credit at openrouter.ai/settings/credits.";
        if (status === 403) return "OpenRouter refused that message. Try rewording it, or check your key at openrouter.ai/keys.";
        if (/data policy/i.test(text)) return "Your OpenRouter privacy settings block free models. Open openrouter.ai/settings/privacy and turn on the free endpoints that may train on inputs, or use a Gemini key.";
        if (status === 400) return "OpenRouter could not answer that message. Try rewording it, or send it without the file.";
        if (status === 404) return "The free OpenRouter models this app uses aren't available right now. Please try again later.";
        return OPENROUTER_BUSY;
    }

    async function askOpenRouter({ apiKey, contents, system, onPartial, fetchImpl, streaming, stallMs, firstMs, spare }) {
        const messages = openRouterMessages(system, contents);
        const pdf = messages.some((m) => Array.isArray(m.content) && m.content.some((b) => b.type === "file"));
        let lastError = OPENROUTER_BUSY;
        for (const model of OPENROUTER_MODELS) {
            const abort = typeof AbortController === "function" ? new AbortController() : null;
            let timer = null;
            const idle = (ms = stallMs) => { clearTimeout(timer); if (abort) timer = setTimeout(() => abort.abort(), ms); };
            /** Sends the request; error is the reason for a refusal, or null. */
            const send = async (thinking) => {
                const response = await fetchImpl(OPENROUTER_URL, {
                    method: "POST",
                    signal: abort?.signal,
                    headers: { "Content-Type": "application/json", "Authorization": `Bearer ${apiKey.trim()}` },
                    body: JSON.stringify({
                        model,
                        messages,
                        max_tokens: 4096,
                        ...(thinking ? {} : { reasoning: { effort: "none" } }), // free models are slow, so they answer without thinking first
                        ...(pdf ? { plugins: [{ id: "file-parser", pdf: { engine: "cloudflare-ai" } }] } : {}), // the free PDF reader
                        ...(streaming ? { stream: true } : {})
                    })
                });
                return { response, error: response.ok ? null : (await response.json().catch(() => ({})))?.error || {} };
            };
            try {
                idle(firstMs);
                let { response, error } = await send(false);
                if (response.status === 400 && /reasoning is mandatory/i.test(error.message || "")) ({ response, error } = await send(true));
                if (error) {
                    lastError = openRouterErrorText(response.status, error);
                    // The key, its credit or its own limit: the same for every free model. Anything else may be this model only.
                    if ([401, 402, 403].includes(response.status) || /free-models-per-/i.test(error.message || "")) break;
                    continue;
                }
                let reply;
                if (streaming) reply = await readStream(response, onPartial, idle, (event) => event?.choices?.[0]?.delta?.content || "");
                else {
                    const data = await response.json();
                    if (data?.error) throw new Error(data.error.message); // an error can also come inside a normal reply
                    reply = data?.choices?.[0]?.message?.content;
                }
                if (reply) return reply;
                lastError = "The AI sent an empty reply. Please try again.";
            } catch (e) {
                const net = networkError(e);
                lastError = abort?.signal.aborted ? TIMED_OUT : net.message === OFFLINE ? OFFLINE : openRouterErrorText(0, e);
                if (lastError === OFFLINE || (spare && lastError === TIMED_OUT)) break; // No connection, or another key answers sooner than the next model.
            } finally {
                clearTimeout(timer);
            }
        }
        throw new Error(lastError);
    }

    const TIMED_OUT = "AI reply timed out.";
    // fetch() rejects with a TypeError ("Failed to fetch", "Load failed", "NetworkError...") when there is no connection.
    const OFFLINE = "You’re offline. Check your connection and try again.";
    function networkError(e) {
        const offline = typeof navigator !== "undefined" && navigator && navigator.onLine === false;
        return offline || (e && e.name === "TypeError" && /fetch|network|load failed/i.test(e.message || "")) ? new Error(OFFLINE) : e;
    }

    // File types each provider reads (Gemini inline_data; Claude and OpenRouter image/document blocks, text files turned into text here).
    const GEMINI_TYPES = /^(image\/(png|jpeg|webp|heic|heif)|application\/pdf|text\/(plain|csv|html|markdown|xml|css|javascript|rtf))$/;
    const CLAUDE_TYPES = /^(image\/(png|jpeg|gif|webp)|application\/pdf|text\/[\w.+-]+)$/;

    /** Why this file can't go to the AI behind apiKey, or "" when it can. */
    function attachmentProblem(mimeType, apiKey, name = "") {
        const type = String(mimeType || "").toLowerCase();
        const ai = aiName(apiKey);
        if ((ai === "Gemini" ? GEMINI_TYPES : CLAUDE_TYPES).test(type)) return "";
        const what = name ? `${name} (${type || "unknown type"})` : (type || "this file type");
        const hint = /^image\/hei[cf]$/.test(type) ? " Share it as JPEG or PNG, or use a Gemini key." : " Images, PDF and text files work.";
        return `${ai} can't read ${what}.${hint}`;
    }

    /** The first attached file in the turns that the provider can't read, as a message; "" when all are fine. */
    function contentsProblem(contents, apiKey) {
        for (const turn of contents || []) for (const p of turn.parts || []) {
            const problem = p.inlineData ? attachmentProblem(p.inlineData.mimeType, apiKey) : "";
            if (problem) return problem;
        }
        return "";
    }

    // Google's error text (and its links) is never shown: each failure gets a plain message, like the Claude ones above.
    const GEMINI_KEY_BAD = "Your Gemini key isn't working. Paste a new key in Settings.";
    const GEMINI_DAILY = "Your Gemini key has used up today's free requests. They reset at midnight Pacific time, or you can turn on billing for the key in Google AI Studio.";
    const GEMINI_MINUTE = "Gemini is getting too many requests from your key. Wait a minute and try again.";
    const GEMINI_LIMIT = "Your Gemini key has reached its usage limit. Wait a minute and try again; if it keeps happening, today's free requests may be used up.";
    const GEMINI_BUSY = "Gemini is busy right now. Please try again shortly.";
    /** A friendly message for a Gemini error: status is the HTTP status (0 for an error inside a stream), error Google's error object. */
    function geminiErrorText(status, error) {
        let text = String(error?.message || "");
        try { if (error?.details) text += " " + JSON.stringify(error.details); } catch (_) { text += " (details unreadable)"; }
        text = text.replace(/https?:\/\/\S+/g, " "); // Links (for example to "rate-limits" docs) say nothing about this error.
        const quota = status === 429 || (!status && /quota|resource.?exhausted|rate.?limit|too many requests/i.test(text));
        if (quota) {
            if (/per ?day|PerDay|daily/i.test(text)) return GEMINI_DAILY;
            if (/per ?minute|PerMinute|retry in \d|retryDelay/i.test(text)) return GEMINI_MINUTE;
            return GEMINI_LIMIT;
        }
        if (status === 401 || status === 403 || ((status === 400 || !status) && /api[ _-]?key|permission|unauthenticated|unregistered caller/i.test(text))) return GEMINI_KEY_BAD;
        if (/location is not supported|not (?:supported|available) in your (?:country|region)/i.test(text)) return "Gemini isn't available for your key in your region.";
        if (status >= 500 || /overload|unavailable|high demand|busy|temporar/i.test(text)) return GEMINI_BUSY;
        if (status === 400) return "Gemini could not answer that message. Try rewording it, or send it without the file.";
        if (status === 404 || /not found|deprecated/i.test(text)) return "The Gemini models this app uses aren't available right now. Please try again later.";
        return status ? `Gemini could not answer (error ${status}). Please try again shortly.` : "Gemini's reply failed. Please try again.";
    }

    // ---- The saved keys: one per AI. The last one saved is used first; when it fails, the next one answers ----
    const KEY_IN_USE = "jarvis_api_key", ALL_KEYS = "jarvis_ai_keys"; // the Android app reads both (PageKeys.java)
    const AIS = ["Gemini", "Claude", "OpenRouter"]; // the order in which the others are asked, as in the app
    // A key that failed while another one answered is asked last for this long, so nobody waits for it at every message.
    const REST_MS = 3 * 60 * 1000;
    const rest = new Map(); // AI name -> { until, why }
    const told = new Map(); // "OpenRouter Gemini" -> when the user was told that the second one answers for the first

    /** The keys saved on this device by AI name. Without a key in use there are none, and what is left of the others is deleted. */
    function savedKeys() {
        try {
            const inUse = (root.localStorage.getItem(KEY_IN_USE) || "").trim();
            if (!inUse) { root.localStorage.removeItem(ALL_KEYS); return {}; }
            let kept = {};
            try { kept = JSON.parse(root.localStorage.getItem(ALL_KEYS) || "{}") || {}; } catch (_) { /* unreadable list: only the key in use counts */ }
            const keys = { [aiName(inUse)]: inUse };
            for (const ai of AIS) if (!keys[ai] && typeof kept[ai] === "string" && kept[ai]) keys[ai] = kept[ai];
            return keys;
        } catch (_) { return {}; } // no storage
    }

    /** Settings, Save key: this key is used first from now on; the other AIs' keys stay. Throws when storage is blocked. */
    function saveKey(key) {
        const keys = { ...savedKeys(), [aiName(key)]: key };
        root.localStorage.setItem(KEY_IN_USE, key);
        root.localStorage.setItem(ALL_KEYS, JSON.stringify(keys));
        rest.clear();
        told.clear();
    }

    // How keys start, so several pasted together are told apart, with or without a space between them.
    const KEY_STARTS = /(?=sk-ant-|sk-or-|sk-proj-|AIza|AQ\.|gsk_|xai-)/;
    const KEY_SHAPES = [["Gemini", /^(?:AIza|AQ\.)[\w-]{20,96}$/], ["Claude", /^sk-ant-(?!admin)[\w-]{20,200}$/], ["OpenRouter", /^sk-or-[\w-]{20,200}$/]];
    const OTHER_AIS = [["Groq", /^gsk_[\w-]{20,}$/], ["Grok", /^xai-[\w-]{20,}$/], ["ChatGPT", /^sk-proj-[\w-]{20,}$/]]; // only voice Jarvis uses these

    /** The keys in a pasted text: { keys: [{ ai, key }] in the order they are asked, elsewhere: the AIs this page can't use }. */
    function keysIn(text) {
        const words = String(text || "").split(KEY_STARTS).map((part) => (part.match(/^[\w.-]+/) || [""])[0].replace(/\.+$/, ""));
        const last = (shape) => words.filter((w) => shape.test(w)).pop();
        return { keys: KEY_SHAPES.map(([ai, shape]) => ({ ai, key: last(shape) })).filter((k) => k.key), elsewhere: OTHER_AIS.filter(([, shape]) => last(shape)).map(([ai]) => ai) };
    }

    /** Settings, Save key: several keys pasted together are each kept under their own AI (Gemini is asked first). False when it isn't several keys; say(text, state) tells the result. */
    function saveSeveral(text, say) {
        const { keys, elsewhere } = keysIn(text);
        if (!keys.length || keys.length + elsewhere.length < 2) return false;
        try { for (const { key } of [...keys].reverse()) saveKey(key); }
        catch (_) { say("Could not save in this browser. Check device storage settings and try again.", "error"); return true; }
        say(`Saved locally: ${keys.map((k) => k.ai).join(", ")} · format looks plausible only; nobody has verified the keys.${sparesText()}`
            + (elsewhere.length ? ` This chat can't use ${elsewhere.join(" or ")} keys: paste them in Jarvis setup in the Android app.` : ""), "saved");
        return true;
    }

    /** Settings, Clear saved keys: every key is deleted from this device. */
    function clearKeys() {
        root.localStorage.removeItem(KEY_IN_USE);
        root.localStorage.removeItem(ALL_KEYS);
    }

    /** " If it fails, your Gemini or Claude key answers.", or "" when no other key is saved. */
    function sparesText() {
        const [, ...spares] = Object.keys(savedKeys());
        return spares.length ? ` If it fails, your ${spares.join(" or ")} key answers.` : "";
    }

    // A key or an account the user has to fix. A limit, a busy or a slow AI passes by itself: the other keys are for that.
    const TO_FIX = /key (?:isn't working|was refused)|out of credit|privacy settings|check your key|aren't available right now/i;

    /** Says which AI answered instead when there is something to fix, at most every 10 minutes. */
    function tell(inUse, ai, why) {
        if (!TO_FIX.test(why)) return;
        const change = `${inUse} ${ai}`, now = Date.now();
        if (now - (told.get(change) || -Infinity) < 10 * 60 * 1000) return;
        told.set(change, now);
        root.KalkiExtras?.toast?.(`${ai} answered, because ${inUse} didn’t. ${why}`, "", null, 9000);
    }

    // ---------- the Android app's AIs: the keys saved in Jarvis setup, which never come to this page ----------
    const native = () => window.JarvisNative;
    /** The names of the AIs with a key in Jarvis setup ("Gemini, Groq"); "" in a browser, in an older app, and without a key. */
    function appAis() {
        try { return typeof native().askAi === "function" ? String(native().aiNames() || "") : ""; } catch (_) { return ""; }
    }
    /** A long reply is asked for (an essay, code): the app then allows one. */
    const wantsLong = (text) => /\b(?:essay|article|story|script|code|program|letter|report|speech|detail(?:s|ed)?|long|full|complete|\d{3,}\s*words?)\b/i.test(String(text || ""));

    // The app gives up by itself after a minute or so. This is for an answer that never arrives (the app was closed meanwhile).
    const APP_SILENT_MS = 100000;
    const appAnswers = new Map(); // question id → its handler
    root.addEventListener?.("jarvis-native-ai", (event) => {
        let answer = {};
        try { answer = JSON.parse(event.detail || "{}"); } catch (_) { return; }
        appAnswers.get(answer.id)?.(answer);
    });

    /** Asks the app, which asks its keys one after another. onPartial gets the text so far. */
    function askApp({ contents, system, onPartial = null, long = false, silentMs = APP_SILENT_MS }) {
        return new Promise((resolve, reject) => {
            const id = `q${Date.now()}${Math.random().toString(36).slice(2, 8)}`;
            let timer = null;
            const end = (finish, value) => { clearTimeout(timer); appAnswers.delete(id); finish(value); };
            const wait = () => { clearTimeout(timer); timer = setTimeout(() => end(reject, new Error(TIMED_OUT)), silentMs); };
            appAnswers.set(id, ({ type, text }) => {
                if (type === "part") { wait(); if (typeof onPartial === "function") onPartial(String(text || "")); }
                else if (type === "done" && text) end(resolve, String(text));
                else end(reject, new Error(String(text || "") || "The AI sent an empty reply. Please try again."));
            });
            wait();
            try { native().askAi(id, JSON.stringify({ system, contents, long })); } catch (e) { end(reject, e); }
        });
    }

    /**
     * Asks for a chat reply. In the Android app the keys saved in Jarvis setup answer; elsewhere, and when none of those does,
     * the AI behind apiKey and then the other keys saved on this page. Resolves with the full reply text.
     * options: { apiKey, contents, system, onPartial, long, only, fetchImpl, models, stallMs }. only: true asks this one key
     * (Test key). long: a long reply is wanted (an essay, code). Streams when onPartial is given and the browser supports it.
     */
    async function ask(options) {
        const { apiKey, only = false } = options;
        if (!only && appAis()) {
            try { return await askApp(options); }
            catch (e) { if (!apiKey) throw e; } // a key saved here may be one the app doesn't have
        }
        if (!apiKey) throw new Error("No AI key is set. Add your Gemini, Claude or OpenRouter key in Settings.");
        const inUse = aiName(apiKey), keys = { ...(only ? {} : savedKeys()), [inUse]: apiKey };
        const rests = (ai) => (rest.get(ai)?.until || 0) > Date.now();
        const order = [inUse, ...AIS.filter((ai) => ai !== inUse && keys[ai])].map((ai) => ({ ai, resting: rests(ai) })).sort((a, b) => a.resting - b.resting);
        const why = new Map(), failed = [];
        let unreachable = 0;
        for (const [i, { ai }] of order.entries()) {
            const problem = contentsProblem(options.contents, keys[ai]);
            if (problem) { why.set(ai, problem); continue; } // the attached file, not the key
            try {
                const reply = await askOne({ ...options, apiKey: keys[ai], spare: order.slice(i + 1).some((next) => !next.resting) });
                rest.delete(ai);
                for (const name of failed) rest.set(name, { until: Date.now() + REST_MS, why: why.get(name) });
                if (ai !== inUse) tell(inUse, ai, why.get(inUse) || rest.get(inUse)?.why || "");
                return reply;
            } catch (e) {
                const offline = e?.message === OFFLINE;
                // The connection itself: no key can help. One AI that can't be reached may just be blocked on this network.
                if (offline && (order.length === 1 || root.navigator?.onLine === false || ++unreachable > 1)) throw e;
                why.set(ai, offline ? `${ai} couldn’t be reached.` : e?.message || "No reply.");
                failed.push(ai);
            }
        }
        const too = failed.filter((ai) => ai !== inUse);
        throw new Error(why.get(inUse) + (too.length ? ` Your ${too.join(" and ")} key${too.length > 1 ? "s" : ""} didn’t answer either.` : failed.length ? "" : " Nothing was sent."));
    }

    /** One key's attempt. spare: another key is ready, so silence is given up sooner. */
    async function askOne({ apiKey, contents, system, onPartial = null, fetchImpl = root.fetch, models = MODEL_NAMES, stream = null, stallMs = STALL_MS, spare = false }) {
        const streaming = typeof onPartial === "function" && (stream ?? canStream(fetchImpl));
        const firstMs = spare && streaming ? Math.min(stallMs, HURRY_MS) : stallMs;
        if (isClaudeKey(apiKey)) return askClaude({ apiKey, contents, system, onPartial, fetchImpl, streaming, stallMs, firstMs });
        if (isOpenRouterKey(apiKey)) return askOpenRouter({ apiKey, contents, system, onPartial, fetchImpl, streaming, stallMs, firstMs, spare });
        let lastError = GEMINI_BUSY;
        for (const model of models) {
            const abort = typeof AbortController === "function" ? new AbortController() : null;
            let timer = null;
            const idle = (ms = stallMs) => { clearTimeout(timer); if (abort) timer = setTimeout(() => abort.abort(), ms); };
            try {
                const url = API_BASE + model + (streaming ? ":streamGenerateContent?alt=sse" : ":generateContent");
                const send = (thinking) => fetchImpl(url, {
                    method: "POST",
                    signal: abort?.signal,
                    headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
                    body: JSON.stringify({
                        systemInstruction: { parts: [{ text: system }] },
                        contents,
                        ...(thinking ? { generationConfig: { thinkingConfig: thinking } } : {})
                    })
                });
                const thinking = noThinkingModels.has(model) ? null : thinkingFor(model);
                idle(firstMs);
                let response = await send(thinking);
                let error = response.ok ? null : await response.json().catch(() => ({}));
                if (error && response.status === 400 && thinking && /thinking/i.test(error?.error?.message || "")) {
                    noThinkingModels.add(model); // This model doesn't take the setting: ask again plainly.
                    response = await send(null);
                    error = response.ok ? null : await response.json().catch(() => ({}));
                }
                if (response.ok) {
                    const reply = streaming ? await readStream(response, onPartial, idle) : textOf(await response.json());
                    if (reply) return reply;
                    lastError = "The AI sent an empty reply. Please try again.";
                    continue;
                }
                lastError = geminiErrorText(response.status, error?.error);
                // Whether the next model may help is judged from Google's own words, which are never shown.
                if (response.status === 401 || response.status === 403 || lastError === GEMINI_KEY_BAD
                    || (!TEMPORARY.test(String(error?.error?.message || "").replace(/https?:\/\/\S+/g, " ")) && response.status < 500)) break;
            } catch (e) {
                const net = networkError(e);
                lastError = abort?.signal.aborted ? TIMED_OUT : net.message === OFFLINE ? OFFLINE : geminiErrorText(0, { message: e?.message });
                if (lastError === OFFLINE) break; // No connection: trying the next model would fail the same way.
            } finally {
                clearTimeout(timer);
            }
        }
        throw new Error(lastError);
    }

    const api = { ask, geminiErrorText, attachmentProblem, sseParser, textOf, thinkingFor, MODEL_NAMES, isClaudeKey, claudeMessages, claudeDelta, CLAUDE_MODEL,
        aiName, isOpenRouterKey, openRouterMessages, openRouterErrorText, OPENROUTER_MODELS, appAis, wantsLong, savedKeys, saveKey, clearKeys, sparesText, keysIn, saveSeveral };
    if (typeof module === "object" && module.exports) module.exports = api;
    else { root.KalkiGemini = api; savedKeys(); } // without a key in use, the others are deleted right away
})(typeof window !== "undefined" ? window : globalThis);
