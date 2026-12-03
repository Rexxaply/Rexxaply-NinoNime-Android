const TAU = Math.PI * 2;

    function seededRand(seed) {
      let s = Math.sin(seed * 12.9898 + 78.233) * 43758.5453;
      return s - Math.floor(s);
    }

    const RANK_CATALOG = [
      {
        id: 'rank-peasant', tier: 1, name: 'Peasant', level: 'Lv. 1–12', icon: '🌿',
        desc: 'Bingkai kayu tua bertekstur gelap, paku keling besi tempa, lilitan tali rami, dedaunan gugur melayang & kunang-kunang hangat.',
        c1: '#5C4033', c2: '#8B6548', c3: '#D4A373', glow: '#FBBF24', dark: '#1C1410',
        vfx: ['woodRivets', 'leaves', 'fireflies']
      },
      {
        id: 'rank-apprentice', tier: 2, name: 'Apprentice', level: 'Lv. 13–24', icon: '✦',
        desc: 'Batu tulis ukir kuno, rune mana biru cyan bercahaya, debu kristal arcane mengorbit, cincin pulsa sihir & kabut tipis.',
        c1: '#1E3A5F', c2: '#38BDF8', c3: '#E0F2FE', glow: '#06B6D4', dark: '#0B1524',
        vfx: ['runes', 'crystals', 'mist', 'orbitDust']
      },
      {
        id: 'rank-adventure', tier: 3, name: 'Adventure', level: 'Lv. 25–36', icon: '🧭',
        desc: 'Perunggu antik & kompas penjelajah, sayap bulu perunggu di samping, cincin astrolab peta bintang berputar & garis angin emas.',
        c1: '#78350F', c2: '#D97706', c3: '#FDE68A', glow: '#F59E0B', dark: '#1A1108',
        vfx: ['wingsBronze', 'astrolabe', 'sparks', 'windStreaks']
      },
      {
        id: 'rank-fighter', tier: 4, name: 'Fighter', level: 'Lv. 37–49', icon: '⚔',
        desc: 'Baja damaskus hitam berduri, pedang kembar bersilang berbekas tempur, percikan bunga api tempaan & tebasan aura merah crimson.',
        c1: '#27272A', c2: '#94A3B8', c3: '#F43F5E', glow: '#E11D48', dark: '#110B0E',
        vfx: ['spikes', 'crossedSwords', 'slashes', 'embers']
      },
      {
        id: 'rank-paladin', tier: 5, name: 'Paladin', level: 'Lv. 50–62', icon: '⚜',
        desc: 'Zirah suci putih-platinum & emas 24k, sayap seraphim mengepak elegan, lingkaran halo suci berputar & pancaran sinar ilahi.',
        c1: '#CBD5E1', c2: '#F2B33D', c3: '#FFFBEB', glow: '#FDE047', dark: '#141722',
        vfx: ['wingsSeraph', 'halo', 'sunburst', 'feathers']
      },
      {
        id: 'rank-archmage', tier: 6, name: 'Archmage', level: 'Lv. 63–74', icon: '❖',
        desc: 'Obsidian gelap & batu kecubung ungu mistis, 3 lingkaran sigil rune berputar berlawanan, petir mana ungu & pusaran nebula.',
        c1: '#3B0764', c2: '#A855F7', c3: '#F5D0FE', glow: '#C084FC', dark: '#11071C',
        vfx: ['tripleRunes', 'lightning', 'crystals', 'nebula']
      },
      {
        id: 'rank-hero', tier: 7, name: 'Hero of Legend', level: 'Lv. 75–87', icon: '👑',
        desc: 'Mahkota kekaisaran emas mitos & rubi merah, sayap filigri phoenix emas lebar mengepak, ledakan sunburst & hujan bintang jatuh.',
        c1: '#B45309', c2: '#F2B33D', c3: '#FEF08A', glow: '#F43F5E', dark: '#1A0D0A',
        vfx: ['crownImperial', 'wingsPhoenix', 'sunburst', 'aurora', 'shootingStars']
      },
      {
        id: 'rank-dragon', tier: 8, name: 'Dragon Emperor', level: 'Lv. 88–99', icon: '🐉',
        desc: 'Naga kaisar obsidian & emas meleleh melilit bingkai, mata naga merah menyala, mahkota tanduk naga, semburan api naga ganas & badai bara.',
        c1: '#18181B', c2: '#F2B33D', c3: '#FF5722', glow: '#E0242B', dark: '#140808',
        vfx: ['dragonBreath', 'dragonHorns', 'magmaCracks', 'embers', 'shockwave']
      }
    ];

    const SPECIAL_CATALOG = [
      { id: 1, name: 'Abyssal Bone Sovereign', cat: 'Mengerikan', icon: '💀', desc: 'Tengkorak terukir, duri tulang rusuk, api jiwa hijau nekromansi, kabut arwah & percikan roh.', c1: '#334155', c2: '#CBD5E1', c3: '#34D399', glow: '#10B981', dark: '#0A1412', vfx: ['skulls', 'spikes', 'mist', 'embers'] },
      { id: 2, name: 'Blood Moon Vampire Lord', cat: 'Mengerikan', icon: '🩸', desc: 'Menara gotik crimson, tetesan darah rubi jatuh, kelelawar bayangan terbang melingkar & gerhana bulan darah.', c1: '#450A0A', c2: '#E11D48', c3: '#FDA4AF', glow: '#BE123C', dark: '#160508', vfx: ['bloodDrips', 'bats', 'eclipse', 'mist'] },
      { id: 3, name: 'Eldritch Void Tentacle', cat: 'Mengerikan', icon: '👁', desc: 'Tentakel gelap menggeliat di tepi bingkai, mata kosmik berkedip menyala, spora bioluminesensi & distorsi ruang.', c1: '#1E1B4B', c2: '#7E22CE', c3: '#2DD4BF', glow: '#A855F7', dark: '#0B0818', vfx: ['tentacles', 'cosmicEyes', 'orbitDust', 'nebula'] },
      { id: 4, name: 'Cursed Reaper Scythe', cat: 'Mengerikan', icon: '⚰', desc: 'Sabit maut obsidian kembar, rantai besi berayun, kobaran api hantu ungu-hitam & tebasan bayangan.', c1: '#18181B', c2: '#6366F1', c3: '#E0E7FF', glow: '#7C3AED', dark: '#0B0A14', vfx: ['scythes', 'chains', 'slashes', 'mist'] },
      { id: 5, name: 'Hellfire Demon Overlord', cat: 'Mengerikan', icon: '🔥', desc: 'Tanduk iblis vulkanik retak, letusan api neraka ganas, urat magma menyala, bara dan abu mengepul.', c1: '#271313', c2: '#EA580C', c3: '#FEF08A', glow: '#DC2626', dark: '#180707', vfx: ['dragonHorns', 'magmaCracks', 'fireRing', 'embers'] },
      { id: 6, name: 'Crimson Inferno Dragon', cat: 'Megah', icon: '🐉', desc: 'Naga sisik logam merah-emas dengan rahang menyemburkan aliran api naga 360° dan pusaran bara membara.', c1: '#7F1D1D', c2: '#F2B33D', c3: '#FB923C', glow: '#E0242B', dark: '#1A0808', vfx: ['dragonBreath', 'spikes', 'embers', 'shockwave'] },
      { id: 7, name: 'Seraphim Celestial Wings', cat: 'Megah', icon: '🪽', desc: 'Sayap malaikat emas-putih berlapis mengepak megah, halo geometri sakral berputar, bulu cahaya & lens flare.', c1: '#E2E8F0', c2: '#F2B33D', c3: '#FFFBEB', glow: '#FDE047', dark: '#131620', vfx: ['wingsSeraph', 'halo', 'sunburst', 'feathers'] },
      { id: 8, name: 'Thunder Emperor Raijin', cat: 'Seru & Ramai', icon: '⚡', desc: 'Gendang petir taiko mengorbit, sambaran petir tegangan tinggi bercabang cyan-putih, awan badai & cincin listrik.', c1: '#0F172A', c2: '#22D3EE', c3: '#FACC15', glow: '#06B6D4', dark: '#07121E', vfx: ['taikoDrums', 'lightning', 'shockwave', 'sparks'] },
      { id: 9, name: 'Absolute Zero Frost Monarch', cat: 'Megah', icon: '❄', desc: 'Puncak es kristal tajam refraktif, pusaran badai salju & serpihan es tajam, kilau berlian beku.', c1: '#0C4A6E', c2: '#38BDF8', c3: '#F0F9FF', glow: '#7DD3FC', dark: '#07131F', vfx: ['frostShards', 'snowflakes', 'crystals', 'orbitDust'] },
      { id: 10, name: 'Imperial Diamond Crown', cat: 'Mewah', icon: '👑', desc: 'Mahkota barok emas 24k berat, permata berlian & safir berkilau, filigri kerajaan, sapuan kilau mewah & bokeh emas.', c1: '#92400E', c2: '#F2B33D', c3: '#E0F2FE', glow: '#FDE047', dark: '#17120A', vfx: ['crownImperial', 'diamonds', 'sunburst', 'orbitDust'] },
      { id: 11, name: 'Pharaoh Solar Dynasty', cat: 'Mewah', icon: '☀', desc: 'Tudung kobra emas Mesir & lapis lazuli, cakram matahari Ra berpijar, pusaran pasir emas & hieroglif bercahaya.', c1: '#1E3A8A', c2: '#F2B33D', c3: '#FEF08A', glow: '#F59E0B', dark: '#12101A', vfx: ['solarDisk', 'runes', 'sunburst', 'embers'] },
      { id: 12, name: 'Royal Sakura Shogun', cat: 'Mewah', icon: '🌸', desc: 'Tanduk kabuto samurai emas-hitam mengilap, kilatan pedang katana, badai kelopak sakura & pita sutra merah-emas.', c1: '#18181B', c2: '#F472B6', c3: '#F2B33D', glow: '#EC4899', dark: '#180D14', vfx: ['kabuto', 'slashes', 'sakura', 'sparks'] },
      { id: 13, name: 'Black Hole Event Horizon', cat: 'Megah', icon: '🕳', desc: 'Piringan akresi relativistik oranye-ungu menyala, cincin lensa gravitasi, puing kosmik mengorbit & warp bintang.', c1: '#09090B', c2: '#F97316', c3: '#A855F7', glow: '#EA580C', dark: '#07060C', vfx: ['blackHole', 'orbitDust', 'shockwave', 'nebula'] },
      { id: 14, name: 'Cyber-Mecha Quantum Core', cat: 'Seru & Ramai', icon: '🤖', desc: 'Pelat zirah titanium futuristik, HUD reticle neon cyan-magenta berputar, scanline laser, percikan glitch & plasma.', c1: '#1E293B', c2: '#22D3EE', c3: '#EC4899', glow: '#06B6D4', dark: '#08101C', vfx: ['mechaHUD', 'lightning', 'sparks', 'shockwave'] },
      { id: 15, name: 'Prismatic Supernova Spectrum', cat: 'Seru & Ramai', icon: '💎', desc: 'Cincin prisma kristal pecah, pancaran sinar spektrum pelangi kromatik, pecahan kristal mengorbit & starburst.', c1: '#312E81', c2: '#EC4899', c3: '#38BDF8', glow: '#F59E0B', dark: '#0E0B1C', vfx: ['aurora', 'crystals', 'sunburst', 'orbitDust'] },
      { id: 16, name: 'Golden Phoenix Rebirth', cat: 'Megah', icon: '🦅', desc: 'Sayap phoenix api keemasan membentang mengepak, pusaran api vermilion, bulu api melayang & pulsa solar.', c1: '#9A3412', c2: '#F2B33D', c3: '#FEF08A', glow: '#F97316', dark: '#1A0B07', vfx: ['wingsPhoenix', 'fireRing', 'feathers', 'embers'] },
      { id: 17, name: 'Nine-Tailed Kitsune Spirit', cat: 'Seru & Ramai', icon: '🦊', desc: 'Sembilan ekor api rubah spektral melambai, jimat emas melayang, bola roh cyan-rose & kabut mistis.', c1: '#881337', c2: '#FDA4AF', c3: '#38BDF8', glow: '#F43F5E', dark: '#170910', vfx: ['kitsuneTails', 'spiritOrbs', 'mist', 'orbitDust'] },
      { id: 18, name: 'Leviathan Deep Sea Tempest', cat: 'Mengerikan', icon: '🌊', desc: 'Gelombang samudra gelap menghantam, sirip naga laut bioluminesensi, pusaran air & petir laut dalam.', c1: '#0C4A6E', c2: '#14B8A6', c3: '#99F6E4', glow: '#0284C7', dark: '#06131C', vfx: ['seaFins', 'lightning', 'mist', 'orbitDust'] },
      { id: 19, name: 'Venomous Toxic Biohazard', cat: 'Mengerikan', icon: '☣', desc: 'Baja berkarat gelap, tetesan cairan asam radioaktif hijau menyala, kepulan gas beracun & cincin bahaya berdenyut.', c1: '#1E291B', c2: '#84CC16', c3: '#BEF264', glow: '#65A30D', dark: '#0B1208', vfx: ['toxicDrips', 'mist', 'spikes', 'shockwave'] },
      { id: 20, name: 'Astral Galaxy Empress', cat: 'Mewah', icon: '🌌', desc: 'Awan nebula luar angkasa berputar, planet bercincin mengorbit, filigri konstelasi emas, meteor jatuh & hujan debu bintang.', c1: '#1E1B4B', c2: '#818CF8', c3: '#F2B33D', glow: '#6366F1', dark: '#090818', vfx: ['nebula', 'astrolabe', 'shootingStars', 'orbitDust'] }
    ];

    /* =========================================================================
       3. HIGH-CRAFT PROCEDURAL PBR-STYLE CANVAS 2D VFX ENGINE (100% DETERMINISTIC)
       ========================================================================= */
    function drawRoundedRectPath(ctx, x, y, w, h, r) {
      const rr = Math.min(r, w / 2, h / 2);
      ctx.beginPath();
      ctx.moveTo(x + rr, y);
      ctx.arcTo(x + w, y, x + w, y + h, rr);
      ctx.arcTo(x + w, y + h, x, y + h, rr);
      ctx.arcTo(x, y + h, x, y, rr);
      ctx.arcTo(x, y, x + w, y, rr);
      ctx.closePath();
    }

    function drawMetallicStroke(ctx, cx, cy, r, thickness, c1, c2, c3, p) {
      const grad = ctx.createLinearGradient(cx - r, cy - r, cx + r, cy + r);
      const shift = (Math.sin(p * TAU) + 1) * 0.22;
      grad.addColorStop(0, c1);
      grad.addColorStop(Math.min(0.45, 0.2 + shift), c2);
      grad.addColorStop(Math.min(0.75, 0.5 + shift), c3);
      grad.addColorStop(0.82, c2);
      grad.addColorStop(1, c1);

      ctx.save();
      ctx.lineWidth = thickness;
      ctx.strokeStyle = grad;
      ctx.beginPath();
      ctx.arc(cx, cy, r, 0, TAU);
      ctx.stroke();

      // Inner bevel highlight
      ctx.lineWidth = Math.max(1.5, thickness * 0.16);
      ctx.strokeStyle = 'rgba(255,255,255,0.45)';
      ctx.beginPath();
      ctx.arc(cx, cy, r - thickness * 0.36, 0, TAU);
      ctx.stroke();

      // Outer deep rim
      ctx.lineWidth = Math.max(1.5, thickness * 0.14);
      ctx.strokeStyle = 'rgba(0,0,0,0.65)';
      ctx.beginPath();
      ctx.arc(cx, cy, r + thickness * 0.44, 0, TAU);
      ctx.stroke();
      ctx.restore();
    }

    function drawBranchingLightning(ctx, x1, y1, x2, y2, color, p, seed, depth = 1) {
      const steps = 6;
      ctx.save();
      ctx.strokeStyle = color;
      ctx.shadowColor = color;
      ctx.shadowBlur = 14;
      ctx.lineCap = 'round';
      ctx.lineWidth = depth === 1 ? 2.6 : 1.3;
      ctx.beginPath();
      ctx.moveTo(x1, y1);
      const phaseTick = Math.floor(p * 12);
      for (let i = 1; i < steps; i++) {
        const t = i / steps;
        const bx = x1 + (x2 - x1) * t;
        const by = y1 + (y2 - y1) * t;
        const jitter = (seededRand(seed + i * 13 + phaseTick * 7) - 0.5) * 28;
        const nx = -(y2 - y1) / Math.hypot(x2 - x1, y2 - y1);
        const ny = (x2 - x1) / Math.hypot(x2 - x1, y2 - y1);
        ctx.lineTo(bx + nx * jitter, by + ny * jitter);
      }
      ctx.lineTo(x2, y2);
      ctx.stroke();

      ctx.strokeStyle = '#FFFFFF';
      ctx.lineWidth = depth === 1 ? 1.1 : 0.6;
      ctx.stroke();
      ctx.restore();
    }

    
    
    function drawImperialCrown(ctx, cx, cy, r, p, c1, c2, c3, gemColor) {
      ctx.save();
      ctx.translate(cx, cy - r * 1.04 + Math.sin(p * TAU) * 3);
      const cw = r * 0.92;
      const ch = r * 0.48;
      const g = ctx.createLinearGradient(-cw * 0.5, -ch, cw * 0.5, ch * 0.3);
      g.addColorStop(0, c1);
      g.addColorStop(0.4, c2);
      g.addColorStop(0.65, c3);
      g.addColorStop(1, c1);

      ctx.fillStyle = g;
      ctx.shadowColor = c2;
      ctx.shadowBlur = 12;
      ctx.beginPath();
      ctx.moveTo(-cw * 0.48, ch * 0.25);
      ctx.lineTo(-cw * 0.56, -ch * 0.45);
      ctx.lineTo(-cw * 0.24, -ch * 0.08);
      ctx.lineTo(0, -ch * 0.85);
      ctx.lineTo(cw * 0.24, -ch * 0.08);
      ctx.lineTo(cw * 0.56, -ch * 0.45);
      ctx.lineTo(cw * 0.48, ch * 0.25);
      ctx.closePath();
      ctx.fill();
      ctx.strokeStyle = '#FFFBEB';
      ctx.lineWidth = 1.4;
      ctx.stroke();

      // Faceted Gems
      [-0.26, 0, 0.26].forEach((ox, idx) => {
        ctx.fillStyle = idx === 1 ? gemColor : '#38BDF8';
        ctx.beginPath();
        ctx.arc(cw * ox, idx === 1 ? -ch * 0.08 : ch * 0.04, idx === 1 ? ch * 0.16 : ch * 0.1, 0, TAU);
        ctx.fill();
      });
      ctx.restore();
    }

    function draw3DOrbitParticles(ctx, cx, cy, r, p, color, count, layer, seedBase) {
      ctx.save();
      for (let i = 0; i < count; i++) {
        const seed = seedBase + i * 19.3;
        const speed = 1 + Math.floor(seededRand(seed) * 2);
        const angle = (seededRand(seed + 1) * TAU) + p * TAU * speed;
        const z = Math.sin(angle);
        const isFront = z >= 0;
        if ((layer === 'front' && !isFront) || (layer === 'back' && isFront)) continue;

        const radX = r * (1.05 + seededRand(seed + 2) * 0.36);
        const radY = r * (0.95 + seededRand(seed + 3) * 0.32);
        const x = cx + Math.cos(angle) * radX;
        const y = cy + Math.sin(angle + seededRand(seed + 4)) * radY;
        const sz = (1.8 + seededRand(seed + 5) * 3.4) * (0.75 + (z + 1) * 0.35);

        ctx.globalAlpha = 0.45 + (z + 1) * 0.28;
        ctx.fillStyle = i % 3 === 0 ? '#FFFFFF' : color;
        ctx.shadowColor = color;
        ctx.shadowBlur = 10;
        ctx.beginPath();
        ctx.arc(x, y, sz, 0, TAU);
        ctx.fill();
      }
      ctx.restore();
    }

    function drawThemeVFXLayer(ctx, cx, cy, r, theme, p, pass) {
      const vfx = theme.vfx || [];
      const seedBase = (typeof theme.id === 'number' ? theme.id : theme.tier * 31) * 100;

      if (pass === 'back') {
        // Ambient volumetric glow aura behind frame
        const ag = ctx.createRadialGradient(cx, cy, r * 0.72, cx, cy, r * 1.48);
        ag.addColorStop(0, 'rgba(0,0,0,0)');
        ag.addColorStop(0.55, theme.glow + '38');
        ag.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.fillStyle = ag;
        ctx.beginPath();
        ctx.arc(cx, cy, r * 1.48, 0, TAU);
        ctx.fill();

        if (vfx.includes('sunburst') || vfx.includes('aurora')) {
          ctx.save();
          ctx.translate(cx, cy);
          ctx.rotate(p * TAU * 0.5);
          const rays = 16;
          for (let i = 0; i < rays; i++) {
            ctx.rotate(TAU / rays);
            const rg = ctx.createLinearGradient(0, r * 0.8, 0, r * 1.48);
            const col = vfx.includes('aurora') ? `hsl(${(i * 22 + p * 360) % 360}, 90%, 65%)` : theme.c3;
            rg.addColorStop(0, col);
            rg.addColorStop(1, 'rgba(0,0,0,0)');
            ctx.fillStyle = rg;
            ctx.globalAlpha = 0.28 + Math.sin(p * TAU * 2 + i) * 0.12;
            ctx.beginPath();
            ctx.moveTo(-r * 0.05, r * 0.85);
            ctx.lineTo(0, r * 1.48);
            ctx.lineTo(r * 0.05, r * 0.85);
            ctx.fill();
          }
          ctx.restore();
        }

        if (vfx.includes('wingsSeraph')) drawOrnateWings(ctx, cx, cy, r, p, theme.c1, theme.c2, theme.c3, 'seraph');
        if (vfx.includes('wingsPhoenix')) drawOrnateWings(ctx, cx, cy, r, p, '#9A3412', '#F2B33D', '#FEF08A', 'phoenix');
        if (vfx.includes('wingsBronze')) drawOrnateWings(ctx, cx, cy, r, p, '#78350F', '#D97706', '#FDE68A', 'bronze');

        if (vfx.includes('blackHole') || vfx.includes('nebula')) {
          ctx.save();
          ctx.translate(cx, cy);
          ctx.rotate(p * TAU);
          for (let k = 0; k < 3; k++) {
            ctx.strokeStyle = k % 2 === 0 ? theme.c2 : theme.c3;
            ctx.globalAlpha = 0.35;
            ctx.lineWidth = r * 0.08;
            ctx.beginPath();
            ctx.ellipse(0, 0, r * (1.28 + k * 0.06), r * (0.98 + k * 0.04), k * 0.9, 0, TAU);
            ctx.stroke();
          }
          ctx.restore();
        }

        if (vfx.includes('kitsuneTails')) {
          for (let i = 0; i < 9; i++) {
            const baseA = Math.PI * 0.12 + (i / 8) * Math.PI * 0.76;
            const wave = Math.sin(p * TAU + i * 0.7) * 0.12;
            ctx.save();
            ctx.translate(cx + Math.cos(baseA) * r * 0.95, cy + Math.sin(baseA) * r * 0.95);
            ctx.rotate(baseA + wave);
            const tg = ctx.createLinearGradient(0, 0, r * 0.58, 0);
            tg.addColorStop(0, '#FFF1F2');
            tg.addColorStop(0.65, theme.c2);
            tg.addColorStop(1, theme.c3);
            ctx.fillStyle = tg;
            ctx.beginPath();
            ctx.moveTo(0, -r * 0.06);
            ctx.quadraticCurveTo(r * 0.35, -r * 0.14, r * 0.58, 0);
            ctx.quadraticCurveTo(r * 0.35, r * 0.14, 0, r * 0.06);
            ctx.fill();
            ctx.restore();
          }
        }

        draw3DOrbitParticles(ctx, cx, cy, r, p, theme.glow, 18, 'back', seedBase);
      }

      if (pass === 'front') {
        if (vfx.includes('runes') || vfx.includes('tripleRunes') || vfx.includes('astrolabe')) {
          const rings = vfx.includes('tripleRunes') ? 3 : 1;
          for (let k = 0; k < rings; k++) {
            ctx.save();
            ctx.translate(cx, cy);
            ctx.rotate(p * TAU * (k % 2 === 0 ? 1 : -1));
            ctx.strokeStyle = k === 1 ? theme.c3 : theme.glow;
            ctx.globalAlpha = 0.65;
            ctx.lineWidth = 1.6;
            ctx.setLineDash([8, 6]);
            ctx.beginPath();
            ctx.arc(0, 0, r * (1.14 + k * 0.08), 0, TAU);
            ctx.stroke();
            ctx.setLineDash([]);
            for (let n = 0; n < 8; n++) {
              const a = (n / 8) * TAU;
              ctx.fillStyle = theme.c3;
              ctx.beginPath();
              ctx.arc(Math.cos(a) * r * (1.14 + k * 0.08), Math.sin(a) * r * (1.14 + k * 0.08), 3, 0, TAU);
              ctx.fill();
            }
            ctx.restore();
          }
        }

        if (vfx.includes('spikes') || vfx.includes('frostShards') || vfx.includes('crystals')) {
          const cnt = 12;
          for (let i = 0; i < cnt; i++) {
            const a = (i / cnt) * TAU;
            const len = r * (i % 2 === 0 ? 0.32 : 0.21) * (1 + Math.sin(p * TAU + i) * 0.08);
            ctx.save();
            ctx.translate(cx + Math.cos(a) * r * 1.04, cy + Math.sin(a) * r * 1.04);
            ctx.rotate(a);
            ctx.fillStyle = i % 2 === 0 ? theme.c2 : theme.c3;
            ctx.shadowColor = theme.glow;
            ctx.shadowBlur = 8;
            ctx.beginPath();
            ctx.moveTo(0, -r * 0.055);
            ctx.lineTo(len, 0);
            ctx.lineTo(0, r * 0.055);
            ctx.closePath();
            ctx.fill();
            ctx.restore();
          }
        }

        if (vfx.includes('dragonHorns')) {
          [-1, 1].forEach((dir) => {
            ctx.save();
            ctx.strokeStyle = theme.c2;
            ctx.lineWidth = r * 0.08;
            ctx.lineCap = 'round';
            ctx.shadowColor = theme.glow;
            ctx.shadowBlur = 10;
            ctx.beginPath();
            ctx.moveTo(cx + dir * r * 0.55, cy - r * 0.85);
            ctx.quadraticCurveTo(cx + dir * r * 1.12, cy - r * 1.15, cx + dir * r * 0.86, cy - r * 1.44);
            ctx.stroke();
            ctx.restore();
          });
        }

        if (vfx.includes('dragonBreath')) drawDragonHeadAndFire(ctx, cx, cy, r, p, theme.c1, theme.c2, theme.glow);
        if (vfx.includes('crownImperial')) drawImperialCrown(ctx, cx, cy, r, p, theme.c1, theme.c2, theme.c3, '#E11D48');

        if (vfx.includes('halo') || vfx.includes('solarDisk')) {
          ctx.save();
          ctx.translate(cx, cy - r * 1.12);
          ctx.strokeStyle = theme.c3;
          ctx.lineWidth = 3;
          ctx.shadowColor = theme.glow;
          ctx.shadowBlur = 14;
          ctx.beginPath();
          ctx.ellipse(0, 0, r * 0.46, r * 0.13, 0, 0, TAU);
          ctx.stroke();
          ctx.restore();
        }

        if (vfx.includes('lightning')) {
          for (let i = 0; i < 4; i++) {
            const a1 = (i / 4) * TAU + p * TAU;
            const a2 = a1 + 1.1;
            drawBranchingLightning(
              ctx,
              cx + Math.cos(a1) * r * 1.08, cy + Math.sin(a1) * r * 1.08,
              cx + Math.cos(a2) * r * 1.12, cy + Math.sin(a2) * r * 1.12,
              theme.c2, p, seedBase + i * 33
            );
          }
        }

        if (vfx.includes('bloodDrips') || vfx.includes('toxicDrips')) {
          for (let i = 0; i < 6; i++) {
            const x = cx + (i - 2.5) * r * 0.34;
            const dropP = (p + i * 0.17) % 1;
            const y = cy + r * 0.92 + dropP * r * 0.42;
            ctx.fillStyle = vfx.includes('bloodDrips') ? '#E11D48' : '#84CC16';
            ctx.globalAlpha = 1 - dropP;
            ctx.beginPath();
            ctx.arc(x, y, 4.5, 0, TAU);
            ctx.fill();
          }
          ctx.globalAlpha = 1;
        }

        if (vfx.includes('mechaHUD')) {
          ctx.save();
          ctx.translate(cx, cy);
          ctx.rotate(-p * TAU);
          ctx.strokeStyle = theme.c2;
          ctx.lineWidth = 2.5;
          for (let i = 0; i < 4; i++) {
            const a = i * Math.PI * 0.5;
            ctx.beginPath();
            ctx.arc(0, 0, r * 1.2, a - 0.28, a + 0.28);
            ctx.stroke();
          }
          ctx.restore();
        }

        if (vfx.includes('shockwave')) {
          const sw = p;
          ctx.save();
          ctx.strokeStyle = theme.glow;
          ctx.globalAlpha = (1 - sw) * 0.55;
          ctx.lineWidth = 3 * (1 - sw) + 1;
          ctx.beginPath();
          ctx.arc(cx, cy, r * (1.02 + sw * 0.38), 0, TAU);
          ctx.stroke();
          ctx.restore();
        }

        // Front 3D particles & glowing sparks
        draw3DOrbitParticles(ctx, cx, cy, r, p, theme.c3, 22, 'front', seedBase + 50);
      }
    }

    /* =========================================================================
       4. MASTER DETERMINISTIC RENDERER (AVATAR, RANK LABEL, NAMEPLATE, CHAT FRAME)
       ========================================================================= */
    function renderAsset(ctx, w, h, assetConfig, progress, options = {}) {
      const { theme, type } = assetConfig;
      const bgMode = options.bgMode || 'transparent';
      const cleanExport = !!options.cleanExport;
      const showAvatar = options.showAvatar !== undefined ? options.showAvatar : true;
      const avatarImg = options.avatarImg || null;
      const username = options.username || 'Rexxaply';
      const chatText = options.chatText || 'Selamat datang di Sovereign Realm! Efeknya aktif penuh.';

      ctx.clearRect(0, 0, w, h);

      if (bgMode === 'dark') {
        ctx.fillStyle = '#0B1018';
        ctx.fillRect(0, 0, w, h);
      } else if (bgMode === 'green') {
        ctx.fillStyle = '#00FF00';
        ctx.fillRect(0, 0, w, h);
      } else if (bgMode === 'magenta') {
        ctx.fillStyle = '#FF00FF';
        ctx.fillRect(0, 0, w, h);
      }

      if (type === 'avatar') {
        const cx = w / 2;
        const cy = h / 2;
        const r = Math.min(w, h) * 0.27;
        const holeR = r * 0.87;

        // 1. Back VFX Layer
        drawThemeVFXLayer(ctx, cx, cy, r, theme, progress, 'back');

        // 2. Avatar Photo (if enabled & not cleanExport)
        if (!cleanExport && showAvatar && avatarImg && avatarImg.complete) {
          ctx.save();
          ctx.beginPath();
          ctx.arc(cx, cy, holeR, 0, TAU);
          ctx.clip();
          ctx.drawImage(avatarImg, cx - holeR, cy - holeR, holeR * 2, holeR * 2);
          ctx.restore();
        }

        // 3. Sculpted PBR Metallic Bezel Ring
        drawRingPlus(ctx, cx, cy, r, theme, progress);

        // 4. Clean center punch-out when cleanExport or no avatar
        if (cleanExport || !showAvatar) {
          ctx.save();
          ctx.globalCompositeOperation = 'destination-out';
          ctx.beginPath();
          ctx.arc(cx, cy, holeR, 0, TAU);
          ctx.fill();
          ctx.restore();
        }

        // 5. Front Ornaments & 3D Particles
        drawThemeVFXLayer(ctx, cx, cy, r, theme, progress, 'front');
        avatarFx(ctx, cx, cy, r, theme, progress);
        return;
      }

      // Rectangular / Ornate Plate Assets: rankLabel, nameplate, chatFrame
      const padX = w * 0.06;
      const padY = h * 0.14;
      const bw = w - padX * 2;
      const bh = h - padY * 2;
      const radius = type === 'chatFrame' ? Math.min(22, bh * 0.16) : bh * 0.45;

      // Outer Aura Glow
      ctx.save();
      ctx.shadowColor = theme.glow;
      ctx.shadowBlur = 18 + Math.sin(progress * TAU) * 6;

      // Plate Fill
      const bgGrad = ctx.createLinearGradient(padX, padY, padX + bw, padY + bh);
      bgGrad.addColorStop(0, theme.dark);
      bgGrad.addColorStop(0.5, theme.c1 + 'DD');
      bgGrad.addColorStop(1, theme.dark);
      drawRoundedRectPath(ctx, padX, padY, bw, bh, radius);
      ctx.fillStyle = bgGrad;
      ctx.fill();

      // Animated Specular Sweep inside Plate
      ctx.save();
      ctx.clip();
      const sweepX = padX - bw * 0.4 + progress * (bw * 1.8);
      const swGrad = ctx.createLinearGradient(sweepX, padY, sweepX + bw * 0.28, padY + bh);
      swGrad.addColorStop(0, 'rgba(255,255,255,0)');
      swGrad.addColorStop(0.5, 'rgba(255,255,255,0.22)');
      swGrad.addColorStop(1, 'rgba(255,255,255,0)');
      ctx.fillStyle = swGrad;
      ctx.fillRect(padX, padY, bw, bh);

      // Orbiting/Flowing Energy Sparks inside border
      const sparkCnt = type === 'chatFrame' ? 18 : 10;
      for (let i = 0; i < sparkCnt; i++) {
        const sx = padX + ((i / sparkCnt + progress) % 1) * bw;
        const sy = padY + (0.2 + seededRand(i * 17 + 3) * 0.6) * bh + Math.sin(progress * TAU + i) * 6;
        ctx.fillStyle = i % 2 === 0 ? theme.c3 : theme.glow;
        ctx.globalAlpha = 0.55;
        ctx.beginPath();
        ctx.arc(sx, sy, 2.2, 0, TAU);
        ctx.fill();
      }
      ctx.restore();

      // Multi-stop Metallic Border
      const borderGrad = ctx.createLinearGradient(padX, padY, padX + bw, padY + bh);
      borderGrad.addColorStop(0, theme.c1);
      borderGrad.addColorStop(0.35, theme.c2);
      borderGrad.addColorStop(0.55, theme.c3);
      borderGrad.addColorStop(1, theme.c1);
      drawRoundedRectPath(ctx, padX, padY, bw, bh, radius);
      ctx.lineWidth = type === 'chatFrame' ? Math.max(3, h * 0.022) : Math.max(2.5, h * 0.032);
      ctx.strokeStyle = borderGrad;
      ctx.stroke();
      ctx.restore();

      // Corner 3D Ornaments (Claws / Wings / Gems / Brackets)
      const cSize = Math.min(bw, bh) * 0.24;
      [
        [padX, padY, 1, 1],
        [padX + bw, padY, -1, 1],
        [padX, padY + bh, 1, -1],
        [padX + bw, padY + bh, -1, -1]
      ].forEach(([cx, cy, dx, dy]) => {
        ctx.save();
        ctx.translate(cx, cy);
        ctx.scale(dx, dy);
        ctx.fillStyle = theme.c2;
        ctx.strokeStyle = theme.c3;
        ctx.lineWidth = 1.4;
        ctx.beginPath();
        ctx.moveTo(-4, -4);
        ctx.lineTo(cSize, -4);
        ctx.lineTo(cSize * 0.55, cSize * 0.28);
        ctx.lineTo(cSize * 0.28, cSize * 0.55);
        ctx.lineTo(-4, cSize);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
        ctx.restore();
      });

      // Top Center Emblem Accent for Chat Frame
      if (type === 'chatFrame') {
        ctx.save();
        ctx.fillStyle = theme.c2;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = 10;
        ctx.beginPath();
        ctx.moveTo(w / 2 - 22, padY);
        ctx.lineTo(w / 2, padY - 12);
        ctx.lineTo(w / 2 + 22, padY);
        ctx.lineTo(w / 2, padY + 8);
        ctx.closePath();
        ctx.fill();
        ctx.restore();
      }

      // Text Content (Omitted when cleanExport is checked!)
      if (!cleanExport) {
        ctx.save();
        if (type === 'rankLabel') {
          const fs = Math.round(bh * 0.44);
          ctx.font = `900 ${fs}px Cinzel, serif`;
          ctx.textAlign = 'center';
          ctx.textBaseline = 'middle';
          const tg = ctx.createLinearGradient(0, padY, 0, padY + bh);
          tg.addColorStop(0, '#FFFFFF');
          tg.addColorStop(0.5, theme.c3);
          tg.addColorStop(1, theme.c2);
          ctx.fillStyle = tg;
          ctx.shadowColor = theme.glow;
          ctx.shadowBlur = 10;
          ctx.fillText(`${theme.icon}  ${theme.name.toUpperCase()}`, w / 2, h / 2 + 1);
        } else if (type === 'nameplate') {
          const fs = Math.round(bh * 0.44);
          ctx.font = `800 ${fs}px Inter, sans-serif`;
          ctx.textAlign = 'center';
          ctx.textBaseline = 'middle';
          ctx.fillStyle = '#FFFFFF';
          ctx.shadowColor = theme.glow;
          ctx.shadowBlur = 10;
          ctx.fillText(`${theme.icon} ${username}`, w / 2, h / 2 + 1);
        } else if (type === 'chatFrame') {
          const fs = Math.round(bh * 0.17);
          ctx.font = `600 ${fs}px Inter, sans-serif`;
          ctx.fillStyle = '#F8FAFC';
          ctx.textAlign = 'left';
          ctx.textBaseline = 'top';
          // Word wrap inside chat bubble
          const maxW = bw - padX * 1.4;
          const words = chatText.split(' ');
          let line = '';
          let y = padY + bh * 0.28;
          const lineH = fs * 1.42;
          for (let n = 0; n < words.length; n++) {
            const test = line + words[n] + ' ';
            if (ctx.measureText(test).width > maxW && n > 0) {
              ctx.fillText(line.trim(), padX + padX * 0.7, y);
              line = words[n] + ' ';
              y += lineH;
            } else {
              line = test;
            }
          }
          ctx.fillText(line.trim(), padX + padX * 0.7, y);
        }
        ctx.restore();
      }
    }

    
