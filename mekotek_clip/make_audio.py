"""Synthesize an original 126 BPM upbeat track (kick/hats/clap/bass/chords + cash dings + risers)."""
import os
import wave
import numpy as np
import timeline as T

SR = 44100
ROOT = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(ROOT, 'build', 'audio.wav')
os.makedirs(os.path.dirname(OUT), exist_ok=True)

n = int(T.TOTAL * SR) + SR // 2
mix = np.zeros(n)
rng = np.random.default_rng(7)


def add(sig, t0):
    i = int(t0 * SR)
    if i >= n:
        return
    j = min(n, i + len(sig))
    mix[i:j] += sig[: j - i]


def kick():
    L = 0.25
    t = np.arange(int(L * SR)) / SR
    f = 42 + 118 * np.exp(-t / 0.030)
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * np.exp(-t / 0.095) * 1.0


def hat(g=0.22):
    L = 0.06
    t = np.arange(int(L * SR)) / SR
    x = rng.standard_normal(len(t))
    x = np.diff(x, prepend=0.0)
    return x * np.exp(-t / 0.013) * g


def clap(g=0.42):
    L = 0.20
    t = np.arange(int(L * SR)) / SR
    x = rng.standard_normal(len(t))
    return x * np.exp(-t / 0.055) * g


def tone(f, L, g=0.2, d=0.15, shape='sin'):
    t = np.arange(int(L * SR)) / SR
    if shape == 'saw':
        x = sum(np.sin(2 * np.pi * f * k * t) / k for k in range(1, 6)) * 0.55
    else:
        x = np.sin(2 * np.pi * f * t)
    return x * np.minimum(t / 0.004, 1) * np.exp(-t / d) * g


def ding():
    out = np.zeros(int(0.8 * SR))
    a = tone(1318.5, 0.5, 0.20, 0.22)
    b = tone(1760.0, 0.6, 0.18, 0.30)
    out[: len(a)] += a
    o = int(0.13 * SR)
    out[o: o + len(b)] += b[: max(0, n - (o))]
    return out


def riser(L):
    t = np.arange(int(L * SR)) / SR
    x = rng.standard_normal(len(t))
    x = np.diff(x, prepend=0.0)
    return x * (t / L) ** 2 * 0.30


beat = T.BAR / 4
roots = [55.00, 43.65, 65.41, 49.00]                      # A1 F1 C2 G1
chords = {55.00: [220.0, 261.6, 329.6], 43.65: [174.6, 220.0, 261.6],
          65.41: [261.6, 329.6, 392.0], 49.00: [196.0, 246.9, 293.7]}

t = 0.0
bi = 0
while t < T.TOTAL - 0.25:
    bar_i = int(t // T.BAR)
    f = roots[bar_i % 4]
    add(kick(), t)
    if t >= T.S2:
        add(hat(0.26), t + beat / 2)
        add(hat(0.14), t + beat / 4)
        add(hat(0.14), t + 3 * beat / 4)
    else:
        add(hat(0.15), t + beat / 2)
    if t >= T.S2 and bi % 4 in (1, 3):
        add(clap(), t)
    if t >= T.S2:
        add(tone(f, beat * 0.45, 0.30, 0.12, 'saw'), t)
        add(tone(f, beat * 0.45, 0.26, 0.12, 'saw'), t + beat / 2)
    if t >= T.S2 and bi % 2 == 1:
        for cf in chords[f]:
            add(tone(cf, beat * 0.42, 0.065, 0.10, 'saw'), t + beat / 2)
    t += beat
    bi += 1

for s in T.SALES:
    add(ding(), s)
add(riser(T.BAR), T.S4 - T.BAR)
add(riser(T.BAR), T.S5 - T.BAR)

mix = np.tanh(mix * 1.15)
mix *= 0.95 / np.max(np.abs(mix))
L = int(1.6 * SR)
mix[-L:] *= np.linspace(1, 0, L)
L = int(0.15 * SR)
mix[:L] *= np.linspace(0, 1, L)

stereo = np.stack([mix, mix], 1)
data = (stereo * 32767).astype('<i2')
w = wave.open(OUT, 'wb')
w.setnchannels(2)
w.setsampwidth(2)
w.setframerate(SR)
w.writeframes(data.tobytes())
w.close()
print('audio written', OUT, round(n / SR, 2), 's')