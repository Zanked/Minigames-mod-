package com.example.miniconsole.movers;

import java.util.Random;

/** Котик-соперник: смотрит на свою полосу вперёд, прыгает, катится и уходит на свободную. Уровни — реакция и ошибки. */
final class RunBot {
    private final Random rnd;
    private final int skill;
    private float think;
    private int ignored = -1;
    private int judged = -1;

    RunBot(int skill, long seed) {
        this.skill = Math.max(0, Math.min(2, skill));
        this.rnd = new Random(seed);
    }

    /** Расстояние до ближайшей помехи в полосе (большое — свободно). */
    private static float freeAhead(RunGame g, int lane) {
        float best = 99;
        for (RunTrack.Obstacle o : g.track.obstacles) {
            if (o.lane != lane || g.smashed(o)) {
                continue;
            }
            float s = o.start(g.z) - (o.ramp ? RunTrack.RAMP : 0);
            float e = o.start(g.z) + o.len;
            if (e < g.z - 0.4F) {
                continue;
            }
            // вагон с трапом мешает только тем, кто уже проехал начало трапа и остался внизу
            boolean wall = o.kind == RunTrack.BLOCK || o.kind == RunTrack.DUSTWALL
                    || o.kind == RunTrack.TRAIN && g.y < 1.0F && (!o.ramp || g.z > s + 0.6F);
            if (wall) {
                best = Math.min(best, Math.max(0, s - g.z));
            }
        }
        // снаряды босса, которые вот-вот упадут в эту полосу
        for (RunGame.Shot sh : g.shots) {
            if (sh.lane == lane || sh.lane2 == lane) {
                if (sh.kind == RunTrack.DUSTWALL) {
                    best = Math.min(best, Math.max(0, sh.z - g.z));
                }
            }
        }
        return best;
    }

    void tick(RunGame g, float dt) {
        if (g.over || g.countdown > 0) {
            return;
        }
        if (g.turbo >= RunGame.TURBO_NEED && skill > 0) {
            g.turbo();
        }
        think -= dt;
        if (think > 0) {
            return;
        }
        think = skill == 0 ? 0.09F : skill == 1 ? 0.05F : 0.02F;
        float reach = g.speed * (skill == 0 ? 0.55F : skill == 1 ? 0.75F : 1.0F);
        float here = freeAhead(g, g.lane);
        if (here < reach) {
            int best = g.lane;
            float bf = here;
            for (int d = -1; d <= 1; d += 2) {
                int l = g.lane + d;
                if (l < 0 || l > 2) {
                    continue;
                }
                float f = freeAhead(g, l);
                // в соседнюю полосу нельзя, если помеха прямо сбоку
                if (f > 1.6F && f > bf) {
                    bf = f;
                    best = l;
                }
            }
            if (best != g.lane) {
                g.move(best - g.lane);
                return;
            }
            // обе соседние заняты: пройти через среднюю
            if (g.lane != 1 && freeAhead(g, 1) > 1.6F) {
                g.move(1 - g.lane);
                return;
            }
        }
        // свободно впереди: свернуть к призу или рыбкам в соседней полосе
        if (skill > 0 && here >= reach * 1.6F && rnd.nextFloat() < (skill == 2 ? 0.6F : 0.3F)) {
            for (RunTrack.Item it : g.track.items) {
                float d = it.z - g.z;
                if (g.taken(it) || d < 4 || d > 22 || Math.abs(it.lane - g.lane) != 1 || it.y > 1.2F) {
                    continue;
                }
                if (it.kind != RunTrack.COIN || skill == 2) {
                    if (freeAhead(g, it.lane) > d + 2) {
                        g.move(it.lane - g.lane);
                        return;
                    }
                }
            }
        }
        for (RunTrack.Obstacle o : g.track.obstacles) {
            boolean low = o.kind == RunTrack.BARRIER || o.kind == RunTrack.PILE || o.kind == RunTrack.ROLLER;
            if (o.lane != g.lane || g.smashed(o) || !low && o.kind != RunTrack.BAR) {
                continue;
            }
            float d = o.z - g.z;
            // клубок катится навстречу: сближение быстрее
            float closing = g.speed + (o.kind == RunTrack.ROLLER ? 7.0F : 0.0F);
            if (d < 0 || d > closing * 0.27F + 0.4F || o.id == ignored) {
                continue;
            }
            // слабый соперник иногда зевает
            if (o.id != judged) {
                judged = o.id;
                if (rnd.nextFloat() < (skill == 0 ? 0.2F : skill == 1 ? 0.07F : 0.012F)) {
                    ignored = o.id;
                    continue;
                }
            }
            if (low) {
                if (g.grounded) {
                    g.jump();
                }
            } else if (g.slide < 0.25F) {
                g.duck();
            }
            return;
        }
    }
}
