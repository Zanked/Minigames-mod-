package com.example.miniconsole.bedwars.core;

/** Сложность ботов: скорость реакции, меткость, скорость моста, «клатч» и т.д. */
public enum BotDifficulty {
    //        название    реакция  ошибка прицела  тиков на блок моста  шанс клатча  доп. задержка удара  дальность удара  стрейф
    //        (+ дальность зрения, косинус половины угла обзора, слышимость шагов)
    EASY("Лёгкие", 14, 14.0f, 18, 0.05, 7, 2.6, 0.2, 26, 0.45, 4),
    NORMAL("Обычные", 9, 8.0f, 13, 0.3, 3, 2.85, 0.5, 36, 0.25, 6),
    HARD("Сложные", 6, 4.0f, 10, 0.55, 1, 3.0, 0.8, 46, 0.05, 7),
    INSANE("Безумные", 4, 1.5f, 8, 0.8, 0, 3.0, 1.0, 56, -0.1, 8);

    public final String title;
    public final int reactionTicks;
    public final float aimError;
    public final int bridgeTicksPerBlock;
    public final double clutchChance;
    public final int extraAttackDelay;
    public final double reach;
    public final double strafeSkill;
    public final double viewDistance;
    public final double fovCos;
    public final double hearing;

    BotDifficulty(String title, int reactionTicks, float aimError, int bridgeTicksPerBlock,
                  double clutchChance, int extraAttackDelay, double reach, double strafeSkill,
                  double viewDistance, double fovCos, double hearing) {
        this.viewDistance = viewDistance;
        this.fovCos = fovCos;
        this.hearing = hearing;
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
