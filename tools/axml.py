#!/usr/bin/env python3
"""Minimal Android binary XML (AXML) writer -> AndroidManifest.xml
Aapt olmadan geçerli binary manifest üretir (kaynak dosya olmadan, düz AXML)."""
import struct, sys

NS_URI = "http://schemas.android.com/apk/res/android"

ATTR_ID = {
    "theme": 0x01010000,
    "label": 0x01010001,
    "icon": 0x01010002,
    "name": 0x01010003,
    "permission": 0x01010003,
    "debuggable": 0x0101000f,
    "exported": 0x01010010,
    "versionCode": 0x0101021b,
    "versionName": 0x0101021c,
    "minSdkVersion": 0x0101020c,
    "targetSdkVersion": 0x01010270,
    "allowBackup": 0x01010280,
    "required": 0x0101028e,
    "usesCleartextTraffic": 0x010104ec,
}

TYPE_REF = 0x01
TYPE_STRING = 0x03
TYPE_INT_DEC = 0x10
TYPE_INT_BOOLEAN = 0x12

NO_ENTRY = 0xFFFFFFFF


class Pool:
    def __init__(self):
        self.s = []
        self.i = {}

    def add(self, v):
        if v in self.i:
            return self.i[v]
        self.s.append(v)
        self.i[v] = len(self.s) - 1
        return self.i[v]


def elem(name, attrs=None, children=None):
    return ("elem", name, attrs or [], children or [])


def ns_start(prefix, uri):
    return ("ns_start", prefix, uri)


def ns_end(prefix, uri):
    return ("ns_end", prefix, uri)


def collect_attr_names(node, out):
    if node[0] == "elem":
        for a in node[2]:
            if a[1] not in out:
                out.append(a[1])
        for c in node[3]:
            collect_attr_names(c, out)


def string_pool(strings):
    data = b""
    offs = []
    for s in strings:
        offs.append(len(data))
        enc = s.encode("utf-16-le")
        data += struct.pack("<H", len(enc) // 2) + enc + b"\x00\x00"
    while len(data) % 4:
        data += b"\x00"
    body_start = 28 + 4 * len(strings)
    body = struct.pack("<IIIII", len(strings), 0, 0, body_start, 0)
    offs_b = struct.pack("<%dI" % len(strings), *offs) if strings else b""
    size = 28 + len(offs_b) + len(data)
    return struct.pack("<HHI", 0x0001, 28, size) + body + offs_b + data


def res_map(ids):
    body = struct.pack("<%dI" % len(ids), *ids) if ids else b""
    return struct.pack("<HHI", 0x0180, 8, 8 + len(body)) + body


def node(vtype, payload):
    # header: type,headerSize=16,size,line,comment
    size = 16 + len(payload)
    return struct.pack("<HHIII", vtype, 16, size, 1, NO_ENTRY) + payload


def build_all(root, pool):
    out = b""

    def walk(n):
        nonlocal out
        k = n[0]
        if k == "ns_start":
            out += node(0x0100, struct.pack("<II", pool.add(n[1]), pool.add(n[2])))
        elif k == "ns_end":
            out += node(0x0101, struct.pack("<II", pool.add(n[1]), pool.add(n[2])))
        elif k == "elem":
            _, name, attrs, children = n
            ab = b""
            for item in attrs:
                ns_prefix, aname, val = item
                ns_idx = pool.add(NS_URI) if ns_prefix else NO_ENTRY
                name_idx = pool.add(aname)
                if val[0] == "int":
                    raw, dt, data = NO_ENTRY, TYPE_INT_DEC, val[1] & 0xFFFFFFFF
                elif val[0] == "bool":
                    raw, dt, data = NO_ENTRY, TYPE_INT_BOOLEAN, (0xFFFFFFFF if val[1] else 0)
                elif val[0] == "ref":
                    raw, dt, data = NO_ENTRY, TYPE_REF, val[1]
                else:
                    idx = pool.add(val[1])
                    raw, dt, data = idx, TYPE_STRING, idx
                ab += struct.pack("<IIIHBBI", ns_idx, name_idx, raw, 8, 0, dt, data)
            payload = struct.pack("<IIHHHHHH", NO_ENTRY, pool.add(name), 20, 20,
                                  len(attrs), 0, 0, 0) + ab
            out += node(0x0102, payload)
            for c in children:
                walk(c)
            out += node(0x0103, struct.pack("<II", NO_ENTRY, pool.add(name)))

    walk(root)
    return out


def manifest_tree(pkg, version_name, version_code, label, min_sdk, target_sdk,
                  permissions, activities, icon_resid=None):
    acts = []
    for name, exported, filters in activities:
        kids = []
        for act, cat in filters:
            kids.append(elem("intent-filter", [], [
                elem("action", [("android", "name", ("str", act))], []),
                elem("category", [("android", "name", ("str", cat))], []),
            ]))
        acts.append(elem("activity", [
            ("android", "name", ("str", name)),
            ("android", "exported", ("bool", exported)),
        ], kids))
    app_attrs = [
        ("android", "label", ("str", label)),
        ("android", "allowBackup", ("bool", False)),
    ]
    if icon_resid is not None:
        app_attrs.insert(0, ("android", "icon", ("ref", icon_resid)))
    app = elem("application", app_attrs, acts)
    kids = [
        elem("uses-sdk", [
            ("android", "minSdkVersion", ("int", min_sdk)),
            ("android", "targetSdkVersion", ("int", target_sdk)),
        ], []),
    ]
    for p in permissions:
        kids.append(elem("uses-permission", [("android", "name", ("str", p))], []))
    kids.append(app)
    return [
        ns_start("android", NS_URI),
        elem("manifest", [("", "package", ("str", pkg)),
                          ("android", "versionCode", ("int", version_code)),
                          ("android", "versionName", ("str", version_name))], kids),
        ns_end("android", NS_URI),
    ]


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "AndroidManifest.xml"
    ver = sys.argv[2] if len(sys.argv) > 2 else "0.1.0"
    pkg = sys.argv[3] if len(sys.argv) > 3 else "dev.obrix.messages"
    parts = [int(x) for x in ver.split("-")[0].split(".")] + [0, 0, 0]
    vcode = parts[0] * 10000 + parts[1] * 100 + parts[2]
    tree = manifest_tree(
        pkg=pkg,
        version_name=ver,
        version_code=vcode,
        label="Obrix Messages",
        min_sdk=24,
        target_sdk=34,
        permissions=[
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_WIFI_MULTICAST_STATE",
        ],
        activities=[
            (".MainActivity", True, [("android.intent.action.MAIN", "android.intent.category.LAUNCHER")]),
            (".ChatActivity", False, []),
            (".SetupActivity", False, []),
        ],
        icon_resid=0x7F010000,
    )
    # çoklu kök: namespace + manifest + namespace sonu sırayla yazılmalı
    pool = Pool()
    attr_names = []
    for t in tree:
        collect_attr_names(t, attr_names)
    for a in attr_names:
        pool.add(a)
    ids = [ATTR_ID.get(a, 0) for a in attr_names]
    body = b""
    for t in tree:
        body += build_all(t, pool)
    sp = string_pool(pool.s)
    rm = res_map(ids)
    total = 8 + len(sp) + len(rm) + len(body)
    with open(out, "wb") as f:
        f.write(struct.pack("<HHI", 0x0003, 8, total))
        f.write(sp)
        f.write(rm)
        f.write(body)
    print("wrote", out, total, "bytes,", len(pool.s), "strings,", len(ids), "attr names")
