"""Звуки «Тайны особняка»: синтез с фильтрами и лёгкой реверберацией (не чиптюн и не Minecraft)."""
import numpy as np, wave, subprocess
from scipy.signal import butter, sosfilt, fftconvolve
SR = 44100
rng = np.random.default_rng(11)

def T(d): return np.arange(int(SR * d)) / SR
def noise(d): return rng.standard_normal(int(SR * d))
def bp(x, lo, hi, o=2): return sosfilt(butter(o, [lo, hi], 'band', fs=SR, output='sos'), x)
def lp(x, f, o=2): return sosfilt(butter(o, f, 'low', fs=SR, output='sos'), x)
def hp(x, f, o=2): return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x)
def adsr(n, a, d, s, r, sl=0.6):
    e = np.zeros(n); A, D, R = int(a * SR), int(d * SR), int(r * SR)
    A = max(1, A); e[:A] = np.linspace(0, 1, A)
    e[A:A + D] = np.linspace(1, sl, len(e[A:A + D]))
    e[A + D:] = sl
    if R > 0: e[-R:] *= np.linspace(1, 0, R) ** 1.5
    return e
def expdec(n, k): return np.exp(-np.arange(n) / SR * k)
def sweep(f0, f1, d, curve=1.0):
    t = np.linspace(0, 1, int(SR * d)) ** curve
    f = f0 + (f1 - f0) * t
    return np.sin(2 * np.pi * np.cumsum(f) / SR)
def bell(f, d, k=3.0):
    t = T(d)
    return sum(a * np.sin(2 * np.pi * f * m * t) * np.exp(-t * k * (1 + m * 0.4)) for m, a in [(1, 1), (2.01, 0.45), (3.0, 0.25), (4.2, 0.12)])
def pluck(f, d, k=5.0, bright=0.4):
    t = T(d); x = np.zeros_like(t)
    for m in range(1, 7):
        x += np.sin(2 * np.pi * f * m * t) * (bright ** (m - 1)) * np.exp(-t * k * m * 0.7)
    return x
IR = noise(0.9) * np.exp(-T(0.9) * 6.5); IR = lp(IR, 5000); IR /= np.sqrt(np.sum(IR ** 2))
def room(x, wet=0.22):
    y = fftconvolve(np.concatenate([x, np.zeros(int(0.5 * SR))]), IR)[: len(x) + int(0.5 * SR)]
    dry = np.concatenate([x, np.zeros(int(0.5 * SR))])
    return dry + wet * y * 0.5
def trim(x, thr=1e-3):
    a = np.abs(x); idx = np.where(a > thr * a.max())[0]
    return x[: idx[-1] + int(0.02 * SR)] if len(idx) else x
