package com.example.miniconsole.movers.client;

import com.example.miniconsole.diner.DinerScreen;
import com.example.miniconsole.diner.Tr;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.function.Supplier;

/** Ретро-ТВ: выбор игры — три большие карточки. Мышь, или 1/2/3, Esc — закрыть. */
public class GameMenuScreen extends Screen {
    private record Card(String title, String genre, String desc, int top, int bottom, int accent, Supplier<Screen> open) {
    }

    private final Card[] cards = {
            new Card("BUNNY'S DINER", Tr.t("Хоррор"), Tr.t("Ночные смены в забегаловке. Кто сидит за столиками — гости или чужие?"),
                    0xFF2A1830, 0xFF120A16, 0xFFE0485A, DinerScreen::new),
            new Card(Tr.t("ЛАПКИ ПРОЧЬ!"), Tr.t("Раннер"), Tr.t("Беги от робота-пылесоса по крышам и улицам, собирай рыбок, гоняйся с друзьями."),
                    0xFFF0A070, 0xFF8A5AA8, 0xFFFFD45A, SoftScreen::runner),
            new Card(Tr.t("ХЛОПУШКИ"), Tr.t("Бомберы"), Tr.t("Котики, конфетти и хитрые ловушки: взрывай ящики и соперников, до 4 игроков."),
                    0xFF8CD07A, 0xFF3E8A5A, 0xFFFF8A5A, SoftScreen::boom)};

    private int hover = -1;

    public GameMenuScreen() {
        super(Component.literal("Retro TV"));
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    private int[] layout(int i) {
        int n = cards.length;
        int gap = Math.max(6, width / 60);
        int cw = Math.min(170, (width - gap * (n + 1)) / n);
        int ch = Math.min(200, Math.max(110, height - 90));
        int x0 = (width - (cw * n + gap * (n - 1))) / 2;
        int y0 = Math.max(44, (height - ch) / 2 + 12);
        return new int[]{x0 + i * (cw + gap), y0, cw, ch};
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xFF1C1830, 0xFF0C0A14);
        Font f = font;
        String head = Tr.t("РЕТРО-ТВ · выбери игру");
        g.pose().pushPose();
        float k = width > 360 ? 2.0F : 1.0F;
        g.pose().translate(width / 2.0F, 14.0F, 0.0F);
        g.pose().scale(k, k, 1.0F);
        String h = SoftGame.ell(head, (int) ((width - 20) / k));
        g.drawString(f, h, -f.width(h) / 2, 0, 0xFFF4E8FF, true);
        g.pose().popPose();
        hover = -1;
        for (int i = 0; i < cards.length; i++) {
            int[] r = layout(i);
            boolean over = mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3];
            if (over) {
                hover = i;
            }
            Card c = cards[i];
            int lift = over ? 3 : 0;
            int x = r[0];
            int y = r[1] - lift;
            g.fill(x + 3, y + 4, x + r[2] + 3, y + r[3] + 4, 0x66000000);
            g.fillGradient(x, y, x + r[2], y + r[3], c.top, c.bottom);
            int b = over ? 0xFFFFFFFF : c.accent;
            g.fill(x, y, x + r[2], y + 2, b);
            g.fill(x, y + r[3] - 2, x + r[2], y + r[3], b);
            g.fill(x, y, x + 2, y + r[3], b);
            g.fill(x + r[2] - 2, y, x + r[2], y + r[3], b);
            int pad = 8;
            int tw = r[2] - pad * 2;
            String num = (i + 1) + "";
            g.drawString(f, num, x + r[2] - pad - f.width(num), y + pad, 0x99FFFFFF, false);
            String t = SoftGame.ell(c.title, tw - 10);
            g.drawString(f, t, x + pad, y + pad, 0xFFFFFFFF, true);
            String ge = SoftGame.ell(c.genre, tw);
            g.fill(x + pad, y + pad + 13, x + pad + f.width(ge) + 6, y + pad + 25, c.accent);
            g.drawString(f, ge, x + pad + 3, y + pad + 15, 0xFF1A1420, false);
            int ty = y + pad + 32;
            int maxLines = Math.max(1, (y + r[3] - pad - 22 - ty) / 10);
            var lines = SoftGame.wrapLines(c.desc, tw);
            for (int l = 0; l < Math.min(maxLines, lines.size()); l++) {
                String s = lines.get(l);
                if (l == maxLines - 1 && lines.size() > maxLines) {
                    s = SoftGame.ell(s + " ...", tw);
                }
                g.drawString(f, s, x + pad, ty + l * 10, 0xFFEDE6F2, true);
            }
            String play = SoftGame.ell(Tr.t("Играть"), tw - 8);
            int bw = Math.min(tw, f.width(play) + 20);
            int bx = x + (r[2] - bw) / 2;
            int by = y + r[3] - pad - 16;
            g.fill(bx, by, bx + bw, by + 16, over ? 0xFFFFFFFF : 0xE0FFFFFF);
            g.drawString(f, play, bx + (bw - f.width(play)) / 2, by + 4, 0xFF1A1420, false);
        }
        String hint = SoftGame.ell(Tr.t("Мышь или 1 / 2 / 3 · Esc — выйти"), width - 10);
        g.drawString(f, hint, (width - f.width(hint)) / 2, height - 12, 0xFF8C84A0, false);
    }

    private void open(int i) {
        if (i < 0 || i >= cards.length) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        mc.setScreen(cards[i].open.get());
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && hover >= 0) {
            open(hover);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= 49 && key <= 51) {
            open(key - 49);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
