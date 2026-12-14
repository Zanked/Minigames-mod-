package com.example.miniconsole.fps.core.map;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.mesh.Shapes;
import com.example.miniconsole.fps.core.world.Material;

import java.util.Random;

/** Реквизит карты: ящики, бочки, мешки, пальмы, лавки, машины, арки, двери, фонари, верёвки с флажками... */
public final class Props {
    private final MapBuilder b;
    private final Mesh m;
    private final Random rng;

    public Props(MapBuilder b) {
        this.b = b;
        this.m = b.mesh;
        this.rng = b.rng;
    }

    /** Деревянный ящик с рёбрами (по центру x,z; основание y). */
    public void crate(float x, float y, float z, float size, float h) {
        float s = size / 2;
        b.collide(x - s, y, z - s, x + s, y + h, z + s, Material.CRATE);
        int c = MapBuilder.shade(Material.CRATE.color, 0.92f + rng.nextFloat() * 0.12f);
        int e = MapBuilder.shade(c, 0.72f);
        m.identity();
        Shapes.box(m, x - s + 0.04f, y, z - s + 0.04f, x + s - 0.04f, y + h - 0.02f, z + s - 0.04f, c, Material.CRATE, Shapes.ALL & ~Shapes.BOTTOM);
        float t = 0.09f;
        // вертикальные рёбра
        for (int i = 0; i < 4; i++) {
            float ex = i % 2 == 0 ? x - s : x + s - t, ez = i < 2 ? z - s : z + s - t;
            Shapes.box(m, ex, y, ez, ex + t, y + h, ez + t, e, Material.WOOD_DARK, Shapes.ALL & ~Shapes.BOTTOM);
        }
        // верх и низ по периметру
        for (float yy : new float[]{y, y + h - t}) {
            Shapes.box(m, x - s, yy, z - s, x + s, yy + t, z - s + t, e, Material.WOOD_DARK, Shapes.ALL & ~Shapes.BOTTOM);
            Shapes.box(m, x - s, yy, z + s - t, x + s, yy + t, z + s, e, Material.WOOD_DARK, Shapes.ALL & ~Shapes.BOTTOM);
            Shapes.box(m, x - s, yy, z - s, x - s + t, yy + t, z + s, e, Material.WOOD_DARK, Shapes.ALL & ~Shapes.BOTTOM);
            Shapes.box(m, x + s - t, yy, z - s, x + s, yy + t, z + s, e, Material.WOOD_DARK, Shapes.ALL & ~Shapes.BOTTOM);
        }
        // диагональ-раскос на двух сторонах
        if (h > 0.7f) {
            float len = (float) Math.sqrt(size * size + h * h) - 0.12f;
            float ang = (float) Math.atan2(h, size);
            m.push().translate(x, y + h / 2, z - s - 0.005f).rotZ(ang);
            Shapes.cbox(m, 0, 0, 0, len, 0.08f, 0.03f, e, Material.WOOD_DARK);
            m.pop().push().translate(x - s - 0.005f, y + h / 2, z).rotY(MathUtil.PI / 2).rotZ(-ang);
            Shapes.cbox(m, 0, 0, 0, len, 0.08f, 0.03f, e, Material.WOOD_DARK);
            m.pop();
        }
    }

    /** Штабель ящиков: нижний ряд + возможно верхний. */
    public void crateStack(float x, float y, float z, float size, int levels) {
        float h = size;
        for (int i = 0; i < levels; i++) crate(x, y + i * h, z, size, h);
    }

    public void barrel(float x, float y, float z, int color) {
        b.collide(x - 0.33f, y, z - 0.33f, x + 0.33f, y + 0.95f, z + 0.33f, Material.METAL);
        m.identity();
        Shapes.cylinder(m, x, y, z, 0.32f, 0.36f, 0.48f, 10, color, Material.METAL, false);
        Shapes.cylinder(m, x, y + 0.48f, z, 0.36f, 0.32f, 0.47f, 10, color, Material.METAL, true);
        int ring = MapBuilder.shade(color, 0.7f);
        Shapes.cylinder(m, x, y + 0.2f, z, 0.355f, 0.365f, 0.05f, 10, ring, Material.METAL_DARK, false);
        Shapes.cylinder(m, x, y + 0.72f, z, 0.365f, 0.355f, 0.05f, 10, ring, Material.METAL_DARK, false);
    }

