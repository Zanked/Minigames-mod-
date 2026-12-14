package com.example.miniconsole.bedwars.match;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Сохраняет всё о игроке ДО телепорта на арену: инвентарь, позицию, измерение, режим, опыт, здоровье, еду, эффекты.
 * Хранится в мире и сразу пишется на диск, поэтому вещи не пропадут даже при вылете сервера.
 */
public final class SnapshotStore extends SavedData {
    private static final String NAME = "miniconsole_bedwars_snapshots";
    private final Map<UUID, CompoundTag> snapshots = new HashMap<>();

    public static SnapshotStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SnapshotStore::new, SnapshotStore::load, null), NAME);
    }

    private static SnapshotStore load(CompoundTag tag, HolderLookup.Provider registries) {
        SnapshotStore s = new SnapshotStore();
        CompoundTag all = tag.getCompound("players");
        for (String key : all.getAllKeys()) {
            try {
                s.snapshots.put(UUID.fromString(key), all.getCompound(key));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        snapshots.forEach((id, t) -> all.put(id.toString(), t));
        tag.put("players", all);
        return tag;
    }

    public boolean has(UUID id) {
        return snapshots.containsKey(id);
    }

    /** Снимок игрока. Если снимок уже есть (игрок не вернулся с прошлого матча) — старый не перезаписываем. */
    public void capture(ServerPlayer p) {
        if (snapshots.containsKey(p.getUUID())) return;
        CompoundTag t = new CompoundTag();
        t.put("inv", p.getInventory().save(new ListTag()));
        t.putString("dim", p.level().dimension().location().toString());
        t.putDouble("x", p.getX());
        t.putDouble("y", p.getY());
        t.putDouble("z", p.getZ());
        t.putFloat("yaw", p.getYRot());
        t.putFloat("pitch", p.getXRot());
        t.putInt("mode", p.gameMode.getGameModeForPlayer().getId());
        t.putInt("xpLevel", p.experienceLevel);
        t.putFloat("xpProgress", p.experienceProgress);
        t.putInt("xpTotal", p.totalExperience);
        t.putFloat("health", p.getHealth());
        t.putInt("food", p.getFoodData().getFoodLevel());
        t.putFloat("saturation", p.getFoodData().getSaturationLevel());
        ListTag effects = new ListTag();
        for (MobEffectInstance e : p.getActiveEffects()) effects.add(e.save());
        t.put("effects", effects);
        snapshots.put(p.getUUID(), t);
        setDirty();
        p.server.overworld().getDataStorage().save(); // сразу на диск
    }

    /** Возвращает игрока как было. true — если снимок был. */
    public boolean restore(ServerPlayer p) {
        CompoundTag t = snapshots.remove(p.getUUID());
        if (t == null) return false;
        setDirty();
        MinecraftServer server = p.server;
        ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("dim")));
        ServerLevel level = server.getLevel(dimKey);
        if (level == null) level = server.overworld();

        p.removeAllEffects();
        p.getInventory().clearContent();
        p.getInventory().load(t.getList("inv", Tag.TAG_COMPOUND));
        p.setGameMode(GameType.byId(t.getInt("mode")));
        p.teleportTo(level, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), t.getFloat("yaw"), t.getFloat("pitch"));
        p.experienceLevel = t.getInt("xpLevel");
        p.experienceProgress = t.getFloat("xpProgress");
        p.totalExperience = t.getInt("xpTotal");
        p.setExperienceLevels(p.experienceLevel); // отправит клиенту
        p.setHealth(Math.max(1f, t.getFloat("health")));
        p.getFoodData().setFoodLevel(t.getInt("food"));
        p.getFoodData().setSaturation(t.getFloat("saturation"));
        ListTag effects = t.getList("effects", Tag.TAG_COMPOUND);
        for (int i = 0; i < effects.size(); i++) {
            MobEffectInstance e = MobEffectInstance.load(effects.getCompound(i));
            if (e != null) p.addEffect(e);
        }
        p.fallDistance = 0;
        p.clearFire();
        p.inventoryMenu.broadcastChanges();
        return true;
    }
}
