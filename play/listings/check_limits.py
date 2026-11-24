"""Comprueba los límites de Google Play para cada ficha en play/listings/<idioma>/.

title.txt <= 30, short_description.txt <= 80, full_description.txt <= 4000 caracteres.
También avisa de palabras que la política de metadatos de Play no admite en el
título o la descripción breve (precio, «mejor», «n.º 1», emojis).
"""
import pathlib
import re
import sys

LIMITS = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000}
BANNED = re.compile(r"\b(gratis|free|kostenlos|gratuit|grátis|mejor|best|beste|meilleur|melhor|#1|top|nº ?1|no\. ?1)\b", re.I)
EMOJI = re.compile("[\U0001F300-\U0001FAFF\u2600-\u27BF]")

root = pathlib.Path(__file__).parent
fail = False
for lang in sorted(p for p in root.iterdir() if p.is_dir()):
    for name, limit in LIMITS.items():
        f = lang / name
        if not f.exists():
            print(f"{lang.name}/{name}: FALTA")
            fail = True
            continue
        text = f.read_text(encoding="utf-8").rstrip("\n")
        n = len(text)
        flag = "OK" if n <= limit else "EXCEDE"
        notes = []
        if name != "full_description.txt":
            if BANNED.search(text):
                notes.append("palabra no admitida: " + BANNED.search(text).group(0))
            if EMOJI.search(text):
                notes.append("emoji")
            if "\n" in text:
                notes.append("salto de línea")
        if n > limit or notes:
            fail = True
        print(f"{lang.name}/{name}: {n}/{limit} {flag} {' '.join(notes)}")
sys.exit(1 if fail else 0)
