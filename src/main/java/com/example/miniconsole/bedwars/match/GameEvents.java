package com.example.miniconsole.bedwars.match;

import com.example.miniconsole.bedwars.core.Balance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Случайные события матча. Всё на ванильных механиках: эффекты, огненные шары, сундук с обычным лутом.
 * Первое — на 4-й минуте, дальше раз в 4–6 минут. До Dragon Rush.
 */
public final class GameEvents {
    public record Active(String title, int secondsLeft, int total) {}

    private enum Kind {
        GOLD_RUSH("§6§lЗОЛОТАЯ ЛИХОРАДКА", "§eЗолото на базах втрое быстрее!", 60),
        LOW_GRAVITY("§b§lЛУННАЯ ГРАВИТАЦИЯ", "§7Прыжки выше, падение медленнее", 30),
        TREASURE("§d§lСУНДУК С СОКРОВИЩАМИ", "§7Появился на одном из островов!", 0),
        METEORS("§c§lМЕТЕОРИТНЫЙ ДОЖДЬ", "§7Берегите мосты!", 20),
        DIAMOND_RAIN("§b§lАЛМАЗНЫЙ ДОЖДЬ", "§7На генераторах появились алмазы", 0);

        final String title, subtitle;
        final int seconds;

        Kind(String title, String subtitle, int seconds) {
            this.title = title;
            this.subtitle = subtitle;
            this.seconds = seconds;
        }
    }

    private final Match m;
    private int nextSecond = Balance.FIRST_EVENT_SECOND;
    private Kind active;
    private int activeLeftTicks;
    private Kind last;

    GameEvents(Match m) {
        this.m = m;
    }

    public double goldMultiplier() {
        return active == Kind.GOLD_RUSH ? 3.0 : 1.0;
    }

    public Active active() {
        return active == null || active.seconds == 0 ? null
                : new Active(active.title, (activeLeftTicks + 19) / 20, active.seconds);
    }

    void tick() {
        if (active != null) {
            activeLeftTicks--;
            if (active == Kind.METEORS && activeLeftTicks % 8 == 0) meteor();
            if (activeLeftTicks <= 0) {
                m.broadcast("§7Событие закончилось.");
                active = null;
            }
        }
        if (m.ticks() % 20 != 0) return;
        int s = m.second();
        if (s < nextSecond || s >= Balance.Milestone.DRAGON_RUSH.second || active != null) return;
        nextSecond = s + Balance.EVENT_GAP_MIN + m.rng.nextInt(Balance.EVENT_GAP_MAX - Balance.EVENT_GAP_MIN + 1);
        Kind k;
        do {
            k = Kind.values()[m.rng.nextInt(Kind.values().length)];
        } while (k == last);
        start(k);
    }

    /** Для команды /bw event (проверка). */
    public void forceRandom() {
        start(Kind.values()[m.rng.nextInt(Kind.values().length)]);
    }

