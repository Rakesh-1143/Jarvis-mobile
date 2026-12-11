// AI chat for the web app (the user's own Gemini or Claude key), with streaming: the reply appears word by word as Google sends it, instead of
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

    async function askClaude({ apiKey, contents, system, onPartial, fetchImpl, streaming, stallMs }) {
        const abort = typeof AbortController === "function" ? new AbortController() : null;
        let timer = null;
        const idle = () => { clearTimeout(timer); if (abort) timer = setTimeout(() => abort.abort(), stallMs); };
        try {
            idle();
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
            if (abort?.signal.aborted) throw new Error("AI reply timed out.");
            throw networkError(e);
        } finally {
            clearTimeout(timer);
        }
    }

    // fetch() rejects with a TypeError ("Failed to fetch", "Load failed", "NetworkError...") when there is no connection.
    const OFFLINE = "You’re offline. Check your connection and try again.";
    function networkError(e) {
        const offline = typeof navigator !== "undefined" && navigator && navigator.onLine === false;
        return offline || (e && e.name === "TypeError" && /fetch|network|load failed/i.test(e.message || "")) ? new Error(OFFLINE) : e;
    }

    // File types each provider reads (Gemini inline_data; Claude image/document blocks, text files turned into text here).
    const GEMINI_TYPES = /^(image\/(png|jpeg|webp|heic|heif)|application\/pdf|text\/(plain|csv|html|markdown|xml|css|javascript|rtf))$/;
    const CLAUDE_TYPES = /^(image\/(png|jpeg|gif|webp)|application\/pdf|text\/[\w.+-]+)$/;

    /** Why this file can't go to the AI behind apiKey, or "" when it can. */
    function attachmentProblem(mimeType, apiKey, name = "") {
        const type = String(mimeType || "").toLowerCase();
        const claude = isClaudeKey(apiKey);
        if ((claude ? CLAUDE_TYPES : GEMINI_TYPES).test(type)) return "";
        const what = name ? `${name} (${type || "unknown type"})` : (type || "this file type");
        const hint = /^image\/hei[cf]$/.test(type) ? " Share it as JPEG or PNG, or use a Gemini key." : " Images, PDF and text files work.";
        return `${claude ? "Claude" : "Gemini"} can't read ${what}.${hint}`;
    }

    /** The first attached file in the turns that the provider can't read, as a message; "" when all are fine. */
    function contentsProblem(contents, apiKey) {
        for (const turn of contents || []) for (const p of turn.parts || []) {
            const problem = p.inlineData ? attachmentProblem(p.inlineData.mimeType, apiKey) : "";
            if (problem) return `${problem} Nothing was sent.`;
        }
        return "";
    }

    /**
     * Asks Gemini (or Claude, for an "sk-ant-" key) for a chat reply. options: { apiKey, contents, system, onPartial, fetchImpl, models, stallMs }.
     * Streams when onPartial is given and the browser supports it. Resolves with the full reply text.
     */
    async function ask({ apiKey, contents, system, onPartial = null, fetchImpl = root.fetch, models = MODEL_NAMES, stream = null, stallMs = STALL_MS }) {
        if (!apiKey) throw new Error("No AI key is set. Add your Gemini or Claude key in Settings.");
        const problem = contentsProblem(contents, apiKey);
        if (problem) throw new Error(problem);
        const streaming = typeof onPartial === "function" && (stream ?? canStream(fetchImpl));
        if (isClaudeKey(apiKey)) return askClaude({ apiKey, contents, system, onPartial, fetchImpl, streaming, stallMs });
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
                    lastError = "The AI sent an empty reply. Please try again.";
                    continue;
                }
                lastError = error?.error?.message || `AI connection failed (${response.status}).`;
                if (!TEMPORARY.test(lastError)) break;
            } catch (e) {
                lastError = abort?.signal.aborted ? "AI reply timed out." : networkError(e).message;
                if (lastError === OFFLINE) break; // No connection: trying the next model would fail the same way.
            } finally {
                clearTimeout(timer);
            }
        }
        throw new Error(lastError);
    }

    const api = { ask, attachmentProblem, sseParser, textOf, thinkingFor, MODEL_NAMES, isClaudeKey, claudeMessages, claudeDelta, CLAUDE_MODEL };
    if (typeof module === "object" && module.exports) module.exports = api;
    else root.KalkiGemini = api;
})(typeof window !== "undefined" ? window : globalThis);
