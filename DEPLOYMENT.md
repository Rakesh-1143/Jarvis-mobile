# KALKI deployment

The repository contains a static frontend and a private Node backend. The intended production split is:

- **Backend:** Render web service created from the repository's `render.yaml` (`jarvis-secure-backend`, root directory `backend`). Render exposes the service URL used by the frontend, for example `https://jarvis-secure-backend.onrender.com`.
- **Frontend:** Vercel or GitHub Pages static hosting. The frontend must call that Render URL, not the Vercel frontend URL, for `/api/health`, `/api/command`, and other backend APIs.

## Render (backend)

1. In Render, create a Blueprint from this repository, or create a Node web service with the same settings as `render.yaml`:
   - root directory: `backend`
   - build command: `npm install`
   - start command: `npm start`
   - health check: `/api/health`
2. Keep `JARVIS_API_TOKEN` secret. The Blueprint generates one; do not copy it into the frontend or GitHub.
3. `ALLOWED_ORIGIN` is the list of websites (comma-separated) whose pages may call the API from a browser. If unset it
   is `https://rakesh-1143.github.io` (the app's own GitHub Pages site), never every website. Add another origin only
   if the frontend moves, for example `https://rakesh-1143.github.io,https://<project>.vercel.app`.
   Set `JARVIS_PERSONAL_KEY` too: Gmail, Calendar and Drive answers, and connecting or disconnecting a Google account,
   need this key (the app sends it from Connectors → Personal key) or the server token. Without it they are refused.
   Use a random key of at least 24 characters (for example `openssl rand -base64 32`); a shorter key is not accepted.
   After 10 wrong keys or tokens from one address, that address gets "429 Too many tries" for 15 minutes. On Render the
   visitor's address comes from the `CF-Connecting-IP` header (Render puts Cloudflare in front of every service);
   elsewhere set `TRUST_PROXY=1` only if a proxy you control adds `X-Forwarded-For`.
   `JARVIS_API_TOKEN` must also be at least 24 characters.
   Set `REDIS_URL` (Render Key Value) so Google tokens, beta users, usage, activation keys and feature flags survive
   restarts and deploys; without it they live in memory only. If Redis can't be reached at start, nothing is written
   until the saved data has been read, so a short outage never wipes saved users or keys.
   Activation keys from the Admin dashboard are one-time: a user sends `POST /api/access/activate` with
   `{ "email", "key" }`, is approved, and the key is deleted.
4. Leave `WPP_BRIDGE_URL`, `WPP_BRIDGE_TOKEN`, and `WPP_SELF_CHAT_ID` blank until a private bridge is deliberately provisioned.
5. Verify the public Render URL returns `ok: true` from `/api/health`.

## Vercel/frontend (last-mile configuration)

Update the frontend's backend base/health and command URLs to the final Render HTTPS URL, then redeploy the static frontend. Do not set the backend URL to the Vercel frontend URL and do not expose `JARVIS_API_TOKEN` in Vercel client-side variables. After deployment, check that the frontend loads and that a read-only health request succeeds.

## Launch contract and billing safety

`GET /api/beta/access` and `GET /api/entitlements/status` are safe read-only checks of a user's beta entitlement (saved in Redis when `REDIS_URL` is set). `POST /api/beta/access` only records a pending request; it cannot approve access, answers the same for every email, and allows 5 requests an hour per address. Approval remains on the protected admin route `POST /api/admin/beta-access`, which requires the server token. No secrets or tokens are returned by these endpoints.

Billing remains disabled: checkout returns `BILLING_DISABLED`, webhook verification is a placeholder, and no provider SDK, charge, entitlement upgrade, or payment state change is enabled. Do not add billing credentials or enable checkout as part of this deployment.

The backend is explicit-command-only. It does not poll chats or auto-reply. Connectors are invoked only through authenticated commands from the KALKI frontend.

## Running 24/7

- **Keep-alive (built in):** on Render the server pings its own `/api/health` every 10 minutes (it uses `RENDER_EXTERNAL_URL`, which Render sets), so the free plan never puts it to sleep. Set `KEEP_ALIVE=off` to stop this, or `KEEP_ALIVE_URL` to ping a different URL. One always-on free service fits in Render's 750 free hours a month.
- **Keep-alive (GitHub):** `.github/workflows/keep-alive.yml` calls `/api/health` every 10 minutes and wakes the server if it was asleep or restarting. It uses the `JARVIS_BACKEND_URL` repository secret if set, otherwise `https://jarvis-backend-s5xl.onrender.com`. GitHub pauses scheduled workflows after 60 days without a commit; re-enable it under Actions if that happens.
- **Self-recovery:** every outbound request times out after `FETCH_TIMEOUT_MS` (10 s), a stray promise error is logged instead of crashing, a real crash exits so Render restarts the service, and deploys (SIGTERM) let open requests finish.
- **Check it:** `GET /api/health` now also returns `version`, `startedAt`, `uptimeSeconds` and `keepAlive` (on/off, last ping).

## Morning digest (Telegram)

Every morning at about 6:53 AM India time, `.github/workflows/daily-ai-launch.yml` asks the backend to send a digest to **your own** Telegram chat: weather for `DIGEST_CITY` (default Hyderabad), AI launches from the last 24 hours, and top tech news.

1. On Render, set `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHAT_ID` (see `TELEGRAM_NOTION.md`). Optional: `DIGEST_CITY`.
2. In GitHub → Settings → Secrets and variables → Actions, add `JARVIS_API_TOKEN` (the same value as on Render). Optional: `JARVIS_BACKEND_URL`.
3. Test it: Actions → **JARVIS morning digest** → Run workflow (tick "dry run" to only see the message).

The routes are `POST /api/automation/morning-digest` and `POST /api/automation/daily-ai-launch` (AI launches only). Both need `Authorization: Bearer <JARVIS_API_TOKEN>`, send only to the owner's own chats (`TELEGRAM_CHAT_ID`, or `WPP_SELF_CHAT_ID` through the WhatsApp bridge), and accept `{"dryRun": true}`. A source that is down is listed as unavailable; nothing is made up. If no chat is set up the route answers 503 and sends nothing.

## Admin dashboard

`frontend/admin.html` unlocks with the server token (`JARVIS_API_TOKEN`) and now works end to end (`backend/admin-routes.js`):

- **Health:** backend, WhatsApp bridge, Gemini, keep-alive, Telegram and daily digest.
- **Feature flags** that really switch things: `keepAlive` (self-ping on/off without a redeploy) and `dailyDigest` (the morning digest routes refuse while off). `explicitActionOnly` is a safety lock and always stays on. Flags are saved in Redis when `REDIS_URL` is set, otherwise until the next restart.
- **Users and beta access:** add pending users, approve, suspend or revoke. `POST /api/beta/access` only records a pending request; `POST /api/admin/beta-access` approves. Public checks never create users. Users are saved in Redis when `REDIS_URL` is set, otherwise in server memory (cap 1,000). **Privacy delete** removes one user's record and usage for good, including the saved copy.
- **Audit log** of admin actions and digest sends, **export** (downloads a JSON file), and logout. "Logout all" explains that rotating `JARVIS_API_TOKEN` on Render is what locks out every device.
- **WhatsApp policy** (read-only status) and the bridge control routes listed in `backend/README.md`.
- **Billing:** `GET /api/billing/status` and `POST /api/billing/checkout` (always `BILLING_DISABLED`, 503).

A known address called with the wrong method answers 405; unknown addresses answer 404.
