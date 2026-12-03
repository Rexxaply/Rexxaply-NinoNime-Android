import io, os, subprocess, sys
from playwright.sync_api import sync_playwright
from PIL import Image
N=48; SZ=256; FPS=12
os.makedirs('/tmp/sov/out',exist_ok=True)
names_r=['Peasant','Apprentice','Adventurer','Fighter','Paladin','Archmage','Hero','Dragon Emperor']
with sync_playwright() as p:
    b=p.chromium.launch(channel='chrome'); pg=b.new_page(viewport={'width':512,'height':512})
    pg.goto('file:///tmp/sov/harness.html')
    nr=len(pg.evaluate("ALL.rank")); ns=len(pg.evaluate("ALL.spec"))
    names=pg.evaluate("ALL.spec.map(t=>t.name||t.id||'')")
    jobs=[('rank',i,f'rank_{i}_{names_r[i].replace(" ","_")}') for i in range(nr)]+[('spec',i,f'spec_{i+1:02d}_{str(names[i]).replace(" ","_")}') for i in range(ns)]
    for kind,i,nm in jobs:
        d=f'/tmp/sov/fr/{nm}'; os.makedirs(d,exist_ok=True)
        for k in range(N):
            pg.evaluate(f"draw('{kind}',{i},{k/N},512)")
            Image.open(io.BytesIO(pg.locator('#c').screenshot(omit_background=True))).convert('RGBA').resize((SZ,SZ),Image.LANCZOS).save(f'{d}/{k:03d}.png')
        subprocess.run(['ffmpeg','-y','-loglevel','error','-framerate',str(FPS),'-i',f'{d}/%03d.png','-c:v','libwebp_anim','-lossless','0','-q:v','50','-loop','0',f'/tmp/sov/out/{nm}.webp'],check=True)
        print(nm, os.path.getsize(f'/tmp/sov/out/{nm}.webp')//1024,'KB',flush=True)
    b.close()
