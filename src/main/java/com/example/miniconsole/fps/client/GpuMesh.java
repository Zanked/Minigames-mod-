package com.example.miniconsole.fps.client;

import com.example.miniconsole.fps.core.mesh.Mesh;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

/** Сетка на видеокарте (буфер вершин). Статическая — один раз, динамическая — заново каждый кадр. */
public final class GpuMesh implements AutoCloseable {
    private final VertexBuffer vb;
    private int count;
    private ByteBufferBuilder scratch;

    public GpuMesh(boolean dynamic) {
        vb = new VertexBuffer(dynamic ? VertexBuffer.Usage.DYNAMIC : VertexBuffer.Usage.STATIC);
    }

    public static GpuMesh of(Mesh m) {
        GpuMesh g = new GpuMesh(false);
        g.upload(m);
        return g;
    }

    public int count() {
        return count;
    }

    public void upload(Mesh m) {
        count = m.count - m.count % 3;
        if (count == 0) return;
        int bytes = count * FpsShaders.FORMAT.getVertexSize();
        boolean temp = scratch == null;
        ByteBufferBuilder bbb = scratch != null ? scratch : new ByteBufferBuilder(bytes + 64);
        BufferBuilder bb = new BufferBuilder(bbb, VertexFormat.Mode.TRIANGLES, FpsShaders.FORMAT);
        float[] v = m.v;
        for (int i = 0; i < count; i++) {
            int o = i * Mesh.STRIDE;
            int mat = (int) v[o + 10] & 63;
            int ao = Math.round(Math.max(0, Math.min(1, v[o + 11])) * 255f);
            int lamp = Math.round(Math.max(0, Math.min(2, m.lamp[i])) * 16000f);
            bb.addVertex(v[o], v[o + 1], v[o + 2])
                    .setColor(c255(v[o + 3]), c255(v[o + 4]), c255(v[o + 5]), c255(v[o + 6]))
                    .setUv1(mat | (ao << 6), lamp)
                    .setNormal(v[o + 7], v[o + 8], v[o + 9]);
        }
        MeshData md = bb.build();
        if (md != null) {
            vb.bind();
            vb.upload(md);
            VertexBuffer.unbind();
        } else count = 0;
        if (temp) bbb.close();
    }

    /** Для динамических сеток: держать свой буфер, чтобы не выделять память каждый кадр. */
    public void uploadDynamic(Mesh m) {
        if (scratch == null) scratch = new ByteBufferBuilder(1 << 16);
        upload(m);
    }

    private static int c255(float f) {
        return Math.max(0, Math.min(255, Math.round(f * 255f)));
    }

    public void draw(Matrix4f mv, Matrix4f proj, ShaderInstance s) {
        if (count == 0 || s == null) return;
        vb.bind();
        vb.drawWithShader(mv, proj, s);
        VertexBuffer.unbind();
    }

    @Override
    public void close() {
        vb.close();
        if (scratch != null) scratch.close();
        scratch = null;
    }
}
