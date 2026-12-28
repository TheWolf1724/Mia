#!/usr/bin/env python3
"""
Iconos propios de MIA: los SVG de design/iconos/svg/ son la fuente única.

  python3 design/iconos/iconos.py            -> genera el código Kotlin (MiaIconData.kt)
  python3 design/iconos/iconos.py lamina.png -> además dibuja una lámina con todos los iconos y su nombre

El orden (lámina y galería de la app) es el de orden.txt; un SVG nuevo que no esté ahí va al final.

Reglas de los SVG (rejilla 24 × 24): <svg viewBox="0 0 24 24" fill="none" stroke="currentColor"
stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round">, un <title> con el nombre en español y solo
path, circle, ellipse, rect, line, polyline y polygon (atributos fill, stroke, stroke-width, opacity, transform
con translate/rotate/scale). Todo se normaliza a trazados absolutos M/L/C/Z, así la lámina y la app dibujan
exactamente lo mismo. Solo depende de la biblioteca estándar (y de pycairo + Pillow para la lámina).
"""
import math
import os
import re
import sys
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
SVG_DIR = os.path.join(HERE, "svg")
ROOT = os.path.dirname(os.path.dirname(HERE))
KOTLIN_OUT = os.path.join(ROOT, "app/src/main/kotlin/io/github/thewolf1724/mia/ui/icons/MiaIconData.kt")
NS = "{http://www.w3.org/2000/svg}"

# ---------------------------------------------------------------- trazados

TOKEN = re.compile(r"[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")
ARGS = dict(M=2, L=2, H=1, V=1, C=6, S=4, Q=4, T=2, A=7, Z=0)


