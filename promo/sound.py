# يولّد موسيقى ومؤثرات إعلان ألف محلياً (بدون عينات خارجية: كل الأصوات مُركّبة رياضياً)
# python sound.py <events.json> <out.wav>
import json, sys
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
from scipy.io import wavfile

SR = 44100
DUR = 32.0
N = int(SR * DUR)
rng = np.random.default_rng(7)

music = np.zeros((N, 2))
sfx = np.zeros((N, 2))
duck = np.ones(N)  # خفض الموسيقى قليلاً تحت المؤثرات القوية

def midi(m): return 440.0 * 2 ** ((m - 69) / 12)
def tt(n): return np.arange(n) / SR
def lp(x, f, order=2): return sosfilt(butter(order, f, 'low', fs=SR, output='sos'), x, axis=0)
def hp(x, f, order=2): return sosfilt(butter(order, f, 'high', fs=SR, output='sos'), x, axis=0)
def bp(x, lo, hi, order=2): return sosfilt(butter(order, [lo, hi], 'band', fs=SR, output='sos'), x, axis=0)

def add(buf, sig, t0, gain=1.0, pan=0.0):
    i = int(round(t0 * SR))
    if i >= N: return
    if i < 0: sig = sig[-i:]; i = 0
    sig = sig[:N - i]
    l = np.cos((pan + 1) * np.pi / 4); r = np.sin((pan + 1) * np.pi / 4)
    if sig.ndim == 1:
        buf[i:i + len(sig), 0] += sig * gain * l * 1.414
        buf[i:i + len(sig), 1] += sig * gain * r * 1.414
    else:
        buf[i:i + len(sig)] += sig * gain

def env(n, a, d, s_level=0.0, hold=0.0):
    """هجوم a ثم اضمحلال أسّي بثابت d (ثوانٍ)."""
    t = tt(n)
    e = np.where(t < a, t / max(a, 1e-6), 1.0)
    return e * (s_level + (1 - s_level) * np.exp(-np.maximum(t - a - hold, 0) / d))

def adsr(n, a, r):
    t = tt(n); total = n / SR
    return np.clip(t / a, 0, 1) * np.clip((total - t) / r, 0, 1)

def saw(f, n, phase=0.0):
    return 2 * np.mod(f * tt(n) + phase, 1.0) - 1

# ======================= الموسيقى =======================
BPM = 120; BEAT = 60 / BPM; BAR = 4 * BEAT
OFF = 0.2                                     # ضربة كل مازورة تقع على تغيّر المشهد (٨٫٢، ١٨٫٢، ٢٨٫٢)
PROG = [[57, 60, 64], [53, 57, 60], [48, 52, 55], [55, 59, 62]]   # Am F C G
def bar_t(k): return OFF + k * BAR

def pad_note(m, dur, bright=1800):
    n = int(dur * SR)
    x = np.zeros(n)
    for det in (-0.12, -0.05, 0.0, 0.06, 0.13):
        x += saw(midi(m + det), n, rng.random())
    x = lp(x / 5, bright)
    return x * adsr(n, 0.6, 0.9)

def pluck(m, dur=0.6, tone=1.0):
    n = int(dur * SR); t = tt(n); f = midi(m)
    x = np.sin(2 * np.pi * f * t) + 0.35 * np.sin(2 * np.pi * 2 * f * t) * np.exp(-t / 0.08) * tone
    return x * env(n, 0.003, 0.18)

def bell(m, dur=1.6):
    n = int(dur * SR); t = tt(n); f = midi(m)
    mod = np.sin(2 * np.pi * f * 3.5 * t) * 2.2 * np.exp(-t / 0.3)
    return np.sin(2 * np.pi * f * t + mod) * env(n, 0.002, 0.45)

def bass_note(m, dur):
    n = int(dur * SR); t = tt(n); f = midi(m)
    x = np.sin(2 * np.pi * f * t) + 0.3 * np.sin(2 * np.pi * 2 * f * t)
    x = np.tanh(1.6 * x) * adsr(n, 0.008, 0.06) * env(n, 0.005, 0.5, 0.55)
    return x

