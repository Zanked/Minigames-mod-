"""Пиксельные коробки игр Mini Console: обложка, задник, корешок, торцы (текстура 256x256) и заставки на экране телевизора.
Запуск: python3 tools/gen_game_boxes.py  (из корня репозитория). Всё рисуется кодом, без чужих логотипов."""
import random
from PIL import Image, ImageDraw

ROOT = 'src/main/resources/assets/miniconsole/textures/'
CW, CH = 96, 128          # обложка (12x16 единиц модели по 8 текселей)
SP = 16                   # толщина коробки (корешок)

# ---------------------------------------------------------------- пиксельный шрифт 5x7
G = {
 'A': ["01110","10001","10001","11111","10001","10001","10001"],
 'B': ["11110","10001","10001","11110","10001","10001","11110"],
 'C': ["01110","10001","10000","10000","10000","10001","01110"],
 'D': ["11110","10001","10001","10001","10001","10001","11110"],
 'E': ["11111","10000","10000","11110","10000","10000","11111"],
 'G': ["01110","10001","10000","10111","10001","10001","01111"],
 'I': ["11111","00100","00100","00100","00100","00100","11111"],
 'M': ["10001","11011","10101","10101","10001","10001","10001"],
 'N': ["10001","11001","10101","10011","10001","10001","10001"],
 'O': ["01110","10001","10001","10001","10001","10001","01110"],
 'L': ["10000","10000","10000","10000","10000","10000","11111"],
 'R': ["11110","10001","10001","11110","10100","10010","10001"],
 'S': ["01111","10000","10000","01110","00001","00001","11110"],
 'U': ["10001","10001","10001","10001","10001","10001","01110"],
 'Y': ["10001","10001","01010","00100","00100","00100","00100"],
 'Z': ["11111","00001","00010","00100","01000","10000","11111"],
 'K': ["10001","10010","10100","11000","10100","10010","10001"],
 'P': ["11110","10001","10001","11110","10000","10000","10000"],
 'W': ["10001","10001","10001","10101","10101","11011","10001"],
 'T': ["11111","00100","00100","00100","00100","00100","00100"],
 '+': ["00000","00100","00100","11111","00100","00100","00000"],
 '7': ["11111","00001","00010","00100","01000","01000","01000"],
 '1': ["00100","01100","00100","00100","00100","00100","01110"],
 '2': ["01110","10001","00001","00010","00100","01000","11111"],
 '3': ["11110","00001","00001","01110","00001","00001","11110"],
 '4': ["00010","00110","01010","10010","11111","00010","00010"],
 "'": ["00100","00100","01000","00000","00000","00000","00000"],
 '!': ["00100","00100","00100","00100","00100","00000","00100"],
 '-': ["00000","00000","00000","01110","00000","00000","00000"],
 ' ': ["00000"] * 7,
 'Л': ["00111","01001","01001","01001","01001","01001","10001"],
 'П': ["11111","10001","10001","10001","10001","10001","10001"],
 'Ч': ["10001","10001","10001","01111","00001","00001","00001"],
 'Ь': ["10000","10000","10000","11110","10001","10001","11110"],
 'Х': ["10001","10001","01010","00100","01010","10001","10001"],
 'Ш': ["10101","10101","10101","10101","10101","10101","11111"],
}
G['А'] = G['A']; G['К'] = G['K']; G['И'] = ["10001","10011","10101","11001","10001","10001","10001"]
G['О'] = G['O']; G['Р'] = G['P']; G['У'] = ["10001","10001","10001","01111","00001","00001","01110"]
G['С'] = G['C']; G['Е'] = G['E']; G['Н'] = ["10001","10001","10001","11111","10001","10001","10001"]
G['8'] = ["01110","10001","10001","01110","10001","10001","01110"]
G['Й'] = ["01010","10001","10011","10101","11001","10001","10001"]
G['Я'] = ["01111","10001","10001","01111","00101","01001","10001"]
G['Б'] = ["11111","10000","10000","11110","10001","10001","11110"]
G['Т'] = G['T']; G['М'] = G['M']; G['В'] = G['B']; G['Д'] = ["00110","01010","01010","01010","01010","11111","10001"]