    /** Ряд мешков с песком между точками (вдоль X или Z), высота ~0.27 на ряд. */
    public void sandbags(float x0, float z0, float x1, float z1, float y, int rows) {
        b.collide(Math.min(x0, x1) - 0.22f, y, Math.min(z0, z1) - 0.22f, Math.max(x0, x1) + 0.22f, y + rows * 0.27f - 0.02f, Math.max(z0, z1) + 0.22f, Material.SAND);
        m.identity();
        float len = MathUtil.dist2(x0, z0, x1, z1);
        float yaw = (float) Math.atan2(z1 - z0, x1 - x0);
        int n = Math.max(1, Math.round(len / 0.62f));
        for (int r = 0; r < rows; r++) {
            for (int i = 0; i <= n; i++) {
                float t = (i + (r % 2) * 0.5f) / n;
                if (t > 1) continue;
                float px = MathUtil.lerp(x0, x1, t), pz = MathUtil.lerp(z0, z1, t);
                m.push().translate(px, y + r * 0.27f, pz).rotY(-yaw + (rng.nextFloat() - 0.5f) * 0.15f);
                int c = MapBuilder.shade(0xCBB389, 0.9f + rng.nextFloat() * 0.12f);
                Shapes.bevelBox(m, -0.32f, 0, -0.25f, 0.32f, 0.27f, 0.25f, 0.1f, c, Material.FABRIC);
                Shapes.box(m, -0.33f, 0.08f, -0.255f, -0.27f, 0.2f, 0.255f, MapBuilder.shade(c, 0.82f), Material.FABRIC);
                m.pop();
            }
        }
    }

    /** Пальма (качается на ветру). */
    public void palm(float x, float y, float z, float h) {
        b.collide(x - 0.22f, y, z - 0.22f, x + 0.22f, y + h, z + 0.22f, Material.TRUNK);
        m.identity();
        float lean = (rng.nextFloat() - 0.5f) * 0.5f, dir = rng.nextFloat() * MathUtil.PI * 2;
        int seg = 6;
        float px = x, pz = z, py = y;
        for (int i = 0; i < seg; i++) {
            float t = (float) (i + 1) / seg;
            float nx = x + (float) Math.cos(dir) * lean * t * t * h * 0.3f, nz = z + (float) Math.sin(dir) * lean * t * t * h * 0.3f;
            float ny = y + h * t;
            m.wind = 0.05f * t;
            float r0 = 0.2f - 0.05f * i / seg, r1 = 0.2f - 0.05f * (i + 1) / seg;
            int c = i % 2 == 0 ? 0x8B6A48 : 0x9C7A55;
            // наклонный сегмент: строим как цилиндр в локальной системе
            float dx = nx - px, dz = nz - pz, dy = ny - py;
            m.push().translate(px, py, pz);
            float tilt = (float) Math.atan2(Math.sqrt(dx * dx + dz * dz), dy);
            float ay = (float) Math.atan2(dx, dz);
            m.rotY(ay).rotX(tilt);
            Shapes.cylinder(m, 0, 0, 0, r0 + 0.03f, r1, (float) Math.sqrt(dx * dx + dy * dy + dz * dz), 6, c, Material.TRUNK, false);
            m.pop();
            px = nx;
            pz = nz;
            py = ny;
        }
        // кокосы
        m.wind = 0.15f;
        for (int i = 0; i < 3; i++) {
            float a = i * 2.1f;
            Shapes.sphere(m, px + (float) Math.cos(a) * 0.18f, py - 0.15f, pz + (float) Math.sin(a) * 0.18f, 0.12f, 0.12f, 0.12f, 0, 0x6B4A2E, Material.TRUNK);
        }
        // листья-перья
        int leaves = 8;
        for (int i = 0; i < leaves; i++) {
            float a = i * MathUtil.PI * 2 / leaves + rng.nextFloat() * 0.3f;
            float len = 2.0f + rng.nextFloat() * 0.6f;
            m.wind = 0.9f;
            m.push().translate(px, py, pz).rotY(a);
            int c = i % 2 == 0 ? 0x5E9A45 : 0x6FAD4F;
            frond(len, c);
            m.pop();
        }
        m.wind = 0;
    }

    private void frond(float len, int c) {
        int segs = 4;
        float prevX = 0, prevY = 0;
        for (int s = 0; s < segs; s++) {
            float t0 = (float) s / segs, t1 = (float) (s + 1) / segs;
            float x0 = len * t0, x1 = len * t1;
            float y0 = 0.35f * t0 - 1.3f * t0 * t0, y1 = 0.35f * t1 - 1.3f * t1 * t1;
            float w0 = 0.42f * (float) Math.sin(Math.PI * Math.min(0.95f, t0 + 0.08f)), w1 = 0.42f * (float) Math.sin(Math.PI * Math.min(0.98f, t1 + 0.05f));
            if (s == segs - 1) w1 = 0.02f;
            // две половинки с изломом по центру
            m.quad(x0, y0, 0, x0, y0 - 0.08f, w0, x1, y1 - 0.08f, w1, x1, y1, 0, c, Material.FOLIAGE);
            m.quad(x1, y1, 0, x1, y1 - 0.08f, -w1, x0, y0 - 0.08f, -w0, x0, y0, 0, MapBuilder.shade(c, 0.9f), Material.FOLIAGE);
            // нижняя сторона
            m.quad(x1, y1, 0, x1, y1 - 0.08f, w1, x0, y0 - 0.08f, w0, x0, y0, 0, MapBuilder.shade(c, 0.75f), Material.FOLIAGE);
            m.quad(x0, y0, 0, x0, y0 - 0.08f, -w0, x1, y1 - 0.08f, -w1, x1, y1, 0, MapBuilder.shade(c, 0.75f), Material.FOLIAGE);
        }
    }

