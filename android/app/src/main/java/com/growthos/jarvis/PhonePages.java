package com.growthos.jarvis;

import android.content.Intent;
import java.util.regex.Pattern;

/**
 * Phone settings that apps can't switch for you, taken to the right page with a word on where to tap ("turn on always
 * on display", "one handed mode", "live caption", "charge limit 80 percent"), plus "take a long screenshot" and "is my
 * phone secure".
 */
final class PhonePages {
    private PhonePages() { }

    private static final String ON = "^(?:(?:turn|switch)\\s+(?:on|off)\\s+|enable\\s+|disable\\s+|open\\s+|start\\s+|use\\s+|set up\\s+)?(?:the\\s+)?";
    private static final Pattern AOD = Pattern.compile(ON + "(?:always on display|always-on display|aod|peek display|ambient display)(?:\\s+settings)?$");
    private static final Pattern ONE_HAND = Pattern.compile(ON + "(?:one handed|one hand|one-handed|single hand) mode$");
    private static final Pattern CAPTION = Pattern.compile(ON + "(?:live caption|live captions|live subtitles)$");
    private static final Pattern CHARGE = Pattern.compile("^(?:set\\s+(?:a\\s+|the\\s+)?|turn on\\s+(?:the\\s+)?)?(?:charge|charging|battery)\\s+(?:limit|protection|cap)(?:\\s+(?:to|at))?(?:\\s+\\d{2}\\s*(?:percent|%))?$"
            + "|^(?:stop|only)\\s+charg(?:e|ing)\\s+(?:at|to|up to)\\s+\\d{2}\\s*(?:percent|%)?$|^(?:turn on\\s+)?(?:optimi[sz]ed|adaptive|smart)\\s+charging$");
    private static final Pattern LONG_SHOT = Pattern.compile("^(?:take|capture|grab)\\s+(?:a\\s+)?(?:long|scrolling|scroll|full page|full-page|full|extended)\\s+(?:screenshot|screen shot|ss)(?:\\s+of\\s+(?:this|the)\\s+(?:page|chat|screen))?$|^(?:long|scrolling) screenshot$|^(?:lamba|poora|pura|scrolling|long)\\s+screenshot\\s+(?:lo|le lo|lena|teeyi|tiyyi|teeyandi)$");
    private static final Pattern MOTO = Pattern.compile(ON + "(attentive display|three finger screenshot|3 finger screenshot|power touch|fingerprint gestures?|edge lighting|game mode|gaming mode|game time|lift to wake|raise to wake|lift to check (?:the )?phone|pick up to wake|swipe to split|quick capture|fast flashlight|peek display|peak display|moto gestures|moto actions|chop chop(?: for (?:the )?(?:flashlight|torch))?|chop for (?:the )?(?:flashlight|torch)|twist to open (?:the )?camera|twist for (?:the )?camera|flip (?:for|to) (?:dnd|do not disturb|silence)|pick up to silence|gesture navigation|navigation gestures|family space|moto secure|moto unplugged|unplugged mode)$"
            + "|^keep the screen on while i(?:'m| am)? look(?:ing)? at it$");
    private static final Pattern SOUND = Pattern.compile(ON + "(?:keyboard|typing|key|dial pad|dialpad|touch|screen lock|charging) (?:sounds?|tones?|clicks?|vibration)$");
    private static final Pattern NETWORK = Pattern.compile("^(?:switch|change)\\s+(?:to\\s+)?(?:5g|4g|lte)(?:\\s+(?:network|mode))?$|^(?:turn|switch)\\s+(?:on|off)\\s+(?:5g|wifi calling|wi-fi calling|vo ?wifi|volte)$|^(?:switch|change)\\s+(?:the\\s+)?sim\\s+(?:for|used for)\\s+(?:mobile\\s+)?(?:data|calls)$|^(?:use|switch to)\\s+(?:sim|sim card)\\s+(?:1|2|one|two)\\s+for\\s+(?:mobile\\s+)?(?:data|calls)$|^(?:turn on|set up|manage)\\s+(?:dual sim|my sims?|sim cards?)$");
    private static final Pattern CALLS = Pattern.compile("^(?:silence|block|mute|stop)\\s+(?:all\\s+)?(?:unknown|spam|private|hidden)\\s+(?:callers?|calls|numbers?)$|^(?:turn on\\s+)?(?:caller id and spam|spam (?:call )?(?:protection|filter)|silence unknown callers)$|^(?:unknown|spam)\\s+(?:calls?|numbers?)\\s+(?:ko\\s+)?(?:silent|block|band)\\s+(?:karo|kar do|cheyyi)$");
    private static final Pattern STEPS = Pattern.compile("^(?:how many|how much)\\s+steps(?:\\s+(?:did i (?:walk|take|do)|have i (?:walked|taken|done)|i (?:walked|did)))?(?:\\s+(?:today|so far|so far today))?$|^(?:my\\s+)?(?:steps|step count)(?:\\s+(?:today|so far))?$|^(?:aaj\\s+)?(?:kitne|kitna)\\s+steps?\\s+(?:chala|chali|chale|chal liya|hue|huye)(?:\\s+(?:aaj|main|mein))?$|^(?:ivala|eeroju)?\\s*(?:enni|entha)\\s+steps?\\s+(?:nadichanu|nadicha)$");
    private static final Pattern BACKUP = Pattern.compile("^(?:back ?up|take a backup of|make a backup of)\\s+(?:my\\s+|the\\s+)?(?:phone|mobile|data|photos|contacts|everything)(?:\\s+now)?$|^(?:turn on\\s+|open\\s+)?(?:phone\\s+|google\\s+)?backup(?:\\s+settings)?$|^is my (?:phone|data) backed up$");
    private static final Pattern DOLBY = Pattern.compile(ON + "(?:dolby(?: atmos| audio)?|audio effects|sound effects|equali[sz]er|spatial audio|surround sound)(?:\\s+settings)?$");
    private static final Pattern DISPLAY_OPT = Pattern.compile("^(?:(?:turn|switch)\\s+(?:on|off)\\s+|set\\s+(?:the\\s+)?|change\\s+(?:the\\s+|my\\s+)?|increase\\s+(?:the\\s+)?|use\\s+)?(?:(?:high|higher|smooth|max)\\s+)?(?:refresh rate|120 ?hz|90 ?hz|60 ?hz|smooth display)(?:\\s+(?:to\\s+)?\\d+\\s*(?:hz)?)?$|^(?:change|set)\\s+(?:the\\s+|my\\s+)?(?:screen timeout|screen time out|display timeout)$");
    private static final Pattern RING_VIBE = Pattern.compile("^(?:turn on|turn off|enable|disable|set)\\s+(?:the\\s+)?(?:vibration|vibrate)\\s+(?:for|on|when)\\s+(?:incoming\\s+)?(?:calls?|ringing|ring)$");
    private static final Pattern BEDTIME = Pattern.compile("^(?:set|change|schedule|plan)\\s+(?:a\\s+|my\\s+|the\\s+)?bedtime(?:\\s+(?:schedule|mode|routine|hours))?$|^bedtime\\s+(?:schedule|settings|routine)$|^(?:set up|schedule)\\s+(?:the\\s+)?bedtime mode$");
    private static final Pattern CAST = Pattern.compile("^(?:cast|mirror|project)\\s+(?:my\\s+|the\\s+|this\\s+)?(?:phone\\s+|mobile\\s+)?screen(?:\\s+(?:to|on)\\s+(?:the\\s+|my\\s+)?(?:tv|television|smart tv|laptop|pc|computer))?$|^(?:share|show)\\s+(?:my\\s+|the\\s+|this\\s+)?(?:phone\\s+|mobile\\s+)?screen\\s+(?:to|on)\\s+(?:the\\s+|my\\s+)?(?:tv|television|smart tv|laptop|pc|computer)$|^(?:turn on\\s+|start\\s+|open\\s+)?(?:screen mirroring|screen cast|screencast|smart view|cast)$"
            + "|^connect\\s+(?:my\\s+)?(?:phone\\s+|mobile\\s+)?to\\s+(?:the\\s+|my\\s+)?(?:tv|television|smart tv|laptop|pc|computer)$|^connect\\s+(?:my\\s+)?(?:phone|mobile)\\s+(?:to|with)\\s+(?:the\\s+|my\\s+)?(?:tv|television|laptop|pc|computer)$"
            + "|^(?:turn on\\s+|open\\s+|start\\s+)?(?:ready for|smart connect|moto ready for)$");
    private static final Pattern ACCESS = Pattern.compile(ON + "(?:talkback|talk back|screen reader|magnification|magnifier|colou?r inversion|invert colou?rs|colou?r correction|mono audio|hearing aids?|select to speak|switch access|accessibility(?:\\s+settings)?|high contrast text)$");
    private static final Pattern SMART_LOCK = Pattern.compile(ON + "(?:smart lock|extend unlock|trusted places?|trusted devices?)$");
    private static final Pattern SECURE = Pattern.compile("^(?:is|how)\\s+(?:my\\s+)?(?:phone|mobile|device)\\s+(?:secure|safe|protected|up to date)$|^(?:check|run)\\s+(?:a\\s+)?(?:my\\s+)?(?:phone(?:'s)?\\s+)?security(?:\\s+(?:check|status))?$"
            + "|^(?:phone\\s+)?security (?:check|status)$|^(?:mera\\s+)?(?:phone|mobile)\\s+(?:safe|secure|surakshit)\\s+hai\\s*(?:kya|na)?$|^(?:naa\\s+)?phone\\s+(?:safe|secure)\\s*(?:ga)?\\s+(?:undha|unda|undi)$|^when was (?:my|the) (?:last )?security (?:update|patch)$|^(?:what(?:'s| is) (?:my|the) )?security patch(?: level| date)?$");

