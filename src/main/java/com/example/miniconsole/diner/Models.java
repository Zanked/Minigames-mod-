package com.example.miniconsole.diner;

/**
 * Низкополигональные модели из коробок: зайчонок, гости-зверята, бледный незнакомец, Тень (тёмный заяц), еда и посуда.
 * Всё рисуется в динамический Mesh текущего кадра; поза задаётся параметрами (фаза шага, сила шага, «тянется к предмету»).
 */
final class Models {
    private Models() {
    }

    static final int I_NONE = 0;
    static final int I_RAW = 1;
    static final int I_BUN = 2;
    static final int I_BURGER = 3;
    static final int I_SODA = 4;
    static final int I_COFFEE = 5;
    static final int I_BURNT = 6;

    static final int K_BEAR = 0;
    static final int K_DOG = 1;
    static final int K_FOX = 2;
    static final int K_CAT = 3;
    static final int K_STRANGER = 4;

    /** Поза зайца (и Тени). */
    static final class Pose {
        float phase;      // фаза шага, радианы
        float walk;       // 0..1 сила шага
        float run;        // 0..1 бег
        float reach;      // 0..1 лапки вперёд (взаимодействие)
        float carry;      // 0..1 несёт что-то
        float blink;      // >0 — моргнул
        float ear;        // подёргивание ушка
        float headYaw;    // поворот головы относительно тела
        float tilt;       // наклон головы вбок
        float breathe;    // фаза дыхания
        boolean seated;   // сидит: ноги вперёд
    }

    // ------------------------------------------------------------------ зайчонок и Тень
    /**
     * Заяц. shadow = true — Тень: в 1.4 раза выше, почти чёрный, глаза светятся.
     * hands — что в лапках (до двух предметов).
     */
    /** Цвет шубки следующего зайчонка: 0 — обычный, 1 и 2 — напарники в совместной смене. */
    static int coat;
    private static final int[] COAT_FUR = {0, 0xFFD9A878, 0xFF8EA8E0};
    private static final int[] COAT_BELLY = {0, 0xFFF2DCC0, 0xFFD4E0F8};
    private static final int[] COAT_BOW = {0, 0xFF2E9A58, 0xFFE8B028};

