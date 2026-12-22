package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.Test;

/**
 * Commands about what is on the screen, said the way the owner says them on his phone (Indian English, Hinglish and
 * speech-recognition slips): taps by words, place and position ("click where it says continue", "upar wala button
 * dabao", "pehle wale pe click karo"), typing ("likho hello", "write thank you"), moving around ("pichhe jao", "swipe to
 * the left"), long press, copy, paste, select and share, and steps chained in one sentence. Each sentence goes through
 * {@link VoiceCommand#stepTexts} and then {@link VoiceCommand#parse}, as on the phone.
 * <p>
 * Expected: {@code TYPE:target=message}, steps joined by " + ", other ways by " | ". {@code AGENT} = the screen agent
 * takes the sentence; {@code INAPP:app} = Jarvis opens the app and gives the rest to the agent ({@link OpenThen}).
 * The target is compared exactly, so a leftover "on the", "karo" or "button" shows up as a failure.
 */
public class ScreenVoiceProbeTest {

    static final String[][] SAID = {
            {"click on settings", "TAP:settings"},
            {"tap on the blue button", "TAP:blue button"},
            {"press the first one", "PLAY_ITEM:1"},
            {"click the second video", "PLAY_ITEM:2"},
            {"tap the last message", "TAP:last message"},
            {"click on the button at the bottom", "TAP:button at the bottom"},
            {"tap the top right corner", "TAP:top right corner"},
            {"click where it says continue", "TAP:continue"},
            {"us pe click karo", "TAP:it"},
            {"upar wala button dabao", "TAP:button at the top"},
            {"neeche wale pe tap karo", "TAP:one at the bottom"},
            {"click on the profile picture", "TAP:profile picture"},
            {"tap the arrow", "TAP:arrow"},
            {"tap the mic", "TAP:mic"},
            {"click on the plus sign", "TAP:plus sign"},
            {"open the first chat", "PLAY_ITEM:1"},
            {"open rahul's chat", "OPEN_CHAT:rahul"},
            {"tap on settings", "TAP:settings"},
            {"click settings", "TAP:settings"},
            {"press on settings", "TAP:settings"},
            {"tap settings icon", "TAP:settings"},
            {"click on the settings icon", "TAP:settings"},
            {"tap on the search icon", "TAP:search"},
            {"click the search button", "TAP:search"},
            {"tap on ok", "TAP:ok"},
            {"click ok", "TAP:ok"},
            {"press ok", "TAP:ok"},
            {"tap on yes", "TAP:yes"},
            {"click on cancel", "TAP:cancel"},
            {"tap the next button", "TAP:next"},
            {"click on next", "TAP:next"},
            {"tap on continue", "TAP:continue"},
            {"click continue", "TAP:continue"},
            {"press the continue button", "TAP:continue"},
            {"tap on skip", "TAP:skip"},
            {"click on login", "TAP:login"},
            {"tap on sign in", "TAP:sign in"},
            {"click on the menu", "TAP:menu"},
            {"tap the three dots", "TAP:more options"},
            {"click on the three dot menu", "TAP:more options"},
            {"tap the back arrow", "TAP:back arrow"},
            {"tap the green button", "TAP:green button"},
            {"click the red button", "TAP:red button"},
            {"tap on the first video", "PLAY_ITEM:1"},
            {"click the first result", "PLAY_ITEM:1"},
            {"tap the second option", "PLAY_ITEM:2"},
            {"select the third one", "PLAY_ITEM:3"},
            {"choose the first option", "PLAY_ITEM:1"},
            {"tap the first link", "PLAY_ITEM:1"},
            {"click the last one", "TAP:last one"},
            {"press the last button", "TAP:last button"},
            {"tap the top left corner", "TAP:top left corner"},
            {"tap the bottom right corner", "TAP:bottom right corner"},
            {"tap where it says skip", "TAP:skip"},
            {"click on the text that says accept", "TAP:accept"},
            {"tap on the word hello", "TAP:hello"},
            {"settings pe click karo", "TAP:settings"},
            {"send pe tap karo", "TAP:send"},
            {"ok dabao", "TAP:ok"},
            {"continue pe click karo", "TAP:continue"},
            {"pehla video chalao", "PLAY_ITEM:1"},
            {"pehle wale pe click karo", "PLAY_ITEM:1"},
            {"dusre wale pe tap karo", "PLAY_ITEM:2"},
            {"last wala kholo", "TAP:last one"},
            {"neeche wala button dabao", "TAP:button at the bottom"},
            {"upar wale pe click karo", "TAP:one at the top"},
            {"right side wala button dabao", "TAP:button on the right"},
            {"click on profile", "TAP:profile"},
            {"tap my profile picture", "TAP:profile picture"},
            {"tap the profile icon", "TAP:profile"},
            {"tap the camera icon", "TAP:camera"},
            {"click the attach icon", "TAP:attach"},
            {"tap the emoji button", "TAP:emoji"},
            {"tap the microphone", "TAP:microphone"},
            {"tap the mic button", "TAP:mic"},
            {"click on the add button", "TAP:add"},
            {"tap the plus button", "TAP:plus"},
            {"click the heart", "TAP:heart"},
            {"tap the like button", "TAP:like"},
            {"tap on the bell icon", "TAP:bell"},
            {"tap the share button", "TAP:share"},
            {"click the download button", "TAP:download"},
            {"open the second chat", "PLAY_ITEM:2"},
            {"open the last chat", "TAP:last chat"},
            {"open the top chat", "PLAY_ITEM:1"},
            {"open priya's chat", "OPEN_CHAT:priya"},
            {"open the chat with amit", "OPEN_CHAT:amit"},
            {"open mom's chat", "OPEN_CHAT:mom"},
            {"open the first message", "PLAY_ITEM:1"},
            {"open the first email", "MAIL:open:1"},
            {"type hello world", "TYPE:=hello world"},
            {"write my name", "TYPE:=my name"},
            {"search for biryani", "SEARCH:=biryani"},
            {"clear the text", "TEXT_EDIT:clear"},
            {"delete the last word", "TEXT_EDIT:delete_word"},
            {"type hi and press enter", "AGENT | TYPE:=hi + SCREEN_CMD:enter:enter"},
            {"likho hello", "TYPE:=hello"},
            {"type good morning", "TYPE:=good morning"},
            {"write hello how are you", "TYPE:=hello how are you"},
            {"enter my email", "TYPE:=my email"},
            {"type hello in the search box", "TYPE_IN:search=hello"},
            {"type 'see you soon'", "TYPE:=see you soon"},
            {"write thank you", "TYPE:=thank you"},
            {"type ok and send", "TYPE_IN:~send=ok"},
            {"hello likho", "TYPE:=hello"},
            {"hello type karo", "TYPE:=hello"},
            {"search karo biryani", "SEARCH:=biryani"},
            {"biryani search karo", "SEARCH:=biryani"},
            {"clear the search box", "TEXT_EDIT:clear"},
            {"erase the text", "TEXT_EDIT:clear"},
            {"remove the last letter", "TEXT_EDIT:backspace"},
            {"backspace", "TEXT_EDIT:backspace"},
            {"press enter", "SCREEN_CMD:enter:enter"},
            {"press the enter key", "SCREEN_CMD:enter:enter"},
            {"hit enter", "SCREEN_CMD:enter:enter"},
            {"go back", "BACK"},
            {"back jao", "BACK"},
            {"go home", "HOME"},
            {"open recent apps", "RECENTS"},
            {"switch to the previous app", "PHONE_ACTION:last_app"},
            {"close this app", "CLOSE_APP"},
            {"scroll down a little", "SCROLL:down"},
            {"scroll to the top", "SCREEN_CMD:scroll_top"},
            {"swipe left", "SCREEN_CMD:scroll_right"},
            {"pull down notifications", "NOTIFICATIONS"},
            {"open quick settings", "PHONE_ACTION:quick_settings"},
            {"go back once", "BACK"},
            {"press back", "BACK"},
            {"take me back", "BACK"},
            {"peeche jao", "BACK"},
            {"wapas jao", "BACK"},
            {"go to the home screen", "HOME"},
            {"show recent apps", "RECENTS"},
            {"recent apps dikhao", "RECENTS"},
            {"switch apps", "PHONE_ACTION:last_app"},
            {"go to the last app", "PHONE_ACTION:last_app"},
            {"previous app", "PHONE_ACTION:last_app"},
            {"close the app", "CLOSE_APP"},
            {"exit this app", "CLOSE_APP"},
            {"band karo ye app", "CLOSE_APP"},
            {"scroll down", "SCROLL:down"},
            {"scroll up", "SCROLL:up"},
            {"scroll down a bit", "SCROLL:down"},
            {"scroll to the bottom", "SCREEN_CMD:scroll_bottom"},
            {"neeche scroll karo", "SCROLL:down"},
            {"swipe right", "SCREEN_CMD:scroll_left"},
            {"swipe up", "SCROLL:up"},
            {"swipe down", "SCROLL:down"},
            {"open control center", "PHONE_ACTION:quick_settings"},
            {"show quick settings", "PHONE_ACTION:quick_settings"},
            {"long press on it", "SCREEN_CMD:long:"},
            {"copy this text", "TEXT_EDIT:copy"},
            {"paste here", "TEXT_EDIT:paste"},
            {"select all", "TEXT_EDIT:select_all"},
            {"share this", "TAP:share"},
            {"long press the message", "SCREEN_CMD:long:message"},
            {"press and hold", "SCREEN_CMD:long:"},
            {"copy this", "TEXT_EDIT:copy"},
            {"copy the link", "COPY_TEXT:link"},
            {"paste it", "TEXT_EDIT:paste"},
            {"select all text", "TEXT_EDIT:select_all"},
            {"select everything", "TEXT_EDIT:select_all"},
            {"share it", "TAP:share"},
            {"share this post", "TAP:share"},
            {"isko copy karo", "TEXT_EDIT:copy"},
            {"paste karo", "TEXT_EDIT:paste"},
            {"sab select karo", "TEXT_EDIT:select_all"},
            {"share karo", "TAP:share"},
            {"open youtube, search lofi and play the first video", "AGENT | SEARCH:youtube=lofi + PLAY_ITEM:1"},
            {"open settings and turn on dark mode", "OPEN_APP:settings + TOGGLE:dark mode"},
            {"open youtube and search lofi", "OPEN_APP:youtube + SEARCH:=lofi | SEARCH:youtube=lofi"},
            {"open whatsapp and open rahul's chat", "OPEN_APP:whatsapp + OPEN_CHAT:rahul"},
            {"open youtube then search arijit and play the first one", "AGENT | SEARCH:youtube=arijit + PLAY_ITEM:1"},
            {"go back and scroll down", "BACK + SCROLL:down"},
            {"scroll down and tap the first video", "SCROLL:down + PLAY_ITEM:1"},
            {"type hello and press enter", "AGENT | TYPE:=hello + SCREEN_CMD:enter:enter"},
            {"tap it", "TAP:it"},
            {"click on it", "TAP:it"},
            {"ispe click karo", "TAP:it"},
            {"is pe tap karo", "TAP:it"},
            {"tab on settings", "TAP:settings"},
            {"tap on setting", "TAP:setting"},
            {"top on settings", "TAP:settings"},
            {"click on to settings", "TAP:settings"},
            {"click onto continue", "TAP:continue"},
            {"tap on the ok button please", "TAP:ok"},
            {"please click on continue", "TAP:continue"},
            {"jarvis tap on next", "TAP:next"},
            {"can you click on settings", "TAP:settings"},
            {"could you tap the send button", "TAP:send"},
            {"just tap on skip", "TAP:skip"},
            {"click karo settings pe", "TAP:settings"},
            {"settings ko click karo", "TAP:settings"},
            {"settings button dabao", "TAP:settings"},
            {"next button pe click karo", "TAP:next"},
            {"skip karo", "MEDIA:next | TAP:skip"},
            {"ok button dabao", "TAP:ok"},
            {"login pe click karo", "TAP:login"},
            {"continue button dabao na", "TAP:continue"},
            {"tap the button that says next", "TAP:next"},
            {"click the option that says wifi", "TAP:wifi"},
            {"press the button called submit", "TAP:submit"},
            {"tap on the link that says read more", "TAP:read more"},
            {"tap the text saying accept", "TAP:accept"},
            {"pehla wala video chalao", "PLAY_ITEM:1"},
            {"pehle video pe click karo", "PLAY_ITEM:1"},
            {"dusra video chalao", "PLAY_ITEM:2"},
            {"teesre wale pe click karo", "PLAY_ITEM:3"},
            {"aakhri wale pe click karo", "TAP:last one"},
            {"last wale pe tap karo", "TAP:last one"},
            {"upar wale button pe click karo", "TAP:button at the top"},
            {"niche wala button dabao", "TAP:button at the bottom"},
            {"left side wala button dabao", "TAP:button on the left"},
            {"right wale pe click karo", "TAP:one on the right"},
            {"tap the first one", "PLAY_ITEM:1"},
            {"click the third result", "PLAY_ITEM:3"},
            {"press the second button", "TAP:second button"},
            {"open the third video", "PLAY_ITEM:3"},
            {"open the second message", "PLAY_ITEM:2"},
            {"tap the last video", "TAP:last video"},
            {"open the last message", "TAP:last message"},
            {"tap on the top one", "PLAY_ITEM:1"},
            {"tap the bottom one", "TAP:one at the bottom"},
            {"tap the button on the right", "TAP:button on the right"},
            {"click the icon at the top right", "TAP:icon at the top right"},
            {"tap the thing at the bottom left", "TAP:thing at the bottom left"},
            {"tap on the profile photo", "TAP:profile photo"},
            {"click my profile", "TAP:profile"},
            {"tap on my dp", "TAP:dp"},
            {"tap the gallery icon", "TAP:gallery"},
            {"tap the send arrow", "TAP:send arrow"},
            {"tap the search bar", "TAP:search bar"},
            {"tap on the text box", "TAP:text box"},
            {"tap the message box", "TAP:message box"},
            {"write a poem about rain", "UNKNOWN"},
            {"write an email to my boss", "EMAIL:my boss"},
            {"write to rahul", "UNKNOWN"},
            {"write hello", "TYPE:=hello"},
            {"write good night", "TYPE:=good night"},
            {"likh do hello", "TYPE:=hello"},
            {"hello likh do", "TYPE:=hello"},
            {"type karo hello", "TYPE:=hello"},
            {"type karo good morning", "TYPE:=good morning"},
            {"type my email", "TYPE:=my email"},
            {"enter my phone number", "TYPE:=my phone number"},
            {"type hello there", "TYPE:=hello there"},
            {"type \"on my way\"", "TYPE:=on my way"},
            {"search here for shoes", "TYPE_IN:search!=shoes"},
            {"search shoes in this app", "TYPE_IN:search!=shoes"},
            {"yaha search karo shoes", "SEARCH:=shoes"},
            {"clear the box", "TEXT_EDIT:clear"},
            {"clear this text", "TEXT_EDIT:clear"},
            {"clear all the text", "TEXT_EDIT:clear"},
            {"erase the last word", "TEXT_EDIT:delete_word"},
            {"remove the last word", "TEXT_EDIT:delete_word"},
            {"go back one step", "BACK"},
            {"go back please", "BACK"},
            {"back", "BACK"},
            {"back button dabao", "BACK"},
            {"peeche chalo", "BACK"},
            {"pichhe jao", "BACK"},
            {"piche jao", "BACK"},
            {"home pe jao", "HOME"},
            {"home screen", "HOME"},
            {"recent apps", "RECENTS"},
            {"open recents", "RECENTS"},
            {"show me recent apps", "RECENTS"},
            {"switch to last app", "PHONE_ACTION:last_app"},
            {"go to previous app", "PHONE_ACTION:last_app"},
            {"pichla app kholo", "PHONE_ACTION:last_app"},
            {"close the current app", "CLOSE_APP"},
            {"ye app band karo", "CLOSE_APP"},
            {"app band karo", "CLOSE_APP"},
            {"scroll down a little bit", "SCROLL:down"},
            {"thoda neeche scroll karo", "SCROLL:down"},
            {"scroll up to the top", "SCREEN_CMD:scroll_top"},
            {"go to the top", "SCREEN_CMD:scroll_top"},
            {"go to the bottom of the page", "SCREEN_CMD:scroll_bottom"},
            {"upar tak scroll karo", "SCREEN_CMD:scroll_top"},
            {"neeche tak scroll karo", "SCREEN_CMD:scroll_bottom"},
            {"swipe to the left", "SCREEN_CMD:scroll_right"},
            {"swipe to the right", "SCREEN_CMD:scroll_left"},
            {"open notification panel", "NOTIFICATIONS"},
            {"pull down the notification bar", "NOTIFICATIONS"},
            {"notification bar kholo", "NOTIFICATIONS"},
            {"open the quick settings panel", "PHONE_ACTION:quick_settings"},
            {"quick settings kholo", "PHONE_ACTION:quick_settings"},
            {"long press on this", "SCREEN_CMD:long:"},
            {"long press here", "SCREEN_CMD:long:"},
            {"long press on the message", "SCREEN_CMD:long:message"},
            {"press and hold the photo", "SCREEN_CMD:long:photo"},
            {"long press karo", "SCREEN_CMD:long:"},
            {"copy it", "TEXT_EDIT:copy"},
            {"copy the text", "TEXT_EDIT:copy"},
            {"copy everything", "TEXT_EDIT:copy"},
            {"paste the text", "TEXT_EDIT:paste"},
            {"paste it here", "TEXT_EDIT:paste"},
            {"yaha paste karo", "TEXT_EDIT:paste"},
            {"select all the text", "TEXT_EDIT:select_all"},
            {"select the text", "TEXT_EDIT:select_all"},
            {"share this video", "TAP:share"},
            {"share this link", "TAP:share"},
            {"share the post", "TAP:share"},
            {"isko share karo", "TAP:share"},
            {"open youtube search lofi and play the first video", "AGENT | SEARCH:youtube=lofi + PLAY_ITEM:1"},
            {"open youtube and play the first video", "OPEN_APP:youtube + PLAY_ITEM:1"},
            {"open settings then turn on dark mode", "OPEN_APP:settings + TOGGLE:dark mode"},
            {"open whatsapp then open rahul's chat", "OPEN_APP:whatsapp + OPEN_CHAT:rahul"},
            {"open whatsapp and tap on rahul", "OPEN_APP:whatsapp + TAP:rahul"},
            {"open instagram and like the first post", "INAPP:instagram"},
            {"open youtube and tap the search icon", "AGENT | OPEN_APP:youtube + TAP:search"},
            {"open chrome, search weather and open the first result", "AGENT | SEARCH:chrome=weather + PLAY_ITEM:1"},
            {"type hello and send", "TYPE_IN:~send=hello"},
            {"type hi rahul and send it", "TYPE_IN:~send=hi rahul"},
            {"open instagram and open the first reel", "OPEN_APP:instagram + PLAY_ITEM:1 | INAPP:instagram"},
            {"tapp on settings", "TAP:settings"},
            {"click on the setting option", "TAP:setting"},
            {"tap on the done button", "TAP:done"},
            {"click on the save button", "TAP:save"},
            {"tap on allow", "TAP:allow"},
            {"click on accept", "TAP:accept"},
            {"tap the x", "TAP:x"},
            {"close the popup", "SCREEN_CMD:dismiss"},
            {"tap the cross", "TAP:cross"},
            {"hello world type karo", "TYPE:=hello world"},
            {"search bar mein hello likho", "TYPE_IN:search=hello"},
            {"likho mera naam", "TYPE:=my name"},
            {"click on the ok", "TAP:ok"},
            {"click the button which says next", "TAP:next"},
            {"tap the bottom button", "TAP:button at the bottom"},
    };

