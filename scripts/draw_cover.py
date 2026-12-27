"""Draw DYQuiet's launcher / LSPosed cover from scratch (no external art assets).

Run with Pillow + NumPy available. All coordinates below use a 1024 px design grid.
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
S = 2  # supersampling
N = 1024 * S
PALETTE = {
    "bg_top": (228, 237, 233),
    "bg_bottom": (199, 218, 213),
    "halo": (248, 242, 232, 175),
    "charcoal_top": (66, 79, 88),
    "charcoal_bottom": (45, 56, 65),
    "cream": (247, 241, 230),
    "teal": (119, 166, 163),
    "rose": (199, 141, 136),
    "blush": (219, 155, 148),
    "red_top": (218, 143, 134),
    "red_bottom": (198, 116, 109),
    "sky": (232, 238, 234),
}


def px(values):
    return tuple(int(round(v * S)) for v in values)


def gradient(size, top, bottom):
    w, h = size
    start = np.array(top[:3], dtype=np.float32)
    end = np.array(bottom[:3], dtype=np.float32)
    t = np.linspace(0.0, 1.0, h, dtype=np.float32)[:, None, None]
    rgb = np.rint(start[None, None, :] * (1.0 - t) + end[None, None, :] * t).astype(np.uint8)
    rgb = np.repeat(rgb, w, axis=1)
    alpha = np.full((h, w, 1), 255, dtype=np.uint8)
    return Image.fromarray(np.concatenate([rgb, alpha], axis=2), "RGBA")


def rounded_mask(size, box, radius):
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).rounded_rectangle(box, radius=radius, fill=255)
    return mask


def paste_gradient(canvas, box, radius, top, bottom, shadow=None):
    x0, y0, x1, y1 = box
    w, h = x1 - x0, y1 - y0
    if shadow is not None:
        layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        ImageDraw.Draw(layer).rounded_rectangle(box, radius=radius, fill=shadow["color"])
        layer = layer.filter(ImageFilter.GaussianBlur(shadow["blur"] * S))
        canvas.alpha_composite(layer, (0, shadow["dy"] * S))
    g = gradient((w, h), top, bottom)
    m = Image.new("L", (w, h), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, w - 1, h - 1), radius=radius, fill=255)
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    layer.paste(g, (x0, y0), m)
    canvas.alpha_composite(layer)


def draw_music_note(canvas, x, y, scale, color, rotate=-9):
    """One soft eighth note; drawn oversized then rotated and downsampled."""
    tile = Image.new("RGBA", px((220, 240)), (0, 0, 0, 0))
    d = ImageDraw.Draw(tile)
    def pts(poly):
        return [px((p[0] * scale, p[1] * scale)) for p in poly]
    # Rounded head + stem + one lazy flag.
    d.ellipse(px((42 * scale, 160 * scale, 128 * scale, 216 * scale)), fill=color)
    d.rounded_rectangle(px((110 * scale, 38 * scale, 128 * scale, 188 * scale)),
                        radius=int(9 * scale * S), fill=color)
    d.polygon(pts([(126, 38), (196, 70), (206, 101), (184, 127), (126, 95)]), fill=color)
    tile = tile.rotate(rotate, resample=Image.Resampling.BICUBIC)
    canvas.alpha_composite(tile, px((x - 110, y - 120)))


def render():
    # Opaque rounded tile; corners stay transparent for launcher / LSPosed masks.
    bg = gradient((N, N), PALETTE["bg_top"], PALETTE["bg_bottom"])
    bg_mask = rounded_mask((N, N), px((0, 0, 1024, 1024)), 224 * S)
    canvas = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    canvas.paste(bg, (0, 0), bg_mask)

    # Warm halo lifts the mascot off the muted celadon background.
    halo_mask = Image.new("L", (N, N), 0)
    ImageDraw.Draw(halo_mask).ellipse(px((142, 94, 882, 834)), fill=255)
    halo_mask = halo_mask.filter(ImageFilter.GaussianBlur(8 * S))
    halo_mask = Image.composite(halo_mask, Image.new("L", (N, N), 0), bg_mask)
    halo_mask = halo_mask.point(lambda a: a * PALETTE["halo"][3] // 255)
    halo = Image.new("RGBA", (N, N), (*PALETTE["halo"][:3], 0))
    halo.putalpha(halo_mask)
    canvas.alpha_composite(halo)

    # Decorative "sleep dust" kept low-contrast.
    deco = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    dd = ImageDraw.Draw(deco)
    dd.ellipse(px((160, 242, 180, 262)), fill=(124, 157, 156, 125))
    dd.ellipse(px((183, 199, 191, 207)), fill=(124, 157, 156, 110))
    dd.ellipse(px((846, 730, 858, 742)), fill=(124, 157, 156, 112))
    dd.ellipse(px((178, 724, 194, 740)), fill=(188, 144, 139, 130))
    canvas.alpha_composite(deco)

    # Main character: a rounded dark little "screen", softer than pure black.
    body_box = px((222, 212, 802, 774))
    paste_gradient(
        canvas, body_box, 155 * S,
        PALETTE["charcoal_top"], PALETTE["charcoal_bottom"],
        shadow={"color": (62, 85, 83, 88), "blur": 24, "dy": 28},
    )

    # Little muted music notes tucked against the lower-left corner: a teal note
    # with a softer rose echo, echoing Douyin's dual-colour music-note motif
    # without copying its artwork.
    draw_music_note(canvas, 178, 706, 0.91, (*PALETTE["rose"], 115), rotate=-6)
    draw_music_note(canvas, 166, 690, 0.94, (*PALETTE["teal"], 248), rotate=-8)

    d = ImageDraw.Draw(canvas)
    # Barely-there screen highlight along the top rim.
    rim = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rim)
    rd.arc(px((242, 232, 782, 754)), start=202, end=338, fill=(187, 208, 205, 55), width=5 * S)
    canvas.alpha_composite(rim)

    # Closed, content little eyes. Arc angles are clockwise in Pillow.
    stroke = 24 * S
    d.arc(px((334, 416, 458, 548)), start=16, end=164, fill=PALETTE["cream"], width=stroke)
    d.arc(px((566, 416, 690, 548)), start=16, end=164, fill=PALETTE["cream"], width=stroke)
    # Round off the arc ends so the eyes feel drawn with a soft marker.
    for cx, cy in [(346, 486), (446, 486), (578, 486), (678, 486)]:
        r = stroke / 2
        d.ellipse((cx * S - r, cy * S - r, cx * S + r, cy * S + r), fill=PALETTE["cream"])

    # Dusty rose cheeks and a sleepy little mouth.
    cheeks = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    cd = ImageDraw.Draw(cheeks)
    cd.ellipse(px((310, 550, 398, 604)), fill=(*PALETTE["blush"], 210))
    cd.ellipse(px((626, 550, 714, 604)), fill=(*PALETTE["blush"], 210))
    cheeks = cheeks.filter(ImageFilter.GaussianBlur(4 * S))
    canvas.alpha_composite(cheeks)
    d.ellipse(px((492, 568, 532, 600)), fill=(230, 213, 198, 230))

    # Notification dot, made into a quiet badge: a tiny pause inside dusty coral.
    dot = (680, 218, 842, 380)
    paste_gradient(
        canvas, px(dot), 81 * S,
        PALETTE["red_top"], PALETTE["red_bottom"],
        shadow={"color": (91, 76, 70, 74), "blur": 13, "dy": 10},
    )
    ring = ImageDraw.Draw(canvas)
    # Background-coloured separation ring gives the badge a crisp sticker edge.
    ring.ellipse(px((666, 204, 856, 394)), outline=(224, 229, 221, 255), width=13 * S)
    paste_gradient(canvas, px(dot), 81 * S, PALETTE["red_top"], PALETTE["red_bottom"])
    rd = ImageDraw.Draw(canvas)
    # Pause / stillness glyph in warm cream.
    rd.rounded_rectangle(px((732, 262, 750, 326)), radius=9 * S, fill=PALETTE["cream"])
    rd.rounded_rectangle(px((774, 262, 792, 326)), radius=9 * S, fill=PALETTE["cream"])

    # Clip everything to the rounded tile, then downsample.
    clipped = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    clipped.paste(canvas, (0, 0), bg_mask)
    return clipped.resize((1024, 1024), Image.Resampling.LANCZOS)


def main():
    cover = render()
    docs = ROOT / "docs"
    docs.mkdir(exist_ok=True)
    cover.save(docs / "cover.png", optimize=True)
    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    res = ROOT / "app" / "src" / "main" / "res"
    for name, side in densities.items():
        folder = res / f"mipmap-{name}"
        folder.mkdir(parents=True, exist_ok=True)
        cover.resize((side, side), Image.Resampling.LANCZOS).save(folder / "ic_launcher.png", optimize=True)
    print("cover written:", docs / "cover.png")


if __name__ == "__main__":
    main()
