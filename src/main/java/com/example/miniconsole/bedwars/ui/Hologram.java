package com.example.miniconsole.bedwars.ui;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/**
 * Парящий текст над генераторами и магазинами — ванильный text_display, без своих моделей.
 * Создаётся и обновляется так же, как это делают команды /summon и /data merge.
 */
public final class Hologram {
    private final ServerLevel level;
    private Entity entity;
    private String last = "";

    public Hologram(ServerLevel level, Vec3 pos, String text) {
        this.level = level;
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:text_display");
        ListTag p = new ListTag();
        p.add(DoubleTag.valueOf(pos.x));
        p.add(DoubleTag.valueOf(pos.y));
        p.add(DoubleTag.valueOf(pos.z));
        tag.put("Pos", p);
        tag.putString("billboard", "center");
        tag.putInt("background", 0x40000000);
        tag.putBoolean("shadow", true);
        tag.putString("text", json(text));
        entity = EntityType.loadEntityRecursive(tag, level, e -> e);
        if (entity != null) {
            entity.setNoGravity(true);
            level.addFreshEntity(entity);
        }
        last = text;
    }

    private String json(String text) {
        return Component.Serializer.toJson(Component.literal(text), level.registryAccess());
    }

    /** Меняет текст, только если он правда изменился (без лишнего трафика). */
    public void set(String text) {
        if (entity == null || entity.isRemoved() || text.equals(last)) return;
        CompoundTag tag = entity.saveWithoutId(new CompoundTag());
        tag.putString("text", json(text));
        entity.load(tag);
        last = text;
    }

    public void remove() {
        if (entity != null) entity.discard();
        entity = null;
    }
}
