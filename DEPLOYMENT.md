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
3. Set `ALLOWED_ORIGIN` to the final HTTPS frontend origin (for example `https://<project>.vercel.app`).
4. Leave `WPP_BRIDGE_URL`, `WPP_BRIDGE_TOKEN`, and `WPP_SELF_CHAT_ID` blank until a private bridge is deliberately provisioned.
5. Verify the public Render URL returns `ok: true` from `/api/health`.

## Vercel/frontend (last-mile configuration)

Update the frontend's backend base/health and command URLs to the final Render HTTPS URL, then redeploy the static frontend. Do not set the backend URL to the Vercel frontend URL and do not expose `JARVIS_API_TOKEN` in Vercel client-side variables. After deployment, check that the frontend loads and that a read-only health request succeeds.

## Launch contract and billing safety

`GET /api/beta/access` and `GET /api/entitlements/status` are safe aliases for the process-memory entitlement scaffolding. `POST /api/beta/access` only records a pending request; it cannot approve access. Approval remains on the protected admin route `POST /api/admin/beta-access`, which requires the server token. No secrets or tokens are returned by these endpoints.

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
