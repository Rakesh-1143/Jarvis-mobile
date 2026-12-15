// The optional KALKI desktop agent: pairing with the one-time code it prints, and the approve-first cards for
// opening Calculator, the text editor or a browser tab on that computer. Nothing runs on the computer until the
// person taps Approve. The session token is kept in sessionStorage: it survives a reload or moving between KALKI pages in
// this tab, is forgotten when the tab closes, is never put in localStorage, and is cleared on Disconnect or when the agent refuses it.
// Closing the tab does not unpair the agent itself: a new tab gets "already paired" until a new code is made (type n there).
// Works in the browser (window.KalkiDesktop) and in Node for the tests (module.exports).
(function (root) {
    "use strict";

    function create({ chatBox, status: statusEl, codeInput, pairButton, unpairButton, openSettings, normalizeCommand, agentUrl,
        fetchImpl = (...args) => root.fetch(...args), doc = root.document, secure = () => root.isSecureContext, storage = sessionStore() }) {
        let token = readToken(storage);

        function setStatus(message, state = "") {
            if (!statusEl) return;
            statusEl.textContent = message;
            statusEl.classList.toggle("is-saved", state === "connected");
            statusEl.classList.toggle("is-error", state === "error");
        }

        function setToken(value) {
            token = value || null;
            try { if (token) storage?.setItem(TOKEN_KEY, token); else storage?.removeItem(TOKEN_KEY); }
            catch (error) { console.warn("Desktop pairing kept for this page only (tab storage blocked):", error && error.message); }
        }
        if (token) setStatus("Paired in this browser tab. Each desktop action still needs approval.", "connected");

        async function pair() {
            const code = codeInput?.value.trim() || "";
            if (code.length !== 8 || Array.from(code).some((character) => character < "0" || character > "9")) {
                setStatus("Enter the 8-digit one-time code shown in the desktop agent terminal.", "error");
                codeInput?.focus();
                return;
            }
            if (!secure()) {
                setStatus("Open KALKI over HTTPS on the same computer as the agent.", "error");
                return;
            }
            setStatus("Connecting to the local desktop agent…");
            try {
                const response = await fetchImpl(`${agentUrl}/v1/pair`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({ code })
                });
                const data = await response.json().catch(() => ({}));
                if (response.status === 409 || response.status === 410) throw new Error(PAIR_AGAIN[response.status]);
                if (!response.ok || !data.ok || !data.token) throw new Error(data.message || "Pairing failed.");
                setToken(data.token);
                if (codeInput) codeInput.value = "";
                setStatus("Paired in this browser tab. Each desktop action still needs approval.", "connected");
                refreshPending(true);
            } catch (error) {
                const message = error?.message && !isNetworkError(error)
                    ? error.message
                    : "Could not reach the agent. Start it on this computer, allow local-network access, and try again.";
                setStatus(message, "error");
            }
        }

        function refreshPending(connected) {
            chatBox?.querySelectorAll('.desktop-action-card[data-desktop-state="pending"]').forEach((card) => {
                const approve = card.querySelector(".desktop-approve-button");
                const status = card.querySelector(".desktop-action-status");
                if (approve) approve.disabled = !connected;
                if (status) status.textContent = connected
                    ? "Nothing happens until you approve."
                    : "Pair the desktop in Settings before approving.";
            });
        }

        function detectAction(text) {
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

        async function execute(action) {
            if (!token) throw new Error("Pair this desktop in Settings first.");
            const response = await fetchImpl(`${agentUrl}/v1/command`, {
                method: "POST",
                headers: {
                    "Content-Type": "application/json",
                    "Authorization": `Bearer ${token}`
                },
                body: JSON.stringify({ action })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok || !data.ok) {
                if (response.status === 401) {
                    setToken(null);
                    setStatus(`This browser lost its pairing. ${NEW_CODE_HINT}`, "error");
                    refreshPending(false);
                }
                throw new Error(data.message || "Desktop action was not completed.");
            }
            return data.message || "Desktop action completed.";
        }

        function showApprovalCard(action) {
            if (!chatBox) return;
            const card = doc.createElement("div");
            card.className = "msg desktop-action-card";
            card.dataset.desktopState = "pending";
            const title = doc.createElement("strong");
            title.textContent = "KALKI desktop action";
            const copy = doc.createElement("p");
            copy.textContent = `Open ${action.label} on the paired computer?`;
            const status = doc.createElement("p");
            status.className = "desktop-action-status";
            status.textContent = token ? "Nothing happens until you approve." : "Pair the desktop in Settings before approving.";
            const actions = doc.createElement("div");
            actions.className = "desktop-action-buttons";
            const approve = doc.createElement("button");
            approve.type = "button";
            approve.className = "desktop-approve-button";
            approve.textContent = "Approve & open";
            approve.disabled = !token;
            const cancel = doc.createElement("button");
            cancel.type = "button";
            cancel.className = "desktop-cancel-button";
            cancel.textContent = "Cancel";
            actions.append(approve, cancel);
            card.append(title, copy, status, actions);
            if (!token) {
                const settingsButton = doc.createElement("button");
                settingsButton.type = "button";
                settingsButton.className = "desktop-settings-button";
                settingsButton.textContent = "Open Settings to pair";
                settingsButton.addEventListener("click", openSettings);
                card.appendChild(settingsButton);
            }
            cancel.addEventListener("click", () => { card.dataset.desktopState = "cancelled"; status.textContent = "Cancelled. Nothing was opened."; actions.remove(); });
            approve.addEventListener("click", async () => {
                approve.disabled = true;
                cancel.disabled = true;
                status.textContent = "Waiting for the local agent…";
                try {
                    const result = await execute(action.id);
                    card.dataset.desktopState = "completed";
                    status.textContent = result;
                } catch (error) {
                    status.textContent = isNetworkError(error)
                        ? "Desktop agent not reachable. Start it, then tap Approve again."
                        : (error?.message || "Desktop action failed. Nothing else was attempted.");
                    // Let the person try again or cancel. Approve stays off only when this tab has no pairing left.
                    approve.disabled = !token;
                    cancel.disabled = false;
                }
            });
            chatBox.appendChild(card);
            doc.body.classList.add("has-conversation");
            chatBox.scrollTop = chatBox.scrollHeight;
        }

        pairButton?.addEventListener("click", pair);
        codeInput?.addEventListener("keydown", (event) => {
            if (event.key === "Enter") { event.preventDefault(); pair(); }
        });
        unpairButton?.addEventListener("click", async () => {
            if (!token) {
                setStatus(`No active pairing in this tab. If the agent is still paired elsewhere: ${NEW_CODE_HINT}`);
                return;
            }
            try {
                const response = await fetchImpl(`${agentUrl}/v1/disconnect`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json", "Authorization": `Bearer ${token}` },
                    body: JSON.stringify({})
                });
                const data = await response.json().catch(() => ({}));
                if (!response.ok || !data.ok) throw new Error(data.message || "Could not disconnect.");
                setToken(null);
                setStatus(data.message || "Disconnected. The agent created a new one-time code.");
                refreshPending(false);
            } catch (error) {
                console.warn("Desktop disconnect failed:", error && error.message);
                setToken(null);
                setStatus(`Could not reach the agent. This tab cleared its token. ${NEW_CODE_HINT}`, "error");
                refreshPending(false);
            }
        });

        return { pair, detectAction, showApprovalCard, execute, paired: () => Boolean(token) };
    }

    const TOKEN_KEY = "kalki.desktop.token";
    const NEW_CODE_HINT = "In the desktop agent window, type n and press Enter for a new code, then enter it here.";
    const PAIR_AGAIN = {
        409: `The desktop agent is already paired, probably with an earlier page. ${NEW_CODE_HINT} (This unpairs the old page.)`,
        410: `That pairing code expired (codes last 5 minutes). ${NEW_CODE_HINT}`
    };
    // fetch rejects with a TypeError ("Failed to fetch", "Load failed", "NetworkError…") or an AbortError when nothing answers.
    function isNetworkError(error) {
        if (!error) return false;
        if (error.name === "TypeError" || error.name === "AbortError" || error instanceof TypeError) return true;
        return /failed to fetch|load failed|networkerror|network request failed|aborted/i.test(String(error.message || ""));
    }
    function sessionStore() {
        try { return root.sessionStorage || null; } catch (error) { console.warn("Tab storage unavailable:", error && error.message); return null; }
    }
    function readToken(storage) {
        try { return (storage && storage.getItem(TOKEN_KEY)) || null; } catch (error) { console.warn("Tab storage unreadable:", error && error.message); return null; }
    }

    const api = { create, TOKEN_KEY, isNetworkError };
    if (typeof module === "object" && module.exports) module.exports = api;
    else root.KalkiDesktop = api;
})(typeof window !== "undefined" ? window : globalThis);
