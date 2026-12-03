#!/usr/bin/env python3
"""Obrix Messages simgesi: harici kütüphane yok, PNG elle üretilir.
Konuşma balonu biçiminde halka (O) + kuyruk, koyu lacivert zemin."""
import math, struct, zlib, sys, os

SS = 3  # süper örnekleme


def lerp(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def rounded_rect_alpha(x, y, size, radius):
    # merkezden uzaklık tabanlı yuvarlatılmış kare maskesi (0..1 kenar yumuşatma)
    half = size / 2.0
    dx = abs(x - half) - (half - radius)
    dy = abs(y - half) - (half - radius)
    if dx <= 0 and dy <= 0:
        d = 0.0
    else:
        d = math.hypot(max(dx, 0), max(dy, 0))
    return max(0.0, min(1.0, radius - d + 0.5)) if d > 0 else 1.0


def render(size):
    W = size * SS
    half = W / 2.0
    radius = W * 0.235
    # halka
    ring_r = W * 0.255
    ring_w = W * 0.105
    tail = [(W * 0.30, W * 0.62), (W * 0.20, W * 0.80), (W * 0.42, W * 0.70)]
    c1 = (0x6E, 0xE7, 0xFF)   # cyan
    c2 = (0xA7, 0x8B, 0xFA)   # mor
    bg1 = (0x0F, 0x13, 0x1B)
    bg2 = (0x1D, 0x25, 0x38)
    buf = bytearray(W * W * 4)
    for y in range(W):
        for x in range(W):
            a = rounded_rect_alpha(x, y, W, radius)
            if a <= 0:
                continue
            bg = lerp(bg1, bg2, (x + y) / (2.0 * W))
            # halka rengi: açısal gradyan
            dx, dy = x - half, y - half
            ang = (math.atan2(dy, dx) + math.pi) / (2 * math.pi)
            acc = lerp(c1, c2, ang)
            r = math.hypot(dx, dy)
            # halka maskesi
            ring = 1.0 if abs(r - ring_r) <= ring_w / 2 else 0.0
            if ring == 0.0 and abs(r - ring_r) <= ring_w / 2 + 1.5:
                ring = max(0.0, 1.0 - (abs(r - ring_r) - ring_w / 2) / 1.5)
            # balon kuyruğu (üçgen)
            def sign(p1, p2, p3):
                return (p1[0] - p3[0]) * (p2[1] - p3[1]) - (p2[0] - p3[0]) * (p1[1] - p3[1])
            def inside(p):
                d1 = sign(p, tail[0], tail[1]); d2 = sign(p, tail[1], tail[2]); d3 = sign(p, tail[2], tail[0])
                neg = (d1 < 0) or (d2 < 0) or (d3 < 0)
                pos = (d1 > 0) or (d2 > 0) or (d3 > 0)
                return not (neg and pos)
            tl = 1.0 if inside((x, y)) else 0.0
            if ring or tl:
                col = lerp(bg, acc, max(ring, tl))
            else:
                col = bg
            i = (y * W + x) * 4
            buf[i] = int(col[0]); buf[i + 1] = int(col[1]); buf[i + 2] = int(col[2])
            buf[i + 3] = int(a * 255)
    # kutu filtresiyle küçült
    out = bytearray(size * size * 4)
    for y in range(size):
        for x in range(size):
            r = g = b = a = 0
            for j in range(SS):
                for i in range(SS):
                    k = ((y * SS + j) * W + (x * SS + i)) * 4
                    r += buf[k]; g += buf[k + 1]; b += buf[k + 2]; a += buf[k + 3]
            n = SS * SS
            o = (y * size + x) * 4
            al = a // n
            out[o] = r // n; out[o + 1] = g // n; out[o + 2] = b // n; out[o + 3] = al
    return bytes(out)


def png(path, size):
    raw = render(size)
    stride = size * 4
    data = b""
    for y in range(size):
        data += b"\x00" + raw[y * stride:(y + 1) * stride]

    def chunk(tag, payload):
        c = struct.pack(">I", len(payload)) + tag + payload
        return c + struct.pack(">I", zlib.crc32(tag + payload) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) +
                chunk(b"IDAT", zlib.compress(data, 9)) + chunk(b"IEND", b""))
    return os.path.getsize(path)


if __name__ == "__main__":
    out_dir = sys.argv[1] if len(sys.argv) > 1 else "res"
    targets = [(144, "drawable-xhdpi"), (192, "drawable-xxhdpi"), (96, "drawable-hdpi")]
    for size, d in targets:
        os.makedirs(os.path.join(out_dir, d), exist_ok=True)
        p = os.path.join(out_dir, d, "ic_launcher.png")
        print(p, png(p, size), "bayt")
