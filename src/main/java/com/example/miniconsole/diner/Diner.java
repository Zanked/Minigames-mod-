package com.example.miniconsole.diner;

/**
 * Забегаловка BUNNY'S DINER: раскладка (метры), статичная геометрия, лампы и стены для столкновений.
 * <pre>
 *  z=13  ┌──────────── улица ────────────┐   ┌подсобка┐
 *  z=10  │ часы  НЕОН   [окна окна окна]  │дв │   EXIT │
 *        │ ▓холод                 T0  T1  │   │        │
 *        │ ▓газ   ║касса║                │   вход ->   (x=14, z 1.6..3.0)
 *        │ ▓ГРИЛЬ ║     ║       T2  T3    │
 *        │ ▓булки ║кофе ║                │
 *  z=0   └─кухня──┘проход──── зал ───────┘
 *        x=0     x=3.4..4.1              x=14
 * </pre>
 */
final class Diner {
    // ---- зал и кухня
    static final float HALL_W = 14.0F;
    static final float HALL_D = 10.0F;
    static final float HALL_H = 3.2F;
    static final float KITCHEN_X = 3.4F;
    // ---- подсобка
    static final float BX0 = 11.0F;
    static final float BX1 = 14.0F;
    static final float BZ1 = 13.0F;
    static final float BH = 2.8F;
    static final float DOOR_X0 = 12.0F;
    static final float DOOR_X1 = 13.0F;
    static final float DOOR_H = 2.2F;
    // ---- окна и вход
    static final float WIN_X0 = 7.4F;
    static final float WIN_X1 = 10.6F;
    static final float WIN_Y0 = 0.95F;
    static final float WIN_Y1 = 2.35F;
    static final float ENT_Z0 = 1.6F;
    static final float ENT_Z1 = 3.0F;
    static final float ENT_H = 2.3F;

    /** Столики (центры). У каждого две скамьи по бокам: x - 0.85 и x + 0.85. */
    static final float[][] TABLES = {{6.9F, 7.8F}, {10.3F, 7.8F}, {6.9F, 4.6F}, {10.3F, 4.6F}};
    static final float AISLE_Z = 6.2F;   // средний проход между рядами столиков
    static final float AISLE_X = 8.6F;   // проход между колонками

    // ---- точки работы
    static final float[] REGISTER = {3.75F, 6.5F};
    static final float[] REG_CUSTOMER = {4.75F, 6.5F};
    static final float[] FRIDGE = {0.9F, 9.05F};
    static final float[] GRILL = {0.75F, 5.6F};
    static final float[] BUNS = {0.75F, 3.8F};
    static final float[] SODA = {0.75F, 7.15F};
    static final float[] COFFEE = {3.7F, 3.2F};
    static final float[] TRASH = {2.6F, 9.55F};
    static final float[] FUSE = {13.05F, 12.9F};
    /** Телефон и лист правил на задней стене кухни (между холодильником и мусоркой). */
    static final float[] PHONE = {1.6F, 9.35F};
    static final float[] DOORWAY = {12.5F, 10.25F};
    static final float[] DOOR_OUT = {16.2F, 2.3F};
    static final float[] DOOR_IN = {13.2F, 2.3F};

    // ---- лампы (номера в массиве lights)
    static final int L_KITCHEN = 0;
    static final int L_HALL1 = 1;
    static final int L_HALL2 = 2;
    static final int L_HALL3 = 3;
    static final int L_BACK = 4;
    static final int L_NEON = 5;
    static final int L_EXIT = 6;
    static final int L_GRILL = 7;
    static final int L_STREET = 8;
    static final int L_STREET2 = 9;

    static final int Z_HALL = 0;
    static final int Z_BACK = 1;
    static final int Z_OUT = 2;

    final Mesh mesh = new Mesh();
    final Mesh.Light[] lights;
    /** Треугольники, у которых меняется картинка по сюжету (фото, меню, небо). */
    int photoT0;
    int photoT1;
    int menuT0;
    int menuT1;
    int skyT0;
    int skyT1;

    /** Препятствия для зайчонка (x0, z0, x1, z1). */
    static final float[][] SOLIDS = {
            {3.4F, 2.6F, 4.1F, 10.0F},     // стойка
            {3.3F, 0.0F, 4.1F, 1.2F},      // шкаф у прохода
            {0.0F, 3.0F, 0.75F, 8.0F},     // задний стол с грилем
            {0.0F, 8.4F, 0.9F, 9.7F},      // холодильник
            {2.35F, 9.3F, 2.85F, 9.8F},    // мусорка
            {0.0F, 0.0F, 0.6F, 2.4F},      // полки в углу кухни
            {5.75F, 7.15F, 8.05F, 8.45F}, {9.15F, 7.15F, 11.45F, 8.45F}, {5.75F, 3.95F, 8.05F, 5.25F}, {9.15F, 3.95F, 11.45F, 5.25F},
            {13.45F, 10.3F, 14.0F, 12.4F}, // полки подсобки
            {11.0F, 10.6F, 11.5F, 12.9F},
            {11.7F, 12.35F, 12.15F, 12.8F} // ведро
    };
    /** Высота каждого препятствия из SOLIDS (для камеры: сквозь низкое она пролетает сверху). */
    private static final float[] SOLID_H = {1.0F, 1.65F, 1.0F, 2.05F, 0.8F, 2.45F, 1.25F, 1.25F, 1.25F, 1.25F, 2.05F, 1.2F, 1.45F};