    /** {"INFO", "moto14:page", which}, or null. Plain Java (unit-tested). */
    static String[] parse(String t) {
        if (t == null || t.length() > 70) return null;
        String which = t.equals("open battery usage page") ? "batteryuse" : AOD.matcher(t).matches() ? "aod" : ONE_HAND.matcher(t).matches() ? "onehand" : CAPTION.matcher(t).matches() ? "caption"
                : CHARGE.matcher(t).matches() ? "charge" : LONG_SHOT.matcher(t).matches() ? "longshot" : SECURE.matcher(t).matches() ? "secure"
                : SOUND.matcher(t).matches() ? "sound" : NETWORK.matcher(t).matches() ? "network" : SMART_LOCK.matcher(t).matches() ? "smartlock" : CALLS.matcher(t).matches() ? "calls" : BEDTIME.matcher(t).matches() ? "bedtime" : CAST.matcher(t).matches() ? "cast" : ACCESS.matcher(t).matches() ? "access" : STEPS.matcher(t).matches() ? "steps" : BACKUP.matcher(t).matches() ? "backup" : DOLBY.matcher(t).matches() ? "dolby" : DISPLAY_OPT.matcher(t).matches() ? "display" : RING_VIBE.matcher(t).matches() ? "ring" : null;
        java.util.regex.Matcher m = MOTO.matcher(t);
        if (which == null && m.matches()) which = "moto|" + (m.group(1) == null ? "attentive display" : m.group(1).replace("3 finger", "three finger").replace("gaming mode", "game mode").replace("peak display", "peek display")
                .replaceFirst("^chop (?:chop )?for (?:the )?(?:flashlight|torch)$", "chop chop").replaceFirst("^twist (?:to open|for) (?:the )?camera$", "twist for camera")
                .replaceFirst("^moto actions$", "moto gestures").replaceFirst("^navigation gestures$", "gesture navigation").replaceFirst("^flip (?:for|to) .*$", "flip for do not disturb"));
        return which == null ? null : new String[]{"INFO", "moto14:page", which};
    }

