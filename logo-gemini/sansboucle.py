import numpy as np, potrace
from PIL import Image
from scipy.ndimage import gaussian_filter
exec(open("lisser.py").read().split("H=im.shape[0]")[0])   # recharge im, trace()
S=3
h,w=lum.shape
yy,xx=np.mgrid[0:h,0:w]; X=xx/S; Y=yy/S
x0,x1,y0,y1,r=279.5,743.5,197.5,665.0,95.0
cx=np.clip(X,x0+r,x1-r); cy=np.clip(Y,y0+r,y1-r)
# distance au bord du rectangle arrondi (ligne centrale du cadre)
inside=(X>=x0+r)&(X<=x1-r)|(Y>=y0+r)&(Y<=y1-r)
d_corner=np.hypot(X-cx,Y-cy)-r
d_edge=np.minimum.reduce([np.abs(X-x0),np.abs(X-x1),np.abs(Y-y0),np.abs(Y-y1)])
dist=np.where(inside,d_edge,np.abs(d_corner))
band=dist<15
keep=np.zeros_like(band)
keep|=(X<300)&(Y>458)&(Y<512)
keep|=(X>720)&(Y>436)&(Y<476)
neon=(lum>120).astype(float); neon[700*S:,:]=0
neon[band&~keep]=0
from scipy.ndimage import label
lab,nn=label(neon>0)
sizes=np.bincount(lab.ravel())
small=np.isin(lab,[i for i in range(1,nn+1) if sizes[i]<6000])
neon[small]=0
neon[(X<345)]=0
from scipy.ndimage import binary_opening
rr=int(8*S); yy2,xx2=np.ogrid[-rr:rr+1,-rr:rr+1]; disk=(xx2**2+yy2**2)<=rr*rr
op=binary_opening(neon>0,structure=disk)
region=(X<420)&(Y>330)&(Y<480)
neon=np.where(region,op.astype(float),neon)
dm=trace(gaussian_filter(neon,9.0),0.5,1.3,1.5,turd=400)
open("mark-sans-boucle.d","w").write(dm)
import re
nums=[float(v) for v in re.findall(r'-?\d+\.?\d*',dm)]
xs=nums[0::2]; ys=nums[1::2]
print(min(xs),max(xs),min(ys),max(ys))
