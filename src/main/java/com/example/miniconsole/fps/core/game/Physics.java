package com.example.miniconsole.fps.core.game;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.world.Material;
import com.example.miniconsole.fps.core.world.Solid;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Движение игроков: разгон/трение как в соревновательных шутерах, прыжок, приседание, ступеньки и пандусы,
 * прилипание к полу на спусках, звуки шагов по материалу. Шаг симуляции фиксированный (64 Гц).
 */
public final class Physics {
    public static final float GRAVITY = 20f, JUMP_V = 6.6f, ACCEL = 9.5f, AIR_ACCEL = 1.4f, FRICTION = 5.6f, STOP_SPEED = 1.9f, STEP = 0.52f;
    private final World w;
    private final List<Solid> tmp = new ArrayList<>();
    private final World.Hit hit = new World.Hit();

    public Physics(World w) {
        this.w = w;
    }

    public interface Events {
        void footstep(Player p, Material.Step step, float loud);

        void landed(Player p, float fall);

        void jumped(Player p);
    }

    public void move(Player p, Input in, float dt, boolean frozen, Events ev) {
        // присед
        float targetCrouch = in.crouch ? 1f : 0f;
        if (targetCrouch < p.crouch && !headroom(p)) targetCrouch = p.crouch;
        p.crouch = MathUtil.approach(p.crouch, targetCrouch, dt * 7f);
        p.yaw = in.yaw;
        p.pitch = MathUtil.clamp(in.pitch, -1.5f, 1.5f);

        float fx = (float) Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw);
        float rx = (float) Math.cos(p.yaw), rz = (float) Math.sin(p.yaw);
        float wx = fx * in.forward + rx * in.strafe, wz = fz * in.forward + rz * in.strafe;
        float wl = (float) Math.sqrt(wx * wx + wz * wz);
        float maxSpeed = p.speedLimit();
        if (in.sprint && p.crouch < 0.3f && p.zoom == 0) maxSpeed *= 1.0f;
        else maxSpeed *= 0.8f;
        if (p.crouch > 0.3f) maxSpeed = Math.min(maxSpeed, p.speedLimit() * 0.36f);
        if (p.slowTime > 0) maxSpeed *= 0.6f;
        if (frozen || !p.alive) wl = 0;
        if (wl > 1e-3f) {
            wx /= wl;
            wz /= wl;
        }
        float wishSpeed = wl > 1e-3f ? maxSpeed * Math.min(1f, wl) : 0f;

        if (p.onGround) {
            // трение
            float sp = (float) Math.sqrt(p.vx * p.vx + p.vz * p.vz);
            if (sp > 1e-4f) {
                float control = Math.max(sp, STOP_SPEED);
                float drop = control * FRICTION * dt;
                float ns = Math.max(0, sp - drop) / sp;
                p.vx *= ns;
                p.vz *= ns;
            }
            accelerate(p, wx, wz, wishSpeed, ACCEL, dt);
            if (in.jump && !frozen && p.alive && p.crouch < 0.95f) {
                p.vy = JUMP_V;
                p.onGround = false;
                p.fallStartY = p.y;
                ev.jumped(p);
            }
        } else {
            accelerate(p, wx, wz, Math.min(wishSpeed, 0.9f), AIR_ACCEL * 10f, dt);
        }
        p.vy -= GRAVITY * dt;
        if (p.vy < -40) p.vy = -40;

