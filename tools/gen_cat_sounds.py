"""Живые звуки «Тайны особняка»: мяуканье котиков (формантный синтез голоса), шипение, писк резиновой уточки,
шкурка банана, картонная коробка, сообщение в чате, переодевание; плюс заново — удар подушкой, взмах, бросок,
водомёт, всплеск, поскользнулся. Без «пиликанья»: шум, резонансы и голос, как у настоящих вещей.
Запуск: python3 tools/gen_cat_sounds.py  (нужны numpy, scipy и ffmpeg)."""
import os, wave, subprocess
import numpy as np
from scipy.signal import butter, sosfilt, sosfiltfilt, fftconvolve

SR = 44100
OUT = 'src/main/resources/assets/miniconsole/sounds/mystery'
rng = np.random.default_rng(7)


def T(d): return np.arange(int(SR * d)) / SR
def noise(d): return rng.standard_normal(int(SR * d))
def bp(x, lo, hi, o=2): return sosfilt(butter(o, [lo, hi], 'band', fs=SR, output='sos'), x)
def lp(x, f, o=2): return sosfilt(butter(o, f, 'low', fs=SR, output='sos'), x)
def hp(x, f, o=2): return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x)
def expdec(n, k): return np.exp(-np.arange(n) / SR * k)
def smooth(x, f=12):
    return sosfiltfilt(butter(1, f, 'low', fs=SR, output='sos'), x)


def env(n, a, r, curve=1.6):
    e = np.ones(n)
    A = max(1, int(a * SR)); R = max(1, int(r * SR))
    e[:A] = np.linspace(0, 1, A) ** 0.7
    e[-R:] *= np.linspace(1, 0, R) ** curve
    return e


IR = noise(0.7) * np.exp(-T(0.7) * 9); IR = lp(IR, 4500); IR /= np.sqrt(np.sum(IR ** 2))


def room(x, wet):
    pad = np.concatenate([x, np.zeros(int(0.35 * SR))])
    return pad + wet * fftconvolve(pad, IR)[: len(pad)] * 0.5


