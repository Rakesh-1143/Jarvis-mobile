// An AI's answer as formatted text: headings, bold, lists, tables, links and code, instead of ** and # signs in the chat.
// Everything is made with createElement and text nodes, never as HTML, so words in an answer can't become a part of the page.
(() => {
    "use strict";
    const el = (tag, name = "", ...inside) => { const e = document.createElement(tag); if (name) e.className = name; e.append(...inside); return e; };

    // `code`, [words](address), a bare address, **bold**, __bold__, *slanted*, _slanted_, ~~crossed out~~
    const INLINE = /(`+)([\s\S]+?)\1|\[([^\]\n]+)\]\((https?:\/\/[^\s)]+)\)|(https?:\/\/[^\s<>"')\]]*[^\s<>"')\].,;:!?])|\*\*(?=\S)([\s\S]*?\S)\*\*|(?<![\p{L}\p{N}_])__(?=\S)([\s\S]*?\S)__(?![\p{L}\p{N}_])|(?<![*\p{L}\p{N}])\*(?=[^\s*])([^*\n]*?[^\s*])\*(?![*\p{L}\p{N}])|(?<![\p{L}\p{N}_])_(?=[^\s_])([^_\n]*?[^\s_])_(?![\p{L}\p{N}_])|~~(?=\S)([\s\S]*?\S)~~/gu;

    function link(words, address) {
        const a = el("a", "", words);
        a.href = address; a.target = "_blank"; a.rel = "noopener noreferrer";
        return a;
    }

    /** One stretch of text as page nodes. */
    function inline(text) {
        const out = [];
        let at = 0;
        for (const m of String(text).matchAll(INLINE)) {
            if (m.index > at) out.push(text.slice(at, m.index));
            at = m.index + m[0].length;
            if (m[1]) out.push(el("code", "", m[2].trim() || m[2]));
            else if (m[3]) out.push(link(m[3], m[4]));
            else if (m[5]) out.push(link(m[5].replace(/^https?:\/\/(?:www\.)?/, "").replace(/\/$/, ""), m[5]));
            else if (m[6] || m[7]) out.push(el("strong", "", ...inline(m[6] || m[7])));
            else if (m[8] || m[9]) out.push(el("em", "", ...inline(m[8] || m[9])));
            else out.push(el("s", "", ...inline(m[10])));
        }
        if (at < text.length) out.push(text.slice(at));
        return out;
    }

    /** Lines of one paragraph, each on its own line as the AI wrote them. */
    const lines = (all) => all.flatMap((line, i) => [...(i ? [el("br")] : []), ...inline(line.trim())]);

    function code(language, source) {
        const copy = el("button", "", "Copy");
        copy.type = "button";
        copy.addEventListener("click", async () => {
            try { await navigator.clipboard.writeText(source); copy.textContent = "Copied"; } catch (_) { copy.textContent = "Hold the text to copy it"; }
            setTimeout(() => { copy.textContent = "Copy"; }, 2000);
        });
        return el("div", "msg-code", el("header", "", el("span", "", language || "Code"), copy), el("pre", "", el("code", "", source)));
    }

    const ITEM = /^(\s*)(?:([-*•+])|(\d{1,3})[.)])\s+(\S.*)$/;
    const cells = (row) => row.trim().replace(/^\||\|$/g, "").split("|").map((c) => c.trim());
    const isTable = (row, under) => row.includes("|") && /^\s*\|?\s*:?-+:?\s*(?:\|\s*:?-+:?\s*)*\|?\s*$/.test(under || "") && under.includes("|");

    /** The items from line i on, with the ones that are further in as a list inside their item. Returns [list, next line]. */
    function list(all, i) {
        const first = all[i].match(ITEM), deep = first[1].length, box = el(first[2] ? "ul" : "ol");
        if (first[3] && first[3] !== "1") box.start = Number(first[3]);
        let item = null;
        while (i < all.length) {
            const m = all[i].match(ITEM);
            if (m && m[1].length > deep + 1 && item) { const [inside, next] = list(all, i); item.append(inside); i = next; continue; }
            if (m && Boolean(m[2]) === Boolean(first[2]) && m[1].length >= deep - 1) { item = el("li", "", ...inline(m[4])); box.append(item); i++; continue; }
            if (!m && item && /^\s{2,}\S/.test(all[i])) { item.append(el("br"), ...inline(all[i].trim())); i++; continue; } // the item goes on
            if (!all[i].trim() && ITEM.test(all[i + 1] || "") && Boolean((all[i + 1].match(ITEM))[2]) === Boolean(first[2])) { i++; continue; } // an empty line between items
            break;
        }
        return [box, i];
    }

    function blocks(text) {
        const all = String(text).replace(/\r\n?/g, "\n").split("\n"), out = [];
        let words = [], i = 0;
        const flush = () => { if (words.length) out.push(el("p", "", ...lines(words))); words = []; };
        while (i < all.length) {
            const line = all[i], fence = line.match(/^\s*(`{3,}|~{3,})\s*([\w+#.-]*)\s*$/), title = line.match(/^\s{0,3}(#{1,6})\s+(.+?)\s*#*$/);
            if (fence) {
                flush();
                let end = i + 1;
                while (end < all.length && !all[end].trim().startsWith(fence[1])) end++;
                out.push(code(fence[2], all.slice(i + 1, end).join("\n")));
                i = end + 1;
            } else if (title) { flush(); out.push(el(title[1].length < 3 ? "h3" : "h4", "", ...inline(title[2].replace(/^\*\*(.+)\*\*$/, "$1")))); i++; }
            else if (/^\s*(?:-{3,}|\*{3,}|_{3,})\s*$/.test(line)) { flush(); out.push(el("hr")); i++; }
            else if (isTable(line, all[i + 1])) {
                flush();
                const head = el("tr", "", ...cells(line).map((c) => el("th", "", ...inline(c)))), body = el("tbody");
                for (i += 2; i < all.length && all[i].includes("|"); i++) body.append(el("tr", "", ...cells(all[i]).map((c) => el("td", "", ...inline(c)))));
                out.push(el("div", "msg-table", el("table", "", el("thead", "", head), body)));
            } else if (ITEM.test(line)) { flush(); const [box, next] = list(all, i); out.push(box); i = next; }
            else if (/^\s*>/.test(line)) {
                flush();
                const said = [];
                for (; i < all.length && /^\s*>/.test(all[i]); i++) said.push(all[i].replace(/^\s*>\s?/, ""));
                out.push(el("blockquote", "", ...lines(said)));
            } else if (!line.trim()) { flush(); i++; }
            else { words.push(line); i++; }
        }
        flush();
        return out;
    }

    /** While an answer is still being written its last bold words may have only their first signs: they are closed here. */
    function closed(text) {
        const last = text.slice(text.lastIndexOf("\n") + 1);
        if (/^\s*(?:`{1,3}\w*|\*{1,2}|#{1,6}|[-*+]|\d{1,3}[.)])$/.test(last)) return text.slice(0, text.length - last.length); // only the signs of a line so far
        if ((last.match(/`/g) || []).length % 2) return `${text}\``;
        return (last.match(/\*\*/g) || []).length % 2 ? `${text.replace(/\*+$/, "")}${/\*\*$/.test(text) ? "" : "**"}` : text;
    }

    /** Puts the text in the box. writing: more of it is still coming. */
    function render(box, text, writing = false) {
        const parts = blocks(writing ? closed(String(text)) : text);
        box.replaceChildren(...(parts.length ? parts : [el("p", "", String(text))]));
    }

    window.KalkiText = { render };
})();
