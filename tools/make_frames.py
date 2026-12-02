#!/usr/bin/env python3
"""Membuat bingkai avatar rank 2-8 (RGBA 1024x1024, lubang tengah transparan) secara prosedural.
Rank 1 (Peasant) berasal dari gambar AI lewat tools/frame_key.py. Hasil -> app/src/main/res/drawable-nodpi/frame_rank_N.png
Jalankan: python3 tools/make_frames.py [rank ...]
"""
import sys, os, math, json
import numpy as np, cv2
S=1024; C=S/2; HOLE=290.0; T=64.0
HOLES={2:290,3:255,4:275,5:205,6:270,7:200,8:255}
RES=os.path.join(os.path.dirname(__file__),'..','app/src/main/res/drawable-nodpi')
META=os.path.join(os.path.dirname(__file__),'frame_meta.json')
yy,xx=np.mgrid[0:S,0:S].astype(np.float32)
D=np.hypot(xx-C,yy-C); ANG=np.arctan2(yy-C,xx-C)
rng=np.random.default_rng(3)
def col(r,g,b):
    a=np.array([r,g,b],np.float32)
    return a/255 if a.max()>1 else a
def fbm(seed,scales=((8,.5),(24,.3),(64,.2))):
    r=np.random.default_rng(seed); o=np.zeros((S,S),np.float32)
    for sc,w in scales:
        o+=cv2.resize(r.random((sc,sc)).astype(np.float32),(S,S),interpolation=cv2.INTER_CUBIC)*w
    return (o-o.min())/(o.max()-o.min()+1e-6)
class Cv:
    def __init__(s): s.P=np.zeros((S,S,3),np.float32); s.A=np.zeros((S,S),np.float32)
    def over(s,rgb,a):
        a=np.clip(a,0,1); s.P=rgb*a[...,None]+s.P*(1-a[...,None]); s.A=a+s.A*(1-a)
    def add(s,rgb,a):  # cahaya aditif: menambah warna dan alpha
        a=np.clip(a,0,1); s.P=s.P+rgb*a[...,None]; s.A=np.clip(s.A+a*0.9,0,1)
def aa(d,edge): return np.clip(edge-d+.5,0,1)
def ringmask(r0,r1): return np.clip(D-r0+.5,0,1)*np.clip(r1-D+.5,0,1)
def shade(mask,base,H=None,bevel=5.0,k=3.0,spec=.35,amb=.42,light=(-.55,-.65,.6)):
    if H is None: H=cv2.GaussianBlur(mask,(0,0),bevel)*bevel
    gx=cv2.Sobel(H,cv2.CV_32F,1,0,ksize=3)/8; gy=cv2.Sobel(H,cv2.CV_32F,0,1,ksize=3)/8
    n=np.dstack([-gx*k,-gy*k,np.ones_like(gx)]); n/=np.linalg.norm(n,axis=2,keepdims=True)
    L=np.array(light,np.float32); L/=np.linalg.norm(L)
    df=np.clip((n*L).sum(2),0,1); hv=L+np.array([0,0,1],np.float32); hv/=np.linalg.norm(hv)
    sp=np.clip((n*hv).sum(2),0,1)**28*spec
    base=np.asarray(base,np.float32)
    if base.ndim==1: base=np.broadcast_to(base,(S,S,3))
    return np.clip(base*(amb+.85*df[...,None])+sp[...,None],0,1)
def poly(pts,aa_=True):
    m=np.zeros((S,S),np.uint8); cv2.fillPoly(m,[np.round(np.array(pts)*16).astype(np.int32)],255,cv2.LINE_AA,4)
    return m.astype(np.float32)/255
def circ(cx,cy,r):
    return np.clip(r-np.hypot(xx-cx,yy-cy)+.5,0,1)
def glow(mask,sigma,gain=1.0): return np.clip(cv2.GaussianBlur(mask,(0,0),sigma)*gain,0,1)
def rot(pts,a,cx=0,cy=0):
    c,s=math.cos(a),math.sin(a); return [(cx+x*c-y*s,cy+x*s+y*c) for x,y in pts]
