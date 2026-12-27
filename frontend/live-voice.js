// The spoken conversation with Jarvis, live in the chat: the owner's words while they are said and the answer while it is
// spoken. The Android app sends "jarvis-native-voice" events (PageVoice.java) for "Hey Jarvis" and for real-time talk, which
// the page's microphone opens when the app can (a Gemini key and internet). Without it script.js listens and answers in turns
// and shows its words here too. These bubbles are only shown: they are not saved and not sent to the AI later.
(() => {
    "use strict";
    const MOST = 40; // bubbles kept on the page
    const TAIL = 25; // the voice tells where it is word by word: so many letters left over at the end were spoken too
    const native = () => window.JarvisNative || null;
    const STATUS = {
        listening: "Listening… just talk. Tap ⏹ to stop.",
        thinking: "Heard you. Jarvis is thinking…",
        speaking: "Jarvis is talking. You can talk over it."
    };

    let ui = null; // { status(message, active, now), hush() }: from script.js
    let talking = false, shown = ""; // real-time talk is on; what the status line says
    // The exchange on the screen: the owner's bubble, the answer's, the answer's sentences, and whether it is over.
    let mine = null, answer = null, said = [], over = false;

    const alive = (bubble) => Boolean(bubble && bubble.box.isConnected);
    const plain = (text) => String(text || "").toLowerCase().replace(/[^\p{L}\p{M}\p{N}]+/gu, "");

    function bubble(owner, before) {
        const chat = document.getElementById("chat");
        if (!chat) return null;
        const part = (tag, name, text = "") => { const e = document.createElement(tag); e.className = name; e.textContent = text; return e; };
        const box = part("div", owner ? "msg user live" : "msg live"), text = part("span", "live-now"), ahead = part("span", "live-ahead");
        box.setAttribute("aria-live", "off"); // it is heard already
        box.append(part("strong", "", owner ? "YOU: " : "KALKI: "), text, ahead);
        chat.insertBefore(box, before && alive(before) ? before.box : null);
        document.body.classList.add("has-conversation");
        const old = chat.querySelectorAll(".live-now");
        if (old.length > MOST) old[0].parentNode.remove();
        window.KalkiExtras?.showNewest(true);
        return { box, text, ahead };
    }

    /** Nothing more is coming in this exchange (until the service sends the owner's last words late). */
    function settle() {
        for (const b of [mine, answer]) if (alive(b)) b.box.classList.remove("live");
        if (alive(answer) && answer.ahead.textContent.length <= TAIL) { answer.text.textContent += answer.ahead.textContent; answer.ahead.textContent = ""; }
        over = alive(mine) || alive(answer);
    }

    /** The next words begin a new exchange. */
    function finish() {
        settle();
        mine = answer = null; said = []; over = false;
    }

    /** What the owner has said so far. */
    function words(text) {
        if (!plain(text)) return;
        // The service may send the last words, or all of them, only after the answer has begun. Other words are a new exchange.
        if (over || alive(mine) && alive(answer) && !plain(text).startsWith(plain(mine.text.textContent))) finish();
        if (!alive(mine)) mine = bubble(true, answer);
        if (mine) mine.text.textContent = String(text);
        window.KalkiExtras?.showNewest();
    }

    /** All the words of a command. In real-time talk these are a job for the phone in Jarvis's words: the owner's own stay. */
    function heard(text) {
        if (talking && alive(mine) && !over) return;
        if (alive(answer)) finish();
        words(text);
    }

    /** Jarvis says this; its voice has got to the letter to (-1 = it doesn't tell). Longer than before = the same sentence growing. */
    function saying(text, to) {
        const now = String(text || "");
        if (!plain(now)) return;
        if (over) finish();
        if (!alive(answer)) { answer = bubble(false); said = []; }
        if (!answer) return;
        const last = said[said.length - 1];
        if (last !== undefined && (now.startsWith(last) || last.startsWith(now))) said[said.length - 1] = now; else said.push(now);
        const at = to >= 0 && to < now.length ? to : now.length;
        answer.text.textContent = said.slice(0, -1).concat(now.slice(0, at)).join(" ");
        answer.ahead.textContent = now.slice(at);
        if (talking) show("speaking");
        window.KalkiExtras?.showNewest();
    }

    function show(what) {
        if (shown === what) return;
        shown = what;
        ui?.status(STATUS[what] || "Voice conversation stopped.", Boolean(STATUS[what]), what);
    }

    function state(name, talk) {
        if (name === "Listening" || name === "Ready" || name === "Waiting") settle();
        const was = talking;
        talking = Boolean(talk);
        if (talking) show({ Thinking: "thinking", Speaking: "speaking" }[name] || "listening");
        else if (was) show("");
    }

    /** The microphone button. True when the app's real-time talk takes it; else script.js listens itself. */
    function toggle() {
        const app = native();
        try {
            if (talking) { talking = false; show(""); app?.stopTalk?.(); return true; }
            if (typeof app?.startTalk !== "function" || app.startTalk() !== true) return false;
        } catch (_) { return false; }
        ui?.hush();
        talking = true;
        show("listening");
        return true;
    }

    /** Takes away words that came to nothing, or that the chat now shows itself. */
    function clear() {
        if (alive(mine) && !alive(answer)) mine.box.remove();
        finish();
        const chat = document.getElementById("chat");
        document.body.classList.toggle("has-conversation", Boolean(chat?.lastElementChild));
    }

    window.addEventListener("jarvis-native-voice", (event) => {
        let data = {};
        try { data = JSON.parse(event.detail || "{}"); } catch (_) { return; }
        if (data.type === "words") words(data.text);
        else if (data.type === "heard") heard(data.text);
        else if (data.type === "saying") saying(data.text, Number(data.to ?? -1));
        else if (data.type === "state") state(data.state, data.talk);
    });

    /**
     * The phone's own speech recognizer with the browser's interface, for script.js: the app's page has no working Web Speech
     * API. Null in a browser, or when the phone has none.
     */
    function recognition() {
        const bridge = window.JarvisNative;
        if (!bridge || typeof bridge.startListening !== "function") return null;
        try { if (typeof bridge.speechAvailable === "function" && !bridge.speechAvailable()) return null; } catch (_) { return null; }
        const rec = { lang: "en-IN", continuous: false, interimResults: true, onstart: null, onresult: null, onerror: null, onend: null,
            start() { bridge.startListening(this.lang || "en-IN"); },
            stop() { bridge.stopListening(); } };
        window.addEventListener("jarvis-native-speech", (event) => {
            let data = {};
            try { data = JSON.parse(event.detail || "{}"); } catch (_) { return; }
            if (data.type === "start") rec.onstart?.();
            else if (data.type === "result" || data.type === "partial") rec.onresult?.({ results: [Object.assign([{ transcript: data.text || "" }], { isFinal: data.type === "result" })] });
            else if (data.type === "error") rec.onerror?.({ error: data.error || "unknown" });
            else if (data.type === "end") rec.onend?.();
        });
        return rec;
    }

    /** script.js is ready: from now on the app needn't lay the words over this page. */
    function connect(hooks) {
        ui = hooks;
        try { native()?.showsVoice?.(); } catch (_) { /* an older app */ }
        if (talking) { shown = ""; show("listening"); }
    }

    window.KalkiLiveVoice = { connect, toggle, words, clear, recognition };
})();
