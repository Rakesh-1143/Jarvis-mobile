(() => {
  const API='https://jarvis-backend-s5xl.onrender.com', authPanel=document.getElementById('auth-panel'), dashboard=document.getElementById('dashboard'), tokenInput=document.getElementById('admin-token'), authMessage=document.getElementById('auth-message'), message=document.getElementById('dashboard-message');
  // Content-Security-Policy: only this site's own scripts run on this page, and they can talk only to our server, so the server token can't be
  // sent anywhere else. It is set from here, before anything else runs: the page itself has no scripts in its HTML.
  const rule=document.createElement('meta');rule.httpEquiv='Content-Security-Policy';
  rule.content=`default-src 'self'; script-src 'self'; connect-src ${API}; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; object-src 'none'; frame-src 'none'; base-uri 'none'; form-action 'none'`;
  document.head.append(rule);
  // The token is kept only in this variable, in this tab's memory, and sent with each request. Nothing is saved.
  let token='';
  const msg=t=>message.textContent=t||'';
  // The free server sleeps when idle and can take up to a minute to wake, so wait that long before giving up.
  const TIMEOUT_MS=60000, WAKING_NOTE_MS=5000;
  const WAKING_NOTE='Waking the server… this can take up to a minute when it has been idle.';
  const failure=(text,kind,status)=>Object.assign(new Error(text),{kind,status});
  async function request(path, options={}) {
    const headers={...(options.headers||{}),Authorization:`Bearer ${token}`};
    const abort=new AbortController(); const timer=setTimeout(()=>abort.abort(),TIMEOUT_MS);
    let r;
    try { r=await fetch(API+path,{...options,headers,cache:'no-store',signal:abort.signal}); }
    catch(e) {
      if(abort.signal.aborted) throw failure('The server did not answer within a minute. It may still be waking up: try again shortly.','timeout');
      console.warn('Admin request failed before the server answered:',e);
      throw failure('Can’t reach the server. Check your connection; if the server was asleep, try again in a minute.','network');
    } finally { clearTimeout(timer); }
    const d=await r.json().catch(()=>({}));
    if(r.status===404&&!d.message) throw failure('This feature is not available on the server yet.','http',404);
    if(!r.ok) throw failure(d.message||d.error?.message||`Request failed (${r.status})`,'http',r.status);
    return d;
  }
  /** What the unlock form says for each way it can fail. */
  function unlockError(e) {
    if(e.kind!=='http') return e.message;
    if(e.status===401||e.status===403) return 'Access denied. Check the server token.';
    if(e.status===429) return e.message&&!/^Request failed/.test(e.message)?e.message:'Too many tries from this address. Wait a while and try again.';
    if([502,503,504].includes(e.status)) return `The server is waking up or briefly unavailable (status ${e.status}). Try again in a minute.`;
    return `The server answered with status ${e.status}. Try again, or check the server logs.`;
  }
  const esc=x=>String(x).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  function render(d){ const list=document.getElementById('status-list'); list.innerHTML=Object.entries(d.status||{}).map(([n,v])=>{const ok=v===true||v?.status==='healthy'||v?.status==='enforced'||v?.value===true;return `<div class="status-row"><span>${esc(n)}</span><b class="${ok?'':'off'}">${esc((v?.status|| (v?'healthy':'not_connected')).toUpperCase())}</b></div>`}).join('')||'<p class="muted">No status data.</p>'; document.getElementById('persistence-note').textContent=`Persistence: ${d.persistence?.auditLog||'unknown'}`; document.getElementById('flags').innerHTML=Object.entries(d.flags||{}).map(([k,v])=>`<label class="flag"><span>${esc(k)}</span><input type="checkbox" data-flag="${esc(k)}" ${v?'checked':''}></label>`).join(''); }
  function userRow(u){const states=['pending','approved','suspended','revoked'];return `<div class=\"user-row\"><div><b>${esc(u.email||u.id)}</b><small>${esc(u.phoneMasked||'No phone')} · last login: ${u.lastLoginAt?new Date(u.lastLoginAt).toLocaleString():'never'}</small></div><label>Access <select data-user-status=\"${esc(u.id)}\">${states.map(x=>`<option ${x===u.betaStatus?'selected':''}>${x}</option>`).join('')}</select></label><span class=\"user-meta\">${esc(u.planId)} · ${esc(u.subscriptionState)} · ${u.emailVerified?'verified email':'email unverified'}</span></div>`}
  async function refreshUsers(){try{const d=await request('/api/admin/users');document.getElementById('users-list').innerHTML=(d.users||[]).map(userRow).join('')||'<p class=\"muted\">No users yet.</p>';document.querySelectorAll('[data-user-status]').forEach(x=>x.onchange=async()=>{try{await request('/api/admin/users/'+encodeURIComponent(x.dataset.userStatus),{method:'PATCH',headers:{'Content-Type':'application/json'},body:JSON.stringify({betaStatus:x.value})});msg('Access status updated and audited.');await refreshUsers()}catch(e){msg(e.message)}})}catch(e){msg(e.message)}}
  async function refreshWaPolicy(){try{const d=await request('/api/whatsapp/policy');const p=d.policy||{};document.getElementById('wa-policy-status').innerHTML=`<b>Mode:</b> ${esc(p.mode)} · <b>Paused:</b> ${p.paused?'yes':'no'} · <b>Owner JID:</b> ${p.ownerConfigured?'configured':'not configured'}<br><b>Groups:</b> ${(p.groups||[]).filter(x=>x.enabled).length} enabled · <b>Grants:</b> ${(p.grants||[]).length} active · <b>Bridge:</b> ${esc(p.status)}<br><small>Execution: ${esc(p.execution)}</small>`}catch(e){document.getElementById('wa-policy-status').textContent=e.message}}
  async function refresh(){try{const d=await request('/api/admin/status');render(d);await refreshWaPolicy();await refreshUsers();const a=await request('/api/admin/audit-log');document.getElementById('audit-log').innerHTML=(a.entries||[]).slice(0,12).map(x=>`<li><b>${esc(x.event)}</b><small>${new Date(x.at).toLocaleString()}</small></li>`).join('')||'<li>No admin events yet.</li>'; }catch(e){msg(e.message)}}
  const unlockBtn=document.getElementById('unlock-btn');
  let unlocking=false;
  async function unlock(){
    const v=tokenInput.value.trim();if(!v){authMessage.textContent='A server token is required.';return}
    if(unlocking)return; unlocking=true; unlockBtn.disabled=true; token=v; authMessage.textContent='Checking the token…';
    const note=setTimeout(()=>{authMessage.textContent=WAKING_NOTE},WAKING_NOTE_MS);
    try{await request('/api/admin/status');clearTimeout(note);tokenInput.value='';authMessage.textContent='';authPanel.hidden=true;dashboard.hidden=false;await refresh()}
    catch(e){token='';authMessage.textContent=unlockError(e)}
    finally{clearTimeout(note);unlocking=false;unlockBtn.disabled=false}
  }
  unlockBtn.onclick=unlock; tokenInput.onkeydown=e=>{if(e.key==='Enter')unlock()}; document.getElementById('refresh-status').onclick=refresh; document.getElementById('refresh-wa-policy').onclick=refreshWaPolicy; document.getElementById('refresh-users').onclick=refreshUsers; document.getElementById('create-user').onsubmit=async e=>{e.preventDefault();try{await request('/api/admin/users',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({email:document.getElementById('new-user-email').value,phone:document.getElementById('new-user-phone').value})});e.target.reset();msg('Pending user added and audited.');await refreshUsers()}catch(err){msg(err.message)}};
  document.getElementById('generate-key').onclick=async()=>{try{const d=await request('/api/admin/activation-keys',{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'});const o=document.getElementById('key-result');o.textContent=`${d.key} — copy now; it will not be shown again.`;o.hidden=false;await refresh()}catch(e){msg(e.message)}};
  document.getElementById('save-flags').onclick=async()=>{const body={};document.querySelectorAll('[data-flag]').forEach(x=>body[x.dataset.flag]=x.checked);try{await request('/api/admin/feature-flags',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});msg('Feature flags updated safely.');await refresh()}catch(e){msg(e.message)}};
  document.getElementById('logout-all').onclick=async()=>{if(!confirm('Sign out of the admin dashboard? To lock out every device, the server token must be changed.'))return;try{const d=await request('/api/admin/logout-all',{method:'POST'});token='';dashboard.hidden=true;authPanel.hidden=false;authMessage.textContent=d.message||'Signed out here.'}catch(e){msg(e.message)}};
  document.getElementById('logout-btn').onclick=async()=>{try{await request('/api/admin/logout',{method:'POST'})}catch(e){console.warn('Logout request failed; the token is forgotten here anyway.',e)} token='';dashboard.hidden=true;authPanel.hidden=false;authMessage.textContent='Signed out.'};
  document.getElementById('export-data').onclick=async()=>{try{const d=await request('/api/admin/privacy/export');if(d.data){const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([JSON.stringify(d.data,null,2)],{type:'application/json'}));a.download=`kalki-export-${new Date().toISOString().slice(0,10)}.json`;a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000)}msg(d.message)}catch(e){msg(e.message)}};
  document.getElementById('delete-data').onclick=async()=>{const userId=(prompt('Email of the user whose record and usage should be deleted:')||'').trim();if(!userId||!confirm(`Delete ${userId} and their usage for good?`))return;try{const d=await request('/api/admin/privacy/delete',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({userId})});msg(d.message)}catch(e){msg(e.message)}};
  document.getElementById('open-assistant').onclick=()=>window.open(new URL('./index.html',location.href).href,'kalki-assistant','popup,width=430,height=850');
})();