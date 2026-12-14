package com.example.miniconsole.bedwars.core;

/** Сложность ботов: скорость реакции, меткость, скорость моста, «клатч» и т.д. */
public enum BotDifficulty {
    //        название    реакция  ошибка прицела  тиков на блок моста  шанс клатча  доп. задержка удара  дальность удара  стрейф
    EASY("Лёгкие", 14, 14.0f, 14, 0.15, 7, 2.6, 0.2),
    NORMAL("Обычные", 9, 8.0f, 10, 0.55, 3, 2.85, 0.5),
    HARD("Сложные", 5, 4.0f, 7, 0.85, 1, 3.0, 0.8),
    INSANE("Безумные", 2, 1.5f, 5, 1.0, 0, 3.0, 1.0);

    public final String title;
    public final int reactionTicks;
    public final float aimError;
    public final int bridgeTicksPerBlock;
    public final double clutchChance;
    public final int extraAttackDelay;
    public final double reach;
    public final double strafeSkill;

    BotDifficulty(String title, int reactionTicks, float aimError, int bridgeTicksPerBlock,
                  double clutchChance, int extraAttackDelay, double reach, double strafeSkill) {
        this.title = title;
        this.reactionTicks = reactionTicks;
        this.aimError = aimError;
        this.bridgeTicksPerBlock = bridgeTicksPerBlock;
        this.clutchChance = clutchChance;
        this.extraAttackDelay = extraAttackDelay;
        this.reach = reach;
        this.strafeSkill = strafeSkill;
    }

    public BotDifficulty next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
