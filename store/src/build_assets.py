"""TomsDarts — Quelle fuer App-Icon und Store-Grafiken (nur Python-Standardbibliothek).

Das Motiv (Dartscheibe + Dart, flach, Farben ink/paper/red der Info-Seite) ist hier
einmal als Geometrie im 108er Adaptive-Icon-Raster definiert. Daraus entstehen:

  python store/src/build_assets.py            # VectorDrawables + SVG-Quellen schreiben
  python store/src/build_assets.py --render   # zusaetzlich PNGs per Headless-Chrome rendern

- app/src/main/res/drawable/ic_launcher_foreground.xml  (Vordergrund, farbig)
- app/src/main/res/drawable/ic_launcher_monochrome.xml  (Android-13-Themed-Icon, nur Alpha)
- store/src/icon-512.svg, store/src/feature-graphic.svg (SVG-Quellen)
- store/icon-512.png (512x512, 32-bit RGBA), store/feature-graphic-1024x500.png (1024x500, 24-bit RGB)

Chrome-Pfad per Umgebungsvariable CHROME ueberschreibbar.
"""
import math
import os
import struct
import subprocess
import sys
import tempfile
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app" / "src" / "main" / "res" / "drawable"
STORE = ROOT / "store"
SRC = STORE / "src"
CHROME = os.environ.get("CHROME", r"C:\Program Files\Google\Chrome\Application\chrome.exe")

INK = "#1B1B1A"  # auch Hintergrund (@color/ic_launcher_background)
PAPER = "#F7F5F0"
RED = "#B3122B"

C = (54.0, 54.0)
ANGLE = math.radians(-45)  # Dart zeigt von oben rechts auf das Bull (SVG-y nach unten)
U = (math.cos(ANGLE), math.sin(ANGLE))
V = (-math.sin(ANGLE), math.cos(ANGLE))

BOARD_R = 28.6
DOUBLE = (25.6, 28.6)
TREBLE = (15.2, 18.2)
OUTER_BULL_R = 7.2
BULL_R = 4.6
GAP = 1.6  # Abstand Dart <-> Scheibe

# Dart-Profil (Abstand von der Spitze s, halbe Breite t), Spitze liegt im Bull.
DART = [(0, 0), (6.5, 1.5), (8, 3.7), (18, 3.7), (19.4, 1.8), (21.6, 1.8),
        (27, 7.2), (32.6, 7.2), (32.6, 0)]


def f(x):
    s = f"{x:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def pt(p):
    return f"{f(p[0])},{f(p[1])}"


def polar(r, ang):
    return (C[0] + r * math.cos(ang), C[1] + r * math.sin(ang))


def st(s, t):
    return (C[0] + s * U[0] + t * V[0], C[1] + s * U[1] + t * V[1])


def circle(r):
    x, y = C
    return f"M{pt((x - r, y))}a{f(r)},{f(r)} 0 1,1 {f(2 * r)},0a{f(r)},{f(r)} 0 1,1 {f(-2 * r)},0z"


def ring(r_in, r_out):
    return circle(r_out) + circle(r_in)  # evenOdd


def wedge(r, a1, a2):
    return f"M{pt(C)}L{pt(polar(r, a1))}A{f(r)},{f(r)} 0 0,1 {pt(polar(r, a2))}z"


def notched_ring(r_in, r_out, w):
    """Kreisring ohne das Band |t| < w entlang der Dart-Achse (fuer das Monochrom-Icon)."""
    do, di = math.asin(w / r_out), math.asin(w / r_in)
    return (f"M{pt(polar(r_out, ANGLE + do))}A{f(r_out)},{f(r_out)} 0 1,1 {pt(polar(r_out, ANGLE - do))}"
            f"L{pt(polar(r_in, ANGLE - di))}A{f(r_in)},{f(r_in)} 0 1,0 {pt(polar(r_in, ANGLE + di))}z")


def dart_points():
    return [st(s, t) for s, t in DART] + [st(s, -t) for s, t in reversed(DART[1:-1])]


def path(pts):
    return "M" + "L".join(pt(p) for p in pts) + "z"


def offset(pts, d, miter_limit=2.0):
    """Polygon um d nach aussen versetzen (Gehrung, spitze Ecken abgeschraegt)."""
    n = len(pts)
    area = sum(pts[i][0] * pts[(i + 1) % n][1] - pts[(i + 1) % n][0] * pts[i][1] for i in range(n))
    sign = -1 if area > 0 else 1  # Normale zeigt nach aussen
    out = []
    for i in range(n):
        p0, p1, p2 = pts[i - 1], pts[i], pts[(i + 1) % n]
        normals = []
        for a, b in ((p0, p1), (p1, p2)):
            ex, ey = b[0] - a[0], b[1] - a[1]
            ln = math.hypot(ex, ey)
            normals.append((sign * -ey / ln, sign * ex / ln))
        (n1x, n1y), (n2x, n2y) = normals
        bx, by = n1x + n2x, n1y + n2y
        cos_half = math.hypot(bx, by) / 2
        if cos_half < 1e-6 or 1 / cos_half > miter_limit:
            out += [(p1[0] + n1x * d, p1[1] + n1y * d), (p1[0] + n2x * d, p1[1] + n2y * d)]
        else:
            k = d / (cos_half * cos_half * 2)
            out.append((p1[0] + bx * k, p1[1] + by * k))
    return out


