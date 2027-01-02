# KALKI Android shell

Thin, secure Android WebView wrapper around the deployed `frontend/`. Package ID remains `com.growthos.jarvis`; no backend credentials, API keys, or bundled secrets are embedded. The build-time URL must be HTTPS and defaults to the GitHub Pages frontend.

## Final KALKI wake experience
- Wake is OFF by default. The user explicitly enables it from the frontend and grants microphone/notification permissions. Once enabled it stays on (also after a restart) until the user turns it off.
- `WakeWordService.java` is an Android foreground microphone service with a visible ongoing notification and a **Stop KALKI** action. It uses `START_STICKY` only after explicit enablement so Android can reconnect the user-enabled service after process pressure; an explicit Stop destroys it and switches the watchdog off.

## Always on (24/7)
- `KeepAlive.java` is a watchdog alarm: every 15 minutes, and soon after a reboot, an app update, a swipe-away or a crash, it checks that listening runs while the user has it on. After failures it retries after 2, 4 and 8 minutes, then every 15.
- Android only lets an app switch the microphone on from the background when it is the **default digital assistant** (Android 11+), and never straight from the boot message (Android 14+). With KALKI as default assistant the watchdog restarts listening by itself; otherwise it shows a **"KALKI stopped listening — tap to turn on"** notification. It never fails silently.
- Jarvis setup → **Always on (24/7)** shows the watchdog, how often it restarted listening, and buttons for the three things 24/7 needs: default assistant, alarms & reminders permission, and Battery → Unrestricted (asked through Android's own dialog).
- Low-battery sleep still applies if the user chose it.

## Daily briefing
- Say **"brief me every morning at 7"** (or "daily briefing at 6:30 am"); **"stop my daily briefing"** turns it off. It is a daily KALKI routine, so it survives restarts.
- At that time KALKI builds the usual briefing (time, battery, calendar, next alarm, notes, and the weather and top 3 news headlines when online), shows it as a notification (details hidden on the lock screen), and says it aloud if listening is on and the phone is not in a call, on silent or vibrate. On a locked phone it only says the briefing is ready.
- Commands are heard by the phone's online speech engine whenever there is internet (`SpeechRoute`): it understood far more in tests on a real phone. The engine on the phone (`EXTRA_PREFER_OFFLINE`) is used without internet, for the same command said again after the online one heard nothing, and always for a spoken password. Jarvis setup and the self-test show how many commands each engine heard. It is **not** a deterministic always-on hotword engine: recognition availability, Telugu/English language packs, OEM policy, and network fallback remain device-dependent.
- Both **“Hey KALKI”** and legacy **“Hey Jarvis”** are accepted. On a bare wake phrase the service speaks the exact Telugu acknowledgement **“చెప్పండి Boss”**, then listens for one command. A wake phrase with an inline command is also supported.
- “Stop KALKI” / “Stop Jarvis” stops the foreground listener. External actions remain explicit; no incoming-message auto-replies or automatic messaging are implemented.
- Telugu TTS uses `te-IN` when the device has the voice data and safely falls back to `en-IN` only if Telugu TTS data is unavailable. The acknowledgement text is not changed.

## What you can say (highlights)
Everything below is understood on the phone itself: fast, and it works offline. Anything else goes to the AI with your own key: a free Gemini key (AIza…), a free OpenRouter key (sk-or-…) or a Claude key (sk-ant-…). Paste it in KALKI Settings or in Jarvis setup → AI key; it is stored encrypted on the phone and you pay your AI provider directly. You can save a key for each AI: the last one you save is asked first, and when it fails (refused, out of credit, at its limit, too slow or down) the next saved key answers, Gemini first, and Jarvis tells you.

| You say | Jarvis does |
|---|---|
| "amma ki call cheyyi", "call mom" (finds "Amma"), "call nanna", "call akka" | Calls the right person; asks before every call |
| "ravi ki hi ani message pampu", "send message to Ravi saying I'm on the way" | WhatsApp message; you confirm |
| "after 10 minutes send a WhatsApp message to Ravi saying hi", "at 5 pm message Amma saying happy birthday", "10 nimishala tarvata ravi ki hi ani message pampu", "list my scheduled messages", "cancel the message to Ravi" | **Scheduled WhatsApp message, sent by itself**: you say yes once when you set it; at the time Jarvis announces it (with a Cancel button), opens the chat and presses Send. Needs Jarvis control on. If the phone is locked with a PIN then, it sends right after you unlock. See [WHATSAPP_SCHEDULE.md](../WHATSAPP_SCHEDULE.md) |
| "time entha", "volume penchu", "torch on cheyyi", "music aapu", "selfie theeyi" | Telugu-English commands |
| "set a timer for five minutes", "wake me up at half past six", "remind me in half an hour to call Ravi" | Numbers said as words |
| "wake me up tomorrow morning 5", "call Ravi today evening 6", "remind me tonight 11 30 to lock the door" | The part of the day first and no "at": set for the hour that was said |
| "send happy new year to Ravi tonight at 12", "raat 12 baje wifi band karo", "remind me on Friday night at 12 to lock the gate" | Twelve at night is midnight (`Midnight`): "Friday night at 12" is the night after Friday, "31 December at midnight" is New Year. A message's day and time are read back before it is set |
| "tonight at 9 call Ravi", "at 12 message Ravi happy new year", "turn on dnd every night at 10" | The time may come first or last |
| "remind me on Diwali to call Ravi", "on the last day of every month to pay the maid", "on the 5th and 20th of every month", "every day for 5 days", "every day until Friday" | **Reminders on special days**, for a number of days, or until a day |
| "start a rice timer for 10 minutes", "how much time is left on the rice timer" | **Timers with a name** |
| "take a photo and send it to Ravi", "click a photo of me" | Takes the photo; "send it" then opens Ravi's chat to pick it there, because Android gives Jarvis no way to another app's photo |
| "play believer", "play kesariya on spotify", "believer song pettu" | **Starts the song**: YouTube Music or Spotify play it straight away; on YouTube, Jarvis control taps the first video once the results are on screen |
| "play a song", "gaana bajao", "oka paata pettu" | **Any music**: what was paused goes on; with nothing to go on with, Jarvis asks "What should I play?" and starts it |
| "turn on the torch and set a timer for 5 minutes" | Several commands in one sentence |
| "when I say good night, turn on do not disturb and set an alarm for 6 am" | Makes a **routine**; then just say "good night". "What are my routines", "delete the good night routine" |
| "I spent 200 on lunch", "lunch ki 200 kharchu", "how much did I spend this week", "on food this month", "delete the last expense" | **Spending tracker** (kept on the phone) |
| "I lent Ravi 500", "I owe Priya 200", "Ravi paid me back 200", "who owes me money", "ravi ko 500 udhaar diya", "delete the last loan" | **Loan notes** (kept on the phone; Jarvis never pays) |
| "I took my BP tablet", "did I take my medicine today", "dawai kha li", "delete the last medicine" | **Medicine log**: says when you told it, and points out a second dose |
| "I kept my passport in the top drawer", "mera passport kahan hai", "Ravi's birthday is on 5 March", "whose birthday is next" | **Where things are and birthdays** (birthdays are also in the morning briefing) |
| "Write a calculator in HTML", "prime number ka code likho", "login page code raayi"; then "make the buttons blue", "explain it", "undo", "copy it", "save it", "share it" | **Code by voice** (needs an AI key): the code is shown while it is written, Jarvis says in a sentence what it made and keeps listening for changes. The code is never run |
| "Tea or coffee, you choose", "pick a name from Ravi, Priya and Amit", "7 times table" | **Choose for me** and times tables |
| "remember that my keys are in the top drawer", then "where are my keys" / "naa keys ekkada" | Answers from what you told it |
| "brief me every morning at 7" | Daily briefing at that time |
| "why did you stop listening", "endhuku aagipoyav" | Checks Battery Saver, battery limits, default assistant and Data Saver, and says what to fix |
| "do it again" / "malli cheyyi", "undo that", "turn it off" / "adi off cheyyi" | **Context**: about the last thing Jarvis did (15 minutes) |
| "add milk, eggs and bread to my shopping list", "what's on my shopping list", "remove milk from my shopping list", "shopping list lo milk add cheyyi" | **Lists** (shopping, to-do, or any name) |
| "remind me tomorrow at 9 to call Ravi", "remind me every day at 8 am to take medicine", "on Friday at 5 pm", "what are my reminders" | **Reminders** for any day or on repeat; spoken when they fire |
| "remind me to buy milk when I reach the shop", "when I get home, remind me to call mom", "every time I leave office remind me to take the charger", "ghar pahunchne par mummy ko call karna yaad dilana"; "this is home", "save office at cyber towers Hyderabad", "what places do you know", "forget the gym" | **Reminders at a place** (`PlaceReminder` the words, `Places` the rules, `PlaceWatch` the looks, `PlaceJobs` the answers): spoken and shown on arriving or leaving. Needs "Allow all the time" for the location. No look without such a reminder; otherwise one short look by Wi-Fi and towers every 1 to 15 minutes, by how far the place is. With "Hey Jarvis" off Android allows fewer looks, so it can be up to half an hour late |
| "convert 10 km to miles", "100 fahrenheit in celsius", "how many days until Christmas", "how many days until amma's birthday", "what day is 15 August" | **Conversions and dates**, offline |
| "any messages from Ravi", "what did Amma say", "ravi nundi messages emaina unnaya" | **Messages from one person** (needs notification reading on) |
| "read my messages" | **New messages**, from any app (needs notification reading on); with WhatsApp or another chat app open, what is on the screen |
| then "reply saying I'm coming", "tell him I'll be late", "vastunna ani reply ivvu" | **Reply** to that person (you confirm before sending) |
| "silent for 2 hours", "don't disturb me until 6 pm", "meeting mode for 1 hour" | **Quiet time** that turns the sound back on by itself |
| "tell me when the battery is full", "alert me when battery reaches 80%" | **Battery alerts** (while Hey Jarvis is on) |
| "flip a coin", "roll two dice", "pick a random number between 1 and 10", "how do you spell restaurant", "search my notes for bank" | **Quick helpers**, offline |
| "brightness 50 percent", "set volume to 40 percent", "auto rotate off", "set screen timeout to 2 minutes" | **Phone settings** (allow "Modify system settings" once) |
| "stop the alarm", "snooze for 10 minutes", "cancel my 6 am alarm", "delete all my alarms", "stop the timer" | **Alarms and timers** (Clock app) |
| "change my alarm to 7", "postpone my alarm by 30 minutes", "turn off tomorrow's alarm", "6 baje ka alarm 7 baje kar do", "repu alarm cancel chey", "did I set an alarm for 6" | **An alarm that is already set** (`AlarmChange`). Android names only the next alarm to other apps, so a sentence without the old time is about that one. The new alarm is set before the old one goes off the list, and Jarvis looks afterwards whether it is really gone |
| "stop", "band karo", "aapu", "I'm awake", "5 more minutes", "snooze" while an alarm or a timer rings | **What rings** (`Ringing`): the sound ends, or Jarvis says when it rings again; tomorrow's alarm stays. With music playing "stop" pauses it, with a call ringing it silences the ringer |
| "set alarms for 6, 6:15 and 6:30", "remind me at 5 to call Ravi and at 6 to go to the gym" | **Several at once** |
| "clear all notifications" | Clears every notification that can be swiped away |
| "open quick settings", "power menu", "split screen", "switch to the last app", "close all apps", "close YouTube" | **Screens and apps** (Jarvis control) |
| "ring volume 50 percent", "alarm volume max", "mute notifications", "call volume down" | **Each volume** separately |
| "where is my phone", "naa phone ekkada" | Rings loudly for 10 seconds even on silent, flashes the torch, then puts the volume back |
| "select all", "copy", "cut", "paste", "clear the text" | **Text boxes** in any app (never password boxes; Jarvis control) |
| "type hello in the search bar", "write nice photo in the comment box", "search for biryani here", "press enter" | **Typing like a person**: finds the box by its name (taps the search icon first if needed); never password boxes |
| "search red shoes", "who won the match", "what's the gold rate today", "google biryani recipe" | **Search**: "search ..." looks in the app on screen (on the home screen: Google), a question or "google ..." goes to Google. When the app has no search, Jarvis asks before it searches online |
| "scroll to the top", "go to the bottom of the chat", "scroll right", "swipe left", "next photo", "zoom in", "refresh", "hide the keyboard" | **Moving around any screen** (Jarvis control) |
| "click copy", "long press the hello message", "press and hold on Ravi", "double tap the photo" | **Touching** what's on screen by its words; Jarvis looks at a screenshot for icons with no label |
| "open the first chat", "select the second result", "tap the third product", "choose the top restaurant" | **Picks from any list** by position (YouTube videos too); asks first if it's a button like Delete or Pay |
| "scroll down to Ravi", "scroll until you see Settings", "find Wi-Fi on the screen and tap it", "find and tap About phone" | **Looks through the list**, up to 8 pages (say it again to look further). Touching the screen or opening another app stops it |
| "share this", "send it", "like this post", "forward this message", "follow this account", "add to cart", "buy now", "skip the ad", "allow", "not now", "open the menu", "mute this video", "go full screen" | **Everyday buttons**; Send, Delete, Buy and the like still ask "yes?" first |
| "go back twice", "scroll down three times", "next photo 3 times", "delete the last word twice" | **Repeats** a small move (up to 5 times) |
| "read the whole page", "read this article to me", "keep reading" | **Reads on**: reads the screen, scrolls, reads the new lines, until the end ("Hey Jarvis" stops it) |
| "type hello and send it", "type biryani in the search bar and press enter" | Types, then sends (Send still asks "yes?") or presses Enter |
| "close this popup", "close the ad", "dismiss", "exit full screen", "close the keyboard" | Closes the popup (its Close/Skip/Not now button, else Back), not the app |
| "clear the search bar", "paste it in the message box", "delete the last word", "backspace" | **Editing** a named box |
| "open Ravi's chat", "open chat with Amma", "go to my chat with the office group" | Opens the WhatsApp chat: contacts by their number, groups and other people with WhatsApp's own search, never by scrolling through the chats. In Telegram, Messages and Instagram it looks down the chat list on screen |
| "go to the calls tab", "new chat", "open my profile", "archived", "new tab" | **Says what you see**: a button with exactly that name on the screen is pressed at once, without internet or an AI request. Send, Call, Delete and the like still ask "yes?" first |
| "send hi" (with a chat open), "video call" (with a WhatsApp chat open) | Types it into the open chat, or presses its call button, after your yes |
| "full screen", "turn on captions", "subtitles pettu", "skip ad", "mute the video", "close the video", "video ko pause karo", "thoda aage karo" | The video that is on. If the player has hidden its buttons, Jarvis touches the video once so they show; "skip ad" waits up to 7 seconds for YouTube's Skip button |
| "go to google.com", "open facebook.com in Chrome" | Opens that address (never a bank, payment or password website) |
| "how much storage is left", "what's the news", "cricket news", "find a petrol pump near me", "nearest hospital", "how far is Vizag" | **Everyday answers**: storage offline; headlines from Google News; places and routes in Maps |
| "what's on my calendar on Friday", "am I free tomorrow at 5", "any meetings next week", "repu em meetings unnayi" | **Your calendar on any day**, with your reminders for that day |
| "I have a meeting tomorrow at 5", then "yes"; "remind me 10 minutes before my meeting" | **Plans**: Jarvis offers a reminder, or puts it on the calendar if you say so |
| "cancel my meeting on Friday", "move the dentist appointment to Friday at 4", "postpone my meeting by an hour" | **Opens that event** (`EventPage`), for a move with the new time filled in. Jarvis may only read the calendar, so the last tap is yours |
| "open Ravi's contact", "edit Ravi's contact", "delete the contact Ravi" | **Opens that contact's page** (`ContactPage`); changing or deleting it is your tap |
| "will it rain on Sunday", "weather tomorrow evening", "temperature at 5 PM", "weather for the next 3 days", "repu varsham padutunda" | **Weather for any day and hour** of the next two weeks |
| "send an email to Ravi saying the report is ready", "read my emails", "add a meeting with Ravi tomorrow at 10 am", "schedule a meeting at 3" | **E-mail and calendar**: the draft or event opens filled in, you tap Send / Save; e-mails are read from Gmail notifications |
| "book an Uber to the airport", "book a cab to Hitec City", "order biryani from Swiggy", "buy a phone cover on Amazon" | **Cabs and shopping**: opens the app with the destination or search filled in; you check the price and pay yourself |
| "record audio", "record my screen", "change the wallpaper", "change my ringtone", "increase font size", "scan a QR code", "show my last photo" | Opens the right screen (recorder, screen-record tile, wallpaper picker, sounds, display, Lens/camera, gallery) |
| "connect to home Wi-Fi", "connect my earbuds", "connect to my car via Bluetooth" | Opens Wi-Fi / Bluetooth and taps that network or device (you type Wi-Fi passwords yourself) |
| "storage entha undi", "news cheppu", "daggaralo petrol bunk ekkada", "vizag ki entha dooram", "ravi ki email pampu", "airport ki uber book cheyyi", "swiggy lo biryani order cheyyi", "naa earbuds connect cheyyi" | The same everyday jobs in **Telugu-English** |
| "remind me about this in 1 hour", "remind me to reply to this tomorrow", "note this down", "save this as a note", "add this to my shopping list" | **"This" means what's on screen**: the reminder says "WhatsApp: Ravi Kumar", the note keeps the visible text, the list gets the product's name |
| "message Amma I'm coming", "tell Ravi I'll be late", "whatsapp Ravi hello", "text Ravi" | **Messages said naturally**: your contacts tell Jarvis where the name ends; you still confirm before sending |
| "send him a message", "text her back", "message him at 5 pm saying hi", "usko bolo main aa raha hoon", "atanki message pettu", "ask Ravi where he is" | **Him, her and them**: the person of the open WhatsApp chat, else the one you named last (10 minutes); Jarvis asks who when there is nobody. A question is turned around: Ravi reads "where are you" |
| "tell Ravi um I will I will come at 5 no 6" | **Tidy messages**: "um", accidental repeats and "5 no 6" are taken out before Jarvis reads the message back (English, Hindi, Telugu, mixed; offline). "very very good", "dheere dheere", names and numbers stay as said |
| "send this photo to Ravi", "send it to Amma", "send this link to Ravi", "send my location / a voice note / a sticker to Ravi" | **Sending things, not words**: the screen as a picture, the link on screen as a message, or Ravi's chat opened with which button to tap |
| "send 500 to Ravi", "send money to Amma" | Jarvis never sends money and says so (it used to text "500") |
| "ravi ki hi pampu", "ravi ki vastunna ani cheppu", "idi ravi ki pampu", "ee link ravi ki pampu", "ravi ki location pampu", "ravi ki 500 pampu" | The same in **Telugu-English** |
| "who is the prime minister of India", "what does serendipity mean" (no Gemini key) | **Looked up on Google** instead of "I didn't understand" |
| "call this number", "save this number as Ravi plumber", "WhatsApp this number", "open this link", "open the second link" | **Uses the number or link shown on screen** (calling asks "yes?" first; saving opens Android's new-contact form for you to tap Save) |
| "type my email", "type my address in the address box", "type my phone number" | **Fills in your details** from what you told Jarvis to remember ("remember my email is …"). Passwords, PINs and bank details are never remembered, so never typed |
| "press back", "press home", "which app is this", "open app info", "clear the cache", "uninstall this app" | **System keys and the app on screen** (uninstalling always shows Android's own confirm box) |
| "skip 10 seconds", "rewind", "turn on subtitles", "archive this chat", "pin this chat", "mark as read", "stop reading" | **Video and chat actions**; Block/Report still ask "yes?" first |
| "what time is it in London", "time in Dubai", "Tokyo time" | **World clock**, offline, with how far ahead or behind you it is |
| "what's the time difference between India and London", "5 PM EST in India", "when it's 5 PM here what time is it in New York", "is it night in New York", "which time zone is London in" | **Two clocks at once** (`TimeApart`), offline, also in Hindi and Telugu |
| "is it charging", "what is using my battery", "how long is this video", "how much of the song is left", "go to 5 minutes", "skip 30 seconds", "play at 1.5 speed" | **Battery and players**: exact jumps go straight to the player, without touching the screen |
| "send this link to Ravi", "share this on Instagram", "copy the link", "comment nice video", "read the comments", "delete the note about milk" | **What's on screen, passed on** |
| "stop navigation", "directions home by bike" | **Maps** |
| "weather batao Hyderabad ka", "message pampu Ravi ki vastunna ani", "alarm set karo subah 6 baje ka" | **Words in any order** (`WordOrder`), in English, Hindi and Telugu |
| after an answer: "and tomorrow", "make it 7:30", "and another one at 6:30", "remove the milk", "delete the second one", "what about Dubai", "by bike" | **Just go on**: what you say next is about the last answer (`ThenThat`) |
| "kindaki scroll cheyyi", "pai varaku scroll cheyyi", "search bar lo biryani type cheyyi", "send nokku", "link copy cheyyi", "screen lo emundi", "screen chadhuvu", "ravi chat open cheyyi", "rendo video play cheyyi", "popup close cheyyi", "screenshot teesi ravi ki pampu", "rendu sarlu venakki vellu", "ee page summary cheppu", "idi telugu lo translate cheyyi" | **Screen control in Telugu-English**, the same as the English commands |
| "open the latest notification", "open the WhatsApp notification", "open the message from Ravi" | **Opens a notification** like tapping it (needs notification reading; never bank, payment or code notifications). "open notifications" still pulls down the shade |
| "send this screen to Ravi", "share a screenshot with Amma", "take a screenshot and send it to Ravi", "share my screen" | **Sends what you see**: a clear screenshot (Android 11+), saved in Pictures/KALKI, into that WhatsApp chat after your "yes" (or the share sheet when no name). Never in bank/UPI/password apps or with a password box showing |
| "summarize this page", "summarize this chat", "translate this to Telugu", "read this chat", "read it to me" | **Reads or explains** what's on screen (summaries and translations need the Gemini key) |
| "copy the link", "copy Ravi's number", "copy the code", "copy the order total" | **Copies the right text** from the screen (links, numbers, e-mails, OTPs) |
| "what am I looking at", "what's in this picture", "look at my screen and tell me which one is cheapest" | **Sees your screen** (Gemini key + internet). Never in bank/UPI/password apps, never when a password box is showing; long numbers and e-mails are hidden before anything is sent. Turn off with "Jarvis sees the screen" in setup |
| "turn on Bluetooth", "switch off the wi-fi", "flight mode on", "turn on hotspot", "enable battery saver", "turn on night light / eye comfort / reading mode" | **Switches**: with Jarvis control on, Jarvis taps the switch for you (only inside Settings) |
| "every day at 10 pm, turn on do not disturb and set brightness to 20 percent", "when I plug in the charger, set volume to 30 percent", "when I connect headphones, play music", "when I unlock my phone in the morning, give me my briefing", "when battery drops below 15 percent, turn on battery saver", "what are my automations", "delete the charger automation" | **Automations** that run by themselves. Only actions that need no "yes" (no calls, messages or tapping in apps); quiet when speaking would disturb; needs Hey Jarvis on (otherwise a one-tap notification) |
| "find my smart lights", "turn on the bedroom light", "lights off", "fan speed 3", "bedroom light 40 percent", "which lights are on", "fan band karo", "light on chey", "turn off the lights at 10 pm" | **Smart lights, plugs and fans** (`HomeControl`): Philips WiZ, TP-Link Kasa and Yeelight over the home Wi-Fi without an account, Atomberg fans and Home Assistant with the owner's own key. With none saved, "turn on the light" stays the torch. Any other brand: Jarvis does it in Google Home or the brand's app (Jarvis control and an AI key). Setup: Jarvis setup → Smart lights and fans |
| "open google keep", "open zee five", "open youtube music" | Opens the app even when the name differs a bit |
| "no" / "not that" / "that's not what I asked" right after Jarvis did something | **Learns from the mistake**: asks what it should have done, keeps that as a lesson and does it. If you don't say, next time you use those exact words it asks "last time you said no when I … should I do the same?" first. Screen steps that failed are listed under "what have you learned" so you can teach them |

**Getting to full automation:** say **"what do you still need?"** (or "set up everything"). Jarvis says how many of the 12 setup items are ready, names the next one and opens its settings page. The same checklist, with a **Fix the next one** button, is at the top of Jarvis setup.

Private things (notes, memory, spending, lists, reminders, routines, messages, calendar) are refused while the phone is locked.

## Screen jobs (the screen agent)

Say "agent ..." or a job with several steps ("open amazon, search shoes and open the first one"). Jarvis reads the screen, asks the AI for one step at a time and does it.

- **Waits for the screen, not the clock:** each step goes on as soon as the screen stops changing (never slower than the old fixed pause).
- **Opens the app mid-sentence:** "open youtube and ..." opens YouTube while you're still speaking. It only opens the app; nothing is tapped early.
- **Sees icons:** when buttons have no words, a small screenshot goes with the step, each element's number drawn on it. Screens fully described by text go without one (faster). Turn screenshots off in setup with the switch "Jarvis sees the screen".
- **Checks each tap:** the button must still be where it was, saying the same, right before the tap (also after you say yes); a tap that changed nothing makes Jarvis try another way. A tap on a screenshot spot snaps to the button there.
- **Asks between equals:** two "Like" buttons? Jarvis asks "the first one or the second one?".
- **Points things out:** the AI can draw a labelled box over an element to show you, without tapping.
- **Faster:** obvious next steps (tap the search box, then type) come in one AI reply; with a Gemini key the first step starts while the reply is still arriving.
- **Stop any time:** the red Stop button, "Hey Jarvis", or press **Volume Down twice** quickly. (After updating, Android may need Jarvis control turned off and on once for the volume stop; setup says so.)
- **Your settings:** steps per job (10/15/25/40) and your own instructions for screen jobs, in setup.
- **Live mode:** say "start live mode" (or the setup button). Jarvis listens without the wake word: a real-time conversation with a Gemini key (see [Real-time voice](#real-time-voice)), otherwise it answers questions about the screen one by one. A LIVE button shows while it's on. Tap it, say "stop live mode", or stay quiet for 90 seconds to end it.

Never in banking, UPI, wallet or password apps; sending, paying, deleting and other risky steps always ask first.

## How Jarvis avoids mistakes

- **The AI's plan is checked before anything happens** (`PlanCheck`). Every time, length of time, percent, amount and
  name the AI chose must match the words that were heard: "alarm at 6 am" can never become 7:00 or 6 PM, "5 minute timer"
  never 50 minutes, "spent 250" never 2500. If something doesn't match, or wasn't said at all ("set a timer"), Jarvis asks
  one short question instead of guessing, then thinks again with your answer.
- **Unsure means ask.** The AI also says how sure it is. When it is guessing, Jarvis reads the plan back ("Boss, just to be
  sure: should I set an alarm for 7 AM, then turn the torch on?") and only acts on a yes (yes, haan, theek hai, avunu, sare).
- **Deleting needs words that ask for it.** Clearing notes, forgetting everything, deleting alarms or lists, closing all apps
  or turning Jarvis off are skipped (and Jarvis says so) unless you said clear, delete, cancel, hatao, teeseyi and so on.
- **Sound-alike numbers:** when the recognizer's guesses disagree on fifteen/fifty, thirteen/thirty and so on, Jarvis asks
  "did you say 15 or 50?" before setting a timer, alarm, volume or amount.
- **Same name, two people:** "call Ravi" with Ravi Kumar and Ravi Teja saved asks which one, never picks one by itself.
- **Follow-ups on the phone:** "make it 7" right after an alarm at 6 turns off the 6 o'clock alarm and sets 7 (an evening alarm
  stays in the evening), "actually 50" after the volume, "make it 20 minutes" after a reminder, "7 baje kar do", "7 ki marchu".
  Android gives apps no way to stop a running timer, so "make it 10 minutes" after a timer says so and starts a second
  timer only after a yes. "Call him" right after messaging or calling someone means that person. Commands understood on the phone are also told to
  the AI's 10-minute conversation (only plain ones: no message text, notes or reminders), so its follow-ups have context.
- **Hindi-English on the phone:** "ravi ko call karo", "amma ko message bhejo ki main aa raha hoon", "kal subah 7 baje alarm
  laga do", "torch band karo", "5 minute ka timer lagao", "10 minute baad mujhe paani peene ki yaad dilana". Times of day in
  Hindi and Telugu (subah, shaam, raat, dopahar, saade, sava, paune, kal; udayam, sayantram, ratri, repu) always get the
  right half of the day.
- **Regression set:** `TrickyUtterancesTest` holds about 100 real sentences and exactly what each must do; `PlanCheckTest`
  holds wrong AI plans that must be caught. Add a row whenever Jarvis gets something wrong.

## Honest platform limitations
A home-screen/locked-screen demonstration is **not claimed until physical OnePlus testing**. Android may restrict microphone recognition after force-stop, OEM battery management, denied permissions, missing language data, or user/system microphone privacy controls. Force-stopping KALKI from Android Settings is a deliberate hard stop that a foreground service cannot bypass; the user must reopen the app and enable wake again. Disable battery optimization only if the user chooses to do so in Android settings.

No bundled Porcupine/Vosk/wake-word model was added: shipping one would require selecting and complying with its license/model terms, increasing APK size, and validating Telugu-accent accuracy. The platform on-device recognizer is therefore used where available rather than pretending a legal offline keyword model exists.

## Real-time voice

- **Wake word:** openWakeWord "Hey Jarvis", on the phone (already in the app).
- **Live listening (online, on by default with a Gemini key):** `LiveEars` streams a command's sound over a WebSocket
  to Google's real-time speech service (`gemini-transcribe-live-1`, free with the owner's own Gemini key; English,
  Hindi and Telugu, even mixed). The words come back while the owner speaks, and the command starts about 0.8 s after
  the last one. The microphone is Jarvis's own all the time, so there is no hand-over to another app and no lost first
  word. Pieces: `Hearing` (what every engine here can do), `VoiceLevel` (is somebody talking, by loudness),
  `LiveHearing` (one command: when to send, when it is over, plain Java), `LiveSocket` and `LiveLine` (the
  connection), `LiveWords` (the words so far), `LiveRest` (after a failure it rests, so the next commands don't wait).
  **When it is used:** a Gemini key is saved (whichever AI answers the questions), there is internet, and it is not
  switched off (Jarvis setup → Real-time voice). A wrong key, the free limit or a lost connection hands the same
  command to the phone's recognizer.
  **What is sent:** at most 1.6 s from before the wake word was noticed, then the command; in conversation mode nothing
  until a voice near the phone is heard; app names as spelling hints, never contacts or bank apps. On Google's free
  tier the sound may be used to improve Google's products; the setup screen and the key box say so.
- **Real-time talk in live mode (on by default with a Gemini key):** Google's real-time voice model (`gemini-4-live`, also
  free) hears the owner and answers by voice over one open connection, about a second after the last word, and stops
  when the owner talks over it or says "Hey Jarvis". Pieces: `Talk` (whose turn it is, plain Java), `TalkLine` (the
  connection), `TalkVoice` (plays the voice and knows how loud it is right now), `TalkEcho` (Jarvis's own voice in the
  microphone, or the owner? Compared in 12 bands of the sound, learned while it plays) and `LiveTalk` (joins it to the
  phone). **Jobs** (torch, calls, messages, reminders, alarms, "what's on my screen") come back as a `phone_command` and run
  like any command, so everything that asks "yes?" still asks. The model can't touch the phone itself.
  **What is sent:** sound only while somebody talks near the phone, the owner's name, city and remembered facts, and
  what Jarvis said about a job (long numbers hidden, and nothing it read out from messages, notes or the screen). It has no Google Search (not part of Google's free real-time
  service), so fresh facts go to the phone as a job. When it can't be used, live mode answers one question after another.
  Switch: Jarvis setup → Real-time voice.
- **Live translator:** "translate live between Telugu and Hindi", "be my interpreter", "help me talk to him in Tamil", or the
  shortcut on Jarvis's icon. Two people talk, each in their own language, and each reads and hears the other while they
  speak, on a screen split in two, the upper half turned round for the person opposite. Google's live translation model
  hears both, over one connection for each direction (`gemini-3.5-live-translate-preview`, and the newer
  `gemini-4-live-translate` when that one isn't served; why in this order: `InterpretLine`). Pieces: `InterpretWords` (the words that
  start and stop it, and the languages), `Interpret` (whose sentence it is, which voice may speak, and when a connection is
  stuck, plain Java), `VoiceOnly` (finds the voice in the service's sound), `InterpretLine` (a connection), `Interpreter`
  (joins it to the microphone) and `InterpreterActivity` (its screen). It is on only while that screen is in front, saves
  nothing, and nothing said in it can do anything on the phone.
  **What Google's guide doesn't say:** the service sends sound for as long as it is connected, mostly silence, and never
  says that a sentence is over. It goes on translating only while sound comes in, so silence goes out until it is done. Now
  and then it is very late, translates nothing, or stops hearing. So when no translation has begun 5 seconds after someone
  began to speak, the voice model of live mode hears the sentence, too. Who translates it first goes on alone, the voice
  model for ten minutes. When that one hears no words either, it was only a noise. The pretend Google in `InterpretRoom`
  does all of this.
  **When something is wrong:** Jarvis setup → Hey Jarvis and your voice → Microphone tells how each talk went, in numbers
  only ("live translator: 5 said, 5 translated, spoken after 2.3 s, 2 connections, gemini-3.5-live-translate-preview").
- **Jarvis's eyes:** "open your eyes", "look at this", "what am I holding", or the shortcut. `EyesActivity` shows the camera,
  and in real-time talk a picture goes along about once a second while the owner speaks (`Eyes`, `Talk`, `TalkLine`); with
  another AI each question gets one picture. In live mode a question about the screen gets a picture of the screen the
  same way. No picture is saved, and the camera is off as soon as its screen is gone.
- **Live typing:** put the cursor in any text box and say "start typing". What is said appears there while it is being said.
  "New line", "delete that", "undo", "clear everything", "send it" (asks first) and "stop typing" are done, not typed, also
  in Hindi and Telugu. Pieces: `TypingWords` (what is a command and what is text), `TypedText` (what the box should hold, also
  when the owner changes it by hand), `TypingEars` (one sentence after another over one connection; without it the
  conversation's own ears) and `LiveTyping` (joins them to the box, through Jarvis control). It never types into password,
  code or card boxes or in money apps, and never a code or a password. The activity log says only how many sentences.
- **English in Telugu or Hindi letters:** a speech service that takes the owner's English for Telugu writes "టర్న్ ఆన్ ద
  టార్చ్". `NativeEnglish` reads those words back as English.
- **Fast listening (optional, 44 MB download):** sherpa-onnx streaming Zipformer (Apache-2.0). Words appear while you
  speak and the command ends after a 0.8 s pause. The microphone stays open for the whole conversation, so there is
  no hand-over delay. Turn it on in Jarvis setup → Real-time voice.
  Google hears commands by default even then, as it understands Indian English far better (`EarsChoice`);
  fast listening takes over in calls, with voice ID on and when Google's fails, or for every command if chosen in setup.
- **Interrupt (barge-in):** say "Hey Jarvis" while Jarvis talks or waits for Gemini; it stops and listens. Echo
  cancelling is turned on where the phone supports it.
- **A slow AI never holds up a command:** with more than one AI key saved, the next key is asked too when the first
  hasn't said a word after 1.5 s (3 s for an answer to hear or read), and the first to speak is heard (`KeyRace`). The
  faster one is then asked first for ten minutes. Web questions, pictures and long jobs stay with one AI at a time.
- **Speaking:** long answers are spoken sentence by sentence, so the first words start sooner.
- **Live words on the screen:** `LiveCaption` shows the conversation at the bottom of any app: "Listening…", the owner's
  words while they speak, "Thinking…", then what Jarvis says, word by word. It is an accessibility overlay (needs Jarvis
  control, no other permission), touches pass through it, and it never shows on the lock screen, over money apps or in
  a screenshot Jarvis takes. The spoken unlock password is never shown. Switch: Jarvis setup → Real-time voice.
- **On Jarvis's own page:** the microphone button starts the same real-time talk (`PageVoice`); without a Gemini key the
  page listens and answers in turns, and shows the words so far. Everything said, "Hey Jarvis" commands included, appears
  in the chat while it is spoken (`frontend/live-voice.js`), so the live words aren't laid over that page. These
  bubbles are not saved. A talk begun there ends when the app is left, unless Jarvis control is on and shows the LIVE
  button. A long written answer is read aloud as soon as the part that is read out has arrived.
- **"Hey Jarvis" anywhere in a sentence:** the microphone keeps the last ~3 s of sound in memory (never saved,
  thrown away while Jarvis waits). On a wake, its end goes into live or fast listening first, so "open YouTube hey Jarvis" and "hey Jarvis open
  YouTube" both work (when live or fast listening hears the command). The wake phrase is removed from wherever it was said (`WakePhrase`). Words after it win; if
  nothing follows, the words just before it are used.
- **Two-stage wake:** inside a fast sentence the wake model scores only 0.3-0.45. A score from 0.25 is checked by
  fast listening on the last 3 s, and wakes Jarvis only if it really heard "Jarvis".
- **Conversation mode (10 minutes):** after "Hey Jarvis", Jarvis keeps taking commands without the wake word for 10
  minutes; each command restarts the clock (`ActiveSession`). Short background talk that is no command ("yeah okay")
  is ignored. The notification shows how many minutes are left.
- **Stop Jarvis:** "Stop Jarvis", "Jarvis stop", "stop listening", "go to sleep", "that's all Jarvis", "bye Jarvis"
  end conversation mode; Jarvis goes back to waiting for "Hey Jarvis". Only "turn off Jarvis" / "disable wake word"
  switches always-on listening off.
- **Fast listening downloads itself on Wi-Fi** (once, retried every 6 h) unless it was removed or switched off on
  the setup screen. Without it, conversation mode and Stop Jarvis still work with the Google recognizer, but words
  said *before* "Hey Jarvis" can't be recovered and soft wakes are not double-checked.

### Only my voice (voice ID and noisy place mode)

Jarvis setup → **Only my voice**.

- **Voice ID (optional, 30 MB download):** the owner says 6 short phrases once (`OwnerVoiceActivity`). Each is turned
  into a voiceprint by the 3D-Speaker CAM++ speaker model (Apache-2.0) running in sherpa-onnx, which is already in
  the app; the sound is dropped and only the numbers are kept. After that every "Hey Jarvis" (the last 1.6 s of
  sound) is compared with them and ignored when it isn't the owner. With live or fast listening, each command is checked
  too: in conversation mode other people talking are ignored silently; after the owner's own "Hey Jarvis" only a
  clearly different voice is turned away. Sensitivity: Relaxed / Normal / Strict; it can be switched off or deleted.
  Rules and numbers: `SpeakerCheck` (unit-tested).
- **Noisy place mode:** the phone's noise suppressor and echo canceller stay on while waiting too (normally only while
  Jarvis talks or listens or music plays, because on a Moto G31 they lowered wake scores), and "Hey Jarvis" must be at
  least 12 dB louder than the room's background level, so voices from across the room or a TV don't wake Jarvis.
- **Limits, honestly:** a phone can't do what a studio microphone array does. Speaker ID on 1-2 s of speech is good,
  not perfect: on test recordings the owner scored 0.62 on average and other people 0.19, but the closest stranger
  reached 0.37 and loud noise pulls the owner down to about 0.43. A sibling, a recording of the owner, or a very
  loud room can fool it or make it miss the owner. With the Google recognizer, Android doesn't give the command's
  sound to apps, so only the "Hey Jarvis" before it can be checked; that is why conversation mode (commands without
  "Hey Jarvis") is off while voice ID is on without live or fast listening. A check that can't run (model missing, too little
  speech) lets the sound through, so a problem never makes Jarvis deaf.
- **Tuning from the test recordings:** in a loud room (voice less than 15 dB above the room) the bar drops by 0.04: the
  owner's noisy 1.6 s wakes then pass 86% instead of 71%, strangers 2% instead of 0%. Commands with 2.5 s or more of
  voice need 0.05 more: strangers then pass 2% instead of 8%, the owner still 100%.

## Jarvis's voices

Jarvis setup → **Jarvis's voice**, or "open your voices" (`VoicesActivity`). Jarvis speaks with the phone's own voice until
another one is chosen.

- **Ten ready voices** (James, Sarah, Alex, Lily, Robert, Emily, Daniel, Jessica, Sam, Olivia; `VoiceList`): one download of
  145 MB (`VoicePack.READY`: resumes, SHA-256 checked), then no internet. They speak English and Hindi; Telugu is then read by
  the phone's voice. Each can be heard on the screen before the download (`res/raw/voice_*.ogg`).
- **The owner's own voice** (`VoiceCopyActivity`, "Copy my voice"): the owner reads five sentences, or chooses a recording they
  have, and the phone copies the voice in about a minute (`CopyVoice`). It speaks Telugu, Hindi and English. One download of 136 MB
  (`VoicePack.COPY`) and the voice ID model; what is in it and how it is made: [`voice-copy/`](../voice-copy/README.md). Eight
  parts of the recording are tried, voice ID judges them, the best three are kept, and the owner chooses by ear. Only what the
  engine learned is kept, in the app's private folder; the recording is not.
- **A voice file** ("Open a voice file" on the same screen, `CopyFile`): the same engine, but a computer taught it the owner's voice,
  which comes much closer. The file (27 MB) brings the network that makes the sound, made for this voice, and what the voice
  changes in the network that speaks; the phone adds that to the public file, checks the result and lets it speak before the
  copy from before goes. Made by [`voice-copy/own.py`](../voice-copy/README.md); nobody's voice is in this repository.
- **A trained voice:** the older way, a Piper voice trained from 30 minutes of recordings (`MyVoice`,
  [`voice-training/`](../voice-training/README.md)), still works; its zip is added on the same screen. It speaks only English.
- **By voice** (`VoiceAsk`, `VoiceJobs`): "change your voice", "use James", "talk in a woman's voice", "talk in my voice", "use
  your normal voice", "copy my voice" (opens that screen), "use a different voice every time", "keep this voice", "which voices do
  you have"; also "awaaz badlo", "ladki ki awaaz mein bolo", "meri awaaz mein bolo", "nee gonthu marchu", "naa gonthu tho matladu",
  "naa gonthu nerchuko". Without the files Jarvis
  asks before he gets them, and says when they are there, in the new voice.
- **More than one voice in an answer:** what other people wrote is read in another voice, always the same one for the same
  person (`Quoted`; a switch turns it off). "A new voice for each answer" goes through the ready voices.
- **The engine of the ready voices** (`VoiceModel`): Supertonic 3 in 8 bits (Supertone; code MIT, model OpenRAIL-M) on the ONNX
  Runtime the app has anyway. An answer is cut into sentences (`VoiceWords`), numbers, money, times and phone numbers are written
  out the Indian way (`SayNumbers`), and one sentence is made while the one before it plays (`VoiceTalk`), so the first words come
  soon. On a slow phone it takes fewer rounds per sentence. It uses about 230 MB of memory while loaded and is let go when idle
  (`RamSaver`).
- **The engine of the owner's voice** (`CopyModel`): Pocket TTS Multilingual (CC-BY-4.0) on the same ONNX Runtime. It says 80
  thousandths of a second at a time, so on a phone that is fast enough a sentence is heard while it is still being made. English
  words are given to it in Telugu letters (`CopySpell`), which keeps the voice far better. It is let go when idle as well.
- **Live mode** speaks with Google's voice that is most like the chosen one. Your own voice stays on the phone, so live mode
  does not have it.
- If a voice can't be loaded, the phone's own voice says the answer.

### Plug-in interface for other features (`VoiceBus`)

Other parts of the app (for example the screen agent) should use `VoiceBus`, not `WakeWordService`:

```java
VoiceBus.addHandler((heard, guesses, turn) -> {
    if (!heard.startsWith("tap ")) return false;   // not mine: Jarvis handles it
    // ... do the work ...
    turn.say("Done, Boss.");                         // or turn.ask("Which one?", answer -> ...) or turn.done()
    return true;
});
VoiceBus.addListener(new VoiceBus.Listener() { public void onPartial(String t) { /* live words */ } });
VoiceBus.listenNow(context);  VoiceBus.speak("Message sent");  VoiceBus.interrupt();
```

Handlers are never called while a payment, UPI or bank app is on screen, or while the phone is locked.

## Build and test
```bash
gradle --no-daemon assembleRelease
# optional URL override (must be HTTPS)
gradle --no-daemon :app:assembleRelease -PJARVIS_START_URL=https://your-frontend.example/
# also include 32-bit phones (adds ~26 MB)
gradle --no-daemon :app:assembleRelease -PJARVIS_ABIS=arm64-v8a,armeabi-v7a
```

CI builds the release APK (not debuggable, unused library code removed, 64-bit only) and signs it with the same fixed key as the old debug builds, so it installs as an update. Install only after review with `adb install -r app/build/outputs/apk/release/app-release.apk`. Use `assembleDebug` only when you need `adb shell run-as` to inspect the app's files. On the OnePlus Nord CE3 5G, test cold start, explicit enable, denied mic/notification permission states, Telugu TTS voice data, “Hey KALKI” and “Hey Jarvis”, bare wake + command, inline command, Stop KALKI, notification Stop KALKI, background/home screen, locked screen, force-stop, battery optimization, reconnect after process pressure, and WebView command delivery. Physical device testing and release signing remain required before production claims.
