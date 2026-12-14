package com.example.miniconsole.fps.client;

import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.mesh.Mesh;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Отрисовка 3D-сцены в собственный буфер кадра: небо, дальний фон, облака, карта (с отсечением по пирамиде
 * видимости), персонажи, эффекты, оружие в руках; солнечные тени (статичная карта теней один раз +
 * динамическая вокруг камеры каждый кадр), затем пост-обработка (FXAA, виньетка, вспышки) в окно Minecraft.
 */
public final class FpsRenderer implements AutoCloseable {
    public static final class Frame {
        public float x, y, z, yaw, pitch, fov = 80f, vmFov = 58f;
        public float time;
        public final Mesh actors = new Mesh();
        public final Mesh viewmodel = new Mesh();
        /** Прозрачные частицы/трассеры: x,y,z,r,g,b,a по 7 float на вершину, треугольники. */
        public float[] fx = new float[7 * 3 * 512];
        public int fxCount;
        public float flash, damage, desat;
        public boolean drawViewmodel = true;

        public void reset() {
            actors.reset();
            viewmodel.reset();
            fxCount = 0;
            flash = damage = desat = 0;
        }

        public void fxVertex(float px, float py, float pz, float r, float g, float b, float a) {
            if ((fxCount + 1) * 7 > fx.length) fx = java.util.Arrays.copyOf(fx, fx.length * 2);
            int o = fxCount * 7;
            fx[o] = px; fx[o + 1] = py; fx[o + 2] = pz; fx[o + 3] = r; fx[o + 4] = g; fx[o + 5] = b; fx[o + 6] = a;
            fxCount++;
        }
    }

    private final MapData map;
    private final List<GpuMesh> chunks = new ArrayList<>();
    private final List<float[]> bounds = new ArrayList<>();
    private GpuMesh backdrop, clouds;
    private final GpuMesh actors = new GpuMesh(true), viewmodel = new GpuMesh(true);
    private VertexBuffer quad;
    private VertexBuffer fxBuffer;
    private ByteBufferBuilder fxScratch;
    private TextureTarget scene, shadowStatic, shadowDyn;
    private boolean staticShadowDone;
    private int shadowQuality = 2; // 0 нет, 1 низкие, 2 высокие
    private float renderScale = 1f;
    private boolean fxaa = true;
    public int drawnChunks;

    private final Matrix4f proj = new Matrix4f(), view = new Matrix4f(), vmProj = new Matrix4f();
    private final Matrix4f lightView = new Matrix4f(), lightProj = new Matrix4f(), lightMat = new Matrix4f();
    private final Matrix4f dynView = new Matrix4f(), dynProj = new Matrix4f(), dynMat = new Matrix4f();
    private final Matrix4f tmp = new Matrix4f();
    private final FrustumIntersection frustum = new FrustumIntersection();
    private final Vector3f sun;

