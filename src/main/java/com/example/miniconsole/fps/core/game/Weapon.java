package com.example.miniconsole.fps.core.game;

/**
 * Всё оружие и снаряжение. У каждого — своя роль: цена, урон, пробитие брони, темп, магазин, перезарядка,
 * подвижность, точность (стоя/в движении/в прыжке), отдача, падение урона с дистанцией, награда за убийство.
 * Значения подобраны по образцу классических соревновательных шутеров и проверены симуляциями.
 */
public enum Weapon {
    //                   ru             en              cat                 price dmg  pen   rpm  auto  mag res  reload speed spread move  recUp recSide falloff pel kill  team  scope
    KNIFE("Нож", "Knife", Category.MELEE, 0, 40, 0.85f, 120, false, 0, 0, 0f, 6.2f, 0f, 0f, 0f, 0f, 1f, 1, 1500, 0, 0),
    GLOCK("Glock", "Glock", Category.PISTOL, 200, 30, 0.47f, 400, false, 20, 120, 2.2f, 5.9f, 0.006f, 0.045f, 0.9f, 0.4f, 0.85f, 1, 300, 1, 0),
    USP("USP", "USP", Category.PISTOL, 200, 35, 0.505f, 352, false, 12, 24, 2.2f, 5.9f, 0.004f, 0.04f, 1.1f, 0.35f, 0.91f, 1, 300, 2, 0),
    DEAGLE("Desert Eagle", "Desert Eagle", Category.PISTOL, 700, 53, 0.93f, 267, false, 7, 35, 2.2f, 5.8f, 0.006f, 0.07f, 3.4f, 0.9f, 0.81f, 1, 300, 0, 0),
    REVOLVER("Револьвер", "Revolver", Category.PISTOL, 600, 86, 0.93f, 120, false, 8, 8, 2.3f, 5.7f, 0.003f, 0.08f, 5.0f, 0.6f, 0.94f, 1, 300, 0, 0),
    MP5("MP5", "MP5", Category.SMG, 1500, 27, 0.625f, 750, true, 30, 120, 2.6f, 6.1f, 0.009f, 0.03f, 0.75f, 0.45f, 0.85f, 1, 600, 0, 0),
    UMP("UMP", "UMP", Category.SMG, 1200, 35, 0.65f, 666, true, 25, 100, 3.5f, 5.95f, 0.011f, 0.032f, 0.95f, 0.5f, 0.75f, 1, 600, 0, 0),
    P90("P90", "P90", Category.SMG, 2350, 26, 0.69f, 857, true, 50, 100, 3.3f, 5.95f, 0.013f, 0.03f, 0.65f, 0.45f, 0.86f, 1, 300, 0, 0),
    AK("AK", "AK", Category.RIFLE, 2700, 36, 0.775f, 600, true, 30, 90, 2.5f, 5.45f, 0.005f, 0.085f, 1.35f, 0.6f, 0.98f, 1, 300, 1, 0),
    M4("M4", "M4", Category.RIFLE, 2900, 33, 0.7f, 666, true, 30, 90, 3.1f, 5.6f, 0.004f, 0.075f, 1.1f, 0.5f, 0.97f, 1, 300, 2, 0),
    FAMAS("Famas", "Famas", Category.RIFLE, 2050, 30, 0.7f, 666, true, 25, 90, 3.3f, 5.6f, 0.0065f, 0.08f, 1.05f, 0.55f, 0.96f, 1, 300, 2, 0),
    GALIL("Galil", "Galil", Category.RIFLE, 1800, 30, 0.775f, 666, true, 35, 90, 3.0f, 5.55f, 0.007f, 0.085f, 1.1f, 0.6f, 0.98f, 1, 300, 1, 0),
    AWP("AWP", "AWP", Category.SNIPER, 4750, 115, 0.975f, 41, false, 5, 30, 3.7f, 4.8f, 0.002f, 0.2f, 6.0f, 0.4f, 0.99f, 1, 100, 0, 2),
    SCOUT("Scout", "Scout", Category.SNIPER, 1700, 88, 0.85f, 48, false, 10, 90, 2.9f, 5.9f, 0.0025f, 0.08f, 4.0f, 0.3f, 0.98f, 1, 300, 0, 2),
    PUMP("Помповый дробовик", "Pump Shotgun", Category.SHOTGUN, 1050, 26, 0.5f, 68, false, 8, 32, 0.5f, 5.75f, 0.06f, 0.03f, 4.5f, 0.6f, 0.7f, 9, 900, 0, 0),
    AUTOSHOT("Автодробовик", "Auto Shotgun", Category.SHOTGUN, 2000, 20, 0.8f, 171, true, 7, 32, 0.45f, 5.7f, 0.065f, 0.03f, 2.8f, 0.6f, 0.7f, 6, 600, 0, 0),
    HE("Осколочная граната", "HE Grenade", Category.GRENADE, 300, 98, 0.57f, 60, false, 0, 0, 0f, 6.0f, 0f, 0f, 0f, 0f, 1f, 1, 300, 0, 0),
    FLASH("Светошумовая", "Flashbang", Category.GRENADE, 200, 0, 0f, 60, false, 0, 0, 0f, 6.0f, 0f, 0f, 0f, 0f, 1f, 1, 300, 0, 0),
    SMOKE("Дымовая граната", "Smoke Grenade", Category.GRENADE, 300, 0, 0f, 60, false, 0, 0, 0f, 6.0f, 0f, 0f, 0f, 0f, 1f, 1, 300, 0, 0),
    MOLOTOV("Молотов", "Molotov", Category.GRENADE, 400, 40, 0.5f, 60, false, 0, 0, 0f, 6.0f, 0f, 0f, 0f, 0f, 1f, 1, 300, 1, 0),
    INCENDIARY("Зажигательная", "Incendiary", Category.GRENADE, 500, 40, 0.5f, 60, false, 0, 0, 0f, 6.0f, 0f, 0f, 0f, 0f, 1f, 1, 300, 2, 0),
    KEVLAR("Бронежилет", "Kevlar Vest", Category.EQUIPMENT, 650, 0, 0f, 0, false, 0, 0, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0, 0, 0, 0),
    HELMET("Бронежилет и шлем", "Kevlar + Helmet", Category.EQUIPMENT, 1000, 0, 0f, 0, false, 0, 0, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0, 0, 0, 0),
    DEFUSER("Набор сапёра", "Defuse Kit", Category.EQUIPMENT, 400, 0, 0f, 0, false, 0, 0, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0, 0, 2, 0),
    BOMB("Бомба", "Bomb", Category.BOMB, 0, 0, 0f, 0, false, 0, 0, 0f, 6.0f, 0f, 0f, 0f, 0f, 1f, 0, 0, 1, 0);

