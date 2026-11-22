# Compose les images promo du Play Store a partir des captures reelles
# (barre d'etat retiree, barre orange "donnees simulees" effacee).
import os, subprocess
from PIL import Image

D = "captures"
OUT = "images"
EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
BG = (15, 15, 17)

TEXTS = {
    "fr": {
        "ride": ("Chaque intervalle, guidé en direct", "Puissance cible, FC et zones de couleur"),
        "securite": ("Ton cœur d'abord", "La puissance baisse toute seule si ta FC monte trop"),
        "paysage": ("Tout d'un coup d'œil, même en paysage", "Ton profil de séance avec puissance et fréquence cardiaque"),
    },
    "en": {
        "ride": ("Every interval, guided live", "Target power, heart rate and color zones"),
        "securite": ("Your heart comes first", "Power drops automatically if your heart rate climbs too high"),
        "paysage": ("Everything at a glance, even in landscape", "Your workout profile with power and heart rate"),
    },
}
ORDER = [("ride", False, "01-seance-velo"), ("securite", False, "02-securite-fc"), ("paysage", True, "03-paysage")]


def prep(src, dst, land):
    im = Image.open(src).convert("RGB")
    w, h = im.size
    px = im.load()
    # efface la barre orange (lignes dominées par du orange vif)
    for y in range(h):
        n = sum(1 for x in range(0, w, 4) if px[x, y][0] > 200 and 40 < px[x, y][1] < 120 and px[x, y][2] < 60)
        if n > (w // 4) * 0.5:
            for yy in range(max(0, y - 1), min(h, y + 2)):
                for x in range(w):
                    px[x, yy] = BG
    top, bot = (70, 40) if land else (150, 50)
    im.crop((0, top, w, h - bot)).save(dst)


def page(img, title, sub, land, out):
    W, H = (1920, 1080) if land else (1080, 1920)
    ip = os.path.abspath(img).replace("\\", "/")
    if land:
        body = f'''<div class="t" style="left:90px;top:48px;width:1740px"><h1 style="font-size:60px">{title}</h1><p style="font-size:32px">{sub}</p></div>
        <img src="file:///{ip}" style="position:absolute;left:110px;top:290px;width:1700px;height:auto;border-radius:30px;border:2px solid #2a2a30">'''
    else:
        body = f'''<div class="t" style="left:60px;top:70px;width:960px;text-align:center"><h1 style="font-size:64px">{title}</h1><p style="font-size:34px">{sub}</p></div>
        <img src="file:///{ip}" style="position:absolute;left:50%;transform:translateX(-50%);top:300px;height:1560px;width:auto;border-radius:44px;border:2px solid #2a2a30">'''
    html = f'''<html><body style="margin:0;width:{W}px;height:{H}px;overflow:hidden;background:radial-gradient(ellipse at 50% 0%,#1d2b25 0%,#0F0F11 62%);font-family:'Segoe UI',Arial,sans-serif;position:relative">
    <style>.t{{position:absolute;color:#F2F5F3}}h1{{margin:0 0 14px;font-weight:700}}p{{margin:0;color:#A7ADB5}}</style>{body}</body></html>'''
    hp = out + ".html"
    open(hp, "w", encoding="utf-8").write(html)
    subprocess.run([EDGE, "--headless", "--disable-gpu", f"--screenshot={os.path.abspath(out)}", f"--window-size={W},{H}",
                    "file:///" + os.path.abspath(hp).replace("\\", "/")], capture_output=True)
    os.remove(hp)


if __name__ == "__main__":
    os.makedirs("work", exist_ok=True)
    for lang in ("fr", "en"):
        os.makedirs(f"{OUT}/{lang}", exist_ok=True)
        for key, land, name in ORDER:
            src = f"{D}/{lang}/{key}.png"
            if not os.path.exists(src):
                print("absent", src)
                continue
            prepared = f"work/{lang}-{name}.png"
            prep(src, prepared, land)
            t, s = TEXTS[lang][key]
            page(prepared, t, s, land, f"{OUT}/{lang}/{name}.png")
    print("ok")
