#!/usr/bin/env python3
"""Preview of the v0.6.0 status-bar speed icon, mirroring SpeedService.speedIcon().

Fixed font size: size derived from 3-digit reference "888" fitted into
top 176px of 256x256; unit fixed from "KB/s" into bottom 72px. No arrow.
Boss wants 8 / 55 / 155 all at the same digit height as 3 digits.
Asserts digit heights are equal (within rounding).
"""
from PIL import Image, ImageDraw, ImageFont

FONT = "/usr/share/fonts/truetype/noto/NotoSans-CondensedBold.ttf"
S = 256


def fixed_font(draw, reference, max_w, max_h):
    size = 100
    font = ImageFont.truetype(FONT, size)
    bbox = draw.textbbox((0, 0), reference, font=font)
    scale = min(max_w / (bbox[2] - bbox[0]), max_h / (bbox[3] - bbox[1]))
    return ImageFont.truetype(FONT, int(size * scale)), max(1, int(size * scale * 0.02))


def draw_fixed(draw, text, reference, cx, top, max_w, max_h):
    font, stroke = fixed_font(draw, reference, max_w, max_h)
    ref = draw.textbbox((0, 0), reference, font=font)
    bbox = draw.textbbox((0, 0), text, font=font)
    x = cx - (bbox[2] - bbox[0]) / 2 - bbox[0]
    y = top - ref[1]  # baseline/top from reference: same height always
    draw.text((x, y), text, font=font, fill="white",
              stroke_width=stroke, stroke_fill="white")
    return bbox[3] - bbox[1]  # glyph height of actual text


def icon_new(value, unit):
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    h = draw_fixed(d, value, "888", S / 2, 0, S - 4, 176)
    draw_fixed(d, unit, "KB/s", S / 2, 182, S - 4, 72)
    return img, h


samples = [("8", "KB/s"), ("55", "KB/s"), ("155", "KB/s"), ("2.4", "MB/s")]
heights = {}
for v, u in samples:
    _, heights[v] = icon_new(v, u)
print("digit glyph heights:", heights)
assert max(heights.values()) - min(heights.values()) <= 2, "digit heights differ!"
print("OK: same digit height for 8 / 55 / 155 / 2.4")

STATUS = 72
CELL_W, LABEL_H, BAR_H = 300, 44, 110
W = CELL_W * len(samples)
H = LABEL_H + S + 20 + BAR_H
sheet = Image.new("RGB", (W, H), (18, 18, 22))
d = ImageDraw.Draw(sheet)
label_font = ImageFont.truetype(FONT, 30)

d.text((10, 6), "NEW v0.6.0 fixed size, enlarged (256px)", font=label_font, fill=(140, 255, 170))
for i, (v, u) in enumerate(samples):
    ic, _ = icon_new(v, u)
    sheet.paste(ic, (i * CELL_W + (CELL_W - S) // 2, LABEL_H), ic)

y = LABEL_H + S + 20
d.rectangle([0, y, W, y + BAR_H], fill="black")
d.text((10, y + 8), "status size:", font=label_font, fill=(140, 255, 170))
for i, (v, u) in enumerate(samples):
    ic, _ = icon_new(v, u)
    ic = ic.resize((STATUS, STATUS), Image.LANCZOS)
    sheet.paste(ic, (i * CELL_W + 210, y + (BAR_H - STATUS) // 2), ic)

out = "/home/hatch/workspace/speed-meter/build/manual/status-icon-preview-v0.6.0.png"
sheet.save(out)
print(out, sheet.size)
