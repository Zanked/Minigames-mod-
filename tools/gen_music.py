"""Музыка мини-игр Mini Console: шесть закольцованных треков, синтез с нуля (никаких чужих сэмплов).
Запуск: python3 tools/gen_music.py <папка для .ogg>. Моно 32 кГц, Vorbis — около 250–400 КБ на трек."""
import sys, subprocess, wave
import numpy as np
from scipy.signal import lfilter, butter, sosfilt, fftconvolve

SR = 32000
rng = np.random.default_rng(42)
NAMES = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}


def midi(s):
    n = NAMES[s[0]]
    i = 1
    while i < len(s) and s[i] in '#b':
        n += 1 if s[i] == '#' else -1
        i += 1
    return n + 12 * (int(s[i:]) + 1)


def hz(m):
    return 440.0 * 2 ** ((m - 69) / 12)


def seq(text, start=0.0):
    """«C5:.5 A4:.5 r:1 F5:1» → [(доля, длительность, midi)]."""
    out, t = [], start
    for tok in text.split():
        name, d = tok.split(':')
        d = float(d)
        if name != 'r':
            out.append((t, d, midi(name)))
        t += d
    return out


def T(n):
    return np.arange(n) / SR


def lp(x, f, o=2):
    return sosfilt(butter(o, min(f, SR * 0.45), 'low', fs=SR, output='sos'), x)


def hp(x, f, o=2):
    return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x)


def bp(x, lo, hi, o=2):
    return sosfilt(butter(o, [lo, min(hi, SR * 0.45)], 'band', fs=SR, output='sos'), x)


def env(n, a, r, total=None):
    e = np.ones(n)
    na = max(1, int(a * SR))
    e[:na] = np.linspace(0, 1, na)
    nr = min(n, max(1, int(r * SR)))
    e[-nr:] *= np.linspace(1, 0, nr)
    return e


# ------------------------------------------------------------------ инструменты (возвращают волну ноты)
def epiano(f, dur):
    n = int((dur + 1.2) * SR); t = T(n)
    idx = 1.8 * np.exp(-t * 3) + 0.25
    mod = np.sin(2 * np.pi * f * t) * idx
    x = np.sin(2 * np.pi * f * t + mod) * np.exp(-t * 1.6)
    x += 0.25 * np.sin(2 * np.pi * f * 2 * t) * np.exp(-t * 4)
    x *= 1 + 0.08 * np.sin(2 * np.pi * 4.5 * t)
    return x * env(n, 0.003, 0.25)


def piano(f, dur):
    n = int((dur + 1.6) * SR); t = T(n)
    x = np.zeros(n)
    for k in range(1, 9):
        fk = f * k * np.sqrt(1 + 0.0004 * k * k)
        if fk > SR * 0.45:
            break
        x += np.sin(2 * np.pi * fk * t) * (0.9 ** k / k ** 0.6) * np.exp(-t * (1.2 + 0.7 * k) * (f / 400) ** 0.3)
    hammer = lp(rng.standard_normal(n), 2500) * np.exp(-t * 120) * 0.15
    damp = np.ones(n)
    nd = int(dur * SR)
    if nd < n:
        damp[nd:] = np.exp(-np.arange(n - nd) / SR * 10)
    return (x + hammer) * damp * env(n, 0.002, 0.05)


def ks(f, dur, bright=0.5, decay=0.996):
    """Щипок струны (Карплус — Стронг): гитара, пиццикато."""
    n = int((dur + 0.8) * SR)
    N = max(2, int(SR / f))
    burst = lp(rng.uniform(-1, 1, N), 1000 + 6000 * bright)
    x = np.zeros(n); x[:N] = burst
    a = np.zeros(N + 2); a[0] = 1; a[N] = -decay * 0.5; a[N + 1] = -decay * 0.5
    y = lfilter([1], a, x)
    nd = int(dur * SR)
    if nd < n:
        y[nd:] *= np.exp(-np.arange(n - nd) / SR * 12)
    return y * env(n, 0.001, 0.05)


