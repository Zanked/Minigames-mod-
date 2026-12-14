package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Weapon;

/** То, что игре даёт Minecraft-клиент: клавиатура, мышь, звук, иконки, выход. */
public interface Platform {
    boolean keyDown(int key);

    boolean mouseDown(int button);

    void setCursorLocked(boolean locked);

    /** Закрыть игру и вернуться в Minecraft. */
    void exit();

    Sounds sounds();

    Icons icons();

    /** Язык Minecraft начинается с "ru"? */
    boolean russianLocale();

    String playerName();

    java.nio.file.Path configDir();

    /** Сообщение в лог. */
    void log(String s);

    interface Sounds {
        /** Звук в мире (позиция) или интерфейсный (relative=true, x=панорама -1..1). */
        void play(String name, float x, float y, float z, float volume, float pitch, boolean relative);

        void setListener(float x, float y, float z, float yaw, float pitch);

        void setMasterVolume(float v);

        /** Зацикленный фон: громкость 0 — выключить. */
        void ambient(String name, float volume);

        boolean ready();
    }

    interface Icons {
        /** Текстура и UV иконки оружия (вид сбоку), или null. {tex, u0, v0, u1, v1, aspect} */
        float[] weapon(Weapon w, int skin);

        /** Портрет зверька игрока. */
        float[] portrait(Player p);

        /** Текстура миникарты: {tex, x0, z0, size} — сколько метров мира покрывает текстура. */
        float[] minimap();

        /**
         * 3D-превью в отдельную текстуру (рисуется до интерфейса этого кадра). slot — номер окна превью.
         * player или weapon (одно из двух). Возвращает {tex, u0, v0, u1, v1}.
         */
        float[] preview(int slot, Player player, Weapon weapon, int skin, float spin, int pxW, int pxH);
    }
}
