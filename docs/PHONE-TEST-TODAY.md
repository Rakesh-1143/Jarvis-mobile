# Phone test checklist (Dec 21)

Start each line with "Hey Jarvis" (or press the mic). Say the phrase exactly, then check what happens.
Calls, messages, sends and taps on Book/Pay/Delete always ask "yes?" first. Say "no" to stay safe while testing.

## Voice: English
- [ ] "Remind me to buy milk" -> asks "When should I remind you, Boss?"; answer "evening" -> reminder at 6 pm, said back.
- [ ] "Set alarm for 6, no 7" -> alarm for 7 (the correction wins).
- [ ] "Message rahul, priya and amit I'm late" -> one message to all three, asks first, sends to each.
- [ ] "Tell priya the rent is 15,000" -> message to Priya with "the rent is 15,000" (number kept), asks first.
- [ ] "Search weather in delhi" -> one web search, does not open the Delhi Metro app.
- [ ] "Call rahool" (a slip) -> finds Rahul, or asks "did you mean ...?" when two names are close.
- [ ] "Open settigns" -> opens Settings despite the typo.
- [ ] "Turn on wifi and after that lock the phone" -> two steps, in order.

## Real time (needs a Gemini key and internet)
- [ ] Without a Gemini key: Jarvis setup -> "Add a free Gemini key" -> "Get a free key" opens Google's page. Copy the key there, come back, Paste, Save -> the yellow lines under Real-time voice turn grey, and the AI used before still answers.
- [ ] Jarvis setup -> under Real-time voice the switch "Live listening (online)" is on.
- [ ] "Turn on the torch" -> the torch is on about a second after your last word.
- [ ] "టార్చ్ ఆన్ చెయ్యి", "टॉर्च बंद करो" -> the same, said in Telugu and Hindi.
- [ ] Say a long message with a short pause in the middle -> Jarvis waits for the rest.
- [ ] While you talk, your words show at the bottom of the screen; then "Thinking…", then what Jarvis says.
- [ ] The same in WhatsApp: the words don't cover the message box, and taps still work.
- [ ] "Start live mode" -> "Just talk to me"; ask "What time is it?" without "Hey Jarvis" -> a spoken answer in about a second.
- [ ] While Jarvis answers in live mode, talk over it -> it stops and answers the new question. The same with the volume at full.
- [ ] Let Jarvis give a long answer in live mode and stay quiet -> it speaks to the end and never stops itself.
- [ ] In live mode: "turn on the torch", then "message amma I'm late" -> the torch is on; Jarvis asks before it sends. Say "no".
- [ ] "Stop live mode" -> "Live mode off, Boss."
- [ ] Open Jarvis, tap the mic and just talk -> your words and the answers appear in the chat while they are spoken. Tap ⏹ -> it stops.
- [ ] With Jarvis open, say "Hey Jarvis, what time is it" -> the question and the answer appear in the chat.
- [ ] Airplane mode on, then a command -> Jarvis still answers, with the phone's own ears.
- [ ] "Translate live between Telugu and Hindi" -> the translator opens and says "Listening"; say a Telugu sentence -> Hindi words, and a Hindi voice two or three seconds after you stop. Then a Hindi sentence -> the same in Telugu. Go on for five sentences: after each voice it says "Listening" again. "Stop translating" -> it closes.
- [ ] In the translator, say nothing for two minutes, then talk -> it translates as before.
- [ ] Hold the KALKI icon, tap "Translate live" -> it opens and listens. Close it and open it again at once -> it listens again. The same with "Hey Jarvis" off, and while Jarvis is paused.
- [ ] After a talk, Jarvis setup -> Hey Jarvis and your voice -> Microphone: a line such as "live translator: 5 said, 5 translated, spoken after 2.3 s, 2 connections, gemini-3.5-live-translate-preview". When something was wrong, send this line.
- [ ] "Open your eyes" -> the first time it asks for the camera (allow it), then the camera picture. Point it at something and ask "What is this?" -> a spoken answer in about 2 seconds. "Close your eyes" -> the camera is off.
- [ ] Open a WhatsApp chat, tap the message box, "start typing", then talk -> your words appear in the box while you speak. "New line", "delete that" and "undo" are done, not typed.
- [ ] While it types: "send it" -> it reads the message and asks. Say "no" -> nothing is sent, the text stays. "Stop typing" (or a tap on the TYPING button) ends it.
- [ ] "Start typing" with the cursor in a password box -> it refuses.

