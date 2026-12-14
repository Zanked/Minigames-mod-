package com.example.miniconsole.murder.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * «Память» бота о том, кто может быть убийцей. Только то, что бот сам увидел или услышал:
 * меч в руке, убийство на глазах, кто стоял у тела, обвинения в чате. Ролей других бот не знает.
 */
public final class Suspicion {
    private final Map<UUID, Double> value = new HashMap<>();
    private final Set<UUID> certain = new HashSet<>();
    private final Set<UUID> cleared = new HashSet<>();   // точно не убийца (например, убит убийцей)

    /** Видел меч в руке или убийство — уверен. */
    public void saw(UUID who) {
        if (cleared.contains(who)) return;
        certain.add(who);
        value.put(who, 1.0);
    }

    public void add(UUID who, double amount) {
        if (certain.contains(who) || cleared.contains(who)) return;
        value.merge(who, amount, (a, b) -> Math.max(0, Math.min(0.95, a + b)));
    }

    /** Этот участник точно не убийца (умер от меча, или детектив с луком у всех на виду). */
    public void clear(UUID who) {
        cleared.add(who);
        certain.remove(who);
        value.remove(who);
    }

    public void forget(UUID who) {
        value.remove(who);
        certain.remove(who);
    }

    public double of(UUID who) {
        if (certain.contains(who)) return 1.0;
        return value.getOrDefault(who, 0.0);
    }

    public boolean isCertain(UUID who) {
        return certain.contains(who);
    }

    /** Остывание подозрений без новых улик. */
    public void decay(double amount) {
        value.replaceAll((k, v) -> certain.contains(k) ? v : Math.max(0, v - amount));
        value.values().removeIf(v -> v <= 0);
    }

    /** Самый подозрительный (или null). */
    public UUID top() {
        UUID best = null;
        double bv = 0;
        for (Map.Entry<UUID, Double> e : value.entrySet()) {
            double v = of(e.getKey());
            if (v > bv) {
                bv = v;
                best = e.getKey();
            }
        }
        return best;
    }
}