def kick(gain=1.0):
    n = int(0.42 * SR); t = tt(n)
    f = 46 + 95 * np.exp(-t / 0.035)
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = np.sin(ph) * np.exp(-t / 0.16) + 0.25 * rng.standard_normal(n) * np.exp(-t / 0.004)
    return np.tanh(1.4 * x) * gain

def hat(open_=False):
    n = int((0.22 if open_ else 0.06) * SR)
    x = hp(rng.standard_normal(n), 7000) * env(n, 0.001, 0.06 if open_ else 0.014)
    return x

def clap():
    n = int(0.3 * SR); t = tt(n)
    x = bp(rng.standard_normal(n), 900, 4200)
    e = np.zeros(n)
    for d in (0, 0.011, 0.022):
        e += np.where(t >= d, np.exp(-(t - d) / (0.012 if d < 0.02 else 0.11)), 0)
    return x * e * 0.5

KICK_TIMES = []
for k in range(16):
    t0 = bar_t(k)
    chord = PROG[k % 4]
    if t0 > DUR: break
    if k < 14:
        # الوسادة الصوتية: تبدأ ناعمة وتفتح تدريجياً
        bright = 900 if k < 4 else (1500 if k < 9 else 2400)
        g = 0.17 if k < 4 else 0.12
        for m in chord: add(music, pad_note(m, BAR + 0.5, bright), t0, g, pan=(m % 3 - 1) * 0.4)
    # الأربيجو من المازورة ٢
    if 2 <= k < 14:
        pat = [0, 1, 2, 1, 2, 0, 1, 2]
        notes = [chord[0] + 12, chord[1] + 12, chord[2] + 12]
        for j in range(8):
            g = 0.13 if k < 4 else (0.075 if k < 9 else 0.1)
            add(music, pluck(notes[pat[j]], 0.5, tone=1.0 if k >= 9 else 0.6), t0 + j * BEAT / 2, g, pan=0.35 if j % 2 else -0.35)
    # الباص والطبول من المازورة ٤ (بداية مشهد المحرر)
    if 4 <= k < 14:
        root = chord[0] - 24
        for j, (o, d) in enumerate([(0, .45), (.75, .2), (1, .45), (1.5, .45), (2, .45), (2.75, .2), (3, .45), (3.5, .45)]):
            add(music, bass_note(root + (12 if j == 5 else 0), d), t0 + o * BEAT, 0.20)
        for b in range(4):
            if k == 13 and b >= 2: continue           # فراغ قبل الذروة
            KICK_TIMES.append(t0 + b * BEAT)
            add(music, kick(), t0 + b * BEAT, 0.42)
            add(music, hat(), t0 + b * BEAT + BEAT / 2, 0.05 if k < 9 else 0.07, pan=0.3)
            if k >= 9:
                add(music, hat(), t0 + b * BEAT + BEAT / 4, 0.025, pan=-0.3)
                add(music, hat(), t0 + b * BEAT + 3 * BEAT / 4, 0.025, pan=-0.3)
                if b in (1, 3): add(music, clap(), t0 + b * BEAT, 0.22)
        if k == 8:  # فتحة قبل القسم الكامل
            add(music, hat(True), t0 + 3.5 * BEAT, 0.06)
# النهاية: وتر C كبير طويل مع جرس
END = bar_t(14)
for m in [48, 52, 55, 60, 64]:
    add(music, pad_note(m, DUR - END + 0.3, 2200), END, 0.11, pan=(m % 3 - 1) * 0.5)
for j, m in enumerate([72, 76, 79, 84]):
    add(music, bell(m, 2.4), END + 0.25 + j * 0.25, 0.10, pan=(-0.4 + j * 0.27))
add(music, bass_note(36, 3.5), END, 0.22)

# ضغط جانبي خفيف: الموسيقى تتنفّس مع الطبل
side = np.ones(N)
for kt in KICK_TIMES:
    i = int(kt * SR); n = int(0.25 * SR)
    seg = 1 - 0.35 * np.exp(-tt(n) / 0.08)
    side[i:i + n] = np.minimum(side[i:i + n], seg[:max(0, min(n, N - i))])

