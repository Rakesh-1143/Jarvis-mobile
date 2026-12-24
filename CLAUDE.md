# KALKI / Jarvis — notes for Claude sessions

KALKI ("Jarvis") is a voice assistant that controls the owner's Android phone by voice, like a human assistant:
it opens apps, calls, messages, reads and taps the screen, types, scrolls, sets alarms and reminders, and more.
The owner speaks English mixed with Telugu ("amma ki call cheyyi"). Their main ask: **everything they say should
just work on the phone, 24/7, hands-free.**

## Parts of the repo

| Path | What it is |
|---|---|
| `android/` | **The main product.** Native Android app (Java), package `com.growthos.jarvis`. Wake word "Hey Jarvis / Hey KALKI", always-on listening, phone control. See `android/README.md` ("What you can say" table lists every command). |
| `backend/` | Node server (`server.js`) on Render (`render.yaml`): AI, integrations, morning digest, keep-alive (`reliability.js`). Not auto-deployed: the owner redeploys on Render by hand. |
| `frontend/`, root `*.html` | Web app and site (GitHub Pages / Vercel). |
| `desktop-agent/` | Desktop helper. |
| `tests/` | Backend/desktop tests (`*.test.cjs`, run in CI "Backend and desktop tests"). |
| `.github/workflows/` | `Android APK` (builds the APK on every PR and on main), backend tests, keep-alive ping, morning digest. |

## Android app: how a command flows

1. `WakeWordService` (foreground mic service) hears the wake word, records the command, gets recognizer guesses.
2. `VoiceCommand.parse(text)` turns words into a typed command (`VoiceCommand.Type`, `target`, `message`).
   Order inside: Telugu-English rewrite (`Spoken.telugu`) → everyday phrasings (`Phrasings`) → `parseText`
   (`Everyday.parse` first, then scroll/media/apps/messages…, then `device()` → `SystemControl`, `ScreenControl`,
   `DeviceControl`, `Toggles`, …). Multi-step and repeats: `VoiceCommand.stepTexts` / `runsAsSteps`.
3. Unknown → `brain()` asks Gemini (`GeminiClient`, owner's own key) to pick an allowed action
   (`VoiceCommand.fromBrain` validates it). No key: questions open Google, otherwise "I didn't understand".
4. `WakeWordService.execute()` runs it. Screen work goes through the accessibility service `WhatsAppSender`
   ("Jarvis control"): tap by words, type, scroll, gestures, screenshots (Android 11+), reading screen text.
   `ScreenAgent` does multi-step jobs inside apps with Gemini + screenshots.

Key files: `VoiceCommand.java`, `WakeWordService.java`, `WhatsAppSender.java`, `ScreenControl.java` (screen
phrases + pure helpers), `Everyday.java` (storage, e-mail, nearby, news, calendar, cabs, Wi-Fi/Bluetooth,
"send this/money" routing), `Spoken.java` (Telugu rules), `SystemControl.java`, `Toggles.java`, `Readiness.java`
("what do you still need?" setup checklist), `Memory.java` (facts the owner asked to remember), `JarvisNotifications.java`.

**Rule:** parsing and wording live in plain-Java classes/methods (no Android calls) so they are unit-tested;
Android work stays in services. Create `Handler`s lazily (unit tests have no main looper).

## Safety rules (keep them)

- Never act inside bank/UPI/wallet/trading/password apps (`WhatsAppSender.BLOCKED`), never type in or screenshot
  with a password box showing, nothing private on the lock screen (`VoiceCommand.isPrivate`).
- Send, Delete, Pay, Buy, Block, Call, Allow… ask a spoken "yes" first (`ScreenSteps.risky`, `AgentRules.sensitive`).
- Jarvis never sends money ("send 500 to Ravi" → refuses). Cab bookings/orders are only opened, the owner pays.
- Long numbers and e-mails are masked before screen text goes to Gemini (`ScreenControl.maskForAi`).
- "Close this popup" never taps OK. Memory never stores passwords/PINs/bank details.

## Testing

- Android unit tests: `android/app/src/test/java/com/growthos/jarvis/*Test.java` (JUnit 4, ~158 tests).
  CI builds the APK with Gradle. Locally (no Android SDK in the cloud container) the previous sessions compiled
  against Robolectric's `android-all` jar from Maven Central plus JUnit; rebuild that script if needed.
- When adding a phrase, add an exact-expectation test and check older tests still pass (they guard against
  phrase collisions, e.g. "open gallery" must stay OPEN_APP, "6 ki alarm pettu" must stay ALARM).
- Nothing has been tested on a real phone by Claude; the owner tests on a OnePlus Nord CE3 5G.

## Workflow the owner approved

- Never push to `main`. Branch → commit → push → open a PR (`gh api repos/Rakesh-1143/jarvis-mobile/pulls`)
  → wait for the "Build debug APK" check → **merge it yourself when green** (owner said "if any PR merge is there
  you can merge it"; use `gh api -X PUT .../pulls/N/merge -f merge_method=merge`).
- The clone may track only `main`; for a new branch add a fetch refspec before `git branch --set-upstream-to`.
- Update `android/README.md` "What you can say" for new commands, and the spoken help text in `WakeWordService`.
- No model names in commits/PRs/code. Keep the owner's personal details private.

## Things only the owner can do

Install the newest APK from the Actions tab; say "what do you still need?" and grant every permission
(mic, Jarvis control accessibility, notification reading, contacts, phone, alarms, battery unrestricted,
default assistant, Gemini key); redeploy the backend on Render.

## Ideas not done yet

Sharing live location (needs location permission + a location foreground-service type), payments (deliberately
not supported), testing everything on the real phone and fixing what the owner reports.