    /** Runs "moto14:page" on the main thread. */
    static void run(WakeWordService s, String heard, String which, Runnable done) {
        s.remember(heard, "phone page " + which);
        switch (which) {
            case "longshot": longShot(s, heard, done); return;
            case "sound": open(s, android.provider.Settings.ACTION_SOUND_SETTINGS); s.say("Keyboard and touch sounds are on this Sound page, under Advanced or Other sounds, Boss.", done); return;
            case "network": open(s, android.provider.Settings.ACTION_NETWORK_OPERATOR_SETTINGS); s.say("Boss, 5G, Wi-Fi calling and which SIM is used are on this mobile network page. Apps can't switch them by themselves.", done); return;
            case "smartlock": open(s, android.provider.Settings.ACTION_SECURITY_SETTINGS); s.say("Boss, Smart Lock is in Security, often under More security settings or Extend Unlock. Keep it off if others can reach your phone.", done); return;
            case "backup": open(s, "android.settings.PRIVACY_SETTINGS"); s.say("Boss, backup is in Settings, under System or Google, then Backup. Turn on Backup by Google One there, and tap Back up now. Photos are backed up in Google Photos.", done); return;
            case "steps": {
                for (String pkg : new String[]{"com.google.android.apps.fitness", "com.sec.android.app.shealth", "com.mi.health", "com.huami.watch.hmwatchmanager"}) {
                    Intent f = s.getPackageManager().getLaunchIntentForPackage(pkg);
                    if (f != null) { AppOpener.open(s, f.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); s.say("Boss, your step count is on this page.", done); return; }
                }
                s.say("Boss, I can't count steps myself. Google Fit or your watch's app counts them; install one and ask me again.", done);
                return;
            }
            case "bedtime": {
                Intent w = s.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.wellbeing");
                if (w != null) AppOpener.open(s, w.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); else open(s, android.provider.Settings.ACTION_SETTINGS);
                s.say("Boss, a bedtime schedule is set in Digital Wellbeing, under Bedtime mode. For tonight only, say: turn on bedtime mode.", done);
                return;
            }
            case "cast": {
                Intent rf = s.getPackageManager().getLaunchIntentForPackage("com.motorola.mobiledesktop");
                if (rf != null) { AppOpener.open(s, rf.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); s.say("Boss, Smart Connect is open. Pick your TV or PC there.", done); return; }
                open(s, android.provider.Settings.ACTION_CAST_SETTINGS);
                s.say("Boss, pick your TV here to show your screen on it. The TV needs to be on the same Wi-Fi. In YouTube, the cast button works too.", done);
                return;
            }
            case "dolby": open(s, android.provider.Settings.ACTION_SOUND_SETTINGS); s.say("Boss, Dolby Atmos and the equaliser are on this Sound page, often under Audio effects. Apps can't switch them for you.", done); return;
            case "display": open(s, android.provider.Settings.ACTION_DISPLAY_SETTINGS); s.say("Boss, refresh rate and screen timeout are on this Display page. A higher refresh rate is smoother but uses more battery.", done); return;
            case "ring": open(s, android.provider.Settings.ACTION_SOUND_SETTINGS); s.say("Boss, vibrate for calls is on this Sound page, next to the ringtone.", done); return;
            case "access": open(s, android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS); s.say("Boss, that's on this Accessibility page. Apps can't switch it for you, so tap it there.", done); return;
            case "calls": open(s, android.telecom.TelecomManager.ACTION_SHOW_CALL_SETTINGS); s.say("Boss, unknown and spam calls are handled in your phone app's settings, under Caller ID and spam or Blocked numbers. Switch it on there.", done); return;
            case "secure": s.say(secureWords(screenLock(s), android.os.Build.VERSION.SECURITY_PATCH, android.os.Build.VERSION.RELEASE), done); return;
            default: break;
        }
        if (which.startsWith("moto|")) { String feature = which.substring(5); s.say(motoWords(feature, openMoto(s)), done); return; }
        String action, words;
        switch (which) {
            case "aod": action = android.provider.Settings.ACTION_DISPLAY_SETTINGS; words = "Always-on display is on this Display page, under Lock screen on some phones, Boss. On a Motorola it's Peek display in the Moto app."; break;
            case "onehand": action = android.provider.Settings.ACTION_SETTINGS; words = "One-handed mode is under System, then Gestures, Boss. On a Motorola it's in the Moto app under Gestures."; break;
            case "caption": action = android.provider.Settings.ACTION_CAPTIONING_SETTINGS; words = "Captions are here, Boss. Live Caption also sits under the volume buttons' pop-up on most phones."; break;
            case "batteryuse": action = Intent.ACTION_POWER_USAGE_SUMMARY; words = "The apps using the most battery are under Battery usage on this page, Boss. To make it last, say: turn on battery saver."; break; // {@link Reword14#sure}
            default: action = Intent.ACTION_POWER_USAGE_SUMMARY; words = "Charging options like a charge limit or optimized charging are on this Battery page, Boss."; break;
        }
        Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (i.resolveActivity(s.getPackageManager()) == null) i = new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppOpener.open(s, i);
        s.say(words, done);
    }

