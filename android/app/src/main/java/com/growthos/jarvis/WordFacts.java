package com.growthos.jarvis;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Words: "opposite of hot", "another word for happy", "past tense of go", "plural of mouse". Works at once and with no
 * internet. A word that isn't in the lists gives null, so nothing is made up. Plain Java (WordFactsTest).
 */
final class WordFacts {
    private WordFacts() { }

    /** a:b both ways; a>b only that way, and it wins over a pair. */
    private static final String OPPOSITES = "light>dark, and for weight heavy,right>wrong, and for a side left,old>new, and for people young,short>long, and for people tall,hard>soft, and for a task easy,present>absent, and for time past,"
            + "single>married, and for a thing double,thin>thick, and for people fat,sweet>bitter or sour,little>big,save>spend,find>lose,lose>win or find,clear>unclear, and for the sky cloudy,top>bottom,cool>warm,smart>stupid,"
            + "hot:cold,up:down,in:out,on:off,big:small,large:small,huge:tiny,tall:short,long:short,high:low,fast:slow,quick:slow,early:late,good:bad,happy:sad,rich:poor,strong:weak,young:old,new:old,day:night,dark:light,black:white,open:closed,"
            + "close:open,full:empty,soft:hard,easy:difficult,heavy:light,thick:thin,fat:thin,wide:narrow,broad:narrow,deep:shallow,near:far,clean:dirty,dry:wet,love:hate,friend:enemy,win:lose,winner:loser,victory:defeat,success:failure,succeed:fail,"
            + "pass:fail,true:false,truth:lie,wrong:right,correct:incorrect,same:different,begin:end,beginning:end,start:stop,first:last,front:back,top:bottom,left:right,inside:outside,inner:outer,interior:exterior,internal:external,before:after,above:below,"
            + "over:under,upper:lower,upstairs:downstairs,buy:sell,buyer:seller,give:take,push:pull,come:go,arrive:leave,arrival:departure,enter:exit,entrance:exit,sit:stand,laugh:cry,smile:frown,live:die,life:death,birth:death,alive:dead,remember:forget,ask:answer,"
            + "question:answer,teach:learn,teacher:student,boy:girl,man:woman,male:female,husband:wife,king:queen,prince:princess,brother:sister,father:mother,son:daughter,uncle:aunt,nephew:niece,actor:actress,hero:villain,guest:host,leader:follower,lead:follow,"
            + "parent:child,adult:child,master:servant,senior:junior,major:minor,majority:minority,maximum:minimum,most:least,more:less,many:few,plus:minus,add:subtract,multiply:divide,increase:decrease,odd:even,positive:negative,plural:singular,whole:part,"
            + "north:south,east:west,sunrise:sunset,morning:evening,summer:winter,sunny:cloudy,tomorrow:yesterday,past:future,ancient:modern,always:never,often:rarely,everything:nothing,everybody:nobody,everyone:nobody,here:there,yes:no,with:without,together:apart,"
            + "accept:reject,admit:deny,agree:disagree,allow:forbid,permit:prohibit,appear:disappear,attack:defend,attract:repel,borrow:lend,build:destroy,create:destroy,connect:disconnect,encourage:discourage,expand:contract,export:import,float:sink,"
            + "forward:backward,freeze:melt,gain:loss,profit:loss,income:expense,earn:spend,hide:show,hit:miss,include:exclude,join:separate,like:dislike,obey:disobey,praise:criticise,rise:fall,ascend:descend,send:receive,understand:misunderstand,"
            + "move:stay,continue:stop,wake:sleep,asleep:awake,absent:present,active:passive,angry:calm,artificial:natural,beautiful:ugly,pretty:ugly,handsome:ugly,best:worst,better:worse,bitter:sweet,sour:sweet,bold:timid,brave:cowardly,bright:dull,careful:careless,cheap:expensive,"
            + "cheerful:gloomy,clever:stupid,intelligent:stupid,comfortable:uncomfortable,common:rare,complete:incomplete,simple:complicated,cruel:kind,gentle:rough,dangerous:safe,danger:safety,familiar:strange,famous:unknown,known:unknown,fertile:barren,"
            + "foolish:wise,wisdom:foolishness,free:busy,freedom:slavery,fresh:stale,funny:serious,generous:selfish,genuine:fake,real:fake,giant:dwarf,grateful:ungrateful,guilty:innocent,happiness:sadness,joy:sorrow,harmful:harmless,healthy:sick,health:illness,heaven:hell,"
            + "honest:dishonest,hope:despair,horizontal:vertical,humble:proud,hungry:full,important:unimportant,interesting:boring,justice:injustice,fair:unfair,knowledge:ignorance,lazy:hardworking,legal:illegal,liquid:solid,literate:illiterate,"
            + "loose:tight,loud:quiet,noisy:silent,noise:silence,loyal:disloyal,lucky:unlucky,mature:immature,optimist:pessimist,optimistic:pessimistic,patient:impatient,peace:war,perfect:imperfect,permanent:temporary,pleasant:unpleasant,polite:rude,"
            + "popular:unpopular,possible:impossible,poverty:wealth,private:public,problem:solution,pure:impure,raw:cooked,ripe:unripe,rough:smooth,satisfied:dissatisfied,sharp:blunt,strength:weakness,strict:lenient,superior:inferior,supply:demand,"
            + "sure:unsure,tragedy:comedy,useful:useless,vacant:occupied,valuable:worthless,village:city,visible:invisible,voluntary:compulsory,wild:tame,ability:inability,advantage:disadvantage,courage:fear,ignorant:aware,narrow:wide,weak:strong,poor:rich,slow:fast,small:big";