/* ===== REVISI: efek yang tadinya hanya nama di daftar tema (tidak pernah digambar) + perbaikan bingkai ===== */
const P2 = (a, rad) => [Math.cos(a) * rad, Math.sin(a) * rad];
const win = (t, a, b) => (t >= a && t <= b ? Math.sin(((t - a) / (b - a)) * Math.PI) : 0);
const frac = (v) => v - Math.floor(v);

function glowDot(ctx, x, y, rad, col, alpha = 1) {
  const g = ctx.createRadialGradient(x, y, 0, x, y, rad);
  g.addColorStop(0, col); g.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.save(); ctx.globalAlpha = alpha; ctx.globalCompositeOperation = 'lighter'; ctx.fillStyle = g;
  ctx.beginPath(); ctx.arc(x, y, rad, 0, TAU); ctx.fill(); ctx.restore();
}

function skull(ctx, x, y, s, col, glow) {
  ctx.save(); ctx.translate(x, y);
  ctx.fillStyle = col; ctx.shadowColor = glow; ctx.shadowBlur = 8;
  ctx.beginPath(); ctx.arc(0, -s * 0.08, s * 0.5, Math.PI, 0); ctx.lineTo(s * 0.4, s * 0.2); ctx.lineTo(s * 0.28, s * 0.42);
  ctx.lineTo(-s * 0.28, s * 0.42); ctx.lineTo(-s * 0.4, s * 0.2); ctx.closePath(); ctx.fill();
  ctx.shadowBlur = 0; ctx.fillStyle = '#05080a';
  ctx.beginPath(); ctx.ellipse(-s * 0.2, -s * 0.05, s * 0.13, s * 0.16, 0, 0, TAU); ctx.ellipse(s * 0.2, -s * 0.05, s * 0.13, s * 0.16, 0, 0, TAU); ctx.fill();
  ctx.fillStyle = glow; ctx.beginPath(); ctx.arc(-s * 0.2, -s * 0.03, s * 0.05, 0, TAU); ctx.arc(s * 0.2, -s * 0.03, s * 0.05, 0, TAU); ctx.fill();
  ctx.fillStyle = '#05080a'; ctx.beginPath(); ctx.moveTo(0, s * 0.1); ctx.lineTo(-s * 0.07, s * 0.24); ctx.lineTo(s * 0.07, s * 0.24); ctx.fill();
  ctx.strokeStyle = '#05080a'; ctx.lineWidth = Math.max(1, s * 0.03);
  for (let i = -1; i <= 1; i++) { ctx.beginPath(); ctx.moveTo(i * s * 0.12, s * 0.3); ctx.lineTo(i * s * 0.12, s * 0.42); ctx.stroke(); }
  ctx.restore();
}

