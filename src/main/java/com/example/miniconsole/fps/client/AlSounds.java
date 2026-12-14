package com.example.miniconsole.fps.client;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.fps.app.Platform;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.slf4j.Logger;

import java.io.InputStream;
import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Звук игры через OpenAL (тот же контекст, что у Minecraft): пул источников, объёмный звук относительно
 * слушателя (шаги и выстрелы слышно с нужной стороны), затухание с расстоянием, зацикленный фон.
 * Звуки (ogg) декодируются в фоне при первом открытии игры.
 */
public final class AlSounds implements Platform.Sounds, AutoCloseable {
    private static final Logger LOG = LogUtils.getLogger();
    public static final String[] NAMES = {"ak", "m4", "famas", "galil", "mp5", "ump", "p90", "glock", "usp", "deagle", "revolver", "awp", "scout",
            "pump", "autoshot", "reload", "shell", "dry", "draw", "zoom", "knife", "knifehit", "throw",
            "step_sand0", "step_sand1", "step_sand2", "step_stone0", "step_stone1", "step_stone2", "step_wood0", "step_wood1", "step_wood2",
            "step_metal0", "step_metal1", "step_metal2", "step_carpet0", "step_carpet1", "step_carpet2", "land", "jump", "hit", "headshot",
            "armor", "kill", "impact_stone", "impact_wood", "impact_metal", "impact_sand", "bounce", "he", "flash", "smoke", "fire", "beep",
            "plant", "planted", "defuse", "defused", "c4boom", "roundstart", "win", "lose", "buy", "money", "ui_click", "ui_hover", "radio",
            "levelup", "pickup", "hurt", "respawn", "ambient"};

    private record Pcm(String name, short[] data, int rate) {}

    private static final Map<String, Integer> BUFFERS = new HashMap<>();
    private static final ConcurrentLinkedQueue<Pcm> DECODED = new ConcurrentLinkedQueue<>();
    private static volatile boolean decodeStarted;

    private final int[] sources = new int[40];
    private final float[] started = new float[40];
    private int ambientSource;
    private boolean ok;
    private float lx, ly, lz, lyaw, lpitch, master = 1;
    private String ambientName;
    private float ambientVol, time;

    public AlSounds() {
        try {
            AL.getCapabilities();
            for (int i = 0; i < sources.length; i++) {
                sources[i] = AL10.alGenSources();
                if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                    sources[i] = 0;
                    break;
                }
                AL10.alSourcef(sources[i], AL10.AL_ROLLOFF_FACTOR, 0f);
            }
            ambientSource = AL10.alGenSources();
            AL10.alSourcef(ambientSource, AL10.AL_ROLLOFF_FACTOR, 0f);
            AL10.alSourcei(ambientSource, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSourcei(ambientSource, AL10.AL_LOOPING, AL10.AL_TRUE);
            ok = sources[0] != 0;
        } catch (Throwable t) {
            LOG.warn("FPS audio disabled: {}", t.toString());
            ok = false;
        }
        if (ok) startDecoding();
    }

