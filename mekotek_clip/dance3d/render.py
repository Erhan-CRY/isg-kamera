#!/usr/bin/env python3
"""MEKOTEK fuar sahnesi - 9:16 dance clip renderer.

Beat-synced "hilarious over-the-top dance" for every MEKOTEK character on a
glossy 3D trade-fair stage.  Frames are synthesised with numpy + PIL and piped
straight into ffmpeg (x264).

  python3 render.py --stills 6,20,50,90,160,202     # QA stills
  python3 render.py --video  out.mp4                # full render
"""
import os, sys, math, json, subprocess, argparse
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "assets")
KEYED = os.path.join(ASSETS, "keyed")
BUILD = os.path.join(HERE, "build")
os.makedirs(BUILD, exist_ok=True)

W, H = 1080, 1920
FPS = 30
BPM = 136.0
BEAT = 60.0 / BPM
BAR = 4 * BEAT
SLOT = 8 * BEAT
DUR = 204.40

FONT_DIR = "/usr/local/lib/python3.11/dist-packages/matplotlib/mpl-data/fonts/ttf"
F_BOLD = os.path.join(FONT_DIR, "DejaVuSans-Bold.ttf")
F_REG = os.path.join(FONT_DIR, "DejaVuSans.ttf")

# ---------------------------------------------------------------- characters
# key -> (display name, role, sprite, accent colour)
CHARS = [
    ("fatma",  "FATMA",  "SATINALMA",        "Fatma_Satinalma.jpeg",          (255, 92, 122)),
    ("yasemin","YASEMİN","MUHASEBE",         "Yasemin_Muhasebe.jpeg",         (255, 170, 60)),
    ("dilek",  "DİLEK",  "MUHASEBE MÜDÜRÜ",  "Dilek_MuhasebeMuduru.jpeg",     (60, 220, 200)),
    ("mustafa","MUSTAFA","PAZARLAMA",        "Mustafa_Pazarlama.jpeg",        (120, 170, 255)),
    ("osman",  "OSMAN",  "PAZARLAMA",        "Osman_Pazarlama.jpeg",          (190, 130, 255)),
    ("fatih",  "FATİH",  "PAZARLAMA",        "Fatih_Pazarlama.jpeg",          (90, 255, 150)),
    ("harun",  "HARUN",  "PAZARLAMA",        "Harun_Pazarlama.jpeg",          (255, 215, 70)),
    ("tarik",  "TARIK",  "PAZARLAMA",        "Tarik_Pazarlama.jpeg",          (255, 130, 220)),
    ("mesut",  "MESUT",  "PAZARLAMA",        "Mesut_Pazarlama.jpeg",          (80, 210, 255)),
    ("sefik",  "ŞEFİK",  "FABRİKA MÜDÜRÜ",   "Sefik_FabrikaMuduru.jpeg",      (255, 150, 90)),
    ("necati", "NECATİ", "GENEL MÜDÜR",      "Necati_GenelMudur.jpeg",        (120, 200, 255)),
    ("yang",   "YANG",   "BIG BOSS",         "Yang_BigBoss.jpeg",             (255, 105, 160)),
    ("ali",    "ALİ",    "MONTAJ USTASI",    "Ali_MontajUstasi_Zurna.png",    (255, 220, 90)),
]
IDX = {c[0]: i for i, c in enumerate(CHARS)}

# extra poses used as beat-by-beat animation frames
POSES = {
    "necati": ["Necati_GenelMudur.jpeg", "Necati_Dans1.jpeg", "Necati_Dans2.jpeg", "Necati_Dans3.jpeg"],
    "yang":   ["Yang_BigBoss.jpeg", "Yang_KalpIsareti.jpeg"],
}


FEET_Y = 1655          # stage deck line the characters stand on
FOOT = 134             # metres of floor before the deck edge (px)


def ease_out(x):
    x = min(1.0, max(0.0, x))
    return 1 - (1 - x) ** 3


