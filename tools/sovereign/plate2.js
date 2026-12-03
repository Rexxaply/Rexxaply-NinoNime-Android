/* Bagian-bagian plat dengan geometri tetap supaya bisa diregangkan (9-slice) di aplikasi */
const CH = { w: 560, h: 210, x: 56, y: 42, bw: 448, bh: 147 };
const LB = { w: 400, h: 100, x: 10, y: 6, bw: 380, bh: 88 };
const NP = { w: 520, h: 120, x: 14, y: 8, bw: 492, bh: 104 };

function rimOn(o, SP, g, theme, level, lw, p) {
  const { x, y, bw, bh } = g, ch = g === CH ? 17 : bh * (level === 1 ? 0.22 : 0.32);
  SP(o, x, y, bw, bh, ch); o.lineJoin = 'round';
  o.lineWidth = lw + 3; o.strokeStyle = 'rgba(0,0,0,.7)'; o.stroke();
  const bg = o.createLinearGradient(0, y, 0, y + bh);
  if (level === 1) { bg.addColorStop(0, theme.c2); bg.addColorStop(1, theme.c1); }
  else { bg.addColorStop(0, theme.c3); bg.addColorStop(0.3, theme.c2); bg.addColorStop(0.55, theme.c1); bg.addColorStop(0.8, theme.c2); bg.addColorStop(1, theme.c3); }
  o.lineWidth = lw; o.strokeStyle = bg; o.stroke();
  o.lineWidth = Math.max(1, lw * 0.22); o.strokeStyle = 'rgba(255,255,255,.45)'; o.stroke();
  if (level >= 2) { SP(o, x + lw * 1.1, y + lw * 1.1, bw - lw * 2.2, bh - lw * 2.2, Math.max(2, ch - lw)); o.lineWidth = 1; o.strokeStyle = hexA(theme.c3, 0.55); o.stroke();
    o.globalCompositeOperation = 'source-atop'; const cxs = x - bw * 0.2 + frac(p) * bw * 1.4;
    const lg = o.createLinearGradient(cxs - bw * 0.1, 0, cxs + bw * 0.1, 0); lg.addColorStop(0, 'rgba(255,255,255,0)'); lg.addColorStop(0.5, 'rgba(255,255,255,.85)'); lg.addColorStop(1, 'rgba(255,255,255,0)');
    o.fillStyle = lg; o.fillRect(0, 0, o.canvas.width, o.canvas.height); o.globalCompositeOperation = 'source-over'; }
}
function drawRim(ctx, SP, g, theme, level, p) {
  const off = document.createElement('canvas'); off.width = g.w; off.height = g.h; const o = off.getContext('2d');
  rimOn(o, SP, g, theme, level, g === CH ? 4.6 : Math.max(2.4, g.bh * 0.07), p);
  ctx.save(); if (level >= 2) { ctx.shadowColor = theme.glow; ctx.shadowBlur = level >= 3 ? 10 : 5; } ctx.drawImage(off, 0, 0); ctx.restore();
}
function fillBar(ctx, SP, g, theme, level, kind) {
  const { x, y, bw, bh } = g; const ch = bh * (level === 1 ? 0.22 : 0.32);
  SP(ctx, x, y, bw, bh, ch); const gr = ctx.createLinearGradient(kind === 'label' ? x : 0, kind === 'label' ? 0 : y, kind === 'label' ? x + bw : 0, kind === 'label' ? 0 : y + bh);
  if (kind === 'label') { gr.addColorStop(0, level === 1 ? hexA(theme.c1, 0.9) : theme.c1); gr.addColorStop(0.5, level === 1 ? hexA(theme.c2, 0.55) : theme.c2); gr.addColorStop(1, level === 1 ? hexA(theme.c1, 0.9) : theme.c1); }
  else { gr.addColorStop(0, hexA(theme.c1, 0.95)); gr.addColorStop(0.5, theme.dark); gr.addColorStop(1, hexA(theme.c1, 0.85)); }
  ctx.save(); ctx.fillStyle = gr; ctx.fill(); ctx.clip();
  if (level >= 2) { ctx.strokeStyle = hexA(theme.c3, 0.13); ctx.lineWidth = 1; [0.28, 0.72].forEach((f, k) => { ctx.beginPath(); for (let i = 0; i <= 80; i++) { const xx = x + (i / 80) * bw, yy = y + bh * f + Math.sin(i / 80 * TAU * 3 + k * 1.6) * bh * 0.05; i ? ctx.lineTo(xx, yy) : ctx.moveTo(xx, yy); } ctx.stroke(); }); }
  ctx.restore();
}
function renderBar(ctx, kind, theme, level, p) {
  const g = kind === 'label' ? LB : NP, SP = kind === 'label' ? ribbonPath : chamferPath; ctx.clearRect(0, 0, g.w, g.h);
  fillBar(ctx, SP, g, theme, level, kind);
  if (kind === 'label' && level >= 2) { ctx.save(); SP(ctx, g.x, g.y, g.bw, g.bh, 0); ctx.clip(); innerFx(ctx, g.x, g.y, g.bw, g.bh, theme, (re) => re.test((theme.vfx || []).join(' ')), p, 2); ctx.restore(); }
  drawRim(ctx, SP, g, theme, level, p);
}
function renderChatPart(ctx, part, theme, level, p) {
  const g = CH, vf = (theme.vfx || []).join(' '), tag = (re) => re.test(vf); ctx.clearRect(0, 0, g.w, g.h);
  const { x, y, bw, bh } = g, cy = y + bh / 2, sideP = x;
  if (part === 'frame') {
    drawRim(ctx, chamferPath, g, theme, level, p);
    if (level >= 3) {
      if (tag(/fire|flame|magma|embers|dragonBreath|inferno/i)) { const n = Math.round(bw / 22); for (let i = 0; i < n; i++) { const fx = x + 18 + (i + 0.5) / n * (bw - 36); flameTongue(ctx, fx, y + 2, -Math.PI / 2, bh * (0.2 + 0.08 * Math.sin(i * 1.9 + p * TAU * 2)), bh * 0.05, '#FFF3B0', theme.glow + 'CC', 0.8 + 0.3 * Math.sin(p * TAU * (1 + i % 3) + i)); } }
    }
  } else if (part === 'orn') {
    if (level < 2) return;
    [x, x + bw].forEach((ex) => gemKite(ctx, ex, cy, bh * 0.14, Math.PI / 2, theme.c3, theme.c1));
    if (level < 3) return;
    ctx.save();
    if (tag(/wings|feathers|phoenix/)) [-1, 1].forEach((d) => { const bx = d < 0 ? x : x + bw; for (let i = 0; i < 5; i++) { const a = -0.62 + i * 0.3 + Math.sin(p * TAU) * 0.04; ctx.save(); ctx.translate(bx, cy); ctx.scale(d, 1); feather(ctx, 0, 0, sideP * (0.9 - i * 0.05), -a, theme.c2, theme.c3, 0.95); ctx.restore(); } });
    if (tag(/crownImperial|diamonds|kabuto/)) {
      const s = bh * 0.3; ctx.translate(g.w / 2, y + 1);
      const gr = ctx.createLinearGradient(0, -s, 0, 0); gr.addColorStop(0, theme.c3); gr.addColorStop(1, theme.c2); ctx.fillStyle = gr; ctx.strokeStyle = 'rgba(0,0,0,.6)'; ctx.lineWidth = 1.4; ctx.shadowColor = theme.glow; ctx.shadowBlur = 8;
      ctx.beginPath(); ctx.moveTo(-s * 0.9, 0); ctx.lineTo(-s * 0.9, -s * 0.5); ctx.lineTo(-s * 0.45, -s * 0.2); ctx.lineTo(0, -s * 0.85); ctx.lineTo(s * 0.45, -s * 0.2); ctx.lineTo(s * 0.9, -s * 0.5); ctx.lineTo(s * 0.9, 0); ctx.closePath(); ctx.fill(); ctx.stroke();
      ctx.shadowBlur = 0; gemKite(ctx, 0, -s * 0.3, s * 0.12, 0, '#FB7185', '#7F1D1D');
    } else if (tag(/[Hh]orn/)) [-1, 1].forEach((d) => { ctx.fillStyle = theme.c2; ctx.strokeStyle = 'rgba(0,0,0,.6)'; ctx.beginPath(); ctx.moveTo(g.w / 2 + d * bh * 0.14, y); ctx.quadraticCurveTo(g.w / 2 + d * bh * 0.5, y - bh * 0.08, g.w / 2 + d * bh * 0.4, y - bh * 0.25); ctx.quadraticCurveTo(g.w / 2 + d * bh * 0.3, y - bh * 0.1, g.w / 2 + d * bh * 0.07, y); ctx.fill(); ctx.stroke(); });
    ctx.restore();
  } else if (part === 'fx') {
    if (level < 2) return; ctx.save(); chamferPath(ctx, x, y, bw, bh, 17); ctx.clip();
    innerFx(ctx, x, y, bw, bh, theme, tag, p, level); chatFx(ctx, x, y, bw, bh, theme, p); ctx.restore();
  }
}