def save(name, x, vol=0.85, wet=0.2):
    if wet > 0: x = room(x, wet)
    x = trim(x)
    fade = min(len(x) // 4, int(0.01 * SR)); x[-fade:] *= np.linspace(1, 0, fade)
    x = x / max(1e-9, np.max(np.abs(x))) * vol
    pcm = (np.clip(x, -1, 1) * 32767).astype(np.int16)
    w = f'/tmp/snd2/{name}.wav'
    with wave.open(w, 'wb') as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes(pcm.tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', '5', f'/tmp/snd2/out/{name}.ogg'], check=True)
def mix(*parts):
    n = max(len(p[1]) + int(p[0] * SR) for p in parts); out = np.zeros(n)
    for st, x, *g in parts:
        s = int(st * SR); out[s:s + len(x)] += x * (g[0] if g else 1)
    return out
def nt(n): return 440 * 2 ** ((n - 69) / 12)

# ---- интерфейс
save('click', sweep(1800, 1200, 0.03) * expdec(int(0.03 * SR), 120) + bp(noise(0.03), 2000, 6000) * expdec(int(0.03 * SR), 200) * 0.3, 0.55, 0.05)
# монетка: звонкий двузвучный колокольчик
save('coin', mix((0, bell(nt(83), 0.35, 9) * 0.8), (0.07, bell(nt(88), 0.6, 6))), 0.7, 0.15)
save('item', mix(*[(i * 0.05, bell(nt(76 + s), 0.5, 7) * 0.7) for i, s in enumerate([0, 4, 7, 12])]), 0.7, 0.2)
# победа: светлое арпеджио + аккорд
fan = mix(*[(i * 0.11, pluck(nt(n), 0.9, 3.5, 0.5) * 0.8) for i, n in enumerate([60, 64, 67, 72])],
          (0.45, sum(bell(nt(n), 1.6, 2.2) for n in [72, 76, 79]) * 0.5),
          (0.45, sum(pluck(nt(n - 12), 1.6, 1.8, 0.3) for n in [60, 64, 67]) * 0.5))
save('fanfare', fan, 0.8, 0.3)
# проигрыш: «ва-ва-ваа» — тромбон вниз
def bone(f0, f1, d, vib=0.0):
    t = T(d); f = np.linspace(f0, f1, len(t)) * (1 + vib * np.sin(2 * np.pi * 6 * t))
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = sum(np.sin(ph * m) / m ** 1.2 for m in range(1, 9))
    return lp(x, 1800) * adsr(len(t), 0.03, 0.1, 0.8, 0.15, 0.8)
save('fail', mix((0, bone(nt(58), nt(57), 0.3)), (0.33, bone(nt(57), nt(56), 0.3)), (0.66, bone(nt(56), nt(53), 0.9, 0.025))), 0.55, 0.25)
# начало раунда: таинственный аккорд шкатулки + низкий гонг
save('round', mix((0, bell(nt(45), 2.2, 1.2) * 0.6), *[(0.12 * i, bell(nt(n), 1.4, 3) * 0.5) for i, n in enumerate([69, 72, 76, 80])]), 0.8, 0.35)

# ---- игра
# взмах подушкой: «вжух» — полосовой шум с бегущей частотой
def whoosh(d, f0, f1, q=0.5):
    n = noise(d); out = np.zeros_like(n); step = 256
    for i in range(0, len(n), step):
        t = i / len(n); fc = f0 + (f1 - f0) * np.sin(np.pi * t)
        seg = n[max(0, i - 2048): i + step]
        y = bp(seg, fc * (1 - q), fc * (1 + q))
        out[i:i + step] = y[-len(out[i:i + step]):]
    return out * np.sin(np.pi * np.linspace(0, 1, len(n))) ** 1.5
save('swing', whoosh(0.3, 400, 1600), 0.6, 0.1)
save('throw', whoosh(0.55, 300, 2200, 0.45), 0.6, 0.15)
# удар подушкой: мягкий «пумф» + шелест перьев
thud = sweep(110, 45, 0.25, 0.5) * expdec(int(0.25 * SR), 14)
puff = lp(noise(0.3), 900) * expdec(int(0.3 * SR), 12)
feathers = bp(noise(0.6), 3000, 8000) * expdec(int(0.6 * SR), 6) * 0.25
save('knock', mix((0, thud * 1.2), (0, puff * 0.9), (0.04, feathers)), 0.9, 0.15)
# водомёт: «пшшик» с напором
t = T(0.32); press = np.minimum(1, t / 0.02) * np.exp(-t * 7)
sq = bp(noise(0.32), 1800, 6500) * press + sweep(700, 420, 0.32) * press * 0.15
save('squirt', sq, 0.6, 0.12)
# плюх: всплеск + капли-«бульки»
spl = lp(noise(0.5), 2500) * expdec(int(0.5 * SR), 9)
drops = [(0.05 + rng.uniform(0, 0.4), sweep(rng.uniform(600, 900), rng.uniform(1400, 2200), 0.06, 0.6) * expdec(int(0.06 * SR), 40) * 0.5) for _ in range(9)]
save('splash', mix((0, spl), *drops), 0.85, 0.2)
# тайный ход: скрип двери + глухой стук
t = T(0.9); f = 380 + 140 * np.sin(2 * np.pi * 1.3 * t) + 60 * rng.standard_normal(len(t)).cumsum() / 400
creak = np.sin(2 * np.pi * np.cumsum(f) / SR); creak = np.sign(creak) * np.abs(creak) ** 0.3
creak = bp(creak * (1 + 0.6 * np.sin(2 * np.pi * 23 * t)), 300, 2500) * adsr(len(t), 0.05, 0.2, 0.7, 0.2)
save('secret', mix((0, creak * 0.6), (0.85, sweep(90, 50, 0.3) * expdec(int(0.3 * SR), 12)), (0.85, lp(noise(0.2), 600) * expdec(int(0.2 * SR), 20))), 0.75, 0.3)
# гром: треск + долгие раскаты
d = 3.2; t = T(d)
crack = hp(noise(0.25), 800) * expdec(int(0.25 * SR), 18)
rumble = lp(noise(d), 160, 4) * (0.6 + 0.4 * np.abs(np.sin(2 * np.pi * 0.9 * t + 1))) * np.exp(-t * 1.1) * 6
save('thunder', mix((0, crack * 0.8), (0.05, rumble)), 0.95, 0.3)
# поскользнулся: свисток «вжиуу» + шлёп
slide = sweep(500, 1500, 0.35, 0.7) * adsr(int(0.35 * SR), 0.01, 0.05, 0.9, 0.05) * 0.5
slide2 = sweep(1500, 400, 0.3, 1.5) * adsr(int(0.3 * SR), 0.01, 0.05, 0.9, 0.1) * 0.5
slap = lp(noise(0.15), 2500) * expdec(int(0.15 * SR), 30)
save('slip', mix((0, slide), (0.35, slide2), (0.66, slap)), 0.7, 0.15)
# водомёт: подобрать — щелчок-«качунк» и блеск
clk = lambda f: bp(noise(0.04), f, f * 2.5) * expdec(int(0.04 * SR), 90)
save('gun', mix((0, clk(1500)), (0.09, clk(900) * 1.2), (0.16, bell(nt(84), 0.5, 8) * 0.4), (0.22, bell(nt(91), 0.5, 8) * 0.3)), 0.7, 0.2)
# охота: удары часов + сердце
heart = lambda: sweep(70, 45, 0.12) * expdec(int(0.12 * SR), 25)
save('hunt', mix((0, bell(nt(48), 2.5, 1.0) * 0.9), (0, bell(nt(55), 2.5, 1.3) * 0.4), (0.9, heart()), (1.15, heart() * 0.8), (1.7, heart()), (1.95, heart() * 0.8)), 0.9, 0.35)
# эмоция: «чпок»
save('pop', sweep(300, 900, 0.07, 0.5) * expdec(int(0.07 * SR), 45), 0.5, 0.05)
# пуф: облачко
save('poof', mix((0, lp(noise(0.45), 1200) * adsr(int(0.45 * SR), 0.02, 0.1, 0.5, 0.3)), (0.05, bp(noise(0.4), 4000, 9000) * expdec(int(0.4 * SR), 8) * 0.2)), 0.6, 0.2)

# ---- музыка (петли)
def music(name, bpm, bars, prog, mel_density, rain, seed, bass_style):
    r = np.random.default_rng(seed)
    beat = 60 / bpm; total = bars * 4 * beat; n = int(total * SR)
    out = np.zeros(n + SR * 3)
    for b in range(bars):
        root, quality = prog[b % len(prog)]
        chord = [root, root + (3 if quality == 'm' else 4), root + 7]
        t0 = b * 4 * beat
        # мягкий пэд
        for c in chord:
            x = sum(np.sin(2 * np.pi * nt(c) * k * T(4 * beat)) / k ** 2 for k in (1, 2, 3))
            x *= np.sin(np.pi * np.linspace(0, 1, len(x))) ** 0.8
            s = int(t0 * SR); out[s:s + len(x)] += lp(x, 1200) * 0.05
        # бас
        for q in range(4 if bass_style == 'walk' else 2):
            note = chord[0] - 12 + ([0, 7, 12, 7][q] if bass_style == 'walk' else 0)
            x = pluck(nt(note), beat * (1 if bass_style == 'walk' else 2), 4, 0.35)
            s = int((t0 + q * beat * (1 if bass_style == 'walk' else 2)) * SR); out[s:s + len(x)] += x * 0.22
        # мелодия: шкатулка
        for st in range(8):
            if r.random() < mel_density:
                note = chord[r.integers(0, 3)] + 24 + (12 if r.random() < 0.2 else 0)
                x = bell(nt(note), 1.2, 4.0) * 0.12
                s = int((t0 + st * beat / 2) * SR); out[s:s + len(x)] += x
    # хвост петли — в начало (бесшовно)
    tail = out[n:].copy(); out = out[:n]; out[:len(tail)] += tail
    if rain > 0:
        rn = bp(rng.standard_normal(n), 800, 7000) * rain
        drops = np.zeros(n)
        for _ in range(int(total * 14)):
            p = rng.integers(0, n - 2000); drops[p:p + 400] += np.sin(2 * np.pi * rng.uniform(2000, 5000) * T(400 / SR)) * np.exp(-np.arange(400) / 60) * 0.05
        out += rn + drops
    x = room(out, 0.25)[:n]
    x = x / np.max(np.abs(x)) * 0.6
    pcm = (x * 32767).astype(np.int16)
    w = f'/tmp/snd2/{name}.wav'
    with wave.open(w, 'wb') as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes(pcm.tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', '4', f'/tmp/snd2/out/{name}.ogg'], check=True)
music('music_menu', 76, 8, [(57, 'm'), (53, 'M'), (50, 'm'), (52, 'M')], 0.5, 0.012, 3, 'slow')
music('music_play', 96, 8, [(57, 'm'), (57, 'm'), (53, 'M'), (52, 'M')], 0.35, 0.02, 5, 'walk')
