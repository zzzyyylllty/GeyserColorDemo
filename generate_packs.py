"""Generate precolored Bedrock glyph packs and their Geyser lookup tables."""
import argparse
import hashlib
import io
import json
import string
from pathlib import Path
import uuid
import zipfile

import numpy as np
from PIL import Image, ImageDraw, ImageFont

FIRST = 0xE200
LIMIT = 0xF900
CELL = 16
PRECISION = {"low": 6, "medium": 25, "high": 62, "ultra": 93}
ASCII_CHARS = "".join(map(chr, range(33, 127)))
ULTRA_CHARS = "#" + string.digits + string.ascii_letters
RGB_WEIGHTS = (2, 4, 3)
NATIVE = [(0, 0, 0), (255, 255, 255)]


def make_mask(font, char):
    mask = Image.new("L", (CELL, CELL))
    left, top, right, bottom = font.getbbox(char)
    if right <= left or bottom <= top or right - left > CELL or bottom > CELL:
        raise ValueError(f"Glyph {char!r} does not fit the cell")
    ImageDraw.Draw(mask).text((-min(left, 0), 0), char, font=font, fill=255)
    if not mask.getbbox():
        raise ValueError(f"Empty glyph for {char!r}")
    return mask

def distances(points, palette):
    return sum((points[:, None, i] - palette[None, :, i]) ** 2 * weight
               for i, weight in enumerate(RGB_WEIGHTS))

def nearest(points, palette):
    # Bound the distance matrix when generating a large palette for a small alphabet.
    labels, errors = [], []
    for start in range(0, len(points), 512):
        matrix = distances(points[start:start + 512], palette)
        index = matrix.argmin(axis=1)
        labels.append(index)
        errors.append(matrix[np.arange(len(index)), index])
    return np.concatenate(labels), np.concatenate(errors)

def optimize_palette(count, exact_colors):
    """Fit weighted RGB centroids with black, white and explicit colors fixed."""
    custom = list(dict.fromkeys(rgb for rgb in exact_colors if rgb not in NATIVE))
    fixed = np.asarray(NATIVE + custom, dtype=np.float32)
    slots = count - len(custom)
    if slots == 0:
        return custom
    axis = np.linspace(0, 255, 17 if count <= 256 else 21, dtype=np.float32)
    points = np.stack(np.meshgrid(axis, axis, axis, indexing="ij"), axis=-1).reshape(-1, 3)
    rng = np.random.default_rng(703)
    _, initial_errors = nearest(points, fixed)
    best, best_score = None, float("inf")
    for _ in range(5 if count <= 64 else 1):
        centers = list(fixed)
        errors = initial_errors.copy()
        for _ in range(slots):
            row = points[rng.choice(len(points), p=errors / errors.sum())]
            centers.append(row)
            errors = np.minimum(errors, distances(points, row[None, :])[:, 0])
        centers = np.asarray(centers)
        for _ in range(32 if count <= 64 else 16 if count <= 256 else 6):
            labels, _ = nearest(points, centers)
            total = np.bincount(labels, minlength=len(centers))
            active = (total > 0) & (np.arange(len(centers)) >= len(fixed))
            for channel in range(3):
                sums = np.bincount(labels, weights=points[:, channel], minlength=len(centers))
                centers[active, channel] = sums[active] / total[active]
        centers = np.rint(centers).astype(np.int32)
        _, errors = nearest(points, centers)
        score = errors.mean()
        if score < best_score:
            best, best_score = centers, score
    palette = list(dict.fromkeys(map(tuple, best[len(NATIVE):].tolist())))
    if len(palette) != count or any(rgb in palette for rgb in NATIVE):
        # Repair any rounded collisions using the worst represented sample points.
        palette = [rgb for rgb in palette if rgb not in NATIVE]
        rounded = np.rint(points).astype(np.int32)
        _, errors = nearest(rounded, np.asarray(NATIVE + palette))
        for index in np.argsort(-errors, kind="stable"):
            rgb = tuple(rounded[index])
            if rgb not in palette and rgb not in NATIVE:
                palette.append(rgb)
                if len(palette) == count:
                    break
    return palette

