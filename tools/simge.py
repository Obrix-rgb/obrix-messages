#!/usr/bin/env python3
"""Obrix Messages simgesini üretir (PIL). Harici varlık yok."""
from PIL import Image, ImageDraw
import os

N = 1024
A = (46, 211, 183)
B = (59, 130, 246)
KOYU = (8, 19, 26)

def kar(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))

def gradyan():
    img = Image.new("RGB", (N, N))
    d = ImageDraw.Draw(img)
    for y in range(N):
        t = y / (N - 1)
        d.line([(0, y), (N, y)], fill=kar(A, B, t))
    kat = Image.new("RGB", (N, N))
    dk = ImageDraw.Draw(kat)
    for x in range(N):
        t = x / (N - 1)
        dk.line([(x, 0), (x, N)], fill=kar((255, 255, 255), (120, 180, 255), t))
    return Image.blend(img, kat, 0.18)

def yuvarlak_maske(boyut, yaricap_oran=0.225):
    m = Image.new("L", (boyut, boyut), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([0, 0, boyut - 1, boyut - 1], radius=int(boyut * yaricap_oran), fill=255)
    return m

def launcher(boyut):
    img = gradyan()
    kat = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    d = ImageDraw.Draw(kat)
    sol, sag = int(N * 0.20), int(N * 0.80)
    ust, alt = int(N * 0.29), int(N * 0.66)
    d.rounded_rectangle([sol, ust, sag, alt], radius=int(N * 0.10), fill=KOYU + (235,))
    d.polygon([(int(N * 0.33), alt - 6), (int(N * 0.33), int(N * 0.78)),
               (int(N * 0.47), alt - 6)], fill=KOYU + (235,))
    cy = (ust + alt) / 2
    r = N * 0.036
    for oran in (0.36, 0.50, 0.64):
        cx = N * oran
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=A + (255,))
    img = img.convert("RGBA")
    img.alpha_composite(kat)
    sonuc = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    sonuc.paste(img, (0, 0), yuvarlak_maske(N))
    return sonuc.resize((boyut, boyut), Image.LANCZOS)

def kucuk(boyut=96):
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    sol, sag = int(N * 0.12), int(N * 0.88)
    ust, alt = int(N * 0.22), int(N * 0.70)
    d.rounded_rectangle([sol, ust, sag, alt], radius=int(N * 0.14), fill=(255, 255, 255, 255))
    d.polygon([(int(N * 0.30), alt - 4), (int(N * 0.30), int(N * 0.85)),
               (int(N * 0.48), alt - 4)], fill=(255, 255, 255, 255))
    return img.resize((boyut, boyut), Image.LANCZOS)

def main():
    kok = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    res = os.path.join(kok, "app", "res")
    for klasor, px in (("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
                       ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)):
        yol = os.path.join(res, klasor, "ikon.png")
        os.makedirs(os.path.dirname(yol), exist_ok=True)
        launcher(px).save(yol, optimize=True)
    kucuk(96).save(os.path.join(res, "drawable", "ikon_kucuk.png"), optimize=True)
    launcher(512).save(os.path.join(kok, "simge-onizleme.png"))
    print("simge hazır")

if __name__ == "__main__":
    main()