def dart_half_width(s):
    best = 0.0
    for (s1, t1), (s2, t2) in zip(DART, DART[1:]):
        if min(s1, s2) <= s <= max(s1, s2):
            best = max(best, t1, t2) if s1 == s2 else max(best, t1 + (s - s1) / (s2 - s1) * (t2 - t1))
    return best


def notch_for(r_in, r_out):
    samples = [r_in - 2 + i * 0.05 for i in range(int((r_out - r_in + 2.5) / 0.05) + 1)]
    return max(dart_half_width(s) for s in samples) + GAP


def foreground():
    """(Farbe, Pfad, evenOdd?) von hinten nach vorn."""
    seg = math.radians(18)
    start = math.radians(-99)  # Segment "20" oben, dunkel wie auf einer echten Scheibe
    dark = [wedge(BOARD_R, start + i * seg, start + (i + 1) * seg) for i in range(0, 20, 2)]
    return [
        (PAPER, circle(BOARD_R), False),
        (INK, "".join(dark[:5]), False),
        (INK, "".join(dark[5:]), False),
        (RED, ring(*DOUBLE), True),
        (RED, ring(*TREBLE), True),
        (INK, circle(OUTER_BULL_R), False),
        (RED, circle(BULL_R), False),
        (INK, path(offset(dart_points(), GAP)), False),  # Freistellung in Hintergrundfarbe
        (PAPER, path(dart_points()), False),
    ]


def monochrome():
    """Vereinfachtes Motiv ohne Segmente: Ringe mit Aussparung fuer den Dart, Bull, Dart.

    Ringe etwas kraeftiger als im Farb-Icon, weil das Themed Icon kleiner (scale 0.8) erscheint.
    """
    double, treble = (24.4, 28.6), (14.2, 18.4)
    return [
        (PAPER, notched_ring(*double, notch_for(*double)), False),
        (PAPER, notched_ring(*treble, notch_for(*treble)), False),
        (PAPER, circle(BULL_R + 0.6), False),
        (PAPER, path(dart_points()), False),
    ]


def vector_xml(shapes, title, scale=1.0):
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           f"<!-- {title}. Erzeugt von store/src/build_assets.py - dort aendern, nicht hier. -->",
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="108dp"', '    android:height="108dp"',
           '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    indent = "    "
    if scale != 1.0:
        out += ['    <group', '        android:pivotX="54"', '        android:pivotY="54"',
                f'        android:scaleX="{scale}"', f'        android:scaleY="{scale}">']
        indent = "        "
    for color, d, even_odd in shapes:
        out.append(f"{indent}<path")
        out.append(f'{indent}    android:fillColor="#FF{color[1:]}"')
        if even_odd:
            out.append(f'{indent}    android:fillType="evenOdd"')
        out.append(f'{indent}    android:pathData="{d}" />')
    if scale != 1.0:
        out.append("    </group>")
    out.append("</vector>")
    return "\n".join(out) + "\n"


def svg_paths(shapes):
    rule = ' fill-rule="evenodd"'
    return "\n    ".join(f'<path fill="{c}"{rule if eo else ""} d="{d}"/>' for c, d, eo in shapes)


def icon_svg():
    # Sichtbarer Bereich eines Adaptive Icons (72 von 108) vollflaechig auf 512 px; Play maskiert selbst.
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="18 18 72 72">\n'
            f'  <title>TomsDarts App-Icon (Play Store, 512x512)</title>\n'
            f'  <rect width="108" height="108" fill="{INK}"/>\n'
            f'  <g>\n    {svg_paths(foreground())}\n  </g>\n</svg>\n')


