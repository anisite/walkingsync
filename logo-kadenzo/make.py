BGC="#040B1F"
GRAD='<linearGradient id="n" gradientUnits="userSpaceOnUse" x1="200" y1="0" x2="830" y2="0"><stop offset="0" stop-color="#FF4B2B"/><stop offset="0.5" stop-color="#FF3D6E"/><stop offset="1" stop-color="#D63FDC"/></linearGradient>'
FILT='<filter id="gl" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="14"/></filter><filter id="gl2" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="5"/></filter>'
# cadre : carré arrondi avec deux ouvertures (gauche pour la boucle, droite pour le battement)
FRAME="M 290,395 V 285 Q 290,190 385,190 H 650 Q 745,190 745,285 V 408 M 745,492 V 575 Q 745,670 650,670 H 385 Q 290,670 290,575 V 508"
K=("M 302,452 C 250,478 204,456 207,416 C 211,372 268,372 305,420 "
   "C 345,472 392,360 436,302 C 450,284 470,296 462,326 C 440,420 392,520 372,562 C 362,584 392,592 408,572 "
   "M 596,304 C 568,296 538,322 512,356 C 484,392 452,420 436,446 "
   "M 450,430 C 500,452 540,470 568,500 C 590,524 596,548 612,560")
ECG="M 520,452 H 586 L 606,418 L 624,480 L 656,340 L 680,524 L 702,414 L 722,452 H 818"
def layer(d,w):
    return (f'<g fill="none" stroke-linecap="round" stroke-linejoin="round">'
            f'<path d="{d}" stroke="url(#n)" stroke-width="{w+10}" filter="url(#gl)" opacity="0.85"/>'
            f'<path d="{d}" stroke="url(#n)" stroke-width="{w}"/>'
            f'<path d="{d}" stroke="#FFD9CF" stroke-opacity="0.55" stroke-width="{max(3,w//5)}"/></g>')
def svg(body,vb="0 0 1024 1024",bg=True):
    r=f'<rect width="1024" height="1024" fill="{BGC}"/>' if bg else ''
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}" width="1024" height="1024"><defs>{GRAD}{FILT}</defs>{r}{body}</svg>'
mark=layer(FRAME,22)+layer(K,36)+layer(ECG,18)
text='<text x="512" y="858" text-anchor="middle" font-family="Montserrat, Poppins, Segoe UI, Arial, sans-serif" font-weight="600" font-size="190" fill="#F4F0FF" letter-spacing="-2">kadenzo</text>'
open("kadenzo-logo.svg","w",encoding="utf-8").write(svg(mark+text))
open("kadenzo-mark.svg","w",encoding="utf-8").write(svg(mark))
