// Files shared to KALKI from another app (Android "Share → KALKI"): the app reads the first image, PDF or text file
// and sends it with the share preview. This attaches it to the next message, the same way the + button does
// (window.kalkiPendingFile = { name, mimeType, data }), and writes a one-line question in the composer.
// Nothing is sent until the user presses Send. Works in the browser (window.KalkiShareAttach) and in Node for the tests.
(function (root) {
    "use strict";

    // Most characters of a shared text file sent to the AI with the next message (the composer only gets a question).
    const TEXT_SEND_LIMIT = 8000;
    const KIND_LABEL = { image: "image", pdf: "PDF", text: "text file" };

    const shortName = (name) => { const n = String(name || "").replace(/\s+/g, " ").trim() || "shared file"; return n.length > 80 ? `${n.slice(0, 77)}…` : n; };

    /** UTF-8 text as base64, like FileReader gives for a picked .txt file. */
    function textToBase64(text) {
        const bytes = new TextEncoder().encode(text);
        let binary = "";
        for (let i = 0; i < bytes.length; i += 0x8000) binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
        return root.btoa(binary);
    }

    /**
     * What to do with a share preview's content. Returns null when the share has no file content, or
     * { file, draft, status } to attach, or { problem } to show instead. problemFor(mimeType, name) says why the
     * AI in use can't read a type ("" when it can).
     */
    function plan(detail, problemFor = () => "") {
        const skipped = detail?.contentSkipped;
        if (skipped) {
            const mb = Math.round((Number(skipped.limitBytes) || 0) / (1024 * 1024));
            return { problem: `${shortName(skipped.name)} is too big for KALKI to read here (the limit is ${mb || 4} MB). Only its name was shared.` };
        }
        const c = detail?.content;
        if (!c || !KIND_LABEL[c.kind]) return null;
        const name = shortName(c.name);
        const problem = problemFor(c.mimeType, name);
        if (problem) return { problem: `${problem} The file was not attached.` };
        let data = "", cut = false;
        if (c.kind === "text") {
            const text = String(c.text || "");
            if (!text.trim()) return { problem: `${name} is empty, so there is nothing for KALKI to read.` };
            cut = text.length > TEXT_SEND_LIMIT || c.truncated === true;
            data = textToBase64(text.slice(0, TEXT_SEND_LIMIT));
        } else {
            data = String(c.base64 || "");
            if (!data) return null;
        }
        const label = KIND_LABEL[c.kind];
        const draft = `Here's a shared ${label}: ${name}. What would you like me to do with it?`;
        const status = cut
            ? `📎 ${name} attached (the first ${TEXT_SEND_LIMIT.toLocaleString("en-US")} characters). Edit the question if you like, then press Send.`
            : `📎 ${name} attached. Edit the question if you like, then press Send.`;
        return { file: { name, mimeType: c.mimeType, data, draft, source: "share" }, draft, status };
    }

    function install(doc) {
        const statusLine = () => doc.getElementById("voice-mode-status");
        const say = (text) => { const s = statusLine(); if (s) s.textContent = text; };
        root.addEventListener("kalki-share", (event) => {
            const ai = root.KalkiGemini;
            const key = (() => { try { return root.localStorage.getItem("jarvis_api_key") || ""; } catch (_) { return ""; } })().trim();
            // With no key saved yet the type is checked when the message is sent.
            const result = plan(event.detail, (type, name) => (key && ai?.attachmentProblem ? ai.attachmentProblem(type, key, name) : ""));
            if (!result) return;
            const summary = doc.getElementById("share-summary");
            if (result.problem) {
                say(result.problem);
                if (summary) summary.textContent = result.problem;
                return;
            }
            root.kalkiPendingFile = result.file;
            const input = doc.getElementById("msg");
            // Keep anything the user had already typed; otherwise suggest a question about the file.
            if (input && !input.value.trim()) input.value = result.draft;
            if (summary) summary.textContent = `${result.file.name} is attached to your next message.`;
            say(result.status);
        });
    }

    /** The share actions' "Content:" line when the shared file is still attached. */
    function contentLine(shared) {
        const file = root.kalkiPendingFile;
        const name = shared?.content?.name && shortName(shared.content.name);
        return file?.source === "share" && name && file.name === name ? `Content: the attached file ${name}` : "";
    }

    const api = { plan, contentLine, textToBase64, TEXT_SEND_LIMIT };
    if (typeof module === "object" && module.exports) module.exports = api;
    else {
        root.KalkiShareAttach = api;
        const doc = root.document;
        // script.js sets up its share preview on DOMContentLoaded and writes "Received <type>" in the summary. This file
        // loads after it, so installing on DOMContentLoaded too puts this listener after that one: its summary wins.
        if (doc && doc.readyState === "loading") doc.addEventListener("DOMContentLoaded", () => install(doc), { once: true });
        else if (doc) install(doc);
    }
})(typeof window !== "undefined" ? window : globalThis);
