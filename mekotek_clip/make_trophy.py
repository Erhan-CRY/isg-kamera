"""Draw a flat cartoon trophy with PIL (no green screen needed)."""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(ROOT, 'assets', 'keyed', 'trophy.png')
os.makedirs(os.path.dirname(OUT), exist_ok=True)

W, H = 460, 560
img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
GOLD = (255, 210, 74, 255)
GOLD_D = (214, 158, 46, 255)
LINE = (90, 60, 10, 255)
CREAM = (255, 246, 214, 255)
BROWN = (110, 74, 40, 255)

# handles (arcs)
d.arc([30, 120, 170, 300], start=90, end=270, fill=LINE, width=26)
d.arc([290, 120, 430, 300], start=270, end=90, fill=LINE, width=26)
d.arc([42, 132, 158, 288], start=90, end=270, fill=GOLD_D, width=12)
d.arc([302, 132, 418, 288], start=270, end=90, fill=GOLD_D, width=12)

# bowl
d.ellipse([90, 70, 370, 330], fill=GOLD, outline=LINE, width=10)
d.ellipse([110, 90, 350, 200], fill=GOLD_D, outline=LINE, width=6)
d.ellipse([120, 96, 340, 180], fill=CREAM, outline=LINE, width=4)

# stem
d.polygon([(205, 320), (255, 320), (245, 400), (215, 400)], fill=GOLD, outline=LINE)
d.line([(205, 320), (215, 400)], fill=LINE, width=10)
d.line([(255, 320), (245, 400)], fill=LINE, width=10)

# base
d.rounded_rectangle([130, 395, 330, 460], radius=14, fill=BROWN, outline=LINE, width=10)
d.rounded_rectangle([150, 460, 310, 505], radius=10, fill=(80, 52, 28, 255), outline=LINE, width=10)
d.rounded_rectangle([175, 415, 285, 450], radius=8, fill=GOLD, outline=LINE, width=6)

# star on the bowl
import math
cx, cy, R, r = 230, 210, 62, 26
pts = []
for i in range(10):
    ang = -math.pi / 2 + i * math.pi / 5
    rad = R if i % 2 == 0 else r
    pts.append((cx + rad * math.cos(ang), cy + rad * math.sin(ang)))
d.polygon(pts, fill=CREAM, outline=LINE, width=6)

img.save(OUT)
print('trophy ->', OUT, img.size)