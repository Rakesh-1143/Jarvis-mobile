// The home page before a conversation: the greeting with the saved name, and buttons that open the Android app's own screens.
(() => {
    "use strict";
    const $ = (id) => document.getElementById(id);
    const app = () => window.JarvisNative || null;
    const say = (text) => window.KalkiExtras?.toast(text);

    function greet() {
        let name = "";
        try { name = String(JSON.parse(localStorage.getItem("kalki.preferences") || "{}")?.name || "").trim().slice(0, 40); } catch (_) { /* storage blocked: no name */ }
        const hour = new Date().getHours(), part = hour < 4 ? "Hello" : hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening";
        if ($("greeting")) $("greeting").textContent = name ? `${part}, ${name}` : part;
    }

    /** "open your eyes", "translate live": the app opens the screen, or says what is missing for it. */
    function open(words) {
        let answer = {};
        try { answer = JSON.parse(app()?.runCommand?.(words) || "{}"); } catch (_) { /* an older app */ }
        say(answer.handled ? answer.say : "This needs the newest KALKI app.");
    }

    const inApp = typeof app()?.runCommand === "function";
    for (const button of document.querySelectorAll("[data-open]")) {
        const what = button.dataset.open;
        button.hidden = what === "photo" ? false : !inApp;
        button.addEventListener("click", () => {
            if (what === "photo") $("img-input")?.click();
            else if (what === "setup") app()?.openAssistantSetup?.();
            else open(what);
        });
    }
    // Things to say that only the phone can do are shown in the app, the others in a browser.
    for (const line of document.querySelectorAll("[data-where]")) { if ((line.dataset.where === "app") === inApp) line.hidden = false; else line.remove(); }
    for (const back of document.querySelectorAll(".surface-back")) back.addEventListener("click", () => $("back-to-chat-link")?.click());

    /** The line under the name: what KALKI is doing now. */
    let thinking = false;
    function status() {
        const voice = window.kalkiVoiceState || {}, off = navigator.onLine === false;
        const now = voice.listening ? "Listening" : voice.processing || thinking ? "Thinking" : voice.active ? "Talking" : "";
        document.body.dataset.status = now ? "busy" : off ? "offline" : "ready";
        const line = document.querySelector(".status-text");
        if (line) line.textContent = now || (off ? "No internet" : "Ready to help");
    }
    window.addEventListener("kalki:voice-state", status);
    window.addEventListener("kalki:assistant-state", (event) => { thinking = event.detail?.state === "solving"; status(); });
    for (const change of ["online", "offline"]) window.addEventListener(change, status);

    status();
    greet();
    document.addEventListener("visibilitychange", () => { if (!document.hidden) greet(); }); // back in the evening, or with a new name
})();