    Diner() {
        Textures.build();
        lights = new Mesh.Light[]{
                new Mesh.Light(1.8F, 2.9F, 5.8F, 0xFFF0D8, 1.15F, 6.5F, 1),
                new Mesh.Light(6.9F, 2.9F, 6.2F, 0xFFEAD0, 1.1F, 6.5F, 1),
                new Mesh.Light(10.3F, 2.9F, 6.2F, 0xFFEAD0, 1.1F, 6.5F, 1),
                new Mesh.Light(8.6F, 2.9F, 2.0F, 0xFFEAD0, 1.05F, 6.0F, 1),
                new Mesh.Light(12.5F, 2.35F, 11.5F, 0xFFD890, 1.0F, 4.6F, 2),
                new Mesh.Light(5.85F, 2.0F, 9.55F, 0xD060F0, 1.1F, 4.4F, 1),
                new Mesh.Light(12.5F, 2.4F, 9.7F, 0xFF3020, 0.9F, 2.8F, 3),
                new Mesh.Light(0.95F, 1.25F, 5.6F, 0xFF7A30, 1.0F, 2.4F, 1),
                new Mesh.Light(9.0F, 3.6F, 14.5F, 0xFFB060, 1.4F, 7.5F, 4),
                new Mesh.Light(17.5F, 3.6F, 1.0F, 0xFFB060, 1.3F, 7.0F, 4)};
        build();
        mesh.bake(lights);
    }

    // ------------------------------------------------------------------ геометрия
    private void build() {
        Mesh m = mesh;
        m.clear();
        m.flags(Raster.CULL);
        // ---- полы
        m.curZone = Z_HALL;
        m.tex(Textures.KFLOOR).tint(0xFFFFFFFF);
        m.floor(0.0F, 0.0F, KITCHEN_X, HALL_D, 0.0F, true, 1.0F);
        m.tex(Textures.FLOOR);
        m.floor(KITCHEN_X, 0.0F, HALL_W, HALL_D, 0.0F, true, 1.0F);
        m.tex(Textures.CEIL).tint(0xFFB0A8B8);
        m.floor(0.0F, 0.0F, HALL_W, HALL_D, HALL_H, false, 1.0F);
        // ---- стены зала
        hallWallZ(0.0F, 0.0F, HALL_W, true);                      // передняя
        hallWallX(0.0F, 0.0F, HALL_D, true);                      // левая (кухня)
        hallWallX(HALL_W, 0.0F, ENT_Z0, false);                   // правая до входа
        hallWallX(HALL_W, ENT_Z1, HALL_D, false);
        m.tex(Textures.WALL).tint(0xFFFFFFFF);
        m.wallX(HALL_W, ENT_Z0, ENT_Z1, ENT_H, HALL_H, false, 1.0F);
        // задняя стена: окна и проём в подсобку
        hallWallZ(HALL_D, 0.0F, WIN_X0, false);
        hallWallZ(HALL_D, WIN_X1, DOOR_X0, false);
        hallWallZ(HALL_D, DOOR_X1, HALL_W, false);
        m.tex(Textures.WAINS).tint(0xFFFFFFFF);
        m.wallZ(HALL_D, WIN_X0, WIN_X1, 0.0F, 0.85F, false, 1.0F);
        m.tex(Textures.WALL);
        m.wallZ(HALL_D, WIN_X0, WIN_X1, 0.85F, WIN_Y0, false, 1.0F);
        m.wallZ(HALL_D, WIN_X0, WIN_X1, WIN_Y1, HALL_H, false, 1.0F);
        m.wallZ(HALL_D, DOOR_X0, DOOR_X1, DOOR_H, HALL_H, false, 1.0F);
        // ---- окна: рамы, подоконник, стекло-сито
        m.tex(Textures.METAL).tint(0xFF3A3640);
        m.box(WIN_X0 - 0.06F, WIN_Y0 - 0.06F, HALL_D - 0.08F, WIN_X1 + 0.06F, WIN_Y0, HALL_D + 0.02F, Mesh.F_TOP | Mesh.F_SOUTH);
        m.box(WIN_X0 - 0.06F, WIN_Y1, HALL_D - 0.05F, WIN_X1 + 0.06F, WIN_Y1 + 0.06F, HALL_D, Mesh.F_BOTTOM | Mesh.F_SOUTH);
        for (int i = 0; i <= 3; i++) {
            float x = WIN_X0 + (WIN_X1 - WIN_X0) * i / 3.0F;
            m.box(x - 0.04F, WIN_Y0, HALL_D - 0.05F, x + 0.04F, WIN_Y1, HALL_D, Mesh.F_SOUTH | Mesh.F_EAST | Mesh.F_WEST);
        }
        glass(HALL_D, WIN_X0, WIN_X1, WIN_Y0, WIN_Y1);
        // ---- вход: рама и козырёк (створки рисуются динамикой)
        m.tex(Textures.METAL).tint(0xFF3A3640);
        m.box(HALL_W - 0.06F, 0.0F, ENT_Z0 - 0.08F, HALL_W, ENT_H, ENT_Z0, Mesh.F_WEST | Mesh.F_NORTH);
        m.box(HALL_W - 0.06F, 0.0F, ENT_Z1, HALL_W, ENT_H, ENT_Z1 + 0.08F, Mesh.F_WEST | Mesh.F_SOUTH);
        m.box(HALL_W - 0.06F, ENT_H - 0.08F, ENT_Z0, HALL_W, ENT_H, ENT_Z1, Mesh.F_WEST | Mesh.F_BOTTOM);
        // ---- подсобка
        m.curZone = Z_BACK;
        m.tex(Textures.CONCRETE).tint(0xFFFFFFFF);
        m.floor(BX0, HALL_D, BX1, BZ1, 0.0F, true, 1.0F);
        m.floor(DOOR_X0, HALL_D - 0.01F, DOOR_X1, HALL_D + 0.01F, 0.001F, true, 1.0F);
        m.tint(0xFF707070);
        m.floor(BX0, HALL_D, BX1, BZ1, BH, false, 1.0F);
        m.tex(Textures.BRICK).tint(0xFFFFFFFF);
        m.wallZ(HALL_D, BX0, DOOR_X0, 0.0F, BH, true, 1.0F);
        m.wallZ(HALL_D, DOOR_X1, BX1, 0.0F, BH, true, 1.0F);
        m.wallZ(HALL_D, DOOR_X0, DOOR_X1, DOOR_H, BH, true, 1.0F);
        m.wallZ(BZ1, BX0, BX1, 0.0F, BH, false, 1.0F);
        m.wallX(BX0, HALL_D, BZ1, 0.0F, BH, true, 1.0F);
        m.wallX(BX1, HALL_D, BZ1, 0.0F, BH, false, 1.0F);
        // косяки проёма (видны с обеих сторон)
        m.curZone = Z_HALL;
        m.tex(Textures.WOOD).tint(0xFF6A5A50);
        m.box(DOOR_X0 - 0.07F, 0.0F, HALL_D - 0.04F, DOOR_X0, DOOR_H + 0.07F, HALL_D + 0.04F, Mesh.F_SOUTH | Mesh.F_EAST | Mesh.F_NORTH);
        m.box(DOOR_X1, 0.0F, HALL_D - 0.04F, DOOR_X1 + 0.07F, DOOR_H + 0.07F, HALL_D + 0.04F, Mesh.F_SOUTH | Mesh.F_WEST | Mesh.F_NORTH);
        m.box(DOOR_X0, DOOR_H, HALL_D - 0.04F, DOOR_X1, DOOR_H + 0.07F, HALL_D + 0.04F, Mesh.F_SOUTH | Mesh.F_BOTTOM | Mesh.F_NORTH);
        // ---- мебель и техника
        kitchen();
        booths();
        decor();
        backroom();
        outside();
    }