    private static synchronized void startDecoding() {
        if (decodeStarted) return;
        decodeStarted = true;
        Thread t = new Thread(() -> {
            long t0 = System.currentTimeMillis();
            for (String n : NAMES) {
                try {
                    var res = Minecraft.getInstance().getResourceManager()
                            .getResource(ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, "fps/sounds/" + n + ".ogg"));
                    if (res.isEmpty()) continue;
                    try (InputStream in = res.get().open(); JOrbisAudioStream s = new JOrbisAudioStream(in)) {
                        int rate = (int) s.getFormat().getSampleRate();
                        int ch = s.getFormat().getChannels();
                        ShortCollector col = new ShortCollector();
                        while (s.readChunk(col::add)) {
                            // читаем до конца
                        }
                        short[] pcm = col.toArray();
                        if (ch == 2) pcm = toMono(pcm);
                        DECODED.add(new Pcm(n, pcm, rate));
                    }
                } catch (Throwable e) {
                    LOG.warn("FPS sound {} failed: {}", n, e.toString());
                }
            }
            LOG.info("FPS sounds decoded in {} ms", System.currentTimeMillis() - t0);
        }, "FluffyStrike-audio");
        t.setDaemon(true);
        t.start();
    }

    private static short[] toMono(short[] s) {
        short[] m = new short[s.length / 2];
        for (int i = 0; i < m.length; i++) m[i] = (short) ((s[i * 2] + s[i * 2 + 1]) / 2);
        return m;
    }

    /** Накопитель отсчётов float → short. */
    private static final class ShortCollector {
        short[] buf = new short[1 << 16];
        int n;

        void add(float f) {
            if (n == buf.length) buf = java.util.Arrays.copyOf(buf, buf.length * 2);
            buf[n++] = (short) Math.max(-32768, Math.min(32767, Math.round(f * 32767f)));
        }

        short[] toArray() {
            return java.util.Arrays.copyOf(buf, n);
        }
    }

    /** Загрузить готовые звуки в OpenAL (в потоке отрисовки). */
    public void tick(float dt) {
        time += dt;
        if (!ok) return;
        Pcm p;
        int budget = 12;
        while (budget-- > 0 && (p = DECODED.poll()) != null) {
            int b = AL10.alGenBuffers();
            ShortBuffer sb = BufferUtils.createShortBuffer(p.data().length);
            sb.put(p.data()).flip();
            AL10.alBufferData(b, AL10.AL_FORMAT_MONO16, sb, p.rate());
            if (AL10.alGetError() == AL10.AL_NO_ERROR) BUFFERS.put(p.name(), b);
            else AL10.alDeleteBuffers(b);
        }
        if (ambientName != null && ambientVol > 0 && BUFFERS.containsKey(ambientName)
                && AL10.alGetSourcei(ambientSource, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
            AL10.alSourcei(ambientSource, AL10.AL_BUFFER, BUFFERS.get(ambientName));
            AL10.alSourcef(ambientSource, AL10.AL_GAIN, ambientVol * master);
            AL10.alSourcePlay(ambientSource);
        }
    }

    @Override
    public boolean ready() {
        return ok && !BUFFERS.isEmpty();
    }

    @Override
    public void setListener(float x, float y, float z, float yaw, float pitch) {
        lx = x;
        ly = y;
        lz = z;
        lyaw = yaw;
        lpitch = pitch;
    }

    @Override
    public void setMasterVolume(float v) {
        master = v;
        if (ok && ambientSource != 0) AL10.alSourcef(ambientSource, AL10.AL_GAIN, ambientVol * master);
    }

    @Override
    public void ambient(String name, float volume) {
        if (!ok) return;
        if (volume <= 0.001f) {
            AL10.alSourceStop(ambientSource);
            ambientName = null;
            ambientVol = 0;
            return;
        }
        boolean changed = !name.equals(ambientName);
        ambientName = name;
        ambientVol = volume;
        if (changed) AL10.alSourceStop(ambientSource);
        AL10.alSourcef(ambientSource, AL10.AL_GAIN, ambientVol * master);
    }

    private static float range(String n) {
        if (n.startsWith("step") || n.equals("jump") || n.equals("land")) return 26;
        if (n.startsWith("impact") || n.equals("bounce") || n.equals("hit") || n.equals("armor")) return 30;
        if (n.equals("he") || n.equals("c4boom") || n.equals("flash")) return 160;
        if (n.equals("usp")) return 40;
        if (n.equals("reload") || n.equals("shell") || n.equals("pickup") || n.equals("draw")) return 18;
        if (n.equals("beep") || n.equals("plant") || n.equals("defuse")) return 30;
        return 140;
    }

    @Override
    public void play(String name, float x, float y, float z, float volume, float pitch, boolean relative) {
        if (!ok || volume <= 0.001f) return;
        Integer buf = BUFFERS.get(name);
        if (buf == null) return;
        float gain = volume * master;
        float px = 0, py = 0, pz = 0;
        if (!relative) {
            float dx = x - lx, dy = y - ly, dz = z - lz;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float r = range(name);
            if (d >= r) return;
            float k = 1 - d / r;
            gain *= k * k * (0.35f + 0.65f / (1f + d * 0.06f)) + 0.0f;
            if (gain < 0.004f) return;
            // в систему координат слушателя: x вправо, y вверх, -z вперёд
            float cy = (float) Math.cos(lyaw), sy = (float) Math.sin(lyaw), cp = (float) Math.cos(lpitch), sp = (float) Math.sin(lpitch);
            float rx = dx * cy + dz * sy;
            float ux = sy * sp, uy = cp, uz = -cy * sp;
            float fx = sy * cp, fy = -sp, fz = -cy * cp;
            float ru = dx * ux + dy * uy + dz * uz, rf = dx * fx + dy * fy + dz * fz;
            float len = Math.max(0.001f, d);
            // нормированное направление на 1 м: панорама без встроенного затухания
            px = rx / len;
            py = ru / len;
            pz = -rf / len;
        }
        int src = pickSource();
        if (src == 0) return;
        AL10.alSourceStop(src);
        AL10.alSourcei(src, AL10.AL_BUFFER, buf);
        AL10.alSourcei(src, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(src, AL10.AL_POSITION, px, py, pz);
        AL10.alSourcef(src, AL10.AL_GAIN, Math.min(2f, gain));
        AL10.alSourcef(src, AL10.AL_PITCH, Math.max(0.5f, Math.min(2f, pitch)));
        AL10.alSourcei(src, AL10.AL_LOOPING, AL10.AL_FALSE);
        AL10.alSourcePlay(src);
    }

    private int pickSource() {
        int oldest = -1;
        float oldestT = Float.MAX_VALUE;
        for (int i = 0; i < sources.length; i++) {
            int s = sources[i];
            if (s == 0) break;
            if (AL10.alGetSourcei(s, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) {
                started[i] = time;
                return s;
            }
            if (started[i] < oldestT) {
                oldestT = started[i];
                oldest = i;
            }
        }
        if (oldest < 0) return 0;
        started[oldest] = time;
        return sources[oldest];
    }

    @Override
    public void close() {
        if (!ok) return;
        try {
            for (int s : sources) if (s != 0) {
                AL10.alSourceStop(s);
                AL10.alDeleteSources(s);
            }
            if (ambientSource != 0) {
                AL10.alSourceStop(ambientSource);
                AL10.alDeleteSources(ambientSource);
            }
        } catch (Throwable ignored) {
        }
        ok = false;
    }
}
