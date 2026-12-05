"""Chroma-key the green-screen sprites to transparent RGBA PNGs, cropped to content."""
import os
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(ROOT, 'assets')
DST = os.path.join(SRC, 'keyed')
os.makedirs(DST, exist_ok=True)

for f in sorted(os.listdir(SRC)):
    if not f.endswith('.png') or f.startswith('scene'):
        continue
    im = Image.open(os.path.join(SRC, f)).convert('RGB')
    a = np.asarray(im).astype(np.int16)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    dom = g - np.maximum(r, b)          # big on pure green, ~0 elsewhere
    # dom >= 70 -> background (alpha 0); dom <= 25 -> opaque; linear between
    alpha = np.clip((70 - dom) * 255.0 / 45.0, 0, 255).astype(np.uint8)
    out = np.dstack([a.astype(np.uint8), alpha])
    # despill: clamp green channel to max(r,b) on kept pixels
    keep = alpha > 0
    mx = np.maximum(r, b)
    spill = keep & (g > mx)
    out[spill, 1] = mx[spill].astype(np.uint8)
    img = Image.fromarray(out, 'RGBA')
    # crop to content bbox
    ys, xs = np.where(alpha > 12)
    if len(xs) == 0:
        print('EMPTY', f)
        continue
    x0, x1 = max(xs.min() - 4, 0), min(xs.max() + 5, img.width)
    y0, y1 = max(ys.min() - 4, 0), min(ys.max() + 5, img.height)
    img = img.crop((x0, y0, x1, y1))
    img.save(os.path.join(DST, f))
    print(f, '->', img.size)
print('done')