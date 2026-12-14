package com.example.miniconsole.bedwars.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/** Парящий текст над генераторами и сундуками — ванильный text_display, без своих моделей. */
public final class Hologram {
    private Display.TextDisplay entity;
    private String last;

    public Hologram(ServerLevel level, Vec3 pos, String text) {
        entity = EntityType.TEXT_DISPLAY.create(level);
        if (entity == null) return;
        entity.moveTo(pos.x, pos.y, pos.z, 0, 0);
        entity.setNoGravity(true);
        entity.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        entity.setText(Component.literal(text));
        last = text;
        level.addFreshEntity(entity);
    }

    /** Меняет текст, только если он правда изменился. */
    public void set(String text) {
        if (entity == null || entity.isRemoved() || text.equals(last)) return;
        entity.setText(Component.literal(text));
        last = text;
    }

    public void remove() {
        if (entity != null) entity.discard();
        entity = null;
    }
}
