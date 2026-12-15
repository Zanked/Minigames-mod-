package com.example.miniconsole.movers;


import com.example.miniconsole.diner.Tr;
import com.example.miniconsole.diner.net.PartyClient;
import com.example.miniconsole.diner.net.PartyMsg;

/**
 * Общий экран мультиплеера игр Мяу Steam: список комнат → своя комната (участники, настройки хозяина, старт).
 * Настройки комнаты — по байту на пункт (номер выбранного значения).
 */
final class PartyLobby {
    /** Пункт настроек: название и подписи значений. */
    record Option(String label, String[] values) {
    }

    static final int NONE = 0;
    static final int BACK = 1;

    private final KWid w;
    private final Option[] options;
    final byte[] pick;
    private float noticeT;

    PartyLobby(KWid w, Option[] options) {
        this.w = w;
        this.options = options;
        this.pick = new byte[options.length];
    }

    static int value(byte[] settings, int i, Option[] options) {
        int v = i < settings.length ? settings[i] : 0;
        return Math.max(0, Math.min(options[i].values().length - 1, v));
    }

    private static String reason(int r) {
        return switch (r) {
            case PartyMsg.R_HOST_LEFT -> Tr.t("Хозяин закрыл комнату");
            case PartyMsg.R_FULL -> Tr.t("В комнате нет мест");
            case PartyMsg.R_STARTED -> Tr.t("Матч уже идёт");
            case PartyMsg.R_GONE -> Tr.t("Комната уже закрыта");
            case PartyMsg.R_TIMEOUT -> Tr.t("Связь с комнатой потеряна");
            case PartyMsg.R_BUSY -> Tr.t("Слишком много комнат, попробуй позже");
            default -> "";
        };
    }

    /** Рисует лобби поверх фона игры. Возвращает BACK, когда игрок уходит в меню. */
    int frame(FCanvas c, PartyClient net, float dt) {
        noticeT += dt;
        int W = c.w();
        int H = c.h();
        c.fill(0, 0, W, H, 0x8A1E1830);
        w.header(Tr.t("Играть с друзьями"));
        int pw = Math.min(300, W - 16);
        int px = (W - pw) / 2;
        int ph = Math.min(H - 54, 210);
        int py = 26;
        w.sticker(px, py, pw, ph, KWid.PAPER);
        int bottom = py + ph + 5;
        int result = NONE;
        if (!net.inRoom()) {
            w.centered(Tr.t("Открытые комнаты на этом сервере"), W / 2, py + 7, pw - 12, KWid.MUTED);
            int rowH = 20;
            int maxRows = Math.max(1, (ph - 48) / (rowH + 2));
            int y = py + 20;
            int shown = 0;
            for (PartyClient.Listing l : net.rooms) {
                if (shown >= maxRows) {
                    break;
                }
                boolean open = !l.started() && l.count() < l.max();
                c.fill(px + 6, y, pw - 12, rowH, 0xFFEDE0D2);
                int bw = 70;
                String title = l.host() + "  " + l.count() + "/" + l.max();
                c.text(c.ell(title, pw - bw - 30), px + 11, y + 2, KWid.INK);
                String sub = describe(l.settings());
                c.text(c.ell(sub, pw - bw - 30), px + 11, y + 11, KWid.MUTED);
                if (w.btn(open ? Tr.t("Войти") : (l.started() ? Tr.t("Идёт") : Tr.t("Полна")), px + pw - bw - 10, y + 2, bw, 15, open, KWid.MINT)) {
                    net.join(l.id());
                }
                y += rowH + 2;
                shown++;
            }
            if (net.rooms.isEmpty()) {
                w.para(Tr.t("Пока никого. Создай комнату и позови друзей: им нужно открыть эту же игру в Мяу Steam."),
                        px + 14, py + 40, pw - 28, 4, KWid.INK, false);
            }
            int by = py + ph - 22;
            if (w.btn(Tr.t("Создать комнату"), px + 8, by, pw - 16, 16, true, KWid.BUTTER)) {
                net.create(pick.clone());
            }
            if (w.btn(Tr.t("Назад"), W / 2 - 45, Math.min(H - 20, bottom), 90, 16, true, KWid.PAPER)) {
                result = BACK;
            }
        } else {
            boolean host = net.host();
            int max = PartyMsg.maxPlayers(net.game);
            int y = py + 7;
            w.centered(host ? Tr.t("Твоя комната") : Tr.t("Комната игрока ") + net.name(0), W / 2, y, pw - 12, KWid.INK);
            y += 13;
            int colW = (pw - 18) / 2;
            int rows = (max + 1) / 2;
            // на маленьком экране строки игроков пониже, чтобы настройки не наезжали на кнопку
            int slotH = Math.max(12, Math.min(15, (ph - 24 - 20 - 4 - options.length * 13) / Math.max(1, rows)));
            for (int i = 0; i < max; i++) {
                int x = px + 7 + (i % 2) * (colW + 4);
                int yy = y + (i / 2) * slotH;
                boolean in = net.present(i);
                c.fill(x, yy, colW, slotH - 2, in ? (i == net.slot ? 0xFFBDEBCD : 0xFFEDE0D2) : 0xFFF8EFE4);
                c.fill(x + 3, yy + (slotH - 2 - 7) / 2, 7, 7, in ? MysteryUi.COLORS[i % MysteryUi.COLORS.length] : 0xFFD6C8C8);
                c.text(c.ell(in ? net.name(i) : Tr.t("свободно"), colW - 18), x + 14, yy + (slotH - 2 - 8) / 2, in ? KWid.INK : KWid.MUTED);
            }
            y += rows * slotH + 4;
            // строки настроек ужимаются, чтобы не наезжать на кнопку «Начать»
            int optH = Math.max(12, Math.min(16, (py + ph - 24 - y) / Math.max(1, options.length)));
            for (int i = 0; i < options.length; i++) {
                int v = value(host ? pick : net.settings, i, options);
                c.text(c.ell(options[i].label(), pw / 2 - 14), px + 10, y + (optH - 2 - 8) / 2 + 1, KWid.INK);
                String s = options[i].values()[v];
                if (host) {
                    if (w.btn(s, px + pw / 2 - 4, y, pw / 2 - 4, optH - 2, true, KWid.SKY)) {
                        pick[i] = (byte) ((v + 1) % options[i].values().length);
                        net.setSettings(pick.clone());
                    }
                } else {
                    c.text(c.ell(s, pw / 2 - 8), px + pw / 2, y + (optH - 2 - 8) / 2 + 1, KWid.MUTED);
                }
                y += optH;
            }
            if (host) {
                if (w.btn(net.count() < 2 ? Tr.t("Ждём друзей...") : Tr.t("Начать!"), px + 8, py + ph - 22, pw - 16, 16,
                        net.count() >= 2, KWid.BUTTER)) {
                    net.start();
                }
            } else {
                w.centered(Tr.t("Хозяин скоро начнёт"), W / 2, py + ph - 17, pw - 12, KWid.MUTED);
            }
            if (w.btn(Tr.t("Выйти из комнаты"), W / 2 - 60, Math.min(H - 20, bottom), 120, 16, true, KWid.PINK)) {
                net.leave();
            }
        }
        String note = reason(net.notice);
        if (!note.isEmpty()) {
            w.centeredS(note, W / 2, H - 10, W - 8, KWid.RED);
        }
        return result;
    }

    private String describe(byte[] s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < options.length; i++) {
            if (i > 0) {
                b.append(" · ");
            }
            b.append(options[i].values()[value(s, i, options)]);
        }
        return b.toString();
    }
}