    /** Куст из нескольких шаров (без столкновения, но мешает обзору? — нет: не держит пули). */
    public void bush(float x, float y, float z, float s) {
        m.identity();
        m.wind = 0.4f;
        int base = rng.nextBoolean() ? 0x6E9B47 : 0x88A24E;
        for (int i = 0; i < 4; i++) {
            float a = i * 1.7f;
            float r = s * (0.45f + rng.nextFloat() * 0.25f);
            Shapes.sphere(m, x + (float) Math.cos(a) * s * 0.35f, y + r * 0.8f, z + (float) Math.sin(a) * s * 0.35f, r, r * 0.85f, r, 0,
                    MapBuilder.shade(base, 0.9f + rng.nextFloat() * 0.2f), Material.FOLIAGE);
        }
        m.wind = 0;
    }

    /** Сухая трава (пучок треугольников). */
    public void grass(float x, float y, float z) {
        m.identity();
        m.wind = 0.8f;
        int c = rng.nextBoolean() ? 0xB9A866 : 0x9DA65A;
        for (int i = 0; i < 5; i++) {
            float a = i * 1.26f + rng.nextFloat();
            float h = 0.25f + rng.nextFloat() * 0.25f;
            float dx = (float) Math.cos(a) * 0.1f, dz = (float) Math.sin(a) * 0.1f;
            m.tri(x - dz, y, z + dx, x + dx * 1.6f, y + h, z + dz * 1.6f, x + dz, y, z - dx, c, Material.FOLIAGE);
            m.tri(x + dz, y, z - dx, x + dx * 1.6f, y + h, z + dz * 1.6f, x - dz, y, z + dx, MapBuilder.shade(c, 0.85f), Material.FOLIAGE);
        }
        m.wind = 0;
    }

    public void rock(float x, float y, float z, float s) {
        m.identity();
        m.push().translate(x, y, z).rotY(rng.nextFloat() * 6);
        Shapes.sphere(m, 0, s * 0.35f, 0, s, s * 0.55f, s * 0.8f, 0, MapBuilder.shade(Material.ROCK.color, 0.9f + rng.nextFloat() * 0.15f), Material.ROCK);
        m.pop();
        if (s > 0.5f) b.collide(x - s * 0.7f, y, z - s * 0.6f, x + s * 0.7f, y + s * 0.7f, z + s * 0.6f, Material.ROCK);
    }

    /** Глиняный горшок с растением. */
    public void pot(float x, float y, float z) {
        m.identity();
        b.collide(x - 0.25f, y, z - 0.25f, x + 0.25f, y + 0.55f, z + 0.25f, Material.ROOF);
        Shapes.cylinder(m, x, y, z, 0.18f, 0.27f, 0.45f, 8, 0xB5653F, Material.ROOF, false);
        Shapes.cylinder(m, x, y + 0.45f, z, 0.29f, 0.29f, 0.07f, 8, 0xA45A38, Material.ROOF, true);
        m.wind = 0.4f;
        Shapes.sphere(m, x, y + 0.75f, z, 0.32f, 0.3f, 0.32f, 0, 0x5E9A45, Material.FOLIAGE);
        Shapes.sphere(m, x + 0.12f, y + 0.95f, z - 0.05f, 0.18f, 0.18f, 0.18f, 0, 0x6FAD4F, Material.FOLIAGE);
        m.wind = 0;
    }

