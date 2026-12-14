package com.example.miniconsole.fps.core.ai;

import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.game.Weapon;

/**
 * Закупка ботов: пистолетный раунд, эко, форс, полная закупка по решению команды; роль влияет на выбор
 * (снайпер, поддержка с гранатами, входящий). Богатый бот может купить ствол бедному товарищу.
 */
final class BotEconomy {
    private BotEconomy() {}

    static void buy(Match m, BotBrain b) {
        Player p = b.p;
        TeamAI.Buy plan = b.team.buy;
        boolean t = p.side == Team.T;
        int role = b.index % 5; // 0 — входящий, 1 — поддержка, 2 — снайпер/якорь, 3 — люркер, 4 — универсал
        if (plan == TeamAI.Buy.PISTOL) {
            if (role == 1 || role == 4) {
                m.buy(p, Weapon.FLASH, false);
                m.buy(p, Weapon.SMOKE, false);
                if (p.money >= 650) m.buy(p, Weapon.KEVLAR, false);
            } else if (role == 2) {
                m.buy(p, Weapon.DEAGLE, false);
            } else {
                m.buy(p, Weapon.KEVLAR, false);
            }
            if (!t && p.money >= 400 && role == 3) m.buy(p, Weapon.DEFUSER, false);
            return;
        }
        if (plan == TeamAI.Buy.ECO) {
            // сохраняем: максимум пистолет получше, если денег всё равно много
            if (p.money > 4200) fullBuy(m, b, role, t);
            else if (p.money > 2400 && role == 2) m.buy(p, Weapon.DEAGLE, false);
            return;
        }
        if (plan == TeamAI.Buy.FORCE && p.money < 3600) {
            if (p.money >= 2400) {
                m.buy(p, t ? Weapon.GALIL : Weapon.FAMAS, false);
            } else if (p.money >= 1400) {
                m.buy(p, role % 2 == 0 ? Weapon.UMP : Weapon.MP5, false);
            } else if (p.money >= 700) {
                m.buy(p, Weapon.DEAGLE, false);
            }
            if (p.money >= 650) m.buy(p, Weapon.KEVLAR, false);
            if (p.money >= 200) m.buy(p, Weapon.FLASH, false);
            return;
        }
        fullBuy(m, b, role, t);
    }

    private static void fullBuy(Match m, BotBrain b, int role, boolean t) {
        Player p = b.p;
        // помочь бедному товарищу (сильные боты)
        if (b.sk.teamwork >= 0.85f && p.money >= 7600 && m.phase == Match.Phase.FREEZE) {
            for (Player o : m.players) {
                if (o != p && o.squad == p.squad && o.money < 2500 && o.slots[0] == null && o.alive) {
                    Weapon gift = t ? Weapon.AK : Weapon.M4;
                    if (m.buy(p, gift, false) == null) {
                        // поворачиваемся к товарищу и бросаем
                        p.yaw = com.example.miniconsole.fps.core.MathUtil.yawOf(o.x - p.x, o.z - p.z);
                        m.dropWeapon(p, 0, true);
                        b.radio(Radio.DROP, null, 1f);
                    }
                    break;
                }
            }
        }
        Weapon primary;
        if (role == 2 && p.money >= 6200 && b.sk != BotSkill.EASY) primary = Weapon.AWP;
        else if (p.money >= (t ? 2700 : 2900) + 1000) primary = t ? Weapon.AK : Weapon.M4;
        else if (p.money >= 2800) primary = t ? Weapon.GALIL : Weapon.FAMAS;
        else if (p.money >= 2100) primary = role == 3 ? Weapon.SCOUT : Weapon.UMP;
        else primary = Weapon.MP5;
        if (p.slots[0] == null || p.slots[0].w.price < primary.price - 300) m.buy(p, primary, false);
        if (p.money >= 1000) m.buy(p, Weapon.HELMET, false);
        else if (p.money >= 650) m.buy(p, Weapon.KEVLAR, false);
        // гранаты по роли
        if (role == 1 || role == 4) {
            m.buy(p, Weapon.SMOKE, false);
            m.buy(p, Weapon.FLASH, false);
            m.buy(p, Weapon.FLASH, false);
        } else if (role == 0) {
            m.buy(p, Weapon.FLASH, false);
            m.buy(p, Weapon.HE, false);
        } else {
            m.buy(p, t ? Weapon.MOLOTOV : Weapon.INCENDIARY, false);
            m.buy(p, Weapon.SMOKE, false);
        }
        if (!t && p.money >= 400) m.buy(p, Weapon.DEFUSER, false);
        if (p.money >= 900) m.buy(p, Weapon.HE, false);
    }
}
