package com.example.miniconsole.murder;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Карта Murder Mystery: data/&lt;ns&gt;/murder/maps/&lt;id&gt;.json + структура data/&lt;ns&gt;/structure/&lt;id&gt;.nbt.
 * Координаты — относительно угла структуры. Новая карта (Cruise Ship, City, Temple) = новый json + nbt.
 */
public final class MurderMap {
    public record Gate(String name, List<BlockPos> blocks) {}

    public record Secret(String name, BlockPos lever, List<BlockPos> blocks, String block) {}

    /** Ловушка: кнопка на стене; всех в области накрывает эффект (dark — темнота, slow — липкий пол, glow — тревога). */
    public record Trap(String name, String kind, BlockPos button, BlockPos min, BlockPos max) {
        public boolean contains(BlockPos local) {
            return local.getX() >= min.getX() && local.getX() <= max.getX() && local.getY() >= min.getY() && local.getY() <= max.getY()
                    && local.getZ() >= min.getZ() && local.getZ() <= max.getZ();
        }
    }

    public final ResourceLocation id;
    public final String name;
    public final int sizeX, sizeY, sizeZ;
    public final List<Vec3> spawns = new ArrayList<>(), gold = new ArrayList<>(), hide = new ArrayList<>(), waypoints = new ArrayList<>();
    public final List<Gate> gates = new ArrayList<>();
    public final List<Secret> secrets = new ArrayList<>();
    public final List<Trap> traps = new ArrayList<>();

    private MurderMap(ResourceLocation id, JsonObject j) {
        this.id = id;
        name = j.has("name") ? j.get("name").getAsString() : id.getPath();
        JsonArray size = j.getAsJsonArray("size");
        sizeX = size.get(0).getAsInt();
        sizeY = size.get(1).getAsInt();
        sizeZ = size.get(2).getAsInt();
        vecs(j, "spawns", spawns);
        vecs(j, "gold", gold);
        vecs(j, "hide", hide);
        vecs(j, "waypoints", waypoints);
        if (j.has("gates")) for (JsonElement e : j.getAsJsonArray("gates")) {
            JsonObject o = e.getAsJsonObject();
            gates.add(new Gate(o.get("name").getAsString(), positions(o.getAsJsonArray("blocks"))));
        }
        if (j.has("traps")) for (JsonElement e : j.getAsJsonArray("traps")) {
            JsonObject o = e.getAsJsonObject();
            traps.add(new Trap(o.get("name").getAsString(), o.get("kind").getAsString(), pos(o.getAsJsonArray("button")),
                    pos(o.getAsJsonArray("min")), pos(o.getAsJsonArray("max"))));
        }
        if (j.has("secrets")) for (JsonElement e : j.getAsJsonArray("secrets")) {
            JsonObject o = e.getAsJsonObject();
            secrets.add(new Secret(o.get("name").getAsString(), pos(o.getAsJsonArray("lever")),
                    positions(o.getAsJsonArray("blocks")), o.has("block") ? o.get("block").getAsString() : "bookshelf"));
        }
        if (spawns.size() < 2 || waypoints.isEmpty()) throw new IllegalArgumentException("map " + id + " needs spawns and waypoints");
    }

    private static void vecs(JsonObject j, String key, List<Vec3> out) {
        if (!j.has(key)) return;
        for (JsonElement e : j.getAsJsonArray(key)) {
            JsonArray a = e.getAsJsonArray();
            out.add(new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()));
        }
    }

    private static List<BlockPos> positions(JsonArray arr) {
        List<BlockPos> out = new ArrayList<>();
        for (JsonElement e : arr) out.add(pos(e.getAsJsonArray()));
        return out;
    }

    private static BlockPos pos(JsonArray a) {
        return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
    }

    // ------------------------------------------------------------ реестр карт

    public static final class Registry extends SimplePreparableReloadListener<Map<ResourceLocation, MurderMap>> {
        private static final Logger LOG = LogUtils.getLogger();
        private static final String FOLDER = "murder/maps";
        private static volatile Map<ResourceLocation, MurderMap> maps = Map.of();

        public static List<MurderMap> all() {
            return new ArrayList<>(maps.values());
        }

        @Override
        protected Map<ResourceLocation, MurderMap> prepare(ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, MurderMap> out = new LinkedHashMap<>();
            for (Map.Entry<ResourceLocation, Resource> e : manager.listResources(FOLDER, p -> p.getPath().endsWith(".json")).entrySet()) {
                ResourceLocation file = e.getKey();
                String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - 5);
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path);
                try (Reader r = e.getValue().openAsReader()) {
                    out.put(id, new MurderMap(id, JsonParser.parseReader(r).getAsJsonObject()));
                } catch (Exception ex) {
                    LOG.error("Murder: cannot load map {}: {}", id, ex.toString());
                }
            }
            return out;
        }

        @Override
        protected void apply(Map<ResourceLocation, MurderMap> prepared, ResourceManager manager, ProfilerFiller profiler) {
            maps = Collections.unmodifiableMap(prepared);
            LOG.info("Murder: loaded {} map(s)", prepared.size());
        }
    }
}
