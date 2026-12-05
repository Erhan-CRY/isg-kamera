"""Render the MEKOTEK fuar clip: per-segment ffmpeg compositions, then concat + audio mux."""
import os
import subprocess
import sys
import imageio_ffmpeg
from PIL import Image
import timeline as T

FF = imageio_ffmpeg.get_ffmpeg_exe()
ROOT = os.path.dirname(os.path.abspath(__file__))
A = os.path.join(ROOT, 'assets')
K = os.path.join(A, 'keyed')
B = os.path.join(ROOT, 'build')
TXT = os.path.join(B, 'txt')
os.makedirs(TXT, exist_ok=True)
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'

BEAT_F = T.BPM / 60.0  # bob frequency Hz


def txt(name, s):
    p = os.path.join(TXT, name + '.txt')
    with open(p, 'w', encoding='utf-8') as fh:
        fh.write(s)
    return p


def size_of(name):
    with Image.open(os.path.join(K, name + '.png')) as im:
        return im.size


def bob(base_y, amp, phase=0.0):
    return f"{base_y}+{amp}*sin(2*PI*{BEAT_F:.4f}*t+{phase})"


def slide_x(waypoints, dur=0.7):
    """waypoints: list of (time, x). Piecewise-linear with smooth slide."""
    if len(waypoints) == 1:
        return str(waypoints[0][1])
    expr = None
    for (t0, x0), (t1, x1) in zip(waypoints, waypoints[1:]):
        seg = f"{x0}+({x1}-{x0})*clip((t-{t0})/{dur},0,1)"
        expr = seg if expr is None else f"if(lt(t,{t0}),{expr},{seg})"
    return expr


def render_seg(idx, dur, scene, zoom, overlays, texts, dim=0.0):
    nf = int(round(dur * T.FPS))
    inputs = ['-i', os.path.join(A, scene)]
    for ov in overlays:
        inputs += ['-loop', '1', '-t', f"{dur:.3f}", '-i', os.path.join(K, ov['file'] + '.png')]
    fc = []
    z0, z1 = zoom
    zexpr = f"{z0}" if z0 == z1 else f"{z0}+({z1}-{z0})*on/{nf}"
    fc.append(
        f"[0:v]scale=1620:2880:flags=lanczos,"
        f"zoompan=z='{zexpr}':x='iw/2-(iw/zoom/2)':y='ih/2-(ih/zoom/2)':"
        f"d={nf}:s=1080x1920:fps={T.FPS},format=rgba[base]")
    chain = '[base]'
    for i, ov in enumerate(overlays):
        w0, h0 = size_of(ov['file'])
        th = ov['h']
        tw = int(round(th * w0 / h0))
        pre = 'format=rgba'
        if ov.get('fade_in') is not None:
            pre += f",fade=t=in:st={ov['fade_in']:.3f}:d=0.35:alpha=1"
        fc.append(f"[{i + 1}:v]{pre},scale={tw}:-1[o{i}]")
        x = ov.get('x', '0')
        y = ov.get('y', '0')
        out = f"[c{i}]" if i < len(overlays) - 1 else '[chain]'
        fc.append(f"{chain}[o{i}]overlay=x='{x}':y='{y}':eval=frame:format=auto{out}")
        chain = out
    if dim > 0:
        fc.append(f"{chain}drawbox=x=0:y=0:w=1080:h=1920:color=black@{dim}:t=fill[chain]")
        chain = '[chain]'
    prev = chain
    for j, tx in enumerate(texts):
        out = f"[t{j}]" if j < len(texts) - 1 else '[vout]'
        opts = (f"fontfile={FONT}:textfile={txt(tx['name'], tx['text'])}"
                f":fontsize={tx['size']}:fontcolor={tx.get('color', 'white')}")
        if tx.get('box'):
            opts += f":box=1:boxcolor={tx['box']}:boxborderw={tx.get('boxw', 16)}"
        opts += f":borderw={tx.get('borderw', 4)}:bordercolor=black"
        opts += f":x='{tx.get('x', '(w-text_w)/2')}':y='{tx.get('y', '100')}'"
        if tx.get('enable'):
            opts += f":enable='{tx['enable']}'"
        if tx.get('alpha'):
            opts += f":alpha='{tx['alpha']}'"
        fc.append(f"{prev}drawtext={opts}{out}")
        prev = out
    cmd = ([FF, '-y'] + inputs +
           ['-filter_complex', ';'.join(fc), '-map', '[vout]',
            '-t', f"{dur:.3f}", '-r', str(T.FPS),
            '-c:v', 'libx264', '-preset', 'medium', '-crf', '20',
            '-pix_fmt', 'yuv420p', os.path.join(B, f'seg{idx}.mp4')])
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0:
        print(r.stderr[-3000:])
        raise SystemExit(f'seg{idx} failed')
    print(f'seg{idx} ok ({dur:.1f}s)')


