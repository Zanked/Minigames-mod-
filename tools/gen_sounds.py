"""Синтез всех звуков 3D-игры (оружие, шаги, гранаты, бомба, интерфейс, окружение) -> ogg (моно)."""
import numpy as np, subprocess, os, sys
from scipy.signal import butter, lfilter

SR = 44100
OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(7)

def t(d): return np.arange(int(SR * d)) / SR
def noise(d): return rng.uniform(-1, 1, int(SR * d))
def lp(x, f, o=2): b, a = butter(o, min(f / (SR / 2), 0.99), 'low'); return lfilter(b, a, x)
def hp(x, f, o=2): b, a = butter(o, min(f / (SR / 2), 0.99), 'high'); return lfilter(b, a, x)
def bp(x, lo, hi, o=2): b, a = butter(o, [lo / (SR / 2), min(hi / (SR / 2), 0.99)], 'band'); return lfilter(b, a, x)
def env(n, a, d, curve=4.0):
    e = np.ones(n)
    na = max(1, int(SR * a))
    e[:na] = np.linspace(0, 1, na)
    rest = n - na
    if rest > 0: e[na:] = np.exp(-np.linspace(0, curve, rest) * (1.0 / max(d, 1e-3)) * (rest / SR))
    return e
def decay(n, tau): return np.exp(-np.arange(n) / (SR * tau))
def pad(x, d):
    n = int(SR * d)
    return np.pad(x, (0, max(0, n - len(x))))[:max(n, len(x))]
def reverb(x, amt=0.25, room=0.05):
    out = x.copy()
    for k, g in [(int(SR * room), 0.5), (int(SR * room * 1.37), 0.4), (int(SR * room * 1.9), 0.3), (int(SR * room * 2.7), 0.22)]:
        y = np.zeros(len(x) + k * 6)
        y[:len(x)] = x
        for i in range(1, 6):
            y[k * i:k * i + len(x)] += x * (g ** i)
        out = np.pad(out, (0, len(y) - len(out))) + amt * y[:len(y)] * 0.5
    return out
def norm(x, peak=0.89):
    m = np.max(np.abs(x)) + 1e-9
    return x / m * peak
def save(name, x, peak=0.89):
    x = norm(x, peak)
    fade = min(len(x), int(SR * 0.01))
    x[-fade:] *= np.linspace(1, 0, fade)
    raw = (x * 32767).astype(np.int16).tobytes()
    p = subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-",
                        "-c:a", "libvorbis", "-q:a", "4", f"{OUT}/{name}.ogg"], input=raw)
    assert p.returncode == 0, name

def gunshot(name, body=180, crack=3000, length=0.5, punch=1.0, tail=0.3, bright=1.0, suppressed=False):
    n = int(SR * length)
    tt = np.arange(n) / SR
    # хлопок: шум с быстрым спадом
    c = hp(noise(length), crack * 0.6) * decay(n, 0.012 * bright)
    # тело выстрела: низкий удар с падающей частотой
    f = body * (1 + 2.5 * np.exp(-tt * 40))
    thump = np.sin(2 * np.pi * np.cumsum(f) / SR) * decay(n, 0.06 * punch)
    mid = bp(noise(length), body * 2, crack) * decay(n, 0.035 * punch)
    x = 0.9 * c + 0.9 * thump + 0.7 * mid
    if suppressed:
        x = lp(x, 1800) * 0.7 + 0.2 * bp(noise(length), 2500, 6000) * decay(n, 0.01)
    x = reverb(x, tail, 0.045)
    return x

save("ak", gunshot("ak", 120, 2600, 0.7, 1.2, 0.35))
save("m4", gunshot("m4", 150, 3400, 0.6, 1.0, 0.3, 0.8))
save("famas", gunshot("famas", 170, 3800, 0.55, 0.9, 0.28, 0.8))
save("galil", gunshot("galil", 130, 2800, 0.65, 1.1, 0.32))
save("mp5", gunshot("mp5", 210, 3800, 0.45, 0.7, 0.22, 0.7))
save("ump", gunshot("ump", 170, 3000, 0.5, 0.85, 0.24, 0.8))
save("p90", gunshot("p90", 230, 4200, 0.42, 0.6, 0.2, 0.6))
save("glock", gunshot("glock", 240, 3600, 0.4, 0.6, 0.2, 0.7))
save("usp", gunshot("usp", 200, 2000, 0.35, 0.5, 0.1, 0.6, suppressed=True))
save("deagle", gunshot("deagle", 90, 2200, 0.9, 1.7, 0.45, 1.3))
save("revolver", gunshot("revolver", 85, 2100, 1.0, 1.9, 0.5, 1.4))
save("awp", gunshot("awp", 70, 2000, 1.4, 2.4, 0.6, 1.6))
save("scout", gunshot("scout", 110, 3200, 1.0, 1.5, 0.45, 1.1))
save("pump", gunshot("pump", 80, 1800, 0.9, 2.0, 0.45, 1.5))
save("autoshot", gunshot("autoshot", 95, 2000, 0.8, 1.6, 0.4, 1.3))

