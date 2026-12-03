import io, os, subprocess, json
from playwright.sync_api import sync_playwright
from PIL import Image
RAW='/home/claude/repo/app/src/main/res/raw'
jobs=[]  # (kind, idx, N, fps, name)
for i in range(8):
    jobs.append(('label',i,24,8,f'sov_lb_r{i+1}'))
    jobs.append(('frame',i,30,10,f'sov_cf_r{i+1}'))
    if i>=3:
        jobs.append(('name',i,24,8,f'sov_np_r{i+1}'))
        jobs.append(('orn',i,30,10,f'sov_co_r{i+1}'))
        jobs.append(('fx',i,36,12,f'sov_cx_r{i+1}'))
os.makedirs('/tmp/sov/out4',exist_ok=True)
with sync_playwright() as p:
    b=p.chromium.launch(channel='chrome'); pg=b.new_page(viewport={'width':700,'height':300})
    pg.goto('file:///tmp/sov/harness3.html')
    json.dump(pg.evaluate("themes"),open('/tmp/sov/themes.json','w'))
    for kind,i,N,fps,nm in jobs:
        d=f'/tmp/sov/fr4/{nm}'; os.makedirs(d,exist_ok=True)
        for k in range(N):
            pg.evaluate(f"part('{kind}',{i},{k/N})")
            Image.open(io.BytesIO(pg.locator('#c').screenshot(omit_background=True))).convert('RGBA').save(f'{d}/{k:03d}.png')
        subprocess.run(['ffmpeg','-y','-loglevel','error','-framerate',str(fps),'-i',f'{d}/%03d.png','-c:v','libwebp_anim','-lossless','0','-q:v','55','-loop','0',f'/tmp/sov/out4/{nm}.webp'],check=True)
        print(nm,os.path.getsize(f'/tmp/sov/out4/{nm}.webp')//1024,flush=True)
    b.close()
