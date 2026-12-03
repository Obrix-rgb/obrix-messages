#!/usr/bin/env python3
"""APK paketleyici: Android 11+ (targetSdk>=30) kuralı gereği resources.arsc
SIKISTIRILMAMIŞ (STORED) ve 4 bayta hizalı olur. Diğer girdiler deflate edilir.

Elle ZIP yazılır; local header'a hizalama için extra field (0xd935) eklenir.
"""
import struct, zipfile, zlib, sys, os, binascii

ALIGN = 4
STORED = ("resources.arsc",)


def deflate(data):
    # ZIP, HAM deflate bekler (zlib başlığı yok): raw deflate stream
    c = zlib.compressobj(9, zlib.DEFLATED, -15)
    return c.compress(data) + c.flush()


def crc(b):
    return binascii.crc32(b) & 0xFFFFFFFF


def build(entries, out):  # entries: [(arcname, path)]
    body = bytearray()
    central = bytearray()

    for name, path in entries:
        data = open(path, "rb").read()
        stored = name in STORED
        comp = data if stored else deflate(data)
        method = 0 if stored else 8
        c = crc(data)

        # hizalama: veri konumu ALIGN'a tam bölünsün (extra field id 0xd935)
        name_b = name.encode("utf-8")
        extra = b""
        if stored:
            off0 = len(body) + 30 + len(name_b)
            p = (ALIGN - ((off0 + 6) % ALIGN)) % ALIGN
            extra = struct.pack("<HHH", 0xd935, 2 + p, ALIGN) + b"\x00" * p
            assert (off0 + len(extra)) % ALIGN == 0, (off0, len(extra))

        local_off = len(body)
        body += struct.pack("<IHHHHHIIIHH", 0x04034B50, 20, 0x0800 | (0 if not stored else 0),
                            method, 0, 0x21, c, len(comp), len(data), len(name_b), len(extra))
        body += name_b + extra
        if stored:
            assert len(body) % ALIGN == 0, "hizalama kaydı"
        body += comp

        central += struct.pack("<IHHHHHHIIIHHHHHII", 0x02014B50, 20, 20, 0x0800, method,
                               0, 0x21, c, len(comp), len(data), len(name_b),
                               len(extra), 0, 0, 0, 0o644 << 16, local_off)
        central += name_b + extra

    cd_start = len(body)
    body += central
    body += struct.pack("<IHHHHIIH", 0x06054B50, 0, 0, len(entries), len(entries),
                        len(central), cd_start, 0)
    with open(out, "wb") as f:
        f.write(body)
    return out


if __name__ == "__main__":
    out = sys.argv[1]
    entries = []
    for a in sys.argv[2:]:
        arc, path = a.split("=", 1)
        entries.append((arc, path))
    build(entries, out)
    z = zipfile.ZipFile(out)
    print("  ", out, os.path.getsize(out), "bayt · zip testi:", z.testzip() is None)
    for i in z.infolist():
        print(f"      {i.filename:32s} method={i.compress_type} boyut={i.file_size}")