    /** The steps Jarvis runs for the sentence: its step texts parsed one by one, or the whole sentence as the other probes read it. */
    static List<VoiceCommand> route(String said) {
        List<String> steps = VoiceCommand.stepTexts(said);
        if (steps.size() >= 2) {
            List<VoiceCommand> out = new ArrayList<>();
            for (String s : steps) out.add(VoiceCommand.parse(s));
            return out;
        }
        return IndianPhrasingsProbeTest.route(said);
    }

    static boolean fits(String said, String expected) {
        String goal = VoiceAccuracy4ProbeTest.agentGoal(said);
        for (String one : expected.split(" \\| ")) {
            if (one.equals("AGENT")) { if (goal != null) return true; continue; }
            if (goal != null) continue; // the agent takes it before Jarvis's own command
            if (one.startsWith("INAPP:")) {
                String[] p = OpenThen.split(said);
                if (p != null && p[0].equals(one.substring(6)) && OpenThen.inApp(VoiceCommand.parse(said).type, VoiceCommand.parse(p[1]).type, false, p[1])) return true;
                continue;
            }
            if (fitsSteps(route(said), one)) return true;
        }
        return false;
    }

    private static boolean fitsSteps(List<VoiceCommand> got, String expected) {
        String[] want = expected.split(" \\+ ");
        if (want.length != got.size()) return false;
        for (int i = 0; i < want.length; i++) {
            VoiceCommand c = got.get(i);
            String w = want[i];
            int colon = w.indexOf(':');
            String type = colon < 0 ? w : w.substring(0, colon);
            if (!c.type.name().equals(type)) return false;
            if (colon < 0) continue;
            String rest = w.substring(colon + 1);
            int eq = rest.indexOf('=');
            String target = eq < 0 ? rest : rest.substring(0, eq);
            if (!(eq == 0 && !type.equals("TAP")) && !c.target.trim().equals(target)) return false;
            if (eq >= 0 && !c.message.trim().equals(rest.substring(eq + 1))) return false;
        }
        return true;
    }

