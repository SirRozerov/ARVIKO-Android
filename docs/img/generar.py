#!/usr/bin/env python3
"""
Genera las vistas de ejemplo de ARVIKO para el README (SVG, se ven en GitHub).
Datos INVENTADOS: ningún grupo, anuncio ni vendedor real. Colores tomados del tema oscuro
de la app (app/src/main/kotlin/arviko/app/ui/Tema.kt).

Uso: python3 docs/img/generar.py   (escribe los .svg junto a este archivo)
"""
from pathlib import Path
from html import escape

AQUI = Path(__file__).parent
FONDO, SUP, SUP2, ALTO = "#01020B", "#0A1024", "#0F1830", "#16213F"
TEXTO, GRIS, AZUL, CIAN, MARINO = "#E6ECFF", "#9AA7C7", "#3D8BFF", "#1BFBFD", "#0B2A6B"
VERDE_F, VERDE_T, AMBAR_F, AMBAR_T = "#06363F", "#A8FBFF", "#3A2A05", "#FFC94D"
W, H = 360, 760
FUENTE = "Inter, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif"


def t(x, y, s, tam=14, color=TEXTO, peso=400, ancla="start"):
    return (f'<text x="{x}" y="{y}" font-size="{tam}" fill="{color}" font-weight="{peso}" '
            f'text-anchor="{ancla}" font-family="{FUENTE}">{escape(s)}</text>')


def r(x, y, w, h, color, rad=16, borde=None):
    b = f' stroke="{borde}" stroke-width="1"' if borde else ""
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rad}" fill="{color}"{b}/>'


def pastilla(x, y, s, fondo=VERDE_F, color=VERDE_T):
    w = 14 + len(s) * 6.6
    return r(x, y, w, 24, fondo, 12) + t(x + w / 2, y + 16, s, 11.5, color, 500, "middle"), w


# Iconos de trazo 24×24, los mismos de la app (app/src/main/kotlin/arviko/app/ui/Iconos.kt).
ICONOS = {
    "buscar": "M17 10.5A6.5 6.5 0 1 1 4 10.5A6.5 6.5 0 1 1 17 10.5Z M15.4 15.4L20.5 20.5",
    "tendencias": "M3 17L9 11L13 15L21 7 M15 7L21 7L21 13",
    "lista": "M9 6L20 6M9 12L20 12M9 18L20 18 M4 6L5 7L6.5 5 M4 12L5 13L6.5 11 M4 18L5 19L6.5 17",
    "importar": "M12 3.5L12 15 M7 10.5L12 15.5L17 10.5 M4.5 15.5L4.5 19.5L19.5 19.5L19.5 15.5",
    "ajustes": "M4 7L20 7M4 12L20 12M4 17L20 17",
    "hecho": "M5 12.5L10 17.5L19 7",
}


def icono(nombre, cx, cy, color, tam=24):
    e = tam / 24
    return (f'<g transform="translate({cx - tam / 2},{cy - tam / 2}) scale({e})"><path d="{ICONOS[nombre]}" fill="none" '
            f'stroke="{color}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></g>')


def barra(activa):
    """Barra inferior flotante en forma de píldora, como en la app."""
    o = [r(24, H - 78, W - 48, 56, SUP2, 28)]
    paso = (W - 64) / 5
    for i, ic in enumerate(["buscar", "tendencias", "lista", "importar", "ajustes"]):
        cx = 32 + paso * i + paso / 2
        if i == activa:
            o.append(r(cx - 26, H - 72, 52, 44, MARINO, 22))
        o.append(icono(ic, cx, H - 50, "#D6E4FF" if i == activa else GRIS))
    return "".join(o)


def telefono(cuerpo, activa):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">'
            f'{r(0, 0, W, H, FONDO, 36)}'
            f'{t(24, 30, "9:41", 13, GRIS, 600)}{r(W - 48, 21, 24, 11, GRIS, 3)}'
            f'{cuerpo}{barra(activa)}</svg>')


