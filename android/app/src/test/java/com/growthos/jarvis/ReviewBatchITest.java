package com.growthos.jarvis;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** Review of batch I: bank websites with the address hidden, ordinary pages never blocked by a failed read, "no" wins. */
public class ReviewBatchITest {

    @Test public void bankPageWithHiddenBarIsNotSafeJustBecauseAnOrdinaryAddressWasSeenBefore() {
        String words = "Welcome to NetBanking\nCustomer ID\nContinue";
        // The bar hid while the page scrolled; the last address seen was a news site in another tab.
        assertTrue(WebSafe.offLimitsPage(null, "news.example.com", false, false, true, words));
        assertTrue(WebSafe.offLimitsPage(null, null, false, false, false, words));
        // A bar that shows the page title (not an address) is no address either.
        assertTrue(WebSafe.offLimitsPage("HDFC Bank: Personal Banking", null, false, false, false, words));
    }

    @Test public void ordinaryPagesStayUsableWhenTheBarIsHidden() {
        assertFalse(WebSafe.offLimitsPage(null, null, false, false, true, "Recipes\nPaneer butter masala\nSearch"));
        assertFalse(WebSafe.offLimitsPage(null, "news.example.com", false, false, false, "Cricket scores\nIndia vs Australia"));
        // With the real address on screen, words about banking on a news page don't block it.
        assertFalse(WebSafe.offLimitsPage("news.example.com", null, false, false, false, "Net banking outage hits customers"));
    }

    @Test public void rememberedBankAddressAndFormsStillBlock() {
        assertTrue(WebSafe.offLimitsPage(null, "netbanking.hdfcbank.com", false, false, false, "Accounts"));
        assertTrue(WebSafe.offLimitsPage("shop.example.com", null, true, false, true, ""));
        assertTrue(WebSafe.offLimitsPage("shop.example.com", null, false, false, true, "Card number\nCVV\nExpiry"));
        assertTrue(WebSafe.offLimitsAddress("yonobusiness.sbi"));
        assertFalse(WebSafe.offLimitsAddress("sbinews.example.com"));
    }

    @Test public void aFailedReadBlocksOnlyRightAfterAMoneySite() {
        assertFalse(WebSafe.offLimitsUnread(null));
        assertFalse(WebSafe.offLimitsUnread("en.wikipedia.org/wiki/India"));
        assertTrue(WebSafe.offLimitsUnread("paytm.com"));
    }

    @Test public void theBestGuessThatIsAYesOrNoDecides() {
        assertFalse(Recipients.saidYes(Arrays.asList("no", "yes")));
        assertFalse(Recipients.saidYes(Arrays.asList("don't send", "send it")));
        assertTrue(Recipients.saidYes(Arrays.asList("yes", "no")));
        assertTrue(Recipients.saidYes(Arrays.asList("hmm", "yes")));
        assertFalse(Recipients.saidYes(Collections.emptyList()));
        assertFalse(Recipients.saidYes(null));
    }
}
