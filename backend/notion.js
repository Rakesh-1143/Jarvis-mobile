'use strict';
// Notion through the free official API (https://developers.notion.com).
// Uses an "internal integration" secret kept only in the server env (NOTION_TOKEN).
// New notes are created inside one page you share with the integration (NOTION_PARENT_PAGE_ID).
const VERSION = '2022-06-28';
const token = () => process.env.NOTION_TOKEN || '';
const parentId = () => String(process.env.NOTION_PARENT_PAGE_ID || '').split(/[?#]/)[0].replace(/-/g, '').match(/[0-9a-f]{32}$/i)?.[0] || '';
const configured = () => Boolean(token());

async function api(path, method = 'GET', body) {
  const r = await fetch(`https://api.notion.com/v1/${path}`, {
    method,
    headers: { Authorization: `Bearer ${token()}`, 'Notion-Version': VERSION, 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined
  });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(`Notion ${d.code || r.status}: ${d.message || 'request failed'}`);
  return d;
}

const plain = (rich = []) => rich.map((t) => t.plain_text || '').join('');
function titleOf(page) {
  const prop = Object.values(page.properties || {}).find((p) => p.type === 'title');
  return plain(prop?.title) || 'Untitled';
}
const chunks = (s) => (String(s).match(/[\s\S]{1,1900}/g) || []).slice(0, 50);

async function createNote(title, content) {
  if (!parentId()) return { executed: false, skill: 'notion', message: 'Notion needs one more setting on the server: NOTION_PARENT_PAGE_ID (the page where I save notes). Nothing was saved.' };
  const page = await api('pages', 'POST', {
    parent: { page_id: parentId() },
    properties: { title: { title: [{ text: { content: title.slice(0, 200) } }] } },
    children: chunks(content).map((c) => ({ object: 'block', type: 'paragraph', paragraph: { rich_text: [{ type: 'text', text: { content: c } }] } }))
  });
  return { executed: true, skill: 'notion', speak: true, url: page.url, message: `Saved to Notion: “${title}”.` };
}

async function search(query) {
  const d = await api('search', 'POST', {
    query: query || undefined, page_size: 5,
    filter: { property: 'object', value: 'page' },
    sort: { direction: 'descending', timestamp: 'last_edited_time' }
  });
  return d.results || [];
}

async function searchNotes(query) {
  const pages = await search(query);
  if (!pages.length) return { executed: true, skill: 'notion', speak: true, message: query ? `I found no Notion notes about “${query}”.` : 'I found no Notion notes. Make sure you shared your notes page with the Jarvis integration.' };
  return { executed: true, skill: 'notion', speak: true,
    message: `${query ? `Notion notes about “${query}”` : 'Your latest Notion notes'}:\n${pages.map((p) => `• ${titleOf(p)}`).join('\n')}` };
}

async function readNote(query) {
  const [page] = await search(query);
  if (!page) return { executed: true, skill: 'notion', speak: true, message: `I found no Notion note about “${query}”.` };
  const d = await api(`blocks/${page.id}/children?page_size=30`);
  const lines = (d.results || []).map((b) => plain(b[b.type]?.rich_text)).filter(Boolean);
  const text = lines.join('\n').slice(0, 1500);
  return { executed: true, skill: 'notion', speak: true, url: page.url,
    message: `“${titleOf(page)}”:\n${text || '(This note has no text.)'}` };
}

module.exports = { configured, createNote, searchNotes, readNote };
