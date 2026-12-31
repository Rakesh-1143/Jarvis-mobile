package com.growthos.jarvis;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Telugu and Hindi numbers said as words: "nuta iravai aidu" is 125, "aidu vandalu" 500, "ek sau pachaas" 150, "yabhai" 50,
 * for the sentences that need a number: "వాల్యూమ్ యాభై చెయ్యి", "నూట ఇరవై ఐదు ఇంటు నాలుగు ఎంత", "petrol ki aidu vandalu kharchu
 * ayindi". Small numbers that mean something else alone ("do", "oka", "edu") are only read next to a bigger one or in a sum.
 * Plain Java (NumberWordsTest).
 */
final class NumberWords {
    private NumberWords() { }

    private static final Map<String, Integer> UNITS = new HashMap<>(), TENS = new HashMap<>(), TIMES = new HashMap<>();
    private static void put(Map<String, Integer> m, int from, int step, String words) { int n = from; for (String same : words.split(" ")) { for (String w : same.split("\\|")) m.put(w, n); n += step; } }
    static {
        put(UNITS, 1, 1, "okati|oka rendu moodu|mudu naalugu|nalugu aidu|ayidu aaru|aru edu|yedu enimidi|yenimidi tommidi|thommidi");
        put(TENS, 10, 1, "padi padakondu|padkondu pannendu padamoodu|padamudu padnalugu|padnaalugu|padhnalugu padihenu|padihaenu padaharu|padahaaru padihedu|padihaedu paddenimidi|padhenimidi pantommidi|panthommidi|pandommidi");
        put(TENS, 20, 10, "iravai|iravay|irvai|iruvai muppai|muppay|muppayi nalabhai|nalabai|nalbhai yabhai|yaabhai|yabai|yaabai aravai|aravay debbhai|debbai|dabbai|debbay enabhai|enabai|yenabhai|enabay tombhai|tombai|thombhai|thombai");
        put(UNITS, 1, 1, "ek do teen chaar|char paanch|panch chhe|che|chhah|cheh saat aath nau");
        put(TENS, 10, 1, "das gyaarah|gyarah baarah|barah terah chaudah pandrah solah satrah atharah|athaarah unnis|unnees bees ikkis|ikkees baees|bais teis|teyis chaubis|chaubees pachis|pachees|pachchis chhabbis|chabbis sattais|sattaees atthais|atthaees|athais untis|untees "
                + "tees ikattis|iktis battis taintis|tentis chauntis paintis|pentis chhattis|chattis saintis adtis untalis|untaalis chalis|chaalis|chalees iktalis|iktaalis bayalis|byalis taintalis chauvalis paintalis|pentalis|paintaalis chhiyalis saintalis adtalis unchas "
                + "pachas|pachaas|pachhas ikyavan bavan tirpan chauvan pachpan chhappan sattavan atthavan unsath sath iksath basath tirsath chausath painsath chhiyasath sadsath adsath unhattar sattar ikhattar bahattar tihattar chauhattar pachhattar|pachattar|pichhattar "
                + "chhihattar satattar athattar unasi assi ikyasi bayasi tirasi chaurasi pachasi chhiyasi sattasi atthasi navasi nabbe|navve|nabbey ikyanve banve tiranve chauranve pachanve chhiyanve sattanve atthanve ninyanve");
        put(TIMES, 100, 0, "vandala|vandalu|vanda|nuru|nooru|nuta|noota sau"); put(TIMES, 1000, 0, "velu|vela|veyyi|veyi hazaar|hazar|hajar|hajaar|hazaaron"); put(TIMES, 100000, 0, "laksha|lakshalu|lakshala lakh|laakh"); put(TIMES, 10000000, 0, "koti|kotlu|kotla crore|karod|karor");
    }
    /** Everyday words that are no number alone. */
    private static final Set<String> WORDS_TOO = Set.of("do", "oka", "okati", "ek", "teen", "char", "chaar", "che", "chhe", "cheh", "nau", "sath", "aru", "aaru", "edu", "yedu", "das", "saat", "aath", "aidu", "rendu", "moodu", "mudu", "padi", "terah", "solah", "bais", "bavan", "nuru", "sau", "veyyi", "veyi", "paanch", "panch", "nalugu", "naalugu");
    private static final Pattern SUM = Pattern.compile("\\b(?:into|intu|times|guna|gunaa|gunita|plus|minus|divided|bhaag|percent|per cent|shatam|shaatam|pratishat|kitna hota|kitne hote|square root|hecchinchi|kalipite|teesiveste|teeseste|kudite)\\b");
    /** "aidu velalo padi shatam", "vandalo iravai". */
    private static final Pattern JOINED = Pattern.compile("\\b(vela|velu|vandala|vandalu|vanda|lakshala|laksha)(lo|ki|ku)\\b");
    /** What a sentence may be when a number in it was a word. */
    static final Set<VoiceCommand.Type> USES = EnumSet.of(VoiceCommand.Type.VOLUME_SET, VoiceCommand.Type.BRIGHTNESS, VoiceCommand.Type.CALCULATE, VoiceCommand.Type.EXPENSE_ADD, VoiceCommand.Type.TIMER, VoiceCommand.Type.STREAM_VOLUME, VoiceCommand.Type.CONVERT, VoiceCommand.Type.SCREEN_TIMEOUT, VoiceCommand.Type.BATTERY_ALERT, VoiceCommand.Type.MONEY, VoiceCommand.Type.INFO);

    /** The sentence with its numbers as digits, or null when it has none in words. t: small Latin letters. */
    static String digits(String t) {
        String[] w = JOINED.matcher(t).replaceAll("$1 $2").split(" ");
        boolean sum = SUM.matcher(t).find(), changed = false;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < w.length; ) {
            long[] n = number(w, i);
            int used = (int) n[1];
            if (used == 0 || used == 1 && (w[i].matches("\\d+") || !sum && WORDS_TOO.contains(w[i]))) { out.append(' ').append(w[i++]); continue; }
            out.append(' ').append(n[0]);
            i += used;
            changed = true;
        }
        return changed ? out.substring(1).replaceAll("\\b(\\d+) (?:pratishat|shaa?tam)\\b(?! (?:kitna|kitni|entha|enta|of)\\b)", "$1 percent") : null;
    }

    /** {number, words used} at i: "aidu velu rendu vandala iravai" is 5220. */
    private static long[] number(String[] w, int i) {
        long total = 0, part = 0;
        int start = i;
        boolean unit = false, ten = false;
        for (; i < w.length; i++) {
            Integer x = TIMES.get(w[i]), u = UNITS.get(w[i]), d = TENS.get(w[i]);
            if (x != null) {
                long by = part == 0 ? 1 : part;
                if (i > start && part == 0 && total == 0) break;
                if (x == 100) part = by * 100; else { total += by * x; part = 0; }
                unit = ten = false;
            } else if (d != null && !ten && !unit) { part += d; ten = true; if (d < 20 || d % 10 != 0) unit = true; }
            else if (u != null && !unit) { part += u; unit = true; }
            else if (w[i].matches("\\d{1,3}") && !unit && !ten) { part += Integer.parseInt(w[i]); unit = ten = true; } // "ek sau 25", "5 velu"
            else break;
        }
        return new long[]{total + part, i - start};
    }
}
