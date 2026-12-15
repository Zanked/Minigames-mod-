package com.example.miniconsole.movers.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Игра на программном 3D-движке на весь экран. Выход — кнопкой «Выход» в меню игры (Esc там же открывает паузу/назад). */
public class SoftScreen extends Screen {
    private final SoftGame game;
    private boolean opened;

    private SoftScreen(String title, SoftGame game) {
        super(Component.literal(title));
        this.game = game;
    }

    public static SoftScreen runner() {
        return new SoftScreen("Лапки прочь!", new Games.Runner());
    }

    public static SoftScreen boom() {
        return new SoftScreen("Хлопушки", new Games.Boom());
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
        game.render(g, width, height, mouseX, mouseY, Util.getMillis());
        if (game.exitRequested()) {
            back();
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        game.key(key);
        if (game.exitRequested()) {
            back();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        game.scrolled(sy);
        return true;
    }

    /** «Выход» из игры — обратно к выбору игр на телевизоре. */
    private void back() {
        if (minecraft != null) {
            minecraft.setScreen(new GameMenuScreen());
        }
    }

    @Override
    public void removed() {
        game.closed();
    }
}