    static void bunny(Mesh m, float x, float y, float z, float yaw, Pose p, int h0, int h1, boolean shadow, int alpha) {
        int fur = shadow ? 0xFF1C1822 : Textures.C_BUNNY;
        int belly = shadow ? 0xFF262030 : 0xFFD8D0E2;
        int inner = shadow ? 0xFF3A1E2A : 0xFFE0A0B8;
        int bow = shadow ? 0xFF5A0E10 : 0xFFC81C1C;
        int tail = shadow ? 0xFF2A2430 : 0xFFF0ECF4;
        if (!shadow && coat > 0 && coat < COAT_FUR.length) {
            fur = COAT_FUR[coat];
            belly = COAT_BELLY[coat];
            bow = COAT_BOW[coat];
        }
        m.push();
        m.translate(x, y, z);
        m.rotY(yaw);
        if (shadow) {
            m.scale(1.42F);
        }
        m.curAlpha = alpha;
        float sw = (float) Math.sin(p.phase) * (0.55F + 0.25F * p.run) * p.walk;
        float bob = Math.abs((float) Math.cos(p.phase)) * 0.035F * p.walk;
        float lean = p.run * 0.14F;
        // ноги
        m.tex(Textures.WHITE).tint(fur);
        for (int s = -1; s <= 1; s += 2) {
            m.push();
            m.translate(s * 0.1F, 0.24F, 0.0F);
            m.rotX(p.seated ? -1.45F : s * sw);
            m.box(-0.065F, -0.24F, -0.07F, 0.065F, 0.0F, 0.1F);
            m.tint(belly);
            m.box(-0.055F, -0.24F, 0.1F, 0.055F, -0.17F, 0.13F, Mesh.F_ALL & ~Mesh.F_BOTTOM);
            m.tint(fur);
            m.pop();
        }
        m.push();
        m.translate(0.0F, bob, 0.0F);
        m.rotX(lean);
        // тело
        float br = (float) Math.sin(p.breathe) * 0.006F;
        m.box(-0.21F - br, 0.22F, -0.16F - br, 0.21F + br, 0.62F, 0.16F + br);
        m.tint(belly);
        m.box(-0.13F, 0.27F, 0.16F + br, 0.13F, 0.52F, 0.175F + br, Mesh.F_NORTH | Mesh.F_TOP | Mesh.F_BOTTOM | Mesh.F_EAST | Mesh.F_WEST);
        // хвостик
        m.tint(tail);
        m.box(-0.075F, 0.27F, -0.25F, 0.075F, 0.42F, -0.15F);
        // лапки: висят, качаются, тянутся вперёд или держат
        m.tint(fur);
        float armBase = -1.25F * Math.max(p.reach, p.carry * 0.85F);
        for (int s = -1; s <= 1; s += 2) {
            m.push();
            m.translate(s * 0.26F, 0.58F, 0.0F);
            m.rotX(armBase - s * sw * (1.0F - p.carry) * 0.9F);
            m.rotZ(s * (0.12F + 0.1F * p.carry));
            m.box(-0.055F, -0.3F, -0.055F, 0.055F, 0.0F, 0.055F);
            m.tint(belly);
            m.box(-0.05F, -0.34F, -0.05F, 0.05F, -0.3F, 0.05F);
            m.tint(fur);
            m.pop();
        }
        // бабочка
        m.tint(bow);
        m.box(-0.12F, 0.565F, 0.16F, -0.025F, 0.665F, 0.2F);
        m.box(0.025F, 0.565F, 0.16F, 0.12F, 0.665F, 0.2F);
        m.tint(shadow ? 0xFF3A0808 : 0xFF8A1010);
        m.box(-0.03F, 0.59F, 0.16F, 0.03F, 0.64F, 0.21F);
        // голова
        m.push();
        m.translate(0.0F, 0.62F, 0.0F);
        m.rotY(p.headYaw);
        m.rotZ(p.tilt);
        Tex face = shadow ? Textures.FACE_SHADOW : (p.blink > 0.0F ? Textures.FACE_BLINK : Textures.FACE_BUNNY);
        m.tint(fur);
        m.box(-0.23F, 0.0F, -0.19F, 0.23F, 0.4F, 0.19F, Mesh.F_ALL & ~Mesh.F_NORTH);
        if (shadow) {
            int keep = m.curFlags;
            m.flags(keep | Mesh.EMIT).tint(0xFFFFFFFF);
            m.box(-0.23F, 0.0F, -0.19F, 0.23F, 0.4F, 0.19F, Mesh.F_NORTH, face, Mesh.F_NORTH);
            m.flags(keep);
        } else {
            m.tint(coat > 0 && coat < COAT_FUR.length ? COAT_BELLY[coat] : 0xFFFFFFFF);
            m.box(-0.23F, 0.0F, -0.19F, 0.23F, 0.4F, 0.19F, Mesh.F_NORTH, face, Mesh.F_NORTH);
        }
        // щёчки-мордочка
        m.tint(belly);
        m.box(-0.1F, 0.06F, 0.19F, 0.1F, 0.16F, 0.23F, Mesh.F_ALL & ~Mesh.F_SOUTH);
        // уши
        for (int s = -1; s <= 1; s += 2) {
            m.push();
            m.translate(s * 0.11F, 0.38F, 0.0F);
            float twitch = s > 0 ? p.ear : 0.0F;
            m.rotZ(-s * (shadow ? 0.05F : 0.14F));
            m.rotX(-0.12F - twitch - bob * 2.0F + (shadow && s < 0 ? 0.5F : 0.0F));
            m.tint(fur);
            m.box(-0.055F, 0.0F, -0.035F, 0.055F, shadow ? 0.5F : 0.44F, 0.035F);
            m.tint(inner);
            m.box(-0.03F, 0.05F, 0.035F, 0.03F, shadow ? 0.44F : 0.38F, 0.045F, Mesh.F_NORTH);
            m.pop();
        }
        m.pop();
        // что в лапках
        if (h0 != I_NONE || h1 != I_NONE) {
            float hz = 0.36F;
            float hy = 0.42F;
            if (h0 != I_NONE && h1 != I_NONE) {
                item(m, h0, -0.11F, hy, hz, 0.0F, alpha);
                item(m, h1, 0.11F, hy, hz, 0.0F, alpha);
            } else {
                item(m, h0 != I_NONE ? h0 : h1, 0.0F, hy, hz, 0.0F, alpha);
            }
        }
        m.pop();
        m.pop();
        m.curAlpha = 16;
    }