def feature_svg():
    scale = 5.4
    cx, cy = 262, 262
    font = "'Segoe UI', system-ui, 'Helvetica Neue', Arial, sans-serif"
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="500" viewBox="0 0 1024 500">\n'
            f'  <title>TomsDarts Feature-Grafik (Play Store, 1024x500)</title>\n'
            f'  <rect width="1024" height="500" fill="{INK}"/>\n'
            f'  <g transform="translate({f(cx - 54 * scale)} {f(cy - 54 * scale)}) scale({scale})">\n'
            f'    {svg_paths(foreground())}\n  </g>\n'
            f'  <g font-family="{font}" fill="{PAPER}">\n'
            f'    <text x="486" y="232" font-size="92" font-weight="700" letter-spacing="-1.5">'
            f'TomsDarts<tspan fill="{RED}">.</tspan></text>\n'
            f'    <rect x="490" y="262" width="72" height="6" fill="{RED}"/>\n'
            f'    <text x="488" y="326" font-size="38" font-weight="600">Darts zählen.</text>\n'
            f'    <text x="488" y="374" font-size="38" font-weight="400">Ohne Netz, ohne Konto.</text>\n'
            f'  </g>\n</svg>\n')


# ---- PNG (Rendern + Pruefen) ----

def read_png(path):
    data = Path(path).read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", "kein PNG"
    pos, ihdr, idat = 8, None, b""
    while pos < len(data):
        length, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + length]
        if kind == b"IHDR":
            ihdr = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            idat += body
        pos += 12 + length
    return ihdr, idat


def chunk(kind, body):
    return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))


def convert(path, target):
    """8-bit-PNG (RGB/RGBA) in Ziel-Farbtyp umschreiben: 2 = RGB (24 bit), 6 = RGBA (32 bit).

    Play verlangt: App-Icon 32-bit-PNG, Feature-Grafik 24-bit-PNG ohne Alpha. Chrome liefert je
    nach Version das eine oder andere, daher wird hier vereinheitlicht (Alpha wird 255).
    """
    (w, h, depth, ctype, _, _, interlace), idat = read_png(path)
    if ctype == target:
        return
    assert depth == 8 and ctype in (2, 6) and interlace == 0, (depth, ctype, interlace)
    raw, bpp = zlib.decompress(idat), 3 if ctype == 2 else 4
    stride, prev, rows, i = w * bpp, bytearray(w * bpp), [], 0
    for _ in range(h):
        ftype, line = raw[i], bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - bpp] if x >= bpp else 0
            b = prev[x]
            c = prev[x - bpp] if x >= bpp else 0
            if ftype == 1:
                line[x] = (line[x] + a) & 255
            elif ftype == 2:
                line[x] = (line[x] + b) & 255
            elif ftype == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif ftype == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        out_bpp = 3 if target == 2 else 4
        px = bytearray(b"\xff" * (w * out_bpp))
        for ch in range(3):
            px[ch::out_bpp] = line[ch::bpp]
        rows.append(b"\x00" + bytes(px))
        prev = line
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, target, 0, 0, 0))
           + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))
    Path(path).write_bytes(png)


def render(svg_file, png_file, w, h):
    tmp = Path(tempfile.mkdtemp(prefix="tomsdarts-store-"))
    html = tmp / "wrap.html"
    html.write_text('<!DOCTYPE html><html><head><meta charset="utf-8"><style>html,body{margin:0;'
                    'padding:0;overflow:hidden}svg{display:block}</style></head><body>'
                    + svg_file.read_text(encoding="utf-8") + "</body></html>", encoding="utf-8")
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars",
                    "--default-background-color=00000000", f"--window-size={w},{h}",
                    f"--screenshot={png_file}", html.as_uri()],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def describe(path):
    (w, h, depth, ctype, *_), _ = read_png(path)
    kinds = {2: "RGB", 6: "RGBA"}
    return w, h, f"{w}x{h}, {depth} bit/Kanal, {kinds.get(ctype, ctype)}"


def main():
    RES.joinpath("ic_launcher_foreground.xml").write_text(
        vector_xml(foreground(), "TomsDarts-Launcher-Icon, Vordergrund"), encoding="utf-8")
    RES.joinpath("ic_launcher_monochrome.xml").write_text(
        vector_xml(monochrome(), "TomsDarts-Launcher-Icon, Monochrom (Themed Icon, nur Alpha zaehlt)",
                   scale=0.8), encoding="utf-8")
    SRC.joinpath("icon-512.svg").write_text(icon_svg(), encoding="utf-8")
    SRC.joinpath("feature-graphic.svg").write_text(feature_svg(), encoding="utf-8")
    if "--render" in sys.argv:
        targets = [(SRC / "icon-512.svg", STORE / "icon-512.png", 512, 512, 6),
                   (SRC / "feature-graphic.svg", STORE / "feature-graphic-1024x500.png", 1024, 500, 2)]
        for svg, png, w, h, ctype in targets:
            render(svg, png, w, h)
            convert(png, ctype)
            pw, ph, text = describe(png)
            assert (pw, ph) == (w, h), f"{png.name}: {text}"
            print(f"{png.relative_to(ROOT)}: {text}")


if __name__ == "__main__":
    main()