# ======================= المؤثرات =======================
def key_click(i, space=False):
    n = int((0.05 if space else 0.035) * SR); t = tt(n)
    lo, hi = (900, 3500) if space else (1800 + (i * 37) % 900, 6500)
    x = bp(rng.standard_normal(n), lo, hi) * np.exp(-t / (0.008 if space else 0.004))
    thump = np.sin(2 * np.pi * (180 if space else 260 + (i * 53) % 80) * t) * np.exp(-t / 0.012)
    return x * 0.9 + thump * 0.35

def enter_click():
    a = key_click(3, True) * 1.2
    b = key_click(5) * .6; i = int(.012 * SR)
    a[i:i + len(b)] += b[:len(a) - i]
    return a

def blip(f0=1100, f1=1650, dur=0.08):
    n = int(dur * SR); t = tt(n)
    f = f0 + (f1 - f0) * t / dur
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.002, 0.03)

def pop(p=0):
    n = int(0.16 * SR); t = tt(n)
    f0 = [620, 760, 900][p]
    f = f0 * (0.55 + 0.45 * np.exp(-t / 0.025))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.001, 0.04)

def sweep_noise(dur, f_start, f_peak, f_end, peak_at, q=1.2, shape=1.0):
    """ضوضاء بمرشّح نطاق يتحرك: للـ whoosh والـ riser."""
    n = int(dur * SR); t = tt(n) / dur
    fc = np.where(t < peak_at, f_start + (f_peak - f_start) * (t / peak_at) ** shape,
                  f_peak + (f_end - f_peak) * ((t - peak_at) / max(1 - peak_at, 1e-6)))
    x = rng.standard_normal(n)
    # مرشّح حالة متغيرة (SVF) بمعامل يتغير مع الزمن
    y = np.zeros(n); low = band = 0.0
    fs = 2 * np.sin(np.pi * np.clip(fc, 20, SR / 4) / SR)
    damp = 1.0 / q
    for k in range(n):
        f = fs[k]
        low += f * band
        high = x[k] - low - damp * band
        band += f * high
        y[k] = band
    return y / (np.abs(y).max() + 1e-9)

def whoosh(dur=0.7):
    x = sweep_noise(dur, 300, 3800, 900, 0.55, q=1.6)
    n = len(x); t = tt(n) / dur
    e = np.sin(np.pi * np.clip(t, 0, 1)) ** 1.6
    st = np.zeros((n, 2))
    pan = -0.8 + 1.6 * t
    st[:, 0] = x * e * np.cos((pan + 1) * np.pi / 4)
    st[:, 1] = x * e * np.sin((pan + 1) * np.pi / 4)
    return st * 1.3

def riser(dur=1.8):
    n = int(dur * SR); t = tt(n)
    x = sweep_noise(dur, 400, 7000, 7000, 0.98, q=2.2, shape=2.0) * (t / dur) ** 2.2
    f = 180 + 900 * (t / dur) ** 2
    tone = np.sin(2 * np.pi * np.cumsum(f) / SR) * (t / dur) ** 2 * 0.35
    return x * 0.8 + tone

def boom(dur=2.4):
    n = int(dur * SR); t = tt(n)
    f = 38 + 50 * np.exp(-t / 0.08)
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.7)
    air = lp(rng.standard_normal(n), 400) * np.exp(-t / 0.5) * 0.6
    return np.tanh(1.3 * (x + air))

def impact():
    n = int(2.8 * SR); t = tt(n)
    crash = hp(rng.standard_normal(n), 3500) * np.exp(-t / 0.9) * 0.35
    x = boom(2.8) * 0.9 + crash
    x[:len(kick())] += kick() * 0.7
    return x

def chime():
    out = np.zeros(int(1.8 * SR))
    for j, m in enumerate([76, 79, 84]):
        s = bell(m, 1.6); i = int(j * 0.07 * SR)
        out[i:i + len(s)] += s * (0.7 - j * 0.15)
    return out

def success():
    out = np.zeros(int(1.6 * SR))
    for j, m in enumerate([72, 76, 79]):
        s = bell(m, 1.3); i = int(j * 0.09 * SR)
        out[i:i + len(s)] += s * 0.6
    return out

