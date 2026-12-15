# KALKI Everyday Tools

All Everyday Tools are registered in `backend/everyday-tools.js` and are reached through the existing `POST /api/command` interaction brain. Every tool is **explicit-action-only**: passive chat, incoming messages, timers, and wake-word arming never trigger actions.

## Local tools

Time uses the time zone the page sends (the browser's own zone) and falls back to India time (Asia/Kolkata, shown as IST) only when the page sends none or an unknown one. "Time in London" and other named cities use that city's zone; for a place it does not know, it says so instead of guessing. Dice/coin, jokes, motivation, and cryptographic strong-password generation work without a provider. Passwords are generated in memory and never stored. YouTube/Google/Wikipedia/song actions only open a URL after an explicit command; they never auto-play, send, or reply.

Timer returns a duration to the frontend. The browser starts the countdown only after the command is accepted, then uses an in-app spoken result and Notification API when permitted. Browser/WebView suspension, notification permission, and voice availability can limit delivery; no background guarantee is claimed.

## Provider-backed tools

All of these are free and need no API key; the server fetches them, never the page.

- **Weather**: Open-Meteo (`backend/weather-tool.js`). Current weather, or tomorrow's high, low and chance of rain for "weather tomorrow". The place is a place named in the words, else the city or coordinates the page sent, else the city of the page's time zone, else Hyderabad. The page never asks for location permission for this.
- **Tech news**: the top five Hacker News headlines (Hacker News public API).
- **Word meaning**: the first definition from the Free Dictionary API (dictionaryapi.dev); an unknown word gets "I could not find the word".
- **Bitcoin** (CoinGecko, in rupees), **currency conversion** (Frankfurter reference rates) and **Wikipedia** summaries (Wikipedia REST API).

Dictionary, Wikipedia and currency answers are cached for a short time; weather, Bitcoin and news are fetched fresh each time. When a provider fails, the reply says the tool is temporarily unavailable and no value is invented.

English→Telugu translation is not done by the backend: it replies that no translation provider is available and invents none, and the app passes the request to the chat AI only when an AI key is set.

`GET /api/tools` exposes registry metadata only. `GET /api/health` reports the tool IDs. Android uses the same frontend bridge and supports browser URL opening, timer notifications, and speech only where the WebView grants those capabilities. Provider credentials, if later added, must remain server environment variables.
