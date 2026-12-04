#!/usr/bin/env python3
"""
Imagen para el canal: las 4 vistas de ejemplo (datos inventados) en una cuadrícula con números,
el logo y el nombre. Dibuja con Pillow el subconjunto de SVG que usa generar.py (rectángulos,
textos, círculos y trazos M/L/A/Z), sin navegador.

Uso: python3 -I docs/img/canal.py <carpeta de salida>
"""
import math
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

AQUI = Path(__file__).parent
RAIZ = AQUI.parent.parent
sys.path.insert(0, str(AQUI))
import generar  # noqa: E402

FUENTE = str(RAIZ / "app/src/main/res/font/inter.ttf")
K = 3  # sobremuestreo para bordes suaves


def color(c):
    c = c.lstrip("#")
    if len(c) == 6:
        c += "FF"
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4, 6))


def fuente(tam, peso, escala=K):
    f = ImageFont.truetype(FUENTE, int(tam * escala))
    try:
        f.set_variation_by_axes([int(peso)])
    except Exception:
        pass
    return f


def atributos(s):
    return dict(re.findall(r'([\w-]+)="([^"]*)"', s))


def trazos(d, sx=1.0, dx=0.0, dy=0.0):
    """Convierte M/L/A/Z en listas de puntos (los arcos de círculo, aproximados)."""
    tokens = re.findall(r"[MLAZ]|-?\d+\.?\d*", d)
    partes, actual, i, ultimo = [], [], 0, None
    def p(x, y):
        return ((dx + x * sx) * K, (dy + y * sx) * K)
    while i < len(tokens):
        t = tokens[i]
        if t == "M":
            if len(actual) > 1:
                partes.append(actual)
            x, y = float(tokens[i + 1]), float(tokens[i + 2]); actual = [p(x, y)]; ultimo = (x, y); inicio = (x, y); i += 3
        elif t == "L":
            x, y = float(tokens[i + 1]), float(tokens[i + 2]); actual.append(p(x, y)); ultimo = (x, y); i += 3
        elif t == "A":
            rx = float(tokens[i + 1]); x, y = float(tokens[i + 6]), float(tokens[i + 7])
            # Semicírculo entre los dos puntos (así usa generar.py los arcos).
            cx, cy = (ultimo[0] + x) / 2, (ultimo[1] + y) / 2
            a0 = math.atan2(ultimo[1] - cy, ultimo[0] - cx)
            for k in range(1, 25):
                a = a0 + math.pi * k / 24
                actual.append(p(cx + rx * math.cos(a), cy + rx * math.sin(a)))
            ultimo = (x, y); i += 8
        elif t == "Z":
            actual.append(p(*inicio)); i += 1
        else:
            i += 1
    if len(actual) > 1:
        partes.append(actual)
    return partes


def dibujar(svg, ancho=generar.W, alto=generar.H):
    im = Image.new("RGBA", (ancho * K, alto * K), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for m in re.finditer(r'<(rect|text|circle|path)([^>]*?)(/>|>(.*?)</text>)|<g transform="translate\(([-\d.]+),([-\d.]+)\) scale\(([-\d.]+)\)">(.*?)</g>', svg):
        if m.group(5):
            a = atributos(m.group(8)); sx = float(m.group(7))
            for t in trazos(a["d"], sx, float(m.group(5)), float(m.group(6))):
                d.line(t, fill=color(a["stroke"]), width=int(2 * sx * K), joint="curve")
            continue
        tipo, a = m.group(1), atributos(m.group(2))
        if tipo == "rect":
            x, y, w, h, r = (float(a[k]) * K for k in ("x", "y", "width", "height", "rx"))
            d.rounded_rectangle([x, y, x + w, y + h], radius=r, fill=color(a["fill"]),
                                outline=color(a["stroke"]) if "stroke" in a else None, width=K if "stroke" in a else 0)
        elif tipo == "circle":
            cx, cy, r = (float(a[k]) * K for k in ("cx", "cy", "r"))
            d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color(a["fill"]))
        elif tipo == "path":
            for t in trazos(a["d"]):
                d.line(t, fill=color(a["stroke"]), width=int(float(a.get("stroke-width", 2)) * K), joint="curve")
        elif tipo == "text":
            import html
            f = fuente(float(a["font-size"]), a.get("font-weight", 400))
            ancla = {"start": "ls", "middle": "ms", "end": "rs"}[a.get("text-anchor", "start")]
            d.text((float(a["x"]) * K, float(a["y"]) * K), html.unescape(m.group(4)), font=f, fill=color(a["fill"]), anchor=ancla)
    return im.resize((ancho * 2, alto * 2), Image.LANCZOS)  # salida a 2x


def composicion(salida: Path):
    vistas = [("buscar", generar.buscar()), ("detalle", generar.detalle()), ("tendencias", generar.tendencias()), ("lista", generar.lista())]
    imgs = []
    for nombre, svg in vistas:
        im = dibujar(svg)
        im.save(salida / f"arviko-vista-{nombre}.png")
        imgs.append(im)
    # Lienzo 1080x1350 (4:5, lo que mejor se ve en el móvil) a 2x = 2160x2700.
    W, H = 2160, 2700
    fondo = Image.new("RGBA", (W, H), color(generar.FONDO))
    d = ImageDraw.Draw(fondo)
    logo = Image.open(RAIZ / "docs/marca/logo-arviko-original.png").convert("RGBA").resize((180, 180), Image.LANCZOS)
    fondo.paste(logo, (W // 2 - 520, 100), logo)
    d.text((W // 2 - 310, 160), "ARVIKO", font=fuente(84, 700, 1), fill=color(generar.CIAN), anchor="lm")
    d.text((W // 2 - 308, 245), "Las ofertas de tus grupos, ordenadas en tu teléfono", font=fuente(40, 500, 1), fill=color(generar.GRIS), anchor="lm")
    alto_v = 1060; ancho_v = int(alto_v * generar.W / generar.H)
    hueco = 150
    x0 = (W - 2 * ancho_v - hueco) // 2
    xs = [x0, x0 + ancho_v + hueco]; ys = [380, 380 + alto_v + 70]
    for n, im in enumerate(imgs):
        x, y = xs[n % 2], ys[n // 2]
        v = im.resize((ancho_v, alto_v), Image.LANCZOS)
        # Borde suave cian alrededor del teléfono (con las mismas esquinas redondeadas).
        d.rounded_rectangle([x - 10, y - 10, x + ancho_v + 10, y + alto_v + 10], radius=int(36 * ancho_v / generar.W) + 10,
                            outline=(27, 251, 253, 90), width=4)
        fondo.paste(v, (x, y), v)
        # Número en un círculo cian, en la esquina.
        cx, cy = x - 20, y + 40
        d.ellipse([cx - 52, cy - 52, cx + 52, cy + 52], fill=color(generar.CIAN))
        d.text((cx, cy + 4), str(n + 1), font=fuente(64, 700, 1), fill=color(generar.FONDO), anchor="mm")
    d.text((W / 2, H - 70), "Vistas de ejemplo con datos inventados", font=fuente(34, 400, 1), fill=color(generar.GRIS), anchor="mm")
    fondo.convert("RGB").save(salida / "arviko-vista-previa.png", optimize=True)


if __name__ == "__main__":
    destino = Path(sys.argv[1]).expanduser()
    destino.mkdir(parents=True, exist_ok=True)
    composicion(destino)
    print("hecho:", destino)
