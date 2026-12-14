package com.example.miniconsole.fps.core.ai;

/**
 * Уровни сложности. Разница не только в меткости: у сильных ботов лучше решения —
 * гранаты по раскидкам, трейды, ротации по информации, перекрёстные позиции, финты, экономия.
 */
public enum BotSkill {
    //       ru          en       react  aimDeg/s  err    head  spray  think  nades  team  hold  trade  flank  fake  burst
    EASY("Лёгкие", "Easy", 0.55f, 200f, 0.065f, 0.12f, 0.15f, 0.5f, 0.0f, 0.2f, 0.2f, 0.0f, 0.0f, 0.0f, false),
    NORMAL("Обычные", "Normal", 0.36f, 320f, 0.038f, 0.32f, 0.5f, 0.35f, 0.45f, 0.6f, 0.5f, 0.4f, 0.15f, 0.0f, true),
    HARD("Сложные", "Hard", 0.25f, 460f, 0.022f, 0.52f, 0.75f, 0.25f, 0.85f, 0.85f, 0.75f, 0.8f, 0.3f, 0.15f, true),
    EXPERT("Эксперт", "Expert", 0.18f, 600f, 0.014f, 0.66f, 0.9f, 0.18f, 1.0f, 1.0f, 0.9f, 1.0f, 0.45f, 0.3f, true);

    public final String ru, en;
    public final float reaction, aimSpeed, aimError, headChance, sprayControl, think;
    /** Насколько охотно и грамотно бросает гранаты. */
    public final float nades;
    /** Насколько держится командного плана (ротации, сбор, поддержка). */
    public final float teamwork;
    /** Терпение: держать угол, а не бежать вперёд. */
    public final float patience;
    public final float trade, flank, fake;
    public final boolean burst;

    BotSkill(String ru, String en, float reaction, float aimSpeed, float aimError, float headChance, float sprayControl, float think,
             float nades, float teamwork, float patience, float trade, float flank, float fake, boolean burst) {
        this.ru = ru;
        this.en = en;
        this.reaction = reaction;
        this.aimSpeed = aimSpeed;
        this.aimError = aimError;
        this.headChance = headChance;
        this.sprayControl = sprayControl;
        this.think = think;
        this.nades = nades;
        this.teamwork = teamwork;
        this.patience = patience;
        this.trade = trade;
        this.flank = flank;
        this.fake = fake;
        this.burst = burst;
    }

    public String name(boolean ru) {
        return ru ? this.ru : en;
    }

    public static BotSkill of(int i) {
        return values()[Math.max(0, Math.min(3, i))];
    }
}
