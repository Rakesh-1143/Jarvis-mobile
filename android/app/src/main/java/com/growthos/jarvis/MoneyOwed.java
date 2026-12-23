package com.growthos.jarvis;

import android.content.Context;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Loans between friends (udhaar / appu), as notes only: "I lent Ravi 500", "I owe Priya 200", "Ravi paid me back 200",
 * "who owes me money", "how much does Ravi owe me". Jarvis never pays or asks anyone for money. Kept on the phone.
 * Parsing, sums and wording are plain Java (unit-tested); only {@link #answer} touches Android.
 */
final class MoneyOwed {
    private MoneyOwed() { }

    static final String FILE = "loans.json";
    static final int MAX = 1000;
    private static final double MAX_AMOUNT = 10_000_000;

    private static final String AMT = "(?:rs\\.?\\s*|rupees\\s+|₹\\s*)?(\\d[\\d,]*(?:\\.\\d+)?(?:\\s*(?:k|hundred|thousand|hazaar|hazar|lakhs?|lacs?))?)(?:\\s*(?:rupees|rupaye|rupay|rupayalu|rupiya|rs|bucks))?";
    private static final String WHO = "((?:my )?(?!(?:i|me|you|he|she|it|they|we|him|her|them|us|who|someone|somebody|nobody|everyone|this|that|the|a|an|my|back|money|kisne|kisi|maine|mainne|mujhe|nenu|evaru)\\b)[a-z][a-z.]*(?: (?!(?:back|a|the|some|my|money|to|from|for|and|ne|ko|se|ki|ka)\\b)[a-z][a-z.]*)?)";
    private static final String LOAN = "(?:udhaar|udhar|udhaari|karz|karza|loan|appu)";
    private static final String BACK_HI = "(?:wapas|vapas|wapis|vapis|lauta|lota)";

    /** Money they now owe me more of. Group pairs are {who, amount} or {amount, who}. */
    private static final Pattern LENT = Pattern.compile("^i(?: have|'ve)?(?: just)? (?:lent|loaned|lend) " + WHO + " " + AMT + "$"
            + "|^i(?: have|'ve)?(?: just)? (?:lent|loaned|lend) " + AMT + " to " + WHO + "$"
            + "|^i(?: have|'ve)?(?: just)? (?:gave|given) " + WHO + " " + AMT + " (?:as (?:a )?|on )" + "(?:loan|credit|udhaar|udhar)$"
            + "|^i(?: have|'ve)?(?: just)? (?:gave|given) " + AMT + " to " + WHO + " (?:as (?:a )?|on )(?:loan|credit|udhaar|udhar)$"
            + "|^" + WHO + " (?:now )?owes? me " + AMT + "$|^" + WHO + " (?:has )?borrowed " + AMT + " from me$"
            + "|^(?:maine |mainne )?" + WHO + " ko " + AMT + " (?:ka )?" + LOAN + " (?:diya|diye|de diya|de diye|diya hai|diye hain)$"
            + "|^(?:nenu )?" + WHO + "(?: ki| ku|ki|ku) " + AMT + " " + LOAN + " (?:ichanu|ichaanu|icchanu|icchaanu|ichenu|ichchanu|ichchaanu)$");
    /** Money I now owe more of. */
    private static final Pattern BORROWED = Pattern.compile("^i (?:now )?owe " + WHO + " " + AMT + "$|^i owe " + AMT + " to " + WHO + "$"
            + "|^i(?: have|'ve)?(?: just)? borrowed " + AMT + " from " + WHO + "$|^" + WHO + " (?:has )?(?:lent|loaned) me " + AMT + "$"
            + "|^(?:maine |mainne )?" + WHO + " se " + AMT + " (?:ka )?" + LOAN + " (?:liya|liye|le liya|le liye|liya hai|liye hain)$"
            + "|^(?:nenu )?" + WHO + " (?:daggara|deggara|dagara) " + AMT + " " + LOAN + " (?:teesukunnanu|tisukunnanu|teeskunnanu|tiskunnanu)$");
    /** They gave some or all of it back. */
    private static final Pattern THEY_PAID = Pattern.compile("^" + WHO + " (?:has )?(?:paid|gave|given) me back(?: " + AMT + ")?$|^" + WHO + " (?:has )?(?:paid|gave) back(?: (?:my|the) (?:money|loan)| " + AMT + ")?$"
            + "|^" + WHO + " (?:has )?returned (?:my |the )?(?:money|loan|" + AMT + ")(?: to me)?$|^" + WHO + " ne " + AMT + " " + BACK_HI + " (?:kiya|kiye|kie|kar diya|kar diye|diya|diye|de diya|de diye)$"
            + "|^" + WHO + " ne (?:paise|paisa|udhaar|udhar) " + BACK_HI + " (?:kiya|kiye|kie|kar diya|kar diye|diya|diye|de diya|de diye)$"
            + "|^" + WHO + " (?:" + AMT + "|dabbulu|appu) (?:tirigi|thirigi|venakki) (?:ichadu|ichindi|ichaadu|icharu|ichesadu|ichesindi)$");
    /** I gave some or all of it back. */
    private static final Pattern I_PAID = Pattern.compile("^i(?: have|'ve)?(?: just)? (?:paid|gave|given) " + WHO + " back(?: " + AMT + ")?$|^i(?: have|'ve)?(?: just)? (?:paid|gave) back " + WHO + "(?: " + AMT + ")?$"
            + "|^i(?: have|'ve)?(?: just)? (?:returned|paid back|gave back) " + AMT + " to " + WHO + "$|^i(?: have|'ve)?(?: just)? returned " + WHO + "'s (?:money|loan)$"
            + "|^maine " + WHO + " ko " + AMT + " " + BACK_HI + " (?:kiya|kiye|kie|kar diya|kar diye|diya|diye|de diya|de diye)$");
    private static final Pattern CLEAR = Pattern.compile("^(?:clear|settle|close|delete|remove) " + WHO + "'s (?:loan|loans|debt|udhaar|udhar|appu|dues)$|^" + WHO + " ka (?:udhaar|udhar|karza) (?:clear|khatam|saaf) (?:karo|kar do|kardo)$|^settle up with " + WHO + "$");
    private static final Pattern UNDO = Pattern.compile("^(?:delete|remove|undo|cancel) (?:the |my )?last (?:loan|loan note|udhaar|udhar|debt)(?: entry| note)?$");
    private static final Pattern THEY_OWE = Pattern.compile("^who (?:all )?(?:owes?|has to pay|has to give) me(?: (?:money|any money|back))?$|^(?:how much|how much money) (?:am i owed|do people owe me|does everyone owe me)$"
            + "|^(?:kis kis|kisne|kis kisne|kaun kaun) (?:ne )?(?:mujhse |mujh se )?(?:udhaar|udhar) (?:liya|le rakha) (?:hai|he)$|^(?:naaku|naku) (?:evaru|evarevaru) (?:appu|dabbulu) (?:unnaru|ivvali|ivvaali)$|^evaru (?:naaku|naku) (?:appu|dabbulu) (?:unnaru|ivvali|ivvaali)$");
    private static final Pattern I_OWE = Pattern.compile("^who(?:m)? (?:all )?do i owe(?: money(?: to)?| to)?$|^(?:how much|how much money) do i owe(?: (?:in total|people|everyone))?$|^(?:kis kis|kisko|kis) (?:ko )?(?:mujhe )?(?:udhaar|udhar|paise) (?:dena|wapas karna|dene) (?:hai|hain)$"
            + "|^(?:nenu )?evariki (?:appu|dabbulu) (?:unnanu|ivvali|ivvaali)$");
    private static final Pattern ALL = Pattern.compile("^(?:show|read|tell me|list|check|what are|what's)(?: me)?(?: all)? (?:my|the) (?:loans|loan notes|udhaar|udhar|debts|udhaar list|udhar list|loan list)$|^(?:mera|meri|mere) (?:udhaar|udhar)(?: kitna hai| batao| dikhao| list)?$");
    private static final Pattern ONE = Pattern.compile("^how much (?:money )?does " + WHO + " owe me(?: now)?$|^how much (?:money )?do i owe " + WHO + "(?: now)?$|^does " + WHO + " owe me(?: any| any money| money| anything)?$|^do i owe " + WHO + "(?: any| any money| money| anything)?$"
            + "|^" + WHO + " ka (?:udhaar|udhar) kitna (?:hai|he|baki hai|baaki hai)$|^" + WHO + " (?:appu|udhaar) entha(?: undi)?$");
    /** One quick look, so other sentences skip the rules above. */
    private static final Pattern MAYBE = Pattern.compile("lent|lend|loan|\\bow(?:e|es|ed)\\b|borrowed|paid|gave|given|return|udha|karz|appu|back|settle|debt|wapas|vapas|wapis|vapis|lauta|tirigi|thirigi|venakki|dues|pay me|dabbulu|paise");

    static String[] parse(String t) {
        if (!MAYBE.matcher(t).find()) return null;
        String[] r;
        if ((r = entry(LENT, t, "lent")) != null || (r = entry(BORROWED, t, "borrowed")) != null) return r;
        if (UNDO.matcher(t).matches()) return LifeLog.info("owed|undo||");
        if ((r = entry(THEY_PAID, t, "theypaid")) != null || (r = entry(I_PAID, t, "ipaid")) != null) return r;
        if (THEY_OWE.matcher(t).matches()) return LifeLog.info("owed|theyowe||");
        if (I_OWE.matcher(t).matches()) return LifeLog.info("owed|iowe||");
        if (ALL.matcher(t).matches()) return LifeLog.info("owed|all||");
        if ((r = entry(CLEAR, t, "clear")) != null) return r;
        return entry(ONE, t, "one");
    }

    /** "owed|kind|who|amount" from a rule whose groups are one name and at most one amount, in either order. */
    private static String[] entry(Pattern p, String t, String kind) {
        Matcher m = p.matcher(t);
        if (!m.matches()) return null;
        String who = "", amount = "";
        for (int g = 1; g <= m.groupCount(); g++) {
            String x = m.group(g);
            if (x == null) continue;
            if (Character.isDigit(x.charAt(0))) amount = x; else who = x.trim();
        }
        if (who.isEmpty()) return null;
        if (!amount.isEmpty()) {
            double v = amount(amount);
            if (v <= 0 || v > MAX_AMOUNT) return null;
            amount = String.valueOf(v);
        }
        return LifeLog.info("owed|" + kind + "|" + who + "|" + amount);
    }

    /** "1,500" → 1500, "2 thousand" / "2k" → 2000, "1.5 lakh" → 150000. */
    static double amount(String s) {
        Matcher m = Pattern.compile("([\\d,.]+)\\s*([a-z]*)").matcher(s.trim());
        if (!m.matches()) return 0;
        String scale = m.group(2);
        double k = scale.isEmpty() ? 1 : scale.equals("hundred") ? 100 : scale.startsWith("la") ? 100_000 : 1000;
        return Math.round(Double.parseDouble(m.group(1).replace(",", "")) * k * 100) / 100.0;
    }

    /** The same person said two ways ("my brother" / "brother") is one person. */
    private static String key(String who) { return who.startsWith("my ") ? who.substring(3) : who; }

    /** Each person's balance: above zero they owe me, below zero I owe them. Settled people are left out. */
    static Map<String, Double> balances(JSONArray a) throws JSONException {
        Map<String, Double> by = new LinkedHashMap<>();
        for (int i = 0; i < a.length(); i++) by.merge(a.getJSONObject(i).getString("who"), a.getJSONObject(i).getDouble("amount"), Double::sum);
        by.values().removeIf(v -> Math.abs(v) < 0.005);
        return by;
    }

    private static double balance(JSONArray a, String who) throws JSONException {
        Double v = balances(a).get(who);
        return v == null ? 0 : v;
    }

    private static String shown(JSONArray a, String who) throws JSONException {
        for (int i = a.length() - 1; i >= 0; i--) if (a.getJSONObject(i).getString("who").equals(who)) return a.getJSONObject(i).optString("said", who);
        return who;
    }

    private static String state(String name, double v) {
        if (Math.abs(v) < 0.005) return "You and " + name + " are settled.";
        return v > 0 ? LifeLog.cap(name) + " owes you " + Expenses.money(v) + " rupees." : "You owe " + name + " " + Expenses.money(-v) + " rupees.";
    }

    /** Applies one job to the list (changed in place) and gives the words to say. Plain Java, unit-tested. */
    static String apply(JSONArray a, String payload, long now) throws JSONException {
        String[] p = payload.split("\\|", -1);
        String kind = p[0], who = key(p[1]);
        double amount = p[2].isEmpty() ? 0 : Double.parseDouble(p[2]);
        switch (kind) {
            case "theyowe": return list(a, 1, "Boss, nobody owes you money in my notes.");
            case "iowe": return list(a, -1, "Boss, you don't owe anyone in my notes.");
            case "all": return list(a, 0, "Boss, there are no open loans in my notes. Say: I lent Ravi 500.");
            case "undo": {
                if (a.length() == 0) return "Boss, there are no loan notes to delete.";
                JSONObject last = a.getJSONObject(a.length() - 1);
                a.remove(a.length() - 1);
                String n = LifeLog.name(last.optString("said", last.getString("who")));
                return "Deleted the last loan note, Boss. " + state(n, balance(a, last.getString("who")));
            }
            default:
        }
        double had = balance(a, who);
        String name = LifeLog.name(kind.equals("lent") || kind.equals("borrowed") || had == 0 ? p[1] : shown(a, who));
        if (kind.equals("one")) return had == 0 ? "Boss, there's nothing open between you and " + name + " in my notes." : "Boss, " + lower(state(name, had));
        if (kind.equals("clear")) {
            if (had == 0) return "Boss, there's nothing open between you and " + name + " in my notes.";
            add(a, who, p[1], -had, now);
            return "Done Boss. " + state(name, 0);
        }
        if (kind.equals("theypaid") || kind.equals("ipaid")) {
            boolean they = kind.equals("theypaid");
            if (they ? had <= 0 : had >= 0) return they ? "Boss, " + name + " didn't owe you anything in my notes, so I changed nothing."
                    : "Boss, you didn't owe " + name + " anything in my notes, so I changed nothing.";
            double paid = amount == 0 ? Math.abs(had) : amount;
            add(a, who, p[1], they ? -paid : paid, now);
        } else add(a, who, p[1], kind.equals("lent") ? amount : -amount, now);
        double v = balance(a, who);
        return "Noted, Boss. " + state(name, v) + (had != 0 && (kind.equals("lent") || kind.equals("borrowed")) && Math.abs(v) >= 0.005 ? " That's the total with your earlier notes." : "");
    }

    /** "Ravi owes …" keeps its capital after "Boss, "; "You owe …" and "Your brother owes …" don't. */
    private static String lower(String s) { return s.startsWith("You") ? "y" + s.substring(1) : s; }

    private static void add(JSONArray a, String who, String said, double amount, long now) throws JSONException {
        a.put(new JSONObject().put("at", now).put("who", who).put("said", said).put("amount", amount));
    }

    /** side 1: who owes me; -1: whom I owe; 0: both. */
    private static String list(JSONArray a, int side, String none) throws JSONException {
        StringBuilder b = new StringBuilder();
        int n = 0;
        double total = 0;
        for (Map.Entry<String, Double> e : balances(a).entrySet()) {
            if (side != 0 && Math.signum(e.getValue()) != side) continue;
            n++;
            total += Math.abs(e.getValue());
            if (n <= 8) b.append(" ").append(state(LifeLog.name(shown(a, e.getKey())), e.getValue()));
        }
        if (n == 0) return none;
        if (n > 8) b.append(" And ").append(n - 8).append(" more.");
        if (side != 0 && n > 1) b.append(" That's ").append(Expenses.money(total)).append(" rupees in all.");
        return "Boss, " + lower(b.substring(1));
    }

    /** Settled people's oldest notes go first when the file is long; an open loan is never dropped. */
    static void trim(JSONArray a) throws JSONException {
        Map<String, Double> open = balances(a);
        for (int i = 0; i < a.length() && a.length() > MAX; ) {
            String who = a.getJSONObject(i).getString("who");
            if (open.containsKey(who)) { i++; continue; }
            for (int j = a.length() - 1; j >= i; j--) if (a.getJSONObject(j).getString("who").equals(who)) a.remove(j);
        }
    }

    static synchronized String answer(Context c, String payload, long now) throws IOException, JSONException {
        JSONArray a = LifeLog.load(c, FILE);
        int before = a.length();
        String words = apply(a, payload, now);
        if (a.length() != before) { trim(a); LifeLog.save(c, FILE, a); }
        return words;
    }
}
