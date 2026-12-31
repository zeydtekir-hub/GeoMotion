import json
import math
import os
import struct
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "shared", "assets", "geo")
UNIT = 10000
KEEP = 0.0015
SOLID = 63
TINY = 0.004
TONGUES = ("de", "en", "tr", "ar")
JOINED = {"Baikonur": "KZ"}
CALLED = {
    "BN": {"de": "Brunei", "en": "Brunei"},
    "CD": {"de": "Demokratische Republik Kongo"},
    "CI": {"en": "Côte d'Ivoire"},
    "CN": {"en": "China"},
    "CY": {"tr": "Kıbrıs"},
    "CZ": {"de": "Tschechien", "en": "Czechia"},
    "FK": {"en": "Falkland Islands"},
    "FM": {"en": "Micronesia"},
    "GM": {"en": "Gambia"},
    "HK": {"tr": "Hong Kong"},
    "IR": {"en": "Iran"},
    "LA": {"en": "Laos"},
    "MD": {"de": "Moldau", "en": "Moldova"},
    "MK": {"en": "North Macedonia"},
    "MM": {"tr": "Myanmar", "ar": "ميانمار"},
    "MO": {"tr": "Makao"},
    "PS": {"de": "Palästina", "en": "Palestine", "tr": "Filistin"},
    "RU": {"de": "Russland", "en": "Russia"},
    "SY": {"de": "Syrien", "en": "Syria"},
    "SZ": {"tr": "Esvatini", "ar": "إسواتيني"},
    "TL": {"tr": "Doğu Timor"},
    "TW": {"en": "Taiwan"},
    "TZ": {"de": "Tansania", "en": "Tanzania"},
    "UM": {"de": "Kleinere Amerikanische Überseeinseln"},
    "US": {"de": "USA"},
    "VA": {"en": "Vatican City"},
    "VG": {"en": "British Virgin Islands"},
    "VI": {"en": "U.S. Virgin Islands"},
    "N. Cyprus": {"de": "Nordzypern", "en": "Northern Cyprus", "tr": "Kuzey Kıbrıs", "ar": "شمال قبرص"},
    "Cyprus U.N. Buffer Zone": {"de": "UN-Pufferzone Zypern", "tr": "Kıbrıs BM Ara Bölgesi"},
    "Siachen Glacier": {"de": "Siachen-Gletscher", "tr": "Siachen Buzulu"},
    "Spratly Is.": {"de": "Spratly-Inseln", "en": "Spratly Islands", "tr": "Spratly Adaları"},
    "Coral Sea Is.": {"de": "Korallenmeerinseln", "en": "Coral Sea Islands"},
    "Somaliland": {"ar": "أرض الصومال"},
}


def arcs_of(topology):
    (sx, sy), (tx, ty) = topology["transform"]["scale"], topology["transform"]["translate"]
    out = []
    for arc in topology["arcs"]:
        x = y = 0
        points = []
        for dx, dy in arc:
            x += dx
            y += dy
            points.append((x * sx + tx, y * sy + ty))
        out.append(points)
    return out


def offset(p, a, b):
    k = max(math.cos(math.radians(p[1])), 0.05)
    ax, ay, bx, by, px, py = a[0] * k, a[1], b[0] * k, b[1], p[0] * k, p[1]
    dx, dy = bx - ax, by - ay
    length = dx * dx + dy * dy
    t = 0 if length == 0 else min(max(((px - ax) * dx + (py - ay) * dy) / length, 0), 1)
    return math.hypot(px - ax - t * dx, py - ay - t * dy)


def unwrapped(points):
    out = [points[0]]
    for x, y in points[1:]:
        while x - out[-1][0] > 180:
            x -= 360
        while x - out[-1][0] < -180:
            x += 360
        out.append((x, y))
    return out


def weights(points):
    line = unwrapped(points)
    out = [0.0] * len(line)
    out[0] = out[-1] = 999.0
    closed = math.dist(line[0], line[-1]) < 1e-9
    stack = []
    if closed and len(line) > 3:
        far = max(range(len(line)), key=lambda i: math.dist(line[0], line[i]))
        out[far] = 999.0
        stack += [(0, far, 999.0), (far, len(line) - 1, 999.0)]
    else:
        stack.append((0, len(line) - 1, 999.0))
    while stack:
        a, b, limit = stack.pop()
        if b - a < 2:
            continue
        best, at = max((offset(line[i], line[a], line[b]), i) for i in range(a + 1, b))
        out[at] = min(best, limit)
        stack += [(a, at, out[at]), (at, b, out[at])]
    return out


def level(weight):
    if weight >= 900:
        return SOLID
    return min(max(int(math.floor(4 * math.log2(max(weight, 1e-9) / 0.001))), 0), SOLID - 1)


def ring_of(arcs, marks, indexes):
    ring = []
    for index in indexes:
        points = list(zip(arcs[index], marks[index])) if index >= 0 else list(zip(arcs[~index], marks[~index]))[::-1]
        ring += points if not ring else points[1:]
    return [(p[0], p[1], w) for p, w in ring]


def clipped(ring, edge, below):
    out = []
    inside = (lambda p: p[0] <= edge) if below else (lambda p: p[0] >= edge)
    for i, b in enumerate(ring):
        a = ring[i - 1]
        if inside(a) != inside(b):
            t = (edge - a[0]) / (b[0] - a[0])
            out.append((edge, a[1] + t * (b[1] - a[1]), 999.0))
        if inside(b):
            out.append(b)
    return out


