// Calls to KALKI's server, with a time limit and a note while it wakes up.
// The free server sleeps when nobody uses it and can take up to a minute to answer the first request. Without a time
// limit a call could hang forever; without a note the page looks frozen. backendFetch() gives up after 75 seconds and,
// once a call has waited 5 seconds, says "Waking the server, this can take up to a minute…" (through onSlow, or a small
// toast on the chat page). The note goes away when the answer comes.
// Works in the browser (window.KalkiBackend) and in Node for the tests (module.exports).
(function (root) {
    "use strict";

    const TIMEOUT_MS = 75000;
    const SLOW_AFTER_MS = 5000;
    const WAKING = "Waking the server, this can take up to a minute…";

    // The chat page's toast (kalki-extras.js), when there is one and the caller gave no onSlow. It is shared, so it goes
    // away only when the last slow call ends (a first call that answers must not hide the note of one still waiting).
    let slowCalls = 0;
    function defaultSlowNote(message) {
        slowCalls += 1;
        const extras = root.KalkiExtras;
        if (extras && typeof extras.toast === "function") extras.toast(message, "", null, TIMEOUT_MS);
    }
    function defaultDone() {
        slowCalls = Math.max(0, slowCalls - 1);
        if (slowCalls) return;
        const box = root.document && root.document.querySelector && root.document.querySelector(".kalki-toast");
        if (box && box.textContent === WAKING) box.remove();
    }

    /**
     * fetch(url, options) with a time limit. hooks: onSlow(message) once the call has waited slowAfterMs, onDone() when it
     * ends after onSlow was called, timeoutMs, slowAfterMs, and fetch/setTimeout/clearTimeout (the tests pass fakes).
     * A call that runs out of time rejects with an error named "TimeoutError" and no status, so the page's error text
     * says the server may be waking up.
     */
    function backendFetch(url, options, hooks) {
        const h = hooks || {};
        const opts = Object.assign({}, options || {});
        const doFetch = h.fetch || ((u, o) => root.fetch(u, o));
        const later = h.setTimeout || ((fn, ms) => root.setTimeout(fn, ms));
        const cancel = h.clearTimeout || ((id) => root.clearTimeout(id));
        const onSlow = typeof h.onSlow === "function" ? h.onSlow : defaultSlowNote;
        const onDone = typeof h.onDone === "function" ? h.onDone : (typeof h.onSlow === "function" ? null : defaultDone);
        const controller = new AbortController();
        const callerSignal = opts.signal;
        const passAbort = () => controller.abort();
        if (callerSignal) {
            if (callerSignal.aborted) controller.abort();
            else callerSignal.addEventListener("abort", passAbort, { once: true });
        }
        opts.signal = controller.signal;
        let slow = false, timedOut = false;
        const slowTimer = later(() => {
            slow = true;
            try { onSlow(WAKING); } catch (error) { console.warn("Waking note failed:", error && error.message); }
        }, h.slowAfterMs == null ? SLOW_AFTER_MS : h.slowAfterMs);
        const stopTimer = later(() => { timedOut = true; controller.abort(); }, h.timeoutMs == null ? TIMEOUT_MS : h.timeoutMs);
        const finish = () => {
            cancel(slowTimer); cancel(stopTimer);
            if (callerSignal) callerSignal.removeEventListener("abort", passAbort); // a long-lived signal keeps no dead listeners
            if (slow && onDone) {
                try { onDone(); } catch (error) { console.warn("Clearing the waking note failed:", error && error.message); }
            }
        };
        return Promise.resolve()
            .then(() => doFetch(url, opts))
            .then((response) => { finish(); return response; }, (error) => {
                finish();
                if (timedOut) throw Object.assign(new Error("The server took too long to answer. It may still be waking up; please try again."), { name: "TimeoutError", timedOut: true });
                throw error;
            });
    }

    const api = { backendFetch, fetch: backendFetch, TIMEOUT_MS, SLOW_AFTER_MS, WAKING };
    if (typeof module === "object" && module.exports) module.exports = api;
    else root.KalkiBackend = api;
})(typeof window !== "undefined" ? window : globalThis);