def smoothstep(a, b, x):
    if b == a:
        return 1.0 if x >= b else 0.0
    t = min(1.0, max(0.0, (x - a) / (b - a)))
    return t * t * (3 - 2 * t)


# ---------------------------------------------------------------- assets
_cache = {}


def keyed(name, tall=None):
    """Load a keyed RGBA sprite, cropped to its content bbox."""
    key = (name, tall)
    if key in _cache:
        return _cache[key]
    p = os.path.join(KEYED, os.path.splitext(name)[0] + ".png")
    im = Image.open(p).convert("RGBA")
    a = np.array(im)
    ys, xs = np.where(a[:, :, 3] > 40)
    im = im.crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
    if tall:
        r = tall / im.height
        im = im.resize((max(1, int(im.width * r)), tall), Image.LANCZOS)
    _cache[key] = im
    return im


def font(size, bold=True):
    return ImageFont.truetype(F_BOLD if bold else F_REG, size)


LOGO = None


def logo_rgba():
    """MEKOTEK logo with its black background keyed out."""
    global LOGO
    if LOGO is None:
        im = Image.open(os.path.join(ASSETS, "logo.jpg")).convert("RGB")
        a = np.array(im).astype(np.float32)
        lum = a.max(axis=2)
        # dark background -> transparent, but keep the warm logo pixels readable
        alpha = np.clip((lum - 26) / 40.0, 0, 1)
        # smooth the mask a touch so no hard box edge shows
        m = Image.fromarray((alpha * 255).astype(np.uint8), "L").filter(ImageFilter.GaussianBlur(1.6))
        alpha = np.array(m, np.float32) / 255.0
        rgba = np.dstack([a, alpha * 255]).astype(np.uint8)
        LOGO = Image.fromarray(rgba, "RGBA")
    return LOGO


# ---------------------------------------------------------------- stage base
def radial_glow(w, h, radius, colour, power=2.0):
    yy, xx = np.mgrid[0:h, 0:w]
    d = np.sqrt((xx - w / 2) ** 2 + (yy - h / 2) ** 2) / radius
    g = np.clip(1 - d, 0, 1) ** power
    out = np.zeros((h, w, 3), np.float32)
    for i in range(3):
        out[:, :, i] = g * colour[i]
    return out