def oferta(y, producto, precio, moneda, unit, grupo, cuando, etiquetas=(), mejor=False):
    o = [r(16, y, W - 32, 112, SUP, 18, CIAN + "55" if mejor else None)]
    o.append(t(32, y + 30, producto, 16, TEXTO, 600))
    o.append(t(W - 32, y + 30, precio, 18, CIAN if mejor else TEXTO, 700, "end"))
    o.append(t(W - 32, y + 48, moneda, 11, GRIS, 400, "end"))
    o.append(t(32, y + 50, unit, 13, GRIS))
    x = 32
    for e in etiquetas:
        p, w = pastilla(x, y + 62, e)
        o.append(p); x += w + 6
    o.append(t(32, y + 103, f"{grupo} · {cuando}", 11.5, GRIS))
    if mejor:
        o.append(t(W - 32, y + 103, "el más barato", 11.5, CIAN, 600, "end"))
    return "".join(o)


def buscar():
    c = [t(24, 72, "Buscar", 26, TEXTO, 600),
         r(16, 88, W - 32, 52, SUP2, 26), icono("buscar", 46, 114, AZUL, 20), t(66, 119, "pollo hasta 1000 la libra", 15, TEXTO),
         ]
    x = 16
    for f in ["Todas las ciudades", "Con domicilio", "Recientes"]:
        p, w = pastilla(x, 152, f, SUP2, GRIS); c.append(p); x += w + 8
    c.append(t(24, 204, "18 ofertas · lo más barato primero", 12.5, GRIS, 500))
    c.append(oferta(216, "Pollo (muslos)", "850", "CUP", "850 por lb · paquete de 10 lb", "Grupo de ejemplo A", "hace 2 h",
                    ["Domicilio gratis", "Transferencia"], mejor=True))
    c.append(oferta(340, "Pollo (pechuga)", "920", "CUP", "920 por lb", "Grupo de ejemplo B", "hoy", ["Efectivo"]))
    c.append(oferta(464, "Pollo entero", "4 400", "CUP", "980 por lb · 4,5 lb", "Grupo de ejemplo C", "ayer", ["Hace domicilio"]))
    return telefono("".join(c), 0)


def detalle():
    c = [r(0, 120, W, H - 120, SUP, 28), r(W / 2 - 18, 132, 36, 4, GRIS, 2),
         t(24, 190, "850", 40, TEXTO, 700), t(112, 190, "CUP por lb", 15, GRIS),
         t(24, 222, "Pollo (muslos)", 20, TEXTO, 600),
         t(24, 262, "Detalles", 15, TEXTO, 600)]
    x = 24
    for e in ["Domicilio gratis", "Transferencia", "Nuevo"]:
        p, w = pastilla(x, 274, e); c.append(p); x += w + 6
    c.append(t(24, 322, "Domicilio gratis a partir de 2 paquetes", 13, GRIS))
    c.append(t(24, 358, "Publicado", 15, TEXTO, 600))
    c.append(t(24, 380, "Grupo de ejemplo A · hoy, 10:15", 13, GRIS))
    c.append(t(24, 416, "Precio en los últimos 30 días", 15, TEXTO, 600))
    pts = [900, 905, 880, 890, 870, 875, 860, 865, 850, 855, 850]
    xs = [32 + i * 29 for i in range(len(pts))]
    ys = [520 - (p - 840) * 1.4 for p in pts]
    c.append(f'<path d="M{" L".join(f"{a} {b}" for a, b in zip(xs, ys))}" fill="none" stroke="{CIAN}" stroke-width="2.5"/>')
    c += [f'<circle cx="{a}" cy="{b}" r="3" fill="{CIAN}"/>' for a, b in zip(xs, ys)]
    c.append(t(24, 560, "Baja un 5 % en un mes", 12.5, GRIS))
    c.append(r(24, 590, 150, 48, SUP2, 24) + t(99, 619, "Comparar", 14, AZUL, 600, "middle"))
    c.append(r(186, 590, 150, 48, VERDE_F, 24) + t(261, 619, "Contactar", 14, VERDE_T, 600, "middle"))
    return telefono("".join(c), 0)


