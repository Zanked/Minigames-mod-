package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.mesh.Mesh;

/** Всё, что нужно нарисовать в одном кадре 3D-сцены: камера, персонажи, оружие в руках, эффекты. */
public final class Frame {
    public float x, y, z, yaw, pitch, fov = 80f, vmFov = 66f;
    public float time;
    public final Mesh actors = new Mesh();
    public final Mesh viewmodel = new Mesh();
    /** Прозрачные частицы/трассеры: x,y,z,r,g,b,a по 7 float на вершину, треугольники. */
    public float[] fx = new float[7 * 3 * 512];
    public int fxCount;
    /** Светящиеся (аддитивные) частицы: вспышки выстрелов, искры, огонь. */
    public float[] glow = new float[7 * 3 * 256];
    public int glowCount;
    public float flash, damage, desat;
    public boolean drawViewmodel = true;
    /** Слегка размыть картинку (фон меню). */
    public float blur;

    public void reset() {
        actors.reset();
        viewmodel.reset();
        fxCount = 0;
        glowCount = 0;
        flash = damage = desat = blur = 0;
    }

    public void fxVertex(float px, float py, float pz, float r, float g, float b, float a) {
        if ((fxCount + 1) * 7 > fx.length) fx = java.util.Arrays.copyOf(fx, fx.length * 2);
        int o = fxCount * 7;
        fx[o] = px; fx[o + 1] = py; fx[o + 2] = pz; fx[o + 3] = r; fx[o + 4] = g; fx[o + 5] = b; fx[o + 6] = a;
        fxCount++;
    }

    public void glowVertex(float px, float py, float pz, float r, float g, float b, float a) {
        if ((glowCount + 1) * 7 > glow.length) glow = java.util.Arrays.copyOf(glow, glow.length * 2);
        int o = glowCount * 7;
        glow[o] = px; glow[o + 1] = py; glow[o + 2] = pz; glow[o + 3] = r; glow[o + 4] = g; glow[o + 5] = b; glow[o + 6] = a;
        glowCount++;
    }
}
