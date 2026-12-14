package com.example.miniconsole.murder.core;

/** Сложность ботов Murder Mystery: реакция, обзор, меткость, доверие к слухам, осторожность убийцы. */
public enum MurderDifficulty {
    //      название   реакция  угол обзора  дальность  ошибка прицела  уверенность для выстрела  доверие к чату  терпение убийцы
    EASY("Лёгкие", 14, 100, 20, 9.0f, 0.70, 0.30, 0.45),
    NORMAL("Обычные", 9, 125, 28, 5.0f, 0.85, 0.45, 0.70),
    HARD("Сложные", 5, 150, 36, 2.2f, 0.98, 0.40, 0.90);

    public final String title;
    public final int reactionTicks;
    public final double fovDegrees;
    public final double viewDistance;
    public final float aimError;
    /** Детектив/невиновный стреляет, если подозрение не ниже этого (на «лёгких» можно ошибиться). */
    public final double shootConfidence;
    /** Насколько верит обвинениям в чате. */
    public final double chatTrust;
    /** Насколько убийца ждёт момента без свидетелей (0..1). */
    public final double murderPatience;

    MurderDifficulty(String title, int reactionTicks, double fovDegrees, double viewDistance, float aimError,
                     double shootConfidence, double chatTrust, double murderPatience) {
        this.title = title;
        this.reactionTicks = reactionTicks;
        this.fovDegrees = fovDegrees;
        this.viewDistance = viewDistance;
        this.aimError = aimError;
        this.shootConfidence = shootConfidence;
        this.chatTrust = chatTrust;
        this.murderPatience = murderPatience;
    }

    public MurderDifficulty next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** Попадает ли точка в поле зрения: dot — косинус угла между взглядом и направлением на цель. */
    public boolean inFov(double cosAngle) {
        return cosAngle >= Math.cos(Math.toRadians(fovDegrees / 2));
    }
}
