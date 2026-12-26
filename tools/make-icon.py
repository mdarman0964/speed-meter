import math, os
from PIL import Image, ImageDraw
ROOT=os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),"app/src/main/res")
BG=(13,17,23,255); CYAN=(34,211,238,255); GREEN=(88,214,141,255); GOLD=(245,197,66,255); WHITE=(255,255,255,255); MUTED=(150,160,175,255)
SEGS=[(150,230,CYAN),(230,310,GREEN),(310,390,GOLD)]
def pt(cx,cy,r,a):
    a=math.radians(a); return (cx+r*math.cos(a), cy+r*math.sin(a))

def draw(size, round_icon=False):
    S=4; img=Image.new("RGBA",(size*S,size*S),(0,0,0,0)); d=ImageDraw.Draw(img)
    w=size*S
    if round_icon:
        d.ellipse([0,0,w-1,w-1],fill=BG)
    else:
        d.rounded_rectangle([0,0,w-1,w-1],radius=int(w*0.22),fill=BG)
    cx,cy=w*0.5,w*0.54; r=w*0.32; lw=max(2,int(w*0.065))
    for a0,a1,col in SEGS:
        d.arc([cx-r,cy-r,cx+r,cy+r],start=a0,end=a1,fill=col,width=lw)
    for a in range(150,391,40):
        p1=pt(cx,cy,r*0.72,a); p2=pt(cx,cy,r*0.86,a)
        d.line([p1,p2],fill=MUTED,width=max(2,int(w*0.018)))
    tip=pt(cx,cy,r*0.78,315); tail=pt(cx,cy,r*0.22,135)
    d.line([tail,tip],fill=WHITE,width=max(3,int(w*0.045)))
    cr=w*0.055; d.ellipse([cx-cr,cy-cr,cx+cr,cy+cr],fill=GOLD)
    # download arrow under gauge
    ay=cy+r*0.62; ah=w*0.09
    d.line([(cx,ay-ah/2),(cx,ay+ah/2)],fill=CYAN,width=max(2,int(w*0.03)))
    d.polygon([(cx-w*0.045,ay+ah*0.12),(cx+w*0.045,ay+ah*0.12),(cx,ay+ah/2)],fill=CYAN)
    return img.resize((size,size),Image.LANCZOS)

for folder,size in [("mipmap-mdpi",48),("mipmap-hdpi",72),("mipmap-xhdpi",96),("mipmap-xxhdpi",144),("mipmap-xxxhdpi",192)]:
    os.makedirs(f"{ROOT}/{folder}",exist_ok=True)
    draw(size,False).save(f"{ROOT}/{folder}/ic_launcher.png")
    draw(size,True).save(f"{ROOT}/{folder}/ic_launcher_round.png")

# Adaptive foreground vector, 108dp canvas, gauge inside safe zone
cx,cy,r=54,58,32
def f(p): return f"{p[0]:.1f},{p[1]:.1f}"
paths=[]
for a0,a1,col in SEGS:
    hexcol="#%02X%02X%02X"%col[:3]
    paths.append(f'    <path android:pathData="M{f(pt(cx,cy,r,a0))} A{r},{r} 0 0 1 {f(pt(cx,cy,r,a1))}" android:strokeColor="{hexcol}" android:strokeWidth="7" android:strokeLineCap="round" android:fillColor="#00000000"/>')
for a in range(150,391,40):
    paths.append(f'    <path android:pathData="M{f(pt(cx,cy,r*0.72,a))} L{f(pt(cx,cy,r*0.86,a))}" android:strokeColor="#96A0AF" android:strokeWidth="2" android:strokeLineCap="round"/>')
tip=pt(cx,cy,r*0.78,315); tail=pt(cx,cy,r*0.22,135)
paths.append(f'    <path android:pathData="M{f(tail)} L{f(tip)}" android:strokeColor="#FFFFFF" android:strokeWidth="5" android:strokeLineCap="round"/>')
paths.append(f'    <path android:pathData="M{cx-6},{cy} a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0" android:fillColor="#F5C542"/>')
paths.append(f'    <path android:pathData="M{cx},84 L{cx},94 M{cx-5},89 L{cx},94 L{cx+5},89" android:strokeColor="#22D3EE" android:strokeWidth="3.5" android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="#00000000"/>')
vector='''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
'''+"\n".join(paths)+"\n</vector>\n"
open(f"{ROOT}/drawable/ic_launcher_foreground.xml","w").write(vector)
open(f"{ROOT}/drawable/ic_launcher_background.xml","w").write('''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z" android:fillColor="#0D1117"/>
</vector>
''')
for name in ("ic_launcher.xml","ic_launcher_round.xml"):
    open(f"{ROOT}/mipmap-anydpi-v26/{name}","w").write('''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
</adaptive-icon>
''')
print("icons generated")
