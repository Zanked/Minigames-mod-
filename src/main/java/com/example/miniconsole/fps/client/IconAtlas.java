package com.example.miniconsole.fps.client;

import com.example.miniconsole.fps.app.Platform;
import com.example.miniconsole.fps.core.anim.AnimalModel;
import com.example.miniconsole.fps.core.anim.GunModels;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.world.World;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Иконки из настоящих 3D-моделей: оружие (вид сбоку, для ленты убийств, магазина и слотов), портреты зверьков
 * (табло и таблица счёта), 3D-превью в коллекции и радар карты (рисуется на CPU в фоне).
 */
public final class IconAtlas implements Platform.Icons, AutoCloseable {
    private static final int SIZE = 2048, WC = 256, WH = 112, PC = 128;
    private TextureTarget atlas;
    private final Map<Long, float[]> cells = new HashMap<>();
    private final ArrayDeque<Object[]> queue = new ArrayDeque<>();
    private int nextWeapon, nextPortrait;
    private final GpuMesh mesh = new GpuMesh(true);
    private final Mesh tmp = new Mesh();
    private final Matrix4f view = new Matrix4f(), proj = new Matrix4f();
    private final MapData map;
    private DynamicTexture radar;
    private volatile int[] radarPixels;
    private int radarW, radarH;
    private float radarX0, radarZ0, radarSize;
    private final TextureTarget[] previews = new TextureTarget[2];
    private final Player dummy = new Player(15, "", true, com.example.miniconsole.fps.core.game.Team.Squad.BLUE);

    public IconAtlas(MapData map) {
        this.map = map;
        Thread t = new Thread(this::buildRadar, "FluffyStrike-radar");
        t.setDaemon(true);
        t.start();
    }

    private void ensureAtlas() {
        if (atlas != null) return;
        atlas = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
        atlas.setFilterMode(9729);
        atlas.setClearColor(0, 0, 0, 0);
        atlas.clear(Minecraft.ON_OSX);
    }

    // ---------------------------------------------------------------- оружие и портреты

    @Override
    public float[] weapon(Weapon w, int skin) {
        if (w == null || w == Weapon.KEVLAR || w == Weapon.HELMET || w == Weapon.DEFUSER) return null;
        long key = ((long) w.ordinal() << 8) | skin;
        float[] c = cells.get(key);
        if (c == null) {
            int idx = nextWeapon++;
            int cols = SIZE / WC;
            int gx = (idx % cols) * WC, gy = (idx / cols) * WH;
            if (gy + WH > SIZE - 4 * PC) return null;
            c = new float[]{0, gx / (float) SIZE, (gy + WH) / (float) SIZE, (gx + WC) / (float) SIZE, gy / (float) SIZE, WC / (float) WH};
            cells.put(key, c);
            queue.add(new Object[]{w, skin, gx, gy});
        }
        c[0] = atlas == null ? 0 : atlas.getColorTextureId();
        return c;
    }

    @Override
    public float[] portrait(Player p) {
        long key = (1L << 40) | ((long) p.species.ordinal() << 24) | ((long) p.furVariant << 16) | ((long) p.squad.ordinal() << 8) | p.accessory;
        float[] c = cells.get(key);
        if (c == null) {
            int idx = nextPortrait++;
            int cols = SIZE / PC;
            int gx = (idx % cols) * PC, gy = SIZE - 4 * PC + (idx / cols) * PC;
            if (gy + PC > SIZE) return null;
            // портрет чуть уже ячейки (34×38 на экране)
            float inset = PC * 0.06f;
            c = new float[]{0, (gx + inset) / SIZE, (gy + PC) / (float) SIZE, (gx + PC - inset) / SIZE, gy / (float) SIZE, 1f};
            cells.put(key, c);
            queue.add(new Object[]{p.species, p.furVariant, p.squad, p.accessory, gx, gy});
        }
        c[0] = atlas == null ? 0 : atlas.getColorTextureId();
        return c;
    }

