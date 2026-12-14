package com.example.miniconsole.fps.core.game;

/**
 * Сторона в раунде: атака (закладывают бомбу) или защита. Команды игроков — «Синие» и «Красные» ({@link Squad});
 * в соревновательном режиме они меняются сторонами после половины матча. FFA — каждый сам за себя.
 */
public enum Team {
    T("Атака", "Attack", 1), CT("Защита", "Defense", 2), FFA("Сам за себя", "Free", 0);

    public final String ru, en;
    public final int side;

    Team(String ru, String en, int side) {
        this.ru = ru;
        this.en = en;
        this.side = side;
    }

    public Team other() {
        return this == T ? CT : this == CT ? T : FFA;
    }

    public String name(boolean ru) {
        return ru ? this.ru : en;
    }

    /** Команда игроков. */
    public enum Squad {
        BLUE("Синие", "Blue", 0x4C8DE0, 0x2F5FA8), RED("Красные", "Red", 0xE05A4E, 0xA8362E);

        public final String ru, en;
        public final int color, dark;

        Squad(String ru, String en, int color, int dark) {
            this.ru = ru;
            this.en = en;
            this.color = color;
            this.dark = dark;
        }

        public Squad other() {
            return this == BLUE ? RED : BLUE;
        }

        public String name(boolean ru) {
            return ru ? this.ru : en;
        }
    }
}
