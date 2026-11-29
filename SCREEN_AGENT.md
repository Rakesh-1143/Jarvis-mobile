# Voice screen agent

Jarvis can see the screen and do things by voice. It needs **Jarvis control** switched on
(Android Settings > Accessibility > Jarvis control).

## What to say

- Single tap: "Hey Jarvis, tap settings"
- Steps in a row: "open youtube then scroll down and tap the first video",
  "open notes, tap new note, type milk and eggs"
- Free task (uses your Gemini key): "agent, search blue shoes on amazon and open the first one",
  "screen agent: turn on dark mode in settings"
- Stop at any time: say "Hey Jarvis", or "Hey Jarvis, stop"

## Safety

- Never works on the lock screen, in payment, UPI, bank, wallet or password apps.
- Never types into password boxes.
- Asks "Tap Send, Boss?" and waits for "yes" before tapping anything that sends, deletes, buys, pays, books or posts.
- At most 12 steps per free task.
- Screen words are used only for the current command and never saved. Only free tasks send up
  to 40 short button labels to Gemini, never text typed in boxes.

Code: `ScreenAgent.java` (runs steps), `ScreenSteps.java` (understands the words, unit-tested),
`WhatsAppSender.java` (reads and taps the screen).