def feather(base,ang,L,W,tipc=None,bcol=None):
    """bulu: pangkal di base, arah ang (radian)"""
    pts=[];n=18
    for i in range(n+1):
        s=i/n; w=W*math.sin(math.pi*s**.75)*(1-.15*s)
        pts.append((s*L,-w/2))
    for i in range(n,-1,-1):
        s=i/n; w=W*math.sin(math.pi*s**.75)*(1-.15*s)
        pts.append((s*L,w/2))
    pts=rot(pts,ang); return [(base[0]+x,base[1]+y) for x,y in pts]
def wing(cv,side,pc,c0,c1,scale=1.0,rows=3,glowc=None):
    """sayap di sisi kiri(-1)/kanan(+1) dari cincin; pc=pusat. warna c0 pangkal -> c1 ujung"""
    cx0=C+side*(HOLE+T*.55); cy0=C-30
    layers=[]
    for row in range(rows):
        cnt=[9,8,7][row] if rows==3 else 8
        L0=[255,195,135][row]*scale; W=[52,48,44][row]*scale
        for i in range(cnt):
            f=i/(cnt-1)
            a=math.radians(-80+f*160*0.95)  # kipas dari atas ke bawah
            ang=a if side>0 else math.pi-a
            ang+= -side*math.radians(8)*0 
            L=L0*(1-.22*abs(f-.35)*1.2)
            layers.append((row,f,feather((cx0,cy0+ (f-.5)*60*scale),ang,L,W)))
    for row in reversed(range(rows)):
        for r,f,pts in layers:
            if r!=row: continue
            m=poly(pts)
            # gradien warna sepanjang bulu: pakai jarak dari pangkal
            dd=np.clip(np.hypot(xx-cx0,yy-cy0)/(270*scale),0,1)[...,None]
            base=c0*(1-dd)+c1*dd
            base=base*(1-.12*row)
            sh=shade(m,base,bevel=3.2,k=4,spec=.5)
            # garis tulang bulu
            cv.over(sh,m)
def outer_glow(cv,mask,colr,sigma=24,gain=1.6):
    g=glow(mask,sigma,gain)
    P=np.zeros_like(cv.P)+colr
    # tempatkan di belakang: gabung ke bawah
    a=g*(1-cv.A); cv.P=cv.P+P*a[...,None]; cv.A=np.clip(cv.A+a,0,1)
def tube(cv,base,r0=None,r1=None,tex=None,texamp=.3,spec=.4,bevel_k=3.2):
    r0=HOLE if r0 is None else r0; r1=HOLE+T if r1 is None else r1
    m=ringmask(r0,r1); t=np.clip((D-r0)/(r1-r0),0,1)
    H=np.sqrt(np.clip(1-(2*t-1)**2,0,1))*m*18
    b=np.broadcast_to(np.asarray(base,np.float32),(S,S,3)).copy()
    if tex is not None: b=b*(1-texamp+texamp*2*(tex[...,None]-.5)+texamp)
    sh=shade(m,b,H=H,k=2.2,spec=spec)
    cv.over(np.clip(sh,0,1),m); return m
def rim_inner_shadow(cv):  # bayangan tipis tepi dalam supaya avatar terasa masuk
    pass
def emissive_ring(cv,r,w,colr,sigma=8,gain=1.4):
    m=ringmask(r-w/2,r+w/2); cv.add(colr*1.0,m*0.9); cv.add(colr,glow(m,sigma,gain)*.6)
def star4(cx,cy,R,r):
    pts=[]
    for i in range(8):
        a=i*math.pi/4-math.pi/2; rr=R if i%2==0 else r
        pts.append((cx+rr*math.cos(a),cy+rr*math.sin(a)))
    return pts
def crystal(cx,cy,ang,L,W):
    pts=[(0,-W/2),(L*.25,-W*.5),(L,0),(L*.25,W*.5),(0,W/2),(-L*.12,0)]
    pts=rot(pts,ang); return [(cx+x,cy+y) for x,y in pts]
def spike(ang,r0,L,W):
    pts=[(0,-W/2),(L,0),(0,W/2)]; pts=rot(pts,ang)
    ox,oy=C+r0*math.cos(ang),C+r0*math.sin(ang); return [(ox+x,oy+y) for x,y in pts]
