window.kalkiAssistantState = window.kalkiAssistantState || "idle";
window.kalkiVoiceState = window.kalkiVoiceState || { active: false, listening: false, processing: false, status: "" };
function publishKalkiAssistantState(state) {
    window.kalkiAssistantState = state;
    window.dispatchEvent(new CustomEvent("kalki:assistant-state", { detail: { state } }));
}

document.addEventListener("DOMContentLoaded", () => {
    const chatBox = document.getElementById("chat");
    const messageInput = document.getElementById("msg");
    const sendButton = document.getElementById("send");
    const clearButton = document.getElementById("clear-btn");
    const micButton = document.getElementById("mic-btn");
    const settingsToggle = document.getElementById("settings-toggle");
    const voiceSettings = document.getElementById("voice-settings");
    const apiKeyInput = document.getElementById("gemini-api-key");
    const apiKeyStatus = document.getElementById("gemini-key-status");
    const apiKeySettings = document.getElementById("gemini-api-settings");
    const saveApiKeyButton = document.getElementById("save-api-key");
    const clearApiKeyButton = document.getElementById("clear-api-key");
    const ttsAutoRead = document.getElementById("tts-auto-read");
    const ttsStopButton = document.getElementById("tts-stop-button");
    const ttsStatus = document.getElementById("tts-status");
    const ttsVoiceSelect = document.getElementById("tts-voice-select");
    const ttsVoiceHelp = document.getElementById("tts-voice-help");
    const voiceInputLanguage = document.getElementById("voice-input-language");
    const voiceModeStatus = document.getElementById("voice-mode-status");
    const desktopPairCodeInput = document.getElementById("desktop-pair-code");
    const desktopPairButton = document.getElementById("desktop-pair-button");
    const desktopUnpairButton = document.getElementById("desktop-unpair-button");
    const desktopAgentStatus = document.getElementById("desktop-agent-status");

    const MEMORY_KEY = "jarvis_chat_memory";
    const TTS_AUTO_READ_KEY = "kalki.tts.autoRead";
    const TTS_VOICE_KEY = "kalki.tts.voiceURI";
    const VOICE_INPUT_LANGUAGE_KEY = "kalki.voice.inputLanguage";
    const VOICE_STOP_PHRASES = new Set([
        "stop", "stop voice", "stop voice chat", "stop voice mode", "stop listening", "stop talking", "end voice chat", "end conversation", "voice off", "turn off voice", "turn off voice chat", "pause voice", "pause voice chat", "cancel voice", "cancel voice chat", "quit voice", "quit voice chat", "goodbye", "that's all", "that's enough",
        "aapu", "aapeyi", "aapey", "aapandi", "voice aapu", "voice aapeyi", "voice aapey", "voice aapandi", "chaalu", "chalu",
        "ఆపు", "ఆపేయి", "ఆపండి", "చాలు", "వాయిస్ ఆపు", "వాయిస్ ఆపేయి", "వాయిస్ ఆపండి", "మాట్లాడటం ఆపు", "మాట్లాడడం ఆపండి", "వినడం ఆపు", "వినడం ఆపండి"
    ]);
    const DESKTOP_AGENT_URL = "http://127.0.0.1:43187";
    let activeUtterance = null;
    let activeSpeakButton = null;
    let voiceConversationActive = false;
    let voiceTurnPending = false;
    let recognitionStarting = false;
    let voiceRestartTimer = null, voiceNetErrors = 0; // network/busy recognizer errors in a row
    const API_KEY_STORAGE = "jarvis_api_key";
    const BACKEND_HEALTH_URL = "https://jarvis-backend-s5xl.onrender.com/api/health";
    const BACKEND_COMMAND_URL = "https://jarvis-backend-s5xl.onrender.com/api/command";
    function conversationPreferences() { try { return Object.assign({}, JSON.parse(localStorage.getItem("kalki.preferences") || "{}"), JSON.parse(localStorage.getItem("kalki.conversation") || "{}")); } catch (_) { return {}; } }
    // Whether to ask back first ("send a message": to whom?), and the tone for the AI. Worked out in this page: asking the
    // server made every reply wait up to 2.5 seconds and sent the chat there.
    function analyzeInteraction(text) {
        try { const p = conversationPreferences(); return window.KalkiInteraction.analyze({ text, messages: readMemory().slice(-12), profile: { displayName: p.name || "", language: p.language || "auto", responseStyle: p.style || "short" }, preferences: { askFollowUps: p.followUps !== false } }); } catch (_) { return null; }
    }

    async function sendBackendCommand(text) {
        // The personal key (Connectors → Personal key) unlocks owner-only answers such as Gmail and Calendar.
        let personalKey = "";
        try { personalKey = localStorage.getItem("kalki.personalKey") || ""; } catch (_) { /* storage blocked: public tools still work */ }
        const response = await (window.KalkiBackend ? window.KalkiBackend.fetch : fetch)(BACKEND_COMMAND_URL, {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-Jarvis-Key": personalKey },
            body: JSON.stringify({ text, ...(window.KalkiRouter.requestContext?.(conversationPreferences()) || {}) })
        });
        const data = await response.json().catch(() => ({}));
        if (!response.ok || !data.ok) throw Object.assign(new Error(data.message || "Backend command bridge unavailable."), { status: response.status, fromServer: Boolean(data.message) });
        return data.result || {};
    }

    async function checkBackendStatus() {
        try {
            await fetch(BACKEND_HEALTH_URL, { cache: "no-store" });
        } catch (_) {
            // Keep connection diagnostics out of the conversation surface.
        }
    }

    let recognition = null;
    let isListening = false;

    function readMemory() {
        try {
            return JSON.parse(localStorage.getItem(MEMORY_KEY) || "[]");
        } catch (error) {
            return [];
        }
    }

    function saveMemory(memory) {
        localStorage.setItem(
            MEMORY_KEY,
            JSON.stringify(memory.slice(-30))
        );
    }

    function addToMemory(sender, text, type, from) {
        const memory = readMemory();
        memory.push({ sender, text, type, from });
        saveMemory(memory);
    }

    /** The words of a reply, formatted (rich-text.js). writing: more of it is still coming. */
    function writeReply(message, text, writing = false) {
        const box = message.querySelector(".msg-text") || message.appendChild(Object.assign(document.createElement("div"), { className: "msg-text" }));
        if (window.KalkiText) window.KalkiText.render(box, text, writing); else box.textContent = text;
    }

    function showMessage(sender, text, type, save = true, from = type === "ai" ? "app" : undefined, spoken = false) { // from: "ai", "app" or "job" (phone-honesty.js)
        if (!chatBox) return;

        const message = document.createElement("div");
        message.className = type === "user" ? "msg user" : sender === "SYSTEM" ? "msg notice" : "msg";

        const senderElement = document.createElement("strong");
        const displaySender = sender === "J.A.R.V.I.S" ? "KALKI" : sender;
        senderElement.textContent = `${displaySender}: `;

        message.appendChild(senderElement);
        if (type === "user") message.appendChild(document.createTextNode(text)); // the owner's own words stay as typed
        else writeReply(message, text);
        const canSpeak = type === "ai" && sender !== "SYSTEM" && sender !== "YOU";
        let speakButton = null;
        if (canSpeak) {
            speakButton = document.createElement("button");
            speakButton.type = "button";
            speakButton.className = "speak-button";
            speakButton.textContent = "Read aloud";
            speakButton.setAttribute("aria-label", `Read ${displaySender}'s reply aloud`);
            speakButton.setAttribute("aria-pressed", "false");
            speakButton.addEventListener("click", () => {
                if (activeSpeakButton === speakButton && (nativeSpeaking || window.speechSynthesis?.speaking)) stopSpeaking();
                else speak(text, speakButton);
            });
            message.appendChild(speakButton);
        }

        chatBox.appendChild(message);
        document.body.classList.toggle("has-conversation", chatBox.children.length > 0);
        window.KalkiExtras?.showNewest(true);
        if (save) addToMemory(sender, text, type, from);
        if (spoken) { if (nativeSpeaking) markSpeaking(speakButton); } // its voice began while it was still being written
        else if (save && canSpeak && from !== "job" && readsAloud()) speak(text, speakButton);
    }

    function loadSavedChat() {
        const memory = readMemory();
        const transientStatus = new Set([
            "System online. AI brain ready.",
            "Secure backend and WhatsApp bridge online. Explicit commands only.",
            "Backend online. WhatsApp bridge is not connected.",
            "Backend connection unavailable. Local AI mode active."
        ]);
        memory.forEach((item) => {
            if (transientStatus.has(String(item.text || "").trim())) return;
            const sender = item.sender === "J.A.R.V.I.S" ? "KALKI" : item.sender;
            showMessage(sender || "KALKI", item.text || "", item.type || "ai", false);
        });
    }

    function getApiKey() {
        try { return (localStorage.getItem(API_KEY_STORAGE) || "").trim(); }
        catch (_) { return ""; }
    }
    const hasAi = () => Boolean(getApiKey() || window.KalkiGemini?.appAis?.()); // a key saved here, or in the app's Jarvis setup

    function setApiKeyStatus(message, state = "") {
        if (!apiKeyStatus) return;
        apiKeyStatus.textContent = message;
        apiKeyStatus.classList.toggle("is-saved", state === "saved");
        apiKeyStatus.classList.toggle("is-error", state === "error");
    }

    function refreshApiKeyStatus() {
        if (apiKeyInput) apiKeyInput.value = ""; // Never place a saved secret back into the visible field.
        const inApp = window.KalkiGemini?.appAis?.();
        setApiKeyStatus(inApp ? `The chat uses the keys saved in Jarvis setup: ${inApp}. When one is busy, the next one answers.` : getApiKey()
            ? `${window.KalkiGemini?.aiName?.(getApiKey()) || "AI"} key saved locally · not verified yet.${window.KalkiGemini?.sparesText?.() || ""}`
            : "No key saved on this device.", hasAi() ? "saved" : "");
    }

    function saveApiKey() {
        const value = apiKeyInput?.value.trim() || "";
        if (!value) {
            setApiKeyStatus("Paste your Gemini, Claude or OpenRouter API key first. Nothing was saved.", "error");
            apiKeyInput?.focus();
            return;
        }
        if (window.KalkiGemini.saveSeveral?.(value, setApiKeyStatus)) { if (apiKeyInput) apiKeyInput.value = ""; return; } // all the keys pasted at once
        // Shape check only. This neither contacts the AI service nor authenticates the key.
        const plausibleGeminiKey = /^(?:AIza[A-Za-z0-9_-]{20,96}|AQ\.[A-Za-z0-9_-]{20,96})$/.test(value);
        const plausibleClaudeKey = /^sk-ant-(?!admin)[A-Za-z0-9_-]{20,200}$/.test(value);
        const plausibleOpenRouterKey = /^sk-or-[A-Za-z0-9_-]{20,200}$/.test(value);
        if (!plausibleGeminiKey && !plausibleClaudeKey && !plausibleOpenRouterKey) {
            setApiKeyStatus("Use a Gemini key (AIza… or AQ.…), a Claude API key (sk-ant-…) or an OpenRouter key (sk-or-…). This local format check does not verify the key with Google, Anthropic or OpenRouter. Nothing was saved.", "error");
            apiKeyInput?.focus();
            return;
        }
        try {
            window.KalkiGemini.saveKey(value); // used first from now on; the other AIs' keys stay and answer when it fails
            if (apiKeyInput) apiKeyInput.value = "";
            const [ai, company] = plausibleClaudeKey ? ["Claude", "Anthropic"] : plausibleOpenRouterKey ? ["OpenRouter", "OpenRouter"] : ["Gemini", "Google"];
            setApiKeyStatus(`${ai} key saved locally · format looks plausible only; ${company} has not verified it.${window.KalkiGemini.sparesText()}`, "saved");
        } catch (_) {
            setApiKeyStatus("Could not save in this browser. Check device storage settings and try again.", "error");
        }
    }

    function clearApiKey() {
        try { window.KalkiGemini.clearKeys(); }
        catch (_) { setApiKeyStatus("Could not clear browser-local storage.", "error"); return; }
        if (apiKeyInput) apiKeyInput.value = "";
        setApiKeyStatus("Saved keys cleared from this browser/device.");
    }

    function openApiKeySettings() {
        if (voiceSettings) voiceSettings.hidden = false;
        if (settingsToggle) settingsToggle.setAttribute("aria-expanded", "true");
        document.body.classList.add("menu-open");
        setApiKeyStatus("Your own Gemini, Claude or OpenRouter API key is required for AI chat replies. Add it here to continue.", "error");
        window.setTimeout(() => {
            apiKeySettings?.scrollIntoView({ behavior: "smooth", block: "center" });
            apiKeyInput?.focus({ preventScroll: true });
        }, 180);
    }

    // The AI's instructions come from Settings (name, language, style) on this device; the server's analysis only adds hints.
    function systemPrompt(prefs, interaction) {
        const name = String(prefs.name || "").trim().slice(0, 60);
        const language = { english: "Always answer in English.", telugu: "Always answer in Telugu (తెలుగు script).", teluglish: "Always answer in Teluglish: Telugu words written in English letters, mixed naturally with English." }[prefs.language]
            || "Answer in the language the user writes in; use Telugu/Teluglish naturally when the user does.";
        const style = (prefs.style || interaction?.guidance?.style) === "detailed" ? "Give a helpful, complete explanation." : "Keep replies short and direct, like a friend talking.";
        const extra = interaction?.guidance?.tone && (!prefs.language || prefs.language === "auto") ? ` ${interaction.guidance.tone}` : "";
        return `You are KALKI, a warm personal assistant who speaks naturally like a helpful friend, not a robotic list generator. ${name ? `The user's name is ${name}; call them ${name} now and then.` : ""} ${language} ${style}${extra} Acknowledge statements, show empathy for emotions, ${prefs.followUps === false ? "do not ask follow-up questions unless the request cannot be answered," : "ask at most one relevant follow-up when useful,"} and offer one sensible next step. Never invent calendar, task, weather, connector, or memory facts. Never claim durable memory beyond the conversation supplied. ${window.KalkiPhone?.rules() || ""}`;
    }

    // Gemini reply for the chat (frontend/gemini-chat.js). onPartial gets the text so far while it streams in.
    async function askGemini(interaction = null, onPartial = null, long = false) {
        const contents = window.KalkiPhone.contents(readMemory());
        const file = window.kalkiPendingFile; // picked with the + button: it is sent with this message
        window.kalkiPendingFile = null;
        if (file && contents.length && contents[contents.length - 1].role === "user") {
            contents[contents.length - 1].parts.push({ inlineData: { mimeType: file.mimeType, data: file.data } });
        }
        return window.KalkiGemini.ask({ apiKey: getApiKey(), contents, system: systemPrompt(conversationPreferences(), interaction), onPartial, long });
    }

    function resetSpeakButton() {
        if (activeSpeakButton?.isConnected) {
            activeSpeakButton.textContent = "Read aloud";
            activeSpeakButton.setAttribute("aria-pressed", "false");
        }
        activeSpeakButton = null;
        activeUtterance = null;
    }

    // Android app: speak replies with the phone's native text-to-speech.
    const hasNativeTts = () => typeof window.JarvisNative?.speak === "function";
    let nativeSpeaking = false;
    window.addEventListener("jarvis-native-speech", (event) => {
        let data = {};
        try { data = JSON.parse(event.detail || "{}"); } catch (_) { return; }
        if (data.type !== "tts-end" || !nativeSpeaking) return;
        nativeSpeaking = false;
        resetSpeakButton();
        if (voiceConversationActive) scheduleVoiceListening(550);
    });

    function stopSpeaking(resumeVoice = true) {
        if (nativeSpeaking) { nativeSpeaking = false; try { window.JarvisNative.stopSpeaking(); } catch (_) { /* Bridge unavailable. */ } }
        if ("speechSynthesis" in window) window.speechSynthesis.cancel();
        resetSpeakButton();
        if (resumeVoice && voiceConversationActive) scheduleVoiceListening(350);
    }

    const readsAloud = () => Boolean(ttsAutoRead?.checked || voiceConversationActive);
    function markSpeaking(button) {
        activeSpeakButton = button;
        if (button) { button.textContent = "Stop reading"; button.setAttribute("aria-pressed", "true"); }
    }

    function speak(text, button = null) {
        if (hasNativeTts()) {
            stopSpeaking(false);
            if (voiceConversationActive && isListening && recognition) {
                try { recognition.stop(); } catch (_) { /* Already stopped. */ }
            }
            const telugu = /[\u0C00-\u0C7F]/.test(String(text));
            nativeSpeaking = true;
            markSpeaking(button);
            window.JarvisNative.speak(String(text), telugu ? "te-IN" : (voiceInputLanguage?.value || "en-IN"));
            return;
        }
        if (!("speechSynthesis" in window) || !("SpeechSynthesisUtterance" in window)) {
            if (ttsStatus) ttsStatus.textContent = "Text-to-speech is not supported by this browser.";
            if (voiceConversationActive) scheduleVoiceListening(500);
            return;
        }
        stopSpeaking(false);
        if (voiceConversationActive && isListening && recognition) {
            try { recognition.stop(); } catch (_) { /* Already stopped by the browser. */ }
        }
        const utterance = new SpeechSynthesisUtterance(String(text));
        const voices = window.speechSynthesis.getVoices();
        const selectedVoice = getSelectedTtsVoice(voices);
        if (selectedVoice) {
            utterance.voice = selectedVoice;
            utterance.lang = selectedVoice.lang || "en-IN";
        } else {
            const hasTeluguScript = Array.from(String(text)).some((character) => {
                const codePoint = character.codePointAt(0) || 0;
                return codePoint >= 0x0C00 && codePoint <= 0x0C7F;
            });
            utterance.lang = hasTeluguScript ? "te-IN" : "en-IN";
        }
        utterance.rate = 0.96;
        activeUtterance = utterance;
        markSpeaking(button);
        utterance.onend = () => {
            if (activeUtterance !== utterance) return;
            resetSpeakButton();
            if (voiceConversationActive) scheduleVoiceListening(550);
        };
        utterance.onerror = () => {
            if (activeUtterance !== utterance) return;
            resetSpeakButton();
            if (voiceConversationActive) scheduleVoiceListening(700);
        };
        window.speechSynthesis.speak(utterance);
    }

    // Command words and WhatsApp phrasing live in command-router.js (plain functions, unit-tested).
    const { detectSkill, normalizeVoiceStopPhrase, detectEverydayTool, normalizeCommand, isExplicitAction, isExplicitToolRequest, parseWhatsAppSend } = window.KalkiRouter;

    // In the Android app, window.open() would load the page inside KALKI itself.
    // Navigating instead lets the app hand the link to YouTube/the browser.
    function openLink(url) {
        if (window.JarvisNative) window.location.href = url;
        else window.open(url, "_blank", "noopener");
    }

    function openWhatsApp() {
        // Non-HTTP scheme is handled by the Android wrapper and cannot send a message.
        const whatsappUrl = "whatsapp://send";
        showMessage("J.A.R.V.I.S", "Opening WhatsApp. No message was sent.", "ai");
        window.location.href = whatsappUrl;
    }
    function sendWhatsAppDraft(candidates) {
        const { to, message } = candidates[0];
        const digits = to.replace(/[\s()+-]/g, "");
        const text = encodeURIComponent(message);
        if (voiceConversationActive) stopVoiceConversation(true, "Voice chat stopped while opening WhatsApp.");
        if (/^\d{7,15}$/.test(digits)) {
            // 10-digit numbers are treated as Indian (+91) numbers.
            const number = digits.length === 10 ? `91${digits}` : digits;
            showMessage("J.A.R.V.I.S", `Opening WhatsApp chat with +${number}. "${message}" is typed. Tap Send to send it.`, "ai");
            window.location.href = `https://wa.me/${number}?text=${text}`;
            return;
        }
        if (window.JarvisNative && typeof window.JarvisNative.whatsappToContact === "function") {
            // The Android app finds the name in your phone contacts and opens that chat.
            showMessage("J.A.R.V.I.S", `Opening ${to}'s WhatsApp chat. "${message}" is typed. Tap Send to send it.`, "ai");
            window.JarvisNative.whatsappToContact(JSON.stringify(candidates));
            return;
        }
        showMessage("J.A.R.V.I.S", `Opening WhatsApp. Pick ${to} from your chats. "${message}" is typed. Tap Send to send it.`, "ai");
        window.location.href = `whatsapp://send?text=${text}`;
    }
    // Older app builds have no offlineAnswer(); they keep the previous behaviour.
    function nativeOfflineAnswer(text) {
        if (!window.JarvisNative || typeof window.JarvisNative.offlineAnswer !== "function") return "";
        try { return String(window.JarvisNative.offlineAnswer(String(text)) || "").trim(); } catch (_) { return ""; }
    }
        function handleLocalCommand(text) {
        const command = normalizeCommand(text), link = window.KalkiRouter.quickLink?.(text); // Maps directions / Spotify search (command-router.js)
        if (link) { if (voiceConversationActive) stopVoiceConversation(true, "Voice chat stopped while opening a link."); showMessage("KALKI", link.message, "ai"); window.KalkiExtras?.addAction(link.label, () => openLink(link.url)); openLink(link.url); return true; }
        const draft = parseWhatsAppSend(String(text).trim()) || parseWhatsAppSend(command);
        if (draft) { if (draft[0].scheduled) showMessage("J.A.R.V.I.S", window.KalkiRouter.scheduleHint(draft[0], Boolean(window.JarvisNative)), "ai"); else if (draft[0].message) sendWhatsAppDraft(draft); else showMessage("J.A.R.V.I.S", window.KalkiRouter.askWhatToSay(draft[0].to), "ai"); return true; }
        if (/\b(send|message|msg|text)\b/i.test(command) && /\bwhats?app\b/i.test(command)) {
            showMessage("J.A.R.V.I.S", 'Tell me who and what. For example: "send WhatsApp to 9876543210 saying I am on the way". Nothing was sent.', "ai");
            return true;
        }
        if (/\b(open|launch|start)\s+(the\s+)?whatsapp\b/i.test(command)
            || /\bwhatsapp\s+(open|launch|start)\b/i.test(command)) {
            if (voiceConversationActive) stopVoiceConversation(true, "Voice chat stopped while opening WhatsApp.");
            openWhatsApp();
            return true;
        }
        return false;
    }

    function openVoiceSettingsPanel() {
        if (voiceSettings) voiceSettings.hidden = false;
        if (settingsToggle) settingsToggle.setAttribute("aria-expanded", "true");
        document.body.classList.add("menu-open");
    }

    // Pairing with the optional desktop agent and its approve-first action cards live in desktop-link.js.
    const desktop = window.KalkiDesktop.create({
        chatBox, status: desktopAgentStatus, codeInput: desktopPairCodeInput, pairButton: desktopPairButton,
        unpairButton: desktopUnpairButton, openSettings: openVoiceSettingsPanel, normalizeCommand, agentUrl: DESKTOP_AGENT_URL
    });

    async function sendMessage() {
        if (!messageInput || !sendButton) return;

        const userText = messageInput.value.trim();
        if (!userText) return;
        if (voiceConversationActive) {
            voiceTurnPending = true;
            if (isListening && recognition) {
                try { recognition.stop(); } catch (_) { /* Recognition may already have ended. */ }
            }
        }

        if (window.KalkiRouter.asksToClear?.(userText)) { clearChat(); finishVoiceTurn(); return; } // here, with an Undo: the AI can't clear anything
        showMessage("YOU", userText, "user");
        messageInput.value = "";

        const commandText = normalizeCommand(userText);
        const spokenControl = normalizeVoiceStopPhrase(userText);
        if (voiceConversationActive && VOICE_STOP_PHRASES.has(spokenControl)) {
            stopVoiceConversation(true);
            showMessage("KALKI", "Voice conversation stopped.", "ai");
            if (!ttsAutoRead?.checked) speak("Voice conversation stopped.");
            return;
        }
        // Reminders, routines, alarms, timers, torch, quick settings (frontend/automation.js).
        const automationReply = window.kalkiAutomation?.handle(userText);
        if (automationReply) {
            showMessage("KALKI", automationReply, "ai");
            if (/Alarms & reminders/.test(automationReply) && typeof window.JarvisAutomation?.openExactAlarmSettings === "function")
                window.KalkiExtras?.addAction("Open Alarms & reminders setting", () => window.JarvisAutomation.openExactAlarmSettings());
            finishVoiceTurn();
            return;
        }
        // The Android app does typed phone actions ("call amma", "volume up"; command-router.js) and answers world time,
        // unit conversions and dates itself, like "Hey Jarvis" does.
        const offlineReply = window.KalkiRouter.tryNativeCommand(userText, window.JarvisNative, Boolean(window.kalkiPendingFile)) || nativeOfflineAnswer(userText);
        if (offlineReply) {
            showMessage("KALKI", offlineReply, "ai");
            if (!ttsAutoRead?.checked && !voiceConversationActive) speak(offlineReply);
            finishVoiceTurn();
            return;
        }
        // A message with a file attached goes to the AI (a shared "WhatsApp Image …" file is not a WhatsApp command).
        const attaching = Boolean(window.kalkiPendingFile);
        if (!attaching && /whats?app/i.test(commandText) && handleLocalCommand(userText)) {
            finishVoiceTurn();
            return;
        }
        // Telegram / Notion commands, and "yes" / "no" for a message waiting to be sent (frontend/personal-connectors.js).
        // A question that only mentions Telegram/Notion ("what is notion") comes back explicitOnly with no message: the AI answers it.
        if (!attaching && window.KalkiConnectors?.wants(commandText)) {
            let handled = true;
            try {
                const result = await window.KalkiConnectors.handle(commandText);
                if (result.explicitOnly || !result.message) handled = false;
                else {
                    showMessage("KALKI", result.message, "ai");
                    if (result.speak && !ttsAutoRead?.checked && !voiceConversationActive) speak(result.message);
                }
            } catch (error) {
                console.error("Telegram/Notion error:", error);
                showMessage("SYSTEM", window.KalkiRouter.backendErrorText(error, "Nothing was sent."), "ai");
            }
            if (handled) { finishVoiceTurn(); return; }
        }
        const hasPendingFile = Boolean(window.kalkiPendingFile);
        // The desktop agent listens on this computer (127.0.0.1), so it can't be reached from the phone app.
        const desktopAction = hasPendingFile || window.JarvisNative ? null : desktop.detectAction(commandText);
        if (desktopAction) {
            desktop.showApprovalCard(desktopAction);
            if (voiceConversationActive) {
                showMessage("KALKI", "I paused voice listening. Please approve this desktop action on screen before it opens.", "ai");
                stopVoiceConversation(true, "Waiting for your on-screen approval.");
            }
            return;
        }
        const everydayTool = detectEverydayTool(commandText);
        const requestedSkill = detectSkill(commandText);
        // Gmail / Calendar / Drive questions like "what's on my calendar today" (same rules as backend/google-data.js).
        const googleIntent = /\b(?:my|unread|latest|recent|new)\s+(?:\w+\s+)?(?:e-?mails?|mails?|inbox|gmail)\b|\b(?:check|show|read|open)\s+(?:my\s+)?(?:gmail|inbox)\b|\b(?:my|today'?s|tomorrow'?s)\s+(?:\w+\s+)?(?:calendar|events?|meetings?|schedule|agenda)\b|\bon my calendar\b|\b(?:my|recent)\s+(?:\w+\s+)?(?:google\s+)?drive(?:\s+files)?\b|\bmy\s+(?:recent\s+)?files\b/i.test(commandText);
        if (!hasPendingFile && !window.KalkiRouter.quickLink?.(commandText) && (googleIntent || (everydayTool && isExplicitToolRequest(commandText, everydayTool)) || (requestedSkill && isExplicitAction(commandText)))) {
            if (requestedSkill === "whatsapp" && handleLocalCommand(userText)) { finishVoiceTurn(); return; }
            let askAi = false;
            try {
                const result = await sendBackendCommand(commandText);
                // Backend can't do this one itself (for example translation): let Gemini answer. The same for an
                // ordinary question that only sounded like a skill ("tell me a good place to visit in Goa", "help me
                // write a reply"): a skill with no connected provider, or a search with nothing to search, goes to the AI.
                // Never for Gmail/Calendar/Drive, live values that are unavailable, or a WhatsApp send the user named.
                const onlySoundedLikeSkill = result.executed === false && Boolean(result.skill) && !result.unavailable && !result.needsPersonalKey
                    && !googleIntent && !/\bwhatsapp\b/i.test(commandText) && (result.providerConnected === false || result.skill === "search");
                if ((result.needsAI || onlySoundedLikeSkill) && hasAi()) askAi = true;
                else {
                showMessage("KALKI", result.message || result.reason || "Command received.", "ai");
                if (result.url && result.executed) openLink(result.url);
                if (result.notify && result.seconds) {
                    window.setTimeout(() => { const text = "⏰ Timer complete!"; showMessage("KALKI", text, "ai"); if (!ttsAutoRead?.checked && !voiceConversationActive) speak(text); if (window.Notification && Notification.permission === "granted") new Notification("KALKI", { body: text }); }, result.seconds * 1000);
                    if (window.Notification && Notification.permission === "default") Notification.requestPermission().catch(() => {});
                } else if (result.speak && !ttsAutoRead?.checked && !voiceConversationActive) speak(result.message || "Done");
                }
            } catch (error) {
                console.error("JARVIS backend bridge error:", error);
                showMessage("SYSTEM", window.KalkiRouter.backendErrorText(error), "ai");
            } finally {
                if (!askAi) finishVoiceTurn();
            }
            if (!askAi) return;
        }

        if (handleLocalCommand(userText)) { finishVoiceTurn(); return; } // WhatsApp drafts, Maps and Spotify links
        if (!hasAi()) {
            showMessage("KALKI", "I need an AI key (Gemini, Claude or OpenRouter) before I can generate an AI reply. Settings is open so you can add it on this device; no request was sent.", "ai");
            openApiKeySettings();
            if (voiceConversationActive) stopVoiceConversation(true, "Voice chat paused. Add your AI key in Settings to continue.");
            else finishVoiceTurn();
            return;
        }
        messageInput.disabled = true;
        sendButton.disabled = true;
        publishKalkiAssistantState("solving");

        let live = null, spoken = false; // The reply bubble while it streams in; replaced by the finished message.
        try {
            const interaction = analyzeInteraction(userText);
            if (interaction?.clarification?.question) { showMessage("KALKI", interaction.clarification.question, "ai"); return; }
            const phoneAsk = window.KalkiPhone.asks(userText, readMemory().slice(0, -1)); // the reply is checked before it is shown: the AI can't do anything on the phone
            const reply = await askGemini(interaction, phoneAsk ? null : (text) => {
                if (!live && chatBox) { live = chatBox.appendChild(document.createElement("div")); live.className = "msg"; live.setAttribute("aria-busy", "true"); }
                if (live) { writeReply(live, text, true); window.KalkiExtras?.showNewest(); }
                // The app reads the start of a long answer aloud (SayClean.forScreenReply): once that is here, don't wait for the rest.
                if (!spoken && text.length > 450 && hasNativeTts() && readsAloud()) { spoken = true; speak(text); }
            }, window.KalkiGemini.wantsLong(userText) || conversationPreferences().style === "detailed");
            live?.remove();
            const truth = window.KalkiPhone.honest(phoneAsk, reply);
            showMessage("KALKI", truth ? truth.text : reply, "ai", true, truth ? "app" : "ai", spoken);
            if (truth?.doIt) window.KalkiExtras?.addAction("Do it on my phone", () => showMessage("KALKI", window.KalkiPhone.run(window.JarvisNative, truth.doIt) || "I couldn't start that on your phone.", "ai"));
        } catch (error) {
            live?.remove();
            console.error("JARVIS AI Error:", error);
            showMessage("SYSTEM", window.KalkiRouter.aiErrorText(error), "ai");
        } finally {
            publishKalkiAssistantState("idle");
            messageInput.disabled = false;
            sendButton.disabled = false;
            finishVoiceTurn();
            if (!voiceConversationActive) messageInput.focus();
        }
    }

    function clearChat() {
        stopSpeaking();
        const saved = localStorage.getItem(MEMORY_KEY);
        localStorage.removeItem(MEMORY_KEY);
        if (chatBox) chatBox.replaceChildren();
        document.body.classList.remove("has-conversation");
        window.scrollTo({ top: 0 });
        if (messageInput) messageInput.value = "";
        if (!saved || saved === "[]") { window.KalkiExtras?.toast("There is no chat to clear."); return; }
        window.KalkiExtras?.toast("Conversation cleared.", "Undo", () => { // five seconds to take it back
            if (readMemory().length) return; // Something new was said since: keep it.
            try { localStorage.setItem(MEMORY_KEY, saved); } catch (_) { return; }
            if (chatBox) chatBox.replaceChildren();
            loadSavedChat();
        });
    }

    // now: what the app's real-time talk is doing (live-voice.js); without it, this page's own voice chat.
    function setVoiceModeStatus(message, active = voiceConversationActive, now = null) {
        const voiceState = {
            active: Boolean(active),
            listening: now === null ? Boolean(active && isListening && !voiceTurnPending) : now === "listening",
            processing: now === null ? Boolean(active && voiceTurnPending) : now === "thinking",
            status: String(message || "")
        };
        window.kalkiVoiceState = voiceState;
        window.dispatchEvent(new CustomEvent("kalki:voice-state", { detail: voiceState }));
        if (voiceModeStatus) {
            voiceModeStatus.textContent = message;
            voiceModeStatus.classList.toggle("is-active", active);
        }
        if (micButton) {
            micButton.textContent = active ? "Stop" : "Talk"; // the picture on it comes from chat.css
            micButton.setAttribute("aria-label", active ? "Stop voice conversation" : "Start voice conversation");
            micButton.setAttribute("title", active ? "Stop voice conversation" : "Start voice conversation");
            micButton.setAttribute("aria-pressed", String(active));
            micButton.classList.toggle("is-voice-active", active);
        }
    }

    function scheduleVoiceListening(delay = 500) {
        window.clearTimeout(voiceRestartTimer);
        if (!voiceConversationActive || voiceTurnPending || document.hidden) return;
        voiceRestartTimer = window.setTimeout(beginVoiceListening, delay);
    }

    function beginVoiceListening() {
        if (!voiceConversationActive || !recognition || isListening || recognitionStarting || voiceTurnPending || document.hidden) return;
        if (nativeSpeaking || window.speechSynthesis?.speaking || window.speechSynthesis?.pending) {
            scheduleVoiceListening(450);
            return;
        }
        if (voiceInputLanguage && recognition.lang !== voiceInputLanguage.value) recognition.lang = voiceInputLanguage.value;
        recognitionStarting = true;
        try {
            recognition.start();
        } catch (_) {
            recognitionStarting = false;
            stopVoiceConversation(false, "Could not start the microphone. Check permission, then tap the mic to retry.");
        }
    }

    // A browser reminder (website, not the app) came due while the page was open.
    window.addEventListener("kalki-automation-fired", (event) => showMessage("KALKI", `⏰ Reminder: ${event.detail}`, "ai"));

    function finishVoiceTurn() {
        voiceTurnPending = false;
        if (!voiceConversationActive) return;
        if (nativeSpeaking || window.speechSynthesis?.speaking || window.speechSynthesis?.pending) return;
        scheduleVoiceListening(550);
    }

    function startVoiceConversation() {
        if (!recognition) {
            setVoiceModeStatus("Voice input is not supported in this browser. Try Chrome or Edge.", false);
            return;
        }
        if (voiceConversationActive) return;
        stopSpeaking(false);
        voiceConversationActive = true;
        voiceTurnPending = false; voiceNetErrors = 0;
        if (hasNativeTts() || ("speechSynthesis" in window && "SpeechSynthesisUtterance" in window)) {
            setVoiceModeStatus("Voice chat is on. Listening after the greeting…", true);
            speak("Hi, I’m KALKI. I’m listening.", null);
        } else {
            setVoiceModeStatus("Voice chat is on. Speak after the microphone starts.", true);
            beginVoiceListening();
        }
    }

    function stopVoiceConversation(keepSpeech = false, statusMessage = "Voice conversation stopped.") {
        const recognitionMayBeActive = isListening || recognitionStarting;
        voiceConversationActive = false;
        voiceTurnPending = false;
        recognitionStarting = false;
        window.clearTimeout(voiceRestartTimer);
        if (recognition && recognitionMayBeActive) {
            try { recognition.stop(); } catch (_) { /* Already stopped by the browser. */ }
        }
        window.KalkiLiveVoice?.clear();
        if (!keepSpeech) stopSpeaking(false);
        setVoiceModeStatus(statusMessage, false);
    }

    function toggleVoice() {
        if (voiceConversationActive) stopVoiceConversation();
        else if (!window.KalkiLiveVoice?.toggle()) startVoiceConversation(); // the app's real-time talk, when it can
    }

    function setupVoice() {
        const NativeRecognition = window.KalkiLiveVoice?.recognition(); // the app's microphone: null in a browser
        const SpeechRecognition = NativeRecognition ? function () { return NativeRecognition; } : (window.SpeechRecognition || window.webkitSpeechRecognition);
        if (!SpeechRecognition) {
            setVoiceModeStatus("Voice chat needs a browser with speech recognition, such as Chrome or Edge.", false);
            return;
        }

        recognition = new SpeechRecognition();
        recognition.lang = voiceInputLanguage?.value || "en-IN";
        recognition.continuous = false;
        recognition.interimResults = true;

        recognition.onstart = () => {
            recognitionStarting = false;
            isListening = true;
            if (!voiceConversationActive) {
                try { recognition.stop(); } catch (_) { /* Stop a late start after the user has exited voice mode. */ }
                return;
            }
            setVoiceModeStatus("Listening… speak naturally.", true);
        };

        recognition.onresult = (event) => {
            const results = Array.from(event.results || []);
            const wordsOf = (some) => some.map((result) => result[0]?.transcript || "").join(" ").trim();
            const text = wordsOf(results.filter((result) => result.isFinal));
            if (!voiceConversationActive || !messageInput || voiceTurnPending) return;
            if (!text) { window.KalkiLiveVoice?.words(wordsOf(results)); return; } // still talking: the words so far
            window.KalkiLiveVoice?.clear(); // sendMessage shows them for good
            messageInput.value = text;
            voiceTurnPending = true; voiceNetErrors = 0;
            setVoiceModeStatus("Heard you. KALKI is thinking…", true);
            sendMessage();
        };

        recognition.onerror = (event) => {
            recognitionStarting = false;
            isListening = false;
            const code = event?.error || "unknown";
            if (code === "not-allowed" || code === "service-not-allowed" || code === "audio-capture") {
                stopVoiceConversation(false, "Microphone unavailable. Check the browser permission and tap the mic to retry.");
                return;
            }
            const giveUp = window.KalkiRouter.voiceStopMessage(code, voiceNetErrors = window.KalkiRouter.voiceErrorKind(code) ? voiceNetErrors + 1 : 0);
            if (giveUp && voiceConversationActive) { voiceNetErrors = 0; stopVoiceConversation(false, giveUp); showMessage("SYSTEM", giveUp, "ai", false); return; }
            if (voiceConversationActive) {
                setVoiceModeStatus(code === "no-speech" ? "I didn’t hear anything. Listening again…" : "Voice input paused briefly. Trying again…", true);
                scheduleVoiceListening(850);
            }
        };

        recognition.onend = () => {
            recognitionStarting = false;
            isListening = false;
            if (!voiceConversationActive || voiceTurnPending || nativeSpeaking || window.speechSynthesis?.speaking) return;
            setVoiceModeStatus("Listening again…", true);
            scheduleVoiceListening(500);
        };

        document.addEventListener("visibilitychange", () => {
            if (document.hidden && voiceConversationActive) {
                stopVoiceConversation(false, "Voice chat stopped because KALKI is in the background.");
            }
        });
        window.addEventListener("pagehide", () => {
            if (voiceConversationActive) stopVoiceConversation(false, "Voice chat stopped.");
        });
    }

    function installAndroidSharePreview() {
        const preview = document.getElementById("kalki-share-preview");
        const summary = document.getElementById("share-summary");
        const files = document.getElementById("share-files");
        const dismiss = document.getElementById("share-dismiss");
        if (!preview) return;
        let shared = null;
        function clearPreview() { shared = null; preview.hidden = true; if (files) files.replaceChildren(); }
        dismiss?.addEventListener("click", clearPreview);
        document.querySelectorAll("[data-share-action]").forEach((button) => button.addEventListener("click", () => {
            if (!shared) return;
            const action = button.dataset.shareAction;
            // The composer is a one-line input (it drops line breaks), so the parts are joined with " · ".
            const parts = [`${action} this shared content.`];
            if (shared.title) parts.push(`Title: ${shared.title}`);
            // A shared image/PDF/text file that is attached to the next message (frontend/share-attach.js) is named instead.
            const attached = window.KalkiShareAttach?.contentLine(shared);
            parts.push(shared.text ? `Content: ${String(shared.text).replace(/\s*\n\s*/g, " ")}` : attached || "Content: Shared file content is available for review in the originating app.");
            if (messageInput) { messageInput.value = `${parts.join(" · ")} · [Draft — review and press Send to approve]`; messageInput.focus(); }
            showMessage("KALKI", `${action} draft prepared. Review it in the composer; no action was sent or executed.`, "ai");
        }));
        window.addEventListener("kalki-share", (event) => {
            shared = event.detail || {};
            const type = shared.mimeType || "shared content";
            const text = shared.text ? shared.text : `Received ${type}`;
            if (summary) summary.textContent = text;
            if (files) {
                files.replaceChildren(...(Array.isArray(shared.files) ? shared.files.map((file) => {
                    const row = document.createElement("div");
                    row.textContent = `${file.name || "Shared item"} · ${file.mimeType || type}`;
                    return row;
                }) : []));
            }
            preview.hidden = false;
            preview.scrollIntoView({ behavior: "smooth", block: "nearest" });
        });
    }

    function voiceOptionValue(voice) {
        return voice.voiceURI || `${voice.name}::${voice.lang}`;
    }

    function getSelectedTtsVoice(voices) {
        const selected = ttsVoiceSelect?.value || "auto";
        if (selected === "auto") return null;
        return voices.find((voice) => voiceOptionValue(voice) === selected) || null;
    }

    function populateTtsVoiceOptions() {
        if (!ttsVoiceSelect) return;
        if (!("speechSynthesis" in window)) {
            const option = document.createElement("option");
            option.value = "auto";
            option.textContent = "Browser default voice";
            ttsVoiceSelect.replaceChildren(option);
            ttsVoiceSelect.value = "auto";
            return;
        }

        const voices = window.speechSynthesis.getVoices();
        let saved = "";
        try { saved = localStorage.getItem(TTS_VOICE_KEY) || ""; } catch (_) { /* Use a session-only choice. */ }
        const previous = ttsVoiceSelect.value;
        const autoOption = document.createElement("option");
        autoOption.value = "auto";
        autoOption.textContent = "Automatic by reply language";
        const options = [autoOption, ...voices.map((voice) => {
            const option = document.createElement("option");
            option.value = voiceOptionValue(voice);
            option.textContent = `${voice.name} · ${voice.lang || "device voice"}`;
            return option;
        })];
        ttsVoiceSelect.replaceChildren(...options);
        if (saved === "auto") {
            ttsVoiceSelect.value = "auto";
            if (ttsVoiceHelp) ttsVoiceHelp.textContent = "KALKI will follow the browser’s language-based voice choice.";
            return;
        }

        const chosen = voices.find((voice) => voiceOptionValue(voice) === saved)
            || voices.find((voice) => voiceOptionValue(voice) === previous)
            || voices.find((voice) => voice.lang?.toLowerCase() === (voiceInputLanguage?.value || "en-IN").toLowerCase())
            || voices.find((voice) => voice.lang?.toLowerCase().startsWith("en-in"))
            || voices.find((voice) => voice.default)
            || voices[0];
        if (chosen) {
            ttsVoiceSelect.value = voiceOptionValue(chosen);
            try { localStorage.setItem(TTS_VOICE_KEY, ttsVoiceSelect.value); } catch (_) { /* Keep this choice for this page only. */ }
            if (ttsVoiceHelp) ttsVoiceHelp.textContent = `KALKI will keep using ${chosen.name} (${chosen.lang}) on this device. Choose a Telugu voice if available for Telugu pronunciation.`;
        } else {
            ttsVoiceSelect.value = "auto";
            if (ttsVoiceHelp) ttsVoiceHelp.textContent = "No device voice list is available yet; KALKI will use your browser’s default voice.";
        }
    }

    function initializeVoiceControls() {
        if (voiceInputLanguage) {
            let savedLanguage = "en-IN";
            try { savedLanguage = localStorage.getItem(VOICE_INPUT_LANGUAGE_KEY) || savedLanguage; } catch (_) { /* Keep default. */ }
            if (!["en-IN", "te-IN"].includes(savedLanguage)) savedLanguage = "en-IN";
            voiceInputLanguage.value = savedLanguage;
            voiceInputLanguage.addEventListener("change", () => {
                const language = voiceInputLanguage.value === "te-IN" ? "te-IN" : "en-IN";
                try { localStorage.setItem(VOICE_INPUT_LANGUAGE_KEY, language); } catch (_) { /* Session-only preference. */ }
                if (recognition) recognition.lang = language;
                if (voiceConversationActive) {
                    if (isListening && recognition) recognition.stop();
                    else scheduleVoiceListening(150);
                }
            });
        }
        ttsVoiceSelect?.addEventListener("change", () => {
            try { localStorage.setItem(TTS_VOICE_KEY, ttsVoiceSelect.value); } catch (_) { /* Use this page's selection only. */ }
            const voice = getSelectedTtsVoice(window.speechSynthesis?.getVoices?.() || []);
            if (ttsVoiceHelp) ttsVoiceHelp.textContent = voice
                ? `KALKI will keep using ${voice.name} (${voice.lang}) on this device.`
                : "KALKI will follow the browser’s language-based voice choice.";
        });
        if ("speechSynthesis" in window) {
            populateTtsVoiceOptions();
            window.speechSynthesis.onvoiceschanged = populateTtsVoiceOptions;
        } else {
            populateTtsVoiceOptions();
        }
    }

    if (ttsAutoRead) {
        try { ttsAutoRead.checked = localStorage.getItem(TTS_AUTO_READ_KEY) === "true"; }
        catch (_) { ttsAutoRead.checked = false; }
        if (ttsStatus) ttsStatus.textContent = ttsAutoRead.checked
            ? "Text replies will be read aloud automatically. Voice chat always speaks while active."
            : "Text chat stays quiet unless you tap Read aloud. Voice chat speaks while active.";
        ttsAutoRead.addEventListener("change", () => {
            try { localStorage.setItem(TTS_AUTO_READ_KEY, String(ttsAutoRead.checked)); }
            catch (_) { /* The per-message speaker remains available if storage is disabled. */ }
            if (ttsStatus) ttsStatus.textContent = ttsAutoRead.checked
                ? "Text replies will be read aloud automatically. Voice chat always speaks while active."
                : "Text chat stays quiet unless you tap Read aloud. Voice chat speaks while active.";
        });
    }
    ttsStopButton?.addEventListener("click", () => {
        stopSpeaking();
        if (ttsStatus) ttsStatus.textContent = "Speech stopped.";
    });
    if (!("speechSynthesis" in window) && ttsStatus) {
        ttsStatus.textContent = "This browser does not provide text-to-speech.";
    }
    settingsToggle?.addEventListener("click", () => {
        const open = voiceSettings?.hasAttribute("hidden");
        if (voiceSettings) voiceSettings.hidden = !open;
        settingsToggle.setAttribute("aria-expanded", String(open));
    });
    saveApiKeyButton?.addEventListener("click", saveApiKey);
    clearApiKeyButton?.addEventListener("click", clearApiKey);
    apiKeyInput?.addEventListener("keydown", (event) => { if (event.key === "Enter") { event.preventDefault(); saveApiKey(); } });

    if (sendButton) sendButton.addEventListener("click", sendMessage);
    if (clearButton) clearButton.addEventListener("click", clearChat);
    if (micButton) micButton.addEventListener("click", toggleVoice);

    if (messageInput) {
        messageInput.addEventListener("keydown", (event) => {
            if (event.key === "Enter") {
                event.preventDefault();
                sendMessage();
            }
        });
    }

    installAndroidSharePreview();
    initializeVoiceControls();
    setupVoice();
    window.KalkiLiveVoice?.connect({ status: setVoiceModeStatus, hush: () => stopSpeaking(false) });
    loadSavedChat();
    // Website reminders that came due while the page was closed are shown once, then removed (frontend/automation.js).
    (window.kalkiAutomation?.takeMissed?.() || []).forEach((r) => showMessage("KALKI", `⏰ Missed reminder: ${r.text} (was due ${new Date(r.at).toLocaleString([], { day: "numeric", month: "short", hour: "numeric", minute: "2-digit" })})`, "ai"));
    window.KalkiExtras?.greet((text, save = false, from = "app") => showMessage("KALKI", text, "ai", save, from));
    refreshApiKeyStatus();
    checkBackendStatus();
    console.log("JARVIS AI fallback system loaded successfully.");
});