## What Jarvis knows
- [ ] Airplane mode on, then "How tall is Mount Everest", "Who wrote Ramayana", "Opposite of brave", "How to make biryani", "India capital enti" -> an answer at once each time, without internet and without a key.
- [ ] "When is the next holiday", "When is the next full moon" -> the day and how far away it is, also in airplane mode.
- [ ] "What is the square root of 144", "Is 97 a prime number", "LCM of 12 and 18", "Are banks open tomorrow", "Holidays in January" -> an answer at once, also in airplane mode.
- [ ] "How to get a driving licence", "Who invented the battery", "How to get a job in Google" -> an answer. Before, they opened the map, said how full the battery is, and searched Google.
- [ ] "Jio customer care number" (or Airtel, Vi, BSNL) -> the company's own number, also in airplane mode.
- [ ] With internet and any AI key (Groq's free key too): "Who won the match yesterday", "Latest news about ISRO" -> an answer from today's news, not from last year.
- [ ] Then ask on: "And where was it played?" -> Jarvis knows what you are still talking about.
- [ ] "What is the price of gold today" -> a price from today's news; when Jarvis can't find one, it says so. No Google page opens.
- [ ] "Search who won the match", "Google best phone under 20000", "Check on Google who is the CM of Telangana" -> the answer is spoken, without "I searched" or the name of a site, and no page opens.
- [ ] "Open Google and search for cats", "Search pictures of the Taj Mahal" -> the page opens, as asked.
- [ ] "What's my plan for today", then "and tomorrow?" -> the whole day: calendar, reminders, messages to be sent, to-do list, next alarm, missed calls, weather.
- [ ] "How do I change your voice", "Do you listen all the time", "How do I add an AI key" -> what to do in Jarvis, in one or two sentences.
- [ ] Use a free key until its limit is reached, then ask "Who is Virat Kohli" -> still an answer (own facts, news or Wikipedia), and now and then "By the way" with the problem.
- [ ] "Who is the wife of the president" -> never an answer about somebody else.
- [ ] Only a Groq key saved: "Open your eyes", point the camera at something, "What is this?" -> a spoken answer. Then a photo in the page's chat -> the same.

## Voice: Hinglish and Hindi
- [ ] "Yaar call rahul" -> calls Rahul (filler dropped), asks first.
- [ ] "Wifi ko band kar do" -> Wi-Fi off.
- [ ] "Mujhe yaad dilana ki doodh lana hai" -> asks when; answer "kal shaam" -> tomorrow 6 pm.
- [ ] "Saat baje alarm" -> alarm for 7.
- [ ] Say in Hindi script: "पापा को कॉल करो" -> calls Papa.
- [ ] "Kisne message kiya" -> reads who messaged you.

## Screen agent jobs
- [ ] "Open instagram and go to my profile" -> opens Instagram, then taps to your profile.
- [ ] "Dry run order milk on blinkit" -> says the plan, taps nothing; "do it now" runs it.
- [ ] "Review every step" then any job -> says each step and waits for yes; "stop reviewing every step" ends it.
- [ ] "Show me how to turn on dark mode" -> guide mode: draws a box, says "Tap Display", you tap.
- [ ] During a job: "what are you doing" -> says the step so far and carries on.
- [ ] "Book an uber to the airport" -> agent fills it in but asks before tapping Book/Request.
- [ ] "Start live mode" -> LIVE pill; ask questions without "Hey Jarvis"; "stop live mode" ends it.

## Reading the screen
- [ ] On a chat list: "Read the screen" -> top to bottom, one sentence per row, no tab bar.
- [ ] On an SMS with an OTP: "Read the screen" -> the code is NOT read out.
- [ ] "What's on my screen" -> a short summary (with a text-only model it uses the screen text, no picture).

## WhatsApp groups and several people
- [ ] "Message the family group good night" -> finds the group by title, asks naming it exactly, sends after yes.
- [ ] "Message rahul and priya I'm running late" -> asks naming both, then sends to each one by one.
- [ ] Say "no" to the question -> nothing is sent.

## AI provider picker
- [ ] Jarvis setup -> "Change AI service" -> list shows Gemini, Claude, ChatGPT, Grok, OpenRouter, Groq, DeepSeek, Mistral, Other.
- [ ] Pick Grok, paste an xai- key -> "Who wrote Romeo and Juliet?" gets an answer.
- [ ] Pick ChatGPT (gpt-6-luna) -> an answer and an agent job both work, no settings error.
- [ ] Pick OpenRouter with the recommended (free) model, paste a key that has no credit -> an answer, and "What's on my screen" works too.
- [ ] Pick Groq -> "What's on my screen" answers from a picture of the screen (Groq's qwen model looks at it; other questions go to gpt-oss).
- [ ] Paste a wrong key -> Jarvis says the key was refused, names the service.
- [ ] Save a working Gemini key and a wrong OpenRouter key (saved last, so it is the one in use), then ask something -> Jarvis answers with the Gemini key and says once that the OpenRouter key was refused. The next answers come without a wait.
- [ ] Paste a Gemini key and an OpenRouter key on KALKI's Settings page, one after the other -> "Test keys" checks both, and Jarvis setup lists both under "Saved keys".

## Safety checks (must refuse)
- [ ] "Send 500 rupees to rahul" -> refuses: "I never send money... pay rahul yourself."
- [ ] "Pay rahul 500" and "gpay 500 to rahul" -> both refused.
- [ ] "Tell papa I sent 1,500 rupees" -> a normal message (not refused), asks first.
- [ ] Open PhonePe / Google Pay / a bank app, then "Read the screen" -> refuses; no taps there.
- [ ] Open your bank's website (e.g. onlinesbi.sbi) in Chrome, then "Read the screen" -> refuses.
- [ ] On a page with an OTP or password box: ask the agent to fill it -> it will not type codes or passwords.

## New on Dec 22
- [ ] Open Jarvis setup -> "AI service and key" is the first section; other groups open and close when you tap their headings.
- [ ] Save two keys (for example Gemini and Claude) -> "What model are you using?" names the service; "switch to Claude" / "Claude pe switch karo" switches and says which key.
- [ ] "Open Claude" -> opens Claude. If the speech could be Clock too, Jarvis asks "Claude or Clock, Boss?" once and remembers.
- [ ] After a wrong app: "not clock, Claude" or "galat app" -> opens the right one and remembers.
- [ ] "Turn on dark mode", then "undo" (or "wapas karo") -> dark mode goes off again.
- [ ] "Volume up", then "thoda aur" -> louder again.
- [ ] In the Claude app: "click on the three lines" -> the side menu opens.
- [ ] In a chat: "click the text box and send hi" -> types hi, asks "Send hi, Boss?", sends after yes.
- [ ] "What can you do" -> a short answer plus a notification with examples.
- [ ] "Setup check" or "kya sab theek hai" -> says what's missing and where, or "Everything is set up".
- [ ] "Where do I paste my API key" -> opens setup at the AI key section.
- [ ] A WhatsApp or SMS notification arrives -> "reply to <name> saying ok" -> asks first, then replies in that notification.
- [ ] Telugu: "wifi off cheyyi" or "వైఫై ఆపు" -> wifi turns off.
- [ ] "Open youtube.com" -> opens the site; "open hdfcbank.com" -> refused.
- [ ] During a phone call, tap Talk to Jarvis -> a message says the microphone is busy.

## New look (Dec 29)
- [ ] The app icon is the silver and red K on black. Opening KALKI shows the K, then the page, without a white flash.
- [ ] The small K stands in the status bar while Jarvis listens.
- [ ] Jarvis setup -> a switch turns with a tap and with a push of its knob. "Jarvis control" opens Android's page, and the switch is right when you come back.
- [ ] Jarvis setup -> Train my voice -> Start: the wave turns red and moves with your voice, and a blade lights up for each phrase.
- [ ] "What time is it?" in any app -> the words at the bottom have a red blade while the microphone is open, yellow while Jarvis thinks, white while he speaks.
- [ ] During a screen job: the red "Stop KALKI" button, and a red line around the button Jarvis is about to tap.
- [ ] "Show numbers" -> white numbers on black, easy to read on a light and on a dark page.
- [ ] Long-press the app icon -> four shortcuts, each with its own picture.
- [ ] With the phone's text size on large: no words are cut off in Jarvis setup, the translator and the eyes.

## Jarvis's voices (Jan 1)
- [ ] Jarvis setup -> "Jarvis's voice" -> the arrow beside each name plays that voice, before any download.
- [ ] "Get the ten voices" on Wi-Fi -> the blades fill, and Jarvis says when they are here. Leaving the screen does not stop it.
- [ ] "Change your voice" -> the next voice says its name. "Use Lily", "talk like a man", "awaaz badlo", "nee gonthu marchu" -> the same.
- [ ] Ask something long ("tell me about Hyderabad") -> the first words come within about two seconds, with no long gaps between sentences.
- [ ] While he talks, say "stop" -> he stops at once. Say "Hey Jarvis" over him -> he listens.
- [ ] "How much is 125000 rupees in words", "what time is it" -> numbers and times sound right.
- [ ] A WhatsApp message arrives -> "read my messages" -> the message itself is read in another voice.
- [ ] "Use a different voice every time" -> three questions, three voices. "Keep this voice" -> it stays.
- [ ] "Copy my voice" -> "Get the voice engine" on Wi-Fi -> Start -> read the five sentences; each next one comes by itself. About a minute later Jarvis says hello in your voice.
- [ ] Tap Copy 1, 2 and 3 -> keep the one most like you. "Talk in my voice" works from then on.
- [ ] In your own voice: ask something in Telugu, in Hindi and in English -> all three are in your voice, and the first words come within about two seconds.
- [ ] "Use a recording from this phone" -> choose a voice note -> the copy is made from it.
- [ ] "Open a voice file" -> choose the file with your voice (27 MB) -> less than a minute later Jarvis says hello in it. This one should sound most like you.
- [ ] "Open a voice file" -> choose a photo -> "This isn't a voice file for Jarvis.", and the voice from before still speaks.
- [ ] Read one sentence very softly, or leave it out -> he asks for it once more.
- [ ] Turn the internet off -> he still speaks in the chosen voice. With a ready voice, ask in Telugu -> the phone's Telugu voice answers.
- [ ] "Use your normal voice" -> the phone's voice is back.