    // ------------------------------------------------------------------ гости
    private static final int[] COATS = {0xFF3A4A6A, 0xFF5A3A2A, 0xFF2E4A3A, 0xFF6A5A3A, 0xFF4A2E4A, 0xFF5A5A60};
    private static final int[] PANTS = {0xFF2A2A30, 0xFF3A3028, 0xFF242A34};

    /**
     * Гость-зверёк ростом около 1.7 м. seated — сидит (ноги вперёд). headYaw — поворот головы (незнакомец следит за тобой).
     */
    static void guest(Mesh m, int kind, int look, float x, float y, float z, float yaw, float phase, float walk, boolean seated,
                      float headYaw, int alpha) {
        guest(m, kind, look, x, y, z, yaw, phase, walk, seated, headYaw, alpha, 0);
    }

    /** tell — признак «не того» гостя (Lore.TELL_*): светящиеся глаза, жуткая улыбка, голова назад, третье ухо, длинные руки. */
    static void guest(Mesh m, int kind, int look, float x, float y, float z, float yaw, float phase, float walk, boolean seated,
                      float headYaw, int alpha, int tell) {
        int fur;
        Tex face;
        switch (kind) {
            case K_BEAR -> {
                fur = Textures.C_BEAR;
                face = Textures.FACE_BEAR;
            }
            case K_DOG -> {
                fur = Textures.C_DOG;
                face = Textures.FACE_DOG;
            }
            case K_FOX -> {
                fur = Textures.C_FOX;
                face = Textures.FACE_FOX;
            }
            case K_CAT -> {
                fur = Textures.C_CAT;
                face = Textures.FACE_CAT;
            }
            default -> {
                fur = Textures.C_BLANK;
                face = Textures.FACE_BLANK;
            }
        }
        boolean stranger = kind == K_STRANGER;
        int coat = stranger ? 0xFF4A4A4E : COATS[Math.floorMod(look, COATS.length)];
        int pants = stranger ? 0xFF2E2E32 : PANTS[Math.floorMod(look / 2, PANTS.length)];
        float tall = stranger ? 1.12F : 1.0F;
        m.push();
        m.translate(x, y, z);
        m.rotY(yaw);
        m.curAlpha = alpha;
        float sw = (float) Math.sin(phase) * 0.5F * walk;
        float hip = seated ? 0.47F : 0.85F * tall;
        float bob = seated ? 0.0F : Math.abs((float) Math.cos(phase)) * 0.03F * walk;
        // ноги
        m.tex(Textures.WHITE);
        for (int s = -1; s <= 1; s += 2) {
            m.push();
            m.translate(s * 0.11F, hip, 0.0F);
            if (seated) {
                m.rotX(-1.45F);
                m.tint(pants);
                m.box(-0.08F, -0.45F, -0.08F, 0.08F, 0.0F, 0.08F);
                m.translate(0.0F, -0.45F, 0.0F);
                m.rotX(1.45F);
                m.box(-0.075F, -0.42F, -0.07F, 0.075F, 0.0F, 0.07F);
                m.tint(0xFF141214);
                m.box(-0.08F, -0.47F, -0.08F, 0.08F, -0.42F, 0.12F);
            } else {
                m.rotX(s * sw);
                m.tint(pants);
                m.box(-0.08F, -hip + 0.08F, -0.08F, 0.08F, 0.0F, 0.08F);
                m.tint(0xFF141214);
                m.box(-0.085F, -hip, -0.09F, 0.085F, -hip + 0.08F, 0.13F);
            }
            m.pop();
        }
        m.push();
        m.translate(0.0F, hip + bob, 0.0F);
        // туловище
        m.tint(coat);
        float th = 0.6F * tall;
        m.box(-0.24F, 0.0F, -0.14F, 0.24F, th, 0.14F);
        m.tint(stranger ? 0xFFD8D8D8 : 0xFFC8C0B0);
        m.box(-0.06F, th - 0.22F, 0.14F, 0.06F, th - 0.02F, 0.15F, Mesh.F_NORTH);
        // руки
        for (int s = -1; s <= 1; s += 2) {
            m.push();
            m.translate(s * 0.3F, th - 0.04F, 0.0F);
            m.rotX(seated ? -0.9F : -s * sw);
            m.rotZ(s * 0.05F);
            float arm = tell == Lore.TELL_ARMS ? 1.55F : 1.0F;
            m.tint(coat);
            m.box(-0.065F, -0.52F * tall * arm, -0.065F, 0.065F, 0.0F, 0.065F);
            m.tint(fur);
            m.box(-0.055F, -0.6F * tall * arm, -0.055F, 0.055F, -0.52F * tall * arm, 0.055F);
            m.pop();
        }
        // голова
        m.push();
        m.translate(0.0F, th, 0.0F);
        m.rotY(headYaw);
        float hs = stranger ? 0.4F : 0.34F;
        m.tint(fur);
        m.box(-0.17F, 0.0F, -0.16F, 0.17F, hs, 0.18F, Mesh.F_ALL & ~Mesh.F_NORTH);
        m.tint(0xFFFFFFFF);
        m.box(-0.17F, 0.0F, -0.16F, 0.17F, hs, 0.18F, Mesh.F_NORTH, face, Mesh.F_NORTH);
        m.tint(fur);
        switch (kind) {
            case K_BEAR -> {
                m.box(-0.18F, 0.3F, -0.04F, -0.08F, 0.4F, 0.04F);
                m.box(0.08F, 0.3F, -0.04F, 0.18F, 0.4F, 0.04F);
                m.tint(0xFFA07858);
                m.box(-0.07F, 0.05F, 0.18F, 0.07F, 0.14F, 0.25F);
            }
            case K_DOG -> {
                m.tint(0xFF8A5A32);
                m.box(-0.22F, 0.06F, -0.06F, -0.16F, 0.32F, 0.06F);
                m.box(0.16F, 0.06F, -0.06F, 0.22F, 0.32F, 0.06F);
                m.tint(0xFFE8D0A8);
                m.box(-0.07F, 0.04F, 0.18F, 0.07F, 0.14F, 0.27F);
                m.tint(0xFF1A1010);
                m.box(-0.03F, 0.11F, 0.27F, 0.03F, 0.15F, 0.29F);
            }
            case K_FOX -> {
                m.box(-0.17F, 0.32F, -0.03F, -0.07F, 0.5F, 0.03F);
                m.box(0.07F, 0.32F, -0.03F, 0.17F, 0.5F, 0.03F);
                m.tint(0xFFF0E6D8);
                m.box(-0.06F, 0.03F, 0.18F, 0.06F, 0.12F, 0.3F);
                m.tint(0xFF1A1010);
                m.box(-0.025F, 0.09F, 0.3F, 0.025F, 0.13F, 0.32F);
            }
            case K_CAT -> {
                m.box(-0.16F, 0.32F, -0.03F, -0.08F, 0.45F, 0.03F);
                m.box(0.08F, 0.32F, -0.03F, 0.16F, 0.45F, 0.03F);
            }
            default -> {
            }
        }
        if (tell == Lore.TELL_EAR) {
            m.tint(fur);
            m.box(-0.04F, hs - 0.04F, -0.03F, 0.04F, hs + 0.16F, 0.03F);
        } else if (tell == Lore.TELL_GRIN) {
            // улыбка от уха до уха — поверх морды (у лиса, пса и медведя морда выступает вперёд)
            float gz = kind == K_FOX ? 0.301F : kind == K_DOG ? 0.271F : kind == K_BEAR ? 0.251F : 0.181F;
            m.tint(0xFF0A0606);
            m.box(-0.17F, 0.035F, gz, 0.17F, 0.105F, gz + 0.014F, Mesh.F_NORTH);
            m.tint(0xFFE8E0D0);
            for (int i = 0; i < 7; i++) {
                float tx = -0.155F + i * 0.046F;
                m.box(tx, 0.08F, gz + 0.014F, tx + 0.024F, 0.105F, gz + 0.017F, Mesh.F_NORTH);
                m.box(tx + 0.012F, 0.035F, gz + 0.014F, tx + 0.034F, 0.055F, gz + 0.017F, Mesh.F_NORTH);
            }
        } else if (tell == Lore.TELL_EYES) {
            int keep = m.curFlags;
            m.flags(keep | Mesh.EMIT).tint(0xFFFF2020);
            m.box(-0.11F, 0.19F, 0.181F, -0.05F, 0.245F, 0.195F, Mesh.F_NORTH);
            m.box(0.05F, 0.19F, 0.181F, 0.11F, 0.245F, 0.195F, Mesh.F_NORTH);
            m.flags(keep);
        }
        m.pop();
        m.pop();
        m.pop();
        m.curAlpha = 16;
    }

