# Scheduled WhatsApp messages

Say *"after 10 minutes send a WhatsApp message to Ravi saying hi"* and Jarvis sends it at that time, without you touching the phone.

## What you can say

| Kind | Examples |
|---|---|
| Relative time | "after 10 min send WhatsApp message to Ravi saying hi", "in 2 hours send good night to Amma", "after half an hour message Ravi saying I reached", "send hi to Ravi after 10 minutes", "message Ravi after 10 minutes saying hi" |
| Clock time | "at 5 pm send a message to Ravi saying happy birthday", "tonight at 9 send good night to Amma", "tomorrow at 9 am message Ravi saying all the best", "tomorrow morning send good morning to Amma", "at 5:30 …" (the next 5:30, morning or evening) |
| Later days | "send happy birthday to Ravi on 28 December at 9 am", "on Saturday at 9", "day after tomorrow at 7", "after 3 days at 9 am", "ellundi 9 ki ravi ki …", "parso subah 9 baje ravi ko …", "january 1 ki ravi ki happy new year pampu" (then Jarvis asks the time) |
| Groups | "send good morning to family group tomorrow at 7 am", "repu udayam 7 ki family group lo good morning pettu" |
| Telugu | "10 nimishala tarvata ravi ki hi ani message pampu", "ara ganta tarvata …", "2 gantala tarvata …", "sayantram 5 gantalaki …", "repu udayam 9 ki amma ki good morning ani message pampu" |
| Explicit | "schedule a WhatsApp message to Ravi saying I'll call you at 5 pm" (with "schedule", a time at the end always means *when*) |
| Repeating | "every day at 9 send good morning to Amma", "send good morning to Amma every day at 9 am", "every Monday at 10 send the report reminder to Ravi", "every weekday at 8 message Ravi saying leaving home", "every weekend at 10 …", "prati roju 9 ki amma ki good morning ani message pampu" |
| Manage | "list my scheduled messages", "do I have any pending messages", "scheduled messages chupinchu", "cancel the message to Ravi", "ravi ki message pampoddu", "cancel all scheduled messages" |

A time **inside the words** stays part of the message and is sent now as usual: *"send a message to Ravi saying I'll come in 10 minutes"*.

## How it works

1. **Understanding** (`ScheduledMessages`, plain Java, unit-tested). The time is found at the start, right before "saying", or at the end, and the rest is read by the normal message rules (English and Telugu). The time is kept as a small spec ("in 600", "today 17:00") until you say yes, so "in 10 minutes" counts from your yes.
2. **Setting it** (`ScheduledMessageCommands`). Jarvis finds the contact with the existing name matching. If the name fits several contacts ("Ravi" with Ravi Kumar and Ravi Teja) or none exactly ("Ravee"), it **asks which one**; it never guesses who gets a message. It reads everything back ("Boss, in 10 minutes I'll send hi to Ravi Kumar on WhatsApp. Okay?") and saves only after a clear yes. Not allowed from the lock screen. Between 1 minute and a year ahead (`LaterDay` reads the date, and the full date is read back), at most 20 waiting.
3. **Waiting**. Saved in `AutomationStore`, scheduled with `AlarmManager.setExactAndAllowWhileIdle`, which fires on time in Doze and battery saver (with "Alarms & reminders" allowed, as for reminders). After a restart the alarm is set again; a message missed by at most 15 minutes while the phone was off is still sent, an older one becomes a "not sent, tap to send" notification.
4. **Sending** (`ScheduledSender`).
   - A heads-up notification *"Sending your WhatsApp message to Ravi in 10 seconds"* with **Cancel**, and Jarvis says it (never the words, others may hear).
   - In a call or talking to Jarvis: waits and retries every 30 seconds.
   - Screen off: turns it on. Lock screen without a PIN, or kept open by Smart Lock: dismissed. **Locked with a PIN or fingerprint**: see "Sending while the phone is locked" below.
   - Opens the WhatsApp chat with the words typed; Jarvis control (accessibility) presses Send only when the message box holds exactly those words (the same safety as voice messages).
   - Result: a "Sent to Ravi" notification, or "Not sent to Ravi: tap to send" which opens the chat with the words ready. A phone that was locked goes back to the home screen and locks again.
   - **Groups**: a group has no number, so its chat is found by its exact title with WhatsApp's own search, both when it is scheduled (so the right one is read back) and when it is sent. Send is pressed only while that chat is open. This needs Jarvis control; without it, a notification opens WhatsApp's "send to" list with the words ready.
