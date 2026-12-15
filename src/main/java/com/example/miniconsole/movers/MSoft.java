package com.example.miniconsole.movers;



/**
 * Игра на программном 3D-движке (кадр + интерфейс на {@link FCanvas}). Окно Мяу Steam вызывает эти методы каждый кадр;
 * так устроены «Медвежата-грузчики», «Котик-Кафе» и «Котик Курьер».
 */
public interface MSoft {
    void frame(FCanvas c, float dt);

    boolean exitRequested();

    /** Прятать курсор и крутить камеру мышью. */
    boolean inPlay();

    /** Идёт игра (для счётчика времени в профиле). */
    boolean inMatch();

    /** Нужны ли сейчас WASD (по умолчанию — когда мышь захвачена игрой). */
    default boolean wantsKeys() {
        return inPlay();
    }

    void keys(boolean w, boolean a, boolean s, boolean d, boolean run);

    void look(float dx, float dy);

    /** Мышь крутит камеру (курсор спрятан, как в игре от первого лица). */
    default boolean mouseLook() {
        return false;
    }

    /** Пробел зажат (полёт духа вверх и т. п.). */
    default void space(boolean down) {
    }

    void mouseGrab();

    /** Напечатан символ (поле ввода чата). */
    default void typed(char ch) {
    }

    void scrolled(double dy);

    void key(int code);

    void pixelScale(float k);

    /** Окно игры закрыли (выйти из комнаты мультиплеера и т. п.). */
    default void closed() {
    }
}