    /** Стена зала по z: обшивка внизу, полоса-шахматка, крашеная часть. */
    private void hallWallZ(float z, float x0, float x1, boolean facePlusZ) {
        Mesh m = mesh;
        m.tex(Textures.WAINS).tint(0xFFFFFFFF);
        m.wallZ(z, x0, x1, 0.0F, 0.85F, facePlusZ, 1.0F);
        m.tex(Textures.BAND);
        float keep = m.tpm;
        m.tpm = 32.0F;
        bandZ(z, x0, x1, facePlusZ);
        m.tpm = keep;
        m.tex(Textures.WALL);
        m.wallZ(z, x0, x1, 1.1F, HALL_H, facePlusZ, 1.0F);
    }

    private void hallWallX(float x, float z0, float z1, boolean facePlusX) {
        Mesh m = mesh;
        m.tex(Textures.WAINS).tint(0xFFFFFFFF);
        m.wallX(x, z0, z1, 0.0F, 0.85F, facePlusX, 1.0F);
        m.tex(Textures.BAND);
        bandX(x, z0, z1, facePlusX);
        m.tex(Textures.WALL);
        m.wallX(x, z0, z1, 1.1F, HALL_H, facePlusX, 1.0F);
    }

    /** Полоса-шахматка: 0.25 м в высоту = 8 текселей (две строки клеток). */
    private void bandZ(float z, float x0, float x1, boolean facePlusZ) {
        Mesh m = mesh;
        float k = 32.0F;
        for (float a = x0; a < x1 - 1.0E-4F; a += 1.0F) {
            float b = Math.min(x1, a + 1.0F);
            if (facePlusZ) {
                m.quad(b, 0.85F, z, -b * k, 8, b, 1.1F, z, -b * k, 0, a, 1.1F, z, -a * k, 0, a, 0.85F, z, -a * k, 8);
            } else {
                m.quad(a, 0.85F, z, a * k, 8, a, 1.1F, z, a * k, 0, b, 1.1F, z, b * k, 0, b, 0.85F, z, b * k, 8);
            }
        }
    }

    private void bandX(float x, float z0, float z1, boolean facePlusX) {
        Mesh m = mesh;
        float k = 32.0F;
        for (float a = z0; a < z1 - 1.0E-4F; a += 1.0F) {
            float b = Math.min(z1, a + 1.0F);
            if (facePlusX) {
                m.quad(x, 0.85F, a, a * k, 8, x, 1.1F, a, a * k, 0, x, 1.1F, b, b * k, 0, x, 0.85F, b, b * k, 8);
            } else {
                m.quad(x, 0.85F, b, -b * k, 8, x, 1.1F, b, -b * k, 0, x, 1.1F, a, -a * k, 0, x, 0.85F, a, -a * k, 8);
            }
        }
    }