5. **Failures handled**: WhatsApp not installed; Jarvis control off (sent as a reply to that person's WhatsApp notification when there is one, after the same 10-second Cancel countdown; otherwise a tap-to-send notification); contact not found or ambiguous (asked at setup time); a payment app opened (Jarvis control turns itself off as before, the message falls back to tap-to-send); phone locked; phone off at that time.

## Sending while the phone is locked

Android lets no app open WhatsApp behind a PIN, pattern or fingerprint lock, and Jarvis never stores or types your PIN for this. So when a message is due on a locked phone, Jarvis tries, in order:

1. **Reply from the lock screen**: if that person has a WhatsApp notification on the phone (a one-to-one chat whose title is exactly the contact's name, never a group), the message is sent through its Reply box, with nothing unlocked. Needs notification access.
2. **Unlock to send**: the screen turns on with "Send WhatsApp message to Ravi?" over the lock screen (full-screen notification). One fingerprint touch, or "Unlock and send", and it goes at once. The words are not shown on the lock screen.
3. **On your next unlock**, up to 30 minutes later; after that it becomes "Not sent: tap to send", never a surprise late message.

For no touch at all, let Smart Lock (or Extend Unlock) keep the phone unlocked when safe: trusted devices (watch, earbuds), trusted places, or on-body detection where the phone has it. Then Jarvis sends by itself.

## When it doesn't send

Jarvis setup → **Scheduled WhatsApp messages** shows every requirement (WhatsApp, Jarvis control on *and running*, alarms & reminders, battery unrestricted, notification access, full-screen notifications, screen lock) and a step-by-step log of the last messages (time came, the lock and control state, which step was taken, sent or the exact reason it wasn't). "Copy this log" puts it on the clipboard; it is also in `adb logcat -s KalkiWaLater`. The words of messages are never logged.

A message whose time came is kept on disk until it is sent or reported, so if Android stops Jarvis in the middle (common on Motorola), it carries on when Jarvis control reconnects or the phone restarts.

## For it to work fully by itself

- Turn on **Jarvis control** in Jarvis setup (Android accessibility).
- Allow **Alarms & reminders** for Jarvis, and set battery to **Unrestricted** (already asked by Jarvis setup).
- To send while the phone is in your pocket and locked, the phone must not need a PIN at that moment (no PIN, or Smart Lock "on-body detection"). Otherwise it is sent the moment you unlock.

## Repeating messages

*"Every day at 9 send good morning to Amma"* sends it every day, each time exactly like a one-time message: the contact must be exactly one person (Jarvis asks otherwise), it is read back (*"Boss, every day at 9:00 AM I'll send good morning to Amma on WhatsApp, starting tomorrow at 9:00 AM. Okay?"*) and saved only after a clear yes, never from the lock screen, and every time it fires there is the 10-second countdown with **Cancel**.

- **Repeats**: every day (also "every morning", "daily", "prati roju"), every Monday … Sunday, every weekday (Monday to Friday) and every weekend. "At 9" with no AM/PM means 9 AM, "at 5" means 5 PM (7 to 11 are mornings); a day part decides it ("every night at 10"). No time: 9 AM, or the day part's time.
- **Each time** (`RepeatingMessages`, plain Java, unit-tested): the message is sent once, and the next time is saved the moment it fires, before sending. So a send that fails, is cancelled from the countdown ("this time's message is cancelled; it will still go every day at 9 AM") or is cut short by Android never ends the series.
- **Phone off**: a repeat missed by at most 15 minutes is still sent; an older one gives one "Not sent: tap to send" notification and then waits for its next time. Never a burst of catch-up sends.
- **List and cancel**: "list my scheduled messages" says *"To Amma, every day at 9:00 AM (next: tomorrow at 9:00 AM): good morning."* "Cancel the good morning message to Amma", "stop the daily message to Amma", "stop sending good morning to Amma" or "cancel the message to Amma" stop the whole series (including one counting down right now). A repeating message counts as one of the 20 that can wait.

## Not in this version

Messages to numbers that aren't contacts and have no WhatsApp chat yet.