def build_stage():
    base = np.zeros((H, W, 3), np.float32)

    # --- ambient gradient (deep blue -> violet -> near black)
    for y in range(H):
        f = y / (H - 1)
        if f < 0.62:
            k = f / 0.62
            c = np.array([9, 12, 34]) * (1 - k) + np.array([44, 16, 74]) * k
        else:
            k = (f - 0.62) / 0.38
            c = np.array([44, 16, 74]) * (1 - k) + np.array([8, 6, 16]) * k
        base[y, :, :] = c

    # --- LED wall panel
    panel = (48, 96, W - 48, 1040)
    img = Image.fromarray(base.astype(np.uint8), "RGB")
    d = ImageDraw.Draw(img, "RGBA")
    # bezel
    d.rounded_rectangle(panel, radius=26, fill=(6, 6, 16, 255),
                        outline=(70, 70, 110, 255), width=4)
    # inner LED surface
    inner = (panel[0] + 14, panel[1] + 14, panel[2] - 14, panel[3] - 14)
    led = np.zeros((inner[3] - inner[1], inner[2] - inner[0], 3), np.float32)
    hh, ww = led.shape[:2]
    for y in range(hh):
        f = y / max(1, hh - 1)
        led[y, :, :] = np.array([18, 10, 44]) * (1 - f) + np.array([46, 12, 62]) * f
    # LED dot grid
    yy, xx = np.mgrid[0:hh, 0:ww]
    dots = (((xx % 10) < 2) & ((yy % 10) < 2)).astype(np.float32)
    led += dots[:, :, None] * 16
    # soft inner vignette
    vig = radial_glow(ww, hh, max(ww, hh) * 0.62, (1, 1, 1), 2.6)
    led *= 0.55 + 0.55 * vig[:, :, 0:1]
    img.paste(Image.fromarray(np.clip(led, 0, 255).astype(np.uint8), "RGB"), inner[:2])

    # --- logo + headline on the wall
    lg = logo_rgba()
    lw = 760
    lg2 = lg.resize((lw, int(lg.height * lw / lg.width)), Image.LANCZOS)
    img.paste(lg2, ((W - lg2.width) // 2, 232), lg2)
    d = ImageDraw.Draw(img, "RGBA")
    d.line([(W // 2 - 300, 424), (W // 2 + 300, 424)], fill=(200, 150, 60, 150), width=2)
    f_head = font(46)
    txt = "F U A R   S A H N E S İ"
    tw = d.textlength(txt, font=f_head)
    d.text(((W - tw) / 2, 448), txt, font=f_head, fill=(255, 200, 90, 235))
    f_sub = font(30, False)
    txt2 = "www.mekoteklazer.com  ·  0533 713 34 44"
    tw2 = d.textlength(txt2, font=f_sub)
    d.text(((W - tw2) / 2, 520), txt2, font=f_sub, fill=(210, 210, 235, 190))

    # --- side light columns
    for x0, x1 in ((0, 46), (W - 46, W)):
        col = np.zeros((1040 - 400, 46, 3), np.float32)
        col[:, :, 0] = 30
        col[:, :, 1] = 60
        col[:, :, 2] = 120
        img.paste(Image.fromarray(col.astype(np.uint8), "RGB"), (x0, 400))

    base = np.array(img, np.float32)

    # --- truss + fixtures
    img = Image.fromarray(base.astype(np.uint8), "RGB")
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle((0, 0, W, 92), fill=(10, 10, 20, 255))
    ty = 54
    d.line([(0, ty), (W, ty)], fill=(64, 68, 88, 255), width=9)
    d.line([(0, ty + 12), (W, ty + 12)], fill=(46, 50, 66, 255), width=4)
    for x in range(24, W, 68):
        d.line([(x, ty - 10), (x + 34, ty + 20)], fill=(52, 56, 74, 255), width=3)
        d.line([(x + 34, ty - 10), (x, ty + 20)], fill=(52, 56, 74, 255), width=3)
    FIX_X = [120, 320, 540, 760, 960]
    for fx in FIX_X:
        d.rectangle((fx - 17, ty + 8, fx + 17, ty + 40), fill=(24, 24, 32, 255),
                    outline=(90, 90, 110, 255), width=2)
        d.ellipse((fx - 13, ty + 34, fx + 13, ty + 52), fill=(18, 18, 26, 255),
                  outline=(120, 120, 150, 255), width=2)
    base = np.array(img, np.float32)

    # --- stage deck (glossy, perspective)
    deck = np.zeros((H - 1040, W, 3), np.float32)
    dh = deck.shape[0]
    for y in range(dh):
        f = y / max(1, dh - 1)
        deck[y, :, :] = np.array([16, 14, 30]) * (1 - f) + np.array([7, 6, 14]) * f
    yy = np.arange(dh)[:, None]
    # perspective floor lines
    for k in range(1, 11):
        z = (k / 10.0) ** 2.2
        yv = int(z * dh)
        band = np.exp(-((yy - yv) ** 2) / 90.0)
        deck += band[:, :, None] * np.array([26, 30, 46], np.float32)
    # centre reflection sheen
    xs = np.arange(W)[None, :]
    sheen = np.exp(-((xs - W / 2) ** 2) / (2 * 260.0 ** 2)) * np.exp(-yy / 420.0)
    deck += sheen[:, :, None] * np.array([40, 38, 60], np.float32)
    base[1040:, :, :] = deck

    # --- deck front edge + lower third band
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle((0, 1036, W, 1046), fill=(120, 130, 190, 120))
    d.rectangle((0, 1660, W, 1860), fill=(4, 4, 10, 150))
    d.line([(0, 1660), (W, 1660)], fill=(90, 90, 140, 90), width=2)
    base = np.array(img, np.float32)
    return base


STAGE = None
BEAM_MASK = None


def stage():
    global STAGE
    if STAGE is None:
        STAGE = build_stage()
    return STAGE


# ---------------------------------------------------------------- animation
def warp_noodle(rgba, amp, phase, freq=1.7, rows_bias=1.5):
    """Horizontal per-row displacement: jelly / noodle-like wobble."""
    if amp < 0.3:
        return rgba
    h, w = rgba.shape[:2]
    y = np.arange(h, dtype=np.float32)
    taper = ((h - 1 - y) / max(1, h - 1)) ** rows_bias
    shift = amp * taper * np.sin(2 * math.pi * (freq * y / h) - phase)
    xs = np.arange(w)[None, :]
    src = np.clip((xs - shift[:, None]).astype(np.int32), 0, w - 1)
    out = np.take_along_axis(rgba, src[:, :, None].repeat(4, axis=2), axis=1)
    edge = (xs - shift[:, None] < 0) | (xs - shift[:, None] > w - 1)
    out[:, :, 3] = np.where(edge, 0, out[:, :, 3])
    return out


def sprite_frame(char, t, height, mode="dance", pose_i=0, ghost=1.0):
    """Return an RGBA np.array of the character animated for time t."""
    poses = POSES.get(char[0])
    name = char[3]
    if poses:
        # cycle provided poses on the beat for real "frames" of animation
        beat_i = int(t / BEAT) if mode == "dance" else int(t / (2 * BEAT))
        name = poses[beat_i % len(poses)]
    im = keyed(name, height)

    ph = 2 * math.pi * t / BEAT
    if mode == "slow":
        ph *= 0.55

    amp_b = 1.0 if mode == "dance" else 0.55
    bounce = -46 * amp_b * abs(math.sin(ph * 0.5))
    sway = 30 * amp_b * math.sin(ph * 0.5 + 0.7)
    lean = 7.5 * amp_b * math.sin(ph * 0.5 + 1.9)
    squash = 1.0 + 0.055 * math.cos(ph)
    jelly = (9 + 6 * abs(math.sin(ph * 0.5))) * amp_b

    # clumsy little hops: quick x-jitter every other beat
    sway += 9 * amp_b * math.sin(2 * math.pi * t / 0.29)

    w = max(1, int(im.width / squash))
    hh = max(1, int(im.height * squash))
    im = im.resize((w, hh), Image.BILINEAR)
    if abs(lean) > 0.4:
        im = im.rotate(lean, resample=Image.BICUBIC, expand=True)

    a = np.array(im)
    a = warp_noodle(a, jelly, ph * 1.6)
    return a, bounce, sway


def paste_rgba(base, arr, cx, feet_y):
    """Alpha-composite RGBA array so its bottom edge sits on feet_y."""
    h, w = arr.shape[:2]
    x0 = int(cx - w / 2)
    y0 = int(feet_y - h)
    x1, y1 = x0 + w, y0 + h
    sx0, sy0 = max(0, -x0), max(0, -y0)
    sx1, sy1 = w - max(0, x1 - W), h - max(0, y1 - H)
    if sx1 <= sx0 or sy1 <= sy0:
        return
    x0, y0 = max(0, x0), max(0, y0)
    x1, y1 = x0 + (sx1 - sx0), y0 + (sy1 - sy0)
    sub = arr[sy0:sy1, sx0:sx1].astype(np.float32)
    al = (sub[:, :, 3:4] / 255.0)
    base[y0:y1, x0:x1] = base[y0:y1, x0:x1] * (1 - al) + sub[:, :, :3] * al


def paste_reflection(base, arr, cx, feet_y, strength=0.30):
    """Glossy-floor mirror reflection under the character."""
    h, w = arr.shape[:2]
    ref = arr[::-1].copy()
    fade = np.linspace(1.0, 0.0, h, dtype=np.float32)[:, None, None]
    ref[:, :, 3] = (ref[:, :, 3] * fade[:, :, 0] * strength).astype(np.uint8)
    ref = Image.fromarray(ref, "RGBA")
    ref = ref.resize((max(1, int(w * 0.86)), max(1, int(h * 0.42))), Image.BILINEAR)
    r = np.array(ref)
    h2, w2 = r.shape[:2]
    x0 = int(cx - w2 / 2)
    y0 = int(feet_y)
    sx0, sy0 = max(0, -x0), 0
    sx1 = w2 - max(0, x0 + w2 - W)
    sy1 = h2 - max(0, y0 + h2 - H)
    if sx1 <= sx0 or sy1 <= sy0:
        return
    x0, y0 = max(0, x0), max(0, y0)
    x1, y1 = x0 + (sx1 - sx0), y0 + (sy1 - sy0)
    sub = r[sy0:sy1, sx0:sx1].astype(np.float32)
    al = (sub[:, :, 3:4] / 255.0)
    base[y0:y1, x0:x1] = base[y0:y1, x0:x1] * (1 - al) + sub[:, :, :3] * al


# ---------------------------------------------------------------- lights
def add_beams(img, t, colour, intensity=1.0):
    """Moving-head beams from the truss."""
    ov = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(ov)
    fx = [120, 320, 540, 760, 960]
    for i, x in enumerate(fx):
        ang = math.radians(48 * math.sin(2 * math.pi * t / 7.0 + i * 1.1))
        L = 1500
        bx = x + math.sin(ang) * L
        by = 70 + math.cos(ang) * L
        spread = 150
        c = tuple(int(min(255, v)) for v in colour)
        for k, al in ((1.0, 26), (0.62, 30), (0.3, 40)):
            d.polygon([(x - 12 * k, 70), (x + 12 * k, 70),
                       (bx + spread * k, by), (bx - spread * k, by)],
                      fill=c + (int(al * intensity),))
    img.alpha_composite(ov)


def add_glow(base, cx, cy, radius, colour, strength=1.0):
    h = min(H, cy + radius) - max(0, cy - radius)
    w = min(W, cx + radius) - max(0, cx - radius)
    if h <= 0 or w <= 0:
        return
    yy, xx = np.mgrid[0:h, 0:w]
    yy = yy + max(0, cy - radius) - cy
    xx = xx + max(0, cx - radius) - cx
    dd = np.sqrt(xx ** 2 + yy ** 2) / radius
    g = np.clip(1 - dd, 0, 1) ** 2.2 * strength
    y0, x0 = max(0, cy - radius), max(0, cx - radius)
    reg = base[y0:y0 + h, x0:x0 + w]
    for i in range(3):
        reg[:, :, i] += g * colour[i] * 0.55


CONF = None


def confetti(base, t, colour_a, colour_b, density=90):
    global CONF
    if CONF is None:
        rng = np.random.default_rng(7)
        CONF = [(rng.uniform(0, W), rng.uniform(0, H), rng.uniform(40, 190),
                 rng.uniform(0, 6.28), rng.choice([colour_a, colour_b, (255, 255, 255)]),
                 rng.uniform(4, 11)) for _ in range(180)]
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")
    d = ImageDraw.Draw(img, "RGBA")
    for (x0, y0, spd, ph, col, sz) in CONF[:density]:
        y = (y0 + spd * t) % (H + 80) - 40
        x = x0 + 34 * math.sin(t * 1.7 + ph)
        d.rectangle((x, y, x + sz, y + sz * 1.7), fill=tuple(col) + (210,))
    return np.array(img, np.float32)


# ---------------------------------------------------------------- overlays
def draw_text_block(base, name, role, colour, alpha=1.0, sub=None):
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")
    d = ImageDraw.Draw(img, "RGBA")
    f_name = font(88)
    f_role = font(40)
    # name with coloured offset shadow
    tw = d.textlength(name, font=f_name)
    x = (W - tw) / 2
    for dx, dy in ((4, 5), (3, 4)):
        d.text((x + dx, 1702 + dy), name, font=f_name, fill=(0, 0, 0, 170))
    d.text((x, 1702), name, font=f_name, fill=(255, 255, 255, 255))

    # role pill
    rw = d.textlength(role, font=f_role)
    pad = 26
    bx0 = (W - rw) / 2 - pad
    bx1 = (W + rw) / 2 + pad
    d.rounded_rectangle((bx0, 1800, bx1, 1854), radius=28,
                        fill=tuple(colour) + (235,))
    d.text(((W - rw) / 2, 1808), role, font=f_role, fill=(12, 10, 20, 255))

    # footer
    f_foot = font(26, False)
    foot = "MEKOTEK FUAR SAHNESİ  ·  www.mekoteklazer.com  ·  0533 713 34 44"
    fw = d.textlength(foot, font=f_foot)
    d.text(((W - fw) / 2, 1874), foot, font=f_foot, fill=(190, 195, 220, 215))
    return np.array(img, np.float32)


def draw_top_tag(base, slot_no, total, colour):
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")
    d = ImageDraw.Draw(img, "RGBA")
    f = font(28)
    txt = f"MEKOTEK  ·  SAHNE {slot_no:02d}/{total:02d}"
    tw = d.textlength(txt, font=f)
    d.rounded_rectangle(((W - tw) / 2 - 22, 118, (W + tw) / 2 + 22, 176),
                        radius=28, fill=(8, 8, 18, 175), outline=tuple(colour) + (220,), width=3)
    d.text(((W - tw) / 2, 133), txt, font=f, fill=(255, 255, 255, 240))
    return np.array(img, np.float32)


# ---------------------------------------------------------------- timeline
def build_timeline():
    """[(t0, t1, kind, char_index_or_None, mode)] - everything on the 136 BPM grid."""
    B0 = 1.06

    def bt(n):
        return B0 + n * BEAT

    tl = []
    order = list(range(len(CHARS)))

    def solos(start_beat, chars, beats, mode="dance"):
        tt = start_beat
        for c in chars:
            tl.append((bt(tt), bt(tt + beats), "solo", c, mode))
            tt += beats
        return tt

    # chorus 1 - first eight, 8 beats each
    solo_end = solos(0, order[:8], 8)
    tl.append((bt(solo_end), bt(66), "stage", None, None))

    # breakdown 1 - the remaining five, slower and bigger
    solo_end = solos(66, order[8:], 6, "slow")
    tl.append((bt(solo_end), bt(102), "build", None, None))

    # chorus 2 - all thirteen
    solo_end = solos(102, order, 6)
    tl.append((bt(solo_end), bt(198), "group", None, "dance"))

    # breakdown 2 - three spotlights and a countdown
    solo_end = solos(198, [2, 8, 11], 6, "slow")
    tl.append((bt(solo_end), bt(228), "build", None, None))

    # chorus 3 - all thirteen again
    solo_end = solos(228, order, 6)
    tl.append((bt(solo_end), bt(328), "group", None, "mega"))

    # breakdown 3 - line-up then countdown
    tl.append((bt(328), bt(342), "group", None, "slow"))
    tl.append((bt(342), bt(356), "build", None, None))

    # final chorus - maximum chaos
    solo_end = solos(356, order, 6, "mega")
    tl.append((bt(solo_end), bt(452), "group", None, "mega"))
    tl.append((bt(452), DUR, "logo", None, None))
    return tl


TIMELINE = build_timeline()


def active(t):
    for seg in TIMELINE:
        if seg[0] <= t < seg[1]:
            return seg
    return TIMELINE[-1]


# ---------------------------------------------------------------- frame
def render(t):
    base = stage().copy()
    seg = active(t)
    t0, t1, kind, ci, mode = seg
    dt = t - t0

    # ---- lighting palette for this moment
    if kind in ("solo", "group") and ci is not None:
        colour = CHARS[ci][4]
    elif kind == "logo":
        colour = (255, 200, 90)
    else:
        colour = (120, 140, 255)

    # ---- beat pulse
    beat_ph = ((t - 1.06) % BEAT) / BEAT
    pulse = math.exp(-beat_ph * 5.5)

    # LED wall breathing
    led_y0, led_y1 = 110, 1150
    mul = 0.92 + 0.14 * pulse
    base[led_y0:led_y1] *= mul
    add_glow(base, W // 2, 560, 620, colour, 0.16 + 0.16 * pulse)

    # ---- lights layer
    img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB").convert("RGBA")
    add_beams(img, t, colour, 0.85 + 0.5 * pulse)
    base = np.array(img.convert("RGB"), np.float32)
    # beams are drawn with alpha over; re-add punch
    add_glow(base, W // 2, 1180, 520, colour, 0.20)

    if kind == "solo":
        char = CHARS[ci]
        height = 1218
        arr, bounce, sway = sprite_frame(char, t, height, mode)
        entry = smoothstep(0.0, 0.32, dt)
        # drop in from above with an elastic squash
        drop = (1 - ease_out(min(1.0, dt / 0.34)))
        y_extra = -260 * drop
        cx = W / 2 + sway + 34 * math.sin(dt * 0.9)
        feet = FEET_Y + y_extra + bounce
        add_glow(base, int(cx), int(feet - height * 0.55), 430, colour, 0.26)
        paste_reflection(base, arr, cx, feet)
        paste_rgba(base, arr, cx, feet)
        base = draw_text_block(base, char[1], char[2], colour)
        base = draw_top_tag(base, ci + 1, len(CHARS), colour)
        if mode == "mega":
            base = confetti(base, t, colour, (255, 255, 255), 70)

    elif kind == "group":
        # everybody on stage, two rows, staggered bounce
        for i, char in enumerate(CHARS):
            row = 0 if i < 7 else 1
            col = i % 7
            if row == 0:                       # back row: staggered into the gaps
                cx = 152 + col * 132
                feet = FEET_Y - 92
                hgt = 418
            else:                              # front row: bigger, on the deck lip
                cx = 100 + col * 146
                feet = FEET_Y
                hgt = 462
            arr, bounce, sway = sprite_frame(char, t + i * 0.09, hgt, "slow" if mode == "slow" else "dance")
            paste_reflection(base, arr, cx + sway * 0.3, feet, 0.16)
            paste_rgba(base, arr, cx + sway * 0.3, feet + bounce * 0.3)
        base = draw_text_block(base, "MEKOTEK EKİBİ", "SAHNEDE  ·  13 KİŞİ", (255, 200, 90))

    elif kind == "build":
        # strobe countdown: 3 / 2 / 1
        n = 3 - int((t1 - t) / ((t1 - t0) / 3))
        n = max(1, min(3, n))
        f = font(340)
        img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")
        d = ImageDraw.Draw(img, "RGBA")
        tw = d.textlength(str(n), font=f)
        sc = 1.0 + 0.12 * pulse
        d.text(((W - tw) / 2, 760), str(n), font=f,
               fill=(255, 255, 255, 235), stroke_width=10, stroke_fill=tuple(colour) + (255,))
        f2 = font(54)
        msg = "HERKES HAZIR MI?"
        tw2 = d.textlength(msg, font=f2)
        d.text(((W - tw2) / 2, 1200), msg, font=f2, fill=(255, 235, 140, 245))
        base = np.array(img, np.float32)
        base = confetti(base, t, colour, (255, 255, 255), 120)

    elif kind == "stage":
        base = confetti(base, t, colour, (255, 255, 255), 60)
        img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")
        d = ImageDraw.Draw(img, "RGBA")
        f = font(74)
        msg = "MEKOTEK FUAR SAHNESİ"
        tw = d.textlength(msg, font=f)
        d.text(((W - tw) / 2, 1300), msg, font=f, fill=(255, 255, 255, 230),
               stroke_width=4, stroke_fill=(0, 0, 0, 200))
        base = np.array(img, np.float32)

    elif kind == "logo":
        k = smoothstep(t0, t0 + 0.8, t)
        base = base * (1 - k) + np.array([6, 5, 12], np.float32) * k
        lg = logo_rgba()
        lw = int(860 * (0.9 + 0.1 * k))
        lg2 = lg.resize((lw, int(lg.height * lw / lg.width)), Image.LANCZOS)
        a = np.array(lg2).astype(np.float32)
        al = (a[:, :, 3:4] / 255.0) * k
        y0 = 780
        x0 = (W - lw) // 2
        reg = base[y0:y0 + a.shape[0], x0:x0 + a.shape[1]]
        reg[:] = reg * (1 - al) + a[:, :, :3] * al
        img = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8), "RGB")
        d = ImageDraw.Draw(img, "RGBA")
        f = font(46)
        msg = "SATISFACTION  ·  MEKOTEK FUAR 2026"
        tw = d.textlength(msg, font=f)
        d.text(((W - tw) / 2, 1010), msg, font=f, fill=(255, 220, 130, int(255 * k)))
        f2 = font(34, False)
        msg2 = "www.mekoteklazer.com  ·  0533 713 34 44"
        tw2 = d.textlength(msg2, font=f2)
        d.text(((W - tw2) / 2, 1080), msg2, font=f2, fill=(200, 205, 230, int(220 * k)))
        base = np.array(img, np.float32)

    # ---- global effects: slot-change flash + vignette + fade in/out
    if kind in ("solo", "group"):
        flash = math.exp(-dt * 11) * 0.55
        if flash > 0.01:
            base = base * (1 - flash) + 255 * flash * 0.85

    # vignette
    global VIG
    if VIG is None:
        yy, xx = np.mgrid[0:H, 0:W]
        d2 = np.sqrt(((xx - W / 2) / (W * 0.62)) ** 2 + ((yy - H / 2) / (H * 0.62)) ** 2)
        VIG = np.clip(1.06 - 0.5 * np.clip(d2 - 0.35, 0, 2) ** 1.5, 0.45, 1.0).astype(np.float32)
    base *= VIG[:, :, None]

    # fade in / out
    if t < 0.9:
        base *= smoothstep(0.0, 0.9, t)
    if t > DUR - 1.6:
        base *= 1 - smoothstep(DUR - 1.6, DUR - 0.1, t)

    return np.clip(base, 0, 255).astype(np.uint8)


VIG = None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--stills", default=None)
    ap.add_argument("--video", default=None)
    ap.add_argument("--start", type=float, default=0.0)
    ap.add_argument("--end", type=float, default=None)
    a = ap.parse_args()

    if a.stills:
        os.makedirs(os.path.join(BUILD, "stills"), exist_ok=True)
        for s in a.stills.split(","):
            t = float(s)
            img = render(t)
            p = os.path.join(BUILD, "stills", f"t{t:06.1f}.png")
            Image.fromarray(img).save(p)
            print("wrote", p)

    if a.video:
        ff = open(os.path.join(BUILD, "FFPATH")).read().strip()
        t_end = a.end if a.end is not None else DUR
        n = int(round((t_end - a.start) * FPS))
        cmd = [ff, "-y", "-hide_banner", "-loglevel", "error",
               "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{W}x{H}",
               "-r", str(FPS), "-i", "pipe:0",
               "-c:v", "libx264", "-preset", "faster", "-crf", "20",
               "-pix_fmt", "yuv420p", "-tune", "animation", "-g", "60",
               "-movflags", "+faststart", a.video]
        proc = subprocess.Popen(cmd, stdin=subprocess.PIPE)
        for i in range(n):
            t = a.start + i / FPS
            proc.stdin.write(render(t).tobytes())
            if i % 150 == 0:
                print(f"frame {i}/{n}  t={t:.1f}", flush=True)
        proc.stdin.close()
        rc = proc.wait()
        print("done", a.video, "rc=", rc, "frames=", n)


if __name__ == "__main__":
    main()
