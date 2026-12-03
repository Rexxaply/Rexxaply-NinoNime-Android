/* Plat label rank / nameplate / kolom chat — desain ulang. Level ornamen: 1 minimal, 2 sedang, 3 megah */
function chamferPath(ctx, x, y, w, h, c) {
  ctx.beginPath(); ctx.moveTo(x + c, y); ctx.lineTo(x + w - c, y); ctx.lineTo(x + w, y + c); ctx.lineTo(x + w, y + h - c);
  ctx.lineTo(x + w - c, y + h); ctx.lineTo(x + c, y + h); ctx.lineTo(x, y + h - c); ctx.lineTo(x, y + c); ctx.closePath();
}
function ribbonPath(ctx, x, y, w, h, c) {
  const n = h * 0.32; ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x + w, y); ctx.lineTo(x + w - n, y + h / 2); ctx.lineTo(x + w, y + h); ctx.lineTo(x, y + h); ctx.lineTo(x + n, y + h / 2); ctx.closePath();
}
function innerFx(ctx, x, y, bw, bh, theme, tag, p, level) {
  const n = level >= 3 ? 16 : 8; ctx.save();
  for (let i = 0; i < n; i++) {
    const f = frac(p + i / n), px = x + ((i * 0.61803) % 1) * bw, a = Math.sin(f * Math.PI);
    if (tag(/sakura|leaves/)) { const py = y - 6 + f * (bh + 12); ctx.save(); ctx.translate(px + Math.sin(f * TAU + i) * 10, py); ctx.rotate(f * TAU + i); ctx.globalAlpha = a * 0.9; ctx.fillStyle = i % 2 ? '#F9A8D4' : '#FBCFE8'; ctx.beginPath(); ctx.ellipse(0, 0, bh * 0.05, bh * 0.028, 0, 0, TAU); ctx.fill(); ctx.restore(); }
    else if (tag(/fire|flame|magma|embers|dragonBreath|inferno|sparks/i)) { const py = y + bh - f * (bh + 8); glowDot(ctx, px + Math.sin(f * 6 + i) * 6, py, bh * 0.045 + (i % 3), i % 2 ? theme.c3 : theme.c2, a); }
    else if (tag(/frost|snow|ice/i)) { const py = y - 6 + f * (bh + 12); snowflake(ctx, px, py, bh * 0.045, f * 5 + i, '#E0F2FE', a * 0.85); }
    else if (tag(/lightning|thunder/i)) { if (i % 4 === 0) { const t = frac(p * 2 + i / n); ctx.globalAlpha = win(t, 0, 0.25); ctx.strokeStyle = theme.c3; ctx.lineWidth = 1.6; ctx.beginPath(); ctx.moveTo(px, y); ctx.lineTo(px + 8, y + bh * 0.4); ctx.lineTo(px - 4, y + bh * 0.5); ctx.lineTo(px + 6, y + bh); ctx.stroke(); ctx.globalAlpha = 1; } }
    else { const py = y + ((i * 0.37 + 0.1) % 1) * bh; const tw = Math.abs(Math.sin(p * TAU + i * 1.7)); if (i % 3 === 0) { ctx.strokeStyle = hexA(theme.c3, 0.35 * tw); ctx.lineWidth = 1; ctx.beginPath(); ctx.arc(px, py, bh * 0.05 + tw * 3, 0, TAU); ctx.stroke(); } else glowDot(ctx, px, py, 2.5 + tw * 2.5, theme.c3, 0.25 + 0.75 * tw); }
  }
  ctx.restore();
}
function rectPoint(x, y, w, h, t) { // t 0..1 keliling
  const per = 2 * (w + h); let d = t * per;
  if (d < w) return [x + d, y]; d -= w; if (d < h) return [x + w, y + d]; d -= h; if (d < w) return [x + w - d, y + h]; d -= w; return [x, y + h - d];
}
function hexA(hex, a) { const n = parseInt(hex.slice(1), 16); return `rgba(${n >> 16},${(n >> 8) & 255},${n & 255},${a})`; }

