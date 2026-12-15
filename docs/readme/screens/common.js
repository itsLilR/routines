// Material icon paths (24px grid) used by the replicas; <i data-i="name"> becomes an inline SVG.
const P = {
  home:"M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z",
  list:"M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z",
  fav:"M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z",
  settings:"M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.488.488 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z",
  add:"M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
  back:"M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
  close:"M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z",
  up:"M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z",
  down:"M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z",
  right:"M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z",
  search:"M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
  del:"M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
  place:"M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 9.5a2.5 2.5 0 0 1 0-5 2.5 2.5 0 0 1 0 5z",
  lock:"M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zM15.1 8H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z",
  play:"M8 5v14l11-7z",
  star:"M12 17.27 18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z",
  work:"M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z",
  face:"M9 11.75a1.25 1.25 0 1 0 0 2.5 1.25 1.25 0 0 0 0-2.5zm6 0a1.25 1.25 0 1 0 0 2.5 1.25 1.25 0 0 0 0-2.5zM12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8 0-.29.02-.58.05-.86 2.36-1.05 4.23-2.98 5.21-5.37C11.07 7.04 13.6 8.5 16.5 8.5c1.2 0 2.35-.25 3.4-.7.07.39.1.79.1 1.2 0 4.41-3.59 8-8 8z",
};
document.addEventListener('DOMContentLoaded', () => {
  document.querySelectorAll('i[data-i]').forEach(el => {
    const s = el.dataset.i.split(' ');
    el.outerHTML = `<svg class="i ${s[1]||''}" viewBox="0 0 24 24"><path d="${P[s[0]]}"/></svg>`;
  });
});

// Palette preview: home.html#<palette> recolours the page (used by docs/design/palette-options.html).
const PALETTES = {
  'lagoon-light': {dark:false, bg:'#F4FAF6',surf:'#E8F0EB',card:'#E2EAE5',on:'#161D1A',mute:'#3F4945',line:'#BFC9C4',outline:'#6F7975',pri:'#006C5B',onpri:'#fff',pric:'#9DF2DB',onpric:'#00201A',secc:'#E4DFFF',onsecc:'#170065',terc:'#DAE2FF',onterc:'#001946'},
  'sunset-light': {dark:false, bg:'#FFF8F5',surf:'#F8EBE5',card:'#F3E3DC',on:'#201A17',mute:'#52443C',line:'#D8C2B8',outline:'#85736A',pri:'#B3410A',onpri:'#fff',pric:'#FFDBCB',onpric:'#380D00',secc:'#FFE1B8',onsecc:'#2B1700',terc:'#FFD9E0',onterc:'#3F0016'},
  'orchid-light': {dark:false, bg:'#FBF8FF',surf:'#EFE9F7',card:'#E9E2F3',on:'#1B1B21',mute:'#48454E',line:'#CAC4D0',outline:'#7A757F',pri:'#6B3FD0',onpri:'#fff',pric:'#E8DDFF',onpric:'#230062',secc:'#FFD8F0',onsecc:'#3A0030',terc:'#D2E4FF',onterc:'#001C3A'},
  'lagoon-dark': {dark:true, bg:'#0B1412',surf:'#15201F',card:'#1D2A2A',on:'#DDE5E1',mute:'#BEC9C4',line:'#3F4945',outline:'#88938F',pri:'#6EE0C2',onpri:'#00382D',pric:'#005144',onpric:'#8FF8DC',secc:'#4434AB',onsecc:'#E4DFFF',terc:'#1D4AAE',onterc:'#DAE2FF'},
  'midnight-dark': {dark:true, bg:'#0A0E1C',surf:'#131A2E',card:'#1B2440',on:'#E1E4F2',mute:'#B4BAD0',line:'#38405A',outline:'#8A91AA',pri:'#8AB4FF',onpri:'#002E6B',pric:'#1B3F8F',onpric:'#D9E5FF',secc:'#3C3B8E',onsecc:'#E3E0FF',terc:'#00506A',onterc:'#BFEBFF'},
  'ember-dark': {dark:true, bg:'#140F0C',surf:'#1F1814',card:'#2B211B',on:'#EDE0DA',mute:'#D3C3BA',line:'#52443C',outline:'#9C8D84',pri:'#FFB59A',onpri:'#5A1C00',pric:'#7A2E10',onpric:'#FFDBCE',secc:'#6B4A00',onsecc:'#FFDEA8',terc:'#5A2A45',onterc:'#FFD8EA'},
};
(function () {
  const p = PALETTES[location.hash.slice(1)];
  if (!p) return;
  const A = {water:[170,.70],place:[24,.85],network:[218,.75],mode:[268,.65],battery:[128,.55],sound:[330,.70]};
  const hsl = hex => { const n = parseInt(hex.slice(1),16), r=(n>>16&255)/255,g=(n>>8&255)/255,b=(n&255)/255,mx=Math.max(r,g,b),mn=Math.min(r,g,b),l=(mx+mn)/2,d=mx-mn; if(!d) return [0,0,l]; const s=d/(1-Math.abs(2*l-1)); const h=mx==r?60*(((g-b)/d)%6):mx==g?60*((b-r)/d+2):60*((r-g)/d+4); return [(h+360)%360,s,l]; };
  const rgb = (h,s,l) => { h=(h%360+360)%360; const c=(1-Math.abs(2*l-1))*s,x=c*(1-Math.abs((h/60)%2-1)),m=l-c/2; const t=h<60?[c,x,0]:h<120?[x,c,0]:h<180?[0,c,x]:h<240?[0,x,c]:h<300?[x,0,c]:[c,0,x]; return '#'+t.map(v=>Math.round((v+m)*255).toString(16).padStart(2,'0')).join(''); };
  const hz = (h,to) => { let d=(to-h)%360; if(d>180)d-=360; if(d<-180)d+=360; return (h+Math.min(Math.abs(d)/2,15)*(d<0?-1:1)+360)%360; };
  const ph = hsl(p.pri)[0];
  let css = ':root{' + ['bg','surf','card','on','mute','line','outline','pri','onpri','pric','onpric','secc','onsecc','terc','onterc'].map(k => `--${k}:${p[k]}`).join(';') + '}';
  const hero = {};
  for (const [n,[hu,s]] of Object.entries(A)) {
    const h = hz(hu, ph);
    const t = p.dark ? [rgb(h,s*.55,.19), rgb(h,s,.84), rgb(h,s,.66), rgb(h,s*.85,.40)] : [rgb(h,Math.min(s,.75),.90), rgb(h,s,.22), rgb(h,s,.42), rgb(h,s,.45)];
    css += `.a-${n}{--ac:${t[0]};--on-ac:${t[1]};--st:${t[2]}}`; hero[n] = t[3];
  }
  css += `.g-indigo{background:${hero.mode}}.g-teal{background:${hero.water}}.g-grey{background:${p.dark?'#546E7A':'#546E7A'}}`;
  css += p.dark ? '.tbtn,.grant{background:#ffffff26;color:#fff}.sw::after{background:var(--onpri)}' : '';
  const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);
})();