def save(name, x, vol=0.85, wet=0.12):
    if wet > 0: x = room(x, wet)
    a = np.abs(x); idx = np.where(a > 2e-3 * a.max())[0]
    x = x[: idx[-1] + int(0.02 * SR)] if len(idx) else x
    f = min(len(x) // 4, int(0.012 * SR)); x[-f:] *= np.linspace(1, 0, f)
    x = x - np.mean(x)
    x = x / max(1e-9, np.max(np.abs(x))) * vol
    pcm = (np.clip(x, -1, 1) * 32767).astype(np.int16)
    os.makedirs('/tmp/catsnd', exist_ok=True)
    w = f'/tmp/catsnd/{name}.wav'
    with wave.open(w, 'wb') as fh:
        fh.setnchannels(1); fh.setsampwidth(2); fh.setframerate(SR); fh.writeframes(pcm.tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-ac', '1', '-c:a', 'libvorbis', '-q:a', '4', f'{OUT}/{name}.ogg'], check=True)


def mix(*parts):
    n = max(len(p[1]) + int(p[0] * SR) for p in parts); out = np.zeros(n)
    for st, x, *g in parts:
        s = int(st * SR); out[s:s + len(x)] += x * (g[0] if g else 1)
    return out


# ------------------------------------------------------------------ голос котика
def lerp_track(points, n):
    """points: [(u, value)] -> плавная кривая длиной n."""
    u = np.linspace(0, 1, n)
    xs = [p[0] for p in points]; ys = [p[1] for p in points]
    return smooth(np.interp(u, xs, ys), 25)


def voice(d, f0pts, formants, amp_pts, breath=0.05, rough=None, tilt=1.0, shift=1.0):
    """Голос: гармоники основного тона с формантной огибающей (как настоящий «мяу»).
    f0pts — [(u, Гц)], formants — список [(u, F1, F2, F3)], amp_pts — [(u, громкость)]."""
    n = int(SR * d)
    f0 = lerp_track(f0pts, n)
    # живость: дрожание высоты и лёгкое вибрато
    jit = smooth(rng.standard_normal(n), 18) * 0.35
    f0 = f0 * (1 + 0.012 * jit + 0.006 * np.sin(2 * np.pi * 6.5 * T(d)))
    F = [lerp_track([(p[0], p[k] * shift) for p in formants], n) for k in (1, 2, 3)]
    B = [F[0] * 0.18 + 60, F[1] * 0.1 + 90, F[2] * 0.08 + 140]
    G = [1.0, 0.75, 0.35]
    ph = 2 * np.pi * np.cumsum(f0) / SR
    out = np.zeros(n)
    kmax = int(9000 / np.min(f0))
    for k in range(1, kmax + 1):
        fk = f0 * k
        e = sum(G[i] / (1 + ((fk - F[i]) / (B[i] * 0.5)) ** 2) for i in range(3))
        e = e * (k ** -tilt) * (fk < 10000)
        out += e * np.sin(ph * k + rng.uniform(0, 6.28))
    # дыхание: шум через те же форманты (кусочками)
    nz = rng.standard_normal(n); br = np.zeros(n); step = 1024
    for i in range(0, n, step):
        seg = nz[max(0, i - 2048): i + step]
        f1 = float(F[0][min(n - 1, i)]); f2 = float(F[1][min(n - 1, i)])
        y = bp(seg, max(100, f1 * 0.7), min(SR / 2 - 100, f1 * 1.3)) + 0.7 * bp(seg, max(200, f2 * 0.8), min(SR / 2 - 100, f2 * 1.2))
        br[i:i + step] = y[-len(br[i:i + step]):]
    out = out / (np.max(np.abs(out)) + 1e-9) + breath * br / (np.std(br) + 1e-9) * 0.25
    if rough is not None:
        # «рычащая» шероховатость: амплитудная модуляция ~30 Гц
        rr = lerp_track(rough, n)
        out *= 1 - rr * (0.5 + 0.5 * np.sin(2 * np.pi * 31 * T(d)))
    a = np.clip(lerp_track(amp_pts, n), 0, None) * env(n, 0.006, 0.04)
    return out * a


# формантные «гласные» мяу: м → и → а → у
def meow(d, base, shift=1.0, end_rise=False, trill=0.0, rough=None, tilt=1.0):
    f0 = [(0, base * 0.8), (0.15, base * 1.05), (0.4, base * 1.25), (0.7, base * 1.1), (1, base * (1.25 if end_rise else 0.72))]
    fm = [(0, 300, 1600, 2700), (0.1, 450, 2300, 3300), (0.35, 950, 1750, 3000), (0.65, 850, 1400, 2900), (1, 550, 950, 2600)]
    amp = [(0, 0.0), (0.04, 0.35), (0.12, 0.9), (0.6, 1.0), (0.85, 0.7), (1, 0.0)]
    if trill > 0:
        rough = [(0, trill), (0.18, trill), (0.3, 0), (1, 0)] if rough is None else rough
    return voice(d, f0, fm, amp, 0.06, rough, tilt, shift)


save('meow1', meow(0.72, 540), 0.8)
save('meow2', meow(0.5, 680, shift=1.15, tilt=1.1), 0.75)
save('meow3', meow(0.92, 430, shift=0.92, trill=0.8), 0.85)
save('meow4', meow(0.6, 590, end_rise=True), 0.75)
# обиженный вопль выбитого котика: «МРРАААУ!» — громче, выше, с хрипотцой
angry = voice(1.0, [(0, 420), (0.12, 640), (0.35, 820), (0.6, 760), (0.85, 600), (1, 430)],
              [(0, 320, 1500, 2700), (0.12, 700, 1900, 3100), (0.4, 1100, 1800, 3100), (0.75, 900, 1300, 2900), (1, 600, 1000, 2600)],
              [(0, 0), (0.05, 0.6), (0.15, 1.0), (0.7, 1.0), (0.9, 0.6), (1, 0)], 0.1,
              [(0, 0.7), (0.2, 0.5), (0.5, 0.25), (1, 0.45)], 0.85)
save('meow_angry', angry, 0.9)

# шипение: «пффф» плевок + долгий воздух с зубами
d = 0.8; t = T(d)
spit = hp(noise(0.06), 1500) * expdec(int(0.06 * SR), 50) * 1.4
air = hp(noise(d), 2200, 3) + 0.6 * bp(noise(d), 4500, 8500)
air *= env(len(t), 0.02, 0.35, 2.0) * (1 + 0.25 * smooth(rng.standard_normal(len(t)), 8) * 4)
save('hiss', mix((0, spit), (0.03, air * 0.8)), 0.75, 0.06)

# резиновая уточка: «пи-ик» — хриплый свисток из резиновой груши
d = 0.26; t = T(d)
f = lerp_track([(0, 950), (0.3, 1450), (0.75, 1350), (1, 1100)], len(t))
ph = 2 * np.pi * np.cumsum(f) / SR
sq = np.tanh(3 * np.sin(ph)) + 0.4 * np.sin(2 * ph)
sq = bp(sq, 900, 5200) * (1 + 0.5 * np.sin(2 * np.pi * 95 * t))
sq += 0.25 * bp(noise(d), 1500, 4500)
sq *= env(len(t), 0.015, 0.08)
save('squeak', mix((0, sq), (0.24, hp(noise(0.05), 2000) * expdec(int(0.05 * SR), 60) * 0.3)), 0.7, 0.1)

# шкурка банана: «ш-ш-шух» по полу, «вжиу» и мягкое «бум» котика + «уф»
slide = bp(noise(0.3), 2500, 7000) * env(int(0.3 * SR), 0.01, 0.1)
whistle = np.sin(2 * np.pi * np.cumsum(lerp_track([(0, 700), (1, 1900)], int(0.32 * SR))) / SR) * env(int(0.32 * SR), 0.02, 0.06) * 0.35
thump = lp(noise(0.2), 260, 3) * expdec(int(0.2 * SR), 18) * 2.2 + np.sin(2 * np.pi * np.cumsum(lerp_track([(0, 95), (1, 50)], int(0.2 * SR))) / SR) * expdec(int(0.2 * SR), 16)
oof = voice(0.22, [(0, 330), (1, 250)], [(0, 500, 1000, 2600), (1, 400, 900, 2500)], [(0, 0), (0.15, 1), (0.6, 0.8), (1, 0)], 0.15, None, 1.2) * 0.45
save('peel', mix((0, slide * 0.5), (0.05, whistle), (0.36, thump), (0.42, oof)), 0.85, 0.12)

# картонная коробка: шуршание клапанов и глухой стук
parts = []
for i in range(9):
    st = rng.uniform(0, 0.32); dd = rng.uniform(0.02, 0.07)
    lo = rng.uniform(300, 900)
    parts.append((st, bp(noise(dd), lo, lo * rng.uniform(3, 6)) * env(int(dd * SR), 0.003, dd * 0.7) * rng.uniform(0.4, 1.0)))
box_thud = lp(noise(0.12), 400, 3) * expdec(int(0.12 * SR), 30) * 2.0 + np.sin(2 * np.pi * 140 * T(0.12)) * expdec(int(0.12 * SR), 35) * 0.6
save('box', mix(*parts, (0.3, box_thud)), 0.7, 0.1)

# чат: тихий мягкий «блюп» (дерево + капелька)
b1 = np.sin(2 * np.pi * np.cumsum(lerp_track([(0, 700), (1, 1050)], int(0.07 * SR))) / SR) * expdec(int(0.07 * SR), 55)
b2 = np.sin(2 * np.pi * np.cumsum(lerp_track([(0, 1000), (1, 1400)], int(0.09 * SR))) / SR) * expdec(int(0.09 * SR), 45)
save('chat', mix((0, b1 * 0.7), (0.06, b2 * 0.6)), 0.45, 0.08)

# переодевание: «фьюх» ткани и таинственный блеск
cloth = bp(noise(0.45), 800, 4000) * np.sin(np.pi * np.linspace(0, 1, int(0.45 * SR))) ** 1.5
spark = sum(np.sin(2 * np.pi * f * T(0.6)) * expdec(int(0.6 * SR), 6 + i * 2) * 0.12 for i, f in enumerate([1568, 2093, 2637, 3136]))
save('disguise', mix((0, cloth), (0.18, spark)), 0.6, 0.25)


# ------------------------------------------------------------------ заново: игровые звуки «живее»
def whoosh(d, f0, f1, width=0.45):
    n = noise(d); out = np.zeros_like(n); step = 256
    for i in range(0, len(n), step):
        u = i / len(n); fc = f0 + (f1 - f0) * np.sin(np.pi * u)
        seg = n[max(0, i - 2048): i + step]
        y = bp(seg, fc * (1 - width), fc * (1 + width))
        out[i:i + step] = y[-len(out[i:i + step]):]
    return out * np.sin(np.pi * np.linspace(0, 1, len(n))) ** 2


# взмах подушкой: широкий мягкий «фух» ткани
save('swing', whoosh(0.32, 250, 1100, 0.55) + 0.3 * whoosh(0.32, 1500, 3500, 0.3), 0.55, 0.06)
# бросок: длиннее, с удаляющимся свистом ткани
save('throw', whoosh(0.5, 300, 1500, 0.5) * np.linspace(1, 0.6, int(0.5 * SR)), 0.55, 0.1)
# удар подушкой: «пумф» перьев (глухо, мягко) + шелест
thud = lp(noise(0.25), 500, 3) * expdec(int(0.25 * SR), 16) * 2.5
body = np.sin(2 * np.pi * np.cumsum(lerp_track([(0, 120), (1, 55)], int(0.22 * SR))) / SR) * expdec(int(0.22 * SR), 15)
rustle = bp(noise(0.5), 2500, 8000) * expdec(int(0.5 * SR), 7) * 0.3
save('knock', mix((0, thud), (0, body * 0.8), (0.03, rustle)), 0.9, 0.1)
# водомёт: «пщ-щик» — напор с бульканьем и щелчок курка
t = T(0.3)
press = np.minimum(1, t / 0.015) * np.exp(-t * 6)
jet = bp(noise(0.3), 1200, 6000) * press * (1 + 0.35 * np.sin(2 * np.pi * 28 * t))
click = bp(noise(0.02), 1500, 5000) * expdec(int(0.02 * SR), 150)
save('squirt', mix((0, click * 0.8), (0.01, jet)), 0.6, 0.08)
# всплеск: удар воды и капли разной высоты
spl = lp(noise(0.45), 3500) * expdec(int(0.45 * SR), 11) * (lerp_track([(0, 1), (1, 0.3)], int(0.45 * SR)))
drops = []
for _ in range(12):
    f0 = rng.uniform(700, 1300)
    dd = rng.uniform(0.03, 0.06)
    drops.append((0.06 + rng.uniform(0, 0.45), np.sin(2 * np.pi * np.cumsum(lerp_track([(0, f0), (1, f0 * 2.2)], int(dd * SR))) / SR) * expdec(int(dd * SR), 70) * env(int(dd * SR), 0.004, 0.01) * rng.uniform(0.2, 0.5)))
save('splash', mix((0, spl), *drops), 0.85, 0.15)
# поскользнулся в луже: шлёп-шлёп и «ой»
skid = bp(noise(0.25), 1000, 5000) * env(int(0.25 * SR), 0.01, 0.1) * 0.5
slap = lp(noise(0.12), 2200) * expdec(int(0.12 * SR), 35) * 1.5
oops = voice(0.25, [(0, 420), (0.4, 520), (1, 330)], [(0, 600, 1100, 2700), (1, 450, 850, 2600)], [(0, 0), (0.2, 1), (0.7, 0.7), (1, 0)], 0.12, None, 1.1) * 0.4
save('slip', mix((0, skid), (0.22, slap), (0.3, oops)), 0.75, 0.1)
# пуф: облачко дыма / перьев
puff = lp(noise(0.5), 1400) * env(int(0.5 * SR), 0.015, 0.35, 2.2)
save('poof', mix((0, puff), (0.02, bp(noise(0.35), 4000, 9000) * expdec(int(0.35 * SR), 9) * 0.15)), 0.55, 0.15)
# эмоция: мягкий «чпок» как от пузырька
pop = np.sin(2 * np.pi * np.cumsum(lerp_track([(0, 400), (1, 1100)], int(0.06 * SR))) / SR) * expdec(int(0.06 * SR), 60)
save('pop', pop + 0.2 * bp(noise(0.06), 1500, 5000) * expdec(int(0.06 * SR), 90), 0.5, 0.05)
# чих котика: короткий вдох «а-а» и звонкое «пчхи!»
inh = voice(0.22, [(0, 420), (1, 560)], [(0, 700, 1300, 2800), (1, 800, 1500, 2900)], [(0, 0), (0.4, 0.5), (1, 0.8)], 0.35, None, 1.2) * 0.5
burst = hp(noise(0.16), 1800, 3) * env(int(0.16 * SR), 0.004, 0.1, 2.5) * 1.3
chi = voice(0.12, [(0, 900), (1, 700)], [(0, 400, 2400, 3300), (1, 350, 2200, 3200)], [(0, 1), (0.5, 0.7), (1, 0)], 0.5, None, 1.0) * 0.5
save('sneeze', mix((0, inh), (0.26, burst), (0.27, chi)), 0.9, 0.12)
# мурлыканье: низкий рокот 25 Гц с шумом дыхания (вдох-выдох)
d = 1.6; t = T(d)
breath = 0.6 + 0.4 * np.sin(2 * np.pi * 1.25 * t) ** 2
pulses = (0.5 + 0.5 * np.sin(2 * np.pi * 26 * t)) ** 4
purr = lp(noise(d), 700, 3) * pulses * breath + 0.4 * np.sin(2 * np.pi * 52 * t) * pulses * breath
save('purr', purr * env(len(t), 0.08, 0.3), 0.7, 0.05)
# «ням-ням»: два чавка (щелчок + влажный шум)
def chomp():
    return bp(noise(0.07), 600, 3500) * env(int(0.07 * SR), 0.003, 0.05) + np.sin(2 * np.pi * 180 * T(0.07)) * expdec(int(0.07 * SR), 50) * 0.5
save('eat', mix((0, chomp()), (0.16, chomp() * 0.85), (0.33, chomp() * 0.7)), 0.7, 0.06)
print('ok')
