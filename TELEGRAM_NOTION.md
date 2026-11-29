# Telegram and Notion in KALKI

Both use free, official APIs. All secret keys stay on the Render server. They are never put in the app or in this repo.

## What you can say

| Say | What happens |
| --- | --- |
| "read my Telegram messages" | KALKI reads new messages sent to your bot |
| "send Telegram to Ravi saying I will be late" | KALKI reads it back and asks. Say **yes** to send or **no** to cancel |
| "send Telegram to me saying buy milk" | Sends to your own chat (after you say yes) |
| "create a Notion note saying call the bank tomorrow" | Saves a new note |
| "add to Notion titled Ideas saying build a robot" | Saves a note with your title |
| "search Notion for groceries" / "show my Notion notes" | Lists matching or latest notes |
| "read my Notion note about groceries" | Reads that note aloud |

A Telegram message is never sent without your "yes". The question expires after 2 minutes.

## Setup (about 10 minutes)

All values go in **Render → jarvis-secure-backend → Environment → Add Environment Variable**. Click **Save changes** at the end. Render restarts the server.

### 1. Personal key (needed for both)

This stops strangers from using your bot or reading your notes.

1. Make a long random password (at least 32 letters and numbers). A password manager can make one.
2. In Render, add `JARVIS_PERSONAL_KEY` = that password.
3. On your phone, open KALKI → menu → **Connectors**. Paste the same password in **Personal key** and tap **Save key**.

### 2. Telegram

1. In Telegram, open **@BotFather**. Send `/newbot`. Pick a name and a username (it must end in `bot`).
2. BotFather sends a token like `123456:ABC...`. In Render, add `TELEGRAM_BOT_TOKEN` = that token.
3. Open your new bot in Telegram and press **Start**.
4. Open **@userinfobot** in Telegram and press Start. It shows your id (a number). In Render, add `TELEGRAM_CHAT_ID` = that number.
5. To message other people: they must open your bot and press **Start** once (Telegram rule for bots). After they send it any message, say "read my Telegram messages" and KALKI learns their name.
6. Optional, safer: add `TELEGRAM_CONTACTS` = `ravi:111111111,amma:222222222` (name:id pairs). These names always win over learned names.

Note: messages go **from your bot**, not from your personal Telegram account. KALKI only sees messages people send **to the bot**, not your other chats. This is how the free official Bot API works.

### 3. Notion

1. Open https://www.notion.so/profile/integrations and click **New integration**. Name it "Jarvis", type **Internal**, pick your workspace, Save.
2. Copy the **Internal Integration Secret** (starts with `ntn_`). In Render, add `NOTION_TOKEN` = that secret.
3. In Notion, make a page called "Jarvis Notes". Click **•••** (top right) → **Connections** → add **Jarvis**.
4. Click **Share → Copy link** on that page. In Render, add `NOTION_PARENT_PAGE_ID` = that link (the full link is fine).
5. Search and read work on any page you connect to Jarvis this way.

## Check it works

- Open Connectors in the app. Telegram and Notion should say **Connected**.
- Say "show my Notion notes" and "read my Telegram messages".

Free Render sleeps when not used, so the first command can take up to a minute.