function feather(ctx, x, y, len, rot, c1, c2, alpha) {
  ctx.save(); ctx.translate(x, y); ctx.rotate(rot); ctx.globalAlpha = alpha;
  const g = ctx.createLinearGradient(0, 0, len, 0); g.addColorStop(0, c1); g.addColorStop(1, c2);
  ctx.fillStyle = g; ctx.beginPath(); ctx.moveTo(0, 0); ctx.quadraticCurveTo(len * 0.5, -len * 0.22, len, 0); ctx.quadraticCurveTo(len * 0.5, len * 0.22, 0, 0); ctx.fill();
  ctx.strokeStyle = 'rgba(255,255,255,.6)'; ctx.lineWidth = 0.8; ctx.beginPath(); ctx.moveTo(0, 0); ctx.lineTo(len * 0.95, 0); ctx.stroke(); ctx.restore();
}

function flameTongue(ctx, x, y, ang, h, w, c1, c2, flick) {
  ctx.save(); ctx.translate(x, y); ctx.rotate(ang + Math.PI / 2); ctx.scale(1, flick);
  const g = ctx.createLinearGradient(0, 0, 0, -h); g.addColorStop(0, c1); g.addColorStop(0.55, c2); g.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = g; ctx.beginPath(); ctx.moveTo(-w, 0); ctx.bezierCurveTo(-w, -h * 0.35, -w * 0.3, -h * 0.55, 0, -h); ctx.bezierCurveTo(w * 0.3, -h * 0.55, w, -h * 0.35, w, 0); ctx.closePath(); ctx.fill(); ctx.restore();
}