    static List<String> wrong() {
        List<String> wrong = new ArrayList<>();
        for (String[] s : SAID) {
            if (fits(s[0], s[1])) continue;
            String goal = VoiceAccuracy4ProbeTest.agentGoal(s[0]);
            wrong.add(s[0] + "  =>  " + IndianPhrasingsProbeTest.shown(route(s[0])) + (goal == null ? "" : "  [agent: " + goal + "]") + "   (want " + s[1] + ")");
        }
        return wrong;
    }

    @Test
    public void everyScreenCommandLandsOnTheRightStep() {
        assertTrue("at least 150 phrasings", SAID.length >= 150);
        List<String> wrong = wrong();
        assertEquals(wrong.size() + " of " + SAID.length + " wrong:\n" + String.join("\n", wrong), 0, wrong.size());
    }

    /** The words tapped are the button's own: no "on the", "karo", "wala", "where it says" left over. */
    @Test
    public void tapWordsAreClean() {
        for (String[] s : SAID) {
            for (VoiceCommand c : route(s[0])) {
                if (c.type != VoiceCommand.Type.TAP) continue;
                String w = c.target.trim();
                assertTrue(s[0] + " => " + w, !w.isEmpty() && !w.replaceFirst(" (?:at|on) the (?:top|bottom|left|right)(?: (?:left|right))?$", "").matches(".*\\b(?:on the|at the|karo|kar do|wala|wale|wali|pe|par|ko|dabao|please|where it says|that says|called|my)\\b.*") && !w.startsWith("the ") && !w.startsWith("on "));
            }
        }
    }