def marimba(f, dur):
    n = int(0.9 * SR); t = T(n)
    x = np.sin(2 * np.pi * f * t) * np.exp(-t * 5) + 0.35 * np.sin(2 * np.pi * f * 3.93 * t) * np.exp(-t * 14)
    x += 0.08 * np.sin(2 * np.pi * f * 9.2 * t) * np.exp(-t * 40)
    return x * env(n, 0.002, 0.05)


def vibes(f, dur):
    n = int((dur + 1.8) * SR); t = T(n)
    x = (np.sin(2 * np.pi * f * t) + 0.3 * np.sin(2 * np.pi * f * 4 * t) * np.exp(-t * 3)) * np.exp(-t * 1.3)
    x *= 1 + 0.25 * np.sin(2 * np.pi * 5.5 * t)
    return x * env(n, 0.003, 0.1)


def synth_pluck(f, dur, close=6.0):
    """Пила с закрывающимся фильтром (каждая гармоника затухает быстрее старших)."""
    n = int((dur + 0.4) * SR); t = T(n)
    x = np.zeros(n)
    for k in range(1, 24):
        if f * k > SR * 0.42:
            break
        x += np.sin(2 * np.pi * f * k * t + k) / k * np.exp(-t * close * (1 + k * 0.6))
    return x * env(n, 0.003, 0.08)


def pad(f, dur):
    n = int((dur + 0.8) * SR); t = T(n)
    x = np.zeros(n)
    for det in (-0.12, 0.0, 0.13):
        ff = f * 2 ** (det / 12)
        for k in range(1, 10):
            if ff * k > 3500:
                break
            x += np.sin(2 * np.pi * ff * k * t + det * 7 + k) / k
    a = min(0.5, dur * 0.4)
    return lp(x, 1600) * env(n, a, 0.8) * 0.35


def lead(f, dur, shape='square'):
    n = int((dur + 0.15) * SR); t = T(n)
    vib = 1 + 0.006 * np.sin(2 * np.pi * 5.5 * t) * np.clip((t - 0.15) * 4, 0, 1)
    ph = 2 * np.pi * f * np.cumsum(vib) / SR
    x = np.zeros(n)
    for k in range(1, 16):
        if f * k > 5000:
            break
        if shape == 'square' and k % 2 == 0:
            continue
        x += np.sin(ph * k) / k
    return lp(x, 3200) * env(n, 0.012, 0.12)


def clarinet(f, dur):
    n = int((dur + 0.12) * SR); t = T(n)
    vib = 1 + 0.005 * np.sin(2 * np.pi * 5 * t) * np.clip((t - 0.2) * 3, 0, 1)
    ph = 2 * np.pi * f * np.cumsum(vib) / SR
    x = sum(np.sin(ph * k) * a for k, a in [(1, 1), (3, 0.45), (5, 0.25), (7, 0.12), (9, 0.06)])
    x += lp(rng.standard_normal(n), 3000) * 0.04
    return lp(x, 2800) * env(n, 0.04, 0.1)


def bass(f, dur, pluck=True):
    n = int((dur + 0.1) * SR); t = T(n)
    x = np.sin(2 * np.pi * f * t) + 0.35 * np.sin(2 * np.pi * f * 2 * t) * np.exp(-t * 6) + 0.15 * np.sin(2 * np.pi * f * 3 * t) * np.exp(-t * 10)
    e = np.exp(-t * 3) if pluck else np.ones(n)
    return x * e * env(n, 0.004, 0.06)


def kick():
    n = int(0.35 * SR); t = T(n)
    f = 45 + 80 * np.exp(-t * 30)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 9) + lp(rng.standard_normal(n), 3000) * np.exp(-t * 200) * 0.2


def snare(soft=1.0):
    n = int(0.25 * SR); t = T(n)
    return (bp(rng.standard_normal(n), 1500, 7000) * np.exp(-t * 18) * 0.7 + np.sin(2 * np.pi * 190 * t) * np.exp(-t * 25) * 0.5) * soft


def clap():
    n = int(0.25 * SR); t = T(n); x = np.zeros(n)
    for d in (0, 0.012, 0.024):
        s = int(d * SR); x[s:] += bp(rng.standard_normal(n - s), 900, 5000) * np.exp(-T(n - s) * (60 if d < 0.02 else 14))
    return x * 0.6