def edged(ring):
    out = []
    for i, b in enumerate(ring):
        a = ring[i - 1]
        side = abs(a[0] - b[0]) < 1e-9 and abs(abs(a[0]) - 180) < 1e-6
        pole = abs(a[1] + 90) < 1e-9 and abs(b[1] + 90) < 1e-9
        steps = max(int(max(abs(a[0] - b[0]), abs(a[1] - b[1])) / 2), 1) if side or pole else 1
        for s in range(1, steps):
            out.append((a[0] + (b[0] - a[0]) * s / steps, a[1] + (b[1] - a[1]) * s / steps, 999.0))
        out.append(b)
    return out


def split(ring):
    line = unwrapped([(p[0], p[1]) for p in ring])
    flat = [(p[0], p[1], ring[i][2]) for i, p in enumerate(line)]
    turn = flat[-1][0] - flat[0][0]
    if abs(turn) > 180:
        flat = flat + [(flat[-1][0], -90.0, 999.0), (flat[0][0], -90.0, 999.0)]
    else:
        flat = flat[:-1]
    parts = []
    for shift in (-360, 0, 360):
        moved = [(x + shift, y, w) for x, y, w in flat]
        if max(p[0] for p in moved) <= -180 or min(p[0] for p in moved) >= 180:
            continue
        part = clipped(clipped(moved, 180, True), -180, False)
        if len(part) > 2:
            parts.append(edged(part))
    return parts


def packed(ring, keep=KEEP):
    out, last = [], None
    for x, y, w in ring:
        point = (round(x * UNIT), round(y * UNIT))
        if w < keep or point == last:
            continue
        out.append((*point, level(w)))
        last = point
    return out if len(out) > 2 else packed(ring, 0) if keep else []


def boxed(points):
    x, y = sum(p[0] for p in points) / len(points), sum(p[1] for p in points) / len(points)
    return [(x + dx * TINY, y + dy * TINY, 999.0) for dx, dy in ((-1, -1), (-1, 1), (1, 1), (1, -1))]


def varint(value):
    value = value * 2 if value >= 0 else -value * 2 - 1
    out = bytearray()
    while value > 127:
        out.append(value & 127 | 128)
        value >>= 7
    out.append(value)
    return bytes(out)


def written(rings):
    body = bytearray(varint(len(rings)))
    for ring in rings:
        body += varint(len(ring))
        px = py = 0
        for x, y, w in ring:
            body += varint(x - px) + varint(y - py) + struct.pack("B", w)
            px, py = x, y
    return body


def main(atlas, codes):
    topology = json.load(open(os.path.join(atlas, "countries-10m.json"), encoding="utf-8"))
    arcs = arcs_of(topology)
    marks = [weights(a) for a in arcs]
    iso = {row[2]: row[0] for row in json.load(open(os.path.join(codes, "codes.json"), encoding="utf-8"))}
    long = {row[2]: row[1] for row in json.load(open(os.path.join(codes, "codes.json"), encoding="utf-8"))}
    names = {}
    for tongue in TONGUES:
        names[tongue] = json.load(open(os.path.join(codes, "langs", tongue + ".json"), encoding="utf-8"))["countries"]
    found = {}
    for shape in topology["objects"]["countries"]["geometries"]:
        name, number = shape["properties"]["name"], shape.get("id")
        code = iso.get(number) or JOINED.get(name) or ("XK" if name == "Kosovo" else "")
        entry = found.setdefault(code or name, {"code": code, "long": long.get(number, "XKX" if code == "XK" else ""), "name": name, "rings": []})
        if name not in JOINED:
            entry.update(name=entry["name"] if entry["rings"] else name, long=long.get(number, entry["long"]))
        before = len(entry["rings"])
        for polygon in [shape["arcs"]] if shape["type"] == "Polygon" else shape["arcs"]:
            for indexes in polygon:
                for part in split(ring_of(arcs, marks, indexes)):
                    ring = packed(part)
                    if ring:
                        entry["rings"].append(ring)
        if len(entry["rings"]) == before:
            entry["rings"].append(packed(boxed([p for polygon in ([shape["arcs"]] if shape["type"] == "Polygon" else shape["arcs"]) for indexes in polygon for p in ring_of(arcs, marks, indexes)])))
    rows, body = [], bytearray()
    for entry in sorted(found.values(), key=lambda e: e["name"]):
        def called(tongue):
            value = CALLED.get(entry["code"] or entry["name"], {}).get(tongue) or names[tongue].get(entry["code"], entry["name"])
            return value[0] if isinstance(value, list) else value
        rows.append("\t".join([entry["code"], entry["long"], *map(called, TONGUES), entry["name"]]))
        body += written(entry["rings"])
    os.makedirs(OUT, exist_ok=True)
    open(os.path.join(OUT, "countries.bin"), "wb").write(body)
    open(os.path.join(OUT, "countries.tsv"), "w", encoding="utf-8").write("\n".join(rows) + "\n")
    print(len(rows), "countries", sum(len(e["rings"]) for e in found.values()), "rings", sum(len(r) for e in found.values() for r in e["rings"]), "points", len(body), "bytes")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
