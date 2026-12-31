package com.growthos.jarvis;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Cities as their Telugu and Hindi names come out in small Latin letters ("హైదరాబాద్" is "haidarabad", "लंदन" is "landan"),
 * and the short names people use ("vizag"), under the name the weather service and the world clock know. Plain Java
 * (CityNamesTest).
 */
final class CityNames {
    private CityNames() { }

    private static final Map<String, String> NAMES = new HashMap<>();
    static {
        String all = "adilabad=aadilabad;adoni=aadoni;agra=aagra;ahmedabad=ahamdabad,ahmadabad;aligarh=aleegarh;anantapur=anantapuram;bareilly=bareli;bengaluru=bainglor,banglaur,bengalur,benglooru,bengluru,bengulur,benguluru,blr;bhimavaram=bheemavaram;bhubaneswar=bhuvneshvar;bikaner=beekaner"
                + ";chandigarh=chandeegarh;chennai=chenni,madras;chicago=chikago,shikago;chittoor=chitturu;coimbatore=koyambattur,koyambatturu;cuttack=katak;darjeeling=darjiling;dehradun=dehradoon;delhi=dhilli,dilli;dubai=dubay,dubayi,dubi;faridabad=fareedabad,phareedabad;gandhinagar=gandheengar"
                + ";ghaziabad=gajiyabad,gaziyabad;goa=gova;guntur=guntoor,gunturu;gurgaon=gurganv,gurugram;guwahati=guvahati;gwalior=gvaliyar;hanamkonda=hanmakonda,hanumakonda;haridwar=haridvar;hindupur=hindupuram;hyderabad=haidarabad,haidrabad,hydrabad,hyd,bhagyanagar;indore=indaur,indor;jagtial=jagityala"
                + ";jaipur=jaypur;jammu=jammoo;karimnagar=kareennagar;kochi=kochchi,kochchin,cochin;kolkata=kalakatta,kalaktta,calcutta;kurnool=karnul,karnulu;london=landan;lucknow=lakhanoo,lakno;ludhiana=ludhiyana;machilipatnam=machileepatnam;madurai=madhurai;mahbubnagar=mahabub nagar,mahabubnagar"
                + ";mancherial=manchiryala;mangaluru=manglaur,mangluru;meerut=merath;melbourne=melborn;moradabad=muradabad;mumbai=bombe,mumbayi,mumbi,bombay;mysuru=maisoor,maisur,maisuru;nagpur=nagapur;nalgonda=nallagonda;nandyal=nandyala;narasaraopet=narasaravupeta;nashik=nasik;nellore=nelluru"
                + ";new delhi=nayi delhi;new york=new yark,nyooyork,nyuyark;nizamabad=nijamabad;noida=noeda;ongole=ongolu;ooty=ooti;paris=peris;prayagraj=ilahabad,allahabad;proddatur=prodduturu;puducherry=pandichcheri,pondicherry,pondy;pune=poona;raipur=raypur;rajahmundry=rajamahendravaram,rajamandri"
                + ";secunderabad=sikindrabad;shirdi=shiridi;siddipet=siddipeta;siliguri=sileeguri;singapore=singapur;srikakulam=shreekakulam;srinagar=shreengar;srisailam=shreeshailam;surat=soorat;suryapet=suryapeta;sydney=sidni;thiruvananthapuram=tiruvanantapuram,trivandrum;tirupati=tirupti;toronto=toranto"
                + ";udaipur=udaypur;vadodara=barauda,vadodra,baroda;varanasi=banaras,kashi,varanashi,varansi;vijayawada=bejavada,vijayavada,vijayvara,bezawada;visakhapatnam=vaijag,vishakha,vishakhapatnam,vishakhapattanam,vishakhapattnam,vizag;vizianagaram=vijayanagaram;warangal=varangal";
        for (String city : all.split(";")) {
            String[] w = city.split("=");
            for (String said : w[1].split(",")) NAMES.put(said, w[0]);
        }
    }

    /** A city of this list, in either spelling. */
    static boolean known(String city) {
        String c = city == null ? "" : city.trim().toLowerCase(Locale.ROOT);
        return NAMES.containsKey(c) || NAMES.containsValue(c);
    }

    /** "haidarabad", "vizag": "hyderabad", "visakhapatnam"; any other name as it is. */
    static String english(String city) {
        String known = city == null ? null : NAMES.get(city.trim().toLowerCase(Locale.ROOT));
        return known == null ? city : known;
    }
}