def mouse_click():
    a = key_click(2) * 0.9
    b = np.zeros(int(0.09 * SR)); b[int(0.055 * SR):int(0.055 * SR) + len(a)] = key_click(9)[:len(b) - int(0.055 * SR)] * 0.5
    b[:len(a)] += a
    return b

evs = json.load(open(sys.argv[1], encoding='utf-8'))
for e in evs:
    t0, ty = e['t'], e['type']
    if ty == 'key':
        i = e.get('i', 0)
        add(sfx, key_click(i), t0, 0.16 * (0.8 + 0.4 * ((i * 31) % 7) / 7), pan=0.25 - 0.5 * ((i * 17) % 11) / 11)
    elif ty == 'space': add(sfx, key_click(0, True), t0, 0.17)
    elif ty == 'enter': add(sfx, enter_click(), t0, 0.2)
    elif ty == 'blip': add(sfx, blip(), t0, 0.12)
    elif ty == 'accept': add(sfx, blip(1500, 2100, 0.06), t0, 0.12); add(sfx, key_click(4), t0, 0.14)
    elif ty == 'click': add(sfx, mouse_click(), t0, 0.3)
    elif ty == 'tick': add(sfx, pluck(84 + [0, 4, 7][e.get('p', 0)], 0.4), t0, 0.12)
    elif ty == 'success': add(sfx, success(), t0, 0.16)
    elif ty == 'pop': add(sfx, pop(e.get('p', 0)), t0, 0.22, pan=[-0.3, 0, 0.3][e.get('p', 0)])
    elif ty == 'chime': add(sfx, chime(), t0, 0.2)
    elif ty == 'whoosh': add(sfx, whoosh(), t0 - 0.35, 0.16)
    elif ty == 'swoosh': add(sfx, whoosh(0.45), t0 - 0.2, 0.13)
    elif ty == 'soft': add(sfx, pluck(64, 0.8, 0.4), t0, 0.07)
    elif ty == 'boom': add(sfx, boom(), t0, 0.55)
    elif ty == 'riser': add(sfx, riser(1.8), t0, 0.22)
    elif ty == 'impact':
        add(sfx, impact(), t0, 0.62)
        i = int(t0 * SR); n = int(0.6 * SR); duck[i:i + n] = 0.7 + 0.3 * tt(n) / 0.6

# أثناء الكتابة: الموسيقى أهدأ قليلاً لتُسمع لوحة المفاتيح
typing = [e['t'] for e in evs if e['type'] in ('key', 'space')]
if typing:
    a, b = min(typing) - .2, max(typing) + .4
    tl = tt(N)
    duck *= 1 - 0.3 * np.clip(np.minimum((tl - a) / .4, (b - tl) / .4), 0, 1)

# ======================= المزج والصدى =======================
def reverb(x, secs=2.2, mix=0.22, seed=1):
    n = int(secs * SR); t = tt(n)
    out = np.zeros_like(x)
    for ch in range(2):
        r = np.random.default_rng(seed + ch).standard_normal(n) * np.exp(-t / (secs / 6.5))
        r = lp(r, 6000); r /= np.sqrt((r ** 2).sum())
        wet = fftconvolve(x[:, ch], r)[:len(x)]
        out[:, ch] = x[:, ch] * (1 - mix) + wet * mix * 3
    return out

music = reverb(music * side[:, None], 2.6, 0.25)
sfx = reverb(sfx, 1.2, 0.12, seed=5)
mix = music * duck[:, None] * 0.9 + sfx
# دخول وخروج ناعم
fade_out = np.clip((DUR - tt(N)) / 1.6, 0, 1)
mix *= fade_out[:, None]
mix[:int(0.01 * SR)] *= np.linspace(0, 1, int(0.01 * SR))[:, None]
# محدِّد ناعم ثم تسوية إلى ‎-1 dBFS
mix = np.tanh(mix * 1.15) / np.tanh(1.15)
mix *= 10 ** (-1 / 20) / np.abs(mix).max()
wavfile.write(sys.argv[2], SR, (mix * 32767).astype(np.int16))
rms = np.sqrt((mix ** 2).mean())
print('ok', sys.argv[2], 'rms dBFS %.1f' % (20 * np.log10(rms)))