function bat(ctx, x, y, s, flap, col) {
  ctx.save(); ctx.translate(x, y); ctx.fillStyle = col; ctx.shadowColor = '#E11D48'; ctx.shadowBlur = 6;
  [-1, 1].forEach((d) => {
    ctx.save(); ctx.scale(d, 1);
    ctx.beginPath(); ctx.moveTo(0, 0); ctx.quadraticCurveTo(s * 0.5, -s * (0.55 + flap * 0.4), s * 1.05, -s * (0.1 + flap * 0.5));
    ctx.quadraticCurveTo(s * 0.8, s * 0.1, s * 0.62, s * 0.05); ctx.quadraticCurveTo(s * 0.45, s * 0.28, s * 0.3, s * 0.1); ctx.quadraticCurveTo(s * 0.15, s * 0.3, 0, s * 0.2); ctx.fill(); ctx.restore();
  });
  ctx.beginPath(); ctx.ellipse(0, s * 0.05, s * 0.14, s * 0.22, 0, 0, TAU); ctx.fill();
  ctx.fillStyle = '#FDA4AF'; ctx.beginPath(); ctx.arc(-s * 0.06, 0, s * 0.03, 0, TAU); ctx.arc(s * 0.06, 0, s * 0.03, 0, TAU); ctx.fill(); ctx.restore();
}

