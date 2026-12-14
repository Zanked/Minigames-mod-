package com.example.miniconsole.bedwars.world;

import com.example.miniconsole.bedwars.TeamColor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Разметка карты из {@code data/<ns>/bedwars/maps/<id>.json}.
 * Все координаты — относительно угла структуры {@code data/<ns>/structure/<id>.nbt}.
 */
public final class ArenaMap {
    public record TeamSpot(Vec3 spawn, float yaw, BlockPos bedFoot, BlockPos bedHead,
                           Vec3 generator, Vec3 itemShop, Vec3 upgradeShop) {}

    public final ResourceLocation id;
    public final String name;
    public final int sizeX, sizeY, sizeZ;
    public final Map<TeamColor, TeamSpot> teams = new EnumMap<>(TeamColor.class);
    public final List<Vec3> diamondGens = new ArrayList<>();
    public final List<Vec3> emeraldGens = new ArrayList<>();
    /** Высота поверхности островов (y блока пола) относительно структуры. */
    public final int surfaceY;

    private ArenaMap(ResourceLocation id, JsonObject j) {
        this.id = id;
        this.name = j.has("name") ? j.get("name").getAsString() : id.getPath();
        JsonArray size = j.getAsJsonArray("size");
        sizeX = size.get(0).getAsInt();
        sizeY = size.get(1).getAsInt();
        sizeZ = size.get(2).getAsInt();
        JsonObject t = j.getAsJsonObject("teams");
        int surface = Integer.MIN_VALUE;
        for (TeamColor c : TeamColor.values()) {
            if (!t.has(c.id)) continue;
            JsonObject o = t.getAsJsonObject(c.id);
            JsonArray sp = o.getAsJsonArray("spawn");
            JsonArray bed = o.getAsJsonArray("bed");
            Vec3 spawn = vec(sp);
            teams.put(c, new TeamSpot(spawn, sp.size() > 3 ? sp.get(3).getAsFloat() : 0f,
                    pos(bed.get(0).getAsJsonArray()), pos(bed.get(1).getAsJsonArray()),
                    vec(o.getAsJsonArray("generator")), vec(o.getAsJsonArray("item_shop")),
                    vec(o.getAsJsonArray("upgrade_shop"))));
            surface = Math.max(surface, (int) Math.floor(spawn.y) - 1);
        }
        for (JsonElement e : j.getAsJsonArray("diamond_generators")) diamondGens.add(vec(e.getAsJsonArray()));
        for (JsonElement e : j.getAsJsonArray("emerald_generators")) emeraldGens.add(vec(e.getAsJsonArray()));
        surfaceY = surface == Integer.MIN_VALUE ? sizeY / 2 : surface;
    }

    public static ArenaMap parse(ResourceLocation id, JsonObject json) {
        ArenaMap m = new ArenaMap(id, json);
        if (m.teams.size() < 2) throw new IllegalArgumentException("map " + id + " needs at least 2 teams");
        return m;
    }

    /** Структура .nbt лежит под тем же id. */
    public ResourceLocation structure() {
        return id;
    }

    private static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private static BlockPos pos(JsonArray a) {
        return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }
}