    private static final String SAME = "happy:glad, cheerful, joyful|sad:unhappy, gloomy, sorrowful|big:large, huge, great|large:big, huge, vast|small:little, tiny, minor|little:small, tiny|good:fine, excellent, nice|bad:poor, awful, terrible|beautiful:lovely, pretty, gorgeous|pretty:beautiful, lovely, attractive"
            + "|ugly:unattractive, hideous|fast:quick, rapid, swift|quick:fast, rapid, swift|quickly:rapidly, swiftly, fast|slow:sluggish, unhurried|smart:clever, bright, intelligent|clever:smart, bright, intelligent|intelligent:clever, smart, bright|stupid:foolish, silly, dull|foolish:silly, unwise|wise:sensible, prudent"
            + "|important:significant, vital, essential|necessary:essential, needed, required|easy:simple, effortless|simple:easy, plain|difficult:hard, tough, challenging|hard:difficult, tough, firm|strong:powerful, sturdy, tough|weak:feeble, frail|brave:courageous, bold, fearless|afraid:scared, frightened, fearful|scared:afraid, frightened"
            + "|angry:furious, annoyed, cross|calm:peaceful, quiet, relaxed|quiet:silent, calm, still|loud:noisy, booming|rich:wealthy, prosperous|poor:needy, penniless|old:aged, ancient, elderly|new:fresh, modern, recent|young:youthful, juvenile|begin:start, commence|start:begin, commence, launch|end:finish, conclude, stop|finish:complete, end, conclude"
            + "|stop:halt, cease, quit|help:assist, aid, support|show:display, reveal, present|hide:conceal, cover|buy:purchase, acquire|sell:trade, vend|get:obtain, receive, gain|give:offer, provide, hand over|make:create, build, produce|build:construct, make, put up|break:smash, shatter, fracture|destroy:ruin, wreck, demolish"
            + "|think:believe, consider, reflect|understand:grasp, comprehend|say:speak, state, tell|speak:talk, say, converse|talk:speak, chat, converse|tell:inform, say, relate|ask:inquire, request, question|answer:reply, response|look:glance, gaze, see|see:notice, observe, spot|walk:stroll, stride, march|run:sprint, dash, race|jump:leap, hop, spring"
            + "|cry:weep, sob|laugh:giggle, chuckle|love:adore, cherish, affection|hate:detest, loathe, despise|like:enjoy, be fond of|want:wish, desire, long for|need:require, want|work:labour, task, job|job:work, occupation, profession|money:cash, funds|house:home, residence, dwelling|home:house, residence|road:street, way, path"
            + "|child:kid, youngster|friend:companion, pal, mate|enemy:foe, rival, opponent|king:ruler, monarch|teacher:instructor, educator, tutor|doctor:physician|student:pupil, learner|food:meal, nourishment|clean:tidy, spotless, pure|dirty:filthy, unclean, messy|hot:boiling, burning, warm|cold:chilly, cool, freezing|wet:damp, soaked, moist|dry:arid, parched"
            + "|empty:vacant, bare|full:packed, filled, complete|safe:secure, protected|dangerous:risky, unsafe, hazardous|danger:risk, threat, peril|true:correct, real, genuine|false:untrue, wrong, fake|right:correct, proper, true|wrong:incorrect, mistaken, false|correct:right, accurate, true|mistake:error, fault, slip|problem:difficulty, trouble, issue"
            + "|idea:thought, notion, plan|plan:scheme, design, idea|way:method, path, manner|method:way, technique, process|famous:well known, renowned, celebrated|great:excellent, wonderful, grand|wonderful:marvellous, amazing, superb|amazing:astonishing, wonderful, incredible|excellent:outstanding, superb|nice:pleasant, lovely, kind"
            + "|interesting:fascinating, engaging|boring:dull, tedious, tiresome|funny:amusing, comical, humorous|strange:odd, unusual, weird|special:exceptional, particular, unique|different:unlike, distinct, various|same:identical, alike, equal|kind:gentle, caring, considerate|cruel:brutal, heartless, harsh|polite:courteous, respectful, well mannered"
            + "|rude:impolite, disrespectful|honest:truthful, sincere, upright|lazy:idle, inactive|tired:exhausted, weary, worn out|busy:occupied, engaged|ill:sick, unwell|sick:ill, unwell|healthy:fit, well|careful:cautious, attentive|many:numerous, several, countless|enough:sufficient, adequate|often:frequently, regularly|always:forever, constantly"
            + "|sometimes:occasionally, now and then|very:extremely, highly, really|also:too, as well, besides|but:however, yet, still|because:since, as|however:but, yet, nevertheless|therefore:so, thus, hence|happen:occur, take place|change:alter, modify, adjust|choose:pick, select|allow:permit, let|prevent:stop, avoid, block|improve:better, enhance, upgrade"
            + "|increase:grow, rise, expand|decrease:reduce, lessen, shrink|reduce:lower, cut, decrease|receive:get, accept, obtain|use:utilise, employ, apply|try:attempt, strive|win:succeed, triumph|trust:believe, rely on|respect:honour, admire, regard|success:triumph, victory, achievement|failure:defeat, collapse|courage:bravery, boldness, valour"
            + "|power:strength, energy, might|strength:power, force, might|peace:calm, harmony|war:battle, conflict|fight:battle, struggle, clash|journey:trip, voyage, travel|trip:journey, tour, outing|story:tale, account, narrative|gift:present, offering|rest:relax, pause, break|sleep:slumber, doze, nap|delicious:tasty, yummy, mouth-watering|tasty:delicious, yummy"
            + "|proud:arrogant, satisfied|shy:timid, bashful|generous:kind, giving, unselfish|huge:enormous, giant, massive|tiny:minute, very small|modern:contemporary, current, new|ancient:very old, antique|sure:certain, positive, confident|confident:sure, certain, assured|surprised:astonished, amazed|worried:anxious, concerned, uneasy|lucky:fortunate|perfect:flawless, ideal";