def flash(name, text, t0, size=62, y=520):
    return {'name': name, 'text': text, 'size': size, 'y': str(y),
            'color': 'white', 'box': '0xC8102E@0.92', 'boxw': 20,
            'enable': f"between(t,{t0:.3f},{t0 + 0.85:.3f})",
            'alpha': f"1", 'y_expr_bounce': t0}


# ---------------- segment specs ----------------

def seg1():
    texts = [
        {'name': 'banner', 'text': 'MEKOTEK', 'size': 82, 'color': '0xC8102E',
         'y': '128', 'borderw': 0, 'alpha': 'min(1,max(0,(t-0.4)/0.6))'},
        {'name': 'title', 'text': 'FUAR 2026', 'size': 128, 'y': '760',
         'alpha': 'min(1,max(0,(t-0.9)/0.6))'},
        {'name': 'sub', 'text': 'Lazer Kesim · Abkant Pres · Boru Lazer', 'size': 44,
         'y': '920', 'alpha': 'min(1,max(0,(t-1.5)/0.6))'},
        {'name': 'st', 'text': '300 m² MEKOTEK Standı', 'size': 40, 'y': '1760',
         'alpha': 'min(1,max(0,(t-2.1)/0.6))'},
    ]
    render_seg(1, T.S1_END, 'scene_booth.png', (1.0, 1.08), [], texts)


def seg2():
    order = [('necati', 760, 330, 1080, 0.0), ('mustafa', 700, 20, 1120, 0.5),
             ('yang', 640, 700, 1160, 1.0), ('dilek', 460, 90, 560, 1.5),
             ('fatma', 460, 440, 550, 2.0), ('yasemin', 450, 780, 560, 2.5)]
    overlays, texts = [], []
    for i, (nm, h, x, y, dt) in enumerate(order):
        t0 = dt * T.BAR  # segment-local time
        overlays.append({'file': f'char_{nm}', 'h': h, 'x': str(x),
                         'y': bob(y, 6, i * 0.8), 'fade_in': t0})
        labels = {'necati': 'NECATİ', 'mustafa': 'MUSTAFA', 'yang': 'YANG',
                  'dilek': 'DİLEK', 'fatma': 'FATMA', 'yasemin': 'YASEMİN'}
        w0, h0 = size_of(f'char_{nm}')
        tw = int(round(h * w0 / h0))
        texts.append({'name': f'lab{nm}', 'text': labels[nm], 'size': 40,
                      'x': f"{x + tw // 2}-text_w/2", 'y': str(y + h + 6),
                      'enable': f"gte(t,{t0 + 0.3:.3f})", 'color': '0xFFDD00'})
    texts.insert(0, {'name': 'team', 'text': 'MEKOTEK SATIŞ EKİBİ', 'size': 56,
                     'y': '180', 'color': 'white',
                     'alpha': 'min(1,max(0,(t-0.3)/0.5))'})
    render_seg(2, T.S2_END - T.S2, 'scene_booth.png', (1.06, 1.0), overlays, texts)


def seg3():
    overlays = [
        # staff along the back, near the machines
        {'file': 'char_mustafa', 'h': 430, 'x': '30', 'y': bob(880, 6, 0.3), 'fade_in': 0},
        {'file': 'char_fatma', 'h': 420, 'x': '300', 'y': bob(860, 6, 1.1), 'fade_in': 0},
        {'file': 'char_dilek', 'h': 420, 'x': '620', 'y': bob(870, 6, 2.0), 'fade_in': 0},
        {'file': 'char_yasemin', 'h': 430, 'x': '850', 'y': bob(860, 6, 2.7), 'fade_in': 0},
        # customers seated at the two front round tables
        {'file': 'customers_b', 'h': 300, 'x': '500', 'y': '1230', 'fade_in': 0},
        {'file': 'customers_a', 'h': 330, 'x': '20', 'y': '1200', 'fade_in': 0},
        # star of the show: Necati slides table to table
        {'file': 'char_necati', 'h': 620,
         'x': slide_x([(0, 380), (3.81, 140), (7.62, 640), (11.43, 400),
                       (15.24, 140), (19.05, 640), (22.86, 400), (26.67, 380)]),
         'y': bob(1120, 10), 'fade_in': 0},
    ]
    texts = [{'name': 'm3h', 'text': 'SATIŞ MARATONU', 'size': 54, 'y': '150',
              'color': '0xFFDD00', 'alpha': 'min(1,max(0,(t-0.4)/0.5))'}]
    for i, s in enumerate(T.SALES):
        ls = s - T.S3  # segment-local
        texts.append({'name': f'flash{i}', 'text': 'SÖZLEŞME İMZALANDI!', 'size': 60,
                      'y': '470', 'color': 'white', 'box': '0xC8102E@0.92', 'boxw': 20,
                      'enable': f"between(t,{ls:.3f},{ls + 0.85:.3f})"})
    render_seg(3, T.S3_END - T.S3, 'scene_booth.png', (1.08, 1.0), overlays, texts)


