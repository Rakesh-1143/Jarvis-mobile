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
    let desktopSessionToken = null;
    let activeUtterance = null;
    let activeSpeakButton = null;
    let voiceConversationActive = false;
    let voiceTurnPending = false;
    let recognitionStarting = false;
    let voiceRestartTimer = null;
    const API_KEY_STORAGE = "jarvis_api_key";
    const BACKEND_HEALTH_URL = "https://jarvis-backend-s5xl.onrender.com/api/health";
    const BACKEND_COMMAND_URL = "https://jarvis-backend-s5xl.onrender.com/api/command";
    const INTERACTION_URL = "https://jarvis-backend-s5xl.onrender.com/api/interaction/analyze";
    function conversationPreferences() { try { return Object.assign({}, JSON.parse(localStorage.getItem("kalki.preferences") || "{}"), JSON.parse(localStorage.getItem("kalki.conversation") || "{}")); } catch (_) { return {}; } }
    // The free server sleeps and can take up to a minute to wake. This extra step is optional,
    // so give up after a short wait and answer straight away instead of making every reply slow.
    function quickSignal(ms) { try { return AbortSignal.timeout(ms); } catch (_) { const c = new AbortController(); setTimeout(() => c.abort(), ms); return c.signal; } }
    async function analyzeInteraction(text) {
        try { const prefs = conversationPreferences(); const r = await fetch(INTERACTION_URL, {method:"POST", signal: quickSignal(2500), headers:{"Content-Type":"application/json"}, body:JSON.stringify({text, messages:readMemory().slice(-12), profile:{displayName:prefs.name||"", language:prefs.language||"auto", responseStyle:prefs.style||"short"}, preferences:{askFollowUps:prefs.followUps !== false}})}); return r.ok ? await r.json() : null; } catch (_) { return null; }
    }

    async function sendBackendCommand(text) {
        // The personal key (Connectors → Personal key) unlocks owner-only answers such as Gmail and Calendar.
        let personalKey = "";
        try { personalKey = localStorage.getItem("kalki.personalKey") || ""; } catch (_) { /* storage blocked: public tools still work */ }
        const response = await fetch(BACKEND_COMMAND_URL, {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-Jarvis-Key": personalKey },
            body: JSON.stringify({ text })
        });
        const data = await response.json().catch(() => ({}));
        if (!response.ok || !data.ok) {
            throw new Error(data.message || "Backend command bridge unavailable.");
        }
        return data.result || {};
    }

    async function checkBackendStatus() {
        try {
            await fetch(BACKEND_HEALTH_URL, { cache: "no-store" });
        } catch (_) {
            // Keep connection diagnostics out of the conversation surface.
        }
    }

    // Thinking setting per model (Gemini 3: "low"; Gemini 2.5 Flash: off). Unknown models get none.
    function thinkingFor(model) {
        if (/^gemini-3/.test(model)) return { thinkingLevel: "low" };
        if (/^gemini-2\.5-flash/.test(model)) return { thinkingBudget: 0 };
        return null;
    }
    const noThinkingModels = new Set();

    // Fallback models: first one busy ayithe next model try avutundi
    const MODEL_NAMES = [
        "gemini-3.6-flash",
        "gemini-3.5-flash",
        "gemini-3.1-flash-lite"
    ];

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

    function addToMemory(sender, text, type) {
        const memory = readMemory();
        memory.push({ sender, text, type });
        saveMemory(memory);
    }

    function showMessage(sender, text, type, save = true) {
        if (!chatBox) return;

        const message = document.createElement("div");
        message.className = type === "user" ? "msg user" : "msg";

        const senderElement = document.createElement("strong");
        const displaySender = sender === "J.A.R.V.I.S" ? "KALKI" : sender;
        senderElement.textContent = `${displaySender}: `;

        message.appendChild(senderElement);
        message.appendChild(document.createTextNode(text));
        const canSpeak = type === "ai" && sender !== "SYSTEM" && sender !== "YOU";
        let speakButton = null;
        if (canSpeak) {
            speakButton = document.createElement("button");
            speakButton.type = "button";
            speakButton.className = "speak-button";
            speakButton.textContent = "🔊 Read aloud";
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
        chatBox.scrollTop = chatBox.scrollHeight;

        if (save) addToMemory(sender, text, type);
        if (save && canSpeak && (ttsAutoRead?.checked || voiceConversationActive)) speak(text, speakButton);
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

    function setApiKeyStatus(message, state = "") {
        if (!apiKeyStatus) return;
        apiKeyStatus.textContent = message;
        apiKeyStatus.classList.toggle("is-saved", state === "saved");
        apiKeyStatus.classList.toggle("is-error", state === "error");
    }

    function refreshApiKeyStatus() {
        if (apiKeyInput) apiKeyInput.value = ""; // Never place a saved secret back into the visible field.
        setApiKeyStatus(getApiKey()
            ? "Key saved locally · not verified with Google."
            : "No key saved on this device.", getApiKey() ? "saved" : "");
    }

    function saveApiKey() {
        const value = apiKeyInput?.value.trim() || "";
        if (!value) {
            setApiKeyStatus("Enter your Gemini API key first. Nothing was saved.", "error");
            apiKeyInput?.focus();
            return;
        }
        // Shape check only. This neither contacts Google nor authenticates the key.
        const plausibleGeminiKey = /^(?:AIza[A-Za-z0-9_-]{20,96}|AQ\.[A-Za-z0-9_-]{20,96})$/.test(value);
        if (!plausibleGeminiKey) {
            setApiKeyStatus("Use a standard AIza… key or an AI Studio authorization key starting AQ. This local format check does not verify the key with Google. Nothing was saved.", "error");
            apiKeyInput?.focus();
            return;
        }
        try {
            localStorage.setItem(API_KEY_STORAGE, value);
            if (apiKeyInput) apiKeyInput.value = "";
            setApiKeyStatus("Key saved locally · format looks plausible only; Google has not verified it.", "saved");
        } catch (_) {
            setApiKeyStatus("Could not save in this browser. Check device storage settings and try again.", "error");
        }
    }

    function clearApiKey() {
        try { localStorage.removeItem(API_KEY_STORAGE); }
        catch (_) { setApiKeyStatus("Could not clear browser-local storage.", "error"); return; }
        if (apiKeyInput) apiKeyInput.value = "";
        setApiKeyStatus("Saved key cleared from this browser/device.");
    }

    function openApiKeySettings() {
        if (voiceSettings) voiceSettings.hidden = false;
        if (settingsToggle) settingsToggle.setAttribute("aria-expanded", "true");
        document.body.classList.add("menu-open");
        setApiKeyStatus("A Gemini API key is required for AI chat replies. Add it here to continue.", "error");
        window.setTimeout(() => {
            apiKeySettings?.scrollIntoView({ behavior: "smooth", block: "center" });
            apiKeyInput?.focus({ preventScroll: true });
        }, 180);
    }

    async function askGemini(interaction = null) {
        const apiKey = getApiKey();

        if (!apiKey) {
            throw new Error("API key enter cheyyaledu.");
        }

        const contents = readMemory()
            .filter((item) => (item.type === "user" || item.type === "ai") && item.sender !== "SYSTEM")
            .slice(-20)
            .map((item) => ({
                role: item.type === "user" ? "user" : "model",
                parts: [{ text: item.text }]
            }));
        // A file picked with the + button is sent with this message so Gemini can read it.
        const file = window.kalkiPendingFile;
        window.kalkiPendingFile = null;
        if (file && contents.length && contents[contents.length - 1].role === "user") {
            contents[contents.length - 1].parts.push({ inlineData: { mimeType: file.mimeType, data: file.data } });
        }

        const apiBase =
            "https://generativelanguage.googleapis.com/v1beta/models/";

        let lastError = "AI connection failed.";

        for (const modelName of MODEL_NAMES) {
            try {
                const apiUrl = apiBase + modelName + ":generateContent";

                // Speed: Gemini 3 thinks at "high" unless told otherwise; a chat reply needs little thinking.
                const ask = (thinking) => fetch(apiUrl, {
                    method: "POST",
                    headers: {
                        "Content-Type": "application/json",
                        "x-goog-api-key": apiKey
                    },
                    body: JSON.stringify({
                        systemInstruction: {
                            parts: [{
                                text: `You are KALKI, a warm personal assistant who speaks naturally like a helpful friend, not a robotic list generator. Acknowledge statements, show empathy for emotions, ask at most one relevant follow-up when useful, clarify incomplete requests, and offer one sensible next step. Use Telugu/Teluglish naturally when the user does. Never invent calendar, task, weather, connector, or memory facts. Never claim durable memory beyond the conversation supplied. External actions remain explicit and confirmation-gated; do not send, schedule, or act in the background. ${interaction?.guidance?.tone || "Match the user’s language naturally."} ${interaction?.guidance?.style === "detailed" ? "Give a helpful explanation." : "Prefer concise, human replies."} Recent-context available: ${Boolean(interaction?.signals?.continuityAvailable)}.`
                            }]
                        },
                        contents,
                        ...(thinking ? { generationConfig: { thinkingConfig: thinking } } : {})
                    })
                });
                const thinking = noThinkingModels.has(modelName) ? null : thinkingFor(modelName);
                let response = await ask(thinking);
                let data = await response.json();
                if (!response.ok && response.status === 400 && thinking && /thinking/i.test(data?.error?.message || "")) {
                    noThinkingModels.add(modelName); // this model doesn't take the setting: ask again plainly
                    response = await ask(null);
                    data = await response.json();
                }

                if (response.ok) {
                    const reply =
                        data?.candidates?.[0]?.content?.parts?.[0]?.text;

                    if (reply) return reply;
                    lastError = "AI nundi reply raledu.";
                    continue;
                }

                lastError =
                    data?.error?.message || "AI connection failed.";

                const temporaryProblem =
                    /high demand|temporar|quota|rate|unavailable|overload|busy|deprecated|not found/i;

                if (!temporaryProblem.test(lastError)) {
                    break;
                }
            } catch (error) {
                lastError = error.message;
            }
        }

        throw new Error(lastError);
    }

    function resetSpeakButton() {
        if (activeSpeakButton?.isConnected) {
            activeSpeakButton.textContent = "🔊 Read aloud";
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

    function speak(text, button = null) {
        if (hasNativeTts()) {
            stopSpeaking(false);
            if (voiceConversationActive && isListening && recognition) {
                try { recognition.stop(); } catch (_) { /* Already stopped. */ }
            }
            const telugu = /[\u0C00-\u0C7F]/.test(String(text));
            nativeSpeaking = true;
            activeSpeakButton = button;
            if (button) { button.textContent = "⏹ Stop"; button.setAttribute("aria-pressed", "true"); }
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
        activeSpeakButton = button;
        if (button) {
            button.textContent = "⏹ Stop";
            button.setAttribute("aria-pressed", "true");
        }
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

    // Skill router: no background actions. A skill runs only after an explicit command.
    const SKILL_REGISTRY = {
        whatsapp: { name: "WhatsApp", keywords: /\bwhatsapp|message|reply|chat\b/i },
        youtube: { name: "YouTube", keywords: /\b(youtube|video)\b/i },
        search: { name: "Web Search", keywords: /\b(search|google|web|news|weather)\b/i },
        email: { name: "Email", keywords: /\b(email|mail|gmail|outlook)\b/i },
        calendar: { name: "Calendar", keywords: /\b(calendar|schedule|meeting|event)\b/i },
        tasks: { name: "Tasks and Reminders", keywords: /\b(task|reminder|todo)\b/i },
        drive: { name: "Cloud Files", keywords: /\b(drive|file|folder|upload|download)\b/i },
        documents: { name: "Documents", keywords: /\b(pdf|word|docx|excel|xlsx|spreadsheet|powerpoint|pptx)\b/i },
        travel: { name: "Travel", keywords: /\b(flight|hotel|travel|trip)\b/i },
        places: { name: "Places and Restaurants", keywords: /\b(restaurant|place|shop|directions)\b/i },
        prices: { name: "Price Comparison", keywords: /\b(price|cost|cheap|compare|buy)\b/i },
        media: { name: "Image and Media", keywords: /\b(image|photo|picture|edit)\b/i },
        automation: { name: "Multi-step Automation", keywords: /\b(automate|automation|workflow)\b/i },
        memory: { name: "Personal Memory", keywords: /\b(remember|memory|save this)\b/i }
    };

    function detectSkill(text) {
        return Object.entries(SKILL_REGISTRY)
            .find(([, skill]) => skill.keywords.test(text))?.[0] || null;
    }
    function normalizeVoiceStopPhrase(text) {
        return String(text || "").normalize("NFC").toLowerCase()
            .replace(/^\s*(?:kalki|కల్కి)[,\s]*/i, "")
            .replace(/[.,!?;:…]+/g, " ")
            .replace(/\s+/g, " ").trim()
            .replace(/\s+(?:please|now)$/i, "").trim();
    }
    function detectEverydayTool(text) {
        if (/\b(time|what time|samayam)\b/i.test(text)) return "time";
        if (/\b(weather|temperature|varsham)\b/i.test(text)) return "weather";
        if (/\b(timer|countdown|alarm)\b/i.test(text)) return "timer";
        if (/\b(dice|roll|coin|flip|heads?|tails?)\b/i.test(text)) return "dice";
        if (/\b(joke|funny)\b/i.test(text)) return "joke";
        if (/\b(motivat\w*|inspir\w*|quotes?)\b/i.test(text)) return "motivation";
        if (/\b(tech news|ai news)\b/i.test(text)) return "techNews";
        if (/\b(translate|telugu lo)\b/i.test(text)) return "translate";
        if (/\b(currency|convert|exchange rate|rupees?|inr|dollar)\b/i.test(text)) return "currency";
        if (/\b(meaning|define|dictionary)\b/i.test(text)) return "meaning";
        if (/\b(password)\b/i.test(text)) return "password";
        if (/\b(wikipedia|wiki)\b/i.test(text)) return "wikipedia";
        if (/\b(open|launch)\s+(youtube|yt)\b/i.test(text)) return "openYouTube";
        if (/\b(open|launch)\s+google\b/i.test(text)) return "openGoogle";
        if (/\b(youtube)\b.*\b(song|search|play)\b/i.test(text)) return "youtubeSearch";
        if (/\b(bitcoin|btc)\b/i.test(text)) return "bitcoin";
        return null;
    }

    // Normalize common English–Telugu (and Telugu transliteration) phrases before routing.
    function normalizeCommand(text) {
        return text.trim()
            .replace(/\b(chey|cheyyi|cheyyandi|kavali)\b/gi, "do")
            .replace(/\b(teruvu|open\s+chey|open\s+cheyyi)\b/gi, "open")
            .replace(/\b(pampu|pampinch(u|andi)?|send\s+chey)\b/gi, "send")
            .replace(/\b(cheppu|chepp(u|andi)?|teliyajey)\b/gi, "tell me")
            .replace(/\b(latest)\s+AI\s+(news|vishayalu)\b/gi, "search latest AI news")
            .replace(/\s+/g, " ").trim();
    }

    function isExplicitAction(text) {
        return /\b(open|launch|start|send|reply|message|tell|search|find|create|add|schedule|show|read|do)\b/i.test(text)
            || /చెప్పు|పంపు|చూడు|వెతుకు|తెరువు|చేయి|చెయ్/i.test(text);
    }

    // Same verb list as the backend (backend/everyday-tools.js explicit()), so tool
    // buttons like "Give me motivation" or "Roll a dice" reach the backend.
    const QUERY_TOOLS = new Set(["weather", "currency", "meaning", "wikipedia", "bitcoin", "techNews", "translate"]);
    function isExplicitToolRequest(text, tool) {
        // Short lookups like "weather in Hyderabad" are clear enough on their own.
        if (QUERY_TOOLS.has(tool) && String(text).trim().split(/\s+/).length <= 6) return true;
        return /\b(show|tell|give|check|search|find|open|start|roll|flip|translate|convert|define|meaning|generate|play|launch|look|what|how|motivate|inspire)\b|చెప్పు|చూడు|తెరువు|చేయి|వెతుకు|పంపు/i.test(text);
    }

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
    // "send WhatsApp to Ravi saying hello", "open whatsapp sending hello ravi", ...
    // -> opens the chat with the message already typed. The user taps Send in
    // WhatsApp; Jarvis never sends by itself. Returns candidate {to, message}
    // pairs, best guess first (the Android app checks which name is a contact).
    function parseWhatsAppSend(command) {
        let c = String(command).replace(/^(?:hey\s+)?(?:kalki|jarvis)[,\s]+/i, "").replace(/[.!]+$/, "").replace(/\s+/g, " ").trim();
        if (!/\bwhats?\s?app\b/i.test(c)) return null;
        const sep = "(?:saying|that|says|with message|message|:)";
        let m = c.match(new RegExp(`^(?:please\\s+)?(?:send\\s+(?:a\\s+)?)?whats?app(?:\\s+(?:message|msg))?\\s+to\\s+(.+?)\\s+${sep}\\s*(.+)$`, "i"))
            || c.match(new RegExp(`^(?:please\\s+)?(?:send\\s+(?:a\\s+)?)?(?:message|msg|text)\\s+(?:to\\s+)?(.+?)\\s+on\\s+whats?app\\s*${sep}?\\s*(.+)$`, "i"));
        if (m) return [{ to: m[1].trim(), message: m[2].trim() }];
        m = c.match(/^(?:please\s+)?send\s+(.+?)\s+to\s+(.+?)\s+on\s+whats?app$/i);
        if (m) return [{ to: m[2].trim(), message: m[1].trim() }];
        // Looser phrasing: drop "open whatsapp (and)" / "on whatsapp", then a send verb.
        c = c.replace(/^(?:please\s+)?(?:open|launch|start)\s+(?:the\s+)?whats?\s?app\s*(?:and\s+|then\s+|,\s*)?/i, "")
            .replace(/\s+(?:on|in|via|through|using)\s+whats?\s?app$/i, "")
            .replace(/^whats?\s?app\s+/i, "").trim();
        const verb = c.match(/^(send(?:ing)?|message|msg|text|tell|say)\s+(?:(?:a\s+)?(?:whats?\s?app\s+)?(?:message|msg)\s+)?(.+)$/i);
        if (!verb) return null;
        const tellFirst = /^(tell|message|msg|text)/i.test(verb[1]);
        let body = verb[2].replace(/^(?:a\s+)?(?:whats?\s?app\b\s*)?(?:(?:message|msg)\b\s*)?/i, "").trim();
        if (!body) return null;
        m = body.match(new RegExp(`^(?:to\\s+)?(.+?)\\s+${sep}\\s+(.+)$`, "i"));
        if (m) return [{ to: m[1].trim(), message: m[2].trim() }];
        m = body.match(/^(.+?)\s+to\s+(\S+(?:\s+\S+)?)$/i);
        if (m) return [{ to: m[2].trim(), message: m[1].trim() }, { to: m[2].split(" ")[0], message: m[1].trim() }];
        m = body.match(/^to\s+(\S+)\s+(.+)$/i);
        if (m) return [{ to: m[1], message: m[2].trim() }];
        const phone = body.match(/\+?\d[\d\s-]{8,}\d/);
        if (phone) {
            const message = body.replace(phone[0], " ").replace(/\s+/g, " ").replace(/^to\s+/i, "").trim();
            return message ? [{ to: phone[0], message }] : null;
        }
        const words = body.split(" ");
        if (words.length < 2) return null;
        const last = { to: words[words.length - 1], message: words.slice(0, -1).join(" ") };
        const first = { to: words[0], message: words.slice(1).join(" ") };
        return tellFirst ? [first, last] : [last, first];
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
        const command = normalizeCommand(text);
        const draft = parseWhatsAppSend(String(text).trim()) || parseWhatsAppSend(command);
        if (draft) {
            sendWhatsAppDraft(draft);
            return true;
        }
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

    function setDesktopAgentStatus(message, state = "") {
        if (!desktopAgentStatus) return;
        desktopAgentStatus.textContent = message;
        desktopAgentStatus.classList.toggle("is-saved", state === "connected");
        desktopAgentStatus.classList.toggle("is-error", state === "error");
    }

    function openVoiceSettingsPanel() {
        if (voiceSettings) voiceSettings.hidden = false;
        if (settingsToggle) settingsToggle.setAttribute("aria-expanded", "true");
        document.body.classList.add("menu-open");
    }

    async function pairDesktopAgent() {
        const code = desktopPairCodeInput?.value.trim() || "";
        if (code.length !== 8 || Array.from(code).some((character) => character < "0" || character > "9")) {
            setDesktopAgentStatus("Enter the 8-digit one-time code shown in the desktop agent terminal.", "error");
            desktopPairCodeInput?.focus();
            return;
        }
        if (!window.isSecureContext) {
            setDesktopAgentStatus("Open KALKI over HTTPS on the same computer as the agent.", "error");
            return;
        }
        setDesktopAgentStatus("Connecting to the local desktop agent…");
        try {
            const response = await fetch(`${DESKTOP_AGENT_URL}/v1/pair`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ code })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok || !data.ok || !data.token) throw new Error(data.message || "Pairing failed.");
            desktopSessionToken = data.token;
            if (desktopPairCodeInput) desktopPairCodeInput.value = "";
            setDesktopAgentStatus("Paired for this browser session. Each desktop action still needs approval.", "connected");
            refreshPendingDesktopApprovals(true);
        } catch (error) {
            const message = error?.message && error.message !== "Failed to fetch"
                ? error.message
                : "Could not reach the agent. Start it on this computer, allow local-network access, and try again.";
            setDesktopAgentStatus(message, "error");
        }
    }

    function refreshPendingDesktopApprovals(connected) {
        chatBox?.querySelectorAll('.desktop-action-card[data-desktop-state="pending"]').forEach((card) => {
            const approve = card.querySelector(".desktop-approve-button");
            const status = card.querySelector(".desktop-action-status");
            if (approve) approve.disabled = !connected;
            if (status) status.textContent = connected
                ? "Nothing happens until you approve."
                : "Pair the desktop in Settings before approving.";
        });
    }

    function detectDesktopAction(text) {
        const normalized = normalizeCommand(text).replace(/[.!?]+$/g, "").trim();
        const names = "calculator|calc|notes|notepad|text editor|browser|web browser";
        const forward = normalized.match(new RegExp(`^(?:please\\s+)?(?:open|launch|start)\\s+(?:the\\s+)?(${names})(?:\\s+please)?$`, "i"));
        const reverse = normalized.match(new RegExp(`^(${names})\\s+(?:open|launch|start)$`, "i"));
        const requested = (forward?.[1] || reverse?.[1] || "").toLowerCase();
        if (!requested) return null;
        if (requested === "calculator" || requested === "calc") return { id: "calculator", label: "Calculator" };
        if (requested === "notes" || requested === "notepad" || requested === "text editor") return { id: "notes", label: "the text editor" };
        return { id: "browser", label: "a blank tab in your default browser" };
    }

    async function executeDesktopAction(action) {
        if (!desktopSessionToken) throw new Error("Pair this desktop in Settings first.");
        const response = await fetch(`${DESKTOP_AGENT_URL}/v1/command`, {
            method: "POST",
            headers: {
                "Content-Type": "application/json",
                "Authorization": `Bearer ${desktopSessionToken}`
            },
            body: JSON.stringify({ action })
        });
        const data = await response.json().catch(() => ({}));
        if (!response.ok || !data.ok) {
            if (response.status === 401) {
                desktopSessionToken = null;
                setDesktopAgentStatus("This browser lost its pairing. Restart the agent to create a fresh code.", "error");
                refreshPendingDesktopApprovals(false);
            }
            throw new Error(data.message || "Desktop action was not completed.");
        }
        return data.message || "Desktop action completed.";
    }

    function showDesktopApprovalCard(action) {
        if (!chatBox) return;
        const card = document.createElement("div");
        card.className = "msg desktop-action-card";
        card.dataset.desktopState = "pending";
        const title = document.createElement("strong");
        title.textContent = "KALKI desktop action";
        const copy = document.createElement("p");
        copy.textContent = `Open ${action.label} on the paired computer?`;
        const status = document.createElement("p");
        status.className = "desktop-action-status";
        status.textContent = desktopSessionToken ? "Nothing happens until you approve." : "Pair the desktop in Settings before approving.";
        const actions = document.createElement("div");
        actions.className = "desktop-action-buttons";
        const approve = document.createElement("button");
        approve.type = "button";
        approve.className = "desktop-approve-button";
        approve.textContent = "Approve & open";
        approve.disabled = !desktopSessionToken;
        const cancel = document.createElement("button");
        cancel.type = "button";
        cancel.className = "desktop-cancel-button";
        cancel.textContent = "Cancel";
        actions.append(approve, cancel);
        card.append(title, copy, status, actions);
        if (!desktopSessionToken) {
            const settingsButton = document.createElement("button");
            settingsButton.type = "button";
            settingsButton.className = "desktop-settings-button";
            settingsButton.textContent = "Open Settings to pair";
            settingsButton.addEventListener("click", openVoiceSettingsPanel);
            card.appendChild(settingsButton);
        }
        cancel.addEventListener("click", () => { card.dataset.desktopState = "cancelled"; status.textContent = "Cancelled. Nothing was opened."; actions.remove(); });
        approve.addEventListener("click", async () => {
            approve.disabled = true;
            cancel.disabled = true;
            status.textContent = "Waiting for the local agent…";
            try {
                const result = await executeDesktopAction(action.id);
                card.dataset.desktopState = "completed";
                status.textContent = result;
            } catch (error) {
                status.textContent = error.message || "Desktop action failed. Nothing else was attempted.";
            }
        });
        chatBox.appendChild(card);
        document.body.classList.add("has-conversation");
        chatBox.scrollTop = chatBox.scrollHeight;
    }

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
            finishVoiceTurn();
            return;
        }
        // World time, unit conversions and dates: the Android app answers these itself, like "Hey Jarvis" does.
        const offlineReply = nativeOfflineAnswer(userText);
        if (offlineReply) {
            showMessage("KALKI", offlineReply, "ai");
            if (!ttsAutoRead?.checked && !voiceConversationActive) speak(offlineReply);
            finishVoiceTurn();
            return;
        }
        if (/whats?app/i.test(commandText) && handleLocalCommand(userText)) {
            finishVoiceTurn();
            return;
        }
        // Telegram / Notion commands, and "yes" / "no" for a message waiting to be sent (frontend/personal-connectors.js).
        if (window.KalkiConnectors?.wants(commandText)) {
            try {
                const result = await window.KalkiConnectors.handle(commandText);
                const text = result.message || "Done.";
                showMessage("KALKI", text, "ai");
                if (result.speak && !ttsAutoRead?.checked && !voiceConversationActive) speak(text);
            } catch (error) {
                console.error("Telegram/Notion error:", error);
                showMessage("SYSTEM", "Server is not reachable right now (it may be waking up, which can take up to a minute). Please try again. Nothing was sent.", "ai");
            } finally {
                finishVoiceTurn();
            }
            return;
        }
        const hasPendingFile = Boolean(window.kalkiPendingFile);
        const desktopAction = hasPendingFile ? null : detectDesktopAction(commandText);
        if (desktopAction) {
            showDesktopApprovalCard(desktopAction);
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
        if (!hasPendingFile && (googleIntent || (everydayTool && isExplicitToolRequest(commandText, everydayTool)) || (requestedSkill && isExplicitAction(commandText)))) {
            if (requestedSkill === "whatsapp" && handleLocalCommand(userText)) { finishVoiceTurn(); return; }
            let askAi = false;
            try {
                const result = await sendBackendCommand(commandText);
                // Backend can't do this one itself (for example translation): let Gemini answer.
                if (result.needsAI && getApiKey()) askAi = true;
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
                showMessage("SYSTEM", "Server is not reachable right now (it may be waking up, which can take up to a minute). Please try again. Nothing was executed.", "ai");
            } finally {
                if (!askAi) finishVoiceTurn();
            }
            if (!askAi) return;
        }

        if (handleLocalCommand(userText)) {
            finishVoiceTurn();
            return;
        }
        if (!getApiKey()) {
            showMessage("KALKI", "I need your Gemini API key before I can generate an AI reply. Settings is open so you can add it locally; no request was sent to Google.", "ai");
            openApiKeySettings();
            if (voiceConversationActive) stopVoiceConversation(true, "Voice chat paused. Add your AI key in Settings to continue.");
            else finishVoiceTurn();
            return;
        }
        messageInput.disabled = true;
        sendButton.disabled = true;
        sendButton.textContent = "...";
        publishKalkiAssistantState("solving");

        try {
            const interaction = await analyzeInteraction(userText);
            if (interaction?.clarification?.question) { showMessage("KALKI", interaction.clarification.question, "ai"); return; }
            const reply = await askGemini(interaction);
            showMessage("KALKI", reply, "ai");
        } catch (error) {
            console.error("JARVIS AI Error:", error);
            showMessage("SYSTEM", error.message, "ai");
        } finally {
            publishKalkiAssistantState("idle");
            messageInput.disabled = false;
            sendButton.disabled = false;
            sendButton.textContent = "SEND";
            finishVoiceTurn();
            if (!voiceConversationActive) messageInput.focus();
        }
    }

    function clearChat() {
        stopSpeaking();
        localStorage.removeItem(MEMORY_KEY);
        if (chatBox) chatBox.replaceChildren();
        document.body.classList.remove("has-conversation");
        if (messageInput) messageInput.value = "";
    }

    function setVoiceModeStatus(message, active = voiceConversationActive) {
        const voiceState = {
            active: Boolean(active),
            listening: Boolean(active && isListening && !voiceTurnPending),
            processing: Boolean(active && voiceTurnPending),
            status: String(message || "")
        };
        window.kalkiVoiceState = voiceState;
        window.dispatchEvent(new CustomEvent("kalki:voice-state", { detail: voiceState }));
        if (voiceModeStatus) {
            voiceModeStatus.textContent = message;
            voiceModeStatus.classList.toggle("is-active", active);
        }
        if (micButton) {
            micButton.textContent = active ? "⏹" : "🎙";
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
        voiceTurnPending = false;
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
        if (!keepSpeech) stopSpeaking(false);
        setVoiceModeStatus(statusMessage, false);
    }

    function toggleVoice() {
        if (voiceConversationActive) stopVoiceConversation();
        else startVoiceConversation();
    }

    // Android app: WebView has no working Web Speech API, so use the native
    // Android recognizer through the JarvisNative bridge with the same interface.
    function createNativeRecognition() {
        const bridge = window.JarvisNative;
        if (!bridge || typeof bridge.startListening !== "function") return null;
        try { if (typeof bridge.speechAvailable === "function" && !bridge.speechAvailable()) return null; } catch (_) { return null; }
        const rec = { lang: "en-IN", continuous: false, interimResults: false, onstart: null, onresult: null, onerror: null, onend: null,
            start() { bridge.startListening(this.lang || "en-IN"); },
            stop() { bridge.stopListening(); } };
        window.addEventListener("jarvis-native-speech", (event) => {
            let data = {};
            try { data = JSON.parse(event.detail || "{}"); } catch (_) { return; }
            if (data.type === "start") rec.onstart?.();
            else if (data.type === "result") rec.onresult?.({ results: [Object.assign([{ transcript: data.text || "" }], { isFinal: true })] });
            else if (data.type === "error") rec.onerror?.({ error: data.error || "unknown" });
            else if (data.type === "end") rec.onend?.();
        });
        return rec;
    }

    function setupVoice() {
        const NativeRecognition = createNativeRecognition();
        const SpeechRecognition = NativeRecognition ? function () { return NativeRecognition; } : (window.SpeechRecognition || window.webkitSpeechRecognition);
        if (!SpeechRecognition) {
            setVoiceModeStatus("Voice chat needs a browser with speech recognition, such as Chrome or Edge.", false);
            return;
        }

        recognition = new SpeechRecognition();
        recognition.lang = voiceInputLanguage?.value || "en-IN";
        recognition.continuous = false;
        recognition.interimResults = false;

        recognition.onstart = () => {
            recognitionStarting = false;
            isListening = true;
            if (!voiceConversationActive) {
                try { recognition.stop(); } catch (_) { /* Stop a late start after the user has exited voice mode. */ }
                return;
            }
            setVoiceModeStatus("Listening… speak naturally. Tap ⏹ to stop.", true);
        };

        recognition.onresult = (event) => {
            const text = Array.from(event.results || [])
                .filter((result) => result.isFinal)
                .map((result) => result[0]?.transcript || "")
                .join(" ").trim();
            if (!text || !messageInput || !voiceConversationActive) return;
            messageInput.value = text;
            voiceTurnPending = true;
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
            const subject = shared.title ? `\nTitle: ${shared.title}` : "";
            const body = shared.text ? `\nContent: ${shared.text}` : "\nContent: Shared file content is available for review in the originating app.";
            if (messageInput) { messageInput.value = `${action} this shared content.${subject}${body}\n\n[Draft — review and press Send to approve]`; messageInput.focus(); }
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
                    row.textContent = `📎 ${file.name || "Shared item"} · ${file.mimeType || type}`;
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
    desktopPairButton?.addEventListener("click", pairDesktopAgent);
    desktopPairCodeInput?.addEventListener("keydown", (event) => {
        if (event.key === "Enter") { event.preventDefault(); pairDesktopAgent(); }
    });
    desktopUnpairButton?.addEventListener("click", async () => {
        if (!desktopSessionToken) {
            setDesktopAgentStatus("No active pairing in this page. Restart the agent if it is still paired elsewhere.");
            return;
        }
        try {
            const response = await fetch(`${DESKTOP_AGENT_URL}/v1/disconnect`, {
                method: "POST",
                headers: { "Content-Type": "application/json", "Authorization": `Bearer ${desktopSessionToken}` },
                body: JSON.stringify({})
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok || !data.ok) throw new Error(data.message || "Could not disconnect.");
            desktopSessionToken = null;
            setDesktopAgentStatus(data.message || "Disconnected. The agent created a new one-time code.");
            refreshPendingDesktopApprovals(false);
        } catch (_) {
            desktopSessionToken = null;
            setDesktopAgentStatus("Could not reach the agent. This page cleared its token; restart the agent to reset pairing.", "error");
            refreshPendingDesktopApprovals(false);
        }
    });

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
    loadSavedChat();
    refreshApiKeyStatus();
    checkBackendStatus();
    console.log("JARVIS AI fallback system loaded successfully.");
});
