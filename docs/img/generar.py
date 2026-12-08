#!/usr/bin/env python3
"""
Genera las vistas ilustrativas de ARVIKO para el README (SVG, se ven en GitHub).
Son MAQUETAS con datos INVENTADOS: ningún grupo, anuncio, vendedor ni teléfono real.
Diseño de la 0.21.0: tema oscuro de app/src/main/kotlin/arviko/app/ui/Tema.kt, ARVIKO en la
cabecera y barra flotante con nombres.

Uso: python3 docs/img/generar.py   (escribe los .svg junto a este archivo; necesita Pillow)
"""
import base64
import io
from html import escape
from pathlib import Path

from PIL import Image

AQUI = Path(__file__).parent
# Tema oscuro (Tema.kt)
FONDO, CONT_BAJO, CONT, CONT_ALTO, CONT_MAX = "#0B1026", "#111839", "#161D3F", "#1F2852", "#283265"
TEXTO, GRIS, BORDE = "#F3F1FF", "#A9B1D6", "#2A3359"
PRIM, PRIM_C, EN_PRIM_C = "#7AA2FF", "#2B3A86", "#E3E9FF"
SEC, SEC_C, EN_SEC_C = "#5EF0E6", "#1F4B5E", "#A6FFF2"
AMBAR, AMBAR_F, ROJO, ROJO_F = "#FFC94D", "#3A2A05", "#FF8A8A", "#3B0E14"
VERDE, VERDE_F = "#69F0AE", "#163A33"
W, H = 360, 760
VERSION = "0.21.0"
FUENTE = "Inter, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif"


def t(x, y, s, tam=14, color=TEXTO, peso=400, ancla="start"):
    return (f'<text x="{x}" y="{y}" font-size="{tam}" fill="{color}" font-weight="{peso}" '
            f'text-anchor="{ancla}" font-family="{FUENTE}">{escape(s)}</text>')


def r(x, y, w, h, color, rad=16, borde=None):
    b = f' stroke="{borde}" stroke-width="1"' if borde else ""
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rad}" fill="{color}"{b}/>'


def pastilla(x, y, s, fondo=SEC_C, color=EN_SEC_C):
    w = 14 + len(s) * 6.4
    return r(x, y, w, 22, fondo, 11) + t(x + w / 2, y + 15, s, 11, color, 500, "middle"), w


ICONOS = {
    "buscar": "M17 10.5A6.5 6.5 0 1 1 4 10.5A6.5 6.5 0 1 1 17 10.5Z M15.4 15.4L20.5 20.5",
    "tendencias": "M3 17L9 11L13 15L21 7 M15 7L21 7L21 13",
    "lista": "M9 6L20 6M9 12L20 12M9 18L20 18 M4 6L5 7L6.5 5 M4 12L5 13L6.5 11 M4 18L5 19L6.5 17",
    "importar": "M12 3.5L12 15 M7 10.5L12 15.5L17 10.5 M4.5 15.5L4.5 19.5L19.5 19.5L19.5 15.5",
    "ajustes": "M4 7L20 7M4 12L20 12M4 17L20 17",
    "hecho": "M5 12.5L10 17.5L19 7",
    "mas": "M12 5L12 19M5 12L19 12",
    "campana": "M6 16L6 11A6 6 0 0 1 18 11L18 16L20 18L4 18Z M10 21L14 21",
}


def icono(nombre, cx, cy, color, tam=24):
    e = tam / 24
    return (f'<g transform="translate({cx - tam / 2},{cy - tam / 2}) scale({e})"><path d="{ICONOS[nombre]}" fill="none" '
            f'stroke="{color}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></g>')


def mascota(nombre, x, y, tam=64):
    """Primer fotograma de la mascota (de los GIF del README), incrustado en el SVG."""
    im = Image.open(AQUI / f"mascota-{nombre}.gif").convert("RGBA").resize((128, 128), Image.NEAREST)
    fondo = im.getpixel((0, 0))  # el GIF lleva fondo liso: se vuelve transparente
    im.putdata([(0, 0, 0, 0) if px[:3] == fondo[:3] else px for px in im.getdata()])
    b = io.BytesIO(); im.save(b, "PNG")
    datos = base64.b64encode(b.getvalue()).decode()
    return (f'<image x="{x}" y="{y}" width="{tam}" height="{tam}" style="image-rendering:pixelated" '
            f'href="data:image/png;base64,{datos}"/>')


def encabezado(titulo, sub, escena):
    return (t(20, 78, titulo, 26, TEXTO, 600) + t(20, 102, sub, 12.5, GRIS) + mascota(escena, W - 84, 50, 64))