function snowflake(ctx, x, y, s, rot, col, alpha) {
  ctx.save(); ctx.translate(x, y); ctx.rotate(rot); ctx.globalAlpha = alpha; ctx.strokeStyle = col; ctx.lineWidth = Math.max(0.9, s * 0.1); ctx.lineCap = 'round';
  for (let i = 0; i < 6; i++) {
    ctx.rotate(Math.PI / 3); ctx.beginPath(); ctx.moveTo(0, 0); ctx.lineTo(s, 0); ctx.moveTo(s * 0.55, 0); ctx.lineTo(s * 0.8, -s * 0.22); ctx.moveTo(s * 0.55, 0); ctx.lineTo(s * 0.8, s * 0.22); ctx.stroke();
  }
  ctx.restore();
}

function gemKite(ctx, x, y, s, rot, c1, c2) {
  ctx.save(); ctx.translate(x, y); ctx.rotate(rot);
  const g = ctx.createLinearGradient(-s, -s, s, s); g.addColorStop(0, '#FFFFFF'); g.addColorStop(0.5, c1); g.addColorStop(1, c2);
  ctx.fillStyle = g; ctx.strokeStyle = 'rgba(255,255,255,.9)'; ctx.lineWidth = 1; ctx.shadowColor = c1; ctx.shadowBlur = 8;
  ctx.beginPath(); ctx.moveTo(0, -s * 1.1); ctx.lineTo(s * 0.7, 0); ctx.lineTo(0, s * 0.9); ctx.lineTo(-s * 0.7, 0); ctx.closePath(); ctx.fill(); ctx.stroke();
  ctx.shadowBlur = 0; ctx.strokeStyle = 'rgba(255,255,255,.55)'; ctx.beginPath(); ctx.moveTo(-s * 0.7, 0); ctx.lineTo(s * 0.7, 0); ctx.moveTo(0, -s * 1.1); ctx.lineTo(0, s * 0.9); ctx.stroke(); ctx.restore();
}

function swordShape(ctx, len, c1, c2, c3) {
  const g = ctx.createLinearGradient(-len * 0.04, 0, len * 0.04, 0); g.addColorStop(0, '#9CA3AF'); g.addColorStop(0.5, '#F8FAFC'); g.addColorStop(1, '#6B7280');
  ctx.fillStyle = g; ctx.beginPath(); ctx.moveTo(-len * 0.05, 0); ctx.lineTo(0, -len); ctx.lineTo(len * 0.05, 0); ctx.closePath(); ctx.fill();
  ctx.fillStyle = c2; ctx.fillRect(-len * 0.16, 0, len * 0.32, len * 0.05);
  ctx.fillStyle = c1; ctx.fillRect(-len * 0.035, len * 0.05, len * 0.07, len * 0.17);
  ctx.fillStyle = c3; ctx.beginPath(); ctx.arc(0, len * 0.24, len * 0.045, 0, TAU); ctx.fill();
}

