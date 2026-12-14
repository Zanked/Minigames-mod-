package com.example.miniconsole.bedwars.match;

import com.example.miniconsole.bedwars.TeamColor;
import com.example.miniconsole.bedwars.core.Upgrade;
import com.example.miniconsole.bedwars.world.ArenaMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Команда в матче: кровать, улучшения, генератор базы, участники. Координаты уже мировые. */
public final class MatchTeam {
    public final TeamColor color;
    public final Vec3 spawn;
    public final float yaw;
    public final BlockPos bedFoot, bedHead;
    public final Vec3 generator, itemShop, upgradeShop;
    public final List<Participant> members = new ArrayList<>();

    public boolean bedAlive = true;
    public BlockPos chestPos;                 // сундук команды у спавна
    public boolean eliminated;
    /** Что команда знает о врагах: последняя замеченная позиция и момент (тик мира). Боты делятся увиденным. */
    public final Map<java.util.UUID, Sighting> sightings = new java.util.HashMap<>();
    /** Совместная атака: цель и до какого тика действует план. */
    public MatchTeam rushTarget;
    public long rushUntil;
    public long bedThreatTick = -100000;

    public record Sighting(double x, double y, double z, long tick) {
        public net.minecraft.world.phys.Vec3 pos() {
            return new net.minecraft.world.phys.Vec3(x, y, z);
        }
    }
    public final Map<Upgrade, Integer> upgrades = new EnumMap<>(Upgrade.class);

    // генератор базы (счётчики тиков)
    int ironTimer, goldTimer, emeraldTimer;
    int trapCooldown;

    MatchTeam(TeamColor color, ArenaMap.TeamSpot s, java.util.function.Function<Vec3, Vec3> w,
              java.util.function.Function<BlockPos, BlockPos> wp) {
        this.color = color;
        this.spawn = w.apply(s.spawn());
        this.yaw = s.yaw();
        this.bedFoot = wp.apply(s.bedFoot());
        this.bedHead = wp.apply(s.bedHead());
        this.generator = w.apply(s.generator());
        this.itemShop = w.apply(s.itemShop());
        this.upgradeShop = w.apply(s.upgradeShop());
        for (Upgrade u : Upgrade.values()) upgrades.put(u, 0);
    }

    public int level(Upgrade u) {
        return upgrades.getOrDefault(u, 0);
    }

    public boolean isBed(BlockPos pos) {
        return pos.equals(bedFoot) || pos.equals(bedHead);
    }

    public Vec3 bedCenter() {
        return new Vec3((bedFoot.getX() + bedHead.getX()) / 2.0 + 0.5, bedFoot.getY() + 0.3, (bedFoot.getZ() + bedHead.getZ()) / 2.0 + 0.5);
    }

    public int aliveCount() {
        int n = 0;
        for (Participant p : members) if (!p.eliminated && !p.offline) n++;
        return n;
    }

    /** Есть ли кто-то, кто ещё может играть (жив, ждёт возрождения или вышел, но кровать цела). */
    public boolean hasHope() {
        for (Participant p : members) {
            if (p.eliminated) continue;
            if (!p.offline) return true;
            if (bedAlive) return true;
        }
        return false;
    }
}
