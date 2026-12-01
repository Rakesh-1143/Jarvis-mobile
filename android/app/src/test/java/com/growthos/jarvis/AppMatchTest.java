package com.growthos.jarvis;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** "open <app>" the way people say it and the recognizer writes it, against a typical Indian phone. */
public class AppMatchTest {
    @Test public void opensTheRightApp() {
        String[][] installed = {{"WhatsApp","com.whatsapp"},{"Instagram","com.instagram.android"},{"YouTube","com.google.android.youtube"},{"YT Music","com.google.android.apps.youtube.music"},
            {"JioHotstar","in.startv.hotstar"},{"Spotify","com.spotify.music"},{"Snapchat","com.snapchat.android"},{"ShareChat","in.mohalla.sharechat"},{"Truecaller","com.truecaller"},
            {"ChatGPT","com.openai.chatgpt"},{"Gemini","com.google.android.apps.bard"},{"Google Lens","com.google.ar.lens"},{"Calculator","com.google.android.calculator"},{"Clock","com.google.android.deskclock"},
            {"Files","com.google.android.apps.nbu.files"},{"MyJio","com.jio.myjio"},{"Prime Video","com.amazon.avod.thirdpartyclient"},{"Netflix","com.netflix.mediaclient"},{"Telegram","org.telegram.messenger"},
            {"Swiggy","in.swiggy.android"},{"Zomato","com.application.zomato"},{"Rapido","com.rapido.passenger"},{"Uber","com.ubercab"},{"Ola","com.olacabs.customer"},{"IRCTC Rail Connect","cris.org.in.prs.ima"},
            {"aha","ahaflix.tv"},{"Sun NXT","com.suntv.sunnxt"},{"ZEE5","com.graymatrix.did"},{"MX Player","com.mxtech.videoplayer.ad"},{"Photos","com.google.android.apps.photos"},{"Gallery","com.oneplus.gallery"},
            {"Keep Notes","com.google.android.keep"},{"Drive","com.google.android.apps.docs"},{"Meet","com.google.android.apps.tachyon"},{"Zoom","us.zoom.videomeetings"},{"Teams","com.microsoft.teams"},
            {"Chrome","com.android.chrome"},{"Google","com.google.android.googlequicksearchbox"},{"Maps","com.google.android.apps.maps"},{"Gmail","com.google.android.gm"},{"Camera","com.oneplus.camera"},
            {"Settings","com.android.settings"},{"Phone","com.google.android.dialer"},{"Messages","com.google.android.apps.messaging"},{"Contacts","com.google.android.contacts"},{"Play Store","com.android.vending"},
            {"Facebook","com.facebook.katana"},{"Amazon Shopping","in.amazon.mShop.android.shopping"},{"Flipkart","com.flipkart.android"},{"Myntra","com.myntra.android"},{"Calendar","com.google.android.calendar"},{"Claude","com.anthropic.claude"}};
        List<AppMatcher.App> apps = new ArrayList<>();
        for (String[] x : installed) apps.add(new AppMatcher.App(x[0], x[1]));
        String[][] tests = {{"whatsapp","WhatsApp"},{"whats up","WhatsApp"},{"insta","Instagram"},{"you tube","YouTube"},{"youtube music","YT Music"},{"you tube music","YT Music"},
            {"hotstar","JioHotstar"},{"hot star","JioHotstar"},{"jio hotstar","JioHotstar"},{"spotify","Spotify"},{"snap chat","Snapchat"},{"share chat","ShareChat"},{"true caller","Truecaller"},
            {"chat gpt","ChatGPT"},{"gemini","Gemini"},{"lens","Google Lens"},{"google lens","Google Lens"},{"calculator","Calculator"},{"clock","Clock"},{"file manager","Files"},
            {"my jio","MyJio"},{"amazon prime","Prime Video"},{"prime video","Prime Video"},{"net flix","Netflix"},{"telegram","Telegram"},{"teligram","Telegram"},
            {"swiggy","Swiggy"},{"swigy","Swiggy"},{"zomato","Zomato"},{"rapido","Rapido"},{"uber","Uber"},{"ola","Ola"},{"irctc","IRCTC Rail Connect"},{"aha","aha"},{"sun next","Sun NXT"},
            {"zee five","ZEE5"},{"zee 5","ZEE5"},{"mx player","MX Player"},{"photos","Photos"},{"gallery","Gallery"},{"notes","Keep Notes"},{"google keep","Keep Notes"},{"google drive","Drive"},
            {"google meet","Meet"},{"zoom","Zoom"},{"microsoft teams","Teams"},{"chrome","Chrome"},{"browser","Chrome"},{"google maps","Maps"},{"gmail","Gmail"},{"camera","Camera"},
            {"settings","Settings"},{"dialer","Phone"},{"messages","Messages"},{"play store","Play Store"},{"facebook","Facebook"},{"amazon","Amazon Shopping"},{"flipkart","Flipkart"},
            {"myntra","Myntra"},{"calendar","Calendar"},{"claude","Claude"},{"cloud","Claude"},{"nothing like this","null"}};
        StringBuilder wrong = new StringBuilder();
        for (String[] t : tests) {
            AppMatcher.App m = AppMatcher.match(t[0], apps);
            String got = m == null ? "null" : m.label;
            if (!got.equals(t[1])) wrong.append("\n  ").append(t[0]).append(" -> ").append(got);
        }
        assertEquals("wrong app:" + wrong, 0, wrong.length());
    }
}