def rune_strokes(cv,r,count,colr,size=16,seed=1):
    g=np.random.default_rng(seed); m=np.zeros((S,S),np.uint8)
    for i in range(count):
        a=i/count*2*math.pi; cx=C+r*math.cos(a); cy=C+r*math.sin(a)
        n=g.integers(2,4)
        for _ in range(n):
            p0=(cx+g.uniform(-size,size)*.6,cy+g.uniform(-size,size)*.6); p1=(cx+g.uniform(-size,size)*.6,cy+g.uniform(-size,size)*.6)
            cv2.line(m,(int(p0[0]),int(p0[1])),(int(p1[0]),int(p1[1])),255,3,cv2.LINE_AA)
    m=m.astype(np.float32)/255; cv.add(colr,m*.95); cv.add(colr,glow(m,7,2.2)*.7)
    return m
def gem(cv,cx,cy,r,c):
    m=circ(cx,cy,r); H=np.sqrt(np.clip(1-((xx-cx)**2+(yy-cy)**2)/r**2,0,1))*r*.6
    sh=shade(m,c,H=H,k=1.6,spec=.9,amb=.55); cv.over(sh,m)
    cv.add(c,glow(m,r*.9,1.0)*.5)
def tex_stone(): return fbm(11)
def tex_metal(): return cv2.GaussianBlur(fbm(5,((6,.4),(40,.4),(120,.2))),(0,0),1.2)
# ===================== rank =====================
def r2():
    cv=Cv(); tx=tex_stone()
    # kristal biru mengambang di luar
    for i in range(10):
        a=i/10*2*math.pi+.15; cxp=C+(HOLE+T+30)*math.cos(a); cyp=C+(HOLE+T+30)*math.sin(a)
        L=62 if i%2==0 else 44; m=poly(crystal(cxp,cyp,a,L,24 if i%2==0 else 18))
        cv.over(shade(m,col(80,170,255),bevel=2.6,k=5,spec=.9),m)
        cv.add(col(70,160,255),glow(m,14,1.0)*.55)
    m=tube(cv,col(128,132,142),tex=tx,texamp=.35,spec=.15)
    # retakan & lumut tipis
    rune_strokes(cv,HOLE+T/2,22,col(110,210,255),size=15,seed=4)
    emissive_ring(cv,HOLE+4,3,col(120,215,255),sigma=7,gain=1.2)
    return cv
def r3():
    cv=Cv(); tx=tex_metal()
    wing(cv,-1,0,col(.93,.88,.76),col(.78,.62,.36),scale=.55,rows=2)
    wing(cv,+1,0,col(.93,.88,.76),col(.78,.62,.36),scale=.55,rows=2)
    m=tube(cv,col(178,118,58),tex=tx,texamp=.25,spec=.7)
    # tali kulit
    for a0 in (math.pi/4,3*math.pi/4,5*math.pi/4,7*math.pi/4):
        band=ringmask(HOLE-2,HOLE+T+2)*np.clip(1-np.abs(((ANG-a0+math.pi)%(2*math.pi))-math.pi)/0.11,0,1)
        band=(band>0.5).astype(np.float32); band=cv2.GaussianBlur(band,(0,0),1)
        cv.over(shade(band,col(88,52,28),bevel=3,k=4,spec=.15),band)
        gem(cv,C+(HOLE+T/2)*math.cos(a0),C+(HOLE+T/2)*math.sin(a0),7,col(230,190,90))
    # kompas di atas
    cy=C-(HOLE+T+26); cm=circ(C,cy,34)
    cv.over(shade(cm,col(210,160,70),bevel=4,k=3,spec=.9),cm)
    ci=circ(C,cy,24); cv.over(shade(ci,col(40,32,24),bevel=3,k=2,spec=.2),ci)
    ns=poly(star4(C,cy,22,5)); cv.over(shade(ns,col(240,210,120),bevel=1.5,k=3,spec=.8),ns)
    ew=poly(rot(star4(0,0,16,4),math.pi/4,C,cy)); cv.over(shade(ew,col(200,150,70),bevel=1.5),ew)
    return cv
