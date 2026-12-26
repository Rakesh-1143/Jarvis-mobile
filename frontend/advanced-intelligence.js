/* KALKI Advanced Intelligence — plan preview and a shortcut to attach a file to the chat.
 * It only prepares a plan for you to read; no step is executed. No secrets or permission grants live in this file.
 */
(() => {
  const BACKEND = 'https://jarvis-backend-s5xl.onrender.com';
  const panel = document.createElement('section');
  panel.className = 'advanced-intelligence-panel';
  panel.setAttribute('aria-label', 'KALKI Advanced Intelligence');
  panel.innerHTML = `<div class="ai-panel-head"><div><span class="eyebrow">KALKI ADVANCED</span><strong>Plans and files</strong><small>Plans are previews only · nothing runs by itself</small></div><button type="button" class="ai-collapse" aria-expanded="true">−</button></div>
    <div class="ai-panel-body"><div class="ai-actions"><button type="button" data-ai-action="file">＋ Attach an image, PDF or .txt to the chat</button></div>
    <div class="ai-plan"><label for="ai-plan-input">Plan preview (nothing is executed)</label><textarea id="ai-plan-input" rows="2" maxlength="1000" placeholder="Describe a multi-step task; KALKI will only prepare a plan."></textarea><button type="button" data-ai-action="plan">Prepare safe plan</button>
    <p class="ai-plan-status" id="ai-plan-status" role="status" aria-live="polite"></p><ol class="ai-plan-steps" id="ai-plan-steps" hidden></ol></div></div>`;
  const host = document.getElementById('tools-panel-host');
  if (host) host.appendChild(panel);
  const input = panel.querySelector('#ai-plan-input'), status = panel.querySelector('#ai-plan-status'), list = panel.querySelector('#ai-plan-steps');
  const apiKey = () => { try { return (localStorage.getItem('jarvis_api_key') || '').trim(); } catch (_) { return ''; } };

  function show(steps, note) {
    list.replaceChildren(...steps.map((s) => { const li = document.createElement('li'); li.textContent = s; return li; }));
    list.hidden = !steps.length;
    status.textContent = note;
  }
  // With an AI key: the AI writes the steps. Without one (or if it fails): the server's plan preview.
  async function planWithAi(text) {
    if (!(apiKey() || window.KalkiGemini?.appAis?.()) || !window.KalkiGemini?.ask) return null;
    try {
      const reply = await window.KalkiGemini.ask({ apiKey: apiKey(), contents: [{ role: 'user', parts: [{ text: `Break this task into 3 to 7 short, concrete steps the user can follow. One step per line, no numbering, no extra text.\n\nTask: ${text}` }] }], system: 'You are a careful planning assistant. You only describe steps; you never claim to have done anything.' });
      const steps = String(reply).split('\n').map((l) => l.replace(/^\s*(?:[-*•]|\d+[.)])\s*/, '').trim()).filter(Boolean).slice(0, 10);
      return steps.length ? steps : null;
    } catch (error) { console.warn('Plan preview: AI failed, using the server.', error); return null; }
  }
  async function planWithServer(text) {
    const r = await fetch(`${BACKEND}/api/intelligence/plan`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ text }) });
    const d = await r.json().catch(() => ({}));
    if (!r.ok || !d.ok) throw new Error(d.message || 'Plan service unavailable.');
    return (d.plan?.steps || []).map((s) => String(s.action || '')).filter(Boolean).map((s) => s.charAt(0).toUpperCase() + s.slice(1));
  }
  async function preparePlan(button) {
    const text = input.value.trim();
    if (!text) { show([], 'Describe the task first.'); input.focus(); return; }
    button.disabled = true; show([], 'Preparing a plan…');
    try {
      const ai = await planWithAi(text);
      if (ai) show(ai, 'Plan written by your AI. Preview only: nothing was done.');
      else { const steps = await planWithServer(text); show(steps, steps.length ? 'Basic plan preview from the server (add an AI key in Settings for a detailed plan). Nothing was done.' : 'No plan came back. Try describing the task differently.'); }
    } catch (_) { show([], 'The plan service is not reachable right now (the server may be waking up). Try again in a minute.'); }
    finally { button.disabled = false; }
  }
  panel.addEventListener('click', (e) => {
    const button = e.target.closest('[data-ai-action]'); if (!button) return;
    if (button.dataset.aiAction === 'plan') { preparePlan(button); return; }
    // The same file picker as the chat's + button, so the file is really attached to the next message.
    document.body.classList.remove('menu-open');
    document.getElementById('img-input')?.click();
  });
  panel.querySelector('.ai-collapse').onclick = (e) => { const open = e.currentTarget.getAttribute('aria-expanded') === 'true'; e.currentTarget.setAttribute('aria-expanded', String(!open)); panel.querySelector('.ai-panel-body').hidden = open; e.currentTarget.textContent = open ? '+' : '−'; };
})();