    // ------------------------------------------------------------------ еда и посуда
    /** Предмет в локальных координатах текущей матрицы (центр низа в x, y, z). doneness: для котлеты на гриле 0..1..2. */
    static void item(Mesh m, int id, float x, float y, float z, float doneness, int alpha) {
        m.push();
        m.translate(x, y, z);
        m.curAlpha = alpha;
        m.tex(Textures.WHITE);
        switch (id) {
            case I_RAW -> {
                m.tint(patty(doneness));
                m.box(-0.075F, 0.0F, -0.075F, 0.075F, 0.03F, 0.075F);
            }
            case I_BURNT -> {
                m.tint(0xFF1A1210);
                m.box(-0.07F, 0.0F, -0.07F, 0.07F, 0.028F, 0.07F);
            }
            case I_BUN -> {
                m.tint(0xFFC8883C);
                m.box(-0.08F, 0.0F, -0.08F, 0.08F, 0.04F, 0.08F);
                m.tint(0xFFD89A48);
                m.box(-0.075F, 0.05F, -0.075F, 0.075F, 0.1F, 0.075F);
            }
            case I_BURGER -> {
                m.tint(0xFFC8883C);
                m.box(-0.08F, 0.0F, -0.08F, 0.08F, 0.035F, 0.08F);
                m.tint(0xFF4A2618);
                m.box(-0.085F, 0.035F, -0.085F, 0.085F, 0.065F, 0.085F);
                m.tint(0xFFD8B830);
                m.box(-0.082F, 0.065F, -0.082F, 0.082F, 0.072F, 0.082F);
                m.tint(0xFF58A038);
                m.box(-0.088F, 0.072F, -0.088F, 0.088F, 0.08F, 0.088F);
                m.tint(0xFFD89A48);
                m.box(-0.08F, 0.08F, -0.08F, 0.08F, 0.13F, 0.08F);
                m.box(-0.06F, 0.13F, -0.06F, 0.06F, 0.15F, 0.06F);
            }
            case I_SODA -> {
                m.tint(0xFFC02828);
                m.box(-0.045F, 0.0F, -0.045F, 0.045F, 0.16F, 0.045F);
                m.tint(0xFFE8E4E0);
                m.box(-0.047F, 0.06F, -0.047F, 0.047F, 0.1F, 0.047F, Mesh.F_ALL & ~(Mesh.F_TOP | Mesh.F_BOTTOM));
                m.box(-0.05F, 0.16F, -0.05F, 0.05F, 0.175F, 0.05F);
                m.tint(0xFFF0F0F0);
                m.box(0.0F, 0.175F, -0.008F, 0.016F, 0.27F, 0.008F);
            }
            case I_COFFEE -> {
                m.tint(0xFFE8E4DC);
                m.box(-0.045F, 0.0F, -0.045F, 0.045F, 0.1F, 0.045F);
                m.box(0.045F, 0.025F, -0.012F, 0.075F, 0.08F, 0.012F);
                m.tint(0xFF3A2014);
                m.box(-0.04F, 0.1F, -0.04F, 0.04F, 0.101F, 0.04F, Mesh.F_TOP);
            }
            default -> {
            }
        }
        m.curAlpha = 16;
        m.pop();
    }

