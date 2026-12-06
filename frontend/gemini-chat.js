// Gemini chat for the web app, with streaming: the reply appears word by word as Google sends it, instead of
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
     * idle() is called after every chunk so the caller's stall timer starts again.
     */
    async function readStream(response, onPartial, idle = () => {}) {
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        const feed = sseParser();
        let text = "";
        const take = (events) => {
            const added = events.map(textOf).join("");
            if (!added) return;
            text += added;
            onPartial(text);
        };
        try {
            for (;;) {
                const { value, done } = await reader.read();
                idle();
                if (done) { take(feed(decoder.decode(), true)); break; }
                take(feed(decoder.decode(value, { stream: true })));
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

    /**
     * Asks Gemini for a chat reply. options: { apiKey, contents, system, onPartial, fetchImpl, models, stallMs }.
     * Streams when onPartial is given and the browser supports it. Resolves with the full reply text.
     */
    async function ask({ apiKey, contents, system, onPartial = null, fetchImpl = root.fetch, models = MODEL_NAMES, stream = null, stallMs = STALL_MS }) {
        if (!apiKey) throw new Error("API key enter cheyyaledu.");
        const streaming = typeof onPartial === "function" && (stream ?? canStream(fetchImpl));
        let lastError = "AI connection failed.";
        for (const model of models) {
            const abort = typeof AbortController === "function" ? new AbortController() : null;
            let timer = null;
            const idle = () => { clearTimeout(timer); if (abort) timer = setTimeout(() => abort.abort(), stallMs); };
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
                idle();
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
                    lastError = "AI nundi reply raledu.";
                    continue;
                }
                lastError = error?.error?.message || `AI connection failed (${response.status}).`;
                if (!TEMPORARY.test(lastError)) break;
            } catch (e) {
                lastError = abort?.signal.aborted ? "AI reply timed out." : e.message;
            } finally {
                clearTimeout(timer);
            }
        }
        throw new Error(lastError);
    }

    const api = { ask, sseParser, textOf, thinkingFor, MODEL_NAMES };
    if (typeof module === "object" && module.exports) module.exports = api;
    else root.KalkiGemini = api;
})(typeof window !== "undefined" ? window : globalThis);