def click(f=2500, d=0.03, amp=1.0):
    n = int(SR * d)
    return amp * bp(noise(d), f * 0.6, f * 1.6) * decay(n, d / 5)
def seq(parts):
    total = max(int(SR * (o + len(p) / SR)) for o, p in parts)
    y = np.zeros(total + 10)
    for o, p in parts:
        i = int(SR * o)
        y[i:i + len(p)] += p
    return y
save("reload", seq([(0.0, click(1800, 0.05)), (0.08, click(900, 0.06, 0.8)), (0.55, click(2200, 0.05)), (0.62, click(1200, 0.07, 1.0)), (0.9, click(3000, 0.04, 0.7))]))
save("shell", seq([(0.0, click(1500, 0.05)), (0.06, click(3000, 0.03, 0.6))]))
save("dry", click(3500, 0.05))
save("draw", seq([(0.0, click(2600, 0.05, 0.6)), (0.1, click(1400, 0.06, 0.8))]))
save("zoom", seq([(0.0, click(4000, 0.02, 0.6)), (0.04, click(2500, 0.03, 0.5))]))
def swish(d=0.25, lo=600, hi=4000):
    n = int(SR * d)
    e = np.sin(np.linspace(0, np.pi, n)) ** 2
    return bp(noise(d), lo, hi) * e
save("knife", swish(0.22, 1200, 6000))
save("knifehit", seq([(0, swish(0.12, 900, 5000)), (0.08, lp(noise(0.1), 600) * decay(int(SR * 0.1), 0.02))]))
save("throw", swish(0.3, 300, 2500))
for i in range(3):
    save(f"step_sand{i}", lp(noise(0.16), 900 + i * 150) * env(int(SR * 0.16), 0.01, 0.4, 5) * 0.8)
    save(f"step_stone{i}", (bp(noise(0.1), 300 + i * 80, 2500) * decay(int(SR * 0.1), 0.018) + 0.5 * lp(noise(0.1), 200) * decay(int(SR * 0.1), 0.02)))
    save(f"step_wood{i}", (np.sin(2 * np.pi * (160 + i * 25) * t(0.14)) * decay(int(SR * 0.14), 0.03) + 0.4 * bp(noise(0.14), 400, 2000) * decay(int(SR * 0.14), 0.015)))
    save(f"step_metal{i}", (np.sin(2 * np.pi * (520 + i * 70) * t(0.25)) * decay(int(SR * 0.25), 0.06) * 0.6 + bp(noise(0.25), 1500, 5000) * decay(int(SR * 0.25), 0.01)))
    save(f"step_carpet{i}", lp(noise(0.12), 500) * env(int(SR * 0.12), 0.01, 0.3, 5))
save("land", lp(noise(0.3), 400) * decay(int(SR * 0.3), 0.05) + 0.4 * np.sin(2 * np.pi * 70 * t(0.3)) * decay(int(SR * 0.3), 0.06))
save("jump", lp(noise(0.12), 700) * decay(int(SR * 0.12), 0.03) * 0.6)
# попадания — мягкий «пумф» (мультяшный стиль)
save("hit", lp(noise(0.12), 900) * decay(int(SR * 0.12), 0.025) + 0.6 * np.sin(2 * np.pi * 180 * t(0.12) * (1 - t(0.12) * 3)) * decay(int(SR * 0.12), 0.03))
save("headshot", np.sin(2 * np.pi * 1900 * t(0.4)) * decay(int(SR * 0.4), 0.07) * 0.6 + np.sin(2 * np.pi * 2850 * t(0.4)) * decay(int(SR * 0.4), 0.05) * 0.4 + 0.4 * hp(noise(0.4), 4000) * decay(int(SR * 0.4), 0.008))
save("armor", bp(noise(0.15), 800, 3000) * decay(int(SR * 0.15), 0.02) + 0.5 * np.sin(2 * np.pi * 650 * t(0.15)) * decay(int(SR * 0.15), 0.03))
def chime(fs, d=0.6, tau=0.15):
    return sum(np.sin(2 * np.pi * f * t(d)) * decay(int(SR * d), tau) / (k + 1) for k, f in enumerate(fs))
