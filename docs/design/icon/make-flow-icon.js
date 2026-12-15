// Flow-nodes app icon. Run: node make-flow-icon.js, then render the pages to PNG (see make-icons.js notes).
const fs = require('fs');
const defs = '<defs><linearGradient id="d" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#1F1B2E"/><stop offset="1" stop-color="#3B2F63"/></linearGradient></defs>';
const glyph = (line, dot, top) => `<g transform="translate(54 56) scale(0.95) translate(-54 -54)"><path d="M32 70L54 38l22 32" stroke="${line}" stroke-width="4" fill="none" stroke-linecap="round" stroke-linejoin="round"/><circle cx="32" cy="70" r="9" fill="${dot}"/><circle cx="54" cy="38" r="9" fill="${top}"/><circle cx="76" cy="70" r="9" fill="${dot}"/></g>`;
const page = (body, s) => `<!DOCTYPE html><html><body style="margin:0;background:transparent"><svg xmlns="http://www.w3.org/2000/svg" width="${s}" height="${s}" viewBox="0 0 108 108">${defs}${body}</svg></body></html>`;
const out = (n, h) => fs.writeFileSync(__dirname + '/' + n, h);
out('bg.html', page('<rect width="108" height="108" fill="url(#d)"/>', 432));
out('fg.html', page(glyph('#9B8CFF', '#FFFFFF', '#FF5FA2'), 432));
out('mono.html', page(glyph('#000', '#000', '#000'), 432));
for (const s of [48, 72, 96, 144, 192]) {
  out(`legacy-${s}.html`, page('<rect width="108" height="108" rx="26" fill="url(#d)"/>' + glyph('#9B8CFF', '#FFFFFF', '#FF5FA2'), s));
  out(`round-${s}.html`, page('<circle cx="54" cy="54" r="54" fill="url(#d)"/>' + glyph('#9B8CFF', '#FFFFFF', '#FF5FA2'), s));
}