def arc_to_cubics(x1, y1, rx, ry, phi, large, sweep, x2, y2):
    """Arco elíptico SVG -> lista de cúbicas (algoritmo de la especificación SVG, apéndice F.6)."""
    if (x1, y1) == (x2, y2):
        return []
    if rx == 0 or ry == 0:
        return [(x1, y1, x2, y2, x2, y2)]
    rx, ry = abs(rx), abs(ry)
    p = math.radians(phi)
    cp, sp = math.cos(p), math.sin(p)
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    x1p, y1p = cp * dx + sp * dy, -sp * dx + cp * dy
    lam = x1p ** 2 / rx ** 2 + y1p ** 2 / ry ** 2
    if lam > 1:
        rx, ry = rx * math.sqrt(lam), ry * math.sqrt(lam)
    num = rx ** 2 * ry ** 2 - rx ** 2 * y1p ** 2 - ry ** 2 * x1p ** 2
    den = rx ** 2 * y1p ** 2 + ry ** 2 * x1p ** 2
    co = math.sqrt(max(0, num / den)) * (-1 if large == sweep else 1)
    cxp, cyp = co * rx * y1p / ry, -co * ry * x1p / rx
    cx, cy = cp * cxp - sp * cyp + (x1 + x2) / 2, sp * cxp + cp * cyp + (y1 + y2) / 2

    def ang(ux, uy, vx, vy):
        a = math.atan2(ux * vy - uy * vx, ux * vx + uy * vy)
        return a

    t1 = ang(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    dt = ang((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
    if not sweep and dt > 0:
        dt -= 2 * math.pi
    elif sweep and dt < 0:
        dt += 2 * math.pi
    n = max(1, int(math.ceil(abs(dt) / (math.pi / 2) - 1e-9)))
    d = dt / n
    k = 4 / 3 * math.tan(d / 4)
    out = []

    def pt(t):
        x, y = rx * math.cos(t), ry * math.sin(t)
        return cp * x - sp * y + cx, sp * x + cp * y + cy

    def der(t):
        x, y = -rx * math.sin(t), ry * math.cos(t)
        return cp * x - sp * y, sp * x + cp * y

    t = t1
    for _ in range(n):
        a, b = pt(t), pt(t + d)
        da, db = der(t), der(t + d)
        out.append((a[0] + k * da[0], a[1] + k * da[1], b[0] - k * db[0], b[1] - k * db[1], b[0], b[1]))
        t += d
    return out


def parse_d(d):
    """d de SVG -> lista de segmentos absolutos ('M',x,y) ('L',x,y) ('C',x1,y1,x2,y2,x,y) ('Z',)."""
    toks = TOKEN.findall(d)
    out, i, cmd = [], 0, None
    cx = cy = sx = sy = 0.0
    lastc = lastq = None
    while i < len(toks):
        if re.match(r"[A-Za-z]", toks[i]):
            cmd = toks[i]; i += 1
            if cmd in "Zz":
                out.append(("Z",)); cx, cy = sx, sy; lastc = lastq = None
                continue
        n = ARGS[cmd.upper()]
        a = [float(t) for t in toks[i:i + n]]; i += n
        rel = cmd.islower(); C = cmd.upper()
        ox, oy = (cx, cy) if rel else (0.0, 0.0)
        if C == "M":
            cx, cy = a[0] + ox, a[1] + oy; sx, sy = cx, cy
            out.append(("M", cx, cy)); cmd = "l" if rel else "L"; lastc = lastq = None
        elif C == "L":
            cx, cy = a[0] + ox, a[1] + oy; out.append(("L", cx, cy)); lastc = lastq = None
        elif C == "H":
            cx = a[0] + ox; out.append(("L", cx, cy)); lastc = lastq = None
        elif C == "V":
            cy = a[0] + (cy if rel else 0); out.append(("L", cx, cy)); lastc = lastq = None
        elif C in "CS":
            if C == "C":
                x1, y1, x2, y2, x, y = a[0] + ox, a[1] + oy, a[2] + ox, a[3] + oy, a[4] + ox, a[5] + oy
            else:
                x1, y1 = (2 * cx - lastc[0], 2 * cy - lastc[1]) if lastc else (cx, cy)
                x2, y2, x, y = a[0] + ox, a[1] + oy, a[2] + ox, a[3] + oy
            out.append(("C", x1, y1, x2, y2, x, y)); lastc = (x2, y2); lastq = None; cx, cy = x, y
        elif C in "QT":
            if C == "Q":
                qx, qy, x, y = a[0] + ox, a[1] + oy, a[2] + ox, a[3] + oy
            else:
                qx, qy = (2 * cx - lastq[0], 2 * cy - lastq[1]) if lastq else (cx, cy)
                x, y = a[0] + ox, a[1] + oy
            out.append(("C", cx + 2 / 3 * (qx - cx), cy + 2 / 3 * (qy - cy), x + 2 / 3 * (qx - x), y + 2 / 3 * (qy - y), x, y))
            lastq = (qx, qy); lastc = None; cx, cy = x, y
        elif C == "A":
            x, y = a[5] + ox, a[6] + oy
            for c in arc_to_cubics(cx, cy, a[0], a[1], a[2], int(a[3]), int(a[4]), x, y):
                out.append(("C",) + c)
            cx, cy = x, y; lastc = lastq = None
    return out


def matmul(m, n):
    a, b, c, d, e, f = m; A, B, C, D, E, F = n
    return (a * A + c * B, b * A + d * B, a * C + c * D, b * C + d * D, a * E + c * F + e, b * E + d * F + f)


def parse_transform(t):
    m = (1, 0, 0, 1, 0, 0)
    for name, args in re.findall(r"(\w+)\s*\(([^)]*)\)", t or ""):
        v = [float(x) for x in re.findall(r"[-+]?(?:\d+\.?\d*|\.\d+)", args)]
        if name == "translate":
            n = (1, 0, 0, 1, v[0], v[1] if len(v) > 1 else 0)
        elif name == "scale":
            n = (v[0], 0, 0, v[1] if len(v) > 1 else v[0], 0, 0)
        elif name == "rotate":
            r = math.radians(v[0]); c, s = math.cos(r), math.sin(r)
            n = (c, s, -s, c, 0, 0)
            if len(v) == 3:
                n = matmul(matmul((1, 0, 0, 1, v[1], v[2]), n), (1, 0, 0, 1, -v[1], -v[2]))
        else:
            raise ValueError("transformación no admitida: " + name)
        m = matmul(m, n)
    return m


def apply(m, segs):
    a, b, c, d, e, f = m
    T = lambda x, y: (a * x + c * y + e, b * x + d * y + f)
    out = []
    for s in segs:
        if s[0] == "Z":
            out.append(s)
        else:
            pts = [T(s[i], s[i + 1]) for i in range(1, len(s), 2)]
            out.append((s[0],) + tuple(v for p in pts for v in p))
    return out


def fmt(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def to_d(segs):
    return " ".join(s[0] + (" " + " ".join(fmt(v) for v in s[1:]) if len(s) > 1 else "") for s in segs)


def ellipse_d(cx, cy, rx, ry):
    return f"M{cx - rx} {cy} A{rx} {ry} 0 1 0 {cx + rx} {cy} A{rx} {ry} 0 1 0 {cx - rx} {cy} Z"


def element_d(el):
    tag = el.tag.replace(NS, "")
    g = lambda k, dflt=0.0: float(el.get(k, dflt))
    if tag == "path":
        return el.get("d")
    if tag == "circle":
        return ellipse_d(g("cx"), g("cy"), g("r"), g("r"))
    if tag == "ellipse":
        return ellipse_d(g("cx"), g("cy"), g("rx"), g("ry"))
    if tag == "line":
        return f"M{g('x1')} {g('y1')} L{g('x2')} {g('y2')}"
    if tag in ("polyline", "polygon"):
        pts = re.findall(r"[-+]?(?:\d+\.?\d*|\.\d+)", el.get("points"))
        d = "M" + " L".join(f"{pts[i]} {pts[i + 1]}" for i in range(0, len(pts), 2))
        return d + (" Z" if tag == "polygon" else "")
    if tag == "rect":
        x, y, w, h = g("x"), g("y"), g("width"), g("height")
        r = min(float(el.get("rx", el.get("ry", 0))), w / 2, h / 2)
        if r == 0:
            return f"M{x} {y} H{x + w} V{y + h} H{x} Z"
        return (f"M{x + r} {y} H{x + w - r} A{r} {r} 0 0 1 {x + w} {y + r} V{y + h - r} A{r} {r} 0 0 1 {x + w - r} {y + h} "
                f"H{x + r} A{r} {r} 0 0 1 {x} {y + h - r} V{y + r} A{r} {r} 0 0 1 {x + r} {y} Z")
    return None


def load(path):
    """SVG -> (título, [(d, relleno, trazo, grosor, opacidad)])."""
    root = ET.parse(path).getroot()
    title = root.find(NS + "title")
    title = title.text.strip() if title is not None else os.path.basename(path)[:-4]
    parts = []

    def walk(node, inherited, m):
        st = dict(inherited)
        for k in ("fill", "stroke", "stroke-width", "opacity"):
            if node.get(k) is not None:
                st[k] = node.get(k)
        m = matmul(m, parse_transform(node.get("transform")))
        d = element_d(node)
        if d:
            fill = st.get("fill", "none") not in ("none",)
            stroke = st.get("stroke", "none") not in ("none",)
            parts.append((to_d(apply(m, parse_d(d))), fill, stroke, float(st.get("stroke-width", 1.75)),
                          float(st.get("opacity", 1))))
        for ch in node:
            if ch.tag.replace(NS, "") not in ("title", "desc"):
                walk(ch, st, m)

    walk(root, {}, (1, 0, 0, 1, 0, 0))
    return title, parts


ORDER = os.path.join(HERE, "orden.txt")


def all_icons():
    """Iconos en el orden de orden.txt (el de la galería de la app); los que no estén, al final por nombre."""
    names = sorted(f[:-4] for f in os.listdir(SVG_DIR) if f.endswith(".svg"))
    if os.path.exists(ORDER):
        listed = [l.strip() for l in open(ORDER) if l.strip() in names]
        names = listed + [n for n in names if n not in listed]
    return {n: load(os.path.join(SVG_DIR, n + ".svg")) for n in names}


# ---------------------------------------------------------------- Kotlin

def kotlin(icons):
    def q(s):
        return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$") + '"'
    lines = [
        "package io.github.thewolf1724.mia.ui.icons",
        "",
        "// GENERADO por design/iconos/iconos.py a partir de design/iconos/svg/. No editar a mano.",
        "",
        "/** Un trazado del icono (rejilla 24): relleno y/o trazo del color del tema, con opacidad. */",
        "class IconPart(val d: String, val fill: Boolean, val stroke: Boolean, val width: Float, val alpha: Float)",
        "",
        "/** Nombre legible y trazados de cada icono propio, por identificador. */",
        "object MiaIconData {",
        "    val labels: Map<String, String> = mapOf(",
    ]
    lines += [f"        {q(n)} to {q(t)}," for n, (t, _) in icons.items()]
    lines += ["    )", "", "    val parts: Map<String, List<IconPart>> by lazy {", "        hashMapOf("]
    for n, (_, ps) in icons.items():
        body = ", ".join(f"IconPart({q(d)}, {str(f).lower()}, {str(s).lower()}, {fmt(w)}f, {fmt(a)}f)" for d, f, s, w, a in ps)
        lines.append(f"            {q(n)} to listOf({body}),")
    lines += ["        )", "    }", "}", ""]
    os.makedirs(os.path.dirname(KOTLIN_OUT), exist_ok=True)
    with open(KOTLIN_OUT, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines))


# ---------------------------------------------------------------- lámina

def draw(ctx, parts, x, y, size, rgb):
    import cairo
    s = size / 24
    for d, fill, stroke, w, a in parts:
        ctx.save(); ctx.translate(x, y); ctx.scale(s, s)
        ctx.new_path()
        for seg in parse_d(d):
            if seg[0] == "M": ctx.move_to(*seg[1:])
            elif seg[0] == "L": ctx.line_to(*seg[1:])
            elif seg[0] == "C": ctx.curve_to(*seg[1:])
            else: ctx.close_path()
        ctx.set_source_rgba(*rgb, a)
        ctx.set_line_cap(cairo.LINE_CAP_ROUND); ctx.set_line_join(cairo.LINE_JOIN_ROUND)
        ctx.set_line_width(w)
        if fill and stroke:
            ctx.fill_preserve(); ctx.stroke()
        elif fill:
            ctx.fill()
        else:
            ctx.stroke()
        ctx.restore()


def sheet(icons, out, order=None):
    """Cada icono a 96 px (lectura del dibujo) y a 24 px reales (lectura en tamaño de uso), en claro y oscuro."""
    import cairo
    names = order or list(icons)
    cols, cw, ch = 10, 200, 190
    rows = (len(names) + cols - 1) // cols
    surf = cairo.ImageSurface(cairo.FORMAT_RGB24, cols * cw, rows * ch)
    ctx = cairo.Context(surf)
    ctx.set_source_rgb(1, 0.973, 0.961); ctx.paint()
    for i, n in enumerate(names):
        x, y = (i % cols) * cw, (i // cols) * ch
        dark = (i // cols + i % cols) % 2 == 1
        bg = (0.102, 0.075, 0.09) if dark else (1, 0.973, 0.961)
        fg = (0.953, 0.682, 0.867) if dark else (0.478, 0.227, 0.416)
        ctx.set_source_rgb(*bg); ctx.rectangle(x, y, cw, ch); ctx.fill()
        ctx.set_source_rgba(*fg, 0.08); ctx.rectangle(x + 20, y + 10, 96, 96); ctx.fill()
        draw(ctx, icons[n][1], x + 20, y + 10, 96, fg)
        draw(ctx, icons[n][1], x + 140, y + 20, 24, fg)
        draw(ctx, icons[n][1], x + 136, y + 60, 32, fg)
        ctx.set_source_rgb(*((0.84, 0.76, 0.8) if dark else (0.36, 0.29, 0.33)))
        ctx.select_font_face("Sans"); ctx.set_font_size(13)
        ctx.move_to(x + 8, y + 128); ctx.show_text(icons[n][0][:26])
        ctx.set_font_size(11); ctx.move_to(x + 8, y + 146); ctx.show_text(n[:30])
    surf.write_to_png(out)


if __name__ == "__main__":
    icons = all_icons()
    kotlin(icons)
    print(f"{len(icons)} iconos -> {os.path.relpath(KOTLIN_OUT, ROOT)}")
    if len(sys.argv) > 1:
        sheet(icons, sys.argv[1])
        print("lámina ->", sys.argv[1])
