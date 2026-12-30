// KALKI Creator Agent: prepares a short-video plan (hook + script, metadata, assets, thumbnail) in the chosen language.
// With an AI key saved (Gemini, Claude or OpenRouter) the cards are written by the AI; otherwise, or if that fails, a template is used.
// Nothing is rendered, uploaded or published. "Download plan" saves the cards as a Markdown file on this device.
(() => {
  const panel = document.getElementById('creator-agent-panel');
  const form = document.getElementById('creator-agent-form');
  if (!panel || !form) return;
  const $ = (id) => document.getElementById(id);
  const output = $('creator-output'), approval = $('creator-approval'), exportButton = $('creator-export'), state = $('creator-output-state');
  let plan = null; // { topic, length, lang, style, audience, cards: [[title, body], ...] }

  const prefs = () => { try { return Object.assign({}, JSON.parse(localStorage.getItem('kalki.preferences') || '{}')); } catch (_) { return {}; } };
  const apiKey = () => { try { return (localStorage.getItem('jarvis_api_key') || '').trim(); } catch (_) { return ''; } };
  const hasAi = () => Boolean(window.KalkiGemini?.ask && (apiKey() || window.KalkiGemini.appAis?.())); // a key saved here, or in the Android app's Jarvis setup
  // Start with the language chosen in Settings (English or Telugu); the user can still change it here.
  const langSelect = $('creator-language');
  function applySavedLanguage() {
    const chosen = ({ english: 'English', telugu: 'Telugu', teluglish: 'Teluglish' })[String(prefs().language || '').toLowerCase()];
    if (langSelect && chosen) langSelect.value = chosen;
  }
  applySavedLanguage();

  function stages(active) { panel.querySelectorAll('[data-creator-stage]').forEach((x, i) => x.classList.toggle('is-active', i === active)); }

  function template({ topic, length, lang, style, audience }) {
    const english = lang === 'English', telugu = lang === 'Telugu';
    const mid = length === '30 seconds' ? '20' : length === '45 seconds' ? '35' : '50';
    const hook = english ? `“3 quick things about ${topic} — don’t miss the last tip.”`
      : telugu ? `“${topic} గురించి 3 ముఖ్యమైన విషయాలు — చివరి tip మిస్ అవ్వకండి.”`
      : `“${topic} gurinchi 3 quick points — last tip miss avvakandi.”`;
    const tags = [topic, english ? 'AI tools' : 'Telugu AI', 'creator tips', 'Shorts', style].join(', ');
    return [
      ['Hook + script plan', `${lang} hook: ${hook}\n\nBeat 1 (0–3s): Curiosity hook\nBeat 2 (3–${mid}s): Explain one useful idea with a clear example\nBeat 3: Recap + soft call to action for ${audience}`],
      ['Metadata', `Title: ${topic} — ${english ? 'quick creator short' : `${lang} creator short`}\nDescription: A concise ${lang} explainer for ${audience}. Verify every claim before recording.\nTags: ${tags}`],
      ['Assets + voice', `Footage search keywords: ${topic}, creator desk, abstract technology, phone screen (use only original, licensed or permissioned media).\nVoiceover: ${lang}, warm and energetic, ${length}.\nSubtitles: ${lang} captions, safe for burn-in. Music: royalty-free or original only.`],
      ['Thumbnail prompt', `Vertical thumbnail concept: cinematic ${style} creator setup, bold ${lang} headline about “${topic}”, high contrast, clean subject, no logos or copyrighted characters, 9:16-safe composition.`]
    ];
  }

  // Asks the AI for the same four cards as JSON. Any problem returns null and the template is used instead.
  async function aiCards(brief, context) {
    if (!hasAi()) return null;
    const prompt = `Create a short-video creator plan.\nTopic: ${brief.topic}\nAudience/platform: ${brief.audience}\nLength: ${brief.length}\nLanguage for the hook, script and captions: ${brief.lang}\nStyle: ${brief.style}\nNotes: ${context || 'none'}\n\nReturn only JSON: an array of exactly 4 objects {"title": string, "body": string} with these titles in order: "Hook + script plan", "Metadata", "Assets + voice", "Thumbnail prompt". Use \\n for line breaks inside body. Recommend only original, licensed or permissioned media. Do not claim facts you are unsure of.`;
    try {
      const text = await window.KalkiGemini.ask({ apiKey: apiKey(), long: true, contents: [{ role: 'user', parts: [{ text: prompt }] }], system: 'You are a careful short-video planning assistant. Reply with JSON only, no code fences.' });
      const json = JSON.parse(String(text).replace(/^[^[]*/, '').replace(/[^\]]*$/, ''));
      const cards = Array.isArray(json) ? json.filter((c) => c && typeof c.title === 'string' && typeof c.body === 'string').slice(0, 4).map((c) => [c.title.slice(0, 80), c.body.slice(0, 2000)]) : [];
      return cards.length === 4 ? cards : null;
    } catch (error) { console.warn('Creator Agent: AI plan failed, using the template.', error); return null; }
  }

  function renderCards(cards) {
    $('creator-cards').replaceChildren(...cards.map(([title, body]) => {
      const card = document.createElement('article'); card.className = 'creator-card';
      const h = document.createElement('h3'); h.textContent = title;
      const p = document.createElement('p');
      String(body).split('\n').forEach((line, i) => { if (i) p.appendChild(document.createElement('br')); p.appendChild(document.createTextNode(line)); });
      card.append(h, p); return card;
    }));
  }

  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const topic = $('creator-topic').value.trim(); if (!topic) return;
    const lang = langSelect?.value || 'English', length = $('creator-length').value, style = $('creator-style').value;
    const audience = $('creator-audience').value.trim() || (lang === 'English' ? 'viewers' : 'Telugu viewers');
    const brief = { topic, length, lang, style, audience };
    const submit = form.querySelector('[type="submit"]');
    $('creator-output-title').textContent = `${topic} · ${length}`;
    output.hidden = false; approval.checked = false; exportButton.disabled = true; plan = null;
    if (hasAi()) {
      state.textContent = 'Writing with AI…'; if (submit) submit.disabled = true; renderCards([]);
    }
    const fromAi = await aiCards(brief, $('creator-context').value.trim());
    if (submit) submit.disabled = false;
    plan = { ...brief, cards: fromAi || template(brief) };
    renderCards(plan.cards);
    state.textContent = fromAi ? 'Brief ready, written by AI' : 'Brief ready';
    $('creator-workflow').textContent = `Brief → ${lang} script + hook → approved/licensed assets → ${style} edit plan → review-only preview → explicit export approval. Upload/publish remains unavailable.`;
    stages(5);
  });

  approval?.addEventListener('change', () => { exportButton.disabled = !approval.checked || !plan; });

  exportButton?.addEventListener('click', () => {
    if (!approval.checked || !plan) return;
    const md = [`# ${plan.topic}`, '', `- Length: ${plan.length}`, `- Language: ${plan.lang}`, `- Style: ${plan.style}`, `- Audience: ${plan.audience}`, `- Prepared: ${new Date().toLocaleString()}`, '',
      ...plan.cards.flatMap(([title, body]) => [`## ${title}`, '', body, '']),
      '_Planning only. Nothing was rendered, uploaded or published. Use original, licensed or permissioned media._', ''].join('\n');
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([md], { type: 'text/markdown' }));
    a.download = `kalki-creator-plan-${plan.topic.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 40) || 'plan'}.md`;
    a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  });

  $('creator-reset')?.addEventListener('click', () => { output.hidden = true; plan = null; form.reset(); applySavedLanguage(); stages(0); });
})();
