# KALKI Advanced Intelligence foundation

This repository contains provider-neutral scaffolding for a consent-first upgrade. It is not a promise that a lightweight WebView can provide these capabilities.

## Boundaries
- The Android app exposes no screen-capture, camera or file-picker bridge to the page. The earlier `AdvancedIntelligenceBridge` was never called by the page and has been removed; `tests/native-bridge.test.cjs` checks that every bridge method the page calls exists, and that no unused one is exposed.
- `frontend/advanced-intelligence.js` renders a resizable glass-style status panel with hybrid keyboard/voice compatibility and local execution status. The panel always shows unavailable states rather than simulating capabilities.
- `backend/advanced-intelligence-backend.js` defines adapter boundaries for Gemini Live and OpenRouter. Provider secrets remain server-side environment variables; they must never be placed in the APK or frontend.
- Multi-step planning is preview-only. Every step is marked approval-required and the endpoint never executes a plan.
- PDF/source/image handling uses the page's own file input and files shared to KALKI from other apps (see `frontend/share-attach.js`). Persistent memory remains an explicit-save interface to be connected to a durable store later.

## Consent and testing rules
No background microphone, background screen capture, webcam access, autonomous app/system control, external sends, or provider uploads are enabled by this foundation. Real voice/vision/provider adapters require credentials, backend policy review, and physical OnePlus testing with the user granting each Android prompt.