/* gambar tambahan per tema, dipanggil setelah drawThemeVFXLayer asli */
function drawExtraVFX(ctx, cx, cy, r, theme, p, pass) {
  const vfx = theme.vfx || [];
  const has = (k) => vfx.includes(k);
  const sid = (typeof theme.id === 'number' ? theme.id : theme.tier * 31);
  ctx.save(); ctx.translate(cx, cy);

  if (pass === 'back') {
    if (has('solarDisk')) {
      ctx.save(); ctx.translate(0, -r * 1.12);
      for (let i = 0; i < 18; i++) {
        ctx.save(); ctx.rotate((i / 18) * TAU + p * TAU * 0.25);
        const g = ctx.createLinearGradient(0, 0, 0, -r * 0.42); g.addColorStop(0, theme.c2); g.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.fillStyle = g; ctx.beginPath(); ctx.moveTo(-r * 0.03, -r * 0.3); ctx.lineTo(0, -r * 0.62); ctx.lineTo(r * 0.03, -r * 0.3); ctx.fill(); ctx.restore();
      }
      const dg = ctx.createRadialGradient(0, 0, 0, 0, 0, r * 0.34); dg.addColorStop(0, '#FFFBEB'); dg.addColorStop(0.55, theme.c3); dg.addColorStop(1, theme.c2);
      ctx.fillStyle = dg; ctx.shadowColor = theme.glow; ctx.shadowBlur = 16; ctx.beginPath(); ctx.arc(0, 0, r * 0.3, 0, TAU); ctx.fill(); ctx.restore();
    }
    if (has('eclipse')) {
      ctx.save(); ctx.translate(r * 0.62, -r * 0.92);
      const cg = ctx.createRadialGradient(0, 0, r * 0.18, 0, 0, r * 0.5); cg.addColorStop(0, 'rgba(225,29,72,.9)'); cg.addColorStop(0.5, 'rgba(190,18,60,.35)'); cg.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = cg; ctx.beginPath(); ctx.arc(0, 0, r * 0.5, 0, TAU); ctx.fill();
      ctx.fillStyle = '#12040a'; ctx.beginPath(); ctx.arc(0, 0, r * 0.2, 0, TAU); ctx.fill();
      ctx.strokeStyle = '#FDA4AF'; ctx.lineWidth = 1.6; ctx.beginPath(); ctx.arc(0, 0, r * 0.2, -0.8, 1.2); ctx.stroke(); ctx.restore();
    }
    if (has('crossedSwords') || has('scythes')) {
      [-1, 1].forEach((d) => {
        ctx.save(); ctx.translate(d * r * 0.12, r * 1.02); ctx.rotate(d * 0.78 + Math.PI);
        if (has('scythes')) {
          ctx.strokeStyle = '#475569'; ctx.lineWidth = r * 0.05; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(0, 0); ctx.lineTo(0, -r * 0.6); ctx.stroke();
          const bg = ctx.createLinearGradient(0, -r * 0.9, r * 0.6, -r * 0.7); bg.addColorStop(0, '#E0E7FF'); bg.addColorStop(1, theme.c2);
          ctx.fillStyle = bg; ctx.shadowColor = theme.glow; ctx.shadowBlur = 10; ctx.beginPath(); ctx.moveTo(0, -r * 0.95); ctx.quadraticCurveTo(r * 0.7, -r * 1.05, r * 0.72, -r * 0.55); ctx.quadraticCurveTo(r * 0.45, -r * 0.8, 0, -r * 0.8); ctx.closePath(); ctx.fill();
        } else swordShape(ctx, r * 0.62, theme.c1, theme.c2, '#E11D48');
        ctx.restore();
      });
    }
    if (has('tentacles')) {
      for (let i = 0; i < 7; i++) {
        const a = (i / 7) * TAU + 0.3; const [bx, by] = P2(a, r * 1.02);
        ctx.save(); ctx.translate(bx, by); ctx.rotate(a);
        ctx.strokeStyle = i % 2 ? theme.c1 : '#2E1065'; ctx.lineWidth = r * 0.1; ctx.lineCap = 'round'; ctx.shadowColor = theme.glow; ctx.shadowBlur = 8;
        ctx.beginPath(); ctx.moveTo(0, 0);
        const L = r * (0.5 + 0.14 * (i % 3)); let px = 0, py = 0;
        for (let s = 1; s <= 10; s++) { const t = s / 10; px = t * L; py = Math.sin(t * 5 - p * TAU + i) * r * 0.12 * t; ctx.lineTo(px, py); }
        ctx.stroke(); ctx.fillStyle = theme.c3;
        for (let s = 2; s <= 8; s += 3) { const t = s / 10; ctx.beginPath(); ctx.arc(t * L, Math.sin(t * 5 - p * TAU + i) * r * 0.12 * t, r * 0.018, 0, TAU); ctx.fill(); }
        ctx.restore();
      }
    }
    if (has('seaFins')) {
      for (let i = 0; i < 9; i++) {
        const a = (i / 9) * TAU - Math.PI / 2 + Math.sin(p * TAU + i) * 0.04; const [bx, by] = P2(a, r * 1.04);
        ctx.save(); ctx.translate(bx, by); ctx.rotate(a);
        const g = ctx.createLinearGradient(0, 0, r * 0.5, 0); g.addColorStop(0, theme.c1); g.addColorStop(1, theme.c3);
        ctx.fillStyle = g; ctx.globalAlpha = 0.92; ctx.shadowColor = theme.glow; ctx.shadowBlur = 8;
        const L = r * (0.42 + 0.1 * Math.sin(p * TAU + i * 1.3));
        ctx.beginPath(); ctx.moveTo(0, -r * 0.07); ctx.quadraticCurveTo(L * 0.55, -r * 0.2, L, -r * 0.02); ctx.quadraticCurveTo(L * 0.5, r * 0.02, 0, r * 0.07); ctx.fill(); ctx.restore();
      }
    }
    if (has('mist')) {
      for (let i = 0; i < 6; i++) {
        const a = (i / 6) * TAU + p * TAU * (i % 2 ? 1 : -1) * 0.5 + 0.5; const [x, y] = P2(a, r * (1.14 + (i % 3) * 0.06));
        glowDot(ctx, x, y, r * 0.34, theme.glow + '55', 0.55 + 0.25 * Math.sin(p * TAU + i));
      }
    }
    if (has('leaves') || has('sakura') || has('feathers') || has('snowflakes')) {
      const n = 9;
      for (let i = 0; i < n; i++) {
        const f = frac(p + i / n); const a = (i / n) * TAU + 0.4 + f * 0.5; const rad = r * (1.12 + f * 0.34);
        const [x, y] = P2(a, rad); const al = Math.sin(f * Math.PI) * 0.95;
        if (has('snowflakes')) snowflake(ctx, x, y, r * 0.075, f * TAU * 2, '#E0F2FE', al);
        else if (has('feathers')) feather(ctx, x, y, r * 0.2, f * TAU + i, '#FFFFFF', theme.c2, al);
        else {
          ctx.save(); ctx.translate(x, y); ctx.rotate(f * TAU * 2 + i); ctx.globalAlpha = al;
          ctx.fillStyle = has('sakura') ? (i % 2 ? '#F9A8D4' : '#FBCFE8') : (i % 2 ? '#65A30D' : '#A16207');
          ctx.beginPath(); ctx.moveTo(0, 0); ctx.quadraticCurveTo(r * 0.07, -r * 0.05, r * 0.14, 0); ctx.quadraticCurveTo(r * 0.07, r * 0.07, 0, 0); ctx.fill(); ctx.restore();
        }
      }
    }
  }

  if (pass === 'front') {
    if (has('woodRivets')) {
      for (let i = 0; i < 12; i++) { const [x, y] = P2((i / 12) * TAU, r); const g = ctx.createRadialGradient(x - 1, y - 1, 0.5, x, y, r * 0.055); g.addColorStop(0, '#E7E5E4'); g.addColorStop(1, '#44403C'); ctx.fillStyle = g; ctx.beginPath(); ctx.arc(x, y, r * 0.05, 0, TAU); ctx.fill(); }
      ctx.strokeStyle = 'rgba(212,163,115,.8)'; ctx.lineWidth = r * 0.025;
      for (let i = 0; i < 36; i++) { const a = (i / 36) * TAU; const [x1, y1] = P2(a, r * 0.93); const [x2, y2] = P2(a + 0.09, r * 1.07); ctx.beginPath(); ctx.moveTo(x1, y1); ctx.lineTo(x2, y2); ctx.stroke(); }
    }
    if (has('fireflies')) for (let i = 0; i < 9; i++) { const a = (i / 9) * TAU + Math.sin(p * TAU + i) * 0.4; const rad = r * (1.2 + 0.2 * Math.sin(p * TAU * 2 + i * 2)); const [x, y] = P2(a, rad); glowDot(ctx, x, y, r * 0.09, '#FDE68A', 0.5 + 0.5 * Math.sin(p * TAU * 2 + i)); }
    if (has('skulls')) {
      [[-2.35, 1.02, 0.2], [-0.78, 1.02, 0.2], [0.78, 1.02, 0.2], [2.35, 1.02, 0.2], [-1.5708, 1.08, 0.3]].forEach(([a, k, s], i) => { const [x, y] = P2(a, r * k); skull(ctx, x, y, r * s, '#E2E8F0', theme.c3); });
    }
    if (has('bats')) for (let i = 0; i < 5; i++) { const a = (i / 5) * TAU + p * TAU * 0.5 * (i % 2 ? 1 : -1); const [x, y] = P2(a, r * (1.3 + 0.1 * (i % 2))); bat(ctx, x, y, r * 0.16, Math.sin(p * TAU * 4 + i), '#1F0A12'); }
    if (has('cosmicEyes')) {
      [[-2.2, 0.15], [-0.9, 0.55], [0.4, 0.0], [1.6, 0.35]].forEach(([a, off], i) => {
        const [x, y] = P2(a, r * 1.2); const blink = 1 - win(frac(p * 2 + off), 0.9, 1) * 0.85;
        ctx.save(); ctx.translate(x, y); ctx.rotate(a + Math.PI / 2); ctx.shadowColor = theme.c3; ctx.shadowBlur = 12;
        ctx.fillStyle = '#05010C'; ctx.beginPath(); ctx.moveTo(-r * 0.15, 0); ctx.quadraticCurveTo(0, -r * 0.13 * blink, r * 0.15, 0); ctx.quadraticCurveTo(0, r * 0.13 * blink, -r * 0.15, 0); ctx.fill();
        ctx.strokeStyle = theme.c3; ctx.lineWidth = 1.4; ctx.stroke();
        ctx.fillStyle = theme.c3; ctx.beginPath(); ctx.ellipse(Math.sin(p * TAU + i) * r * 0.03, 0, r * 0.05, r * 0.07 * blink, 0, 0, TAU); ctx.fill(); ctx.restore();
      });
    }
    if (has('chains')) {
      ctx.save(); ctx.strokeStyle = '#94A3B8'; ctx.lineWidth = r * 0.03;
      for (let i = 0; i < 28; i++) { const a = 0.35 + (i / 28) * (Math.PI - 0.7) + Math.sin(p * TAU + i * 0.5) * 0.02; const [x, y] = P2(a, r * (1.08 + (i % 2) * 0.02)); ctx.save(); ctx.translate(x, y); ctx.rotate(a + (i % 2 ? Math.PI / 2 : 0)); ctx.beginPath(); ctx.ellipse(0, 0, r * 0.05, r * 0.025, 0, 0, TAU); ctx.stroke(); ctx.restore(); }
      ctx.restore();
    }
    if (has('taikoDrums')) {
      [0, 1, 2].forEach((i) => {
        const a = (i / 3) * TAU + p * TAU * 0.5 - Math.PI / 2; const [x, y] = P2(a, r * 1.3); const hit = win(frac(p * 3 + i / 3), 0, 0.25);
        ctx.save(); ctx.translate(x, y); ctx.scale(1 + hit * 0.12, 1 + hit * 0.12);
        ctx.fillStyle = '#7C2D12'; ctx.beginPath(); ctx.ellipse(0, r * 0.03, r * 0.15, r * 0.11, 0, 0, TAU); ctx.fill();
        const g = ctx.createRadialGradient(-2, -2, 1, 0, 0, r * 0.15); g.addColorStop(0, '#FDE68A'); g.addColorStop(1, '#B45309'); ctx.fillStyle = g; ctx.shadowColor = theme.c2; ctx.shadowBlur = 8 + hit * 14;
        ctx.beginPath(); ctx.ellipse(0, -r * 0.02, r * 0.15, r * 0.1, 0, 0, TAU); ctx.fill();
        ctx.strokeStyle = '#EF4444'; ctx.lineWidth = r * 0.025; ctx.stroke(); ctx.restore();
      });
    }
    if (has('diamonds')) [0, 1, 2, 3].forEach((i) => { const [x, y] = P2((i / 4) * TAU + Math.PI / 4, r * 1.02); gemKite(ctx, x, y, r * 0.11, (i / 4) * TAU + Math.PI / 4 - Math.PI / 2, i % 2 ? '#7DD3FC' : '#F0ABFC', '#1E3A8A'); });
    if (has('kabuto')) {
      ctx.save(); ctx.translate(0, -r * 1.12);
      const g = ctx.createLinearGradient(-r * 0.5, 0, r * 0.5, 0); g.addColorStop(0, theme.c3); g.addColorStop(0.5, '#FFF7D6'); g.addColorStop(1, theme.c3);
      ctx.fillStyle = g; ctx.shadowColor = theme.c3; ctx.shadowBlur = 12;
      ctx.beginPath(); ctx.arc(0, r * 0.1, r * 0.46, Math.PI * 1.08, Math.PI * 1.92); ctx.arc(0, r * 0.2, r * 0.34, Math.PI * 1.88, Math.PI * 1.12, true); ctx.fill();
      ctx.fillStyle = '#18181B'; ctx.beginPath(); ctx.moveTo(-r * 0.12, r * 0.22); ctx.lineTo(0, -r * 0.2); ctx.lineTo(r * 0.12, r * 0.22); ctx.closePath(); ctx.fill();
      ctx.strokeStyle = theme.c3; ctx.lineWidth = 1.5; ctx.stroke(); ctx.restore();
    }
    if (has('fireRing')) for (let i = 0; i < 28; i++) { const a = (i / 28) * TAU; const [x, y] = P2(a, r * 1.03); flameTongue(ctx, x, y, a, r * (0.22 + 0.1 * ((i * 7) % 3)), r * 0.07, theme.c2, theme.glow + 'DD', 0.8 + 0.3 * Math.sin(p * TAU * (1 + (i % 3)) + i)); }
    if (has('spiritOrbs')) for (let i = 0; i < 5; i++) { const a = (i / 5) * TAU + p * TAU; const [x, y] = P2(a, r * (1.28 + 0.06 * Math.sin(p * TAU * 2 + i))); for (let t = 1; t <= 5; t++) { const [tx, ty] = P2(a - t * 0.07, r * (1.28)); glowDot(ctx, tx, ty, r * (0.1 - t * 0.012), i % 2 ? '#7DD3FC' : '#FDA4AF', 0.5 - t * 0.08); } glowDot(ctx, x, y, r * 0.14, '#FFFFFF', 0.95); glowDot(ctx, x, y, r * 0.22, i % 2 ? '#38BDF8' : '#FB7185', 0.7); }
    if (has('magmaCracks')) { ctx.save(); ctx.strokeStyle = '#FB923C'; ctx.shadowColor = '#F97316'; ctx.shadowBlur = 10; ctx.lineWidth = r * 0.025; ctx.globalAlpha = 0.65 + 0.35 * Math.sin(p * TAU * 2);
      for (let i = 0; i < 14; i++) { const a = (i / 14) * TAU; const [x1, y1] = P2(a, r * 1.1); const [x2, y2] = P2(a + 0.04 * ((i % 3) - 1), r * (1.18 + 0.08 * (i % 3))); ctx.beginPath(); ctx.moveTo(x1, y1); ctx.lineTo((x1 + x2) / 2 + 3, (y1 + y2) / 2 - 2); ctx.lineTo(x2, y2); ctx.stroke(); } ctx.restore(); }
    if (has('slashes')) { for (let i = 0; i < 3; i++) { const t = frac(p * 3 + i / 3); const al = win(t, 0, 0.35); if (al <= 0) continue; ctx.save(); ctx.globalAlpha = al; ctx.rotate(-0.7 + i * 2.1); ctx.strokeStyle = theme.c3; ctx.shadowColor = theme.glow; ctx.shadowBlur = 14; ctx.lineWidth = r * 0.05; ctx.lineCap = 'round'; ctx.beginPath(); ctx.arc(-r * 0.4, -r * 0.4, r * 1.5, 0.15 + t * 0.9, 0.55 + t * 0.9); ctx.stroke(); ctx.restore(); } }
    if (has('shootingStars')) for (let i = 0; i < 2; i++) { const t = frac(p + i * 0.5); const al = win(t, 0.05, 0.6); if (al <= 0) continue; const sx = -r * 1.5 + t * r * 3.0, sy = -r * 1.5 + t * r * 1.6 + i * r * 0.8; ctx.save(); ctx.globalAlpha = al; const g = ctx.createLinearGradient(sx, sy, sx - r * 0.7, sy - r * 0.38); g.addColorStop(0, '#FFFFFF'); g.addColorStop(1, 'rgba(255,255,255,0)'); ctx.strokeStyle = g; ctx.lineWidth = 2.4; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(sx, sy); ctx.lineTo(sx - r * 0.7, sy - r * 0.38); ctx.stroke(); glowDot(ctx, sx, sy, r * 0.09, '#FFFFFF', 1); ctx.restore(); }
    if (has('embers') || has('sparks')) for (let i = 0; i < 16; i++) { const f = frac(p + i / 16); const a = (i * 2.399) % TAU; const rad = r * (1.1 + f * (has('sparks') ? 0.5 : 0.3)); const [x, y] = P2(a, rad); const yy = has('embers') ? y - f * r * 0.35 : y; glowDot(ctx, x, yy, r * (0.045 + 0.03 * (i % 3)), i % 2 ? theme.c3 : theme.c2, Math.sin(f * Math.PI)); }
    if (has('windStreaks')) for (let i = 0; i < 3; i++) { ctx.save(); ctx.rotate(p * TAU + i * 2.1); ctx.strokeStyle = theme.c3; ctx.globalAlpha = 0.5; ctx.lineWidth = r * 0.025; ctx.lineCap = 'round'; ctx.beginPath(); ctx.arc(0, 0, r * (1.2 + i * 0.08), 0, 0.9); ctx.stroke(); ctx.restore(); }
  }
  ctx.restore();
}