def barra(activa):
    """Barra flotante con nombres."""
    o = [r(12, H - 86, W - 24, 70, CONT_ALTO, 35)]
    nombres = [("buscar", "Buscar"), ("tendencias", "Tendencias"), ("lista", "Lista"), ("importar", "Importar"), ("ajustes", "Ajustes")]
    paso = (W - 36) / 5
    for i, (n, nom) in enumerate(nombres):
        cx = 18 + paso * i + paso / 2
        on = n == activa
        if on:
            o.append(r(cx - paso / 2 + 3, H - 80, paso - 6, 58, PRIM_C, 29))
        col = EN_PRIM_C if on else GRIS
        o.append(icono(n, cx, H - 59, col, 21))
        o.append(t(cx, H - 33, nom, 10.5, col, 600 if on else 500, "middle"))
    return "".join(o)


def telefono(cuerpo, activa):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">'
            f'{r(0, 0, W, H, FONDO, 36)}'
            f'{t(24, 28, "9:41", 13, GRIS, 600)}{r(W - 48, 18, 24, 11, GRIS, 3)}'
            f'{cuerpo}{barra(activa)}</svg>')


def fila(y, producto, precio, unit, grupo, cuando, etiquetas=(), barra=0.6):
    """Fila compacta del estilo nuevo (FilaCompacta): nombre, etiquetas, grupo y barra de comparación."""
    o = [r(16, y, W - 32, 92, CONT, 16)]
    o.append(t(30, y + 24, producto, 14.5, TEXTO, 600))
    x = 30
    for e, fondo, color in etiquetas:
        p, w = pastilla(x, y + 33, e, fondo, color)
        o.append(p); x += w + 6
    o.append(t(30, y + 72, f"{grupo} · {cuando}", 11, GRIS))
    o.append(r(30, y + 80, 200, 5, CONT_MAX, 3) + r(30, y + 80, 200 * barra, 5, PRIM, 3))
    o.append(t(W - 66, y + 30, precio, 20, TEXTO, 800, "end"))
    o.append(t(W - 66, y + 47, unit, 11, SEC, 700, "end"))
    o.append(icono("mas", W - 38, y + 46, PRIM, 18))
    return "".join(o)


BUENO = (VERDE_F, VERDE)
NUEVO = (SEC_C, EN_SEC_C)
ALTO = (AMBAR_F, AMBAR)
GRIS_P = ("#1A2238", "#B4BED8")


def buscar():
    c = [encabezado("Buscar", "En las ofertas de tus grupos.", "buscar"),
         r(16, 124, W - 32, 50, CONT_ALTO, 25), icono("buscar", 44, 149, PRIM, 20), t(64, 154, "pollo hasta 1000 la libra", 15, TEXTO)]
    c.append(t(20, 196, "Tus búsquedas recientes", 11.5, GRIS, 600))
    x = 16
    for ch in ("pollo", "aceite", "dólar"):
        p, w = pastilla(x, 204, ch, CONT_BAJO, GRIS)
        c.append(p); x += w + 8
    c.append(t(20, 252, "12 ofertas · más barato primero", 12, GRIS, 500))
    # Mejor precio (MejorPrecio) arriba.
    c.append(r(16, 262, W - 32, 84, VERDE_F, 20))
    c.append(t(30, 286, "MEJOR PRECIO", 10.5, VERDE, 700) + t(30, 310, "Muslos de pollo", 16, TEXTO, 600)
             + t(30, 332, "Grupo de ejemplo A · hace 2 h", 11, GRIS))
    c.append(t(W - 30, 310, "850", 26, VERDE, 800, "end") + t(W - 30, 330, "CUP por lb", 11, VERDE, 600, "end"))
    c.append(fila(356, "Pechuga de pollo", "920", "por lb", "Grupo de ejemplo B", "hoy",
                  (("Nuevo hoy",) + NUEVO, ("Buen precio",) + BUENO), 0.75))
    c.append(fila(456, "Pollo entero 4,5 lb", "4 400", "980 / lb", "Grupo de ejemplo C", "ayer",
                  (("Bajó de precio",) + BUENO,), 0.85))
    c.append(fila(556, "Muslos de pollo 10 lb", "11 000", "1 100 / lb", "Grupo de ejemplo D", "hace 3 días",
                  (("Precio alto",) + ALTO, ("≈ 11 500 en casa",) + GRIS_P), 1.0))
    return telefono("".join(c), "buscar")


