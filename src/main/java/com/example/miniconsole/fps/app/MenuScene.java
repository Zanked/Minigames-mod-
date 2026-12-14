package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.anim.AnimalModel;
import com.example.miniconsole.fps.core.anim.Species;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.map.MapData;

/** Живой фон меню: команда зверьков на базе, плавные пролёты камеры между страницами. */
public final class MenuScene {
    private final Player[] crew = new Player[5];
    private final Weapon[] guns = {Weapon.AK, Weapon.M4, Weapon.AWP, Weapon.MP5, Weapon.DEAGLE};
    private float camX = 50, camY = 6, camZ = 116, camYaw = 0.3f, camPitch = 0.2f;
    private boolean ready;
    private final float cx = 53.6f, cz = 105.8f, floorY = 1f;

    public void init(App app, MapData map) {
        Species[] sp = {Species.FOX, Species.RABBIT, Species.DOG, Species.RACCOON};
        for (int i = 0; i < 5; i++) {
            Player p = new Player(i, "", true, Team.Squad.BLUE);
            p.alive = true;
            p.onGround = true;
            if (i > 0) {
                p.species = sp[(i - 1) % sp.length];
                p.furVariant = i % 3;
                p.accessory = new int[]{0, 2, 4, 1, 3}[i];
            }
            p.give(guns[i]);
            p.current = guns[i].cat.slot();
            p.armor = i % 2 == 0 ? 100 : 0;
            p.helmet = i == 2;
            crew[i] = p;
        }
        ready = true;
    }

    public Player hero() {
        return crew[0];
    }

    public void build(Frame f, App app, float dt) {
        f.reset();
        if (!ready) return;
        Settings st = app.settings;
        float t = app.time;
        Team.Squad sq = st.team == 0 ? Team.Squad.BLUE : Team.Squad.RED;
        // расстановка: герой впереди, остальные полукругом
        float[][] pos = {{0, 0}, {-1.5f, -1.0f}, {1.5f, -1.0f}, {-2.9f, -2.1f}, {2.9f, -2.1f}};
        for (int i = 0; i < 5; i++) {
            Player p = crew[i];
            p.squad = sq;
            if (i == 0) {
                p.species = st.species;
                p.furVariant = st.fur;
                p.accessory = st.accessory;
            }
            p.x = cx + pos[i][0];
            p.z = cz + pos[i][1];
            p.y = floorY;
            p.yaw = MathUtil.PI + (float) Math.sin(t * 0.37f + i * 1.9f) * 0.25f + pos[i][0] * 0.05f;
            p.pitch = (float) Math.sin(t * 0.29f + i) * 0.12f - 0.05f;
            p.crouch = i == 3 ? 0.35f : 0f;
            p.animShoot = 0;
            AnimalModel.draw(f.actors, p, t, i == 0 ? st.skin(guns[0]) : (i * 3) % 8);
        }
        // камера по странице
        float tx, ty, tz, lx, ly, lz;
        switch (app.page) {
            case COLLECTION, PROFILE -> {
                tx = cx - 0.95f; ty = floorY + 1.3f; tz = cz + 2.7f;
                lx = cx - 1.45f; ly = floorY + 0.92f; lz = cz;
            }
            case PLAY -> {
                tx = cx - 1.2f; ty = floorY + 2.3f; tz = cz + 6.8f;
                lx = cx - 3.4f; ly = floorY + 0.95f; lz = cz - 1f;
            }
            case SETTINGS -> {
                tx = cx + 4f; ty = floorY + 7f; tz = cz + 9f;
                lx = cx + 2; ly = floorY + 3; lz = cz - 30;
            }
            default -> {
                tx = cx - 1.6f + (float) Math.sin(t * 0.07f) * 0.35f; ty = floorY + 1.7f; tz = cz + 5.0f;
                lx = cx - 2.7f; ly = floorY + 1.0f; lz = cz - 0.3f;
            }
        }
        float k = Math.min(1, dt * 2.2f);
        camX += (tx - camX) * k;
        camY += (ty - camY) * k;
        camZ += (tz - camZ) * k;
        float wantYaw = MathUtil.yawOf(lx - camX, lz - camZ);
        float wantPitch = MathUtil.pitchOf(lx - camX, ly - camY, lz - camZ);
        camYaw = MathUtil.approachAngle(camYaw, wantYaw, Math.abs(MathUtil.wrap(wantYaw - camYaw)) * k + 0.0001f);
        camPitch += (wantPitch - camPitch) * k;
        f.x = camX;
        f.y = camY;
        f.z = camZ;
        f.yaw = camYaw;
        f.pitch = camPitch;
        f.fov = 60;
        f.time = t;
        f.drawViewmodel = false;
    }
}