save("kill", seq([(0, chime([880, 1320], 0.4, 0.1)), (0.07, chime([1175, 1760], 0.5, 0.12))]))
save("impact_stone", bp(noise(0.15), 1200, 6000) * decay(int(SR * 0.15), 0.012) + 0.3 * lp(noise(0.15), 500) * decay(int(SR * 0.15), 0.02))
save("impact_wood", bp(noise(0.15), 500, 3000) * decay(int(SR * 0.15), 0.015) + 0.5 * np.sin(2 * np.pi * 220 * t(0.15)) * decay(int(SR * 0.15), 0.02))
save("impact_metal", np.sin(2 * np.pi * 1700 * t(0.4)) * decay(int(SR * 0.4), 0.05) * 0.5 + bp(noise(0.4), 2000, 8000) * decay(int(SR * 0.4), 0.01))
save("impact_sand", lp(noise(0.14), 1500) * decay(int(SR * 0.14), 0.02))
save("bounce", seq([(0, click(1600, 0.04, 1.0))]))
def boom(d=2.2, f0=55, bright=3000):
    n = int(SR * d)
    tt = t(d)
    x = np.sin(2 * np.pi * np.cumsum(f0 * (1 + 3 * np.exp(-tt * 12))) / SR) * decay(n, 0.25)
    x += 1.2 * lp(noise(d), bright) * decay(n, 0.18)
    x += 0.6 * lp(noise(d), 300) * decay(n, 0.6)
    return reverb(x, 0.4, 0.07)
save("he", boom(2.0, 50, 2600))
save("flash", seq([(0, boom(0.8, 120, 7000) * 0.7), (0.05, np.sin(2 * np.pi * 3800 * t(1.6)) * decay(int(SR * 1.6), 0.5) * 0.25)]))
save("smoke", hp(noise(1.6), 1500) * env(int(SR * 1.6), 0.05, 0.9, 2.5) * 0.8)
save("fire", lp(noise(1.2), 2500) * env(int(SR * 1.2), 0.05, 1.0, 2) + 0.3 * bp(noise(1.2), 200, 800) * env(int(SR * 1.2), 0.1, 1, 2))
save("beep", np.sin(2 * np.pi * 2200 * t(0.12)) * env(int(SR * 0.12), 0.002, 0.08, 3) * 0.7)
save("plant", seq([(i * 0.16, np.sin(2 * np.pi * (1500 + (i % 3) * 300) * t(0.08)) * env(int(SR * 0.08), 0.002, 0.05, 3)) for i in range(8)]))
save("planted", seq([(0, chime([660, 990], 0.5, 0.15)), (0.2, chime([440, 660], 0.8, 0.2))]))
save("defuse", seq([(i * 0.25, click(2000 + 400 * (i % 2), 0.05)) for i in range(6)]))
save("defused", seq([(0, chime([784, 1175], 0.4, 0.1)), (0.12, chime([988, 1480], 0.4, 0.1)), (0.24, chime([1175, 1760], 0.7, 0.18))]))
save("c4boom", boom(3.2, 40, 2000))
save("roundstart", seq([(0, chime([523, 784], 0.3, 0.08)), (0.15, chime([659, 988], 0.3, 0.08)), (0.3, chime([784, 1175], 0.6, 0.15))]))
save("win", seq([(0, chime([523, 659, 784], 0.4, 0.12)), (0.18, chime([659, 784, 988], 0.4, 0.12)), (0.36, chime([784, 988, 1175, 1568], 1.2, 0.35))]))
save("lose", seq([(0, chime([440, 554], 0.5, 0.15)), (0.25, chime([392, 466], 0.5, 0.15)), (0.5, chime([349, 415], 1.0, 0.3))]))
save("buy", seq([(0, click(3000, 0.04, 0.6)), (0.05, chime([1318, 1976], 0.35, 0.08))]))
save("money", chime([1568, 2093], 0.3, 0.06))
save("ui_click", click(2500, 0.03, 0.8))
save("ui_hover", click(4000, 0.015, 0.4))
save("radio", seq([(0, np.sin(2 * np.pi * 1200 * t(0.06)) * 0.5), (0.07, bp(noise(0.08), 1000, 3000) * 0.3)]))
save("levelup", seq([(i * 0.09, chime([523 * (2 ** (i / 4))], 0.3, 0.1)) for i in range(5)]))
save("pickup", seq([(0, click(1800, 0.04)), (0.05, click(2600, 0.04, 0.7))]))
save("hurt", lp(noise(0.25), 600) * decay(int(SR * 0.25), 0.06) + 0.5 * np.sin(2 * np.pi * 120 * t(0.25)) * decay(int(SR * 0.25), 0.08))
save("respawn", chime([659, 988, 1318], 0.5, 0.15))
# окружение: ветер с далёкими птицами (петля)
d = 12.0
wind = lp(noise(d), 500) * (0.6 + 0.4 * np.sin(2 * np.pi * 0.08 * t(d))) + 0.3 * bp(noise(d), 800, 2000) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.13 * t(d) + 1))
amb = wind * 0.5
for k in range(7):
    at = rng.uniform(0.5, d - 1)
    f = rng.uniform(2500, 4200)
    tw = t(0.25)
    chirp = np.sin(2 * np.pi * (f + 900 * np.sin(2 * np.pi * 18 * tw)) * tw) * np.sin(np.pi * tw / 0.25) ** 2 * 0.25
    i = int(SR * at)
    amb[i:i + len(chirp)] += chirp
save("ambient", amb, 0.5)
print("ok", len(os.listdir(OUT)))