    /** Торговая лавка: прилавок (укрытие), столбы, навес-ткань, товары. Фасадом к +Z (поворот ry). */
    public void stall(float x, float y, float z, float ry, int cloth) {
        m.identity();
        m.push().translate(x, y, z).rotY(ry);
        float w = 2.6f, dd = 1.6f;
        // прилавок
        Shapes.box(m, -w / 2, 0, -0.1f, w / 2, 0.95f, 0.5f, 0x9C6B45, Material.WOOD);
        Shapes.box(m, -w / 2 - 0.05f, 0.95f, -0.15f, w / 2 + 0.05f, 1.02f, 0.55f, 0x7A5233, Material.WOOD_DARK);
        for (int i = 0; i < 4; i++) {
            float px = i % 2 == 0 ? -w / 2 : w / 2 - 0.08f, pz = i < 2 ? -dd + 0.1f : 0.45f;
            Shapes.box(m, px, 0, pz, px + 0.08f, 2.3f, pz + 0.08f, 0x6B4A2E, Material.WOOD_DARK);
        }
        m.wind = 0.45f;
        int c2 = 0xF3E6CF;
        for (int i = 0; i < 6; i++) {
            float a = -w / 2 - 0.1f + (w + 0.2f) * i / 6, bb = -w / 2 - 0.1f + (w + 0.2f) * (i + 1) / 6;
            int c = i % 2 == 0 ? cloth : c2;
            m.quad(a, 2.45f, -dd, a, 2.1f, 0.9f, bb, 2.1f, 0.9f, bb, 2.45f, -dd, c, Material.FABRIC);
            m.quad(bb, 2.45f, -dd, bb, 2.1f, 0.9f, a, 2.1f, 0.9f, a, 2.45f, -dd, MapBuilder.shade(c, 0.82f), Material.FABRIC);
        }
        m.wind = 0;
        // товары: фрукты, кувшины
        int[] fruit = {0xF0A23B, 0xE0503C, 0xB6C34A, 0xF3D04B};
        for (int i = 0; i < 9; i++) {
            float fx = -w / 2 + 0.3f + i * 0.26f;
            Shapes.sphere(m, fx, 1.11f, 0.2f + (i % 2) * 0.12f, 0.1f, 0.09f, 0.1f, 0, fruit[i % fruit.length], Material.FOLIAGE);
        }
        Shapes.cylinder(m, w / 2 - 0.35f, 1.02f, 0.15f, 0.1f, 0.16f, 0.3f, 8, 0xC9784A, Material.ROOF, false);
        Shapes.cylinder(m, w / 2 - 0.35f, 1.32f, 0.15f, 0.16f, 0.06f, 0.18f, 8, 0xC9784A, Material.ROOF, true);
        m.pop();
        // столкновение прилавка в мировых координатах
        float c = (float) Math.cos(ry), s = (float) Math.sin(ry);
        float[][] corners = {{-w / 2, -0.1f}, {w / 2, -0.1f}, {-w / 2, 0.5f}, {w / 2, 0.5f}};
        float mnx = 1e9f, mxx = -1e9f, mnz = 1e9f, mxz = -1e9f;
        for (float[] cc : corners) {
            float wx = x + cc[0] * c + cc[1] * s, wz = z - cc[0] * s + cc[1] * c;
            mnx = Math.min(mnx, wx);
            mxx = Math.max(mxx, wx);
            mnz = Math.min(mnz, wz);
            mxz = Math.max(mxz, wz);
        }
        b.collide(mnx, y, mnz, mxx, y + 1.02f, mxz, Material.WOOD);
    }

    /** Старая машинка (укрытие). Ось вдоль X при ry=0. */
    public void car(float x, float y, float z, float ry, int color) {
        m.identity();
        m.push().translate(x, y, z).rotY(ry);
        float L = 3.6f, Wd = 1.7f;
        Shapes.bevelBox(m, -L / 2, 0.35f, -Wd / 2, L / 2, 0.95f, Wd / 2, 0.18f, color, Material.METAL);
        Shapes.bevelBox(m, -0.9f, 0.95f, -Wd / 2 + 0.12f, 0.8f, 1.55f, Wd / 2 - 0.12f, 0.2f, MapBuilder.shade(color, 0.95f), Material.METAL);
        // стёкла
        m.quad(0.81f, 1.0f, -0.65f, 0.81f, 1.48f, -0.6f, 0.81f, 1.48f, 0.6f, 0.81f, 1.0f, 0.65f, Material.GLASS.color, Material.GLASS);
        m.quad(-0.91f, 1.0f, 0.65f, -0.91f, 1.48f, 0.6f, -0.91f, 1.48f, -0.6f, -0.91f, 1.0f, -0.65f, Material.GLASS.color, Material.GLASS);
        for (int sd = -1; sd <= 1; sd += 2) {
            float zz = sd * (Wd / 2 - 0.11f) + sd * 0.012f;
            if (sd > 0) m.quad(-0.75f, 1.02f, zz, 0.65f, 1.02f, zz, 0.65f, 1.45f, zz, -0.75f, 1.45f, zz, Material.GLASS.color, Material.GLASS);
            else m.quad(0.65f, 1.02f, zz, -0.75f, 1.02f, zz, -0.75f, 1.45f, zz, 0.65f, 1.45f, zz, Material.GLASS.color, Material.GLASS);
        }
        // колёса
        for (int i = 0; i < 4; i++) {
            float wx = i % 2 == 0 ? -1.15f : 1.15f, wz = i < 2 ? -Wd / 2 : Wd / 2 - 0.25f;
            Shapes.tubeZ(m, wx, 0.36f, wz, wz + 0.25f, 0.36f, 10, 0x2E2E33, Material.METAL_DARK);
            Shapes.tubeZ(m, wx, 0.36f, wz - 0.01f, wz + 0.26f, 0.16f, 6, 0xB8BEC2, Material.METAL);
        }
        // фары и бампер
        Shapes.box(m, L / 2, 0.55f, -0.7f, L / 2 + 0.05f, 0.72f, -0.4f, 0xFFF3C4, Material.LAMP);
        Shapes.box(m, L / 2, 0.55f, 0.4f, L / 2 + 0.05f, 0.72f, 0.7f, 0xFFF3C4, Material.LAMP);
        Shapes.box(m, -L / 2 - 0.08f, 0.35f, -Wd / 2, -L / 2, 0.5f, Wd / 2, 0x9AA3A8, Material.METAL);
        Shapes.box(m, L / 2, 0.35f, -Wd / 2, L / 2 + 0.08f, 0.5f, Wd / 2, 0x9AA3A8, Material.METAL);
        // багажник на крыше с поклажей
        Shapes.box(m, -0.7f, 1.55f, -0.6f, 0.6f, 1.6f, 0.6f, 0x4A403A, Material.METAL_DARK);
        Shapes.box(m, -0.5f, 1.6f, -0.45f, 0.2f, 1.9f, 0.3f, 0xB88752, Material.CRATE);
        m.pop();
        float c = Math.abs((float) Math.cos(ry)), s = Math.abs((float) Math.sin(ry));
        float hx = (L / 2) * c + (Wd / 2) * s, hz = (L / 2) * s + (Wd / 2) * c;
        b.collide(x - hx, y, z - hz, x + hx, y + 1.55f, z + hz, Material.METAL);
    }

