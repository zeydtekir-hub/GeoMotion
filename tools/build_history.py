import glob
import json
import os
import re
import sys
from multiprocessing import Pool

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

from shapely import make_valid, set_precision, unary_union
from shapely.geometry import Point, Polygon, shape
from shapely.geometry.polygon import orient

from build_countries import CALLED, OUT, TONGUES, edged, packed, weights, written

GRID = 0.0001
KEEP = 0.004
SPECK = 0.0001
SAME = {
    "Bahamas, The": "BS", "Brunei": "BN", "Burma": "MM", "Gambia, The": "GM", "Iran": "IR", "Ivory Coast": "CI", "Laos": "LA", "Libya": "LY", "Macedonia": "MK",
    "Moldova": "MD", "Russia": "RU", "Saint Barthelemy": "BL", "Saint Martin": "MF", "Swaziland": "SZ", "Syria": "SY", "Taiwan": "TW", "Tanzania, United Republic of": "TZ",
    "Turkey": "TR", "United Kingdom": "GB", "United States": "US", "Venezuela": "VE", "Bolivia": "BO", "Vietnam": "VN", "Wallis and Futuna Islands": "WF", "Zaire": "CD",
}
NAMELESS = [("Switzerland", Point(8.2, 46.8), 1994), ("Taiwan", Point(120.8, 23.6), 1994)]


def translations():
    rows = [line.rstrip("\n").split("\t") for line in open(os.path.join(HERE, "history_names.tsv"), encoding="utf-8")]
    return {row[0]: {t: v for t, v in zip(("de", "tr", "ar"), row[1:]) if v} for row in rows}


def polygons(geometry):
    if isinstance(geometry, Polygon):
        return [geometry] if geometry.area > SPECK else []
    return [p for g in getattr(geometry, "geoms", []) for p in polygons(g)]


def rings_of(geometry):
    out = []
    for polygon in polygons(geometry):
        turned = orient(polygon)
        out += [[tuple(round(v, 4) for v in p[:2]) for p in r.coords][:-1] for r in (turned.exterior, *turned.interiors)]
    return out


def junctions(shapes):
    beside = {}
    for rings in shapes.values():
        for ring in rings:
            for i, p in enumerate(ring):
                beside.setdefault(p, set()).update((ring[i - 1], ring[(i + 1) % len(ring)]))
    return {p for p, near in beside.items() if len(near) > 2}


def weighed(ring, corners, known):
    starts = [i for i, p in enumerate(ring) if p in corners]
    if not starts:
        first = min(range(len(ring)), key=lambda i: ring[i])
        line = ring[first:] + ring[:first] + [ring[first]]
        return [(p[0], p[1], w) for p, w in zip(line, weights(line))][:-1]
    turned = ring[starts[0]:] + ring[:starts[0]]
    cuts = [i for i, p in enumerate(turned) if p in corners] + [len(turned)]
    turned.append(turned[0])
    out = []
    for a, b in zip(cuts, cuts[1:]):
        arc = turned[a:b + 1]
        back = arc[::-1]
        key = tuple(min(arc, back))
        if key not in known:
            known[key] = weights(list(key))
        marks = known[key] if key == tuple(arc) else known[key][::-1]
        out += [(p[0], p[1], w) for p, w in zip(arc, marks)][:-1]
    return out


def traced(ring, corners, known):
    points = weighed(ring, corners, known)
    kept = [p for p in points if p[2] >= KEEP]
    return packed(edged(kept if len(kept) > 2 else points), KEEP)


def year_of(path):
    found = re.fullmatch(r"world_(bc)?(\d+)\.geojson", os.path.basename(path))
    return int(found[2]) * (-1 if found[1] else 1)


def convert(job):
    path, codes, names, known_names = job
    parts, owners, year = {}, {}, year_of(path)
    for feature in json.load(open(path, encoding="utf-8"))["features"]:
        if not feature["geometry"]:
            continue
        area = make_valid(shape(feature["geometry"]))
        name = " ".join((feature["properties"].get("NAME") or "").split())
        if area.is_empty:
            continue
        if not name:
            name = next((n for n, place, since in NAMELESS if year >= since and area.contains(place)), "")
        if area.bounds[3] < -60:
            name = "Antarctica"
        parts.setdefault(name, []).append(area)
        owners.setdefault(name, set()).add(" ".join((feature["properties"].get("SUBJECTO") or "").split()))
    shapes = {}
    for name, areas in parts.items():
        rings = rings_of(make_valid(set_precision(unary_union(areas), GRID)))
        if rings:
            shapes[name] = rings
    corners, known = junctions(shapes), {}
    rows, body, points = [], bytearray(), 0

    def called(name, tongue):
        own = known_names.get(name, {}).get(tongue)
        code = codes.get(name)
        value = own or (CALLED.get(code, {}).get(tongue) or names[tongue].get(code, name) if code and tongue != "en" else name)
        return value[0] if isinstance(value, list) else value

    for name in sorted(shapes, key=lambda n: (n == "", n)):
        rings = [traced(ring, corners, known) for ring in shapes[name]]
        rings = [ring for ring in rings if ring]
        if not rings:
            continue
        owner = sorted(owners[name] - {"", name})
        rows.append("\t".join(["AQ" if name == "Antarctica" else "", "|".join(called(owner[0], t) for t in TONGUES) if len(owner) == 1 else "", *(called(name, t) for t in TONGUES), name]))
        body += written(rings)
        points += sum(map(len, rings))
    folder = os.path.join(OUT, "history")
    open(os.path.join(folder, f"{year}.bin"), "wb").write(body)
    open(os.path.join(folder, f"{year}.tsv"), "w", encoding="utf-8").write("\n".join(rows) + "\n")
    return year, len(rows), points, len(body)


def main(maps, codes_folder):
    os.makedirs(os.path.join(OUT, "history"), exist_ok=True)
    names = {t: json.load(open(os.path.join(codes_folder, "langs", t + ".json"), encoding="utf-8"))["countries"] for t in TONGUES}
    codes = {n: code for code, value in names["en"].items() for n in (value if isinstance(value, list) else [value])} | SAME
    own = translations()
    files = glob.glob(os.path.join(maps, "geojson", "world_*.geojson"))
    with Pool() as pool:
        done = sorted(pool.map(convert, [(f, codes, names, own) for f in files], 1))
    open(os.path.join(OUT, "history", "years.txt"), "w").write("\n".join(str(d[0]) for d in done) + "\n")
    for row in done:
        print(*row)
    print(len(done), "years", sum(d[2] for d in done), "points", sum(d[3] for d in done), "bytes")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