def seg4():
    line = [('dilek', 360, 0), ('fatma', 360, 170), ('yasemin', 360, 380),
            ('necati', 360, 520), ('mustafa', 360, 690), ('yang', 360, 880)]
    overlays, texts = [], []
    for i, (nm, h, x) in enumerate(line):
        sway = f"20*sin(2*PI*{BEAT_F / 2:.4f}*t)"
        overlays.append({'file': f'char_{nm}', 'h': h,
                         'x': f"{x}+{sway}", 'y': bob(1300, 16, i * 0.7),
                         'fade_in': i * 0.12})
    texts = [{'name': 'halay', 'text': 'HALAY!', 'size': 96, 'y': '200',
              'color': '0xFFDD00', 'alpha': 'min(1,max(0,(t-0.3)/0.4))'},
             {'name': 'halaysub', 'text': 'Her satışta kutlama var', 'size': 44,
              'y': '330', 'alpha': 'min(1,max(0,(t-0.8)/0.4))'}]
    render_seg(4, T.S4_END - T.S4, 'scene_booth.png', (1.0, 1.06), overlays, texts)


def seg5():
    scene = 'scene_ceremony.png' if os.path.exists(os.path.join(A, 'scene_ceremony.png')) else 'scene_table.png'
    overlays = [
        {'file': 'char_yang', 'h': 640, 'x': '90', 'y': bob(1080, 7, 0.0), 'fade_in': 0.2},
        {'file': 'char_necati', 'h': 700, 'x': '470', 'y': bob(1010, 7, 1.5), 'fade_in': 0.6},
    ]
    if os.path.exists(os.path.join(K, 'trophy.png')):
        overlays.append({'file': 'trophy', 'h': 260, 'x': '400',
                         'y': '1060+25*sin(2*PI*1.05*t)', 'fade_in': 1.2})
    texts = [
        {'name': 'cer1', 'text': "PATRON YANG'DAN NECATİ'YE KUPA", 'size': 50,
         'y': '240', 'alpha': 'min(1,max(0,(t-0.5)/0.5))'},
        {'name': 'cer2', 'text': 'AYIN SATIŞ ŞAMPİYONU: NECATİ', 'size': 56,
         'y': '1720', 'color': '0xFFD700', 'box': 'black@0.6', 'boxw': 18,
         'enable': f"gte(t,{2 * T.BAR:.3f})"},
    ]
    render_seg(5, T.S5_END - T.S5, scene, (1.0, 1.10), overlays, texts)


def seg6():
    texts = [
        {'name': 'end1', 'text': 'MEKOTEK', 'size': 150, 'y': '740',
         'alpha': 'min(1,max(0,(t-0.4)/0.6))'},
        {'name': 'end2', 'text': "Türkiye'nin Fiber Lazer Üreticisi", 'size': 48,
         'y': '940', 'alpha': 'min(1,max(0,(t-1.1)/0.6))'},
        {'name': 'end3', 'text': 'www.mekoteklazer.com', 'size': 46, 'y': '1050',
         'color': '0xFFDD00', 'alpha': 'min(1,max(0,(t-1.7)/0.6))'},
        {'name': 'end4', 'text': '0533 713 34 44', 'size': 46, 'y': '1130',
         'alpha': 'min(1,max(0,(t-2.2)/0.6))'},
    ]
    render_seg(6, T.S6_END - T.S6, 'scene_booth.png', (1.12, 1.0), [], texts, dim=0.45)


if __name__ == '__main__':
    which = [int(x) for x in sys.argv[1:]] or [1, 2, 3, 4, 5, 6]
    for i in which:
        {'1': seg1, '2': seg2, '3': seg3, '4': seg4, '5': seg5, '6': seg6}[str(i)]()