        p.wasOnGround = p.onGround;
        float ox = p.x, oz = p.z;
        moveX(p, p.vx * dt);
        moveZ(p, p.vz * dt);
        moveY(p, p.vy * dt);
        // прилипание к полу на спусках/ступенях
        if (!p.onGround && p.wasOnGround && p.vy <= 0) {
            float h = p.height();
            for (float d = 0.05f; d <= STEP; d += 0.05f) {
                if (!free(p.x, p.y - d, p.z, h)) {
                    float top = topBelow(p.x, p.z, p.y - d, h);
                    if (top > p.y - STEP - 0.01f) {
                        p.y = top + 0.001f;
                        p.onGround = true;
                        p.vy = 0;
                    }
                    break;
                }
            }
        }
        if (p.onGround && !p.wasOnGround) {
            float fall = p.fallStartY - p.y;
            ev.landed(p, fall);
        }
        if (!p.onGround && p.wasOnGround) p.fallStartY = p.y;
        if (!p.onGround) p.fallStartY = Math.max(p.fallStartY, p.y);
        float moved = MathUtil.dist2(ox, oz, p.x, p.z);
        p.speedNow = moved / dt;
        if (p.onGround && moved > 0.001f) {
            p.walkPhase += moved * 1.9f;
            p.stepAccum += moved;
            float stride = in.sprint ? 2.1f : 1.8f;
            if (p.stepAccum >= stride) {
                p.stepAccum = 0;
                float loud = p.crouch > 0.5f ? 0f : (in.sprint && p.speedNow > 4.6f ? 1f : (p.speedNow > 3.6f ? 0.45f : 0f));
                ev.footstep(p, groundStep(p), loud);
            }
        }
    }

    private void accelerate(Player p, float wx, float wz, float wishSpeed, float accel, float dt) {
        float cur = p.vx * wx + p.vz * wz;
        float add = wishSpeed - cur;
        if (add <= 0) return;
        float a = Math.min(accel * dt * Math.max(wishSpeed, 1f), add);
        p.vx += a * wx;
        p.vz += a * wz;
    }

    private boolean headroom(Player p) {
        return free(p.x, p.y + 0.01f, p.z, Player.HEIGHT);
    }

    public boolean free(float x, float y, float z, float h) {
        float hw = Player.WIDTH / 2;
        return w.boxFree(x - hw, y, z - hw, x + hw, y + h, z + hw);
    }

    private float topBelow(float x, float z, float y, float h) {
        float hw = Player.WIDTH / 2;
        w.query(x - hw, y, z - hw, x + hw, y + h, z + hw, tmp);
        float top = -1000;
        for (Solid s : tmp) top = Math.max(top, s.maxTop(x - hw, z - hw, x + hw, z + hw));
        return top;
    }

    private void moveX(Player p, float dx) {
        if (Math.abs(dx) < 1e-6f) return;
        float h = p.height(), hw = Player.WIDTH / 2;
        float nx = p.x + dx;
        if (free(nx, p.y + 0.001f, p.z, h)) {
            p.x = nx;
            return;
        }
        if (tryStep(p, nx, p.z, h)) return;
        w.query(nx - hw, p.y + 0.001f, p.z - hw, nx + hw, p.y + h, p.z + hw, tmp);
        float lim = nx;
        for (Solid s : tmp) {
            if (dx > 0) lim = Math.min(lim, s.x0 - hw - 0.001f);
            else lim = Math.max(lim, s.x1 + hw + 0.001f);
        }
        if ((dx > 0 && lim < p.x) || (dx < 0 && lim > p.x)) lim = p.x;
        if (free(lim, p.y + 0.001f, p.z, h)) p.x = lim;
        p.vx = 0;
    }

    private void moveZ(Player p, float dz) {
        if (Math.abs(dz) < 1e-6f) return;
        float h = p.height(), hw = Player.WIDTH / 2;
        float nz = p.z + dz;
        if (free(p.x, p.y + 0.001f, nz, h)) {
            p.z = nz;
            return;
        }
        if (tryStep(p, p.x, nz, h)) return;
        w.query(p.x - hw, p.y + 0.001f, nz - hw, p.x + hw, p.y + h, nz + hw, tmp);
        float lim = nz;
        for (Solid s : tmp) {
            if (dz > 0) lim = Math.min(lim, s.z0 - hw - 0.001f);
            else lim = Math.max(lim, s.z1 + hw + 0.001f);
        }
        if ((dz > 0 && lim < p.z) || (dz < 0 && lim > p.z)) lim = p.z;
        if (free(p.x, p.y + 0.001f, lim, h)) p.z = lim;
        p.vz = 0;
    }

    private boolean tryStep(Player p, float nx, float nz, float h) {
        if (!p.onGround && !p.wasOnGround) return false;
        float top = topBelow(nx, nz, p.y + 0.001f, h);
        float step = top - p.y;
        if (step <= 0 || step > STEP) return false;
        if (!free(nx, top + 0.002f, nz, h)) return false;
        if (!free(p.x, top + 0.002f, p.z, h)) return false;
        p.x = nx;
        p.z = nz;
        p.y = top + 0.002f;
        return true;
    }

    private void moveY(Player p, float dy) {
        float h = p.height(), hw = Player.WIDTH / 2;
        float ny = p.y + dy;
        if (free(p.x, ny, p.z, h)) {
            p.y = ny;
            p.onGround = false;
            return;
        }
        w.query(p.x - hw, ny, p.z - hw, p.x + hw, ny + h, p.z + hw, tmp);
        if (dy < 0) {
            float top = -1000;
            for (Solid s : tmp) top = Math.max(top, s.maxTop(p.x - hw, p.z - hw, p.x + hw, p.z + hw));
            p.y = Math.max(ny, top + 0.001f);
            if (!free(p.x, p.y, p.z, h)) p.y = Math.max(p.y, top + 0.001f);
            p.onGround = true;
        } else {
            float bottom = 1000;
            for (Solid s : tmp) bottom = Math.min(bottom, s.y0);
            p.y = Math.min(ny, bottom - h - 0.001f);
            if (p.y < ny - dy) p.y = ny - dy;
        }
        p.vy = 0;
    }

    public Material.Step groundStep(Player p) {
        if (w.raycast(p.x, p.y + 0.3f, p.z, 0, -1, 0, 1.2f, hit, true)) return hit.solid.mat.step;
        return Material.Step.SAND;
    }
}