def tendencias():
    c = [encabezado("Tendencias", "Calculadas solo con tus grupos.", "leer")]
    c.append(r(16, 124, W - 32, 132, CONT, 22))
    c.append(t(32, 150, "Tasa de hoy", 15, TEXTO, 600) + t(W - 32, 150, "La Habana", 12, GRIS, 500, "end"))
    for i, (m, v, d, sube) in enumerate((("USD", "410", "+1,2 %", True), ("EUR", "445", "+0,8 %", True), ("MLC", "290", "−0,5 %", False))):
        x = 32 + i * 104
        c.append(t(x, 178, m, 12, GRIS, 600))
        c.append(t(x, 206, v, 24, TEXTO, 700))
        c.append(t(x, 224, d, 11.5, SEC if sube else AMBAR, 600))
    c.append(t(32, 246, "Compartir imagen", 12, PRIM, 600))
    c.append(r(16, 266, W - 32, 132, CONT, 22) + t(32, 292, "Dólar en 30 días", 15, TEXTO, 600))
    pts = [390, 392, 391, 395, 398, 397, 401, 400, 404, 403, 406, 410]
    xs = [36 + i * (W - 72) / (len(pts) - 1) for i in range(len(pts))]
    ys = [384 - (p - 385) * 3.0 for p in pts]
    c.append('<polyline fill="none" stroke="%s" stroke-width="2.5" stroke-linejoin="round" points="%s"/>'
             % (SEC, " ".join(f"{a:.0f},{b:.0f}" for a, b in zip(xs, ys))))
    c.append(t(20, 426, "Esta semana frente a la anterior", 14.5, TEXTO, 600))
    y = 440
    for p, v, d, sube in (("Huevos (cartón de 30)", "2 650", "−3,6 %", False), ("Arroz", "290 / lb", "−1,7 %", False),
                          ("Aceite 1 l", "1 050", "+2,1 %", True), ("Café", "1 650 / lb", "+0,6 %", True)):
        c.append(r(16, y, W - 32, 52, CONT_BAJO, 16) + t(32, y + 22, p, 14, TEXTO, 500) + t(32, y + 40, v + " CUP", 11.5, GRIS))
        c.append(pastilla(W - 92, y + 15, d, AMBAR_F if sube else SEC_C, AMBAR if sube else EN_SEC_C)[0])
        y += 58
    return telefono("".join(c), "tendencias")


def lista():
    c = [encabezado("Lista de la compra", "Añade ofertas desde Buscar con +.", "lista")]
    y = 124
    for p, v, hecho, aviso in (("Arroz 5 lb", "1 450", False, None), ("2 × Aceite 1 l", "2 100", False, None),
                               ("Pollo (muslos) 10 lb", "8 500", True, None), ("Detergente 1 kg", "1 200", False, "Agotado")):
        c.append(r(16, y, W - 32, 62, CONT, 18))
        c.append(r(30, y + 20, 22, 22, SEC if hecho else CONT, 6, None if hecho else GRIS))
        if hecho:
            c.append(icono("hecho", 41, y + 31, FONDO, 16))
        c.append(t(64, y + 28, p, 14.5, GRIS if hecho else TEXTO, 500))
        c.append(t(64, y + 47, aviso or "Grupo de ejemplo", 11.5, ROJO if aviso else GRIS))
        c.append(t(W - 32, y + 37, v + " CUP", 13.5, GRIS if hecho else TEXTO, 600, "end"))
        y += 70
    c.append(r(16, 414, W - 32, 120, PRIM_C, 22))
    c.append(t(W / 2, 446, "Total estimado", 13, EN_PRIM_C, 500, "middle"))
    c.append(t(W / 2, 482, "13 250 CUP", 30, TEXTO, 700, "middle"))
    c.append(r(W / 2 - 70, 496, 140, 30, PRIM, 15) + t(W / 2, 516, "Compartir", 13, "#0B1A4D", 600, "middle"))
    return telefono("".join(c), "lista")


def interruptor(x, y, on):
    return (r(x, y, 44, 26, SEC if on else CONT_MAX, 13)
            + f'<circle cx="{x + (31 if on else 13)}" cy="{y + 13}" r="9" fill="{"#00302C" if on else GRIS}"/>')


def ajustes():
    c = [encabezado("Ajustes", "Apariencia, privacidad, datos y más.", "vacio")]
    y = 124
    for titulo, filas in (("Apariencia", (("Vista compacta", "Más ofertas por pantalla.", True),
                                          ("Reducir animaciones", "Si la app te va lenta.", False))),
                          ("Alertas", (("Resumen semanal", "Los domingos: lo que subió y bajó.", True),)),
                          ("Búsqueda", (("Recordar búsquedas", "Cifradas en este teléfono.", True),)),
                          ("Seguridad y privacidad", (("Bloquear con PIN", "Con PIN, el widget no muestra cifras.", True),))):
        alto = 42 + 54 * len(filas)
        c.append(r(16, y, W - 32, alto, CONT, 22) + t(32, y + 28, titulo, 14.5, TEXTO, 600))
        yy = y + 40
        for n, d, on in filas:
            c.append(t(32, yy + 18, n, 13.5, TEXTO, 500) + t(32, yy + 36, d, 11, GRIS) + interruptor(W - 76, yy + 8, on))
            yy += 54
        y += alto + 10
    c.append(t(W / 2, y + 18, "Ver licencias · ARVIKO Shop " + VERSION, 12, GRIS, 500, "middle"))
    return telefono("".join(c), "ajustes")


if __name__ == "__main__":
    for nombre, f in (("buscar", buscar), ("tendencias", tendencias), ("lista", lista), ("ajustes", ajustes)):
        (AQUI / f"vista-{nombre}.svg").write_text(f(), encoding="utf-8")
    print("Vistas escritas en", AQUI)