def generate(output, tier, count, masks, exact_colors):
    capacity = (LIMIT - FIRST) // len(masks)
    custom_count = len(set(exact_colors).difference(NATIVE))
    if count > capacity:
        raise ValueError(f"{tier}: at most {capacity} colors fit with {len(masks)} characters")
    if custom_count > count:
        raise ValueError(f"{tier}: {custom_count} exact colors exceed the {count}-color precision")
    colors = optimize_palette(count, exact_colors)
    output.mkdir(parents=True, exist_ok=True)
    pages = {}
    rows = []
    for index, rgb in enumerate(colors):
        start = FIRST + index * len(masks)
        rows.append(f"texture\t{start:04X}\t{bytes(rgb).hex()}")
        for offset, mask in enumerate(masks.values()):
            point = start + offset
            page, cell = divmod(point, 256)
            if page not in pages:
                pages[page] = Image.new("RGBA", (256, 256))
            glyph = Image.new("RGBA", (CELL, CELL), (*rgb, 255))
            glyph.putalpha(mask)
            pages[page].paste(glyph, ((cell % 16) * CELL, (cell // 16) * CELL))
    table = ("chars\t" + "".join(f"{ord(char):06X}" for char in masks)
             + "\n" + "\n".join(rows) + "\n").encode("ascii")
    digest = hashlib.sha256(table)
    for mask in masks.values():
        digest.update(mask.tobytes())
    pack_id = str(uuid.uuid5(uuid.NAMESPACE_URL, "hexglyph:3:" + digest.hexdigest()))
    manifest = {
        "format_version": 2,
        "header": {"name": f"HexGlyph ({tier})", "description": "Tinted glyphs for Geyser",
                   "uuid": pack_id, "version": [3, 0, 0], "min_engine_version": [1, 20, 0]},
        "modules": [{"type": "resources", "uuid": str(uuid.uuid5(uuid.UUID(pack_id), "resources")),
                     "version": [3, 0, 0]}],
    }
    destination = output / f"hexglyph-{tier}.mcpack"
    temporary = destination.with_suffix(".tmp")
    with zipfile.ZipFile(temporary, "w", zipfile.ZIP_DEFLATED) as pack:
        pack.writestr("manifest.json", json.dumps(manifest))
        pack.writestr("hexglyph.tsv", table)
        for page, image in pages.items():
            png = io.BytesIO()
            image.save(png, "PNG")
            pack.writestr(f"font/glyph_{page:02X}.png", png.getvalue())
    temporary.replace(destination)
    print(f"{destination}: {len(masks)} chars, {len(colors)} texture shades, {len(pages)} sheets")

def parse_rgb(value):
    code = value.removeprefix("#")
    if len(code) != 6 or any(c not in "0123456789abcdefABCDEF" for c in code):
        raise argparse.ArgumentTypeError("expected RRGGBB")
    return tuple(bytes.fromhex(code))

def parse_precision(value):
    value = value.lower()
    if value in PRECISION:
        return value, PRECISION[value]
    if value.isascii() and value.isdecimal() and 0 < int(value) <= LIMIT - FIRST:
        return str(int(value)), int(value)
    raise argparse.ArgumentTypeError("expected low, medium, high, ultra, or a positive color count")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=Path(__file__).resolve().parent / "packs")
    parser.add_argument("--precision", type=parse_precision, action="append",
                        metavar="PRESET_OR_COUNT",
                        help="low (6), medium (25), high (62), ultra (93), or an exact number of texture colors; repeatable")
    parser.add_argument("--font", type=Path, help="TTF/OTF supporting the requested characters")
    parser.add_argument("--chars-file", type=Path, help="UTF-8 file replacing the default ASCII charset")
    parser.add_argument('--exact-color', action='append', type=parse_rgb, default=[],
                        help='Add a precolored texture for this RRGGBB value (repeatable)')
    args = parser.parse_args()
    custom_chars = args.chars_file.read_text(encoding="utf-8-sig") if args.chars_file else None
    font = ImageFont.truetype(str(args.font), 13) if args.font else ImageFont.load_default(size=13)
    try:
        for tier, count in dict(args.precision or PRECISION.items()).items():
            charset = custom_chars if custom_chars is not None else ULTRA_CHARS if tier == "ultra" else ASCII_CHARS
            chars = dict.fromkeys(c for c in charset if c.isprintable() and not c.isspace()
                                  and c != "\u00a7" and not FIRST <= ord(c) < LIMIT)
            if not chars:
                raise ValueError("The character set is empty")
            masks = {char: make_mask(font, char) for char in chars}
            generate(args.out, tier, count, masks, args.exact_color)
    except ValueError as error:
        parser.error(str(error))

if __name__ == "__main__":
    main()