    /** Цвет котлеты: сырая розовая -> румяная -> угли. */
    static int patty(float d) {
        if (d < 1.0F) {
            return Textures.mix(0xFFD07A86, 0xFF6A3420, d);
        }
        return Textures.mix(0xFF6A3420, 0xFF1A1210, Math.min(1.0F, (d - 1.0F)));
    }

    /** Грязная посуда на столе: тарелка с крошками, мятая салфетка, пустой стакан. */
    static void dishes(Mesh m, float x, float y, float z, int seed) {
        m.push();
        m.translate(x, y, z);
        m.rotY(seed * 0.7F);
        m.tex(Textures.WHITE).tint(0xFFE8E4DC);
        m.box(-0.13F, 0.0F, -0.13F, 0.13F, 0.015F, 0.13F);
        m.tint(0xFF8A5A2A);
        m.box(-0.06F, 0.015F, -0.03F, -0.02F, 0.03F, 0.01F);
        m.box(0.02F, 0.015F, 0.04F, 0.05F, 0.028F, 0.07F);
        m.tint(0xFFD8D4CC);
        m.box(0.15F, 0.0F, -0.2F, 0.24F, 0.05F, -0.1F);
        m.tint(0xFFC02828);
        m.box(-0.24F, 0.0F, 0.1F, -0.16F, 0.15F, 0.18F);
        m.pop();
    }

