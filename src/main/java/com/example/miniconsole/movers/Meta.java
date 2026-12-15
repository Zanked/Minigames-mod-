package com.example.miniconsole.movers;

import com.example.miniconsole.diner.Tr;
import com.example.miniconsole.diner.net.PartyClient;

import java.util.List;
import java.util.Random;

/**
 * Общее для «Лапки прочь!» и «Хлопушек»: уровень игрока и звания, сундучки с наградами (анимация открытия) и экран
 * рекордов сервера. Не знает про Minecraft — рисует через {@link FCanvas}.
 */
final class Meta {
    private Meta() {
    }

    // ------------------------------------------------------------------ уровень и звания
    static final int MAX_LEVEL = 60;
    private static final int[] RANK_AT = {1, 4, 8, 13, 20, 30, 45};
    private static final String[] RANK = {Tr.t("Котёнок"), Tr.t("Шустрик"), Tr.t("Ловкач"), Tr.t("Мастер лапок"),
            Tr.t("Гроза пылесосов"), Tr.t("Легенда"), Tr.t("Мифический кот")};
    private static final int[] RANK_COL = {0xFFE8E0EC, 0xFF9FE0B8, 0xFF9CC8F0, 0xFFCDA4F5, 0xFFFF9A8A, 0xFFF7C948, 0xFFFF7AD8};

    /** Сколько опыта нужно, чтобы с уровня l перейти на l+1. */
    static int need(int l) {
        return 80 + l * 40;
    }

    static int level(int xp) {
        int l = 1;
        while (l < MAX_LEVEL && xp >= need(l)) {
            xp -= need(l);
            l++;
        }
        return l;
    }

    /** Доля пути к следующему уровню (0..1). */
    static float progress(int xp) {
        int l = 1;
        while (l < MAX_LEVEL && xp >= need(l)) {
            xp -= need(l);
            l++;
        }
        return l >= MAX_LEVEL ? 1.0F : xp / (float) need(l);
    }

    static int rankIndex(int level) {
        int r = 0;
        for (int i = 0; i < RANK_AT.length; i++) {
            if (level >= RANK_AT[i]) {
                r = i;
            }
        }
        return r;
    }

    static String rank(int level) {
        return RANK[rankIndex(level)];
    }

    static int rankColor(int level) {
        return RANK_COL[rankIndex(level)];
    }

    /** Плашка «Ур. 7 · Ловкач» с полоской опыта. Высота 20. */
    static void levelPill(FCanvas c, KWid w, int x, int y, int width, int xp) {
        int l = level(xp);
        w.pill(x, y, width, 20);
        String s = c.ell(Tr.t("Ур. ") + l + " · " + rank(l), width - 8);
        c.text(s, x + 4, y + 2, rankColor(l));
        w.bar(x + 4, y + 13, width - 8, 5, progress(xp), rankColor(l));
    }

    // ------------------------------------------------------------------ сундучки
    static final int COMMON = 0;
    static final int RARE = 1;
    static final int EPIC = 2;
    static final int LEGEND = 3;
    private static final String[] RARITY = {Tr.t("Обычная"), Tr.t("Редкая"), Tr.t("Эпическая"), Tr.t("Легендарная")};
    private static final int[] RARITY_COL = {0xFFE8E0EC, 0xFF6FB8FF, 0xFFC27CFF, 0xFFFFC83A};

    /** Что выпало: монетки/рыбки, опыт, шапка или стиль (след в раннере, конфетти в хлопушках). */
    static final int R_CASH = 0;
    static final int R_XP = 1;
    static final int R_HAT = 2;
    static final int R_STYLE = 3;

    record Reward(int kind, int id, int amount, int rarity, String name) {
    }

