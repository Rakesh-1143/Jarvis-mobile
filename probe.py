import json, time, urllib.parse as U, urllib.request as R, re, html, concurrent.futures as F
UA = "VoiceAssistantApp/0.7 (Android; personal voice assistant)"
OLD = "Mozilla/5.0 (Android) KALKI"
def get(url, ua=UA, limit=300000, timeout=12):
    t = time.time()
    try:
        q = R.Request(url, headers={"User-Agent": ua} if ua else {})
        with R.urlopen(q, timeout=timeout) as r:
            b = r.read(limit); return r.status, round(time.time()-t, 2), b.decode("utf-8", "replace"), dict(r.headers), r.geturl()
    except Exception as e:
        body = ""
        try: body = e.read().decode("utf-8", "replace")[:300]
        except Exception: pass
        return repr(e)[:160], round(time.time()-t, 2), body, dict(getattr(e, "headers", None) or {}), url
def show(name, res, n):
    print(f"\n=== {name}\n[{res[0]}] {res[1]}s final={res[4][:140]}"); print(res[2][:n])
def wiki(q, ua=UA):
    p = dict(action="query", format="json", formatversion=2, redirects=1, generator="search", gsrsearch=q, gsrlimit=3, prop="extracts|description", exintro=1, explaintext=1, exlimit=3, exchars=600,
             list="search", srsearch=q, srlimit=4, srprop="snippet|timestamp")
    return get("https://en.wikipedia.org/w/api.php?" + U.urlencode(p), ua)
show("wiki raw", wiki("chief minister of tamil nadu"), 6000)
print("\nold UA:", wiki("isro", OLD)[:2], " java default UA:", wiki("isro", "Dalvik/2.1.0 (Linux; U; Android 12; moto g31)")[:2])
for q in ["chief minister of telangana", "ipl 2026 winner", "ceo of apple", "richest man in the world", "virat kohli wife", "population of hyderabad", "who invented the telephone", "next solar eclipse india", "iphone 18 price in india", "why is the sky blue", "2026 fifa world cup winner", "president of america"]:
    r = wiki(q); print(f"\n--- wiki '{q}' [{r[0]}] {r[1]}s {len(r[2])} bytes")
    try:
        j = json.loads(r[2])["query"]
        for p in sorted(j.get("pages", []), key=lambda x: x.get("index", 9)): print(" *", p["title"], "|", p.get("description"), "|", (p.get("extract") or "")[:330].replace("\n", " "))
        for s in j.get("search", []): print("   ~", s["title"], "|", html.unescape(re.sub("<.*?>", "", s["snippet"]))[:220])
    except Exception as e: print(repr(e), r[2][:300])
def news(q): return get("https://news.google.com/rss/search?" + U.urlencode({"q": q, "hl": "en-IN", "gl": "IN", "ceid": "IN:en"}), OLD)
r = news("gold rate today hyderabad"); show("news raw", r, 3500)
for q in ["gold rate today hyderabad", "gold rate today hyderabad when:2d", "petrol price hyderabad when:7d", "india match score when:1d", "who won the match yesterday", "cricket match result when:2d", "reliance share price when:2d", "sensex nifty today when:1d", "iphone 18 price in india", "chief minister of tamil nadu", "what's happening in the world when:1d", "movies releasing this week when:7d", "aaj ka match kaun jeeta", "india vs australia", "who won the ipl this year", "next ipl match"]:
    r = news(q); it = re.findall(r"(?s)<item>.*?<title>(.*?)</title>.*?<pubDate>(.*?)</pubDate>.*?<source[^>]*>(.*?)</source>", r[2])
    print(f"\n--- news '{q}' [{r[0]}] {r[1]}s {len(r[2])} bytes, {len(it)} items")
    for t, d, s in it[:9]: print("  ", d[5:22], "|", html.unescape(t)[:170])
for n, u, ua in [("dictionaryapi.dev", "https://api.dictionaryapi.dev/api/v2/entries/en/serendipity", OLD), ("freedictionaryapi.com", "https://freedictionaryapi.com/api/v1/entries/en/serendipity", UA),
        ("wiktionary", "https://en.wiktionary.org/api/rest_v1/page/definition/serendipity", UA), ("frankfurter.app", "https://api.frankfurter.app/latest?amount=1&from=USD&to=INR", OLD), ("frankfurter.app AED", "https://api.frankfurter.app/latest?amount=1&from=AED&to=INR", OLD),
        ("frankfurter v2", "https://api.frankfurter.dev/v2/rate/USD/INR", UA), ("frankfurter v2 AED", "https://api.frankfurter.dev/v2/rate/AED/INR", UA), ("coingecko", "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=inr", OLD),
        ("wiki summary", "https://en.wikipedia.org/api/rest_v1/page/summary/Virat_Kohli", OLD), ("wiki summary new UA", "https://en.wikipedia.org/api/rest_v1/page/summary/Virat_Kohli", UA),
        ("wiki featured", "https://en.wikipedia.org/api/rest_v1/feed/featured/2026/12/27", UA), ("ddg", "https://api.duckduckgo.com/?q=height+of+burj+khalifa&format=json&no_html=1&skip_disambig=1", UA),
        ("open-meteo", "https://api.open-meteo.com/v1/forecast?latitude=17.4&longitude=78.5&current=temperature_2m", OLD)]:
    show(n, get(u, ua), 900)