    /** Кетчуп, горчица и салфетница (по ним видно, что «вещи двигаются»). */
    static void condiments(Mesh m, float x, float y, float z) {
        m.tex(Textures.METAL).tint(0xFFB0B0B8);
        m.box(x - 0.06F, y, z - 0.03F, x + 0.06F, y + 0.1F, z + 0.03F);
        m.tex(Textures.WHITE).tint(0xFFB01E1E);
        m.box(x - 0.13F, y, z - 0.025F, x - 0.08F, y + 0.15F, z + 0.025F);
        m.tint(0xFFD8B020);
        m.box(x + 0.08F, y, z - 0.025F, x + 0.13F, y + 0.15F, z + 0.025F);
    }

    /** Записка: листок на поверхности и мигающая искорка над ним. */
    static void note(Mesh m, float x, float y, float z, float yaw, float glint) {
        m.push();
        m.translate(x, y, z);
        m.rotY(yaw);
        Tex keepT = m.curTex;
        m.tex(Textures.PAPER).tint(0xFFFFFFFF);
        m.box(-0.1F, 0.0F, -0.13F, 0.1F, 0.006F, 0.13F, Mesh.F_TOP, Textures.PAPER, Mesh.F_TOP);
        if (glint > 0.0F) {
            int keep = m.curFlags;
            m.flags(Mesh.EMIT).tex(Textures.WHITE).tint(Textures.mix(0xFF000000, 0xFFFFF0C0, glint));
            m.translate(0.0F, 0.25F + glint * 0.03F, 0.0F);
            m.rotY(glint * 3.0F);
            m.box(-0.025F, -0.025F, -0.025F, 0.025F, 0.025F, 0.025F);
            m.flags(keep);
        }
        m.curTex = keepT;
        m.pop();
    }

    /** Мягкая тень под персонажем: тёмный квадрат «ситом». */
    static void blob(Mesh m, float x, float z, float r, float y) {
        int keepF = m.curFlags;
        m.tex(Textures.WHITE).tint(0xFF000000).flags(Raster.CULL);
        m.curAlpha = 8;
        m.quad(x - r, y, z - r, 0, 0, x - r, y, z + r, 0, 0, x + r, y, z + r, 0, 0, x + r, y, z - r, 0, 0);
        m.curAlpha = 5;
        float r2 = r * 1.35F;
        m.quad(x - r2, y - 0.002F, z - r2, 0, 0, x - r2, y - 0.002F, z + r2, 0, 0, x + r2, y - 0.002F, z + r2, 0, 0, x + r2, y - 0.002F, z - r2, 0, 0);
        m.curAlpha = 16;
        m.flags(keepF);
    }

    /** Голова костюма зайца на полке подсобки (поворачивается к тебе, когда не смотришь). */
    static void costumeHead(Mesh m, float x, float y, float z, float yaw) {
        m.push();
        m.translate(x, y, z);
        m.rotY(yaw);
        m.tex(Textures.WHITE).tint(0xFF8A8098);
        m.box(-0.2F, 0.0F, -0.18F, 0.2F, 0.36F, 0.18F, Mesh.F_ALL & ~Mesh.F_NORTH);
        m.tint(0xFFFFFFFF);
        m.box(-0.2F, 0.0F, -0.18F, 0.2F, 0.36F, 0.18F, Mesh.F_NORTH, Textures.FACE_COSTUME, Mesh.F_NORTH);
        m.tint(0xFF8A8098);
        m.push();
        m.translate(-0.09F, 0.34F, 0.0F);
        m.rotZ(0.6F);
        m.box(-0.045F, 0.0F, -0.03F, 0.045F, 0.36F, 0.03F);
        m.pop();
        m.push();
        m.translate(0.09F, 0.34F, 0.0F);
        m.rotZ(-0.1F);
        m.box(-0.045F, 0.0F, -0.03F, 0.045F, 0.4F, 0.03F);
        m.pop();
        m.pop();
    }
}