    private void glass(float z, float x0, float x1, float y0, float y1) {
        Mesh m = mesh;
        int keepF = m.curFlags;
        m.tex(Textures.WHITE).tint(0xFF2A3A5A).flags(0);
        m.curAlpha = 4;
        m.wallZ(z - 0.01F, x0, x1, y0, y1, false, 1.0F);
        m.curAlpha = 16;
        m.flags(keepF);
    }

    private void kitchen() {
        Mesh m = mesh;
        m.curZone = Z_HALL;
        // стойка: перед в зал, столешница, металл со стороны кухни
        m.tex(Textures.CFRONT).tint(0xFFFFFFFF);
        m.box(KITCHEN_X, 0.0F, 2.6F, 4.1F, 0.9F, HALL_D, Mesh.F_EAST | Mesh.F_SOUTH);
        m.tex(Textures.METAL).tint(0xFF909098);
        m.box(KITCHEN_X, 0.0F, 2.6F, 4.1F, 0.9F, HALL_D, Mesh.F_WEST);
        m.tex(Textures.FORMICA).tint(0xFFFFFFFF);
        m.box(3.33F, 0.9F, 2.55F, 4.17F, 0.96F, HALL_D, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_SOUTH | Mesh.F_BOTTOM);
        m.tex(Textures.METAL).tint(0xFFC0C0C8);
        m.box(4.1F, 0.84F, 2.6F, 4.18F, 0.9F, HALL_D, Mesh.F_EAST | Mesh.F_TOP | Mesh.F_SOUTH);
        // касса
        m.tex(Textures.METAL).tint(0xFF2A2A30);
        m.box(3.5F, 0.96F, 6.22F, 4.0F, 1.16F, 6.78F);
        m.box(3.62F, 1.16F, 6.32F, 3.86F, 1.42F, 6.68F);
        m.flags(Raster.CULL | Mesh.EMIT).tex(Textures.WHITE).tint(0xFF60C890);
        m.box(3.86F, 1.22F, 6.36F, 3.87F, 1.38F, 6.64F, Mesh.F_EAST);
        m.box(3.61F, 1.22F, 6.36F, 3.62F, 1.38F, 6.64F, Mesh.F_WEST);
        m.flags(Raster.CULL);
        // кофеварка на стойке
        m.tex(Textures.METAL).tint(0xFF1E1C20);
        m.box(3.48F, 0.96F, 2.95F, 3.95F, 1.52F, 3.4F);
        m.tex(Textures.WHITE).tint(0xFF5A3A26);
        m.box(3.55F, 0.98F, 3.05F, 3.85F, 1.18F, 3.3F);
        m.flags(Raster.CULL | Mesh.EMIT).tint(0xFFFF2A20);
        m.box(3.95F, 1.42F, 3.15F, 3.96F, 1.46F, 3.2F, Mesh.F_EAST);
        m.flags(Raster.CULL);
        // салфетки и соусы на стойке
        m.tex(Textures.METAL).tint(0xFFB0B0B8);
        m.box(3.7F, 0.96F, 8.2F, 3.9F, 1.1F, 8.35F);
        m.tex(Textures.WHITE).tint(0xFFB02020);
        m.box(3.72F, 0.96F, 8.5F, 3.78F, 1.14F, 8.56F);
        m.tint(0xFFD8B020);
        m.box(3.82F, 0.96F, 8.5F, 3.88F, 1.14F, 8.56F);
        // шкаф у прохода
        m.tex(Textures.WOOD).tint(0xFFFFFFFF);
        m.box(3.3F, 0.0F, 0.0F, 4.1F, 1.6F, 1.2F, Mesh.F_ALL & ~Mesh.F_BOTTOM);
        // задний стол
        m.tex(Textures.METAL).tint(0xFF9A9CA2);
        m.box(0.0F, 0.0F, 3.0F, 0.75F, 0.88F, 8.0F, Mesh.F_EAST | Mesh.F_SOUTH | Mesh.F_NORTH);
        m.tex(Textures.FORMICA).tint(0xFFD0D0D0);
        m.box(0.0F, 0.88F, 3.0F, 0.78F, 0.92F, 8.0F, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_SOUTH | Mesh.F_NORTH);
        // булочки: поднос и стопка
        m.tex(Textures.METAL).tint(0xFF6A6A70);
        m.box(0.12F, 0.92F, 3.3F, 0.68F, 0.96F, 4.3F);
        m.tex(Textures.WHITE).tint(0xFFC8883C);
        for (int i = 0; i < 4; i++) {
            float z = 3.42F + i * 0.22F;
            m.box(0.22F, 0.96F, z, 0.4F, 1.04F, z + 0.17F);
            m.box(0.44F, 0.96F, z, 0.62F, 1.04F, z + 0.17F);
        }
        // гриль: корпус, решётка, вытяжка
        m.tex(Textures.METAL).tint(0xFF3A3A40);
        m.box(0.05F, 0.92F, 4.8F, 0.76F, 1.0F, 6.4F, Mesh.F_EAST | Mesh.F_SOUTH | Mesh.F_NORTH);
        m.tex(Textures.GRATE).tint(0xFFFFFFFF);
        m.box(0.08F, 1.0F, 4.85F, 0.73F, 1.01F, 6.35F, Mesh.F_TOP);
        m.tex(Textures.METAL).tint(0xFF808088);
        m.box(0.0F, 2.05F, 4.7F, 0.9F, 2.45F, 6.5F, Mesh.F_EAST | Mesh.F_BOTTOM | Mesh.F_SOUTH | Mesh.F_NORTH);
        m.box(0.0F, 2.45F, 5.3F, 0.4F, HALL_H, 5.9F, Mesh.F_EAST | Mesh.F_SOUTH | Mesh.F_NORTH);
        // автомат с газировкой
        m.tex(Textures.WHITE).tint(0xFF7A1618);
        m.box(0.05F, 0.92F, 6.65F, 0.7F, 1.78F, 7.65F, Mesh.F_TOP | Mesh.F_SOUTH | Mesh.F_NORTH);
        m.box(0.05F, 0.92F, 6.65F, 0.7F, 1.78F, 7.65F, Mesh.F_EAST, Textures.SODA, Mesh.F_EAST);
        // холодильник
        m.tex(Textures.FRIDGE).tint(0xFFFFFFFF);
        m.box(0.0F, 0.0F, 8.4F, 0.9F, 2.0F, 9.7F, Mesh.F_EAST | Mesh.F_TOP | Mesh.F_SOUTH | Mesh.F_NORTH);
        m.tex(Textures.METAL).tint(0xFFC8C8D0);
        m.box(0.9F, 0.9F, 8.5F, 0.95F, 1.6F, 8.56F);
        // мусорка
        m.tex(Textures.METAL).tint(0xFF3E4A40);
        m.box(2.35F, 0.0F, 9.3F, 2.85F, 0.7F, 9.8F);
        m.tint(0xFF2A322C);
        m.box(2.32F, 0.7F, 9.27F, 2.88F, 0.75F, 9.83F, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_SOUTH);
        // полки в углу кухни
        m.tex(Textures.WOOD).tint(0xFFB0A090);
        for (int i = 0; i < 4; i++) {
            float y = 0.3F + i * 0.55F;
            m.box(0.0F, y, 0.0F, 0.6F, y + 0.05F, 2.4F, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_BOTTOM | Mesh.F_NORTH);
        }
        m.tex(Textures.CARDBOARD).tint(0xFFFFFFFF);
        m.box(0.05F, 0.35F, 0.2F, 0.5F, 0.75F, 0.8F);
        m.box(0.05F, 0.9F, 1.0F, 0.5F, 1.25F, 1.7F);
        m.box(0.05F, 1.45F, 0.3F, 0.5F, 1.75F, 0.9F);
        m.tex(Textures.WHITE).tint(0xFFE8E4DC);
        for (int i = 0; i < 5; i++) {
            m.box(0.1F, 2.0F, 1.2F + i * 0.2F, 0.4F, 2.02F + i * 0.0F + 0.06F, 1.35F + i * 0.2F);
        }
    }