def r4():
    cv=Cv(); tx=tex_metal()
    # pedang bersilang di atas
    for sgn in (-1,1):
        L=250; ang=math.radians(-90+sgn*38)
        blade=poly([(C+80*math.cos(ang)+x*math.cos(ang)-y*math.sin(ang), C-(HOLE+T)+(80*math.sin(ang))+x*math.sin(ang)+y*math.cos(ang)) for x,y in [(0,-9),(L,-5),(L+34,0),(L,5),(0,9)]])
    spk=np.zeros((S,S),np.float32)
    n=14
    for i in range(n):
        a=i/n*2*math.pi+math.pi/n
        sp=poly(spike(a,HOLE+T-6,78 if i%2==0 else 54,34 if i%2==0 else 28)); spk=np.maximum(spk,sp)
    outer_glow(cv,np.maximum(spk,ringmask(HOLE,HOLE+T)),col(1,.15,.05),sigma=26,gain=1.7)
    cv.over(shade(spk,col(120,125,138),bevel=3.5,k=4,spec=.8),spk)
    tube(cv,col(66,70,80),tex=tx,texamp=.3,spec=.9)
    # retakan lava merah
    crack=np.zeros((S,S),np.uint8); g=np.random.default_rng(9)
    for i in range(26):
        a=g.uniform(0,2*math.pi); r=HOLE+T/2+g.uniform(-16,16); p=(C+r*math.cos(a),C+r*math.sin(a)); q=(p[0]+g.uniform(-34,34),p[1]+g.uniform(-34,34))
        cv2.line(crack,(int(p[0]),int(p[1])),(int(q[0]),int(q[1])),255,2,cv2.LINE_AA)
    crack=crack.astype(np.float32)/255*ringmask(HOLE,HOLE+T)
    cv.add(col(1,.35,.1),crack); cv.add(col(1,.2,.05),glow(crack,6,2.4)*.6)
    emissive_ring(cv,HOLE+3,3,col(1,.3,.1),sigma=6)
    # pedang bersilang
    for sgn in (-1,1):
        cx0,cy0=C+sgn*6, C-(HOLE+T)+4
        ang=math.radians(-90+sgn*42)
        bl=poly([(cx0+x*math.cos(ang)-y*math.sin(ang),cy0+x*math.sin(ang)+y*math.cos(ang)) for x,y in [(26,-8),(150,-5),(178,0),(150,5),(26,8)]])
        cv.over(shade(bl,col(185,190,205),bevel=2.5,k=5,spec=1.0),bl)
        gd=poly([(cx0+x*math.cos(ang)-y*math.sin(ang),cy0+x*math.sin(ang)+y*math.cos(ang)) for x,y in [(22,-30),(34,-30),(34,30),(22,30)]])
        cv.over(shade(gd,col(170,40,30),bevel=2,k=3,spec=.7),gd)
        hl=poly([(cx0+x*math.cos(ang)-y*math.sin(ang),cy0+x*math.sin(ang)+y*math.cos(ang)) for x,y in [(-30,-6),(22,-6),(22,6),(-30,6)]])
        cv.over(shade(hl,col(70,40,28),bevel=2,k=3,spec=.2),hl)
    return cv
def r5():
    cv=Cv()
    wing(cv,-1,0,col(1,1,.97),col(.96,.82,.42),scale=1.0,rows=3)
    wing(cv,+1,0,col(1,1,.97),col(.96,.82,.42),scale=1.0,rows=3)
    # sinar suci di belakang
    halo=ringmask(S*.5-80,S*.5-60)*0
    m=tube(cv,col(236,232,222),spec=.9)
    # tepi emas
    for r in (HOLE+3,HOLE+T-3):
        em=ringmask(r-4,r+4); cv.over(shade(em,col(235,180,60),bevel=2,k=3,spec=1.0),em)
    # lingkaran suci di atas (halo)
    hy=C-(HOLE+T)-62; el=np.clip(1-np.abs(np.hypot((xx-C)/92,(yy-hy)/26)-1)*9,0,1)
    cv.add(col(1,.88,.45),el*.95); cv.add(col(1,.85,.4),glow(el,10,2.2)*.65)
    # permata di empat arah
    for a in (0,math.pi/2,math.pi,-math.pi/2):
        if abs(a+math.pi/2)<.01: continue
        gem(cv,C+(HOLE+T/2)*math.cos(a),C+(HOLE+T/2)*math.sin(a),9,col(70,170,255))
    return cv