    public enum Category {
        MELEE, PISTOL, SMG, RIFLE, SNIPER, SHOTGUN, GRENADE, EQUIPMENT, BOMB;

        /** Слот: 0 — основное, 1 — пистолет, 2 — нож, 3 — гранаты, 4 — бомба. */
        public int slot() {
            return switch (this) {
                case SMG, RIFLE, SNIPER, SHOTGUN -> 0;
                case PISTOL -> 1;
                case MELEE -> 2;
                case GRENADE -> 3;
                case BOMB -> 4;
                case EQUIPMENT -> -1;
            };
        }
    }

    public final String ru, en;
    public final Category cat;
    public final int price, damage;
    public final float armorPen;
    public final float interval;      // секунд между выстрелами
    public final boolean auto;
    public final int mag, reserve;
    public final float reload;
    public final float speed;         // максимальная скорость с этим оружием, м/с
    public final float spread;        // базовый разброс стоя (радианы)
    public final float moveSpread;    // добавка на полной скорости
    public final float recoilUp;      // градусов вверх за выстрел
    public final float recoilSide;
    public final float falloff;       // множитель урона на каждые 12.7 м
    public final int pellets;
    public final int killReward;
    public final int team;            // 0 — все, 1 — только T, 2 — только CT
    public final int scope;           // 0 — нет, 2 — снайперский (2 уровня)

    Weapon(String ru, String en, Category cat, int price, int damage, float armorPen, int rpm, boolean auto, int mag, int reserve,
           float reload, float speed, float spread, float moveSpread, float recoilUp, float recoilSide, float falloff, int pellets,
           int killReward, int team, int scope) {
        this.ru = ru;
        this.en = en;
        this.cat = cat;
        this.price = price;
        this.damage = damage;
        this.armorPen = armorPen;
        this.interval = rpm > 0 ? 60f / rpm : 1f;
        this.auto = auto;
        this.mag = mag;
        this.reserve = reserve;
        this.reload = reload;
        this.speed = speed;
        this.spread = spread;
        this.moveSpread = moveSpread;
        this.recoilUp = recoilUp;
        this.recoilSide = recoilSide;
        this.falloff = falloff;
        this.pellets = pellets;
        this.killReward = killReward;
        this.team = team;
        this.scope = scope;
    }

    public String name(boolean ru) {
        return ru ? this.ru : en;
    }

    public boolean gun() {
        return cat == Category.PISTOL || cat == Category.SMG || cat == Category.RIFLE || cat == Category.SNIPER || cat == Category.SHOTGUN;
    }

    public boolean grenade() {
        return cat == Category.GRENADE;
    }

    /** Можно ли этой команде (1 T, 2 CT) купить. */
    public boolean allowed(int side) {
        return team == 0 || side == 0 || team == side;
    }

    /** Нормированные характеристики для магазина (0..1). */
    public float statDamage() {
        return Math.min(1f, damage * pellets / 120f);
    }

    public float statRate() {
        return Math.min(1f, (1f / interval) / 15f);
    }

    public float statAccuracy() {
        return Math.max(0f, 1f - spread * 40f - recoilUp / 8f);
    }

    public float statMobility() {
        return Math.max(0f, (speed - 4.6f) / 1.6f);
    }

    /** Стоимость пополнения боезапаса (полный запас патронов). */
    public int ammoPrice() {
        return switch (cat) {
            case PISTOL -> 50;
            case SMG -> 60;
            case RIFLE -> 80;
            case SNIPER -> 120;
            case SHOTGUN -> 65;
            default -> 0;
        };
    }

    /** Порядок оружия в режиме «Гонка вооружений». */
    public static final Weapon[] GUN_GAME = {GLOCK, USP, DEAGLE, REVOLVER, MP5, UMP, P90, PUMP, AUTOSHOT, GALIL, FAMAS, AK, M4, SCOUT, AWP, KNIFE};
}
