#!/usr/bin/env python3
"""Minimal resources.arsc yazıcısı — aapt2 olmadan.

Tek paket (0x7f), tek tip ("drawable"), N adet dosya-tabanlı girdi.
Her girdi: name -> res/<tip>-<density>/<dosya> (global string havuzundaki yol).
"""
import struct, sys, os

RES_TABLE = 0x0002
RES_STRING_POOL = 0x0001
RES_TABLE_PACKAGE = 0x0200
RES_TABLE_TYPE_SPEC = 0x0202
RES_TABLE_TYPE = 0x0201
TYPE_STRING = 0x03


def sp_utf16(strings):
    data = b""
    offs = []
    for s in strings:
        offs.append(len(data))
        enc = s.encode("utf-16-le")
        data += struct.pack("<H", len(enc) // 2) + enc + b"\x00\x00"
    while len(data) % 4:
        data += b"\x00"
    body_start = 28 + 4 * len(strings)
    hdr = struct.pack("<HHI", RES_STRING_POOL, 28, 28 + 4 * len(strings) + len(data))
    body = struct.pack("<IIIII", len(strings), 0, 0, body_start, 0)
    offs_b = struct.pack("<%dI" % len(strings), *offs) if strings else b""
    return hdr + body + offs_b + data


def sh(chunk_type, header_size, size, rest=b""):
    return struct.pack("<HHI", chunk_type, header_size, size) + rest


def config_default():
    # ResTable_config: toplam 64 bayt (aapt2'nin ürettiğiyle birebir), varsayılan yapılandırma
    return struct.pack("<I", 64) + b"\x00" * 60


def build(entries, pkg_id=0x7F, pkg_name="dev.obrix.messages"):
    """entries: [(type_name, entry_name, file_path)]"""
    types = []
    for t, n, p in entries:
        if t not in types:
            types.append(t)
    if len(types) != 1:
        raise SystemExit("şimdilik tek tip destekleniyor")
    tname = types[0]

    # global string havuzu: değerler (dosya yolları), dosya sırasına göre
    gl_paths = [p for t, n, p in entries]
    glob = sp_utf16(gl_paths)
    gidx = {p: i for i, p in enumerate(gl_paths)}

    keys = [n for t, n, p in entries]
    typespool = sp_utf16([tname])
    keyspool = sp_utf16(keys)

    n = len(entries)
    # tip spec
    spec_rest = struct.pack("<BBHI", 1, 0, 0, n) + b"\x00\x00\x00\x00" * n
    spec = sh(RES_TABLE_TYPE_SPEC, 16, 16 + 4 * n, spec_rest)

    # tip: girdiler
    entry_blobs = b""
    offsets = []
    for t, name, path in entries:
        offsets.append(len(entry_blobs))
        e = struct.pack("<HHI", 8, 0, keys.index(name))          # ResTable_entry
        e += struct.pack("<HBBI", 8, 0, TYPE_STRING, gidx[path])  # Res_value
        entry_blobs += e
        while len(entry_blobs) % 4:
            entry_blobs += b"\x00"
    cfg = config_default()
    hsize = 20 + len(cfg)                       # 8(chunk)+1+1+2+4+4 + config
    entries_start = hsize + 4 * n               # önce offset tablosu, sonra girdiler
    offs_b = struct.pack("<%dI" % n, *offsets)
    rest = struct.pack("<BBHI", 1, 0, 0, n) + struct.pack("<I", entries_start) + cfg + offs_b + entry_blobs
    typ = sh(RES_TABLE_TYPE, hsize, 8 + len(rest), rest)

    # paket
    name16 = pkg_name.encode("utf-16-le")
    name_field = name16 + b"\x00" * (256 - len(name16))
    pkg_hdr_size = 288
    typeStrings_off = pkg_hdr_size
    keyStrings_off = typeStrings_off + len(typespool)
    pkg_body = struct.pack("<I", pkg_id) + name_field + struct.pack(
        "<IIIII", typeStrings_off, 1, keyStrings_off, len(keys), 0)
    pkg_body += typespool + keyspool + spec + typ
    pkg = sh(RES_TABLE_PACKAGE, pkg_hdr_size, 8 + len(pkg_body), pkg_body)

    total = 12 + len(glob) + len(pkg)
    out = sh(RES_TABLE, 12, total, struct.pack("<I", 1)) + glob + pkg
    return out


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "resources.arsc"
    entries = []
    for a in sys.argv[2:]:
        # tip/adi=yol
        left, path = a.split("=", 1)
        t, name = left.split("/", 1)
        entries.append((t, name, path))
    data = build(entries)
    with open(out, "wb") as f:
        f.write(data)
    print("wrote", out, len(data), "bayt,", len(entries), "girdi")