def r6():
    cv=Cv(); tx=fbm(21)
    # lingkaran rune terluar
    emissive_ring(cv,448,3,col(.7,.4,1),sigma=9)
    emissive_ring(cv,392,2,col(.6,.35,1),sigma=7)
    rune_strokes(cv,420,30,col(.75,.55,1),size=18,seed=8)
    # kristal melayang
    for i in range(6):
        a=i/6*2*math.pi+math.pi/6; cxp=C+452*math.cos(a); cyp=C+452*math.sin(a)
        cc=col(150,90,255) if i%2==0 else col(80,200,255)
        m=poly(crystal(cxp,cyp,a+math.pi,50,26)); cv.over(shade(m,cc,bevel=2.6,k=5,spec=1.0),m); cv.add(cc,glow(m,14,1)*.6)
    tube(cv,col(80,44,135),tex=tx,texamp=.4,spec=.7)
    emissive_ring(cv,HOLE+4,3,col(.8,.5,1),sigma=7)
    # bintang di atas
    cy=C-(HOLE+T)-22; st=poly(star4(C,cy,40,10)); cv.over(shade(st,col(255,240,200),bevel=2,k=3,spec=1),st)
    cv.add(col(1,.85,1),glow(st,16,1.2)*.8)
    return cv
def r7():
    cv=Cv()
    outer_glow(cv,ringmask(HOLE,HOLE+T+90),col(1,.78,.3),sigma=40,gain=1.2)
    wing(cv,-1,0,col(1,.93,.62),col(.88,.56,.12),scale=1.12,rows=3)
    wing(cv,+1,0,col(1,.93,.62),col(.88,.56,.12),scale=1.12,rows=3)
    tube(cv,col(232,178,58),spec=1.0)
    for r in (HOLE+3,HOLE+T-3):
        em=ringmask(r-3,r+3); cv.over(shade(em,col(255,225,130),bevel=2,k=3,spec=1.0),em)
    for i,a in enumerate((0,math.pi/2,math.pi,math.pi*1.5)):
        cc=col(230,50,60) if i%2==0 else col(60,150,255)
        gem(cv,C+(HOLE+T/2)*math.cos(a),C+(HOLE+T/2)*math.sin(a),11,cc)
    # mahkota
    by=C-(HOLE+T)+6
    pts=[(C-78,by),(C-78,by-38),(C-42,by-12),(C-22,by-62),(C,by-24),(C+22,by-62),(C+42,by-12),(C+78,by-38),(C+78,by)]
    mk=poly(pts); cv.over(shade(mk,col(240,190,70),bevel=3.5,k=3.5,spec=1),mk)
    for gx,gy,cc in ((C,by-14,col(230,50,60)),(C-42,by-4,col(60,150,255)),(C+42,by-4,col(60,150,255))): gem(cv,gx,gy,8,cc)
    return cv
