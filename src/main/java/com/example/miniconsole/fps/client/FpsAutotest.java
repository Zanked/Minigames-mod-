package com.example.miniconsole.fps.client;

import com.example.miniconsole.fps.app.App;
import com.example.miniconsole.fps.app.Keys;
import com.example.miniconsole.fps.app.Session;
import com.example.miniconsole.fps.core.game.Combat;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Weapon;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Set;

/**
 * Автопроверка в CI (без человека): проходит меню, матч, магазин, бой, наблюдение, итоги и снимает экран
 * на каждом шаге; в лог пишет время кадра по частям (логика, 3D, интерфейс).
 */
final class FpsAutotest {
    private static final Logger LOG = LogUtils.getLogger();
    final Set<Integer> keys = new HashSet<>();
    final boolean[] mouse = new boolean[3];
    private int step, frames;
    private float logic, scene, ui;
    private int perfFrames;
    private boolean shot;

    void before(FpsScreen s, App app) {
        frames++;
        switch (step) {
            case 0 -> {
                if (app.page == App.Page.MAIN && frames > 40) next("menu");
            }
            case 1 -> {
                if (frames == 1) app.page = App.Page.PLAY;
                if (frames > 25) next("lobby");
            }
            case 2 -> {
                if (frames == 1) app.page = App.Page.COLLECTION;
                if (frames > 25) next("collection");
            }
            case 3 -> {
                if (frames == 1) {
                    app.page = App.Page.MAIN;
                    app.settings.rounds = 3;
                    app.settings.difficulty = 2;
                    app.startMatch(Mode.COMPETITIVE);
                }
                if (frames == 8) app.key(Keys.B, true, false);
                if (frames > 14) next("buy");
            }
            case 4 -> {
                Session ss = app.session;
                if (frames == 1) {
                    app.key(Keys.ESCAPE, true, false);
                    ss.buy(Weapon.AK, false);
                    ss.buy(Weapon.KEVLAR, false);
                }
                if (frames > 3 && frames < 60) keys.add(Keys.W);
                else keys.remove(Keys.W);
                if (frames > 70) next("hud");
            }
            case 5 -> {
                // ждём перестрелку: поворачиваемся к ближайшему врагу и стреляем
                Session ss = app.session;
                Player h = ss.human;
                if (h.alive) {
                    Player best = null;
                    float bd = 1e9f;
                    for (Player p : ss.m.players) {
                        if (!p.alive || !p.enemyOf(h)) continue;
                        float d = (p.x - h.x) * (p.x - h.x) + (p.z - h.z) * (p.z - h.z);
                        if (d < bd) {
                            bd = d;
                            best = p;
                        }
                    }
                    if (best != null && bd < 30 * 30) {
                        ss.lookYaw = (float) Math.atan2(best.x - h.x, -(best.z - h.z));
                        ss.lookPitch = (float) -Math.atan2(best.y + 1.2f - h.eyeY(), Math.sqrt(bd));
                        mouse[0] = frames % 6 < 3;
                    } else mouse[0] = false;
                }
                if (frames > 160 || ss.feed.size() >= 2 && frames > 40) {
                    mouse[0] = false;
                    next("fight");
                }
            }
            case 6 -> {
                Session ss = app.session;
                if (frames == 1 && ss.human.alive) {
                    Player k = null;
                    for (Player p : ss.m.players) if (p.alive && p.enemyOf(ss.human)) k = p;
                    ss.m.damage(ss.human, k, Weapon.AWP, 500, Combat.HEAD, ss.human.x, ss.human.y + 1.6f, ss.human.z, 0, 1);
                }
                if (frames > 45) next("spectate");
            }
            case 7 -> {
                if (frames == 1) keys.add(Keys.TAB);
                if (frames > 4) {
                    keys.remove(Keys.TAB);
                    next("scoreboard");
                }
            }
            case 8 -> {
                Session ss = app.session;
                if (frames == 1) {
                    // перемотка матча без отрисовки
                    long t0 = System.nanoTime();
                    int n = 0;
                    while (!ss.finished && n < 64 * 900) {
                        ss.update(1f / 64f);
                        n++;
                    }
                    LOG.info("FPSTEST fast-forward {} ticks in {} ms, finished={} score {}:{}", n, (System.nanoTime() - t0) / 1000000,
                            ss.finished, ss.m.scoreBlue, ss.m.scoreRed);
                }
                if (frames > 30) next("results");
            }
            case 9 -> {
                if (frames == 1) {
                    app.leaveMatch();
                    app.startMatch(Mode.TDM);
                }
                if (frames > 60) next("tdm");
            }
            case 10 -> {
                if (frames == 1) {
                    app.session.paused = true;
                }
                if (frames > 6) next("pause");
            }
            case 11 -> {
                LOG.info("FPSTEST DONE");
                Minecraft.getInstance().stop();
                step++;
            }
            default -> {
            }
        }
    }

    private String pending;

    private void next(String shotName) {
        pending = shotName;
    }

    void after(FpsScreen s, App app, float logicMs, float sceneMs, float uiMs) {
        logic += logicMs;
        scene += sceneMs;
        ui += uiMs;
        perfFrames++;
        if (pending != null) {
            LOG.info("FPSTEST step {} '{}': frames={} avg logic {} ms, 3D {} ms, ui {} ms, fps {}", step, pending, perfFrames,
                    String.format("%.2f", logic / perfFrames), String.format("%.2f", scene / perfFrames), String.format("%.2f", ui / perfFrames),
                    String.format("%.1f", app.fps));
            FpsShots.capture(pending);
            pending = null;
            logic = scene = ui = 0;
            perfFrames = 0;
            step++;
            frames = 0;
        }
    }
}