/* kepala naga lama (blob gelap) diganti: api 360° + sisik di cincin + dua mata permata menyala */
function drawDragonHeadAndFire(ctx, cx, cy, r, p, c1, c2, glow) {
  ctx.save(); ctx.translate(cx, cy);
  ctx.globalCompositeOperation = 'lighter';
  for (let i = 0; i < 26; i++) {
    const a = (i / 26) * TAU; const [x, y] = P2(a, r * 1.04);
    flameTongue(ctx, x, y, a, r * (0.3 + 0.14 * Math.sin(p * TAU * 2 + i * 1.7)), r * 0.09, '#FFF3B0', glow + 'CC', 0.85 + 0.3 * Math.sin(p * TAU * (1 + (i % 3)) + i));
  }
  ctx.globalCompositeOperation = 'source-over';
  ctx.strokeStyle = c2; ctx.lineWidth = r * 0.035; ctx.shadowColor = glow; ctx.shadowBlur = 6;
  for (let i = 0; i < 40; i++) { const a = (i / 40) * TAU; ctx.beginPath(); ctx.arc(...P2(a, r * 1.0), r * 0.08, a + Math.PI * 0.75, a + Math.PI * 1.25); ctx.stroke(); }
  [-1, 1].forEach((d) => { const [x, y] = P2(-Math.PI / 2 + d * 0.78, r * 1.0); ctx.fillStyle = '#FEF08A'; ctx.shadowColor = glow; ctx.shadowBlur = 14 + 6 * Math.sin(p * TAU * 2); ctx.beginPath(); ctx.ellipse(x, y, r * 0.075, r * 0.045, d * 0.6, 0, TAU); ctx.fill(); ctx.fillStyle = '#7F1D1D'; ctx.beginPath(); ctx.ellipse(x, y, r * 0.02, r * 0.04, d * 0.6, 0, TAU); ctx.fill(); });
  ctx.restore();
}

/* sayap: bulu melengkung berlapis (tidak lagi terpotong karena r diperkecil) */
function drawOrnateWings(ctx, cx, cy, r, p, c1, c2, c3, style = 'seraph') {
  const flap = Math.sin(p * TAU) * 0.1;
  [-1, 1].forEach((dir) => {
    ctx.save(); ctx.translate(cx + dir * r * 0.9, cy - r * 0.05); ctx.scale(dir, 1);
    const layers = style === 'phoenix' ? 3 : 2;
    for (let l = layers - 1; l >= 0; l--) {
      const count = 7 - l;
      for (let i = 0; i < count; i++) {
        ctx.save(); ctx.rotate(-1.1 + i * (2.1 / count) + l * 0.07 + flap * (0.6 + i * 0.12));
        const len = r * (0.95 - l * 0.17 - Math.abs(i - count / 2) * 0.03), wid = r * (0.16 - l * 0.02);
        const g = ctx.createLinearGradient(0, 0, len, 0); g.addColorStop(0, c1); g.addColorStop(0.55, c2); g.addColorStop(1, c3);
        ctx.fillStyle = g; ctx.shadowColor = c2; ctx.shadowBlur = style === 'phoenix' ? 12 : 6;
        ctx.beginPath(); ctx.moveTo(0, 0); ctx.bezierCurveTo(len * 0.3, -wid * 1.2, len * 0.8, -wid * 0.9, len, 0); ctx.bezierCurveTo(len * 0.8, wid * 0.5, len * 0.35, wid * 0.8, 0, 0); ctx.fill();
        ctx.strokeStyle = 'rgba(255,255,255,.45)'; ctx.lineWidth = 0.9; ctx.stroke(); ctx.restore();
      }
    }
    ctx.restore();
  });
}

/* hiasan di cincin (selain logam polos), beda tiap tema */
function drawRingPlus(ctx, cx, cy, r, theme, p) {
  drawMetallicStroke(ctx, cx, cy, r, r * 0.22, theme.c1, theme.c2, theme.c3, p);
  const vfx = theme.vfx || [];
  ctx.save(); ctx.translate(cx, cy);
  const n = 24;
  if (vfx.includes('runes') || vfx.includes('tripleRunes') || vfx.includes('astrolabe')) {
    ctx.strokeStyle = theme.c3; ctx.globalAlpha = 0.85; ctx.lineWidth = r * 0.022;
    for (let i = 0; i < n; i++) { const a = (i / n) * TAU; ctx.beginPath(); ctx.moveTo(...P2(a, r * (i % 3 ? 0.97 : 0.93))); ctx.lineTo(...P2(a, r * 1.05)); ctx.stroke(); }
  } else if (vfx.includes('crownImperial') || vfx.includes('diamonds') || vfx.includes('halo') || vfx.includes('wingsSeraph')) {
    for (let i = 0; i < 20; i++) { const [x, y] = P2((i / 20) * TAU, r); const g = ctx.createRadialGradient(x - 1, y - 1, 0.5, x, y, r * 0.05); g.addColorStop(0, '#FFFFFF'); g.addColorStop(0.6, theme.c3); g.addColorStop(1, theme.c1); ctx.fillStyle = g; ctx.beginPath(); ctx.arc(x, y, r * 0.042, 0, TAU); ctx.fill(); }
  } else if (vfx.includes('spikes') || vfx.includes('frostShards') || vfx.includes('mechaHUD')) {
    ctx.strokeStyle = 'rgba(0,0,0,.55)'; ctx.lineWidth = r * 0.02;
    for (let i = 0; i < 36; i++) { const a = (i / 36) * TAU; ctx.beginPath(); ctx.moveTo(...P2(a, r * 0.9)); ctx.lineTo(...P2(a, r * 1.1)); ctx.stroke(); }
  } else {
    ctx.strokeStyle = 'rgba(255,255,255,.35)'; ctx.lineWidth = r * 0.018;
    for (let i = 0; i < 30; i++) { const a = (i / 30) * TAU + p * TAU * 0.0; ctx.beginPath(); ctx.arc(0, 0, r, a, a + 0.12); ctx.stroke(); }
  }
  ctx.restore();
}