def hat(open_=False):
    n = int((0.25 if open_ else 0.06) * SR); t = T(n)
    return hp(rng.standard_normal(n), 7000) * np.exp(-t * (12 if open_ else 70)) * 0.35


def shaker():
    n = int(0.09 * SR); t = T(n)
    return bp(rng.standard_normal(n), 5000, 12000) * np.sin(np.pi * t / t[-1]) * 0.25


def brush():
    n = int(0.3 * SR); t = T(n)
    return bp(rng.standard_normal(n), 2000, 9000) * np.exp(-t * 9) * 0.25


# ------------------------------------------------------------------ сведение
class Track:
    def __init__(self, bpm, bars, beats_per_bar=4):
        self.bpm = bpm
        self.beat = 60.0 / bpm
        self.len = bars * beats_per_bar * self.beat
        self.n = int(self.len * SR)
        self.bus = {}

    def _add(self, bus, x, at, gain):
        if bus not in self.bus:
            self.bus[bus] = np.zeros(self.n + SR * 4)
        s = int(at * SR)
        e = min(len(self.bus[bus]), s + len(x))
        self.bus[bus][s:e] += x[: e - s] * gain

    def notes(self, bus, inst, events, gain=1.0, offset_beats=0.0, transpose=0, swing=0.0, **kw):
        for (b, d, m) in events:
            bb = b + offset_beats
            if swing and abs((bb * 2) % 2 - 1) < 1e-6:
                bb += swing
            vel = gain * (0.85 + 0.15 * rng.random())
            self._add(bus, inst(hz(m + transpose), d * self.beat, **kw), bb * self.beat, vel)

    def hit(self, bus, sound, beat, gain=1.0):
        self._add(bus, sound, beat * self.beat, gain * (0.85 + 0.15 * rng.random()))

    def render(self, mix, reverb=0.25, rv_len=1.6, delay_bus=None, delay_beats=0.75, delay_fb=0.3):
        out = np.zeros(self.n + SR * 4)
        for name, x in self.bus.items():
            g = mix.get(name, 1.0)
            y = x * g
            if name == delay_bus:
                d = int(delay_beats * self.beat * SR)
                echo = np.zeros_like(y)
                cur = y.copy()
                for _ in range(4):
                    cur = np.concatenate([np.zeros(d), cur[:-d]]) * delay_fb
                    echo += lp(cur, 3500)
                y = y + echo
            out += y
        ir = rng.standard_normal(int(rv_len * SR)) * np.exp(-T(int(rv_len * SR)) * 5.0 / rv_len)
        ir = lp(ir, 4500); ir /= np.sqrt(np.sum(ir ** 2))
        wet = fftconvolve(out, ir)[: len(out)] * 0.35
        out = out + wet * reverb / 0.25
        # хвост — в начало: петля без шва
        x = out[: self.n].copy()
        tail = out[self.n:]
        x[: len(tail)] += tail[: len(x)]
        x = hp(x, 35)
        x = np.tanh(x / np.max(np.abs(x)) * 1.4) / np.tanh(1.4)
        rms = np.sqrt(np.mean(x ** 2))
        x *= 0.17 / rms
        return np.clip(x, -0.98, 0.98)


