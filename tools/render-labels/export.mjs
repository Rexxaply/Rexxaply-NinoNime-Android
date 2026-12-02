import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { chromium } from '/opt/npm-tools/node_modules/playwright/index.mjs';

const FPS = 24, FRAMES = 48, OUT_DIR = path.resolve('out');
fs.mkdirSync(OUT_DIR, { recursive: true });
const KINDS = (process.argv[2] || 'label').split(',');

function renderWebp(page, rankId, kind) {
  return new Promise(async (resolve, reject) => {
    const outPath = path.join(OUT_DIR, `${kind}_${rankId}.webp`);
    const ff = spawn('ffmpeg', ['-y','-loglevel','error','-f','image2pipe','-vcodec','png','-framerate',String(FPS),'-i','-',
      '-vcodec','libwebp','-lossless','0','-q:v','82','-preset','drawing','-loop','0','-pix_fmt','yuva420p',outPath]);
    ff.on('error', reject);
    ff.on('close', (code) => (code === 0 ? resolve(outPath) : reject(new Error(`ffmpeg exit ${code}`))));
    try {
      const canvas = page.locator('#export');
      for (let i = 0; i < FRAMES; i++) {
        await page.evaluate(([id,k,t]) => window.renderAsset(id,k,t), [rankId, kind, i / FRAMES]);
        const png = await canvas.screenshot({ type: 'png', omitBackground: true });
        if (i === 0) fs.writeFileSync(path.join(OUT_DIR, `${kind}_${rankId}.png`), png);
        if (!ff.stdin.write(png)) await new Promise((r) => ff.stdin.once('drain', r));
      }
      ff.stdin.end();
    } catch (err) { ff.kill(); reject(err); }
  });
}
const browser = await chromium.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox'] });
const page = await browser.newPage({ viewport: { width: 700, height: 600 } });
await page.goto(`${pathToFileURL(path.resolve('render.html')).href}?export=1`);
const ranks = await page.evaluate(() => window.RANKS.map((r) => r.id));
for (const id of ranks) for (const kind of KINDS) console.log('Saved:', path.basename(await renderWebp(page, id, kind)));
await browser.close();