    /** Арка через проход (по оси X: проход вдоль Z). Столкновение — только колонны и перемычка. */
    public void archX(float x0, float x1, float z, float y, float h, int color) {
        m.identity();
        float t = 0.6f, pw = 0.7f;
        Shapes.box(m, x0 - pw, y, z - t / 2, x0, y + h, z + t / 2, color, Material.BLOCK, Shapes.ALL & ~Shapes.BOTTOM);
        Shapes.box(m, x1, y, z - t / 2, x1 + pw, y + h, z + t / 2, color, Material.BLOCK, Shapes.ALL & ~Shapes.BOTTOM);
        b.collide(x0 - pw, y, z - t / 2, x0, y + h + 1.2f, z + t / 2, Material.BLOCK);
        b.collide(x1, y, z - t / 2, x1 + pw, y + h + 1.2f, z + t / 2, Material.BLOCK);
        float top = y + h + 1.2f;
        Shapes.box(m, x0 - pw - 0.1f, top - 0.15f, z - t / 2 - 0.08f, x1 + pw + 0.1f, top + 0.1f, z + t / 2 + 0.08f, MapBuilder.shade(color, 0.9f), Material.BLOCK);
        // полукруглый свод из сегментов
        int seg = 8;
        float w = x1 - x0, r = w / 2, cx = (x0 + x1) / 2;
        float baseY = y + h + 1.2f - r * 0.55f;
        for (int i = 0; i < seg; i++) {
            float a0 = MathUtil.PI * i / seg, a1 = MathUtil.PI * (i + 1) / seg;
            float ax = cx - (float) Math.cos(a0) * r, ay = baseY + (float) Math.sin(a0) * r * 0.55f;
            float bx = cx - (float) Math.cos(a1) * r, by = baseY + (float) Math.sin(a1) * r * 0.55f;
            // заполнение от дуги до верха
            m.quad(ax, ay, z - t / 2, ax, top - 0.15f, z - t / 2, bx, top - 0.15f, z - t / 2, bx, by, z - t / 2, color, Material.BLOCK);
            m.quad(bx, by, z + t / 2, bx, top - 0.15f, z + t / 2, ax, top - 0.15f, z + t / 2, ax, ay, z + t / 2, color, Material.BLOCK);
            m.quad(ax, ay, z + t / 2, ax, ay, z - t / 2, bx, by, z - t / 2, bx, by, z + t / 2, MapBuilder.shade(color, 0.85f), Material.BLOCK);
        }
        // перемычка столкновения над аркой (не мешает проходу)
        b.collide(x0, Math.max(baseY + r * 0.55f, y + h), z - t / 2, x1, top, z + t / 2, Material.BLOCK);
        // фонарь под аркой
        Shapes.box(m, cx - 0.02f, baseY + r * 0.55f - 0.6f, z - 0.02f, cx + 0.02f, baseY + r * 0.55f, z + 0.02f, 0x3E3A36, Material.METAL_DARK);
        Shapes.cbox(m, cx, baseY + r * 0.55f - 0.75f, z, 0.2f, 0.26f, 0.2f, Material.LAMP.color, Material.LAMP);
        b.light(cx, baseY + r * 0.55f - 0.8f, z, 7f, 1.0f);
    }

