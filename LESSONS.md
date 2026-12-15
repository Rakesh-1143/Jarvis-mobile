# Lessons: teach Jarvis from its mistakes

When Jarvis does something wrong, tell it the right steps. Next time you say the same thing, it does it your way.

## What you can say

| Kind | Examples |
|---|---|
| Correct the last request (within 10 minutes) | "that was wrong, do it like this: open YouTube and play Believer", "no that's wrong, you should open Spotify", "you did it wrong, the right way is turn on the torch", "galat hai, open Spotify", "that was wrong" (Jarvis asks: "What should I have done?") |
| Teach without a mistake first | "remember, when I say lights, turn on the torch", "from now on when I say play music you should open Spotify", "remember when I say my usual it means the cold coffee from the cafe near office" |
| List | "what have you learned", "list my lessons", "what have I taught you" |
| Change | "change lesson 2 to open Gmail", "change the lesson about play music to open YouTube Music" |
| Delete | "forget lesson 2", "delete the lesson about play music", "forget that lesson", "forget all lessons" (asks first) |

Settings: KALKI setup screen → "Lessons you taught Jarvis" → **See and edit lessons**: tap a lesson to change its steps or delete it.

"Wrong app" and "I meant Claude" right after opening an app still teach an app name, as before.

## How it works

1. **Capturing** (`Lessons.talk`, plain Java, unit-tested). A correction is saved for your last request, together with what Jarvis did (from its own log). Jarvis confirms in one sentence: *"Got it, Boss. When you say play some music, I'll open youtube, then play believer."* and then does it the right way.
2. **Two kinds of lesson.** If every right step is a command Jarvis already knows, the lesson is a saved routine and is replayed on the phone. Otherwise your words are kept as the right meaning and given to the AI.
3. **Using it** (`LessonCommands.apply`, before the usual understanding):
   - The same words (ignoring filler like "please", "jarvis") → the lesson runs.
   - Similar words ("play some music in the car" vs a lesson for "play some music") → Jarvis asks: *"Boss, you taught me: when you say play some music, open youtube, then play believer. Should I do that now?"* No means it handles the request normally.
   - Different numbers ("alarm at 7" vs a lesson for "alarm at 6") or unrelated words → not used.
   - Every AI request also gets the most relevant lessons (up to 8) in its prompt, with the rule that a lesson that only partly fits must be asked about.
4. **Storage.** `lessons.jsonl` in the app's private files, on the phone only. At most 40 lessons; the least used goes first.

## Guardrails

- Never learned: payments, UPI, bank, cards, OTPs, PINs and passwords. Jarvis says it won't learn those.
- A lesson can't change "stop", "cancel", "yes", "no" or unlock.
- A lesson never skips a yes: steps that delete, tap, type or act on the screen are read back first ("Boss, as you taught me, I'll clear my notes. Shall I?"), and calls and messages still ask as always. The AI's plan is still checked by `PlanCheck` (deleting needs words that asked for it).
- Not on the lock screen: teaching, listing and changing lessons need the phone unlocked, and lessons are left out of the AI prompt while locked.