    /** A screenshot, then "Capture more" on the preview so the phone scrolls for the rest of the page. Needs Jarvis control. */
    private static void longShot(WakeWordService s, String heard, Runnable done) {
        if (!WhatsAppSender.running()) { s.say(WakeWordService.CONTROL_OFF, done); return; }
        final int myTurn = s.turn;
        s.say("Taking a long screenshot, Boss.", () -> s.main.postDelayed(() -> {
            if (!WhatsAppSender.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)) { s.say("Boss, I couldn't take the screenshot.", done); return; }
            s.main.postDelayed(() -> {
                if (myTurn != s.turn) return;
                String hit = null;
                for (String b : new String[]{"capture more", "scroll", "scrolling screenshot", "long screenshot", "expand", "extended screenshot"}) { hit = WhatsAppSender.tap(b); if (hit != null) break; }
                s.remember(heard, hit == null ? "long screenshot: no capture-more button" : "long screenshot: tapped " + hit);
                s.say(hit == null ? "Boss, I took a normal screenshot. This phone didn't show a Capture more button." : "Pick how far down to keep, then tap Save, Boss.", done);
            }, 1600);
        }, 400));
    }

    /** Opens the Moto app where it's installed, else Settings. True when the Moto app opened. */
    private static boolean openMoto(WakeWordService s) {
        for (String pkg : new String[]{"com.motorola.moto", "com.motorola.actions"}) {
            Intent i = s.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) { AppOpener.open(s, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        }
        open(s, android.provider.Settings.ACTION_SETTINGS);
        return false;
    }

    private static void open(WakeWordService s, String action) {
        Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (i.resolveActivity(s.getPackageManager()) == null) i = new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        AppOpener.open(s, i);
    }

    /** "Boss, Power touch is in the Moto app, under Gestures. Switch it on there." Plain Java (unit-tested). */
    static String motoWords(String feature, boolean motoApp) {
        String name = Character.toUpperCase(feature.charAt(0)) + feature.substring(1);
        String where = feature.matches("attentive display|peek display|edge lighting|.*wake|lift to check.*") ? "Display" : feature.equals("game mode") ? "Play" : "Gestures";
        if (feature.matches("family space|moto secure|moto unplugged|unplugged mode"))
            return "Boss, " + name + (motoApp ? " is in the Moto app. Open it from the list there." : " is a Moto app feature, and the Moto app isn't on this phone, so I opened Settings.");
        if (feature.equals("gesture navigation")) return "Boss, gesture navigation is in Settings, under System, then Gestures, then System navigation.";
        if (motoApp) return "Boss, " + name + " is in the Moto app, under " + where + ". Switch it on there.";
        return "Boss, " + name + " is a phone setting apps can't switch. Look for it in Settings, under " + (where.equals("Play") ? "Games or Gaming" : where.equals("Display") ? "Display" : "System, then Gestures") + ".";
    }

    private static boolean screenLock(WakeWordService s) {
        android.app.KeyguardManager k = (android.app.KeyguardManager) s.getSystemService(android.content.Context.KEYGUARD_SERVICE);
        return k != null && k.isDeviceSecure();
    }

    /** "Boss, your screen lock is on, and the last security update is from November 5, 2026, on Android 14." Plain Java (unit-tested). */
    static String secureWords(boolean lock, String patch, String android) {
        String when = patchDate(patch);
        String old = "";
        if (patch != null && patch.matches("\\d{4}-\\d{2}-\\d{2}")) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            int months = (c.get(java.util.Calendar.YEAR) - Integer.parseInt(patch.substring(0, 4))) * 12 + c.get(java.util.Calendar.MONTH) + 1 - Integer.parseInt(patch.substring(5, 7));
            if (months >= 4) old = " That update is " + months + " months old, so say \"check for updates\" to look for a newer one.";
        }
        return "Boss, your screen lock is " + (lock ? "on" : "off, so anyone who picks up the phone can open it. A PIN or fingerprint is under Security in Settings")
                + (when == null ? "." : (lock ? ", and the" : ". The") + " last security update is from " + when + (android == null ? "." : ", on Android " + android + ".")) + old;
    }

    static String patchDate(String patch) {
        if (patch == null || !patch.matches("\\d{4}-\\d{2}-\\d{2}")) return null;
        String[] m = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
        return m[Integer.parseInt(patch.substring(5, 7)) - 1] + " " + Integer.parseInt(patch.substring(8)) + ", " + patch.substring(0, 4);
    }
}
