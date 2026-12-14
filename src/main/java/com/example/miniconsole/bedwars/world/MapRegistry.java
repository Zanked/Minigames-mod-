package com.example.miniconsole.bedwars.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Загружает все карты из датапаков: data/&lt;ns&gt;/bedwars/maps/*.json. Новая карта = новый json + nbt. */
public final class MapRegistry extends SimplePreparableReloadListener<Map<ResourceLocation, ArenaMap>> {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String FOLDER = "bedwars/maps";
    private static volatile Map<ResourceLocation, ArenaMap> maps = Map.of();

    public static List<ArenaMap> all() {
        return new ArrayList<>(maps.values());
    }

    public static ArenaMap get(ResourceLocation id) {
        return maps.get(id);
    }

    @Override
    protected Map<ResourceLocation, ArenaMap> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, ArenaMap> out = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Resource> e : manager.listResources(FOLDER, p -> p.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation file = e.getKey();
            String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path);
            try (Reader r = e.getValue().openAsReader()) {
                JsonElement json = JsonParser.parseReader(r);
                out.put(id, ArenaMap.parse(id, json.getAsJsonObject()));
            } catch (Exception ex) {
                LOG.error("BedWars: cannot load map {}: {}", id, ex.toString());
            }
        }
        return out;
    }

    @Override
    protected void apply(Map<ResourceLocation, ArenaMap> prepared, ResourceManager manager, ProfilerFiller profiler) {
        maps = Collections.unmodifiableMap(prepared);
        LOG.info("BedWars: loaded {} map(s)", prepared.size());
    }
}