    private static final String VERBS = "be was or were been|beat beat beaten|become became become|begin began begun|bend bent bent|bite bit bitten|bleed bled bled|blow blew blown|break broke broken|bring brought brought|build built built|burn burnt burnt|burst burst burst|buy bought bought|catch caught caught|choose chose chosen|come came come|cost cost cost|creep crept crept"
            + "|cut cut cut|deal dealt dealt|dig dug dug|do did done|draw drew drawn|dream dreamt dreamt|drink drank drunk|drive drove driven|eat ate eaten|fall fell fallen|feed fed fed|feel felt felt|fight fought fought|find found found|flee fled fled|fly flew flown|forbid forbade forbidden|forget forgot forgotten|forgive forgave forgiven|freeze froze frozen|get got got"
            + "|give gave given|go went gone|grind ground ground|grow grew grown|hang hung hung|have had had|hear heard heard|hide hid hidden|hit hit hit|hold held held|hurt hurt hurt|keep kept kept|kneel knelt knelt|know knew known|lay laid laid|lead led led|learn learnt learnt|leave left left|lend lent lent|let let let|lie lay lain|light lit lit|lose lost lost|make made made"
            + "|mean meant meant|meet met met|pay paid paid|put put put|read read read|ride rode ridden|ring rang rung|rise rose risen|run ran run|say said said|see saw seen|seek sought sought|sell sold sold|send sent sent|set set set|sew sewed sewn|shake shook shaken|shine shone shone|shoot shot shot|show showed shown|shrink shrank shrunk|shut shut shut|sing sang sung|sink sank sunk"
            + "|sit sat sat|sleep slept slept|slide slid slid|smell smelt smelt|speak spoke spoken|spend spent spent|spin spun spun|spit spat spat|split split split|spread spread spread|spring sprang sprung|stand stood stood|steal stole stolen|stick stuck stuck|sting stung stung|strike struck struck|swear swore sworn|sweep swept swept|swim swam swum|swing swung swung|take took taken"
            + "|teach taught taught|tear tore torn|tell told told|think thought thought|throw threw thrown|understand understood understood|wake woke woken|wear wore worn|weave wove woven|weep wept wept|win won won|write wrote written|stop stopped stopped|plan planned planned|drop dropped dropped|shop shopped shopped|clap clapped clapped|beg begged begged|travel travelled travelled";
    /** Verbs that only take -ed. */
    private static final String REGULAR = " play walk talk work call ask help look open close cook clean watch listen jump wash want need like love live use move change dance smile laugh cry try study carry marry touch wait paint kick push pull start finish visit enjoy arrive happen answer climb brush count jump share save care hope hate join kill pass pick pray rain reach receive remember return stay thank turn worry copy fry dry marry ";