def r8():
    cv=Cv(); tx=tex_metal()
    # api di belakang
    g=np.random.default_rng(5); fl=np.zeros((S,S),np.float32)
    for i in range(18):
        a=math.pi*(.0+1.0*i/17)
        for half in (0,1):
            ang=a+ (math.pi if half else 0)
            L=g.uniform(70,120); W=g.uniform(30,46); base=(C+(HOLE+T-10)*math.cos(ang),C+(HOLE+T-10)*math.sin(ang))
            pts=[(0,-W/2),(L*.35,-W*.65),(L*.7,-W*.3),(L,0),(L*.7,W*.3),(L*.35,W*.65),(0,W/2)]
            pts=rot(pts,ang+g.uniform(-.2,.2)); fl=np.maximum(fl,poly([(base[0]+x,base[1]+y) for x,y in pts]))
    outer_glow(cv,fl,col(1,.35,.05),sigma=30,gain=1.6)
    # lapisan api: merah -> oranye -> kuning (kecilkan)
    fl2=cv2.erode(fl,np.ones((9,9),np.uint8)); fl3=cv2.erode(fl,np.ones((19,19),np.uint8))
    cv.over(col(.85,.12,.05),fl*.97); cv.over(col(1,.5,.08),fl2); cv.over(col(1,.9,.4),fl3*.9)
    # tanduk
    for sgn in (-1,1):
        base=(C+sgn*95,C-(HOLE+T)+14)
        pts=[(0,0),(20*sgn,-30),(46*sgn,-70),(82*sgn,-96),(118*sgn,-86),(80*sgn,-72),(50*sgn,-38),(36*sgn,0)]
        m=poly([(base[0]+x,base[1]+y) for x,y in pts]); cv.over(shade(m,col(52,40,40),bevel=3,k=4,spec=.9),m)
    tube(cv,col(30,26,32),tex=tx,texamp=.25,spec=1.0)
    # retakan lava
    crack=np.zeros((S,S),np.uint8); g=np.random.default_rng(12)
    for i in range(34):
        a=g.uniform(0,2*math.pi); r=HOLE+T/2+g.uniform(-18,18); p=(C+r*math.cos(a),C+r*math.sin(a)); q=(p[0]+g.uniform(-30,30),p[1]+g.uniform(-30,30))
        cv2.line(crack,(int(p[0]),int(p[1])),(int(q[0]),int(q[1])),255,2,cv2.LINE_AA)
    crack=crack.astype(np.float32)/255*ringmask(HOLE,HOLE+T)
    cv.add(col(1,.45,.1),crack); cv.add(col(1,.25,.05),glow(crack,6,2.6)*.7)
    emissive_ring(cv,HOLE+3,3,col(1,.4,.1),sigma=7)
    # cakar di empat sudut
    for a0 in (math.radians(45),math.radians(135),math.radians(225),math.radians(315)):
        for off in (-.12,0,.12):
            a=a0+off; p=spike(a,HOLE+T-10,72,24); m=poly(p); cv.over(shade(m,col(46,36,38),bevel=2.4,k=4,spec=1),m)
    # ornamen kepala naga di atas
    cy=C-(HOLE+T)-6
    hd=poly([(C-46,cy+22),(C-30,cy-24),(C,cy-44),(C+30,cy-24),(C+46,cy+22),(C+18,cy+8),(C,cy+30),(C-18,cy+8)])
    cv.over(shade(hd,col(40,32,36),bevel=3,k=4,spec=1),hd)
    for sgn in (-1,1): gem(cv,C+sgn*17,cy-4,6,col(255,60,20))
    return cv
AI={1,2,3,4,5,6,7,8}  # bingkai dari gambar AI (tools/frame_key.py), jangan ditimpa
RANKS={2:r2,3:r3,4:r4,5:r5,6:r6,7:r7,8:r8}
def save(cv,n):
    a=cv.A; rgb=np.where(a[...,None]>1e-4,cv.P/np.maximum(a[...,None],1e-4),0)
    rgb=np.clip(rgb,0,1); hole=D<HOLE-1
    a=np.where(hole,0,a)
    out=np.dstack([rgb,a]); out=(out*255).astype(np.uint8)
    cv2.imwrite(os.path.join(RES,f'frame_rank_{n}.png'),cv2.cvtColor(out,cv2.COLOR_RGBA2BGRA),[cv2.IMWRITE_PNG_COMPRESSION,9])
    meta=json.load(open(META)) if os.path.exists(META) else {'frames':{},'plates':{}}
    meta['frames'][str(n)]=round(HOLE/C,4); json.dump(meta,open(META,'w'),indent=1)
if __name__=='__main__':
    os.makedirs(RES,exist_ok=True)
    for n in ([int(x) for x in sys.argv[1:]] or [k for k in sorted(RANKS) if k not in AI]):
        HOLE=float(HOLES[n]); D=np.hypot(xx-C,yy-C)
        save(RANKS[n](),n); print('rank',n,'ok')