def tendencias():
    c = [t(24, 72, "Tendencias", 26, TEXTO, 600), t(24, 96, "Tasa de hoy en tus grupos", 13, GRIS)]
    for i, (m, v, d) in enumerate([("USD", "410", "+1,2 %"), ("EUR", "445", "+0,8 %"), ("MLC", "290", "−0,5 %")]):
        x = 16 + i * 112
        c.append(r(x, 110, 104, 84, SUP, 16))
        c.append(t(x + 14, 136, m, 13, GRIS, 600))
        c.append(t(x + 14, 166, v, 22, TEXTO, 700))
        c.append(t(x + 14, 184, d, 11.5, CIAN if d.startswith("+") else AMBAR_T, 600))
    c.append(t(24, 232, "Esta semana frente a la anterior", 15, TEXTO, 600))
    filas = [("Huevos (cartón de 30)", "2 650", "−3,6 %"), ("Arroz", "290 / lb", "−1,7 %"), ("Aceite 1 l", "950", "+2,1 %"),
             ("Pollo", "870 / lb", "−2,2 %"), ("Café", "1 600 / lb", "+0,6 %")]
    for i, (p, v, d) in enumerate(filas):
        y = 248 + i * 66
        c.append(r(16, y, W - 32, 58, SUP, 14))
        c.append(t(32, y + 25, p, 14.5, TEXTO, 500))
        c.append(t(32, y + 45, v + " CUP", 12.5, GRIS))
        baja = d.startswith("−")
        p2, w = pastilla(W - 32 - 70, y + 17, d, VERDE_F if baja else AMBAR_F, VERDE_T if baja else AMBAR_T)
        c.append(p2)
    c.append(t(24, 600, "Solo productos que se pueden comparar:", 12, GRIS))
    c.append(t(24, 618, "monedas, comida, bebidas y combustible.", 12, GRIS))
    return telefono("".join(c), 1)


def lista():
    c = [t(24, 72, "Lista de la compra", 26, TEXTO, 600), t(24, 96, "Añade ofertas desde Buscar con +", 13, GRIS)]
    items = [("Arroz 5 lb", "1 450 CUP", False, None), ("2 × Aceite 1 l", "1 900 CUP", False, None),
             ("Pollo (muslos) 10 lb", "8 500 CUP", True, None), ("Detergente 1 kg", "1 200 CUP", False, "Agotado")]
    for i, (p, v, hecho, aviso) in enumerate(items):
        y = 116 + i * 72
        c.append(r(16, y, W - 32, 62, SUP, 14))
        c.append(r(30, y + 20, 22, 22, CIAN if hecho else SUP2, 6, None if hecho else GRIS))
        if hecho:
            c.append(icono("hecho", 41, y + 31, FONDO, 18))
        c.append(t(64, y + 28, p, 14.5, GRIS if hecho else TEXTO, 500))
        c.append(t(64, y + 48, aviso or "Grupo de ejemplo", 12, "#FF6B6B" if aviso else GRIS))
        c.append(t(W - 32, y + 37, v, 14, GRIS if hecho else TEXTO, 600, "end"))
    c.append(t(W - 24, 440, "Total estimado", 13, GRIS, 500, "end"))
    c.append(t(W - 24, 472, "4 550 CUP", 26, CIAN, 700, "end"))
    c.append(r(W - 180, 492, 156, 46, MARINO, 23) + t(W - 102, 520, "Compartir", 14, "#D6E4FF", 600, "middle"))
    return telefono("".join(c), 2)


if __name__ == "__main__":
    for nombre, f in [("buscar", buscar), ("detalle", detalle), ("tendencias", tendencias), ("lista", lista)]:
        (AQUI / f"vista-{nombre}.svg").write_text(f(), encoding="utf-8")
        print("escrito", f"vista-{nombre}.svg")