    /** Отрисовать ожидающие иконки (вызывать до интерфейса, вне основного прохода). */
    public void flush() {
        if (queue.isEmpty() || FpsShaders.world == null) return;
        ensureAtlas();
        int budget = 6;
        while (budget-- > 0 && !queue.isEmpty()) {
            Object[] q = queue.poll();
            if (q[0] instanceof Weapon w) renderWeapon(w, (Integer) q[1], (Integer) q[2], (Integer) q[3]);
            else renderPortrait(q);
        }
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    private void setupShader(ShaderInstance ws, float camX, float camY, float camZ) {
        ws.safeGetUniform("SunDir").set(-0.35f, 0.8f, 0.48f);
        ws.safeGetUniform("CamPos").set(camX, camY, camZ);
        ws.safeGetUniform("FpsTime").set(0f);
        ws.safeGetUniform("FogColor2").set(0.9f, 0.85f, 0.78f);
        ws.safeGetUniform("FogRange").set(1000f, 2000f);
        ws.safeGetUniform("ShadowOn").set(0f);
        ws.safeGetUniform("Tint").set(1f, 1f, 1f, 1f);
        ws.safeGetUniform("Emissive").set(0.12f);
        ws.safeGetUniform("ModelOffset").set(0f, 0f, 0f);
    }

    private void beginCell(TextureTarget target, int x, int y, int w, int h) {
        target.bindWrite(false);
        RenderSystem.viewport(x, y, w, h);
        RenderSystem.enableScissor(x, y, w, h);
        RenderSystem.clearColor(0, 0, 0, 0);
        RenderSystem.clearDepth(1.0);
        RenderSystem.clear(16384 | 256, Minecraft.ON_OSX);
        RenderSystem.disableScissor();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private void renderWeapon(Weapon w, int skin, int gx, int gy) {
        Mesh m = GunModels.get(w, skin);
        float[] b = bounds(m);
        tmp.reset();
        tmp.append(m);
        mesh.uploadDynamic(tmp);
        float cx = (b[0] + b[3]) / 2, cy = (b[1] + b[4]) / 2, cz = (b[2] + b[5]) / 2;
        float len = Math.max(b[5] - b[2], 0.05f), hgt = Math.max(b[4] - b[1], 0.03f);
        float halfW = Math.max(len * 0.56f, hgt * 0.56f * WC / WH), halfH = halfW * WH / WC;
        // камера сбоку (+x), ствол смотрит вправо
        view.identity().lookAt(cx + 5, cy + 0.6f, cz, cx, cy, cz, 0, 1, 0);
        proj.setOrtho(-halfW, halfW, -halfH, halfH, 0.1f, 20f);
        beginCell(atlas, gx, gy, WC, WH);
        setupShader(FpsShaders.world, cx + 5, cy, cz);
        mesh.draw(view, proj, FpsShaders.world);
    }

    private void renderPortrait(Object[] q) {
        dummy.species = (com.example.miniconsole.fps.core.anim.Species) q[0];
        dummy.furVariant = (Integer) q[1];
        dummy.squad = (com.example.miniconsole.fps.core.game.Team.Squad) q[2];
        dummy.accessory = (Integer) q[3];
        dummy.alive = true;
        dummy.x = dummy.y = dummy.z = 0;
        dummy.yaw = (float) Math.PI - 0.35f;
        dummy.pitch = 0;
        dummy.onGround = true;
        dummy.armor = 0;
        dummy.helmet = false;
        dummy.stripAll();
        int gx = (Integer) q[4], gy = (Integer) q[5];
        tmp.reset();
        AnimalModel.draw(tmp, dummy, 0.3f, 0);
        mesh.uploadDynamic(tmp);
        view.identity().lookAt(0.35f, 1.55f, 1.6f, 0, 1.38f, 0, 0, 1, 0);
        proj.setPerspective((float) Math.toRadians(22), 1f, 0.1f, 20f);
        beginCell(atlas, gx, gy, PC, PC);
        setupShader(FpsShaders.world, 0.35f, 1.55f, 1.6f);
        mesh.draw(view, proj, FpsShaders.world);
    }

    private static float[] bounds(Mesh m) {
        float[] b = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
        for (int i = 0; i < m.count; i++) {
            int o = i * Mesh.STRIDE;
            for (int k = 0; k < 3; k++) {
                b[k] = Math.min(b[k], m.v[o + k]);
                b[k + 3] = Math.max(b[k + 3], m.v[o + k]);
            }
        }
        return b;
    }

    // ---------------------------------------------------------------- превью

    @Override
    public float[] preview(int slot, Player player, Weapon weapon, int skin, float spin, int pxW, int pxH) {
        if (FpsShaders.world == null || slot < 0 || slot >= previews.length || pxW < 8 || pxH < 8) return null;
        TextureTarget t = previews[slot];
        if (t == null || t.width != pxW || t.height != pxH) {
            if (t != null) t.destroyBuffers();
            t = previews[slot] = new TextureTarget(pxW, pxH, true, Minecraft.ON_OSX);
            t.setFilterMode(9729);
        }
        tmp.reset();
        float aspect = pxW / (float) pxH;
        if (weapon != null) {
            Mesh m = GunModels.get(weapon, skin);
            float[] b = bounds(m);
            float cz = (b[2] + b[5]) / 2, cy = (b[1] + b[4]) / 2;
            float len = Math.max(b[5] - b[2], 0.1f);
            tmp.identity().rotY(spin).rotX(0.12f).translate(0, -cy, -cz);
            tmp.appendXf(m);
            float dist = len * 1.55f / Math.min(1f, aspect) + 0.2f;
            view.identity().lookAt(0, len * 0.18f, dist, 0, 0, 0, 0, 1, 0);
            proj.setPerspective((float) Math.toRadians(36), aspect, 0.05f, 30f);
        } else if (player != null) {
            float oy = player.yaw;
            player.yaw = spin;
            AnimalModel.draw(tmp, player, spin, 0);
            player.yaw = oy;
            view.identity().lookAt(player.x, player.y + 1.0f, player.z + 3.6f, player.x, player.y + 0.9f, player.z, 0, 1, 0);
            proj.setPerspective((float) Math.toRadians(30), aspect, 0.1f, 30f);
        } else return null;
        mesh.uploadDynamic(tmp);
        beginCell(t, 0, 0, pxW, pxH);
        setupShader(FpsShaders.world, 0, 0.5f, 3);
        mesh.draw(view, proj, FpsShaders.world);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        return new float[]{t.getColorTextureId(), 0, 1, 1, 0};
    }

    // ---------------------------------------------------------------- радар

    private void buildRadar() {
        try {
            World w = map.world;
            float x0 = -4, z0 = -4, size = Math.max(map.gw, map.gd) + 8;
            int res = 4; // пикселей на метр
            int n = Math.round(size * res);
            int[] px = new int[n * n];
            float[] hgt = new float[n * n];
            World.Hit hit = new World.Hit();
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    float x = x0 + (i + 0.5f) / res, z = z0 + (j + 0.5f) / res;
                    float h = -10;
                    if (w.raycast(x, 40, z, 0, -1, 0, 60, hit, false)) h = 40 - hit.t;
                    hgt[j * n + i] = h;
                }
            }
            // классы пикселей: 0 — пусто, 1 — пол, 2 — препятствие (ящики, стены), 3 — здание
            byte[] cls = new byte[n * n];
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    float x = x0 + (i + 0.5f) / res, z = z0 + (j + 0.5f) / res;
                    float h = hgt[j * n + i];
                    int gxI = (int) Math.floor(x), gzI = (int) Math.floor(z);
                    float floor = gxI >= 0 && gzI >= 0 && gxI < map.gw && gzI < map.gd ? map.floorAt(gxI, gzI) : -99;
                    byte c;
                    if (h < -5) c = 0;
                    else if (h > 4.3f) c = 3;
                    else if (floor < -50 || floor > 4.3f || h - floor > 0.45f) c = 2;
                    else c = 1;
                    cls[j * n + i] = c;
                }
            }
            for (int j = 0; j < n; j++) {
                for (int i = 0; i < n; i++) {
                    float x = x0 + (i + 0.5f) / res, z = z0 + (j + 0.5f) / res;
                    int k = j * n + i;
                    int c;
                    switch (cls[k]) {
                        case 1 -> {
                            float t = Math.max(0, Math.min(1, (hgt[k] + 0.3f) / 3.5f));
                            c = mix(0xFF7F8AA2, 0xFFA3AEC4, t);
                            boolean edge = false;
                            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                                int ii = i + d[0], jj = j + d[1];
                                if (ii < 0 || jj < 0 || ii >= n || jj >= n) continue;
                                if (cls[jj * n + ii] >= 2) edge = true;
                            }
                            if (edge) c = 0xFFDCE3F0;
                            if (map.siteA != null && map.siteA.contains(x, z) || map.siteB != null && map.siteB.contains(x, z)) c = mix(c, 0xFFE0B050, 0.3f);
                        }
                        case 2 -> c = 0xFF566079;
                        case 3 -> c = 0xFF3A4255;
                        default -> c = 0;
                    }
                    px[k] = c;
                }
            }
            radarW = radarH = n;
            radarX0 = x0;
            radarZ0 = z0;
            radarSize = size;
            radarPixels = px;
        } catch (Throwable t) {
            com.mojang.logging.LogUtils.getLogger().warn("radar build failed", t);
        }
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    @Override
    public float[] minimap() {
        if (radar == null && radarPixels != null) {
            NativeImage img = new NativeImage(radarW, radarH, false);
            int[] px = radarPixels;
            for (int j = 0; j < radarH; j++) {
                for (int i = 0; i < radarW; i++) {
                    int c = px[j * radarW + i];
                    // NativeImage хранит ABGR
                    int abgr = (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16);
                    img.setPixelRGBA(i, j, abgr);
                }
            }
            radar = new DynamicTexture(img);
            radar.setFilter(true, false);
        }
        if (radar == null) return null;
        return new float[]{radar.getId(), radarX0, radarZ0, radarSize};
    }

    @Override
    public void close() {
        if (atlas != null) atlas.destroyBuffers();
        for (TextureTarget t : previews) if (t != null) t.destroyBuffers();
        if (radar != null) radar.close();
        mesh.close();
    }
}
