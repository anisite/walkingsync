import numpy as np, potrace
from PIL import Image
from scipy.ndimage import gaussian_filter
im=np.asarray(Image.open("big.png").convert("RGB")).astype(float)
S=3
bg=np.array([5,16,35.])
lum=im.max(axis=2)
def trace(mask_soft, thr=0.5, alphamax=1.25, opt=1.0, turd=40):
    bm=potrace.Bitmap(mask_soft<=thr)
    pl=bm.trace(turdsize=turd,alphamax=alphamax,opttolerance=opt)
    d=[]
    for c in pl:
        sp=c.start_point; d.append(f"M{sp.x/S:.2f},{sp.y/S:.2f}")
        for seg in c.segments:
            if seg.is_corner:
                d.append(f"L{seg.c.x/S:.2f},{seg.c.y/S:.2f}L{seg.end_point.x/S:.2f},{seg.end_point.y/S:.2f}")
            else:
                d.append(f"C{seg.c1.x/S:.2f},{seg.c1.y/S:.2f} {seg.c2.x/S:.2f},{seg.c2.y/S:.2f} {seg.end_point.x/S:.2f},{seg.end_point.y/S:.2f}")
        d.append("Z")
    return "".join(d)
H=im.shape[0]
split=int(700*S)
# marque : pixels vifs (néon) au-dessus du texte ; texte : pixels clairs en dessous
neon=(lum>120).astype(float); neon[split:,:]=0
text=(lum>150).astype(float); text[:split,:]=0
sm=lambda m,s:gaussian_filter(m,s)
dm=trace(sm(neon,9.0),0.5,1.3,1.5)
dt=trace(sm(text,6.0),0.5,1.0,1.0)
open("mark.d","w").write(dm); open("text.d","w").write(dt)
print(len(dm),len(dt))
