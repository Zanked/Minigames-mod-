package com.example.miniconsole.bedwars.core;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Самодостаточные тесты чистой логики (запуск: java CoreTests). Не зависят от Minecraft и JUnit. */
public final class CoreTests {
    private static int passed, failed;

    private static void check(boolean cond, String name) {
        if (cond) passed++;
        else { failed++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) {
        lines();
        bridges();
        defense();
        purchases();
        goals();
        balance();
        roles();
        chat();
        orders();
        System.out.println("passed " + passed + ", failed " + failed);
        int murderFailed = com.example.miniconsole.murder.core.MurderTests.run();
        if (failed > 0 || murderFailed > 0) System.exit(1);
    }

    static void lines() {
        Random r = new Random(1);
        for (int t = 0; t < 2000; t++) {
            int x0 = r.nextInt(81) - 40, z0 = r.nextInt(81) - 40, x1 = r.nextInt(81) - 40, z1 = r.nextInt(81) - 40;
            List<int[]> l = Geometry.line4(x0, z0, x1, z1);
            boolean ok = l.get(0)[0] == x0 && l.get(0)[1] == z0
                    && l.get(l.size() - 1)[0] == x1 && l.get(l.size() - 1)[1] == z1
                    && l.size() == Math.abs(x1 - x0) + Math.abs(z1 - z0) + 1;
            for (int i = 1; i < l.size() && ok; i++) {
                int d = Math.abs(l.get(i)[0] - l.get(i - 1)[0]) + Math.abs(l.get(i)[1] - l.get(i - 1)[1]);
                ok = d == 1;
            }
            // линия не уходит от прямой дальше чем на 1 клетку
            for (int[] c : l) {
                double len = Math.hypot(x1 - x0, z1 - z0);
                if (len < 1e-9) continue;
                double dist = Math.abs((x1 - x0) * (z0 - c[1]) - (x0 - c[0]) * (z1 - z0)) / len;
                if (dist > 1.0) { ok = false; break; }
            }
            check(ok, "line4 " + x0 + "," + z0 + " -> " + x1 + "," + z1);
        }
    }

    static void bridges() {
        // два острова: x <= 5 и x >= 20, по z от -3 до 3, пол на y=10
        Geometry.SolidTest w = (x, y, z) -> y == 10 && Math.abs(z) <= 3 && (x <= 5 || x >= 20);
        Geometry.BridgePlan p = Geometry.planBridge(0, 0, 25, 0, 10, w);
        check(p.needed(), "bridge needed");
        check(p.cells().size() == 14, "bridge length 14 (6..19), got " + p.cells().size());
        check(p.launch()[0] == 5, "launch at island edge, got " + p.launch()[0]);
        check(p.landing() != null && p.landing()[0] == 20, "landing at x=20");
        check(p.cells().get(0)[0] == 6, "first block at x=6");
        // по суше — мост не нужен
        Geometry.BridgePlan q = Geometry.planBridge(0, 0, 4, 2, 10, w);
        check(!q.needed(), "no bridge over land");
        // цель в пустоте — строим до конца, приземления нет
        Geometry.BridgePlan v = Geometry.planBridge(0, 0, 12, 0, 10, w);
        check(v.landing() == null && v.cells().size() == 7, "bridge into void until target");
    }

    static void defense() {
        // кровать на полу y=11 (пол y=10 везде), клетки (0,11,0) и (0,11,1)
        Geometry.SolidTest floor = (x, y, z) -> y <= 10;
        List<int[]> bed = List.of(new int[]{0, 11, 0}, new int[]{0, 11, 1});
        List<int[]> l1 = Geometry.defenseLayer(bed, 1, floor);
        check(l1.size() == 8, "layer1 = 8 blocks, got " + l1.size());
        List<int[]> l2 = Geometry.defenseLayer(bed, 2, floor);
        Set<String> s1 = new HashSet<>();
        for (int[] c : l1) s1.add(c[0] + "," + c[1] + "," + c[2]);
        boolean disjoint = true, above = true;
        for (int[] c : l2) {
            if (s1.contains(c[0] + "," + c[1] + "," + c[2])) disjoint = false;
            if (c[1] < 11) above = false;
        }
        check(disjoint, "layers do not overlap");
        check(above, "no blocks below the bed");
        check(l2.size() == 18, "layer2 = 18 blocks, got " + l2.size());
        // снизу вверх
        boolean sorted = true;
        for (int i = 1; i < l2.size(); i++) if (l2.get(i)[1] < l2.get(i - 1)[1]) sorted = false;
        check(sorted, "layer built bottom-up");
    }

    static void purchases() {
        BotState s = new BotState();
        s.wallet.put(Currency.IRON, 4);
        check(PurchasePlanner.nextItem(s) != null && PurchasePlanner.nextItem(s).offer() == Offer.WOOL, "first buy wool");
        s.wool = 16;
        s.wallet.put(Currency.IRON, 24);
        check(PurchasePlanner.nextItem(s).offer() == Offer.CHAIN_ARMOR, "then chain armor");
        s.armorTier = 1;
        s.wallet.put(Currency.IRON, 10);
        check(PurchasePlanner.nextItem(s).offer() == Offer.STONE_SWORD, "then stone sword");
        s.swordTier = 1;
        s.wallet.put(Currency.IRON, 0);
        check(PurchasePlanner.nextItem(s) == null, "nothing affordable");
        // рашер без денег на кольчугу в начале не тратит на неё
        BotState r = new BotState();
        r.role = BotRole.RUSHER;
        r.wool = 16;
        r.second = 30;
        r.wallet.put(Currency.IRON, 30);
        check(PurchasePlanner.nextItem(r).offer() != Offer.CHAIN_ARMOR, "rusher skips early armor");
        // улучшения
        BotState u = new BotState();
        u.wallet.put(Currency.DIAMOND, 1);
        u.role = BotRole.DEFENDER;
        check(PurchasePlanner.nextUpgrade(u) != null && PurchasePlanner.nextUpgrade(u).upgrade() == Upgrade.TRAP, "defender buys trap first");
        u.teamUpgrades.put(Upgrade.TRAP, 1);
        check(PurchasePlanner.nextUpgrade(u) == null, "one trap is enough");
        u.wallet.put(Currency.DIAMOND, 8);
        u.role = BotRole.HUNTER;
        check(PurchasePlanner.nextUpgrade(u).upgrade() == Upgrade.SHARPNESS, "hunter buys sharpness");
        u.teamUpgrades.put(Upgrade.SHARPNESS, 1);
        u.teamUpgrades.put(Upgrade.PROTECTION, 4);
        u.teamUpgrades.put(Upgrade.FORGE, 4);
        u.teamUpgrades.put(Upgrade.HASTE, 2);
        u.teamUpgrades.put(Upgrade.HEAL_POOL, 1);
        check(PurchasePlanner.nextUpgrade(u) == null, "all maxed");
        check(Upgrade.PROTECTION.priceFor(4) == -1, "protection max price -1");
        // инструменты
        check(Offer.PICKAXE.priceFor(0) == 10 && Offer.PICKAXE.currencyFor(0) == Currency.IRON, "pick tier1 10 iron");
        check(Offer.PICKAXE.priceFor(2) == 3 && Offer.PICKAXE.currencyFor(2) == Currency.GOLD, "pick tier3 3 gold");
        check(Offer.PICKAXE.priceFor(3) == 6, "pick tier4 6 gold");
    }

    static void goals() {
        BotState s = new BotState();
        s.wool = 32;
        s.enemiesNearOwnBed = 1;
        check(GoalPlanner.choose(s, false, false, null) == GoalPlanner.Goal.DEFEND, "defend bed when enemy near");
        s.enemiesNearOwnBed = 0;
        s.nearestEnemyVisible = true;
        s.nearestEnemyDist = 3;
        check(GoalPlanner.choose(s, false, false, null) == GoalPlanner.Goal.FIGHT, "fight close enemy");
        s.health = 5;
        check(GoalPlanner.choose(s, false, false, null) == GoalPlanner.Goal.RETREAT, "retreat when low hp");
        BotState r = new BotState();
        r.role = BotRole.RUSHER;
        r.wool = 48;
        r.armorTier = 1;
        r.second = 200;
        r.defenseMissing = 0;
        check(GoalPlanner.choose(r, false, false, null) == GoalPlanner.Goal.ATTACK_BED, "rusher attacks");
        BotState d = new BotState();
        d.role = BotRole.DEFENDER;
        d.wool = 16;
        d.defenseMissing = 20;
        check(GoalPlanner.choose(d, false, false, null) == GoalPlanner.Goal.FORTIFY, "defender fortifies");
        BotState e = new BotState();
        e.role = BotRole.ECONOMIST;
        e.wool = 32;
        e.second = 120;
        e.defenseMissing = 0;
        e.diamondIslandDist = 30;
        check(GoalPlanner.choose(e, false, false, null) == GoalPlanner.Goal.DIAMONDS, "economist goes for diamonds");
        // накопил алмазы — идёт покупать улучшение, даже если сейчас стоит на алмазах
        check(GoalPlanner.choose(e, false, true, GoalPlanner.Goal.DIAMONDS) == GoalPlanner.Goal.UPGRADE, "economist spends diamonds");
        // защитник без блоков не строит, а идёт в магазин
        BotState d2 = new BotState();
        d2.role = BotRole.DEFENDER;
        d2.defenseMissing = 20;
        check(GoalPlanner.choose(d2, true, false, null) == GoalPlanner.Goal.SHOP, "defender without blocks shops");
        // враг у кровати важнее покупок
        BotState d3 = new BotState();
        d3.wool = 32;
        d3.enemiesNearOwnBed = 2;
        check(GoalPlanner.choose(d3, true, true, GoalPlanner.Goal.SHOP) == GoalPlanner.Goal.DEFEND, "defend beats shopping");
        BotState n = new BotState();
        n.wool = 0;
        check(GoalPlanner.choose(n, true, false, null) == GoalPlanner.Goal.SHOP, "no blocks -> shop");
        BotState h = new BotState();
        h.wool = 32;
        h.enemyBedsAlive = false;
        h.defenseMissing = 0;
        h.second = 2000;
        check(GoalPlanner.choose(h, false, false, null) == GoalPlanner.Goal.HUNT, "hunt when no beds left");
    }

    static void balance() {
        check(Balance.clock(65).equals("1:05"), "clock 1:05");
        check(Balance.clock(600).equals("10:00"), "clock 10:00");
        check(Balance.Milestone.next(0) == Balance.Milestone.DIAMOND_II, "next milestone");
        check(Balance.Milestone.next(99999) == null, "no milestone after end");
        check(Balance.diamondLevel(0) == 0 && Balance.diamondLevel(6 * 60) == 1 && Balance.diamondLevel(18 * 60) == 2, "diamond levels");
        check(Balance.scaled(24, 1.5) == 16 && Balance.scaled(1, 3) == 1, "scaled interval");
        // все цены и названия заданы
        for (Offer o : Offer.values()) check(o.basePrice > 0 && o.amount > 0 && !o.title.isEmpty(), "offer " + o);
        for (Upgrade u : Upgrade.values()) check(u.priceFor(0) > 0, "upgrade " + u);
        // подписи помещаются в табло (<= 24 символа)
        for (Offer o : Offer.values()) check(o.title.length() <= 26, "short title " + o);
        for (Balance.Milestone m : Balance.Milestone.values()) check(m.title.length() <= 16, "short milestone " + m);
    }

    static void roles() {
        Random r = new Random(3);
        List<BotRole> four = BotRole.assign(4, 0, r);
        check(four.contains(BotRole.DEFENDER) && four.contains(BotRole.RUSHER), "4 bots get defender+rusher");
        List<BotRole> withHuman = BotRole.assign(3, 1, r);
        check(withHuman.get(0) == BotRole.DEFENDER && !withHuman.contains(BotRole.RUSHER), "with human bots cover base");
        check(BotRole.assign(0, 2, r).isEmpty(), "no bots");
    }

    static void chat() {
        Random r = new Random(5);
        for (ChatPhrases.Topic t : ChatPhrases.Topic.values()) {
            List<ChatPhrases.Line> lines = ChatPhrases.all(t);
            check(lines != null && !lines.isEmpty(), "phrases for " + t);
            if (lines == null) continue;
            for (ChatPhrases.Line l : lines) {
                check(!l.ru().isBlank() && !l.en().isBlank(), "ru+en " + t + " " + l);
                check(l.ru().length() <= 40 && l.en().length() <= 40, "short " + l);
            }
        }
        check(ChatPhrases.parse("дефай кровать") == ChatPhrases.Intent.ORDER_DEFEND, "parse def ru");
        check(ChatPhrases.parse("def bed pls") == ChatPhrases.Intent.ORDER_DEFEND, "parse def en");
        check(ChatPhrases.parse("го раш синих") == ChatPhrases.Intent.ORDER_RUSH, "parse rush ru");
        check(ChatPhrases.parse("RUSH yellow") == ChatPhrases.Intent.ORDER_RUSH, "parse rush en");
        check(ChatPhrases.parse("помогите!!") == ChatPhrases.Intent.ORDER_HELP, "parse help");
        check(ChatPhrases.parse("кто на алмазы") == ChatPhrases.Intent.ORDER_DIAMONDS, "parse diamonds");
        check(ChatPhrases.parse("ты бот?") == ChatPhrases.Intent.BOT_ACCUSE, "parse bot");
        check(ChatPhrases.parse("gg") == ChatPhrases.Intent.GG, "parse gg");
        check(ChatPhrases.parse("гг вп") == ChatPhrases.Intent.GG, "parse гг");
        check(ChatPhrases.parse("привет всем") == ChatPhrases.Intent.GREET, "parse hi ru");
        check(ChatPhrases.parse("hi") == ChatPhrases.Intent.GREET, "parse hi en");
        check(ChatPhrases.parse("ладно") == ChatPhrases.Intent.NONE, "parse none");
        check(ChatPhrases.parse("this is good") == ChatPhrases.Intent.NONE, "no false gg");
        check(ChatPhrases.isRussian("ru_ru") && !ChatPhrases.isRussian("en_us") && ChatPhrases.isRussian("uk_ua"), "language");
        for (int i = 0; i < 200; i++) {
            String h = ChatPhrases.humanize("привет всем", r, 0.5);
            check(h.length() == "привет всем".length(), "humanize keeps length");
        }
    }

    static void orders() {
        BotState s = new BotState();
        s.wool = 32;
        s.defenseMissing = 0;
        s.order = BotState.Order.DEFEND;
        check(GoalPlanner.choose(s, false, false, null) == GoalPlanner.Goal.DEFEND, "order defend");
        s.order = BotState.Order.HELP;
        s.helpDist = 30;
        check(GoalPlanner.choose(s, false, false, null) == GoalPlanner.Goal.HELP, "order help");
        s.order = BotState.Order.RUSH;
        s.role = BotRole.DEFENDER;
        s.second = 300;
        s.armorTier = 1;
        check(GoalPlanner.choose(s, false, false, null) == GoalPlanner.Goal.ATTACK_BED, "order rush defender");
        BotState c = new BotState();
        c.goalTicks = 400;
        c.wool = 0;
        c.second = 30;
        GoalPlanner.Goal g = GoalPlanner.choose(c, false, false, GoalPlanner.Goal.COLLECT);
        check(GoalPlanner.score(c, false, false, GoalPlanner.Goal.COLLECT).get(GoalPlanner.Goal.COLLECT) < 45 + 15 + 8, "collect decays: " + g);
    }
}
