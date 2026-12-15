// Writes the icon source pages; render.sh turns them into PNGs for res/. Run: node make-icons.js
const fs = require('fs');
const RING = 'M12,6v3l4,-4 -4,-4v3c-4.42,0 -8,3.58 -8,8 0,1.57 0.46,3.03 1.24,4.26L6.7,14.8c-0.45,-0.83 -0.7,-1.79 -0.7,-2.8 0,-3.31 2.69,-6 6,-6zM18.76,7.74L17.3,9.2c0.44,0.84 0.7,1.79 0.7,2.8 0,3.31 -2.69,6 -6,6v-3l-4,4 4,4v-3c4.42,0 8,-3.58 8,-8 0,-1.57 -0.46,-3.03 -1.24,-4.26z';
const DROP = 'M12,8c0,0 -3.4,3.8 -3.4,6.2a3.4,3.4 0 0 0 6.8,0C15.4,11.8 12,8 12,8z';
// glyph centred in a 108 box: 24-unit art scaled 2.3 => about 55 units wide, well inside the 66 safe zone
const glyph = (fill) => `<g transform="translate(30 78) scale(0.05)" fill="${fill}"><path fill-opacity="0.45" d="M480,-171l314,-171q2,-1 19,-5 17,0 28.5,11.5T853,-307q0,11 -5,20t-16,15L518,-101q-9,5 -18.5,7.5T480,-91q-10,0 -19.5,-2.5T442,-101L128,-272q-11,-6 -16,-15t-5,-20q0,-17 11.5,-28.5T147,-347q5,0 9.5,1.5t9.5,3.5l314,171Z"/><path fill-opacity="0.7" d="M480,-331l314,-171q2,-1 19,-5 17,0 28.5,11.5T853,-467q0,11 -5,20t-16,15L518,-261q-9,5 -18.5,7.5T480,-251q-10,0 -19.5,-2.5T442,-261L128,-432q-11,-6 -16,-15t-5,-20q0,-17 11.5,-28.5T147,-507q5,0 9.5,1.5t9.5,3.5l314,171Z"/><path fill-opacity="0.95" d="M480,-411q-10,0 -19.5,-2.5T442,-421L104,-605q-11,-6 -15.5,-15T84,-640q0,-11 4.5,-20t15.5,-15l338,-184q9,-5 18.5,-7.5T480,-869q10,0 19.5,2.5T518,-859l338,184q11,6 15.5,15t4.5,20q0,11 -4.5,20T856,-605L518,-421q-9,5 -18.5,7.5T480,-411Z"/></g>`;
const grad = `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#2F5BEA"/><stop offset=".5" stop-color="#9B4DFF"/><stop offset="1" stop-color="#FF5FA2"/></linearGradient></defs>`;
const page = (body, size) => `<!DOCTYPE html><html><body style="margin:0;background:transparent"><svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 108 108">${grad}${body}</svg></body></html>`;
const out = (name, html) => fs.writeFileSync(__dirname + '/' + name, html);
out('fg.html', page(glyph('#fff'), 432));
out('bg.html', page('<rect width="108" height="108" fill="url(#g)"/>', 432));
out('mono.html', page(glyph('#000'), 432));
// legacy full icons: squircle and circle with the glyph
const legacy = (shape, size) => page(shape + glyph('#fff'), size);
const squircle = '<rect width="108" height="108" rx="26" fill="url(#g)"/>';
const circle = '<circle cx="54" cy="54" r="54" fill="url(#g)"/>';
for (const s of [48, 72, 96, 144, 192]) {
  out(`legacy-${s}.html`, legacy(squircle, s));
  out(`round-${s}.html`, legacy(circle, s));
}