# узкие буквы (4 пикселя) для длинных заголовков
NARROW = {
 'Х': ["1001","1001","0110","0110","0110","1001","1001"],
 'Л': ["0111","0101","0101","0101","0101","0101","1001"],
 'О': ["0110","1001","1001","1001","1001","1001","0110"],
 'П': ["1111","1001","1001","1001","1001","1001","1001"],
 'У': ["1001","1001","1001","0111","0001","0001","0110"],
 'К': ["1001","1010","1100","1100","1010","1001","1001"],
 'И': ["1001","1001","1011","1101","1001","1001","1001"],
 'С': ["0111","1000","1000","1000","1000","1000","0111"],
 'Б': ["1111","1000","1000","1110","1001","1001","1110"],
 'Н': ["1001","1001","1001","1111","1001","1001","1001"],
 'Я': ["0111","1001","1001","0111","0011","0101","1001"],
 'А': ["0110","1001","1001","1111","1001","1001","1001"],
}


def glyph(ch, narrow):
    return NARROW[ch] if narrow and ch in NARROW else G[ch]


def text_w(s, k=1, sp=1, narrow=False):
    gap = sp * k
    return sum(len(glyph(ch, narrow)[0]) * k + gap for ch in s) - gap


def text(img, s, x, y, col, k=1, sp=1, narrow=False):
    d = img.load()
    gap = sp * k
    cx = x
    for ch in s:
        g = glyph(ch, narrow)
        gw = len(g[0])
        for gy in range(7):
            for gx in range(gw):
                if g[gy][gx] == '1':
                    for a in range(k):
                        for b in range(k):
                            px, py = cx + gx * k + a, y + gy * k + b
                            if 0 <= px < img.width and 0 <= py < img.height:
                                d[px, py] = col
        cx += gw * k + gap


def logo(img, s, cy, face, side, outline, k=2, cx=None, sp=1, narrow=False):
    """Крупный объёмный заголовок: обводка, «торец» вниз-вправо, светлое лицо с бликом сверху."""
    w = text_w(s, k, sp, narrow)
    x = (img.width - w) // 2 if cx is None else cx - w // 2
    depth = max(2, k)
    for o in range(depth, 0, -1):
        for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            text(img, s, x + o + dx, y_of(cy) + o + dy, outline, k, sp, narrow)
    for o in range(depth, 0, -1):
        text(img, s, x + o, cy + o, side, k, sp, narrow)
    for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
        text(img, s, x + dx, cy + dy, outline, k, sp, narrow)
    text(img, s, x, cy, face, k, sp, narrow)
    # блик: верхняя строка каждой буквы светлее
    d = img.load()
    hi = tuple(min(255, c + 40) for c in face[:3]) + (255,)
    for px in range(max(0, x - 1), min(img.width, x + w + 1)):
        for py in range(cy, cy + k):
            if 0 <= py < img.height and d[px, py] == face:
                d[px, py] = hi


def y_of(v):
    return v


def noise(img, box, cols, seed, cell=2):
    r = random.Random(seed)
    d = ImageDraw.Draw(img)
    x0, y0, x1, y1 = box
    for y in range(y0, y1, cell):
        for x in range(x0, x1, cell):
            d.rectangle([x, y, x + cell - 1, y + cell - 1], fill=r.choice(cols))