    /** Send, pay and delete said in Hindi are still taps on that button, which ask first; typing then sending needs "send" said with the words. */
    @Test
    public void sensitiveTapsStillAskFirst() {
        String[][] risky = {{"send pe tap karo", "send"}, {"delete pe click karo", "delete"}, {"pay button dabao", "pay"}, {"click karo send pe", "send"},
                {"tab on send", "send"}, {"call button pe click karo", "call"}, {"tap the button that says pay", "pay"}};
        for (String[] r : risky) {
            VoiceCommand c = VoiceCommand.parse(r[0]);
            assertEquals(r[0], VoiceCommand.Type.TAP, c.type);
            assertEquals(r[0], r[1], c.target);
            assertTrue(r[0], ScreenSteps.risky(c.target) || AgentRules.sensitive(c.target));
        }
        // Typing alone never sends; "type hi and send" is the owner saying send with the words (TypeSend).
        assertEquals(VoiceCommand.Type.TYPE, VoiceCommand.parse("write thank you").type);
        assertEquals(VoiceCommand.Type.TYPE, VoiceCommand.parse("likho send money").type);
        assertEquals("send money", VoiceCommand.parse("likho send money").message);
    }

    /** What is not a screen command stays what it was. */
    @Test
    public void otherCommandsAreLeftAlone() {
        assertEquals(VoiceCommand.Type.OPEN_APP, VoiceCommand.parse("youtube kholo").type);
        assertEquals("youtube", VoiceCommand.parse("youtube kholo").target);
        assertEquals(VoiceCommand.Type.CALL, VoiceCommand.parse("rahul ko call karo").type);
        // A message whose words say tap or click is never a tap on the owner's screen.
        assertTrue(VoiceCommand.parse("message priya click on the link i sent").type != VoiceCommand.Type.TAP);
        assertTrue(VoiceCommand.parse("tell rahul to tap on the blue button").type != VoiceCommand.Type.TAP);
        assertTrue(VoiceCommand.parse("rahul ko bolo link pe click kare").type != VoiceCommand.Type.TAP);
        assertTrue(VoiceCommand.parse("write a story about a dragon").type != VoiceCommand.Type.TYPE);
        assertTrue(VoiceCommand.parse("write an essay on pollution").type != VoiceCommand.Type.TYPE);
        assertTrue(VoiceCommand.parse("write down my number").type != VoiceCommand.Type.TYPE);
        assertTrue(VoiceCommand.parse("top 10 songs").type != VoiceCommand.Type.TAP);
        assertTrue(VoiceCommand.parse("top on the list").type != VoiceCommand.Type.TAP);
        assertTrue(VoiceCommand.parse("write hello to rahul").type != VoiceCommand.Type.TYPE);
        assertTrue(VoiceCommand.parse("settings pe kaise click kare").type != VoiceCommand.Type.TAP);
        assertTrue(VoiceCommand.parse("what is on the top of the screen").type != VoiceCommand.Type.TAP);
        assertEquals(VoiceCommand.Type.SEARCH, VoiceCommand.parse("search lofi on youtube").type);
        assertEquals("youtube", VoiceCommand.parse("search lofi on youtube").target);
    }

    @Test
    public void saidOnlyOnce() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] s : SAID) assertTrue("said twice: " + s[0], seen.add(s[0].toLowerCase(Locale.ROOT)));
    }
}