def save(x, path):
    pcm = (x * 32767).astype(np.int16)
    w = path + '.wav'
    with wave.open(w, 'wb') as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR); f.writeframes(pcm.tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-ar', '24000', '-c:a', 'libvorbis', '-q:a', '0', path + '.ogg'], check=True)


def chord(root, kind):
    iv = {'M': [0, 4, 7], 'm': [0, 3, 7], 'M7': [0, 4, 7, 11], 'm7': [0, 3, 7, 10], '7': [0, 4, 7, 10], 'sus': [0, 5, 7], 'add9': [0, 4, 7, 14]}[kind]
    r = midi(root)
    return [r + i for i in iv]


OUT = sys.argv[1] if len(sys.argv) > 1 else "music_out"
which = sys.argv[2:] or ['runner_play', 'runner_menu', 'boom_play', 'boom_menu', 'mystery_menu', 'mystery_play']


def bars_of(text_bars, start_bar, bpb=4):
    ev = []
    for i, b in enumerate(text_bars):
        ev += seq(b, (start_bar + i) * bpb)
    return ev


def arp16(tr, ch, bar, gain, inst=synth_pluck, pattern=(0, 1, 2, 3, 2, 1, 2, 3, 0, 1, 2, 3, 2, 1, 3, 2), octave=0):
    notes = sorted(ch) + [sorted(ch)[0] + 12]
    ev = [(bar * 4 + i * 0.25, 0.25, notes[p % len(notes)] + octave) for i, p in enumerate(pattern)]
    tr.notes('arp', inst, ev, gain)


# ====================================================== Лапки прочь! — бег (электро-поп, 124)
def runner_play():
    tr = Track(124, 32)
    prog = [('F3', 'M'), ('D3', 'm'), ('A#2', 'M'), ('C3', 'M')]
    progB = [('D3', 'm'), ('A#2', 'M'), ('F3', 'M'), ('C3', 'M')]
    for bar in range(32):
        sec = 'intro' if bar < 4 else 'A' if bar < 12 else 'B' if bar < 20 else 'A2' if bar < 28 else 'out'
        root, kind = (progB if sec == 'B' else prog)[bar % 4]
        ch = chord(root, kind)
        arp16(tr, [c + 12 for c in ch], bar, 0.28 if sec != 'out' else 0.35)
        tr.notes('pad', pad, [(bar * 4, 4, c + 12) for c in ch], 0.5)
        if sec != 'intro':
            for e in range(8):
                tr.notes('bass', bass, [(bar * 4 + e * 0.5, 0.45, ch[0] - 12 + (12 if e % 2 else 0))], 0.55)
        drums = sec in ('A', 'B', 'A2')
        for b in range(4):
            t = bar * 4 + b
            if drums or (sec == 'intro' and bar >= 2):
                tr.hit('drums', kick(), t, 0.9)
            if drums and b in (1, 3):
                tr.hit('drums', clap(), t, 0.6)
            tr.hit('drums', hat(), t + 0.5, 0.45 if drums else 0.3)
            if drums:
                for s in (0.25, 0.75):
                    tr.hit('drums', shaker(), t + s, 0.4)
    A = ["C5:.5 A4:.5 C5:.5 F5:1 E5:.5 D5:.5 C5:.5", "D5:1 A4:.5 D5:.5 F5:1.5 r:.5",
         "D5:.5 C5:.5 D5:.5 F5:1 G5:.5 F5:.5 D5:.5", "E5:1.5 D5:.5 C5:1 r:1",
         "C5:.5 A4:.5 C5:.5 F5:1 E5:.5 D5:.5 C5:.5", "D5:1 A4:.5 D5:.5 F5:1 A5:1",
         "G5:.5 F5:.5 D5:.5 F5:.5 G5:1 A5:.5 A#5:.5", "A5:.75 G5:.75 E5:.5 F5:2"]
    B = ["A5:1.5 G5:.5 F5:1 E5:1", "D5:2 F5:1 A5:1", "C6:1.5 A#5:.5 A5:1 F5:1", "G5:3 r:1",
         "A5:1.5 G5:.5 F5:1 E5:1", "D5:2 F5:1 D5:1", "C5:1 F5:1 A5:1 C6:1", "A#5:.5 A5:.5 G5:1 E5:2"]
    tr.notes('lead', lead, bars_of(A, 4), 0.45)
    tr.notes('lead', lead, bars_of(B, 12), 0.45)
    tr.notes('lead', lead, bars_of(A, 20), 0.45)
    tr.notes('lead2', marimba, bars_of(A, 20), 0.35, transpose=-12)
    return tr.render({'arp': 0.8, 'pad': 0.55, 'bass': 1.0, 'drums': 0.8, 'lead': 0.9, 'lead2': 0.6}, reverb=0.22, delay_bus='lead')


# ====================================================== Лапки прочь! — меню (lo-fi, электропиано)
def runner_menu():
    tr = Track(84, 16)
    prog = [('F3', 'M7'), ('E3', 'm7'), ('D3', 'm7'), ('C3', 'add9')]
    for bar in range(16):
        root, kind = prog[bar % 4]
        ch = chord(root, kind)
        tr.notes('keys', epiano, [(bar * 4, 2.4, c + 12) for c in ch], 0.4)
        tr.notes('keys', epiano, [(bar * 4 + 2.5, 1.4, c + 12) for c in ch[1:]], 0.25)
        tr.notes('bass', bass, [(bar * 4, 2.5, ch[0] - 12), (bar * 4 + 3, 1, ch[0] - 12 + 7)], 0.6)
        if bar >= 2:
            for b in range(4):
                t = bar * 4 + b
                if b in (0, 2):
                    tr.hit('drums', kick(), t + (0.5 if b == 2 else 0), 0.55)
                if b in (1, 3):
                    tr.hit('drums', brush(), t, 0.9)
                tr.hit('drums', hat(), t + 0.55, 0.25)
                tr.hit('drums', hat(), t, 0.18)
    M = ["A5:1.5 G5:.5 E5:2", "G5:1 F5:1 D5:2", "F5:1.5 E5:.5 C5:1 D5:1", "E5:4"]
    M2 = ["A5:1.5 C6:.5 A5:1 G5:1", "G5:1 F5:1 E5:1 D5:1", "F5:1 E5:1 D5:1 C5:1", "C5:4"]
    tr.notes('mel', vibes, bars_of(M, 4), 0.35)
    tr.notes('mel', vibes, bars_of(M2, 8), 0.35)
    tr.notes('mel', vibes, bars_of(M, 12), 0.3)
    return tr.render({'keys': 1.0, 'bass': 0.8, 'drums': 0.7, 'mel': 0.8}, reverb=0.35, rv_len=1.8, delay_bus='mel', delay_beats=0.75)


# ====================================================== Хлопушки — бой (фанк-электроника, 116)
def boom_play():
    tr = Track(116, 32)
    progA = [('A2', 'm'), ('F2', 'M'), ('C3', 'M'), ('G2', 'M')]
    progB = [('F2', 'M'), ('G2', 'M'), ('E2', 'm'), ('A2', 'm'), ('D3', 'm'), ('G2', 'M'), ('C3', 'M'), ('C3', 'M')]
    for bar in range(32):
        B = 16 <= bar < 24
        root, kind = (progB[(bar - 16) % 8] if B else progA[bar % 4])
        ch = chord(root, kind)
        # синт-бас с оттяжкой
        for (o, d, iv) in [(0, .5, 0), (.75, .25, 12), (1.5, .5, 0), (2.5, .25, 7), (3, .5, 0), (3.5, .25, 12)]:
            tr.notes('bass', bass, [(bar * 4 + o, d, ch[0] + iv)], 0.6)
        # аккорды-«стабы» на слабые доли
        for o in (0.5, 1.5, 2.5, 3.5):
            tr.notes('stab', epiano, [(bar * 4 + o, 0.3, c + 24) for c in ch], 0.18)
        if bar >= 2:
            for b in range(4):
                t = bar * 4 + b
                if b in (0, 2) or (b == 2 and True):
                    tr.hit('drums', kick(), t, 0.85)
                if b == 2:
                    tr.hit('drums', kick(), t + 0.75, 0.5)
                if b in (1, 3):
                    tr.hit('drums', snare(), t, 0.6)
                for s in (0, 0.25, 0.5, 0.75):
                    tr.hit('drums', shaker(), t + s, 0.35 if s in (0.25, 0.75) else 0.2)
    A = ["E5:.5 A5:.5 r:.25 G5:.25 A5:.5 C6:.5 B5:.5 A5:.5 G5:.5", "A5:.75 F5:.75 C5:.5 F5:.5 G5:.5 A5:1",
         "G5:.5 E5:.5 C5:.5 E5:.5 G5:.5 C6:.5 B5:.5 G5:.5", "B5:.75 A5:.75 G5:.5 D5:1 r:1",
         "E5:.5 A5:.5 r:.25 G5:.25 A5:.5 C6:.5 B5:.5 A5:.5 G5:.5", "A5:.75 F5:.75 C5:.5 F5:.5 G5:.5 A5:1",
         "G5:.5 E5:.5 C5:.5 E5:.5 G5:.5 C6:.5 B5:.5 G5:.5", "B5:.5 C6:.5 D6:.5 B5:.5 G5:2"]
    Bm = ["C6:1 A5:1 F5:1 A5:1", "B5:1 G5:1 D5:1 B5:1", "G5:1.5 E5:.5 B4:1 E5:1", "A5:2 C6:2",
          "F5:1 A5:1 D6:1.5 C6:.5", "B5:1 A5:1 G5:1 F5:1", "E5:2 G5:2", "C6:4"]
    tr.notes('lead', marimba, bars_of(A, 0), 0.5)
    tr.notes('lead', marimba, bars_of(A, 8), 0.5)
    tr.notes('lead2', lead, bars_of(Bm, 16), 0.32, shape='saw')
    tr.notes('lead', marimba, bars_of(A, 24), 0.5)
    tr.notes('lead2', lead, bars_of(A, 24), 0.2, transpose=-12)
    return tr.render({'bass': 1.0, 'stab': 0.8, 'drums': 0.8, 'lead': 1.0, 'lead2': 0.8}, reverb=0.2, delay_bus='lead2', delay_beats=0.5)


# ====================================================== Хлопушки — меню (укулеле и маримба)
def boom_menu():
    tr = Track(98, 16)
    prog = [('C4', 'M'), ('A3', 'm'), ('F3', 'M'), ('G3', 'M')]
    for bar in range(16):
        ch = chord(*prog[bar % 4])
        for o in (0, 1, 1.5, 2.5, 3, 3.5):
            for k, c in enumerate(ch):
                tr.notes('uke', ks, [(bar * 4 + o + k * 0.012, 0.45, c)], 0.28 if o in (0, 2.5) else 0.18, bright=0.6)
        tr.notes('bass', bass, [(bar * 4, 1.5, ch[0] - 24), (bar * 4 + 2, 1.5, ch[0] - 24 + 7)], 0.5)
        for b in range(4):
            tr.hit('perc', shaker(), bar * 4 + b + 0.5, 0.4)
            if b in (1, 3) and bar >= 4:
                tr.hit('perc', clap(), bar * 4 + b, 0.25)
    M = ["E5:1 G5:1 C6:1.5 B5:.5", "A5:1 G5:1 E5:2", "F5:1 A5:1 C6:1 A5:1", "G5:3 r:1",
         "E5:1 G5:1 C6:1.5 B5:.5", "A5:1 G5:1 E5:2", "F5:1 A5:1 G5:1 B5:1", "C6:4"]
    tr.notes('mel', marimba, bars_of(M, 4), 0.5)
    tr.notes('mel', marimba, bars_of(M[:4], 12), 0.45)
    return tr.render({'uke': 1.0, 'bass': 0.8, 'perc': 0.7, 'mel': 0.9}, reverb=0.3)


# ====================================================== Тайна особняка — меню (ноктюрн, фортепиано, 3/4)
def mystery_menu():
    tr = Track(72, 24, 3)
    prog = ['Am', 'Am', 'F', 'F', 'Dm', 'Dm', 'E', 'E', 'Am', 'Am', 'F', 'F', 'Dm', 'E', 'Am', 'Am', 'C', 'C', 'G', 'G', 'F', 'F', 'E', 'E']
    roots = {'Am': ('A2', 'm'), 'F': ('F2', 'M'), 'Dm': ('D3', 'm'), 'E': ('E2', 'M'), 'C': ('C3', 'M'), 'G': ('G2', 'M')}
    for bar, name in enumerate(prog):
        r = chord(*roots[name])
        pat = [r[0], r[2], r[1] + 12, r[2], r[1] + 12 + 0, r[2] + 12]
        tr.notes('lh', piano, [(bar * 3 + i * 0.5, 0.9, n) for i, n in enumerate(pat)], 0.32)
        tr.notes('str', pad, [(bar * 3, 3, c + 24) for c in r], 0.22)
    A = ["E5:2 A5:1", "C6:1.5 B5:.5 A5:1", "A5:2 F5:1", "E5:3", "D5:1 F5:1 A5:1", "D6:2 C6:1", "B5:2 G#5:1", "E5:3"]
    A2 = ["E5:2 A5:1", "C6:1.5 B5:.5 A5:1", "C6:1 D6:1 E6:1", "F6:2 E6:1", "D6:1.5 C6:.5 B5:1", "B5:1.5 A5:.5 G#5:1", "A5:3", "r:3"]
    Bm = ["G5:1 C6:1 E6:1", "E6:2 D6:1", "D6:1 B5:1 G5:1", "B5:2 A5:1", "A5:1 C6:1 F6:1", "E6:1.5 D6:.5 C6:1", "B5:2 G#5:1", "E5:3"]
    tr.notes('rh', piano, bars_of(A, 0, 3), 0.55)
    tr.notes('rh', piano, bars_of(A2, 8, 3), 0.55)
    tr.notes('rh', piano, bars_of(Bm, 16, 3), 0.5)
    return tr.render({'lh': 1.0, 'rh': 1.0, 'str': 0.7}, reverb=0.45, rv_len=2.4)


# ====================================================== Тайна особняка — игра (крадущийся джаз, 100)
def mystery_play():
    tr = Track(100, 32)
    secA = ['Dm', 'Dm', 'Gm', 'Gm', 'Bb', 'A7', 'Dm', 'A7']
    secB = ['Gm', 'C', 'F', 'Bb', 'Gm', 'A7', 'Dm', 'Dm']
    roots = {'Dm': ('D2', 'm'), 'Gm': ('G2', 'm'), 'Bb': ('A#2', 'M'), 'A7': ('A2', '7'), 'C': ('C3', 'M'), 'F': ('F2', 'M')}
    prog = secA + secA + secB + secA
    for bar, name in enumerate(prog):
        r = chord(*roots[name])
        nxt = chord(*roots[prog[(bar + 1) % len(prog)]])[0]
        walk = [r[0], r[2], r[0] + 12, nxt + (1 if (bar % 2) else -1)]
        tr.notes('bass', ks, [(bar * 4 + i, 0.8, n) for i, n in enumerate(walk)], 0.7, bright=0.25, decay=0.993)
        tr.notes('keys', epiano, [(bar * 4 + 1.5, 0.4, c + 12) for c in r[1:]], 0.16)
        tr.notes('keys', epiano, [(bar * 4 + 3.5, 0.3, c + 12) for c in r[1:]], 0.12)
        for b in range(4):
            t = bar * 4 + b
            tr.hit('drums', brush(), t, 0.5 if b in (1, 3) else 0.25)
            tr.hit('drums', hat(), t + 0.66, 0.2)
            if b == 0 and bar >= 8:
                tr.hit('drums', kick(), t, 0.4)
    A = ["D5:.5 r:.5 F5:.5 r:.5 A5:1 G#5:.5 A5:.5", "F5:1 E5:.5 D5:.5 r:2", "G5:.5 r:.5 A#5:.5 r:.5 D6:1 C#6:.5 D6:.5",
         "A#5:1 A5:.5 G5:.5 r:2", "F5:.5 G5:.5 A5:.5 A#5:.5 D6:1 A#5:1", "A5:1.5 G5:.5 E5:1 C#5:1",
         "D5:.5 r:.5 A4:.5 r:.5 D5:1 F5:1", "E5:2 r:2"]
    Bm = ["D6:2 A#5:2", "C6:2 A5:2", "A5:1 G5:1 F5:1 A5:1", "D6:3 r:1", "A#5:1 A5:1 G5:1 A#5:1", "A5:1 G5:1 F5:1 E5:1",
          "F5:2 E5:1 D5:1", "D5:4"]
    tr.notes('vib', vibes, bars_of(A, 0), 0.3)
    tr.notes('clar', clarinet, bars_of(A, 8), 0.4)
    tr.notes('vib', vibes, bars_of(Bm, 16), 0.38)
    tr.notes('clar', clarinet, bars_of(A, 24), 0.4)
    return tr.render({'bass': 1.0, 'keys': 0.8, 'drums': 0.8, 'vib': 0.9, 'clar': 0.9}, reverb=0.3, rv_len=1.6, delay_bus='vib', delay_beats=0.75)


for name in which:
    x = globals()[name]()
    save(x, f'{OUT}/{name}')
    print(name, round(len(x) / SR, 1), 's')