    public FpsRenderer(MapData map) {
        this.map = map;
        this.sun = new Vector3f(map.sunX, map.sunY, map.sunZ).normalize();
        for (MapData.Chunk c : map.chunks) {
            chunks.add(GpuMesh.of(c.mesh));
            bounds.add(new float[]{c.x0, c.y0, c.z0, c.x1, c.y1, c.z1});
        }
        backdrop = GpuMesh.of(map.backdrop);
        clouds = GpuMesh.of(map.clouds);
        // полноэкранный прямоугольник
        ByteBufferBuilder bbb = new ByteBufferBuilder(256);
        BufferBuilder bb = new BufferBuilder(bbb, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
        float[][] q = {{-1, -1}, {1, -1}, {1, 1}, {-1, -1}, {1, 1}, {-1, 1}};
        for (float[] p : q) bb.addVertex(p[0], p[1], 0);
        quad = new VertexBuffer(VertexBuffer.Usage.STATIC);
        quad.bind();
        quad.upload(bb.buildOrThrow());
        VertexBuffer.unbind();
        bbb.close();
        fxBuffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        fxScratch = new ByteBufferBuilder(1 << 16);
        // матрица солнечного света на всю карту
        float cx = 56, cz = 60;
        Vector3f eye = new Vector3f(cx, 0, cz).add(new Vector3f(sun).mul(200));
        lightView.setLookAt(eye.x, eye.y, eye.z, cx, 0, cz, 0, 1, 0);
        lightProj.setOrtho(-92, 92, -92, 92, 20, 420);
        lightProj.mul(lightView, lightMat);
    }

    public void setQuality(int shadows, float scale, boolean fxaa) {
        if (shadows != shadowQuality) {
            shadowQuality = shadows;
            destroyShadows();
        }
        this.renderScale = scale;
        this.fxaa = fxaa;
    }

    private void destroyShadows() {
        if (shadowStatic != null) shadowStatic.destroyBuffers();
        if (shadowDyn != null) shadowDyn.destroyBuffers();
        shadowStatic = shadowDyn = null;
        staticShadowDone = false;
    }

    private void ensureTargets(int w, int h) {
        int sw = Math.max(64, Math.round(w * renderScale)), shh = Math.max(64, Math.round(h * renderScale));
        if (scene == null) {
            scene = new TextureTarget(sw, shh, true, Minecraft.ON_OSX);
            scene.setFilterMode(9729); // GL_LINEAR
        } else if (scene.width != sw || scene.height != shh) {
            scene.resize(sw, shh, Minecraft.ON_OSX);
            scene.setFilterMode(9729);
        }
        if (shadowQuality > 0 && shadowStatic == null) {
            int s = shadowQuality == 2 ? 2048 : 1024;
            shadowStatic = new TextureTarget(s, s, true, Minecraft.ON_OSX);
            shadowDyn = new TextureTarget(s / 2, s / 2, true, Minecraft.ON_OSX);
            staticShadowDone = false;
        }
    }

    public void render(Frame f) {
        if (!FpsShaders.ready()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        ensureTargets(w, h);
        float aspect = (float) w / h;
        proj.setPerspective((float) Math.toRadians(f.fov), aspect, 0.05f, 1600f);
        vmProj.setPerspective((float) Math.toRadians(f.vmFov), aspect, 0.01f, 10f);
        view.identity().rotateX(f.pitch).rotateY(f.yaw).translate(-f.x, -f.y, -f.z);
        proj.mul(view, tmp);
        frustum.set(tmp);

        // общие состояния
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();

        actors.uploadDynamic(f.actors);
        viewmodel.uploadDynamic(f.viewmodel);

        // ---------- тени
        if (shadowQuality > 0) {
            ShaderInstance sh = FpsShaders.shadow;
            sh.safeGetUniform("FpsTime").set(f.time);
            sh.safeGetUniform("ModelOffset").set(0f, 0f, 0f);
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(1.6f, 6f);
            if (!staticShadowDone) {
                shadowStatic.setClearColor(1, 1, 1, 1);
                shadowStatic.clear(Minecraft.ON_OSX);
                shadowStatic.bindWrite(true);
                for (GpuMesh c : chunks) c.draw(lightView, lightProj, sh);
                staticShadowDone = true;
            }
            // динамическая карта: квадрат 48 м вокруг камеры (с шагом, чтобы тени не «дрожали»)
            float step = 48f / shadowDyn.width * 4;
            float cx = (float) Math.floor(f.x / step) * step, cz = (float) Math.floor(f.z / step) * step;
            Vector3f eye = new Vector3f(cx, f.y, cz).add(new Vector3f(sun).mul(60));
            dynView.setLookAt(eye.x, eye.y, eye.z, cx, f.y, cz, 0, 1, 0);
            dynProj.setOrtho(-24, 24, -24, 24, 1, 140);
            dynProj.mul(dynView, dynMat);
            shadowDyn.setClearColor(1, 1, 1, 1);
            shadowDyn.clear(Minecraft.ON_OSX);
            shadowDyn.bindWrite(true);
            actors.draw(dynView, dynProj, sh);
            viewmodel.draw(dynView, dynProj, sh);
            RenderSystem.disablePolygonOffset();
        }

        // ---------- сцена
        scene.setClearColor(0.86f, 0.84f, 0.8f, 1f);
        scene.clear(Minecraft.ON_OSX);
        scene.bindWrite(true);

        // небо
        ShaderInstance sky = FpsShaders.sky;
        Matrix4f inv = new Matrix4f(tmp).invert();
        sky.safeGetUniform("InvViewProj").set(inv);
        sky.safeGetUniform("SunDir").set(sun.x, sun.y, sun.z);
        sky.safeGetUniform("FogColor2").set(0.9f, 0.85f, 0.78f);
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        quad.bind();
        quad.drawWithShader(new Matrix4f(), new Matrix4f(), sky);
        VertexBuffer.unbind();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);

        ShaderInstance ws = FpsShaders.world;
        ws.safeGetUniform("SunDir").set(sun.x, sun.y, sun.z);
        ws.safeGetUniform("CamPos").set(f.x, f.y, f.z);
        ws.safeGetUniform("FpsTime").set(f.time);
        ws.safeGetUniform("FogColor2").set(0.9f, 0.85f, 0.78f);
        ws.safeGetUniform("Tint").set(1f, 1f, 1f, 1f);
        ws.safeGetUniform("Emissive").set(0f);
        ws.safeGetUniform("ShadowMat").set(lightMat);
        ws.safeGetUniform("ShadowMat2").set(dynMat);
        if (shadowQuality > 0) {
            ws.setSampler("ShadowStatic", shadowStatic.getDepthTextureId());
            ws.setSampler("ShadowDyn", shadowDyn.getDepthTextureId());
        }

        // дальний фон и облака: без теней, дымка дальше
        ws.safeGetUniform("ShadowOn").set(0f);
        ws.safeGetUniform("FogRange").set(140f, 900f);
        ws.safeGetUniform("ModelOffset").set(0f, 0f, 0f);
        backdrop.draw(view, proj, ws);
        float drift = (f.time * 1.6f) % 900f;
        ws.safeGetUniform("ModelOffset").set(drift - 450f, 0f, (f.time * 0.6f) % 300f - 150f);
        ws.safeGetUniform("Emissive").set(0.35f);
        clouds.draw(view, proj, ws);
        ws.safeGetUniform("Emissive").set(0f);
        ws.safeGetUniform("ModelOffset").set(0f, 0f, 0f);

        // карта
        ws.safeGetUniform("ShadowOn").set(shadowQuality > 0 ? 1f : 0f);
        ws.safeGetUniform("FogRange").set(70f, 650f);
        drawnChunks = 0;
        for (int i = 0; i < chunks.size(); i++) {
            float[] b = bounds.get(i);
            if (!frustum.testAab(b[0] - 1, b[1] - 1, b[2] - 1, b[3] + 1, b[4] + 1, b[5] + 1)) continue;
            chunks.get(i).draw(view, proj, ws);
            drawnChunks++;
        }
        actors.draw(view, proj, ws);

        // прозрачные эффекты
        if (f.fxCount >= 3) {
            int n = f.fxCount - f.fxCount % 3;
            BufferBuilder bb = new BufferBuilder(fxScratch, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < n; i++) {
                int o = i * 7;
                bb.addVertex(f.fx[o], f.fx[o + 1], f.fx[o + 2]).setColor(f.fx[o + 3], f.fx[o + 4], f.fx[o + 5], f.fx[o + 6]);
            }
            MeshData md = bb.build();
            if (md != null) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.depthMask(false);
                RenderSystem.disableCull();
                fxBuffer.bind();
                fxBuffer.upload(md);
                fxBuffer.drawWithShader(view, proj, GameRenderer.getPositionColorShader());
                VertexBuffer.unbind();
                RenderSystem.enableCull();
                RenderSystem.depthMask(true);
                RenderSystem.disableBlend();
            }
        }

        // оружие в руках: поверх всего, своя перспектива
        if (f.drawViewmodel && viewmodel.count() > 0) {
            RenderSystem.clear(256, Minecraft.ON_OSX);
            ws.safeGetUniform("FogRange").set(500f, 1000f);
            viewmodel.draw(view, vmProj, ws);
        }

        // ---------- пост-обработка в окно Minecraft
        main.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        ShaderInstance post = FpsShaders.post;
        post.setSampler("SceneTex", scene.getColorTextureId());
        post.safeGetUniform("TexelSize").set(1f / scene.width, 1f / scene.height);
        post.safeGetUniform("Flash").set(f.flash);
        post.safeGetUniform("Damage").set(f.damage);
        post.safeGetUniform("Vignette").set(0.38f);
        post.safeGetUniform("Fxaa").set(fxaa ? 1f : 0f);
        post.safeGetUniform("Desat").set(f.desat);
        quad.bind();
        quad.drawWithShader(new Matrix4f(), new Matrix4f(), post);
        VertexBuffer.unbind();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Проекция точки мира на экран (0..1), или null, если за камерой. */
    public float[] project(float x, float y, float z) {
        org.joml.Vector4f v = new org.joml.Vector4f(x, y, z, 1f);
        tmp.transform(v);
        if (v.w <= 0.01f) return null;
        return new float[]{v.x / v.w * 0.5f + 0.5f, 0.5f - v.y / v.w * 0.5f, v.w};
    }

    @Override
    public void close() {
        for (GpuMesh c : chunks) c.close();
        chunks.clear();
        if (backdrop != null) backdrop.close();
        if (clouds != null) clouds.close();
        actors.close();
        viewmodel.close();
        if (quad != null) quad.close();
        if (fxBuffer != null) fxBuffer.close();
        if (fxScratch != null) fxScratch.close();
        if (scene != null) scene.destroyBuffers();
        destroyShadows();
    }
}