function renderPlate(ctx, w, h, kind, theme, level, p) {
  const vf = (theme.vfx || []).join(' ');
  const tag = (re) => re.test(vf);
  ctx.clearRect(0, 0, w, h);
  const isChat = kind === 'chat';
  const sideP = level >= 3 ? w * 0.1 : level === 2 ? w * 0.06 : w * 0.025;
  const topP = level >= 3 ? h * (isChat ? 0.2 : 0.32) : level === 2 ? h * 0.12 : h * 0.06;
  const botP = level >= 3 ? h * 0.1 : h * 0.06;
  const x = sideP, y = topP, bw = w - sideP * 2, bh = h - topP - botP;
  const ch = isChat ? Math.min(18, bh * 0.12) : bh * (level === 1 ? 0.22 : 0.32);
  const lw = isChat ? Math.max(3, h * 0.022) : Math.max(2.4, bh * 0.07);

  /* isi */
  ctx.save(); const SP = kind === 'label' ? ribbonPath : chamferPath;
  SP(ctx, x, y, bw, bh, ch);
  if (isChat) { const g = ctx.createLinearGradient(0, y, 0, y + bh); g.addColorStop(0, hexA(theme.c1, level === 1 ? 0.55 : 0.8)); g.addColorStop(1, hexA(theme.dark, 0.95)); ctx.fillStyle = g; }
  else if (kind === 'label') { const g = ctx.createLinearGradient(x, 0, x + bw, 0); g.addColorStop(0, level === 1 ? hexA(theme.c1, 0.9) : theme.c1); g.addColorStop(0.5, level === 1 ? hexA(theme.c2, 0.55) : theme.c2); g.addColorStop(1, level === 1 ? hexA(theme.c1, 0.9) : theme.c1); ctx.fillStyle = g; }
  else { const g = ctx.createLinearGradient(0, y, 0, y + bh); g.addColorStop(0, hexA(theme.c1, 0.95)); g.addColorStop(0.5, theme.dark); g.addColorStop(1, hexA(theme.c1, 0.85)); ctx.fillStyle = g; }
  ctx.fill(); ctx.clip();
  /* ukiran halus (hanya level >=2) */
  if (level >= 2) {
    ctx.strokeStyle = hexA(theme.c3, 0.13); ctx.lineWidth = 1;
    [0.28, 0.72].forEach((f, k) => { ctx.beginPath(); for (let i = 0; i <= 80; i++) { const xx = x + (i / 80) * bw, yy = y + bh * f + Math.sin(i / 80 * TAU * 3 + k * 1.6) * bh * 0.05; i ? ctx.lineTo(xx, yy) : ctx.moveTo(xx, yy); } ctx.stroke(); });
  }
  if (level >= 2 && isChat) chatFx(ctx, x, y, bw, bh, theme, p);
  if (level >= 2 && (isChat || kind === 'label')) innerFx(ctx, x, y, bw, bh, theme, tag, p, level);
  /* kilau satu sapuan (loop mulus) */
  const sx = x - bw * 0.3 + frac(p) * bw * 1.6;
  const sg = ctx.createLinearGradient(sx, y, sx + bw * 0.16, y + bh); sg.addColorStop(0, 'rgba(255,255,255,0)'); sg.addColorStop(0.5, `rgba(255,255,255,${level === 1 ? 0.07 : 0.14})`); sg.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = sg; ctx.fillRect(x, y, bw, bh);
  ctx.restore();

  /* bingkai logam: garis luar gelap, badan gradasi, highlight tipis, alur dalam */
  const off = document.createElement('canvas'); off.width = w; off.height = h; const o = off.getContext('2d');
  SP(o, x, y, bw, bh, ch); o.lineJoin = 'round';
  o.lineWidth = lw + 3; o.strokeStyle = 'rgba(0,0,0,.7)'; o.stroke();
  const bg = o.createLinearGradient(0, y, 0, y + bh);
  if (level === 1) { bg.addColorStop(0, theme.c2); bg.addColorStop(1, theme.c1); }
  else { bg.addColorStop(0, theme.c3); bg.addColorStop(0.3, theme.c2); bg.addColorStop(0.55, theme.c1); bg.addColorStop(0.8, theme.c2); bg.addColorStop(1, theme.c3); }
  o.lineWidth = lw; o.strokeStyle = bg; o.stroke();
  o.lineWidth = Math.max(1, lw * 0.22); o.strokeStyle = 'rgba(255,255,255,.45)'; o.stroke();
  if (level >= 2) { SP(o, x + lw * 1.1, y + lw * 1.1, bw - lw * 2.2, bh - lw * 2.2, Math.max(2, ch - lw)); o.lineWidth = 1; o.strokeStyle = hexA(theme.c3, 0.55); o.stroke(); }
  if (level >= 2) { /* sapuan kilau hanya di logam */
    o.globalCompositeOperation = 'source-atop'; const t = frac(p), cxs = x - bw * 0.2 + t * bw * 1.4;
    const lg = o.createLinearGradient(cxs - bw * 0.1, 0, cxs + bw * 0.1, 0); lg.addColorStop(0, 'rgba(255,255,255,0)'); lg.addColorStop(0.5, 'rgba(255,255,255,.85)'); lg.addColorStop(1, 'rgba(255,255,255,0)');
    o.fillStyle = lg; o.fillRect(0, 0, w, h);
  }
  ctx.save(); if (level >= 2) { ctx.shadowColor = theme.glow; ctx.shadowBlur = level >= 3 ? 10 : 5; } ctx.drawImage(off, 0, 0); ctx.restore();

  if (level < 2 || kind === 'label') return;
  const cy = y + bh / 2;
  const dark = tag(/skull|bats|tentacle|chains|scythe|cosmicEyes/);
  /* ujung plat: permata berbingkai */
  [x, x + bw].forEach((ex, i) => { gemKite(ctx, ex, cy, bh * 0.2, Math.PI / 2, theme.c3, theme.c1); });
  if (level < 3) return;

  /* ===== level 3: ornamen bertema ===== */
  ctx.save();
  if (tag(/wings|feathers|phoenix/)) {
    [-1, 1].forEach((d) => { const bx = d < 0 ? x : x + bw; for (let i = 0; i < 5; i++) { const a = (-0.62 + i * 0.3 + Math.sin(p * TAU) * 0.04); ctx.save(); ctx.translate(bx, cy); ctx.scale(d, 1); feather(ctx, 0, 0, sideP * (0.95 - i * 0.05) + bh * 0.12, -a, theme.c2, theme.c3, 0.95); ctx.restore(); } });
    /* arah bulu: ke luar */
  }
  if (tag(/crownImperial|diamonds|kabuto/)) {
    const cx = w / 2, by = y + 1, s = bh * 0.4; ctx.translate(cx, by);
    const g = ctx.createLinearGradient(0, -s, 0, 0); g.addColorStop(0, theme.c3); g.addColorStop(1, theme.c2); ctx.fillStyle = g; ctx.strokeStyle = 'rgba(0,0,0,.6)'; ctx.lineWidth = 1.4; ctx.shadowColor = theme.glow; ctx.shadowBlur = 8;
    ctx.beginPath(); ctx.moveTo(-s * 0.9, 0); ctx.lineTo(-s * 0.9, -s * 0.5); ctx.lineTo(-s * 0.45, -s * 0.2); ctx.lineTo(0, -s * 0.85); ctx.lineTo(s * 0.45, -s * 0.2); ctx.lineTo(s * 0.9, -s * 0.5); ctx.lineTo(s * 0.9, 0); ctx.closePath(); ctx.fill(); ctx.stroke();
    ctx.shadowBlur = 0; gemKite(ctx, 0, -s * 0.3, s * 0.12, 0, '#FB7185', '#7F1D1D'); ctx.setTransform(1, 0, 0, 1, 0, 0);
  } else if (tag(/halo/)) {
    ctx.strokeStyle = theme.c3; ctx.lineWidth = 2.2; ctx.shadowColor = theme.glow; ctx.shadowBlur = 10; ctx.beginPath(); ctx.ellipse(w / 2, y - 2, bh * 0.55, bh * 0.14, 0, 0, TAU); ctx.stroke();
  } else if (tag(/[Hh]orn/)) {
    [-1, 1].forEach((d) => { ctx.fillStyle = theme.c2; ctx.strokeStyle = 'rgba(0,0,0,.6)'; ctx.beginPath(); ctx.moveTo(w / 2 + d * bh * 0.2, y); ctx.quadraticCurveTo(w / 2 + d * bh * 0.7, y - bh * 0.15, w / 2 + d * bh * 0.55, y - bh * 0.5); ctx.quadraticCurveTo(w / 2 + d * bh * 0.45, y - bh * 0.2, w / 2 + d * bh * 0.1, y); ctx.fill(); ctx.stroke(); });
  } else if (tag(/skull/)) skull(ctx, w / 2, y - bh * 0.1, bh * 0.5, '#E2E8F0', theme.c3);
  ctx.restore();

  /* efek sepanjang tepi atas, hemat dan terarah */
  if (tag(/fire|flame|magma|embers|dragonBreath|inferno/i)) {
    const n = Math.round(bw / 22); for (let i = 0; i < n; i++) { const fx = x + ch + (i + 0.5) / n * (bw - ch * 2); flameTongue(ctx, fx, y + 2, -Math.PI / 2, bh * (0.3 + 0.12 * Math.sin(i * 1.9 + p * TAU * 2)), bh * 0.07, '#FFF3B0', theme.glow + 'CC', 0.8 + 0.3 * Math.sin(p * TAU * (1 + i % 3) + i)); }
  } else if (tag(/frost|snowflakes|ice/i)) {
    for (let i = 0; i < 9; i++) { const fx = x + ch + (i + 0.5) / 9 * (bw - ch * 2); ctx.fillStyle = i % 2 ? theme.c3 : theme.c2; ctx.beginPath(); ctx.moveTo(fx - bh * 0.05, y); ctx.lineTo(fx, y - bh * (0.2 + 0.1 * (i % 3))); ctx.lineTo(fx + bh * 0.05, y); ctx.fill(); }
    for (let i = 0; i < 6; i++) { const f = frac(p + i / 6); snowflake(ctx, x + ((i * 0.37 + 0.1) % 1) * bw, y - bh * 0.1 + f * bh * 1.2, bh * 0.05, f * 6, '#E0F2FE', Math.sin(f * Math.PI) * 0.8); }
  } else if (tag(/lightning|thunder/i)) {
    const t = frac(p * 2), al = win(t, 0, 0.3); if (al > 0) { ctx.save(); ctx.globalAlpha = al; ctx.strokeStyle = theme.c3; ctx.shadowColor = theme.glow; ctx.shadowBlur = 12; ctx.lineWidth = 2; ctx.beginPath(); let px = x + bw * 0.1; ctx.moveTo(px, y); for (let i = 1; i <= 8; i++) { px = x + bw * 0.1 + i * bw * 0.1; ctx.lineTo(px, y - bh * 0.05 + (i % 2 ? -1 : 1) * bh * 0.16); } ctx.stroke(); ctx.restore(); }
  } else if (tag(/sakura|leaves/)) {
    for (let i = 0; i < 7; i++) { const f = frac(p + i / 7); const px = x + ((i * 0.31 + 0.05) % 1) * bw + Math.sin(f * TAU) * 8, py = y - bh * 0.25 + f * (bh * 1.3); ctx.save(); ctx.translate(px, py); ctx.rotate(f * TAU * 2 + i); ctx.globalAlpha = Math.sin(f * Math.PI); ctx.fillStyle = i % 2 ? '#F9A8D4' : '#FBCFE8'; ctx.beginPath(); ctx.moveTo(0, 0); ctx.quadraticCurveTo(bh * 0.05, -bh * 0.04, bh * 0.1, 0); ctx.quadraticCurveTo(bh * 0.05, bh * 0.05, 0, 0); ctx.fill(); ctx.restore(); }
  } else if (tag(/nebula|galaxy|blackHole|constellation|starfield|aurora|supernova|stars/i)) {
    for (let i = 0; i < 12; i++) { const [sx2, sy2] = rectPoint(x, y, bw, bh, ((i * 0.083) + 0.02) % 1); glowDot(ctx, sx2, sy2, bh * 0.1, i % 2 ? theme.c3 : '#FFFFFF', 0.4 + 0.6 * Math.abs(Math.sin(p * TAU + i * 1.7))); }
  } else {
    for (let i = 0; i < 4; i++) { const [sx2, sy2] = rectPoint(x, y, bw, bh, frac(p + i / 4)); glowDot(ctx, sx2, sy2, bh * 0.12, theme.c3, 0.9); }
  }
}
