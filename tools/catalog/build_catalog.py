#!/usr/bin/env python3
"""Builds the offline headphone catalog from AutoEq results.

Usage: python3 tools/catalog/build_catalog.py [--cache DIR]

The AutoEq commit is pinned in tools/catalog/AUTOEQ_COMMIT; updating the catalog means changing
that commit and running this script again. For every headphone it takes the measurement AutoEq
recommends (results/README.md lists one per model, chosen by AutoEq's source order) in both
formats, ParametricEQ and GraphicEQ, and writes app/src/main/assets/catalog/autoeq.catalog.

The output is reproducible: the same commit gives the same bytes.
"""
import argparse
import gzip
import hashlib
import io
import json
import re
import sys
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "app/src/main/assets/catalog/autoeq.catalog"
RAW = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/{commit}/results/{path}"
FORMAT = 1
# The path runs to the last parenthesis: some names in AutoEq have unbalanced ones.
LINK = re.compile(r"^- \[(?P<name>.+?)\]\(\./(?P<path>.+)\)\s*$")
FILTER = re.compile(r"^Filter\s*\d*:\s*ON\s+(PK|LSC|HSC)\s+Fc\s+(\S+)\s*Hz\s+Gain\s+(\S+)\s*dB\s+Q\s+(\S+)", re.I)
CATEGORIES = (("over-ear", "o"), ("in-ear", "i"), ("ciem", "i"), ("earbud", "e"))


def fetch(url: str, cache: Path) -> str:
    target = cache / hashlib.sha256(url.encode()).hexdigest()
    if target.exists():
        return target.read_text(encoding="utf-8")
    request = urllib.request.Request(url, headers={"User-Agent": "catalog-builder"})
    with urllib.request.urlopen(request, timeout=60) as response:
        text = response.read().decode("utf-8")
    target.write_text(text, encoding="utf-8")
    return text


def category(parts: list[str]) -> str | None:
    for part in parts:
        lower = part.lower()
        for word, code in CATEGORIES:
            if lower.endswith(word) or lower == word:
                return code
    return None


def rig(folder: str) -> str:
    """'711 in-ear' -> '711'; 'over-ear' -> ''."""
    for word, _ in CATEGORIES:
        if folder.lower().endswith(word):
            return folder[: -len(word)].strip()
    return ""


def parametric(text: str) -> list:
    filters = []
    for line in text.splitlines():
        match = FILTER.match(line.strip())
        if match:
            kind, fc, gain, q = match.groups()
            filters.append([kind.upper(), round(float(fc), 1), round(float(gain), 1), round(float(q), 2)])
    return filters


def graphic(text: str) -> tuple[list[float], list[int]]:
    body = text.split(":", 1)[1]
    pairs = [p.split() for p in body.split(";") if p.strip()]
    return [float(f) for f, _ in pairs], [round(float(g) * 10) for _, g in pairs]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--cache", type=Path, default=ROOT / "build/catalog-cache")
    args = parser.parse_args()
    commit = (Path(__file__).parent / "AUTOEQ_COMMIT").read_text().strip()
    cache = args.cache / commit
    cache.mkdir(parents=True, exist_ok=True)

    index = fetch(RAW.format(commit=commit, path="README.md"), cache)
    entries = []
    for line in index.splitlines():
        match = LINK.match(line)
        if match:
            entries.append((match["name"], urllib.parse.unquote(match["path"])))
    print(f"{len(entries)} headphones in the recommended list", file=sys.stderr)

    def load(entry):
        name, path = entry
        base = path.rsplit("/", 1)[-1]
        quoted = urllib.parse.quote(path)
        files = [RAW.format(commit=commit, path=f"{quoted}/{urllib.parse.quote(base + suffix)}")
                 for suffix in (" ParametricEQ.txt", " GraphicEQ.txt")]
        try:
            return name, path, fetch(files[0], cache), fetch(files[1], cache)
        except OSError as error:
            return name, path, None, str(error)

    with ThreadPoolExecutor(max_workers=16) as pool:
        loaded = list(pool.map(load, entries))

    frequencies = None
    items, skipped = [], []
    for name, path, peq, geq in loaded:
        parts = path.split("/")
        code = category(parts[1:-1])
        if peq is None or code is None:
            skipped.append((name, path, geq if peq is None else "no category"))
            continue
        filters = parametric(peq)
        freqs, gains = graphic(geq)
        if frequencies is None:
            frequencies = freqs
        if not filters or freqs != frequencies:
            skipped.append((name, path, "unexpected file content"))
            continue
        items.append({"n": name, "s": parts[0], "r": rig(parts[1]), "c": code, "p": filters, "g": gains})

    items.sort(key=lambda item: (item["n"].casefold(), item["s"]))
    catalog = {"format": FORMAT, "autoeq": commit, "frequencies": frequencies, "items": items}
    data = json.dumps(catalog, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    buffer = io.BytesIO()
    with gzip.GzipFile(fileobj=buffer, mode="wb", compresslevel=9, mtime=0) as gz:
        gz.write(data)
    OUTPUT.write_bytes(buffer.getvalue())

    for name, path, reason in skipped:
        print(f"skipped {name} ({path}): {reason}", file=sys.stderr)
    print(f"{len(items)} headphones, {len(skipped)} skipped, {OUTPUT.stat().st_size} bytes -> {OUTPUT.relative_to(ROOT)}",
          file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
