package com.example.miniconsole.diner;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** BUNNY'S DINER на весь экран: открывается с ретро-телевизора, Esc в главном меню игры — обратно в Minecraft. */
public class DinerScreen extends Screen {
    private final DinerGame game = new DinerGame(new DinerOs());
    private boolean opened;

    public DinerScreen() {
        super(Component.literal("BUNNY'S DINER"));
    }

    @Override
    protected void init() {
        if (!opened) {
            opened = true;
            game.opened(Util.getMillis());
        }
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        game.render(g, new int[]{0, 0, width, height}, mouseX, mouseY, Util.getMillis());
        if (game.exitRequested()) {
            onClose();
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        game.key(key);
        if (game.exitRequested()) {
            onClose();
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return game.typed(c);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        game.click(x, y);
        if (game.exitRequested()) {
            onClose();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        return game.scrolled(x, y, sy);
    }

    @Override
    public void removed() {
        game.closed();
    }
}