    private static final String PLURALS = "man men|woman women|child children|foot feet|tooth teeth|goose geese|mouse mice|louse lice|ox oxen|person people|leaf leaves|knife knives|wife wives|life lives|wolf wolves|shelf shelves|half halves|calf calves|loaf loaves|thief thieves|scarf scarves|potato potatoes|tomato tomatoes|hero heroes|mango mangoes|echo echoes|buffalo buffaloes"
            + "|volcano volcanoes|mosquito mosquitoes|sheep sheep|deer deer|fish fish|series series|species species|aircraft aircraft|cactus cacti|fungus fungi|nucleus nuclei|radius radii|syllabus syllabuses|analysis analyses|basis bases|crisis crises|oasis oases|thesis theses|hypothesis hypotheses|phenomenon phenomena|criterion criteria|medium media|bacterium bacteria"
            + "|appendix appendices|quiz quizzes|roof roofs|chief chiefs|belief beliefs|proof proofs|cliff cliffs|photo photos|piano pianos|radio radios|video videos|studio studios|zoo zoos|kangaroo kangaroos|stomach stomachs|passerby passersby|dwarf dwarfs|die dice|policeman policemen|gentleman gentlemen|grandchild grandchildren|index indexes";
    private static final String NO_PLURAL = " water rice milk information advice furniture luggage news homework knowledge money music bread equipment hair traffic weather sugar salt rain sand gold air electricity work ";

    private static Map<String, String> opposites, same, singulars;
    private static Map<String, String[]> verbs, plurals;

    private static synchronized void load() {
        if (plurals != null) return;
        opposites = new HashMap<>(); same = new HashMap<>(); singulars = new HashMap<>(); verbs = new HashMap<>();
        for (String p : OPPOSITES.split(",(?! )")) {
            int one = p.indexOf('>');
            if (one > 0) { opposites.put(p.substring(0, one), p.substring(one + 1)); continue; }
            String[] w = p.split(":");
            if (!opposites.containsKey(w[0])) opposites.put(w[0], w[1]);
            if (!opposites.containsKey(w[1])) opposites.put(w[1], w[0]);
        }
        for (String p : SAME.split("\\|")) same.put(p.substring(0, p.indexOf(':')), p.substring(p.indexOf(':') + 1));
        for (String p : VERBS.split("\\|")) { int a = p.indexOf(' '), b = p.lastIndexOf(' '); verbs.put(p.substring(0, a), new String[]{p.substring(a + 1, b), p.substring(b + 1)}); }
        Map<String, String[]> all = new HashMap<>();
        for (String p : PLURALS.split("\\|")) { String[] w = p.split(" "); all.put(w[0], w); singulars.put(w[1], w[0]); }
        plurals = all;
    }