def vgrad(img, box, top, bot, step=4):
    d = ImageDraw.Draw(img)
    x0, y0, x1, y1 = box
    n = max(1, (y1 - y0) // step)
    for i in range(n + 1):
        t = i / n
        c = tuple(int(top[j] + (bot[j] - top[j]) * t) for j in range(3))
        d.rectangle([x0, y0 + i * step, x1, min(y1, y0 + (i + 1) * step - 1)], fill=c)


def clouds(img, y0, y1, seed, col=(236, 244, 255), shade=(196, 214, 240)):
    r = random.Random(seed)
    d = ImageDraw.Draw(img)
    for _ in range(4):
        x = r.randrange(-8, img.width - 8)
        y = r.randrange(y0, y1)
        w = r.choice([16, 20, 24])
        d.rectangle([x, y, x + w, y + 5], fill=col)
        d.rectangle([x + 4, y - 4, x + w - 6, y], fill=col)
        d.rectangle([x, y + 4, x + w, y + 5], fill=shade)


# ---------------------------------------------------------------- коробка: рамка, полоса MINI CONSOLE, значок возраста
BLUE = (40, 92, 214)
BLUE_D = (26, 62, 160)
BLUE_L = (78, 132, 236)
WHITE = (238, 240, 244)
INK = (24, 24, 30)


def gamepad(img, x, y, col):
    d = ImageDraw.Draw(img)
    d.rectangle([x + 1, y, x + 10, y + 4], fill=col)
    d.rectangle([x, y + 1, x + 11, y + 5], fill=col)
    d.rectangle([x, y + 5, x + 2, y + 6], fill=col)
    d.rectangle([x + 9, y + 5, x + 11, y + 6], fill=col)
    d.point([(x + 3, y + 2), (x + 2, y + 3), (x + 4, y + 3), (x + 3, y + 4)], fill=WHITE)
    d.point([(x + 8, y + 2), (x + 9, y + 3)], fill=(230, 80, 90))


def frame(img, band=True):
    d = ImageDraw.Draw(img)
    w, h = img.size
    d.rectangle([0, 0, w - 1, h - 1], outline=BLUE, width=4)
    d.rectangle([0, 0, w - 1, h - 1], outline=BLUE_D, width=1)
    d.line([(1, 1), (w - 2, 1)], fill=BLUE_L)
    d.line([(1, 1), (1, h - 2)], fill=BLUE_L)
    if band:
        d.rectangle([4, 4, w - 5, 17], fill=WHITE)
        d.line([(4, 17), (w - 5, 17)], fill=(196, 200, 210))
        gamepad(img, 7, 7, INK)
        text(img, 'MINI', 21, 7, INK + (255,))
        text(img, 'CONSOLE', 21 + text_w('MINI') + 4, 7, INK + (255,))


def age_badge(img, x, y, age):
    d = ImageDraw.Draw(img)
    d.rectangle([x, y, x + 13, y + 15], fill=WHITE)
    d.rectangle([x + 1, y + 1, x + 12, y + 11], fill=(110, 190, 60))
    text(img, age, x + 4 - (3 if len(age) > 1 else 0), y + 3, WHITE + (255,))
    d.rectangle([x + 1, y + 12, x + 12, y + 14], fill=(60, 60, 70))


def studio(img, x, y):
    d = ImageDraw.Draw(img)
    d.rectangle([x - 1, y - 1, x + 10, y + 10], fill=WHITE)
    d.rectangle([x, y, x + 9, y + 9], fill=(226, 70, 80))
    d.rectangle([x + 2, y + 2, x + 7, y + 7], fill=WHITE)
    d.rectangle([x + 3, y + 3, x + 6, y + 6], fill=(226, 70, 80))


# ---------------------------------------------------------------- сцены обложек (область 88x110 под полосой)
def scene_diner(img):
    d = ImageDraw.Draw(img)
    vgrad(img, (4, 18, 91, 123), (18, 10, 40), (60, 20, 60))
    r = random.Random(3)
    for _ in range(40):
        x, y = r.randrange(5, 90), r.randrange(19, 70)
        d.point((x, y), fill=r.choice([(250, 240, 255), (180, 170, 220)]))
    d.rectangle([80, 60, 87, 67], fill=(250, 236, 200)); d.rectangle([82, 61, 85, 63], fill=(226, 210, 176))
    # дорога
    d.rectangle([4, 100, 91, 123], fill=(36, 30, 44))
    for x in range(6, 90, 14):
        d.rectangle([x, 110, x + 7, 111], fill=(220, 200, 90))
    # забегаловка
    d.rectangle([12, 70, 83, 100], fill=(170, 160, 176))
    noise(img, (12, 70, 84, 76), [(150, 140, 160), (160, 150, 170)], 4)
    d.rectangle([12, 66, 83, 70], fill=(200, 60, 90))
    for x in range(12, 84, 6):
        d.rectangle([x, 66, x + 2, 70], fill=(240, 230, 235))
    for wx in (16, 34, 62):
        d.rectangle([wx, 78, wx + 13, 92], fill=(255, 214, 120))
        d.rectangle([wx, 78, wx + 13, 79], fill=(255, 240, 190))
    d.rectangle([49, 80, 57, 100], fill=(80, 60, 70)); d.rectangle([50, 81, 56, 99], fill=(255, 190, 110))
    # неоновая вывеска
    d.rectangle([28, 58, 67, 66], fill=(30, 14, 36))
    d.rectangle([28, 58, 67, 66], outline=(255, 90, 170))
    text(img, 'OPEN', 48 - text_w('OPEN') // 2, 59, (255, 140, 210, 255))
    # силуэт зайца с красными глазами в окне
    sx = 62
    d.rectangle([sx + 4, 82, sx + 9, 92], fill=(30, 20, 36))
    d.rectangle([sx + 4, 76, sx + 5, 82], fill=(30, 20, 36)); d.rectangle([sx + 8, 76, sx + 9, 82], fill=(30, 20, 36))
    d.point([(sx + 5, 85), (sx + 8, 85)], fill=(255, 40, 40))
    # заяц-официант на переднем плане
    bx, by = 6, 88
    d.rectangle([bx + 3, by - 12, bx + 5, by - 4], fill=(236, 232, 244)); d.rectangle([bx + 9, by - 12, bx + 11, by - 4], fill=(236, 232, 244))
    d.rectangle([bx + 4, by - 11, bx + 4, by - 5], fill=(250, 180, 200)); d.rectangle([bx + 10, by - 11, bx + 10, by - 5], fill=(250, 180, 200))
    d.rectangle([bx + 2, by - 4, bx + 12, by + 5], fill=(236, 232, 244))
    d.point([(bx + 5, by), (bx + 9, by)], fill=INK); d.rectangle([bx + 6, by + 2, bx + 8, by + 2], fill=(240, 120, 140))
    d.rectangle([bx + 3, by + 6, bx + 11, by + 17], fill=(200, 60, 90))
    d.rectangle([bx + 4, by + 8, bx + 10, by + 16], fill=WHITE)
    d.rectangle([bx + 3, by + 18, bx + 5, by + 22], fill=(236, 232, 244)); d.rectangle([bx + 9, by + 18, bx + 11, by + 22], fill=(236, 232, 244))
    # тень сзади-справа (кто-то стоит)
    d.rectangle([84, 74, 90, 100], fill=(12, 6, 16))
    d.rectangle([85, 68, 86, 74], fill=(12, 6, 16)); d.rectangle([88, 68, 89, 74], fill=(12, 6, 16))
    d.point([(85, 78), (88, 78)], fill=(255, 40, 40))


def scene_runner(img):
    d = ImageDraw.Draw(img)
    vgrad(img, (4, 18, 91, 123), (250, 170, 110), (250, 214, 160))
    d.rectangle([60, 30, 73, 43], fill=(255, 236, 160)); d.rectangle([62, 32, 71, 41], fill=(255, 246, 200))
    clouds(img, 22, 46, 9, (255, 236, 220), (240, 200, 180))
    hz = 66
    # дома по сторонам
    r = random.Random(5)
    for side in (0, 1):
        x = 4 if side == 0 else 62
        for i in range(3):
            w = 10 + r.randrange(6)
            h = 18 + r.randrange(14)
            col = r.choice([(170, 90, 100), (130, 90, 140), (200, 120, 90)])
            xx = x + i * 9 if side == 0 else x + i * 9
            d.rectangle([xx, hz - h + 8, xx + w, hz + 12], fill=col)
            d.rectangle([xx, hz - h + 8, xx + w, hz - h + 9], fill=(90, 50, 60))
            for wy in range(hz - h + 12, hz + 8, 6):
                d.rectangle([xx + 2, wy, xx + 4, wy + 2], fill=(255, 226, 150))
                if w > 11:
                    d.rectangle([xx + 7, wy, xx + 9, wy + 2], fill=(255, 226, 150))
    # дорога в перспективе
    for y in range(hz, 124):
        t = (y - hz) / (123 - hz)
        half = int(6 + t * 46)
        d.line([(48 - half, y), (48 + half, y)], fill=(150, 120, 150) if (y // 3) % 2 else (140, 110, 140))
        for k in (-1, 0, 1):
            x = 48 + int(k * half * 0.5)
            d.point((x, y), fill=(250, 230, 240))
        d.point((48 - half, y), fill=(90, 60, 80)); d.point((48 + half, y), fill=(90, 60, 80))
    # рыбка-монетки
    for (fx, fy) in [(44, 80), (50, 88), (40, 96)]:
        d.rectangle([fx, fy, fx + 4, fy + 2], fill=(120, 200, 240)); d.point((fx + 5, fy + 1), fill=(120, 200, 240))
        d.point([(fx - 1, fy), (fx - 1, fy + 2)], fill=(120, 200, 240))
    # робот-пылесос вдали
    d.rectangle([42, 70, 54, 75], fill=(70, 70, 86)); d.rectangle([44, 68, 52, 70], fill=(110, 110, 130))
    d.point([(46, 72), (50, 72)], fill=(255, 60, 60))
    # рыжий котик бежит к нам
    cx, cy = 40, 98
    o = (240, 140, 60); od = (200, 100, 40)
    d.rectangle([cx + 1, cy - 4, cx + 3, cy - 1], fill=o); d.rectangle([cx + 11, cy - 4, cx + 13, cy - 1], fill=o)
    d.rectangle([cx, cy - 1, cx + 14, cy + 9], fill=o)
    for sy in (cy + 1, cy + 4):
        d.line([(cx, sy), (cx + 3, sy)], fill=od); d.line([(cx + 11, sy), (cx + 14, sy)], fill=od)
    d.point([(cx + 4, cy + 3), (cx + 10, cy + 3)], fill=INK)
    d.rectangle([cx + 6, cy + 5, cx + 8, cy + 6], fill=(250, 170, 180))
    d.rectangle([cx + 2, cy + 10, cx + 12, cy + 19], fill=o)
    d.rectangle([cx + 4, cy + 11, cx + 10, cy + 13], fill=(240, 90, 130))
    d.rectangle([cx + 2, cy + 20, cx + 5, cy + 24], fill=o); d.rectangle([cx + 9, cy + 18, cx + 12, cy + 22], fill=o)
    d.rectangle([cx + 13, cy + 8, cx + 17, cy + 10], fill=o)


def scene_boom(img):
    d = ImageDraw.Draw(img)
    d.rectangle([4, 18, 91, 123], fill=(110, 190, 100))
    # поле клеток 8x8 со сдвигом «сверху-сзади»
    cs = 11
    ox, oy = 4, 24
    r = random.Random(11)
    for j in range(9):
        for i in range(8):
            x, y = ox + i * cs, oy + j * cs
            base = (126, 206, 112) if (i + j) % 2 else (112, 192, 100)
            d.rectangle([x, y, x + cs - 1, y + cs - 1], fill=base)
            edge = i in (0, 7) or j in (0, 8)
            pillar = i % 2 == 1 and j % 2 == 1
            if edge or pillar:
                d.rectangle([x, y + 3, x + cs - 1, y + cs - 1], fill=(190, 186, 220))
                d.rectangle([x, y, x + cs - 1, y + 3], fill=(240, 240, 252))
                d.line([(x, y + cs - 1), (x + cs - 1, y + cs - 1)], fill=(150, 146, 190))
            elif r.random() < 0.38 and not (i < 3 and j > 5) and not (i > 4 and j < 3):
                d.rectangle([x + 1, y + 3, x + cs - 2, y + cs - 1], fill=(200, 130, 70))
                d.rectangle([x + 1, y + 1, x + cs - 2, y + 3], fill=(226, 160, 96))
                d.line([(x + cs // 2, y + 3), (x + cs // 2, y + cs - 1)], fill=(170, 100, 50))
    # взрыв-конфетти крестом
    ex, ey = ox + 4 * cs + 5, oy + 4 * cs + 5
    for k in range(-2, 3):
        d.rectangle([ex + k * cs - 3, ey - 3, ex + k * cs + 3, ey + 3], fill=(255, 236, 140))
        d.rectangle([ex - 3, ey + k * cs - 3, ex + 3, ey + k * cs + 3], fill=(255, 236, 140))
    d.rectangle([ex - 4, ey - 4, ex + 4, ey + 4], fill=(255, 250, 220))
    for _ in range(26):
        x, y = ex + r.randrange(-26, 26), ey + r.randrange(-26, 26)
        d.rectangle([x, y, x + 1, y + 1], fill=r.choice([(255, 90, 130), (90, 200, 255), (255, 220, 60), (180, 110, 255)]))
    # хлопушка с фитилём
    hx, hy = ox + 2 * cs + 2, oy + 6 * cs + 1
    d.rectangle([hx + 1, hy + 2, hx + 7, hy + 9], fill=(240, 80, 120))
    d.rectangle([hx + 1, hy + 4, hx + 7, hy + 5], fill=(255, 230, 240))
    d.line([(hx + 4, hy + 2), (hx + 6, hy - 1)], fill=(120, 80, 60))
    d.point([(hx + 7, hy - 2), (hx + 6, hy - 3), (hx + 8, hy - 1)], fill=(255, 220, 80))

    def cat(x, y, fur, dark):
        d.rectangle([x + 1, y, x + 2, y + 2], fill=fur); d.rectangle([x + 6, y, x + 7, y + 2], fill=fur)
        d.rectangle([x, y + 2, x + 8, y + 8], fill=fur)
        d.point([(x + 2, y + 4), (x + 6, y + 4)], fill=INK)
        d.point((x + 4, y + 6), fill=(250, 150, 170))
        d.line([(x, y + 8), (x + 8, y + 8)], fill=dark)

    cat(ox + cs + 1, oy + 7 * cs + 1, (240, 150, 60), (190, 100, 40))
    cat(ox + 6 * cs + 1, oy + cs + 1, (240, 240, 248), (190, 190, 210))
    cat(ox + 5 * cs + 1, oy + 7 * cs + 1, (90, 90, 110), (50, 50, 70))


def scene_mystery(img):
    d = ImageDraw.Draw(img)
    vgrad(img, (4, 18, 91, 123), (22, 12, 44), (58, 30, 82))
    r = random.Random(21)
    for _ in range(36):
        d.point((r.randrange(5, 90), r.randrange(19, 64)), fill=r.choice([(240, 236, 255), (170, 160, 220)]))
    # луна и молния
    d.ellipse([70, 38, 84, 52], fill=(236, 232, 255)); d.ellipse([74, 36, 86, 48], fill=(40, 22, 64))
    pts = [(14, 40), (19, 50), (16, 51), (22, 62)]
    d.line(pts, fill=(255, 250, 200), width=1)
    # особняк: корпус, крыша, башенка
    d.rectangle([14, 74, 82, 108], fill=(48, 30, 62))
    d.polygon([(10, 75), (48, 56), (86, 75)], fill=(34, 20, 46))
    d.rectangle([40, 54, 56, 74], fill=(48, 30, 62)); d.polygon([(38, 55), (48, 44), (58, 55)], fill=(34, 20, 46))
    d.rectangle([24, 62, 28, 72], fill=(40, 24, 50))
    lit = [(18, 80), (30, 80), (60, 80), (72, 80), (18, 92), (72, 92), (45, 60)]
    for i, (wx, wy) in enumerate(lit):
        col = (255, 214, 120) if i % 3 != 1 else (120, 100, 150)
        d.rectangle([wx, wy, wx + 5, wy + 7], fill=col)
        d.line([(wx + 2, wy), (wx + 2, wy + 7)], fill=(48, 30, 62))
    d.rectangle([42, 92, 53, 108], fill=(90, 60, 50)); d.rectangle([43, 93, 52, 108], fill=(255, 190, 110))
    # кошачьи глаза в окне
    d.point([(31, 94), (33, 94)], fill=(140, 255, 140))
    d.rectangle([30, 92, 35, 99], outline=(40, 24, 50))
    # трава и ограда
    d.rectangle([4, 108, 91, 123], fill=(26, 46, 36))
    for x in range(5, 91, 4):
        d.line([(x, 104), (x, 110)], fill=(20, 18, 26)); d.point((x, 103), fill=(20, 18, 26))
    d.line([(4, 106), (91, 106)], fill=(20, 18, 26))
    # подушка с перьями (силуэт слева) и лупа справа
    d.rectangle([25, 112, 41, 120], fill=(246, 238, 244)); d.rectangle([24, 113, 42, 119], fill=(246, 238, 244))
    d.point([(24, 112), (42, 112), (24, 120), (42, 120)], fill=(240, 138, 180))
    for (fx, fy) in [(44, 108), (27, 107), (46, 114), (34, 106), (22, 109)]:
        d.line([(fx, fy), (fx + 2, fy - 1)], fill=(255, 220, 236))
    d.ellipse([52, 105, 64, 117], outline=(240, 200, 90), width=2)
    d.ellipse([55, 108, 61, 114], fill=(140, 180, 220))
    d.line([(63, 116), (70, 122)], fill=(160, 110, 60), width=3)


# ---------------------------------------------------------------- задник и корешок
def back(img, game, accent, shot):
    d = ImageDraw.Draw(img)
    d.rectangle([4, 4, 91, 123], fill=(26, 28, 44))
    d.rectangle([4, 4, 91, 17], fill=WHITE)
    gamepad(img, 7, 7, INK)
    # два «скриншота» — уменьшенная сцена
    sm = shot.resize((40, 50), Image.NEAREST)
    img.paste(sm, (7, 22)); img.paste(sm.transpose(Image.FLIP_LEFT_RIGHT), (49, 22))
    d.rectangle([6, 21, 47, 72], outline=accent); d.rectangle([48, 21, 89, 72], outline=accent)
    # строки описания
    r = random.Random(game)
    y = 78
    for i in range(6):
        w = r.randrange(48, 80)
        d.rectangle([8, y, 8 + w, y + 1], fill=(150, 150, 176))
        y += 5
    # значки: игроки, онлайн
    d.rectangle([8, 110, 30, 119], fill=accent); text(img, '1-' + ('8' if game == 'mystery' else '4' if game != 'diner' else '3'), 10, 111, INK + (255,))
    d.rectangle([34, 110, 56, 119], fill=(90, 200, 255))
    age_badge(img, 74, 106, '7' if game != 'diner' else '12')
    frame(img, band=False)


def spine(title, accent):
    img = Image.new('RGBA', (CH, SP), BLUE + (255,))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 22, SP - 1], fill=WHITE)
    gamepad(img, 5, 4, INK)
    d.rectangle([22, 2, CH - 1, SP - 3], fill=(26, 28, 44))
    text(img, title, 28, 4, accent + (255,))
    d.rectangle([0, 0, CH - 1, 0], fill=BLUE_L); d.rectangle([0, SP - 1, CH - 1, SP - 1], fill=BLUE_D)
    # корешок читается снизу вверх: поворот на 90°
    return img.rotate(90, expand=True)


GAMES = {
    'diner': dict(lines=["BUNNY'S", 'DINER'], scene=scene_diner, face=(250, 236, 244), side=(150, 40, 80), out=(30, 8, 20),
                  accent=(255, 110, 170), spine="BUNNY'S DINER", screen_bg=(24, 12, 34)),
    'runner': dict(lines=['ЛАПКИ', 'ПРОЧЬ!'], scene=scene_runner, face=(255, 236, 140), side=(200, 100, 40), out=(70, 30, 20),
                   accent=(255, 200, 90), spine='ЛАПКИ ПРОЧЬ!', screen_bg=(250, 180, 120)),
    'boom': dict(lines=['ХЛОПУШКИ'], scene=scene_boom, face=(255, 244, 250), side=(220, 70, 110), out=(70, 20, 40),
                 accent=(255, 120, 160), spine='ХЛОПУШКИ', screen_bg=(110, 190, 100)),
    'mystery': dict(lines=['ТАЙНА', 'ОСОБНЯКА'], scene=scene_mystery, face=(226, 214, 255), side=(110, 70, 170), out=(26, 12, 40),
                    accent=(190, 160, 255), spine='ТАЙНА ОСОБНЯКА', screen_bg=(30, 18, 50)),
}


def cover(name, g):
    img = Image.new('RGBA', (CW, CH), BLUE + (255,))
    g['scene'](img)
    shot = img.crop((4, 18, 92, 124)).convert('RGBA')
    y = 22
    for line in g['lines']:
        narrow = text_w(line, 2) > 84
        logo(img, line, y, g['face'] + (255,), g['side'] + (255,), g['out'] + (255,), k=2, narrow=narrow)
        y += 18
    age_badge(img, 7, 104, '7' if name != 'diner' else '12')
    studio(img, 78, 106)
    frame(img)
    return img, shot


def build():
    for name, g in GAMES.items():
        tex = Image.new('RGBA', (256, 256), (0, 0, 0, 0))
        front, shot = cover(name, g)
        tex.paste(front, (0, 0))
        bk = Image.new('RGBA', (CW, CH), BLUE + (255,))
        back(bk, name, g['accent'], shot)
        tex.paste(bk, (CW, 0))
        tex.paste(spine(g['spine'], g['accent']), (192, 0))
        # торцы: края страниц (вправо) и верх/низ — синий пластик с рёбрами
        edge = Image.new('RGBA', (SP, CH), BLUE + (255,))
        ed = ImageDraw.Draw(edge)
        ed.rectangle([3, 0, SP - 4, CH - 1], fill=(222, 224, 232))
        for yy in range(0, CH, 2):
            ed.line([(4, yy), (SP - 5, yy)], fill=(200, 204, 214))
        tex.paste(edge, (208, 0))
        top = Image.new('RGBA', (CW, SP), BLUE + (255,))
        td = ImageDraw.Draw(top)
        td.rectangle([0, 0, CW - 1, 1], fill=BLUE_L); td.rectangle([0, SP - 2, CW - 1, SP - 1], fill=BLUE_D)
        for xx in range(6, CW - 6, 8):
            td.rectangle([xx, 6, xx + 3, 9], fill=BLUE_D)
        tex.paste(top, (0, 128))
        tex.save(ROOT + f'item/game_{name}.png')
    # заставки на экране ТВ: экран в текстуре телевизора — пиксели x 22..39, y 0..11 (18x12)
    for color in ['yellow', 'mint', 'pink', 'blue']:
        base = Image.open(ROOT + f'block/tv_{color}.png').convert('RGBA')
        for name, g in GAMES.items():
            t = base.copy()
            scr = Image.new('RGBA', (18, 12), g['screen_bg'] + (255,))
            sd = ImageDraw.Draw(scr)
            if name == 'diner':
                sd.rectangle([3, 5, 14, 11], fill=(170, 160, 176)); sd.rectangle([3, 4, 14, 4], fill=(200, 60, 90))
                sd.rectangle([5, 7, 7, 9], fill=(255, 214, 120)); sd.rectangle([10, 7, 12, 9], fill=(255, 214, 120))
                sd.rectangle([5, 1, 12, 3], fill=(30, 14, 36)); sd.line([(6, 2), (11, 2)], fill=(255, 120, 200))
                sd.point([(15, 8), (16, 8)], fill=(255, 40, 40))
            elif name == 'runner':
                for yy in range(5, 12):
                    half = 1 + (yy - 5)
                    sd.line([(9 - half, yy), (8 + half, yy)], fill=(150, 120, 150))
                sd.rectangle([7, 7, 10, 10], fill=(240, 140, 60)); sd.point([(8, 8), (9, 8)], fill=INK)
                sd.rectangle([1, 2, 4, 6], fill=(170, 90, 100)); sd.rectangle([13, 1, 16, 6], fill=(130, 90, 140))
            elif name == 'mystery':
                sd.rectangle([3, 5, 14, 11], fill=(60, 40, 80)); sd.polygon([(2, 5), (8, 1), (15, 5)], fill=(44, 28, 60))
                for (wx, wy) in [(5, 7), (11, 7)]:
                    sd.rectangle([wx, wy, wx + 1, wy + 1], fill=(255, 214, 120))
                sd.rectangle([8, 8, 9, 11], fill=(255, 190, 110))
                sd.point([(15, 1), (16, 2)], fill=(236, 232, 255))
            else:
                for j in range(4):
                    for i in range(6):
                        c = (240, 240, 252) if (i % 2 and j % 2) else ((200, 130, 70) if (i + j) % 3 == 0 else None)
                        if c:
                            sd.rectangle([1 + i * 3, 1 + j * 3, 2 + i * 3, 2 + j * 3], fill=c)
                sd.rectangle([7, 4, 9, 6], fill=(255, 236, 140)); sd.point((8, 5), fill=(255, 255, 255))
            # рамка-блик кинескопа
            sd.point([(0, 0), (17, 0), (0, 11), (17, 11)], fill=(10, 10, 14))
            sd.line([(1, 0), (4, 0)], fill=(255, 255, 255, 255))
            t.paste(scr, (22, 0))
            t.save(ROOT + f'block/tv_{color}_{name}.png')


if __name__ == '__main__':
    build()