    /** Та же арка, проход вдоль X (колонны по Z). */
    public void archZ(float z0, float z1, float x, float y, float h, int color) {
        m.identity();
        m.push().translate(x, 0, (z0 + z1) / 2).rotY(MathUtil.PI / 2).translate(-x, 0, -(z0 + z1) / 2);
        // переиспользуем: строим «по X» в повёрнутой системе — но столкновения ставим вручную
        float t = 0.6f, pw = 0.7f;
        float cz = (z0 + z1) / 2;
        m.pop();
        Shapes.box(m, x - t / 2, y, z0 - pw, x + t / 2, y + h, z0, color, Material.BLOCK, Shapes.ALL & ~Shapes.BOTTOM);
        Shapes.box(m, x - t / 2, y, z1, x + t / 2, y + h, z1 + pw, color, Material.BLOCK, Shapes.ALL & ~Shapes.BOTTOM);
        b.collide(x - t / 2, y, z0 - pw, x + t / 2, y + h + 1.2f, z0, Material.BLOCK);
        b.collide(x - t / 2, y, z1, x + t / 2, y + h + 1.2f, z1 + pw, Material.BLOCK);
        float top = y + h + 1.2f;
        Shapes.box(m, x - t / 2 - 0.08f, top - 0.15f, z0 - pw - 0.1f, x + t / 2 + 0.08f, top + 0.1f, z1 + pw + 0.1f, MapBuilder.shade(color, 0.9f), Material.BLOCK);
        int seg = 8;
        float w = z1 - z0, r = w / 2;
        float baseY = y + h + 1.2f - r * 0.55f;
        for (int i = 0; i < seg; i++) {
            float a0 = MathUtil.PI * i / seg, a1 = MathUtil.PI * (i + 1) / seg;
            float az = cz - (float) Math.cos(a0) * r, ay = baseY + (float) Math.sin(a0) * r * 0.55f;
            float bz = cz - (float) Math.cos(a1) * r, by = baseY + (float) Math.sin(a1) * r * 0.55f;
            m.quad(x + t / 2, ay, az, x + t / 2, top - 0.15f, az, x + t / 2, top - 0.15f, bz, x + t / 2, by, bz, color, Material.BLOCK);
            m.quad(x - t / 2, by, bz, x - t / 2, top - 0.15f, bz, x - t / 2, top - 0.15f, az, x - t / 2, ay, az, color, Material.BLOCK);
            m.quad(x - t / 2, ay, az, x + t / 2, ay, az, x + t / 2, by, bz, x - t / 2, by, bz, MapBuilder.shade(color, 0.85f), Material.BLOCK);
        }
        b.collide(x - t / 2, Math.max(baseY + r * 0.55f, y + h), z0, x + t / 2, top, z1, Material.BLOCK);
        Shapes.cbox(m, x, baseY + r * 0.55f - 0.75f, cz, 0.2f, 0.26f, 0.2f, Material.LAMP.color, Material.LAMP);
        Shapes.box(m, x - 0.02f, baseY + r * 0.55f - 0.6f, cz - 0.02f, x + 0.02f, baseY + r * 0.55f, cz + 0.02f, 0x3E3A36, Material.METAL_DARK);
        b.light(x, baseY + r * 0.55f - 0.8f, cz, 7f, 1.0f);
    }

    /** Створка двери (распахнутая): толстая доска с рамкой, поворот ry вокруг петли (hx,hz). */
    public void doorLeaf(float hx, float y, float hz, float w, float h, float ry, int color) {
        m.identity();
        m.push().translate(hx, y, hz).rotY(ry);
        Shapes.box(m, 0, 0, -0.06f, w, h, 0.06f, color, Material.WOOD);
        for (int i = 0; i < 4; i++) {
            float yy = 0.3f + i * (h - 0.6f) / 3;
            Shapes.box(m, 0.05f, yy, -0.09f, w - 0.05f, yy + 0.08f, 0.09f, MapBuilder.shade(color, 0.75f), Material.WOOD_DARK);
        }
        Shapes.box(m, 0.05f, 0.1f, -0.085f, 0.12f, h - 0.1f, 0.085f, MapBuilder.shade(color, 0.7f), Material.WOOD_DARK);
        m.pop();
        float c = (float) Math.cos(ry), s = (float) Math.sin(ry);
        float ex = hx + w * c, ez = hz - w * s;
        b.collide(Math.min(hx, ex) - 0.08f, y, Math.min(hz, ez) - 0.08f, Math.max(hx, ex) + 0.08f, y + h, Math.max(hz, ez) + 0.08f, Material.WOOD);
    }

    /** Фонарный столб со светом. */
    public void lampPost(float x, float y, float z) {
        m.identity();
        b.collide(x - 0.12f, y, z - 0.12f, x + 0.12f, y + 3.4f, z + 0.12f, Material.METAL);
        Shapes.cylinder(m, x, y, z, 0.2f, 0.16f, 0.3f, 8, 0x3E3A36, Material.METAL_DARK, true);
        Shapes.cylinder(m, x, y + 0.3f, z, 0.07f, 0.06f, 3.0f, 6, 0x3E3A36, Material.METAL_DARK, false);
        Shapes.cbox(m, x, y + 3.45f, z, 0.32f, 0.4f, 0.32f, Material.LAMP.color, Material.LAMP);
        Shapes.cylinder(m, x, y + 3.65f, z, 0.26f, 0.02f, 0.28f, 4, 0x3E3A36, Material.METAL_DARK, false);
        b.light(x, y + 3.3f, z, 8f, 1.1f);
    }