const _baseTheme = drawThemeVFXLayer;
drawThemeVFXLayer = function (ctx, cx, cy, r, theme, p, pass) { _baseTheme(ctx, cx, cy, r, theme, p, pass); drawExtraVFX(ctx, cx, cy, r, theme, p, pass); };

/* efek tambahan ala Ninokuu: petir, kembang api, gelembung, mahkota kristal, cipratan air */
const FX = {
  rank: { 5: ['bolts'], 6: ['fireworks'] },
  spec: { 7: ['bolts'], 8: ['crystalCrown'], 9: ['fireworks'], 11: ['fireworks'], 13: ['bolts'], 14: ['fireworks'], 17: ['splash'], 18: ['bubbles'], 19: ['fireworks'] }
};

function fxOf(theme) { return theme.fx || []; }

function bolt(ctx, x1, y1, x2, y2, seed, col, w, branch = true) {
  const n = 7, len = Math.hypot(x2 - x1, y2 - y1), nx = -(y2 - y1) / len, ny = (x2 - x1) / len; const pts = [[x1, y1]];
  for (let k = 1; k < n; k++) { const t = k / n, o = (seededRand(seed * 7 + k * 3.1) - 0.5) * len * 0.34; pts.push([x1 + (x2 - x1) * t + nx * o, y1 + (y2 - y1) * t + ny * o]); }
  pts.push([x2, y2]);
  const path = () => { ctx.beginPath(); pts.forEach(([px, py], i) => (i ? ctx.lineTo(px, py) : ctx.moveTo(px, py))); };
  ctx.save(); ctx.lineJoin = 'round'; ctx.lineCap = 'round'; ctx.shadowColor = col; ctx.shadowBlur = 12;
  path(); ctx.strokeStyle = col; ctx.globalAlpha *= 0.55; ctx.lineWidth = w * 2.6; ctx.stroke();
  ctx.globalAlpha /= 0.55; path(); ctx.strokeStyle = '#FFFFFF'; ctx.lineWidth = w; ctx.stroke();
  if (branch) { const [bx, by] = pts[3]; const a = Math.atan2(y2 - y1, x2 - x1) + (seededRand(seed) > 0.5 ? 0.7 : -0.7); bolt(ctx, bx, by, bx + Math.cos(a) * len * 0.35, by + Math.sin(a) * len * 0.35, seed + 11, col, w * 0.7, false); }
  ctx.restore();
}
function firework(ctx, cx, cy, R, t, cols, n = 20) {
  if (t < 0 || t > 1) return; const e = 1 - Math.pow(1 - t, 2.2), a = Math.pow(1 - t, 0.7);
  ctx.save(); ctx.globalCompositeOperation = 'lighter';
  if (t < 0.12) glowDot(ctx, cx, cy, R * 0.5, '#FFFFFF', 1 - t / 0.12);
  for (let i = 0; i < n; i++) {
    const ang = (i / n) * TAU + seededRand(i + cx) * 0.2, d = R * e * (0.75 + 0.25 * seededRand(i * 3.7)), g = R * 0.3 * t * t, col = cols[i % cols.length];
    for (let k = 0; k < 4; k++) { const dd = d * (1 - k * 0.07); glowDot(ctx, cx + Math.cos(ang) * dd, cy + Math.sin(ang) * dd + g * (1 - k * 0.07), R * (0.13 - k * 0.025), col, Math.min(1, a * 1.3) * (1 - k * 0.2)); }
  }
  ctx.restore();
}
function bubble(ctx, x, y, rad, a) {
  ctx.save(); ctx.globalAlpha = a; const g = ctx.createRadialGradient(x - rad * 0.3, y - rad * 0.3, rad * 0.1, x, y, rad); g.addColorStop(0, 'rgba(255,255,255,.35)'); g.addColorStop(1, 'rgba(180,230,255,.06)');
  ctx.fillStyle = g; ctx.beginPath(); ctx.arc(x, y, rad, 0, TAU); ctx.fill(); ctx.strokeStyle = 'rgba(255,255,255,.65)'; ctx.lineWidth = Math.max(1, rad * 0.1); ctx.stroke();
  ctx.strokeStyle = 'rgba(255,255,255,.9)'; ctx.beginPath(); ctx.arc(x, y, rad * 0.62, Math.PI * 1.1, Math.PI * 1.45); ctx.stroke(); ctx.restore();
}
/* avatar */
function avatarFx(ctx, cx, cy, r, theme, p) {
  const fx = fxOf(theme); if (!fx.length) return; ctx.save(); ctx.translate(cx, cy);
  if (fx.includes('splash')) {
    ctx.save(); ctx.beginPath(); for (let i = 0; i <= 120; i++) { const a = (i / 120) * TAU, rr = r * (1.16 + 0.07 * Math.sin(a * 5 + p * TAU) + 0.04 * Math.sin(a * 9 - p * TAU * 2)); const x = Math.cos(a) * rr, y = Math.sin(a) * rr; i ? ctx.lineTo(x, y) : ctx.moveTo(x, y); }
    ctx.closePath(); ctx.fillStyle = hexA(theme.c2, 0.22); ctx.fill(); ctx.lineWidth = r * 0.07; ctx.strokeStyle = hexA(theme.c3, 0.75); ctx.shadowColor = theme.glow; ctx.shadowBlur = 12; ctx.stroke(); ctx.shadowBlur = 0; ctx.globalCompositeOperation = 'destination-out'; ctx.beginPath(); ctx.arc(0, 0, r * 0.87, 0, TAU); ctx.fill(); ctx.restore();
  }
  if (fx.includes('crystalCrown')) {
    for (let i = 0; i < 13; i++) { const a = -Math.PI / 2 + (i - 6) * 0.17, L = r * (0.5 + 0.38 * Math.cos((i - 6) / 6 * 1.4)); const [bx, by] = P2(a, r * 1.02), [tx, ty] = P2(a, r * 1.02 + L), [lx, ly] = P2(a - 0.05, r * 1.02), [rx, ry] = P2(a + 0.05, r * 1.02);
      const g = ctx.createLinearGradient(bx, by, tx, ty); g.addColorStop(0, theme.c2); g.addColorStop(1, '#FFFFFF'); ctx.fillStyle = g; ctx.globalAlpha = 0.9; ctx.shadowColor = theme.glow; ctx.shadowBlur = 8; ctx.beginPath(); ctx.moveTo(lx, ly); ctx.lineTo(tx, ty); ctx.lineTo(rx, ry); ctx.closePath(); ctx.fill(); ctx.globalAlpha = 1; }
  }
  if (fx.includes('bolts')) {
    for (let i = 0; i < 7; i++) { const t = frac(p * 3 + i / 7), al = win(t, 0, 0.3); if (al <= 0) continue; const a = (i / 7) * TAU + Math.floor(p * 3 + i / 7) * 0.9; const [x1, y1] = P2(a, r * 1.0), [x2, y2] = P2(a + 0.2, r * (1.55 + 0.15 * (i % 3))); ctx.save(); ctx.globalAlpha = al; bolt(ctx, x1, y1, x2, y2, i + Math.floor(p * 3 + i / 7) * 13, theme.c3, Math.max(1.6, r * 0.03)); ctx.restore(); }
  }
  if (fx.includes('bubbles')) {
    for (let i = 0; i < 11; i++) { const f = frac(p + i / 11), a = (i * 2.399) % TAU, rad = r * (1.12 + 0.4 * ((i * 0.37) % 1)); const x = Math.cos(a) * rad + Math.sin(f * TAU * 2 + i) * r * 0.05, y = Math.sin(a) * rad - f * r * 0.35; bubble(ctx, x, y, r * (0.06 + 0.06 * ((i * 0.53) % 1)), Math.sin(f * Math.PI)); }
  }
  if (fx.includes('fireworks')) {
    const cols = [theme.c2, theme.c3, '#FFFFFF', theme.glow];
    [[-0.8, 0], [0.5, 0.33], [2.4, 0.66]].forEach(([a, off], k) => { const [x, y] = P2(a, r * 1.55); firework(ctx, x, y, r * 0.8, frac(p + off) * 1.3 - 0.05, cols, 22); });
  }
  ctx.restore();
}
/* bubble chat */
function chatFx(ctx, x, y, bw, bh, theme, p) {
  const fx = fxOf(theme); if (!fx.length) return; ctx.save(); ctx.beginPath(); ctx.rect(x, y, bw, bh); ctx.clip();
  if (fx.includes('bubbles')) for (let i = 0; i < 9; i++) { const f = frac(p + i / 9); bubble(ctx, x + ((i * 0.43 + 0.07) % 1) * bw + Math.sin(f * TAU * 2 + i) * 6, y + bh * 1.1 - f * bh * 1.3, bh * (0.045 + 0.04 * ((i * 0.37) % 1)), Math.sin(f * Math.PI)); }
  if (fx.includes('fireworks')) [[0.2, 0], [0.55, 0.4], [0.85, 0.7]].forEach(([fx0, off], k) => firework(ctx, x + bw * fx0, y + bh * (0.35 + 0.1 * k % 0.3), bh * 0.6, frac(p + off) * 1.3 - 0.05, [theme.c2, theme.c3, '#FFFFFF'], 20));
  if (fx.includes('bolts')) for (let i = 0; i < 2; i++) { const t = frac(p * 2 + i * 0.5), al = win(t, 0, 0.22); if (al <= 0) continue; ctx.save(); ctx.globalAlpha = al; const bx = x + bw * (0.25 + 0.5 * i) + Math.floor(p * 2 + i * 0.5) * 17 % 40; bolt(ctx, bx, y, bx + 14, y + bh, i + Math.floor(p * 2 + i * 0.5) * 5, theme.c3, 2); ctx.restore(); }
  ctx.restore();
}
