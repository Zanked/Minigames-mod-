package com.example.miniconsole.fps.client;

import com.example.miniconsole.fps.app.ui.Ui;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.joml.Matrix4f;

/** Рисует собранный {@link Ui}: один шейдер на всё (панели, кольца, SDF-текст, картинки). */
public final class UiGl implements AutoCloseable {
    private final VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
    private final ByteBufferBuilder scratch = new ByteBufferBuilder(1 << 18);
    private final DynamicTexture font;
    private final Matrix4f proj = new Matrix4f(), ident = new Matrix4f();

    public UiGl(NativeImage fontImage) {
        font = new DynamicTexture(fontImage);
        font.setFilter(true, false);
    }

    public void draw(Ui ui) {
        ShaderInstance sh = FpsShaders.ui;
        if (sh == null || ui.verts == 0) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(770, 771, 1, 771); // SRC_ALPHA, ONE_MINUS_SRC_ALPHA; альфа: ONE, ONE_MINUS_SRC_ALPHA
        RenderSystem.disableCull();
        proj.setOrtho(0, ui.W, ui.H, 0, -1, 1);
        sh.setSampler("FontTex", font.getId());
        int[] d = ui.data;
        for (Ui.Segment s : ui.segments) {
            if (s.count < 4) continue;
            if (s.sw >= 0) {
                if (s.sw == 0 || s.sh == 0) continue;
                RenderSystem.enableScissor(s.sx, ui.fbH - (s.sy + s.sh), s.sw, s.sh);
            }
            sh.setSampler("ImageTex", s.texture > 0 ? s.texture : font.getId());
            BufferBuilder bb = new BufferBuilder(scratch, VertexFormat.Mode.QUADS, FpsShaders.UI_FORMAT);
            int end = s.start + s.count - s.count % 4;
            for (int v = s.start; v < end; v++) {
                int o = v * Ui.VI;
                bb.addVertex(Float.intBitsToFloat(d[o]), Float.intBitsToFloat(d[o + 1]), 0f)
                        .setUv(Float.intBitsToFloat(d[o + 2]), Float.intBitsToFloat(d[o + 3]))
                        .setColor(d[o + 4])
                        .setUv1(d[o + 5], d[o + 6])
                        .setUv2(d[o + 7], d[o + 8]);
            }
            MeshData md = bb.build();
            if (md != null) {
                vb.bind();
                vb.upload(md);
                vb.drawWithShader(ident, proj, sh);
                VertexBuffer.unbind();
            }
            if (s.sw >= 0) RenderSystem.disableScissor();
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    @Override
    public void close() {
        vb.close();
        scratch.close();
        font.close();
    }
}