    /** Гирлянда флажков между двумя точками на высоте. */
    public void bunting(float x0, float z0, float x1, float z1, float y) {
        m.identity();
        int[] cols = {0xE85D50, 0xF3C14B, 0x4E9AC7, 0x6DBB6A, 0xF39BB5};
        float len = MathUtil.dist2(x0, z0, x1, z1);
        int n = Math.max(3, (int) (len / 0.7f));
        for (int i = 0; i < n; i++) {
            float t0 = (float) i / n, t1 = (float) (i + 1) / n;
            float ya = y - (float) Math.sin(Math.PI * t0) * 0.6f, yb = y - (float) Math.sin(Math.PI * t1) * 0.6f;
            float ax = MathUtil.lerp(x0, x1, t0), az = MathUtil.lerp(z0, z1, t0);
            float bx = MathUtil.lerp(x0, x1, t1), bz = MathUtil.lerp(z0, z1, t1);
            m.wind = 0.15f;
            Shapes.box(m, Math.min(ax, bx) - 0.01f, Math.min(ya, yb) - 0.01f, Math.min(az, bz) - 0.01f, Math.max(ax, bx) + 0.01f, Math.max(ya, yb) + 0.01f, Math.max(az, bz) + 0.01f, 0x5A4632, Material.FABRIC);
            m.wind = 0.8f;
            float mx = (ax + bx) / 2, mz = (az + bz) / 2, my = (ya + yb) / 2;
            int c = cols[i % cols.length];
            m.tri(ax, ya, az, mx, my - 0.38f, mz, bx, yb, bz, c, Material.FABRIC);
            m.tri(bx, yb, bz, mx, my - 0.38f, mz, ax, ya, az, MapBuilder.shade(c, 0.85f), Material.FABRIC);
        }
        m.wind = 0;
    }

    /** Ковёр на земле. */
    public void rug(float x0, float z0, float x1, float z1, float y, int c1, int c2) {
        m.identity();
        float yy = y + 0.012f;
        m.quad(x0, yy, z0, x0, yy, z1, x1, yy, z1, x1, yy, z0, c1, Material.CARPET);
        float b = 0.18f;
        m.quad(x0 + b, yy + 0.002f, z0 + b, x0 + b, yy + 0.002f, z1 - b, x1 - b, yy + 0.002f, z1 - b, x1 - b, yy + 0.002f, z0 + b, c2, Material.CARPET);
        float cx = (x0 + x1) / 2, cz = (z0 + z1) / 2, r = Math.min(x1 - x0, z1 - z0) * 0.22f;
        m.quad(cx, yy + 0.004f, cz - r, cx - r, yy + 0.004f, cz, cx, yy + 0.004f, cz + r, cx + r, yy + 0.004f, cz, c1, Material.CARPET);
    }

    /** Потолок-перекрытие с балками (тоннели). */
    public void ceiling(float x0, float z0, float x1, float z1, float y, boolean beamsAlongX) {
        m.identity();
        b.collide(x0, y, z0, x1, y + 0.5f, z1, Material.WOOD);
        // видимая нижняя поверхность разбита на клетки 1 м (для запекания освещения)
        int c = 0x9C7A58;
        for (float x = x0; x < x1 - 0.01f; x += 1f) {
            for (float z = z0; z < z1 - 0.01f; z += 1f) {
                float xe = Math.min(x1, x + 1), ze = Math.min(z1, z + 1);
                m.quad(x, y, z, xe, y, z, xe, y, ze, x, y, ze, c, Material.WOOD);
            }
        }
        int beam = 0x6B4A2E;
        if (beamsAlongX) {
            for (float z = z0 + 1.2f; z < z1 - 0.5f; z += 2.4f) Shapes.box(m, x0, y - 0.3f, z, x1, y, z + 0.25f, beam, Material.WOOD_DARK, Shapes.ALL & ~Shapes.TOP);
        } else {
            for (float x = x0 + 1.2f; x < x1 - 0.5f; x += 2.4f) Shapes.box(m, x, y - 0.3f, z0, x + 0.25f, y, z1, beam, Material.WOOD_DARK, Shapes.ALL & ~Shapes.TOP);
        }
    }

    /** Подвесная лампа (под потолком). */
    public void hangLamp(float x, float y, float z) {
        m.identity();
        Shapes.box(m, x - 0.015f, y - 0.6f, z - 0.015f, x + 0.015f, y, z + 0.015f, 0x2F2B28, Material.METAL_DARK);
        Shapes.cylinder(m, x, y - 0.75f, z, 0.25f, 0.06f, 0.18f, 8, 0x3E3A36, Material.METAL_DARK, false);
        Shapes.sphere(m, x, y - 0.8f, z, 0.11f, 0.11f, 0.11f, 0, Material.LAMP.color, Material.LAMP);
        b.light(x, y - 0.9f, z, 7.5f, 1.15f);
    }

    /** Низкая стенка-укрытие из блоков. */
    public void lowWall(float x0, float z0, float x1, float z1, float y, float h, int color) {
        b.solid(x0, y, z0, x1, y + h, z1, color, Material.BLOCK);
        m.identity();
        Shapes.box(m, x0 - 0.06f, y + h, z0 - 0.06f, x1 + 0.06f, y + h + 0.1f, z1 + 0.06f, MapBuilder.shade(color, 0.88f), Material.BLOCK);
    }