    /**
     * Бросок сундучка. styles — названия стилей игры (0 — «нет», последний — легендарный), cash — название валюты
     * («рыбок») или null, если валюты нет (тогда выпадает опыт).
     */
    static Reward roll(Random rnd, List<Integer> hats, List<Integer> styles, String[] styleNames, String cash) {
        float r = rnd.nextFloat();
        int legend = styleNames.length - 1;
        if (r > 0.975F) {
            if (!styles.contains(legend)) {
                return new Reward(R_STYLE, legend, 0, LEGEND, styleNames[legend]);
            }
            return money(rnd, LEGEND, 400, cash);
        }
        if (r > 0.86F) {
            int s = missing(rnd, styles, 1, legend - 1);
            if (s > 0) {
                return new Reward(R_STYLE, s, 0, EPIC, styleNames[s]);
            }
        }
        if (r > 0.55F) {
            int h = missing(rnd, hats, 1, MArt.HAT_NAME.length - 1);
            if (h > 0) {
                return new Reward(R_HAT, h, 0, RARE, MArt.hatName(h));
            }
            return money(rnd, RARE, 160, cash);
        }
        return money(rnd, COMMON, 50, cash);
    }

    private static Reward money(Random rnd, int rarity, int base, String cash) {
        int v = base + rnd.nextInt(base / 2 + 1);
        if (cash == null) {
            return new Reward(R_XP, 0, v, rarity, "+" + v + Tr.t(" опыта"));
        }
        return new Reward(R_CASH, 0, v, rarity, "+" + v + " " + cash);
    }

    /** Случайный ещё не полученный номер из from..to; 0 — всё уже есть. */
    private static int missing(Random rnd, List<Integer> have, int from, int to) {
        int n = 0;
        for (int i = from; i <= to; i++) {
            n += have.contains(i) ? 0 : 1;
        }
        if (n == 0) {
            return 0;
        }
        int k = rnd.nextInt(n);
        for (int i = from; i <= to; i++) {
            if (!have.contains(i) && k-- == 0) {
                return i;
            }
        }
        return 0;
    }

    /** Экран открытия сундучка: сундук трясётся, крышка открывается, лучи цвета редкости, карточка награды. */
    static final class Chest {
        private float t;
        private Reward reward;
        private int left;

        void start(Reward r, int moreLeft) {
            reward = r;
            left = moreLeft;
            t = 0;
        }

        boolean active() {
            return reward != null;
        }

