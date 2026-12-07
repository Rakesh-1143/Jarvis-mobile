# Scheduled WhatsApp messages

Say *"after 10 minutes send a WhatsApp message to Ravi saying hi"* and Jarvis sends it at that time, without you touching the phone.

## What you can say

| Kind | Examples |
|---|---|
| Relative time | "after 10 min send WhatsApp message to Ravi saying hi", "in 2 hours send good night to Amma", "after half an hour message Ravi saying I reached", "send hi to Ravi after 10 minutes", "message Ravi after 10 minutes saying hi" |
| Clock time | "at 5 pm send a message to Ravi saying happy birthday", "tonight at 9 send good night to Amma", "tomorrow at 9 am message Ravi saying all the best", "tomorrow morning send good morning to Amma", "at 5:30 …" (the next 5:30, morning or evening) |
| Telugu | "10 nimishala tarvata ravi ki hi ani message pampu", "ara ganta tarvata …", "2 gantala tarvata …", "sayantram 5 gantalaki …", "repu udayam 9 ki amma ki good morning ani message pampu" |
| Explicit | "schedule a WhatsApp message to Ravi saying I'll call you at 5 pm" (with "schedule", a time at the end always means *when*) |
| Manage | "list my scheduled messages", "do I have any pending messages", "scheduled messages chupinchu", "cancel the message to Ravi", "ravi ki message pampoddu", "cancel all scheduled messages" |

A time **inside the words** stays part of the message and is sent now as usual: *"send a message to Ravi saying I'll come in 10 minutes"*.

## How it works

1. **Understanding** (`ScheduledMessages`, plain Java, unit-tested). The time is found at the start, right before "saying", or at the end, and the rest is read by the normal message rules (English and Telugu). The time is kept as a small spec ("in 600", "today 17:00") until you say yes, so "in 10 minutes" counts from your yes.
2. **Setting it** (`ScheduledMessageCommands`). Jarvis finds the contact with the existing name matching. If the name fits several contacts ("Ravi" with Ravi Kumar and Ravi Teja) or none exactly ("Ravee"), it **asks which one**; it never guesses who gets a message. It reads everything back ("Boss, in 10 minutes I'll send hi to Ravi Kumar on WhatsApp. Okay?") and saves only after a clear yes. Not allowed from the lock screen. Between 1 minute and 7 days ahead, at most 20 waiting.
3. **Waiting**. Saved in `AutomationStore`, scheduled with `AlarmManager.setExactAndAllowWhileIdle`, which fires on time in Doze and battery saver (with "Alarms & reminders" allowed, as for reminders). After a restart the alarm is set again; a message missed by at most 15 minutes while the phone was off is still sent, an older one becomes a "not sent, tap to send" notification.
4. **Sending** (`ScheduledSender`).
   - A heads-up notification *"Sending your WhatsApp message to Ravi in 10 seconds"* with **Cancel**, and Jarvis says it (never the words, others may hear).
   - In a call or talking to Jarvis: waits and retries every 30 seconds.
   - Screen off: turns it on. Lock screen without a PIN, or kept open by Smart Lock: dismissed. **Locked with a PIN or fingerprint**: Android does not let any app open WhatsApp there, so Jarvis shows *"Unlock to send to Ravi"* and sends right after you unlock (up to 30 minutes, then "tap to send").
   - Opens the WhatsApp chat with the words typed; Jarvis control (accessibility) presses Send only when the message box holds exactly those words (the same safety as voice messages).
   - Result: a "Sent to Ravi" notification, or "Not sent to Ravi: tap to send" which opens the chat with the words ready. A phone that was locked goes back to the home screen and locks again.
5. **Failures handled**: WhatsApp not installed; Jarvis control off (a tap-to-send notification instead); contact not found or ambiguous (asked at setup time); a payment app opened (Jarvis control turns itself off as before, the message falls back to tap-to-send); phone locked; phone off at that time.

## For it to work fully by itself

- Turn on **Jarvis control** in Jarvis setup (Android accessibility).
- Allow **Alarms & reminders** for Jarvis, and set battery to **Unrestricted** (already asked by Jarvis setup).
- To send while the phone is in your pocket and locked, the phone must not need a PIN at that moment (no PIN, or Smart Lock "on-body detection"). Otherwise it is sent the moment you unlock.

## Not in this version

Repeating messages ("every day at 9 send good morning to Amma"), groups, and messages to numbers that aren't contacts.
