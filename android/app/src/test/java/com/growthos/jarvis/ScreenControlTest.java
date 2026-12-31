package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class ScreenControlTest {
    private static String said(String text) {
        VoiceCommand c = VoiceCommand.parse(text);
        return c.type + " [" + c.target + "]" + (c.message.isEmpty() ? "" : " [" + c.message + "]");
    }

    @Test public void typingIntoTheRightBox() {
        assertEquals("TYPE_IN [search] [hello]", said("type hello in the search bar"));
        assertEquals("TYPE_IN [message] [i'm on the way]", said("type i'm on the way in the message box"));
        assertEquals("TYPE_IN [comment] [nice photo]", said("write nice photo in the comment box"));
        assertEquals("TYPE_IN [search!] [biryani near me]", said("search for biryani near me here"));
        assertEquals("TYPE_IN [search!] [red shoes]", said("search red shoes in this app"));
        assertEquals("TYPE_IN [email] [ravi@example.com]", said("type ravi@example.com in the email field"));
        assertEquals("TYPE_IN [address] [www.google.com]", said("type www.google.com in the address bar."));
        // Plain typing still types where the cursor is
        assertEquals("TYPE [] [hello]", said("type hello"));
    }

    @Test public void screenMoves() {
        assertEquals("SCREEN_CMD [enter:enter]", said("press enter"));
        assertEquals("SCREEN_CMD [scroll_top]", said("scroll to the top"));
        assertEquals("SCREEN_CMD [scroll_bottom]", said("go to the bottom of the chat"));
        assertEquals("SCREEN_CMD [scroll_top]", said("scroll all the way up"));
        assertEquals("SCREEN_CMD [scroll_right]", said("scroll right"));
        assertEquals("SCREEN_CMD [zoom_in]", said("zoom in"));
        assertEquals("SCREEN_CMD [zoom_out]", said("make the text smaller".replace("text", "picture")));
        assertEquals("SCREEN_CMD [hide_keyboard]", said("hide the keyboard"));
        assertEquals("SCREEN_CMD [long:hello]", said("long press the hello message"));
        assertEquals("SCREEN_CMD [long:ravi]", said("press and hold on ravi"));
        assertEquals("SCREEN_CMD [long:]", said("long press"));
        assertEquals("SCREEN_CMD [double:]", said("double tap"));
        assertEquals("SCREEN_CMD [double:]", said("double tap on the screen"));
        assertEquals("SCREEN_CMD [double:photo]", said("double tap the photo"));
        assertEquals("SCREEN_CMD [refresh]", said("refresh"));
        assertEquals("SCREEN_CMD [refresh]", said("pull down to refresh"));
        assertEquals("SCREEN_CMD [refresh]", said("reload the page"));
        assertEquals("SCREEN_CMD [scroll_right]", said("swipe left"));
        assertEquals("SCREEN_CMD [scroll_left]", said("swipe right"));
        assertEquals("SCREEN_CMD [scroll_right]", said("next photo"));
        assertEquals("SCREEN_CMD [scroll_left]", said("show me the previous picture"));
        // Unchanged
        assertEquals("SCROLL [down]", said("scroll down"));
        assertEquals("SCROLL [down]", said("swipe down"));
        assertEquals("TAP [search]", said("tap search"));
        assertEquals("TAP [copy]", said("click copy"));
    }

    @Test public void findingAndPickingFromLists() {
        assertEquals("SCREEN_CMD [find:ravi]", said("scroll down to ravi"));
        assertEquals("SCREEN_CMD [find:settings]", said("scroll until you see settings"));
        assertEquals("SCREEN_CMD [find:wi-fi]", said("find wi-fi on the screen"));
        assertEquals("SCREEN_CMD [findtap:ravi]", said("scroll down to ravi and open it"));
        assertEquals("SCREEN_CMD [findtap:dark mode]", said("find the dark mode option on the screen and tap it"));
        assertEquals("SCREEN_CMD [findtap:about phone]", said("find and tap about phone"));
        assertEquals("SCREEN_CMD [scroll_bottom]", said("scroll down to the bottom"));
        assertEquals("SCREEN_CMD [scroll_top]", said("scroll up to the top"));
        assertEquals("PLAY_ITEM [1] [chat]", said("open the first chat"));
        assertEquals("PLAY_ITEM [2] [result]", said("select the second result"));
        assertEquals("PLAY_ITEM [3] [product]", said("tap the third product"));
        assertEquals("PLAY_ITEM [2] [one]", said("tap the second one"));
        assertEquals("PLAY_ITEM [2] [video]", said("play the second video"));
        assertEquals("PLAY_ITEM [1] [message]", said("open the first message"));
        assertEquals("TAP [share]", said("share this"));
        assertEquals("TAP [send]", said("send it"));
        assertEquals("TAP [like]", said("like this post"));
        assertEquals("PLAY_ITEM [1] [restaurant]", said("choose the top restaurant"));
        // Still apps and places, not list items or screen searches
        assertEquals("OPEN_APP [settings]", said("open settings"));
        assertEquals("OPEN_APP [messages]", said("open messages"));
        assertEquals(false, VoiceCommand.parse("go to the airport").type.name().startsWith("SCREEN"));
    }

    @Test public void everydayPhrases() {
        assertEquals(Arrays.asList("go back", "go back"), VoiceCommand.stepTexts("go back twice"));
        assertEquals(Arrays.asList("scroll down", "scroll down", "scroll down"), VoiceCommand.stepTexts("scroll down three times"));
        assertEquals(Arrays.asList("tap next", "tap next"), VoiceCommand.stepTexts("tap next 2 times"));
        assertEquals(Arrays.asList("delete the last word", "delete the last word"), VoiceCommand.stepTexts("delete the last word twice"));
        assertEquals(true, VoiceCommand.runsAsSteps("go back twice"));
        assertEquals(false, VoiceCommand.runsAsSteps("call amma twice"));
        assertEquals(false, VoiceCommand.runsAsSteps("go back"));

        assertEquals("TYPE_IN [search]", said("clear the search bar"));
        assertEquals("TYPE_IN [message]", said("clear the message box"));
        assertEquals("SCREEN_CMD [paste:search]", said("paste it in the search bar"));
        assertEquals("SCREEN_CMD [paste:message]", said("paste into the message box"));
        assertEquals("TEXT_EDIT [delete_word]", said("delete the last word"));
        assertEquals("TEXT_EDIT [backspace]", said("backspace"));
        assertEquals("TEXT_EDIT [backspace]", said("delete the last letter"));
        assertEquals("TEXT_EDIT [clear]", said("clear the text")); // as before

        assertEquals("SCREEN_CMD [dismiss]", said("close this popup"));
        assertEquals("SCREEN_CMD [dismiss]", said("close the ad"));
        assertEquals("SCREEN_CMD [dismiss]", said("dismiss"));
        assertEquals("SCREEN_CMD [hide_keyboard]", said("close the keyboard"));
        assertEquals("BACK []", said("exit full screen"));
        assertEquals("CLOSE_APP [whatsapp]", said("close whatsapp"));
        assertEquals("CLOSE_APP []", said("close this"));

        assertEquals("TAP [add to cart]", said("add this to cart"));
        assertEquals("TAP [buy now]", said("buy it now"));
        assertEquals("TAP [buy now]", said("buy now"));
        assertEquals("TAP [checkout]", said("proceed to checkout"));
        assertEquals("TAP [skip]", said("skip the ad"));
        assertEquals("TAP [allow]", said("allow"));
        assertEquals("TAP [not now]", said("not now"));
        assertEquals("TAP [menu]", said("open the menu")); // the hamburger; "open more options" is the three dots
        assertEquals("TAP [mute]", said("mute this video"));
        assertEquals("TAP [full screen]", said("go full screen"));

        assertEquals("OPEN_CHAT [ravi]", said("open ravi's chat"));
        assertEquals("OPEN_CHAT [amma]", said("open chat with amma"));
        assertEquals("OPEN_CHAT [ravi kumar]", said("go to my chat with ravi kumar"));
        assertEquals("OPEN_APP [whatsapp]", said("open whatsapp"));

        assertEquals("SCREEN_LOOK [Summarize the page on this screen in 3 short spoken sentences.]", said("summarize this page"));
        assertEquals("SCREEN_LOOK [Summarize the chat on this screen in 3 short spoken sentences.]", said("summarise this chat"));
        assertEquals("SCREEN_LOOK [Translate the main text on this screen into Telugu. Say only the translation.]", said("translate this to telugu"));
        assertEquals("SCREEN_LOOK [Translate the main text on this screen into English. Say only the translation.]", said("translate this page"));
        assertEquals("READ_SCREEN []", said("read this chat"));
        assertEquals("READ_SCREEN []", said("read it to me"));
        assertEquals("READ_SCREEN []", said("read the messages on screen"));

        assertEquals("hello", ScreenControl.trimLast("hello world", true));
        assertEquals("hello world ", ScreenControl.trimLast("hello world 👋", false));
        assertEquals("", ScreenControl.trimLast("hi", true));
        assertEquals(true, ScreenControl.closeLabel("Close"));
        assertEquals(true, ScreenControl.closeLabel("Not now"));
        assertEquals(false, ScreenControl.closeLabel("Close friends"));
        assertEquals(false, ScreenControl.closeLabel("OK"));
    }

    @Test public void sendingTheScreen() {
        assertEquals("SHARE_SCREEN [ravi]", said("send this screen to ravi"));
        assertEquals("SHARE_SCREEN [amma]", said("share a screenshot with amma"));
        assertEquals("SHARE_SCREEN [ravi kumar]", said("take a screenshot and send it to ravi kumar"));
        assertEquals("SHARE_SCREEN [ravi]", said("screenshot this and send it to ravi on whatsapp"));
        assertEquals("SHARE_SCREEN []", said("share my screen"));
        assertEquals("SCREENSHOT []", said("take a screenshot")); // just the picture, as before
    }

    @Test public void openingNotifications() {
        assertEquals("OPEN_NOTIF []", said("open the latest notification"));
        assertEquals("OPEN_NOTIF [whatsapp]", said("open the whatsapp notification"));
        assertEquals("OPEN_NOTIF [amazon]", said("open the latest amazon notification"));
        assertEquals("OPEN_NOTIF [ravi]", said("open the message from ravi"));
        assertEquals("OPEN_NOTIF [amma]", said("open the notification from amma"));
        assertEquals("OPEN_NOTIF [ravi]", said("open ravi's notification"));
        assertEquals("OPEN_NOTIF []", said("open that notification"));
        assertEquals("NOTIFICATIONS []", said("open notifications")); // pulls down the shade, as before
    }

    @Test public void teluguEnglishScreen() {
        assertEquals("SCROLL [down]", said("kindaki scroll cheyyi"));
        assertEquals("SCROLL [up]", said("paiki scroll cheyyi"));
        assertEquals("SCREEN_CMD [scroll_top]", said("pai varaku scroll cheyyi"));
        assertEquals("SCREEN_CMD [scroll_bottom]", said("kinda varaku vellu"));
        assertEquals("SCREEN_CMD [find:ravi]", said("ravi kanipinche varaku scroll cheyyi"));
        assertEquals("TYPE_IN [search] [biryani]", said("search bar lo biryani type cheyyi"));
        assertEquals("TYPE_IN [search!] [biryani]", said("ikkada biryani vetuku"));
        assertEquals("TAP [send]", said("send nokku"));
        assertEquals("TAP [settings]", said("settings meeda click cheyyi"));
        assertEquals("PHOTO", VoiceCommand.parse("photo click cheyyi").type.name()); // still a photo
        assertEquals("TEXT_EDIT [copy]", said("copy cheyyi"));
        assertEquals("TEXT_EDIT [paste]", said("paste cheyyi"));
        assertEquals("COPY_TEXT [link]", said("link copy cheyyi"));
        assertEquals("SCREEN_CMD [paste:message]", said("message box lo paste cheyyi"));
        assertEquals("TEXT_EDIT [delete_word]", said("chivari padam delete cheyyi"));
        assertEquals("READ_SCREEN []", said("screen chadhuvu"));
        assertEquals("SCREEN_LOOK []", said("screen lo emundi"));
        assertEquals("OPEN_CHAT [ravi]", said("ravi chat open cheyyi"));
        assertEquals("PLAY_ITEM [1] [chat]", said("modati chat open cheyyi"));
        assertEquals("PLAY_ITEM [2] [video]", said("rendo video play cheyyi"));
        assertEquals("PLAY_ITEM [1] [video]", said("first video play cheyyi"));
        assertEquals("SCREEN_CMD [zoom_in]", said("zoom cheyyi"));
        assertEquals("SCREEN_CMD [hide_keyboard]", said("keyboard teeseyi"));
        assertEquals("SCREEN_CMD [refresh]", said("refresh cheyyi"));
        assertEquals("SCREEN_CMD [dismiss]", said("popup close cheyyi"));
        assertEquals("SHARE_SCREEN [ravi]", said("screenshot teesi ravi ki pampu"));
        assertEquals("SCREEN_LOOK [Summarize the page on this screen in 3 short spoken sentences.]", said("ee page summary cheppu"));
        assertEquals("SCREEN_LOOK [Translate the main text on this screen into Telugu. Say only the translation.]", said("idi telugu lo translate cheyyi"));
        assertEquals("OPEN_NOTIF [amma]", said("amma message open cheyyi"));
        assertEquals(Arrays.asList("go back", "go back"), VoiceCommand.stepTexts("rendu sarlu venakki vellu"));
        assertEquals(true, VoiceCommand.runsAsSteps("rendu sarlu venakki vellu"));
        // Unchanged Telugu
        assertEquals("CALL [amma]", said("amma ki call cheyyi"));
        assertEquals("OPEN_APP [youtube]", said("youtube open cheyyi"));
        assertEquals("BACK []", said("venakki vellu"));
        assertEquals("TORCH [on]", said("torch on cheyyi"));
    }

    @Test public void keysAppsVideoAndChats() {
        assertEquals("BACK []", said("press back"));
        assertEquals("BACK []", said("tap the back button"));
        assertEquals("HOME []", said("press home"));
        assertEquals("TAP [home]", said("tap home")); // a Home tab in the app
        assertEquals("SCREEN_CMD [which_app]", said("which app is this"));
        assertEquals("SCREEN_CMD [app_info]", said("open app info"));
        assertEquals("SCREEN_CMD [app_info]", said("clear the cache"));
        assertEquals("SCREEN_CMD [uninstall]", said("uninstall this app"));
        assertEquals("MEDIA [seek:+10]", said("skip 10 seconds"));
        assertEquals("MEDIA [rewind]", said("rewind"));
        assertEquals("MEDIA [next]", said("skip")); // next song, as before
        assertEquals("TAP [subtitles]", said("turn on captions"));
        assertEquals("TAP [archive]", said("archive this chat"));
        assertEquals("TAP [pin]", said("pin this chat"));
        assertEquals("TAP [mute]", said("mute this chat"));
        assertEquals("TAP [mark as read]", said("mark as read"));
        assertEquals("TAP [block]", said("block this number"));
        assertEquals("CANCEL []", said("stop reading"));
        assertEquals("CANCEL []", said("be quiet"));
        assertEquals("SCROLL [down]", said("scroll a little"));
        assertEquals("SCROLL [down]", said("scroll down slowly"));
        assertEquals("SCROLL [down]", said("go to the next page"));
        assertEquals("WORLD_TIME [london]", said("what time is it in london"));
        assertEquals("TIME []", said("what time is it"));
        assertEquals(Arrays.asList("skip 10 seconds", "skip 10 seconds"), VoiceCommand.stepTexts("skip 10 seconds twice"));
    }

    @Test public void numbersAndLinksOnScreen() {
        assertEquals("CALL [this number]", said("call this number"));
        assertEquals(true, ScreenControl.shownNumber("this number"));
        assertEquals(true, ScreenControl.shownNumber("the number on the screen"));
        assertEquals(false, ScreenControl.shownNumber("ravi"));
        assertEquals("SCREEN_CMD [save_number]", said("save this number"));
        assertEquals("SCREEN_CMD [save_number:ravi plumber]", said("save this number as ravi plumber"));
        assertEquals("SCREEN_CMD [wa_number]", said("whatsapp this number"));
        assertEquals("SCREEN_CMD [wa_number]", said("message this number on whatsapp"));
        assertEquals("PLAY_ITEM [1] [link]", said("open this link")); // opens the 1st link written on screen
        assertEquals("SCREEN_CMD [open_link]", said("visit the website"));
        List<String> shown = Arrays.asList("Sharma Plumbing", "Call us: 98765 43210", "Visit www.sharmaplumbing.in today!", "Open 9 to 6");
        assertEquals("9876543210", ScreenControl.numberOn(shown));
        assertEquals("https://www.sharmaplumbing.in", ScreenControl.linkOn(shown));
        assertNull(ScreenControl.numberOn(Arrays.asList("Open 9 to 6", "Order #1234")));
        assertNull(ScreenControl.linkOn(Arrays.asList("No links here")));
        assertEquals("https://b.example.com/x", ScreenControl.linkOn(Arrays.asList("see https://a.example.com and", "then https://b.example.com/x."), 2));
    }

    @Test public void thisMeansTheScreen() {
        assertEquals(true, ScreenControl.meansScreen("this", false));
        assertEquals(true, ScreenControl.meansScreen("reply to this", false));
        assertEquals(true, ScreenControl.meansScreen("this down", true));
        assertEquals(true, ScreenControl.meansScreen("of this", true));
        assertEquals(false, ScreenControl.meansScreen("buy milk", false));
        assertEquals(false, ScreenControl.meansScreen("this down", false));
        assertEquals("NOTE [] [this]", said("save this as a note"));
        assertEquals("NOTE [] [this]", said("note this down"));
        List<String> chat = Arrays.asList("10:42", "Ravi Kumar", "online", "Can you send the report by 5?", "Sure", "Type a message");
        assertEquals("WhatsApp: Ravi Kumar", ScreenControl.aboutThis("REMINDER", "this", "WhatsApp", chat));
        assertEquals("reply to this (WhatsApp: Ravi Kumar)", ScreenControl.aboutThis("REMINDER_PLAN", "reply to this", "WhatsApp", chat));
        assertEquals("From WhatsApp: Ravi Kumar. Can you send the report by 5?. Sure", ScreenControl.aboutThis("NOTE", "this down", "WhatsApp", chat));
        List<String> shop = Arrays.asList("Search Amazon.in", "Boat Airdopes 141 Bluetooth Earbuds", "₹1,099", "Add to Cart");
        assertEquals("Boat Airdopes 141 Bluetooth Earbuds", ScreenControl.aboutThis("LIST_ADD", "this", "Amazon", shop));
        assertNull(ScreenControl.aboutThis("LIST_ADD", "milk", "Amazon", shop));
    }

    @Test public void readingOnAndTypingThenSending() {
        assertEquals("SCREEN_CMD [read_all]", said("read the whole page"));
        assertEquals("SCREEN_CMD [read_all]", said("keep reading"));
        assertEquals("SCREEN_CMD [read_all]", said("read this article to me"));
        assertEquals("READ_SCREEN []", said("read the screen")); // one screen, as before
        java.util.Set<String> done = new java.util.HashSet<>();
        List<String> first = Arrays.asList("10:42", "Monsoon reaches Kerala", "The India Meteorological Department said on Friday", "Share");
        assertEquals("Monsoon reaches Kerala. The India Meteorological Department said on Friday", ScreenControl.unread(first, done));
        List<String> second = Arrays.asList("The India Meteorological Department said on Friday", "that rains will cover Telangana by June 10.");
        assertEquals("that rains will cover Telangana by June 10.", ScreenControl.unread(second, done));
        assertEquals("", ScreenControl.unread(second, done));

        org.junit.Assert.assertTrue(VoiceCommand.stepTexts("type hello and send it").isEmpty()); // one step now: types, then taps send (TypeSend)
        assertEquals(VoiceCommand.Type.TYPE_IN, VoiceCommand.parse("type hello and send it").type);
        assertEquals(Arrays.asList("type biryani in the search bar", "press enter"), VoiceCommand.stepTexts("type biryani in the search bar and press enter"));
        assertEquals(false, VoiceCommand.runsAsSteps("type hello and send it"));
        assertEquals("TAP [send]", said("send it"));
        assertEquals("TYPE [] [bread and butter]", said("type bread and butter")); // "and" inside what to type stays
    }

    @Test public void tapMatching() {
        assertEquals(105, ScreenControl.labelScore("send", "send", true, false));
        assertEquals(100, ScreenControl.labelScore("send", "send", false, false));
        // A Send button beats a message that mentions "send"
        assertEquals(true, ScreenControl.labelScore("send", "send", true, false) > ScreenControl.labelScore("please send the report", "send", false, false));
        // Between two equal labels, the tappable one wins
        assertEquals(true, ScreenControl.labelScore("settings", "settings", true, false) > ScreenControl.labelScore("settings", "settings", false, false));
        // A view id is a last resort, below any real label
        assertEquals(45, ScreenControl.labelScore("send button", "send", true, true));
        assertEquals(true, ScreenControl.labelScore("send button", "send", true, true) < ScreenControl.labelScore("please send it", "send", false, false));
        assertEquals(0, ScreenControl.labelScore("cancel", "send", true, false));
        assertEquals(0, ScreenControl.labelScore("", "send", true, false));
        assertEquals(true, ScreenControl.labelScore("settngs", "settings", true, false) > 0); // near spelling
    }

    @Test public void copyAndLook() {
        assertEquals("COPY_TEXT [link]", said("copy the link"));
        assertEquals("COPY_TEXT [ravi's number]", said("copy ravi's number"));
        assertEquals("COPY_TEXT [tracking number]", said("copy the tracking number"));
        assertEquals("TEXT_EDIT [copy]", said("copy that")); // the text box, as before
        assertEquals("SCREEN_LOOK []", said("what am i looking at"));
        assertEquals("SCREEN_LOOK []", said("what's in this picture"));
        assertEquals("SCREEN_LOOK []", said("describe my screen"));
        assertEquals("SCREEN_LOOK [which one is cheapest]", said("look at my screen and which one is cheapest"));
        assertEquals("READ_SCREEN []", said("read the screen")); // reading the text aloud, as before
    }

    @Test public void picksTheRightText() {
        List<String> shown = Arrays.asList("Ravi Kumar", "+91 98765 43210", "Visit https://shop.example.com/order/123 for details", "Mail us at help@shop.example.com", "Order total ₹499", "Your code is 482913");
        assertEquals("https://shop.example.com/order/123", ScreenControl.pickText(shown, "link"));
        assertEquals("+91 98765 43210", ScreenControl.pickText(shown, "ravi's number"));
        assertEquals("help@shop.example.com", ScreenControl.pickText(shown, "email address"));
        assertEquals("482913", ScreenControl.pickText(shown, "code"));
        assertEquals("Order total ₹499", ScreenControl.pickText(shown, "order total"));
        assertNull(ScreenControl.pickText(shown, "tracking id"));
        assertEquals("Call [number] or mail [email]", ScreenControl.maskForAi("Call 98765 43210 or mail ravi@x.com"));
    }

    @Test public void tapWithAPlace() {
        assertEquals("two lines|top", String.join("|", ScreenControl.place("two lines at top")));
        assertEquals("two line|top", String.join("|", ScreenControl.place("two line in top")));
        assertEquals("projects|bottom", String.join("|", ScreenControl.place("projects at the bottom")));
        assertEquals("code|bottom", String.join("|", ScreenControl.place("code at bottom")));
        assertEquals("menu|top-left", String.join("|", ScreenControl.place("menu on the top left corner")));
        assertEquals("three dots|top-right", String.join("|", ScreenControl.place("three dots in the top right")));
        assertEquals("projects|", String.join("|", ScreenControl.place("projects")));
        assertEquals("top|", String.join("|", ScreenControl.place("top")));
        // The whole sentence still reaches the tap
        assertEquals("TAP [two lines at top]", said("click on the two lines at top"));
        assertEquals("TAP [projects]", said("click on projects"));
        assertEquals("TAP [code]", said("click on code"));
    }

    @Test public void iconsWithoutWords() {
        assertEquals("top-left", last(ScreenControl.icon("two lines")));
        assertEquals("top-left", last(ScreenControl.icon("two line")));
        assertEquals("top-left", last(ScreenControl.icon("three lines")));
        assertEquals("top-left", last(ScreenControl.icon("hamburger")));
        assertEquals("top-left", last(ScreenControl.icon("menu")));
        assertEquals("top-left", last(ScreenControl.icon("side menu")));
        assertEquals("top-right", last(ScreenControl.icon("three dots")));
        assertEquals("top-right", last(ScreenControl.icon("more options")));
        assertEquals("top-left", last(ScreenControl.icon("back arrow")));
        assertEquals("open drawer", ScreenControl.icon("two lines")[5]);
        assertNull(ScreenControl.icon("projects"));
        assertNull(ScreenControl.icon("code"));
    }

    @Test public void placesOnTheScreen() {
        assertEquals(true, ScreenControl.inPlace("top-left", 60, 180, 1080, 2400));
        assertEquals(false, ScreenControl.inPlace("top-left", 1000, 180, 1080, 2400));
        assertEquals(true, ScreenControl.inPlace("bottom", 420, 2260, 1080, 2400));
        assertEquals(false, ScreenControl.inPlace("bottom", 420, 1200, 1080, 2400));
        assertEquals(true, ScreenControl.inPlace("", 0, 0, 1080, 2400));
    }

    private static String last(String[] a) { return a == null ? null : a[a.length - 1]; }
}