    private void start(Kind k) {
        last = k;
        m.titleAll(k.title, k.subtitle, 10, 50, 15);
        m.soundAll(SoundEvents.ENDER_DRAGON_FLAP, 0.8f, 1.2f);
        m.broadcast(k.title + " §r§7— " + k.subtitle);
        switch (k) {
            case LOW_GRAVITY -> {
                for (Participant p : m.all()) {
                    LivingEntity body = m.body(p);
                    if (body == null) continue;
                    body.addEffect(new MobEffectInstance(MobEffects.JUMP, k.seconds * 20, 1));
                    body.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, k.seconds * 20, 0));
                }
            }
            case TREASURE -> treasure();
            case DIAMOND_RAIN -> {
                for (Vec3 v : m.map.diamondGens) {
                    Vec3 w = com.example.miniconsole.bedwars.world.ArenaWorld.world(m.map, v);
                    for (int i = 0; i < 2; i++) m.spawnResource(w, Items.DIAMOND, 8);
                }
                for (Vec3 v : m.map.emeraldGens) {
                    m.spawnResource(com.example.miniconsole.bedwars.world.ArenaWorld.world(m.map, v), Items.EMERALD, 4);
                }
            }
            default -> {
            }
        }
        if (k.seconds > 0) {
            active = k;
            activeLeftTicks = k.seconds * 20;
        }
    }

    private void treasure() {
        List<Vec3> spots = new ArrayList<>();
        for (Vec3 v : m.map.diamondGens) spots.add(com.example.miniconsole.bedwars.world.ArenaWorld.world(m.map, v));
        for (Vec3 v : m.map.emeraldGens) spots.add(com.example.miniconsole.bedwars.world.ArenaWorld.world(m.map, v));
        if (spots.isEmpty()) return;
        Vec3 g = spots.get(m.rng.nextInt(spots.size()));
        // ставим рядом с генератором, на свободное место у края защищённой зоны
        BlockPos pos = null;
        int[][] offsets = {{3, 0}, {-3, 0}, {0, 3}, {0, -3}, {3, 3}, {-3, -3}};
        for (int[] o : offsets) {
            BlockPos p = BlockPos.containing(g.x + o[0], g.y, g.z + o[1]);
            if (m.level.getBlockState(p).isAir() && !m.level.getBlockState(p.below()).isAir()) {
                pos = p;
                break;
            }
        }
        if (pos == null) return;
        m.level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        m.placed.add(pos.asLong());
        BlockEntity be = m.level.getBlockEntity(pos);
        if (be instanceof ChestBlockEntity chest) {
            ItemStack[] loot = {
                    new ItemStack(Items.GOLDEN_APPLE, 2), new ItemStack(Items.ENDER_PEARL),
                    new ItemStack(Items.TNT, 2), new ItemStack(Items.DIAMOND, 3 + m.rng.nextInt(3)),
                    new ItemStack(Items.EMERALD, 1 + m.rng.nextInt(2)), new ItemStack(Items.FIRE_CHARGE, 2),
                    new ItemStack(Items.ARROW, 8), new ItemStack(Items.GOLD_INGOT, 6)};
            int slot = 0;
            for (ItemStack s : loot) {
                if (m.rng.nextFloat() < 0.75f) chest.setItem((slot++ * 3 + m.rng.nextInt(3)) % 27, s);
            }
            if (slot == 0) chest.setItem(13, new ItemStack(Items.DIAMOND, 4));
        }
        String where = describe(pos);
        m.broadcast("§dСундук появился §f" + where);
        for (ServerPlayer sp : m.onlinePlayers()) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                    SoundEvents.NOTE_BLOCK_CHIME, net.minecraft.sounds.SoundSource.MASTER,
                    pos.getX(), pos.getY(), pos.getZ(), 1f, 1.2f, m.rng.nextLong()));
        }
    }

    private static String describe(BlockPos p) {
        if (Math.abs(p.getX()) < 12 && Math.abs(p.getZ()) < 12) return "в центре карты";
        String ns = p.getZ() < -6 ? "север" : p.getZ() > 6 ? "юг" : "";
        String ew = p.getX() > 6 ? "восток" : p.getX() < -6 ? "запад" : "";
        String dir = ns.isEmpty() ? ew : ew.isEmpty() ? ns : ns + "о-" + ew;
        return "на алмазном острове (" + dir + ")";
    }

    /** Метеорит: огненный шар с неба на случайную точку, но не на базы. */
    private void meteor() {
        for (int tries = 0; tries < 6; tries++) {
            double x = (m.rng.nextDouble() - 0.5) * 110, z = (m.rng.nextDouble() - 0.5) * 110;
            boolean nearBase = false;
            for (MatchTeam t : m.teams.values()) {
                if (Math.hypot(t.spawn.x - x, t.spawn.z - z) < 14) nearBase = true;
            }
            if (nearBase) continue;
            Vec3 dir = new Vec3((m.rng.nextDouble() - 0.5) * 0.2, -1, (m.rng.nextDouble() - 0.5) * 0.2);
            LargeFireball f = net.minecraft.world.entity.EntityType.FIREBALL.create(m.level);
            if (f == null) return;
            f.setPos(x, m.surfaceY + 35, z);
            f.setDeltaMovement(dir.scale(0.9));
            f.addTag("bw_meteor");
            m.level.addFreshEntity(f);
            return;
        }
    }
}
