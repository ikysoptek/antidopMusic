import numpy as np, math, os
from PIL import Image, ImageFilter
from scipy import ndimage as ndi

RES='/home/claude/work/antidop/vortex-music/app/src/main/res'
SRC='/mnt/user-data/uploads/1001681151.jpg'
im=Image.open(SRC).convert('RGB'); a=np.asarray(im).astype(np.int16)
H,W=a.shape[:2]
gray=a.max(axis=2)
bgmask=gray<=14
lab,_=ndi.label(bgmask)
outside=lab==lab[0,0]
ys,xs=np.where(~outside); x0,x1,y0,y1=xs.min(),xs.max(),ys.min(),ys.max()
side=min(x1-x0+1,y1-y0+1); cx0=(x0+x1)//2; cy0=(y0+y1)//2
print('squircle bbox',x0,x1,y0,y1)
# isi sudut dengan piksel terdekat di dalam squircle -> persegi penuh
idx=ndi.distance_transform_edt(outside,return_indices=True)[1]
filled=a.copy()
filled[outside]=a[idx[0][outside],idx[1][outside]]
fill_img=Image.fromarray(filled.astype(np.uint8))
box=(cx0-side//2,cy0-side//2,cx0+side//2,cy0+side//2)
full=fill_img.crop(box)
# squircle dengan alpha (sudut transparan, tepi di-feather)
alpha=Image.fromarray(((~outside)*255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2))
sq=im.convert('RGBA'); sq.putalpha(alpha); sq=sq.crop(box)

def circle_mask(n,feather=0.0,r=None):
    yy,xx=np.mgrid[0:n,0:n]; c=(n-1)/2
    r=r or n/2
    d=np.sqrt((xx-c)**2+(yy-c)**2)
    return np.clip((r-d)/max(feather,1e-6)+0.5,0,1) if feather>0 else (d<=r).astype(float)

def circ_rgba(img,n):
    t=img.convert('RGB').resize((n,n),Image.LANCZOS).convert('RGBA')
    m=Image.fromarray((circle_mask(n,1.5)*255).astype(np.uint8)); t.putalpha(m); return t

# 1. gambar in-app (JPG 1024)
flat=Image.new('RGBA',sq.size,(13,16,19,255)); flat.alpha_composite(sq)
flat=flat.convert('RGB').resize((1024,1024),Image.LANCZOS)
flat.save(f'{RES}/drawable/antidop_icon.jpg',quality=95)
flat.save(f'{RES}/drawable/antidop_mark.jpg',quality=95)

# 2. ikon legacy
sizes={'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}
for d,n in sizes.items():
    p=f'{RES}/mipmap-{d}'
    sq.resize((n,n),Image.LANCZOS).save(f'{p}/ic_launcher.png')
    circ_rgba(flat,n).save(f'{p}/ic_launcher_round.png')
    sq.resize((n,n),Image.LANCZOS).save(f'{p}/ic_launcher_static.png')
    circ_rgba(flat,n).save(f'{p}/ic_launcher_static_round.png')

# 3. adaptive foreground + monokrom (emblem lingkaran)
ecx,ecy,er=1024,1024,628
yy,xx=np.mgrid[0:H,0:W]
dist=np.sqrt((xx-ecx)**2+(yy-ecy)**2)
# warna latar adaptive = rata-rata dalam cincin 640-700 px
ring=(dist>690)&(dist<760)&(~outside)
bgcol=tuple(int(v) for v in a[ring].mean(axis=0))
print('bg',bgcol)
emb=im.crop((ecx-er,ecy-er,ecx+er,ecy+er)).convert('RGBA')
em=circle_mask(2*er,10.0)
emb.putalpha(Image.fromarray((em*255).astype(np.uint8)))
lum=(0.2126*a[...,0]+0.7152*a[...,1]+0.0722*a[...,2])
mono_a=np.clip((lum-95)/90,0,1)*(dist<=er-40)
mono=Image.new('RGBA',(W,H),(255,255,255,0)); mono.putalpha(Image.fromarray((mono_a*255).astype(np.uint8)))
mono=mono.crop((ecx-er,ecy-er,ecx+er,ecy+er))
dens={'mdpi':108,'hdpi':162,'xhdpi':216,'xxhdpi':324,'xxxhdpi':432}
for d,C in dens.items():
    D=int(C*0.62)
    for src,name in ((emb,'ic_launcher_foreground.png'),(mono,'ic_launcher_monochrome.png')):
        canvas=Image.new('RGBA',(C,C),(0,0,0,0))
        t=src.resize((D,D),Image.LANCZOS)
        canvas.alpha_composite(t,((C-D)//2,(C-D)//2))
        canvas.save(f'{RES}/mipmap-{d}/{name}')
hexcol='#%02X%02X%02X'%bgcol
open(f'{RES}/values/ic_launcher_background.xml','w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">{hexcol}</color>
    <color name="ic_launcher_static_background">{hexcol}</color>
</resources>
''')
for f in ('ic_launcher.xml','ic_launcher_round.xml'):
    p=f'{RES}/mipmap-anydpi-v26/{f}'
    s=open(p).read().replace('<monochrome android:drawable="@mipmap/ic_launcher_foreground" />','<monochrome android:drawable="@mipmap/ic_launcher_monochrome" />')
    open(p,'w').write(s)

# 4. vektor monogram (tintable) — koordinat dari logo, viewport 1000
def T(x,y): return ((x-965)*0.88+500,(y-965)*0.88+500)
def poly(pts): return 'M'+' L'.join('%.1f,%.1f'%T(*p) for p in pts)+' Z'
def circle(cx,cy,r):
    x,y=T(cx,cy); r*=0.88
    return f'M{x-r:.1f},{y:.1f} a{r:.1f},{r:.1f} 0 1,0 {2*r:.1f},0 a{r:.1f},{r:.1f} 0 1,0 {-2*r:.1f},0 Z'
def rrect(x0,y0,x1,y1):
    r=(x1-x0)/2
    ax0,ay0=T(x0,y0); ax1,ay1=T(x1,y1); r=(ax1-ax0)/2
    return f'M{ax0:.1f},{ay0+r:.1f} a{r:.1f},{r:.1f} 0 0,1 {2*r:.1f},0 L{ax1:.1f},{ay1-r:.1f} a{r:.1f},{r:.1f} 0 0,1 {-2*r:.1f},0 Z'
A_poly=poly([(905,583),(1030,583),(1310,1330),(1180,1330),(965,742),(750,1330),(622,1330)])
def ring_path(r,stroke): return circle(965,965,r+stroke/2)+' '+circle(965,965,r-stroke/2)
note=' '.join([
    rrect(953,1022,969,1215),              # tangkai
    poly([(969,1022),(1010,1060),(1012,1100),(990,1075),(969,1062)]),  # bendera
    circle(942,1212,24).replace('a','a'),  # kepala not
])
bars=' '.join(rrect(x-8,y0,x+8,y1) for x,y0,y1 in [(868,1105,1195),(1062,1105,1195),(910,1118,1160),(1018,1118,1160)])
full_path=ring_path(540,16)+' '+ring_path(327,9)+' '+A_poly+' '+note+' '+bars
def vec(paths,size='24dp',color='#FFFFFFFF'):
    body=''.join(f'''
    <path
        android:fillColor="{color}"
        android:fillType="{ft}"
        android:pathData="{d}" />''' for d,ft in paths)
    return f'''<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{size}"
    android:height="{size}"
    android:viewportWidth="1000"
    android:viewportHeight="1000">{body}
</vector>
'''
shapes=[(ring_path(540,16),'evenOdd'),(ring_path(327,9),'evenOdd'),(A_poly,'nonZero')]
shapes+=[(rrect(953,1022,969,1215),'nonZero'),(poly([(969,1022),(1010,1060),(1012,1100),(990,1075),(969,1062)]),'nonZero'),(circle(942,1212,24),'nonZero')]
for x,y0,y1 in [(868,1105,1195),(1062,1105,1195),(910,1118,1160),(1018,1118,1160)]:
    shapes.append((rrect(x-8,y0,x+8,y1),'nonZero'))
import json; json.dump(shapes,open('/tmp/shapes.json','w'))
open(f'{RES}/drawable/app_logo.xml','w').write(vec(shapes,'512dp'))
open(f'{RES}/drawable/app_logo_dark.xml','w').write(vec(shapes,'512dp','#FF000000'))
small=[(ring_path(520,46),'evenOdd'),(A_poly,'nonZero')]
open(f'{RES}/drawable/small_icon.xml','w').write(vec(small))
open(f'{RES}/drawable/ic_notification_icon.xml','w').write(vec(small))
print('done')

# 5. emblem transparan untuk splash/in-app (nodpi)
os.makedirs(f'{RES}/drawable-nodpi',exist_ok=True)
emb.resize((512,512),Image.LANCZOS).save(f'{RES}/drawable-nodpi/antidop_emblem.png')
print('emblem ok')
