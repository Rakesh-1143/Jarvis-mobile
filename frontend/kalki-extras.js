// Small helpers for the chat page, kept out of script.js: an undo toast, extra buttons on a reply, the "Test key"
// button, the chip that shows the picked attachment, and the once-a-day greeting (Settings → Opt-in greeting).
(() => {
  "use strict";
  const BACKEND = "https://jarvis-backend-s5xl.onrender.com";
  const GREETING_DAY_KEY = "kalki.greeting.lastShown";
  const read = (key, fallback = "") => { try { return localStorage.getItem(key) ?? fallback; } catch (_) { return fallback; } };
  const readJson = (key) => { try { return JSON.parse(localStorage.getItem(key) || "{}") || {}; } catch (_) { return {}; } };

  // ---------- toast with one action button (used for "Undo" after clearing the chat) ----------
  let toastTimer = null;
  function toast(message, actionLabel = "", onAction = null, ms = 5000) {
    document.querySelector(".kalki-toast")?.remove();
    clearTimeout(toastTimer);
    const box = document.createElement("div");
    box.className = "kalki-toast"; box.setAttribute("role", "status");
    const text = document.createElement("span"); text.textContent = message; box.appendChild(text);
    if (actionLabel && typeof onAction === "function") {
      const button = document.createElement("button"); button.type = "button"; button.textContent = actionLabel;
      button.addEventListener("click", () => { clearTimeout(toastTimer); box.remove(); onAction(); });
      box.appendChild(button);
    }
    document.body.appendChild(box);
    toastTimer = setTimeout(() => box.remove(), ms);
  }

  // ---------- a button under the latest reply (for example "Open Alarms & reminders setting") ----------
  function addAction(label, onClick) {
    const last = document.getElementById("chat")?.lastElementChild;
    if (!last) return;
    const button = document.createElement("button");
    button.type = "button"; button.className = "msg-action"; button.textContent = label;
    button.addEventListener("click", onClick);
    last.appendChild(button);
  }

  // ---------- "Test keys": one tiny request with each saved key, through the same AI helper the chat uses ----------
  const keyStatus = document.getElementById("gemini-key-status");
  function setKeyStatus(message, state) {
    if (!keyStatus) return;
    keyStatus.textContent = message;
    keyStatus.classList.toggle("is-saved", state === "saved");
    keyStatus.classList.toggle("is-error", state === "error");
  }
  document.getElementById("test-api-key")?.addEventListener("click", async (event) => {
    const button = event.currentTarget;
    const apiKey = read("jarvis_api_key").trim();
    if (!apiKey) { setKeyStatus("No key saved yet. Paste your Gemini, Claude or OpenRouter key and press Save first.", "error"); return; }
    if (!window.KalkiGemini?.ask) { setKeyStatus("The AI helper did not load. Reload the page and try again.", "error"); return; }
    button.disabled = true;
    const time = new Date().toLocaleTimeString([], { hour: "numeric", minute: "2-digit" }), results = [];
    let failed = false;
    for (const [provider, key] of Object.entries(window.KalkiGemini.savedKeys())) {
      setKeyStatus([...results, `Testing your ${provider} key…`].join(" "), "");
      try {
        await window.KalkiGemini.ask({ apiKey: key, only: true, contents: [{ role: "user", parts: [{ text: "Reply with the word OK." }] }], system: "Reply with the single word OK." });
        results.push(`${provider} key works ✓ (tested ${time}).`);
      } catch (error) {
        failed = true;
        results.push(`${provider} key test failed: ${error?.message || "no reply"}`);
      }
    }
    setKeyStatus(results.join(" "), failed ? "error" : "saved");
    button.disabled = false;
  });

  // ---------- chip with the picked attachment's name; ✕ removes it ----------
  const chip = document.getElementById("attachment-chip");
  let pendingFile = window.kalkiPendingFile || null;
  function renderChip() {
    if (!chip) return;
    chip.replaceChildren();
    chip.hidden = !pendingFile;
    if (!pendingFile) return;
    const name = document.createElement("span"); name.textContent = `📎 ${pendingFile.name || "Attached file"}`;
    const remove = document.createElement("button"); remove.type = "button"; remove.textContent = "✕";
    remove.setAttribute("aria-label", `Remove ${pendingFile.name || "the attached file"}`);
    remove.addEventListener("click", () => {
      const input = document.getElementById("msg"), status = document.getElementById("voice-mode-status");
      if (input && pendingFile && (input.value === `Please look at this file (${pendingFile.name}) and tell me what it says.` || input.value === pendingFile.draft)) input.value = "";
      window.kalkiPendingFile = null;
      if (status) status.textContent = "Attachment removed.";
    });
    chip.append(name, remove);
  }
  // Every place that sets or clears window.kalkiPendingFile (picking a file, sending it) updates the chip.
  try {
    Object.defineProperty(window, "kalkiPendingFile", { configurable: true, get: () => pendingFile, set: (v) => { pendingFile = v || null; renderChip(); } });
  } catch (_) { /* Leave the plain property as it is. */ }
  renderChip();

  // ---------- once-a-day greeting, only when "Opt-in greeting preview" is on in Settings ----------
  function localGreeting(name) {
    const h = new Date().getHours();
    const part = h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
    return `${part}${name ? `, ${name}` : ""}. I’m ready when you are.`;
  }
  let postReply = null; // the chat's "post a KALKI message" function, handed over by script.js through greet()
  async function greet(post) {
    if (typeof post === "function") postReply = post;
    const conv = readJson("kalki.conversation"), prefs = readJson("kalki.preferences");
    if (conv.greetingOptIn !== true || typeof post !== "function") return;
    const today = new Date().toDateString();
    if (read(GREETING_DAY_KEY) === today) return;
    try { localStorage.setItem(GREETING_DAY_KEY, today); } catch (_) { /* Show it anyway. */ }
    const name = String(prefs.name || "").trim().slice(0, 60);
    let text = "";
    try {
      const signal = typeof AbortSignal?.timeout === "function" ? AbortSignal.timeout(3000) : undefined;
      const r = await fetch(`${BACKEND}/api/interaction/greeting-preview`, { method: "POST", signal, headers: { "Content-Type": "application/json" }, body: JSON.stringify({ profile: { displayName: name } }) });
      const d = r.ok ? await r.json() : null;
      // Keep the greeting and the "ready" line; the rest of the preview is about connectors not being used here.
      const preview = (String(d?.preview?.preview || "").match(/[^.]+\./g) || []).slice(0, 2).map((x) => x.trim()).join(" ");
      if (preview) text = new Date().getHours() < 12 ? preview : preview.replace(/^Good morning/, localGreeting("").split(".")[0]);
    } catch (_) { /* Server asleep or offline: use the local greeting. */ }
    post(text || localGreeting(name));
  }

  // ---------- a reply from the Android app (for example a reminder that fired), shown as a KALKI message ----------
  function nativeReply(event) {
    const detail = event?.detail;
    if (typeof detail !== "string" || typeof postReply !== "function") return;
    const text = detail.trim().slice(0, 500);
    if (text) postReply(text);
  }
  window.addEventListener("kalki-native-reply", nativeReply);

  window.KalkiExtras = { toast, addAction, greet };
})();
