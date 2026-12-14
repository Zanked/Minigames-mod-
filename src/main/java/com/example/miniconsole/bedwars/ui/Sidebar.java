package com.example.miniconsole.bedwars.ui;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Табло справа — своё для каждого игрока, отправляется пакетами и не трогает серверное табло.
 * Отправляются только изменившиеся строки. Числа справа скрыты.
 */
public final class Sidebar {
    private static final String OBJ = "bw_side";
    private static final int MAX_LINES = 15;
    private final Objective objective;
    private final Map<UUID, String[]> shown = new HashMap<>();

    public Sidebar(String title) {
        objective = new Objective(new Scoreboard(), OBJ, ObjectiveCriteria.DUMMY, Component.literal(title),
                ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
    }

    public void show(ServerPlayer p, List<String> lines) {
        String[] old = shown.get(p.getUUID());
        if (old == null) {
            p.connection.send(new ClientboundSetObjectivePacket(objective, ClientboundSetObjectivePacket.METHOD_ADD));
            p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective));
            old = new String[MAX_LINES];
        }
        int n = Math.min(MAX_LINES, lines.size());
        String[] now = new String[MAX_LINES];
        for (int i = 0; i < n; i++) {
            now[i] = lines.get(i);
            if (!now[i].equals(old[i])) {
                p.connection.send(new ClientboundSetScorePacket("l" + i, OBJ, MAX_LINES - i,
                        Optional.of(Component.literal(now[i])), Optional.of(BlankFormat.INSTANCE)));
            }
        }
        for (int i = n; i < MAX_LINES; i++) {
            if (old[i] != null) p.connection.send(new ClientboundResetScorePacket("l" + i, OBJ));
        }
        shown.put(p.getUUID(), now);
    }

    public void hide(ServerPlayer p) {
        if (shown.remove(p.getUUID()) != null) {
            p.connection.send(new ClientboundSetObjectivePacket(objective, ClientboundSetObjectivePacket.METHOD_REMOVE));
        }
    }

    public boolean isShown(UUID id) {
        return shown.containsKey(id);
    }
}
