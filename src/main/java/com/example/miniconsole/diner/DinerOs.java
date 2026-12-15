package com.example.miniconsole.diner;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Текст и звук для BUNNY'S DINER: один шрифт Minecraft, всё длинное обрезается «...» или переносится по словам. */
final class DinerOs {
    Font fnt() {
        return Minecraft.getInstance().font;
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    void sfx(Supplier<SoundEvent> sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound.get(), pitch, volume));
    }

    void tx(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(fnt(), s, x, y, color, false);
    }

    void txf(GuiGraphics g, String s, int x, int y, int maxW, int color) {
        tx(g, ell(s, maxW), x, y, color);
    }

    void txfCenter(GuiGraphics g, String s, int cx, int y, int maxW, int color) {
        String t = ell(s, maxW);
        tx(g, t, cx - fnt().width(t) / 2, y, color);
    }

    void txBoldF(GuiGraphics g, String s, int x, int y, int maxW, int color) {
        g.drawString(fnt(), Component.literal(ellBold(s, maxW)).withStyle(ChatFormatting.BOLD), x, y, color, false);
    }

    int maxW(String... items) {
        int m = 0;
        for (String s : items) {
            m = Math.max(m, fnt().width(s));
        }
        return m;
    }

    String ell(String s, int maxW) {
        Font f = fnt();
        if (f.width(s) <= maxW) {
            return s;
        }
        return f.plainSubstrByWidth(s, Math.max(0, maxW - f.width("..."))) + "...";
    }

    private String ellBold(String s, int maxW) {
        Font f = fnt();
        if (f.width(Component.literal(s).withStyle(ChatFormatting.BOLD)) <= maxW) {
            return s;
        }
        int dots = f.width(Component.literal("...").withStyle(ChatFormatting.BOLD));
        int lo = 0;
        int hi = s.length() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (f.width(Component.literal(s.substring(0, mid)).withStyle(ChatFormatting.BOLD)) + dots <= maxW) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo == 0 ? (dots <= maxW ? "..." : "") : s.substring(0, lo).stripTrailing() + "...";
    }

    List<String> wrapLines(String text, int maxW) {
        Font font = fnt();
        List<String> out = new ArrayList<>();
        for (String para : text.split("\\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String tryLine = line.length() == 0 ? word : line + " " + word;
                if (font.width(tryLine) <= maxW) {
                    line = new StringBuilder(tryLine);
                    continue;
                }
                if (line.length() > 0) {
                    out.add(line.toString());
                    line = new StringBuilder();
                }
                String rest = word;
                while (font.width(rest) > maxW && rest.length() > 1) {
                    String part = font.plainSubstrByWidth(rest, maxW);
                    if (part.isEmpty()) {
                        break;
                    }
                    out.add(part);
                    rest = rest.substring(part.length());
                }
                line = new StringBuilder(rest);
            }
            out.add(line.toString());
        }
        return out;
    }
}
