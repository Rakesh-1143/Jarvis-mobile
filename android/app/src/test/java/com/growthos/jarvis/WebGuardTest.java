package com.growthos.jarvis;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

/** Reading a browser's window to see whether it shows a bank, payment or password page. Each test has its own browser. */
public class WebGuardTest {
    private static final String CHROME = "com.android.chrome";

    private static FakeNode bar(String id, String address) { return FakeNode.text(address).id(id); }

    @Test public void theAddressBarDecides() {
        String bar = CHROME + ":id/url_bar";
        assertTrue(WebGuard.offLimits(FakeNode.window(CHROME, bar(bar, "netbanking.hdfcbank.com/netbanking"), FakeNode.page(FakeNode.text("Welcome")))));
        assertFalse(WebGuard.offLimits(FakeNode.window(CHROME, bar(bar, "en.wikipedia.org/wiki/Bank"), FakeNode.page(FakeNode.text("A bank is a place that keeps money")))));
        assertTrue("one of two windows side by side", WebGuard.anyOffLimits(List.of(
                FakeNode.window(CHROME, bar(bar, "cricbuzz.com")), FakeNode.window(CHROME, bar(bar, "paypal.com/signin")))));
        assertFalse(WebGuard.anyOffLimits(List.of()));
        assertFalse(WebGuard.offLimits(null));
    }

    @Test public void otherAppsAreNotRead() {
        FakeNode chat = FakeNode.window("com.whatsapp", FakeNode.text("hdfcbank.com"), FakeNode.box("Enter OTP"));
        assertFalse(WebGuard.offLimits(chat));
        assertEquals(0, chat.reads);
    }

    @Test public void aBankPageStaysOffLimitsWhileItsBarIsHidden() {
        String brave = "com.brave.browser", bar = brave + ":id/url_bar";
        FakeNode scrolled = FakeNode.window(brave, FakeNode.page(FakeNode.text("Your account")));
        assertFalse("nothing known about this browser yet", WebGuard.offLimits(scrolled));
        assertTrue(WebGuard.offLimits(FakeNode.window(brave, bar(bar, "onlinesbi.sbi"))));
        assertTrue("scrolled down, the bar is gone", WebGuard.offLimits(FakeNode.window(brave, FakeNode.page(FakeNode.text("Your account")))));
        assertFalse(WebGuard.offLimits(FakeNode.window(brave, bar(bar, "youtube.com"), FakeNode.page(FakeNode.text("Videos")))));
        assertFalse("the last address was an ordinary one", WebGuard.offLimits(FakeNode.window(brave, FakeNode.page(FakeNode.text("Videos")))));
    }

    @Test public void aCardOrOtpBoxOnAnySiteIsOffLimits() {
        String edge = "com.microsoft.emmx", bar = edge + ":id/url_bar";
        FakeNode[][] pages = {
                {FakeNode.box("Card number")},
                {FakeNode.box("").desc("CVV")},
                {FakeNode.box("").id("otp")},
                {FakeNode.text("Enter the OTP sent to your phone"), FakeNode.box("")},
                {FakeNode.text("Proceed to pay"), FakeNode.box("Password").secret()}};
        for (int i = 0; i < pages.length; i++)
            assertTrue("page " + i, WebGuard.offLimits(FakeNode.window(edge, bar(bar, "smallshop.example"), FakeNode.page(pages[i]))));
        assertFalse("a search box", WebGuard.offLimits(FakeNode.window(edge, bar(bar, "smallshop.example"), FakeNode.page(FakeNode.text("Shoes"), FakeNode.box("Search")))));
        assertFalse("an ordinary sign-in", WebGuard.offLimits(FakeNode.window(edge, bar(bar, "smallshop.example"), FakeNode.page(FakeNode.text("Sign in"), FakeNode.box("Password").secret()))));
        assertFalse("a card box that is not on screen", WebGuard.offLimits(FakeNode.window(edge, bar(bar, "smallshop.example"), FakeNode.page(FakeNode.box("Card number").hidden()))));
    }

    @Test public void aPageCannotPretendToBeTheAddressBar() {
        String via = "mark.via";
        FakeNode page = FakeNode.page(FakeNode.text("wikipedia.org").id("fake_url_bar"));
        assertTrue(WebGuard.offLimits(FakeNode.window(via, page, bar(via + ":id/my_url_view", "icicibank.com"))));
    }

    @Test public void aPageItCannotReadIsOffLimitsForThatLookOnly() {
        String opera = "com.opera.browser", bar = opera + ":id/url_field";
        FakeNode window = FakeNode.window(opera, bar(bar, "example.org"), FakeNode.page(FakeNode.text("Hello")).broken());
        assertTrue(WebGuard.offLimits(window));
        assertTrue("asked again, not remembered", WebGuard.offLimits(window));
        assertTrue(window.reads > 2);
        assertFalse(WebGuard.offLimits(FakeNode.window(opera, bar(bar, "example.org"), FakeNode.page(FakeNode.text("Hello")))));
    }

    @Test public void aWindowIsReadOnceForManyQuestions() {
        String duck = "com.duckduckgo.mobile.android";
        FakeNode window = FakeNode.window(duck, bar(duck + ":id/omnibarTextInput", "paytm.com"));
        assertTrue(WebGuard.offLimits(window));
        int reads = window.reads;
        for (int i = 0; i < 5; i++) assertTrue(WebGuard.offLimits(window));
        assertEquals(reads, window.reads);
    }
}