        /** true — игрок закрыл экран (или открывает следующий). */
        boolean frame(FCanvas c, KWid w, MAudio audio, float dt, boolean wantNext) {
            float before = t;
            t += dt;
            int W = c.w();
            int H = c.h();
            c.fill(0, 0, W, H, 0xC0140E22);
            int col = RARITY_COL[reward.rarity()];
            float open = Math.max(0.0F, Math.min(1.0F, (t - 0.9F) / 0.35F));
            if (before < 0.9F && t >= 0.9F) {
                audio.sfx(reward.rarity() >= EPIC ? "fanfare" : "item", 1.0F + reward.rarity() * 0.08F, 0.9F);
            }
            int s = Math.max(2, Math.min(5, Math.min(W / 70, H / 46)));
            int cw = 22 * s;
            int cx = W / 2;
            int cy = H / 2 - 6 * s + 10;
            // лучи
            if (open > 0) {
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.PI / 8 + t * 0.6;
                    for (int k = 2; k < 9; k++) {
                        int px = cx + (int) (Math.cos(a) * k * s * 4 * open);
                        int py = cy + (int) (Math.sin(a) * k * s * 4 * open);
                        int sz = Math.max(1, s - k / 4);
                        c.fill(px, py, sz, sz, (Math.max(0, 180 - k * 18) << 24) | (col & 0xFFFFFF));
                    }
                }
            }
            float shake = t < 0.9F ? (float) Math.sin(t * 50) * s * Math.min(1.0F, t * 2) : 0;
            int x0 = cx - cw / 2 + Math.round(shake);
            // корпус
            c.fill(x0, cy, cw, 12 * s, 0xFF7A4A2A);
            c.fill(x0 + s, cy + s, cw - 2 * s, 10 * s, 0xFFA8693A);
            c.fill(x0, cy + 4 * s, cw, 2 * s, 0xFFF2C94C);
            c.fill(x0 + 3 * s, cy, 2 * s, 12 * s, 0xFFF2C94C);
            c.fill(x0 + cw - 5 * s, cy, 2 * s, 12 * s, 0xFFF2C94C);
            // крышка поднимается
            int lid = Math.round(open * 9 * s);
            int ly = cy - 6 * s - lid;
            c.fill(x0 - s, ly, cw + 2 * s, 6 * s, 0xFF6A3E22);
            c.fill(x0, ly + s, cw, 4 * s, 0xFF9A5E34);
            c.fill(x0 - s, ly + 4 * s, cw + 2 * s, s, 0xFFF2C94C);
            // замочек
            if (open < 0.3F) {
                c.fill(cx - 2 * s + Math.round(shake), cy - s, 4 * s, 5 * s, 0xFFF7E08A);
                c.fill(cx - s + Math.round(shake), cy + s, 2 * s, 2 * s, 0xFF5A3A22);
            } else {
                // свечение изнутри
                c.fill(x0 + s, cy - s, cw - 2 * s, 2 * s, col);
            }
            if (t > 1.15F) {
                int pw = Math.min(240, W - 16);
                int py = Math.min(H - 64, cy + 14 * s);
                w.sticker(cx - pw / 2, py, pw, 44, KWid.PAPER);
                c.fill(cx - pw / 2 + 3, py + 3, pw - 6, 3, col);
                w.centered(RARITY[reward.rarity()], cx, py + 9, pw - 12, KWid.mul(col, 0.7F));
                String kind = switch (reward.kind()) {
                    case R_HAT -> Tr.t("Шапка: ");
                    case R_STYLE -> Tr.t("Стиль: ");
                    default -> "";
                };
                w.centered(kind + reward.name(), cx, py + 21, pw - 12, KWid.INK);
                String next = left > 0 ? Tr.t("Открыть ещё (") + left + ")" : Tr.t("Забрать");
                w.centered(c.ell(next, pw - 12), cx, py + 32, pw - 12, KWid.MUTED);
            } else {
                w.centeredS(Tr.t("Открываем..."), cx, Math.min(H - 14, cy + 14 * s), W - 10, KWid.WHITE);
            }
            if (t > 1.3F && (w.press || wantNext)) {
                w.press = false;
                reward = null;
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ рекорды сервера
    /** Таблица рекордов сервера. Возвращает true, когда игрок нажал «Назад». */
    static boolean records(FCanvas c, KWid w, PartyClient net, int board, String title, String unit, float t) {
        int W = c.w();
        int H = c.h();
        c.fill(0, 0, W, H, 0x8A1E1830);
        w.header(title);
        int pw = Math.min(280, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 30, 172);
        int y = 25;
        w.sticker(x, y, pw, ph, KWid.PAPER);
        List<PartyClient.Rec> l = net == null ? null : net.records.get(board);
        int yy = y + 7;
        if (net == null) {
            w.centered(Tr.t("Сервер недоступен"), W / 2, yy + 20, pw - 10, KWid.MUTED);
        } else if (l == null) {
            String dots = ".".repeat(1 + (int) (t * 3) % 3);
            w.centered(Tr.t("Загрузка") + dots, W / 2, yy + 20, pw - 10, KWid.MUTED);
        } else if (l.isEmpty()) {
            w.para(Tr.t("Пока пусто. Сыграй и стань первым в таблице этого сервера!"), x + 10, yy + 14, pw - 20, 3, KWid.INK, false);
        } else {
            int rows = Math.min(l.size(), Math.max(1, (ph - 46) / 12));
            int[] mine = net.myPlace.get(board);
            for (int i = 0; i < rows; i++) {
                PartyClient.Rec r = l.get(i);
                int rowCol = i == 0 ? 0xFFB0720A : i < 3 ? 0xFF5A4A8A : KWid.INK;
                if (mine != null && mine[0] == i + 1) {
                    c.fill(x + 5, yy - 2, pw - 10, 12, 0x40F7C948);
                }
                String place = (i + 1) + ".";
                c.text(place, x + 10, yy, rowCol);
                String v = r.value() + unit;
                int vw = Math.min(pw / 3, c.tw(v));
                c.text(c.ell(v, vw), x + pw - 10 - vw, yy, KWid.MUTED);
                c.text(c.ell(r.name(), pw - vw - 46), x + 28, yy, rowCol);
                yy += 12;
            }
            if (mine != null && mine[0] > rows) {
                String me = Tr.t("Твоё место: ") + mine[0] + " · " + mine[1] + unit;
                w.centered(me, W / 2, y + ph - 34, pw - 12, KWid.INK);
            }
        }
        return w.btn(Tr.t("Назад"), W / 2 - 45, y + ph - 21, 90, 16, true, KWid.BUTTER);
    }
}
