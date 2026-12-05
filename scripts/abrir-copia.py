#!/usr/bin/env python3
"""
Abre una copia de seguridad de ARVIKO (.arviko) en la laptop para probar el buscador con datos reales.

- La contraseña se lee de ~/.config/arviko/copia.txt (permisos 600). Nunca se muestra ni se pide.
- Deja una base SIN cifrar en ~/Descargas/ARVIKO/datos/base-real.db, FUERA del repositorio.
  Esa base ya no lleva teléfonos, enlaces ni nombres de vendedores: la app los quita al guardar.
- Necesita sqlcipher3-binary en ~/.local/opt/arviko-sqlcipher (instalado con el OK del proyecto).

Uso: ~/.local/opt/arviko-sqlcipher/bin/python -I scripts/abrir-copia.py ruta/arviko-copia-AAAA-MM-DD.arviko
Formato (BaseCifrada.escribirCopia): "ARVIKOC1" + sal(16) + iv(12) + largo(int32) + clave envuelta (AES-GCM,
PBKDF2-HMAC-SHA256 210000) + la base SQLCipher tal cual.
"""
import hashlib
import os
import struct
import sys
from pathlib import Path

from cryptography.hazmat.primitives.ciphers.aead import AESGCM
import sqlcipher3

MAGICO = b"ARVIKOC1"
DESTINO = Path.home() / "Descargas" / "ARVIKO" / "datos"
CLAVE = Path.home() / ".config" / "arviko" / "copia.txt"


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    copia = Path(sys.argv[1]).expanduser()
    if not CLAVE.is_file():
        print(f"Falta {CLAVE}: escribe ahí la contraseña de la copia (una línea).")
        return 1
    contrasena = CLAVE.read_text(encoding="utf-8").rstrip("\r\n")
    datos = copia.read_bytes()
    if datos[:8] != MAGICO:
        print("Ese archivo no es una copia cifrada de ARVIKO.")
        return 1
    sal, iv = datos[8:24], datos[24:36]
    (largo,) = struct.unpack(">i", datos[36:40])
    if not 1 <= largo <= 1024:
        print("Copia dañada.")
        return 1
    envuelta = datos[40:40 + largo]
    llave = hashlib.pbkdf2_hmac("sha256", contrasena.encode("utf-8"), sal, 210_000, 32)
    try:
        frase = AESGCM(llave).decrypt(iv, envuelta, None).decode("ascii")
    except Exception:
        print("La contraseña no es la de esta copia (revisa ~/.config/arviko/copia.txt).")
        return 1
    DESTINO.mkdir(parents=True, exist_ok=True)
    os.chmod(DESTINO, 0o700)
    cifrada = DESTINO / "copia-cifrada.tmp"
    plana = DESTINO / "base-real.db"
    cifrada.write_bytes(datos[40 + largo:])
    plana.unlink(missing_ok=True)
    try:
        con = sqlcipher3.connect(str(cifrada))
        con.execute("PRAGMA key = '" + frase.replace("'", "''") + "'")
        n = con.execute("SELECT count(*) FROM oferta").fetchone()[0]
        version = con.execute("PRAGMA user_version").fetchone()[0]
        con.execute("ATTACH DATABASE ? AS plana KEY ''", (str(plana),))
        con.execute("SELECT sqlcipher_export('plana')")
        con.execute(f"PRAGMA plana.user_version = {int(version)}")
        con.execute("DETACH DATABASE plana")
        con.close()
    finally:
        cifrada.unlink(missing_ok=True)
    os.chmod(plana, 0o600)
    print(f"Listo: {plana} ({n} ofertas, esquema {version}). Está fuera del repositorio.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