    private static final String WORD = "([a-z]{2,16})", OF = " (?:of|for|to|as|with)(?: the)?(?: words?| verb)? ", END = "(?: (?:kya|enti|emiti|in|english|hai|hota|batao|cheppu|please))*$";
    private static final Pattern PREFILTER = Pattern.compile("opposite|antonym|ulta|vyatirek|synonym|similar|another word|other word|same meaning|past|participle|plural|singular|(?:second|third|2nd|3rd|v2|v3|verb|three) form|v2|v3");
    private static final Pattern OPPOSITE = Pattern.compile("\\b(?:opposites?|antonyms?)(?: words?| meaning)?" + OF + WORD + END + "|^(?:.*\\b(?:what is|whats|what's|tell me) )?(?:the )?(?:word )?" + WORD + "(?: word)?(?: ka| ki| ke| ku| yokka)? (?:opposites?|antonyms?|ulta|vyatirekam|vyatireka padam)(?: words?| meaning)?" + END);
    private static final Pattern SYNONYM = Pattern.compile("\\b(?:synonyms?|(?:similar|another|other|same meaning)(?: words?)?|words? (?:similar|that means?)|same meaning)(?:" + OF + "| )" + WORD + END + "|^(?:.*\\b(?:what is|whats|what's|tell me) )?(?:the )?" + WORD + "(?: ka| ki| ke| ku| yokka)? (?:synonyms?|similar words?)" + END);
    private static final Pattern PAST = Pattern.compile("\\b(?:past (?:tense|participle|form|simple)(?: form)?|(?:second|third|2nd|3rd|three|verb) forms?|v2|v3|past)" + OF + WORD + END + "|^(?:.*\\b(?:what is|whats|what's|tell me) )?(?:the )?" + WORD + "(?: ka| ki| ke| ku| yokka)? (?:past (?:tense|participle|form)|(?:second|third|2nd|3rd) form)" + END);
    private static final Pattern PLURAL = Pattern.compile("\\bplurals?(?: form)?" + OF + WORD + END + "|^(?:.*\\b(?:what is|whats|what's|tell me) )?(?:the )?" + WORD + "(?: ka| ki| ke| ku| yokka)? plural(?: form)?" + END);
    private static final Pattern SINGULAR = Pattern.compile("\\bsingular(?: form)?" + OF + WORD + END);

    private static String word(Pattern p, String t) {
        Matcher m = p.matcher(t);
        if (!m.find()) return null;
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return null;
    }

    /** "The opposite of hot is cold.", or null when it isn't such a question or the word isn't known. */
    static String answer(String heard) {
        if (heard == null || heard.length() > 90) return null;
        String t = heard.toLowerCase(Locale.ROOT).replaceAll("[?!.,\"]+", " ").replaceAll("\\s+", " ").trim();
        if (!PREFILTER.matcher(t).find()) return null;
        load();
        String w = word(OPPOSITE, t);
        if (w != null) return opposites.containsKey(w) ? "The opposite of " + w + " is " + opposites.get(w) + "." : null;
        if ((w = word(PAST, t)) != null) return past(w);
        if ((w = word(SINGULAR, t)) != null) return singulars.containsKey(w) ? "The singular of " + w + " is " + singulars.get(w) + "." : null;
        if ((w = word(PLURAL, t)) != null) return plural(w);
        if ((w = word(SYNONYM, t)) != null && same.containsKey(w)) {
            String s = same.get(w);
            int last = s.lastIndexOf(", ");
            return last < 0 ? "Another word for " + w + " is " + s + "." : "Other words for " + w + " are " + s.substring(0, last) + " and " + s.substring(last + 2) + ".";
        }
        return null;
    }

    private static boolean vowel(char c) { return "aeiou".indexOf(c) >= 0; }

    private static String past(String w) {
        String[] v = verbs.get(w);
        if (v == null && REGULAR.contains(" " + w + " ")) {
            int n = w.length();
            String d = w.endsWith("e") ? w + "d" : w.endsWith("y") && !vowel(w.charAt(n - 2)) ? w.substring(0, n - 1) + "ied" : w + "ed";
            v = new String[]{d, d};
        }
        if (v == null) return null;
        return "The past tense of " + w + " is " + v[0] + ". " + (v[0].equals(v[1]) ? "It is the same after have: have " + v[1] + "." : "After have, say " + v[1] + ": have " + v[1] + ".");
    }

    private static String plural(String w) {
        String[] p = plurals.get(w);
        if (p != null) return p[0].equals(p[1]) ? "The plural of " + w + " is also " + w + "." : "The plural of " + w + " is " + p[1] + ".";
        if (singulars.containsKey(w)) return Character.toUpperCase(w.charAt(0)) + w.substring(1) + " is already the plural of " + singulars.get(w) + ".";
        if (NO_PLURAL.contains(" " + w + " ")) return "There is no plural of " + w + ". You count it with other words, like a glass, a piece or a bit of it.";
        int n = w.length();
        if (n < 3 || w.matches(".*(?:f|fe|o|um|us|is|ics)")) return null; // no rule fits these
        return "The plural of " + w + " is " + (w.matches(".*(?:s|x|z|ch|sh)") ? w + "es" : w.endsWith("y") && !vowel(w.charAt(n - 2)) ? w.substring(0, n - 1) + "ies" : w + "s") + ".";
    }
}