    /** Колодец (укрытие). */
    public void well(float x, float y, float z) {
        m.identity();
        b.collide(x - 1.0f, y, z - 1.0f, x + 1.0f, y + 0.9f, z + 1.0f, Material.BLOCK);
        Shapes.cylinder(m, x, y, z, 1.0f, 1.0f, 0.9f, 12, 0xC9B08E, Material.BLOCK, true);
        Shapes.cylinder(m, x, y + 0.9f, z, 1.05f, 1.05f, 0.12f, 12, 0xB59C7C, Material.BLOCK, true);
        Shapes.cylinder(m, x, y + 1.0f, z, 0.75f, 0.75f, 0.02f, 12, 0x3D5F6E, Material.WATER, true);
        for (int i = 0; i < 2; i++) {
            float px = x + (i == 0 ? -0.9f : 0.85f);
            Shapes.box(m, px, y + 0.9f, z - 0.05f, px + 0.1f, y + 2.4f, z + 0.05f, 0x6B4A2E, Material.WOOD_DARK);
        }
        Shapes.tubeZ(m, x, y + 2.2f, z - 0.1f, z + 0.1f, 0.08f, 6, 0x6B4A2E, Material.WOOD_DARK);
        Shapes.gableX(m, x - 1.2f, z - 0.8f, x + 1.2f, z + 0.8f, y + 2.4f, 0.6f, 0xC56E4E, Material.ROOF);
        Shapes.cylinder(m, x + 0.1f, y + 1.6f, z, 0.14f, 0.16f, 0.25f, 8, 0x8B6A48, Material.WOOD, true);
    }

    /** Повозка с сеном (укрытие). */
    public void cart(float x, float y, float z, float ry) {
        m.identity();
        m.push().translate(x, y, z).rotY(ry);
        Shapes.box(m, -1.2f, 0.5f, -0.7f, 1.2f, 0.62f, 0.7f, 0x8A5A36, Material.WOOD);
        Shapes.box(m, -1.2f, 0.62f, -0.7f, 1.2f, 1.0f, -0.62f, 0x7A5233, Material.WOOD);
        Shapes.box(m, -1.2f, 0.62f, 0.62f, 1.2f, 1.0f, 0.7f, 0x7A5233, Material.WOOD);
        Shapes.box(m, -1.2f, 0.62f, -0.7f, -1.12f, 1.0f, 0.7f, 0x7A5233, Material.WOOD);
        Shapes.bevelBox(m, -1.0f, 0.62f, -0.55f, 1.0f, 1.3f, 0.55f, 0.2f, 0xE0C060, Material.FOLIAGE);
        Shapes.tubeZ(m, 0, 0.45f, -0.85f, -0.72f, 0.45f, 10, 0x6B4A2E, Material.WOOD_DARK);
        Shapes.tubeZ(m, 0, 0.45f, 0.72f, 0.85f, 0.45f, 10, 0x6B4A2E, Material.WOOD_DARK);
        Shapes.box(m, 1.2f, 0.5f, -0.05f, 2.4f, 0.58f, 0.05f, 0x6B4A2E, Material.WOOD_DARK);
        m.pop();
        float c = Math.abs((float) Math.cos(ry)), s = Math.abs((float) Math.sin(ry));
        float hx = 1.2f * c + 0.7f * s, hz = 1.2f * s + 0.7f * c;
        b.collide(x - hx, y, z - hz, x + hx, y + 1.3f, z + hz, Material.WOOD);
    }

    /** Буква-указатель точки на стене (крупная, краской). Плоскость: нормаль +Z, повёрнута ry. */
    public void siteLetter(char letter, float x, float y, float z, float ry, int color) {
        m.identity();
        m.push().translate(x, y, z).rotY(ry);
        float s = 0.9f, t = 0.2f;
        if (letter == 'A') {
            stroke(-s / 2, 0, 0, s, t, color);
            stroke(s / 2, 0, 0, s, t, color);
            m.faceZ(-s * 0.3f, s * 0.42f, s * 0.3f, s * 0.58f, 0.01f, color, Material.PAINT);
        } else {
            m.faceZ(-s / 2, 0, -s / 2 + t, s * 1.4f, 0.01f, color, Material.PAINT);
            for (float yy : new float[]{0, s * 0.62f, s * 1.22f}) m.faceZ(-s / 2, yy, s * 0.25f, yy + t * 0.9f, 0.01f, color, Material.PAINT);
            m.faceZ(s * 0.25f, t * 0.5f, s * 0.45f, s * 0.68f, 0.01f, color, Material.PAINT);
            m.faceZ(s * 0.22f, s * 0.78f, s * 0.42f, s * 1.28f, 0.01f, color, Material.PAINT);
        }
        m.pop();
    }

    private void stroke(float topX, float x0, float y0, float s, float t, int color) {
        // наклонная палка буквы A: от центра-верха к нижнему углу
        float bx = topX, by = 0, tx = 0, ty = s * 1.4f;
        float dx = tx - bx, dy = ty - by, l = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy / l * t / 2, ny = dx / l * t / 2;
        m.quad(bx - nx, by - ny, 0.01f, tx - nx, ty - ny, 0.01f, tx + nx, ty + ny, 0.01f, bx + nx, by + ny, 0.01f, color, Material.PAINT);
    }
}