    private void booths() {
        Mesh m = mesh;
        for (float[] t : TABLES) {
            float cx = t[0];
            float cz = t[1];
            // стол
            m.tex(Textures.TABLE).tint(0xFFFFFFFF);
            m.box(cx - 0.45F, 0.72F, cz - 0.6F, cx + 0.45F, 0.78F, cz + 0.6F, Mesh.F_TOP | Mesh.F_BOTTOM);
            m.tex(Textures.METAL).tint(0xFFC8C8D0);
            m.box(cx - 0.46F, 0.72F, cz - 0.61F, cx + 0.46F, 0.78F, cz + 0.61F, Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
            m.tint(0xFF6A6A70);
            m.box(cx - 0.05F, 0.0F, cz - 0.05F, cx + 0.05F, 0.72F, cz + 0.05F, Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
            m.box(cx - 0.25F, 0.0F, cz - 0.25F, cx + 0.25F, 0.04F, cz + 0.25F, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
            // скамьи
            for (int s = -1; s <= 1; s += 2) {
                float in = cx + s * 0.55F;
                float out = cx + s * 1.15F;
                float x0 = Math.min(in, out);
                float x1 = Math.max(in, out);
                m.tex(Textures.WOOD).tint(0xFF6A5A54);
                m.box(x0, 0.0F, cz - 0.65F, x1, 0.36F, cz + 0.65F, Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
                m.tex(Textures.VINYL).tint(0xFFFFFFFF);
                m.box(x0, 0.36F, cz - 0.65F, x1, 0.47F, cz + 0.65F, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
                float bx0 = s < 0 ? x0 : x1 - 0.16F;
                float bx1 = s < 0 ? x0 + 0.16F : x1;
                m.box(bx0, 0.47F, cz - 0.65F, bx1, 1.2F, cz + 0.65F);
            }
        }
    }

    private void decor() {
        Mesh m = mesh;
        // неон на задней стене
        m.flags(Raster.CULL | Raster.CUTOUT | Mesh.EMIT).tint(0xFFFFFFFF);
        m.curLamp = L_NEON;
        m.picZ(Textures.NEON, HALL_D - 0.02F, 4.4F, 7.25F, 1.6F, 2.31F, false);
        m.curLamp = -1;
        // табличка OPEN в окне
        m.flags(Raster.CULL | Mesh.EMIT);
        m.picZ(Textures.OPEN_SIGN, HALL_D - 0.06F, 9.75F, 10.4F, 1.85F, 2.18F, false);
        // EXIT над проёмом
        m.curLamp = L_EXIT;
        m.picZ(Textures.EXIT, HALL_D - 0.08F, 12.2F, 12.8F, 2.3F, 2.6F, false);
        m.curLamp = -1;
        m.flags(Raster.CULL).tex(Textures.METAL).tint(0xFF1A1A1E);
        m.box(12.18F, 2.28F, HALL_D - 0.07F, 12.82F, 2.62F, HALL_D, Mesh.F_TOP | Mesh.F_BOTTOM | Mesh.F_EAST | Mesh.F_WEST);
        // меню над стойкой (смотрят в зал), подложка
        m.tex(Textures.WOOD).tint(0xFF2A2024);
        m.box(3.72F, 2.02F, 3.5F, 3.78F, 2.78F, 6.7F);
        m.tex(Textures.METAL).tint(0xFF4A4A50);
        m.box(3.74F, 2.78F, 4.0F, 3.76F, HALL_H, 4.03F, Mesh.F_EAST | Mesh.F_WEST);
        m.box(3.74F, 2.78F, 6.2F, 3.76F, HALL_H, 6.23F, Mesh.F_EAST | Mesh.F_WEST);
        m.flags(Raster.CULL | Mesh.EMIT).tint(0xFFE8E0D8);
        m.curLamp = L_KITCHEN;
        menuT0 = m.nt;
        m.picX(Textures.MENU_BURGER, 3.785F, 3.6F, 4.6F, 2.1F, 2.7F, true);
        m.picX(Textures.MENU_FRIES, 3.785F, 4.6F, 5.6F, 2.1F, 2.7F, true);
        m.picX(Textures.MENU_DRINK, 3.785F, 5.6F, 6.6F, 2.1F, 2.7F, true);
        menuT1 = m.nt;
        m.curLamp = -1;
        m.flags(Raster.CULL);
        // плакат «пропал» и фото на правой стене
        m.picX(Textures.POSTER, HALL_W - 0.02F, 4.3F, 5.1F, 1.3F, 2.1F, false);
        m.tex(Textures.WOOD).tint(0xFF2A1E18);
        m.box(HALL_W - 0.05F, 1.45F, 6.45F, HALL_W, 2.15F, 7.15F, Mesh.F_WEST | Mesh.F_TOP | Mesh.F_BOTTOM | Mesh.F_NORTH | Mesh.F_SOUTH);
        photoT0 = m.nt;
        m.picX(Textures.PHOTO, HALL_W - 0.055F, 6.5F, 7.1F, 1.5F, 2.1F, false);
        photoT1 = m.nt;
        // ещё картинки на передней стене
        m.tex(Textures.WOOD).tint(0xFF2A1E18);
        m.box(6.0F, 1.4F, 0.0F, 6.8F, 2.2F, 0.04F, Mesh.F_NORTH | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_TOP);
        m.picZ(Textures.MENU_FRIES, 0.045F, 6.05F, 6.75F, 1.45F, 2.15F, true);
        m.picZ(Textures.POSTER, 0.02F, 9.6F, 10.4F, 1.3F, 2.1F, true);
        // часы над кухней (стрелки — динамика)
        m.flags(Raster.CULL | Raster.CUTOUT);
        m.picZ(Textures.CLOCK, HALL_D - 0.02F, 1.5F, 2.1F, 2.1F, 2.7F, false);
        m.flags(Raster.CULL);
        // лампы: корпус + светящийся низ
        lamp(1.8F, 5.8F, L_KITCHEN, 0.5F);
        lamp(6.9F, 6.2F, L_HALL1, 0.42F);
        lamp(10.3F, 6.2F, L_HALL2, 0.42F);
        lamp(8.6F, 2.0F, L_HALL3, 0.42F);
    }

    private void lamp(float x, float z, int li, float r) {
        Mesh m = mesh;
        m.curZone = Z_HALL;
        m.tex(Textures.METAL).tint(0xFF2A2A30).flags(Raster.CULL);
        m.box(x - 0.02F, 2.95F, z - 0.02F, x + 0.02F, HALL_H, z + 0.02F, Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
        m.box(x - r, 2.82F, z - r, x + r, 2.97F, z + r, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
        m.flags(Raster.CULL | Mesh.EMIT).tex(Textures.WHITE).tint(0xFFFFF4E0);
        m.curLamp = li;
        m.box(x - r + 0.04F, 2.81F, z - r + 0.04F, x + r - 0.04F, 2.82F, z + r - 0.04F, Mesh.F_BOTTOM);
        m.curLamp = -1;
        m.flags(Raster.CULL);
    }

    private void backroom() {
        Mesh m = mesh;
        m.curZone = Z_BACK;
        // полки справа с коробками
        m.tex(Textures.WOOD).tint(0xFF8A7A6A);
        for (int i = 0; i < 3; i++) {
            float y = 0.4F + i * 0.6F;
            m.box(13.45F, y, 10.3F, BX1, y + 0.05F, 12.4F, Mesh.F_TOP | Mesh.F_WEST | Mesh.F_BOTTOM | Mesh.F_SOUTH);
        }
        m.box(13.45F, 0.0F, 10.3F, 13.5F, 1.65F, 10.35F);
        m.box(13.45F, 0.0F, 12.35F, 13.5F, 1.65F, 12.4F);
        m.tex(Textures.CARDBOARD).tint(0xFFFFFFFF);
        m.box(13.52F, 0.45F, 10.4F, 13.98F, 0.85F, 11.0F);
        m.box(13.52F, 0.45F, 11.2F, 13.98F, 0.75F, 11.9F);
        m.box(13.55F, 1.05F, 10.5F, 13.98F, 1.4F, 11.3F);
        m.box(13.52F, 1.65F, 11.0F, 13.98F, 2.0F, 12.2F);
        // полка слева (на ней голова костюма — динамика)
        m.tex(Textures.WOOD).tint(0xFF8A7A6A);
        for (int i = 0; i < 2; i++) {
            float y = 0.5F + i * 0.6F;
            m.box(BX0, y, 10.6F, 11.5F, y + 0.05F, 12.9F, Mesh.F_TOP | Mesh.F_EAST | Mesh.F_BOTTOM | Mesh.F_SOUTH | Mesh.F_NORTH);
        }
        m.tex(Textures.CARDBOARD);
        m.box(11.05F, 0.55F, 10.8F, 11.45F, 0.9F, 11.6F);
        m.box(11.05F, 0.55F, 12.0F, 11.45F, 1.0F, 12.8F);
        // ведро со шваброй
        m.tex(Textures.WHITE).tint(0xFFC8A020);
        m.box(11.72F, 0.0F, 12.38F, 12.12F, 0.32F, 12.78F);
        m.tint(0xFF6A5A40);
        m.box(11.9F, 0.2F, 12.55F, 11.94F, 1.4F, 12.59F);
        // телефон и правила смены на задней стене кухни
        m.tex(Textures.WHITE).tint(0xFF7A1E1E);
        m.box(1.12F, 1.25F, HALL_D - 0.09F, 1.42F, 1.7F, HALL_D, Mesh.F_SOUTH | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_TOP | Mesh.F_BOTTOM);
        m.tint(0xFF2A1010);
        m.box(1.15F, 1.6F, HALL_D - 0.14F, 1.39F, 1.68F, HALL_D - 0.09F);
        m.box(1.16F, 1.55F, HALL_D - 0.13F, 1.2F, 1.68F, HALL_D - 0.09F);
        m.box(1.34F, 1.55F, HALL_D - 0.13F, 1.38F, 1.68F, HALL_D - 0.09F);
        m.tint(0xFF1A1A1A);
        m.box(1.26F, 0.95F, HALL_D - 0.05F, 1.28F, 1.25F, HALL_D - 0.03F);
        m.tex(Textures.WHITE).tint(0xFFFFFFFF);
        m.picZ(Textures.RULES, HALL_D - 0.012F, 1.6F, 2.25F, 1.05F, 1.9F, false);
        // щиток на задней стене
        m.tex(Textures.METAL).tint(0xFF4A4E4A);
        m.box(12.75F, 1.05F, BZ1 - 0.08F, 13.35F, 1.65F, BZ1, Mesh.F_SOUTH | Mesh.F_EAST | Mesh.F_WEST | Mesh.F_TOP | Mesh.F_BOTTOM);
        m.picZ(Textures.FUSE, BZ1 - 0.085F, 12.8F, 13.3F, 1.1F, 1.6F, false);
        // лампочка на проводе
        m.tex(Textures.WHITE).tint(0xFF1A1A1A);
        m.box(12.49F, 2.42F, 11.49F, 12.51F, BH, 11.51F, Mesh.F_EAST | Mesh.F_WEST | Mesh.F_NORTH | Mesh.F_SOUTH);
        m.flags(Raster.CULL | Mesh.EMIT).tint(0xFFFFE8A0);
        m.curLamp = L_BACK;
        m.box(12.44F, 2.3F, 11.44F, 12.56F, 2.42F, 11.56F);
        m.curLamp = -1;
        m.flags(Raster.CULL);
    }

    private void outside() {
        Mesh m = mesh;
        m.curZone = Z_OUT;
        // внешняя сторона подсобки: без неё через окно зала было видно склад насквозь
        m.tex(Textures.BRICK).tint(0xFF8A8A90);
        m.wallX(BX0, HALL_D, BZ1, -0.02F, BH + 0.1F, false, 1.0F);
        m.wallX(BX1, HALL_D, BZ1, -0.02F, BH + 0.1F, true, 1.0F);
        m.wallZ(BZ1, BX0, BX1, -0.02F, BH + 0.1F, true, 1.0F);
        m.tex(Textures.CONCRETE).tint(0xFF505058);
        m.floor(BX0, HALL_D, BX1, BZ1, BH + 0.1F, true, 1.0F);
        m.box(BX0 - 0.05F, BH + 0.1F, HALL_D, BX1 + 0.05F, BH + 0.18F, BZ1 + 0.05F, Mesh.F_WEST | Mesh.F_EAST | Mesh.F_NORTH);
        // крыша и верх стены зала над окнами (видны снаружи в окно под углом)
        m.tex(Textures.WALL).tint(0xFF6A6470);
        m.wallZ(HALL_D, 4.0F, BX0, HALL_H, HALL_H + 0.4F, true, 1.0F);
        // за окнами: парковка, фонарь, машина, небо
        m.tex(Textures.ASPHALT).tint(0xFFFFFFFF);
        m.floor(4.0F, HALL_D, BX0, 19.0F, -0.02F, true, 2.0F);
        m.floor(HALL_W, -3.0F, 21.0F, 6.0F, -0.02F, true, 2.0F);
        m.tex(Textures.WHITE).tint(0xFFB0A040);
        for (int i = 0; i < 3; i++) {
            float x = 6.0F + i * 2.4F;
            m.box(x, -0.01F, 12.5F, x + 0.08F, 0.0F, 15.0F, Mesh.F_TOP);
        }
        m.tex(Textures.METAL).tint(0xFF2A2A30);
        m.box(8.95F, 0.0F, 14.45F, 9.05F, 3.7F, 14.55F);
        m.box(8.6F, 3.7F, 14.4F, 9.1F, 3.8F, 14.6F);
        m.flags(Raster.CULL | Mesh.EMIT).tex(Textures.WHITE).tint(0xFFFFC070);
        m.curLamp = L_STREET;
        m.box(8.65F, 3.65F, 14.42F, 8.9F, 3.7F, 14.58F, Mesh.F_BOTTOM);
        m.curLamp = -1;
        m.flags(Raster.CULL);
        // машина-силуэт
        m.tex(Textures.WHITE).tint(0xFF2A3040);
        m.box(5.6F, 0.25F, 12.6F, 7.4F, 0.85F, 16.2F);
        m.tint(0xFF1A1E28);
        m.box(5.75F, 0.85F, 13.5F, 7.25F, 1.3F, 15.3F);
        m.tint(0xFF0E0E10);
        m.box(5.55F, 0.0F, 13.0F, 7.45F, 0.3F, 13.6F);
        m.box(5.55F, 0.0F, 15.3F, 7.45F, 0.3F, 15.9F);
        // фонарь у входа
        m.tex(Textures.METAL).tint(0xFF2A2A30);
        m.box(17.45F, 0.0F, 0.95F, 17.55F, 3.7F, 1.05F);
        m.flags(Raster.CULL | Mesh.EMIT).tex(Textures.WHITE).tint(0xFFFFC070);
        m.curLamp = L_STREET2;
        m.box(17.2F, 3.65F, 0.9F, 17.6F, 3.7F, 1.1F, Mesh.F_BOTTOM);
        m.curLamp = -1;
        // небо (светится само)
        m.flags(Raster.CULL | Mesh.EMIT).tint(0xFFFFFFFF);
        skyT0 = m.nt;
        m.picZ(Textures.SKY, 19.0F, 1.0F, 16.0F, -1.0F, 7.0F, false);
        m.picX(Textures.SKY, 21.0F, -6.0F, 9.0F, -1.0F, 7.0F, false);
        skyT1 = m.nt;
        m.flags(Raster.CULL);
        m.curZone = Z_HALL;
    }

    /** Подменить картинку у части треугольников (фото, меню, рассвет). */
    void swapTex(int t0, int t1, Tex t) {
        for (int i = t0; i < t1; i++) {
            mesh.tex[i] = t;
        }
    }

    // ------------------------------------------------------------------ столкновения
    /** Можно ли стоять в точке с радиусом r: внутри зала, подсобки или проёма, и не в мебели. */
    static boolean free(float x, float z, float r) {
        boolean inHall = x >= r && x <= HALL_W - r && z >= r && z <= HALL_D - r;
        boolean inBack = x >= BX0 + r && x <= BX1 - r && z >= HALL_D + r && z <= BZ1 - r;
        boolean inDoor = x >= DOOR_X0 + r && x <= DOOR_X1 - r && z >= HALL_D - 0.6F && z <= HALL_D + 0.6F;
        if (!inHall && !inBack && !inDoor) {
            return false;
        }
        for (float[] s : SOLIDS) {
            if (x > s[0] - r && x < s[2] + r && z > s[1] - r && z < s[3] + r) {
                return false;
            }
        }
        return true;
    }

    /** Зона точки (для света персонажей). */
    static int zoneAt(float x, float z) {
        if (z > HALL_D + 0.05F) {
            return x > HALL_W || x < BX0 ? Z_OUT : Z_BACK;
        }
        return x > HALL_W + 0.05F ? Z_OUT : Z_HALL;
    }

    /** Свободна ли точка для камеры (на 0.12 м от стен и не внутри высокой мебели). */
    static boolean camFree(float x, float y, float z) {
        float r = 0.2F;
        boolean back = z > HALL_D;
        float top = back ? BH : HALL_H;
        if (y < 0.1F || y > top - 0.08F) {
            return false;
        }
        boolean inHall = x >= r && x <= HALL_W - r && z >= r && z <= HALL_D - r;
        boolean inBack = x >= BX0 + r && x <= BX1 - r && z >= HALL_D + r && z <= BZ1 - r;
        boolean inDoor = x >= DOOR_X0 + 0.12F && x <= DOOR_X1 - 0.12F && z >= HALL_D - 0.3F && z <= HALL_D + 0.3F && y < DOOR_H - 0.05F;
        if (!inHall && !inBack && !inDoor) {
            return false;
        }
        // мебель: камера не залезает внутрь (диваны, стойка, холодильник...), вытяжка висит над грилем
        float m = 0.24F;   // запас больше ближней плоскости камеры: мебель не «режется» у самого объектива
        for (int i = 0; i < SOLIDS.length; i++) {
            float[] s = SOLIDS[i];
            if (x > s[0] - m && x < s[2] + m && z > s[1] - m && z < s[3] + m && y < SOLID_H[i] + m) {
                return false;
            }
        }
        return !(x < 0.95F && z > 4.65F && z < 6.55F && y > 1.95F)
                && !(x < 0.8F && z > 6.6F && z < 7.7F && y < 1.85F);
    }
}
