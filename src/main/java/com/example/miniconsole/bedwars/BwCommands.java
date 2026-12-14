package com.example.miniconsole.bedwars;

import com.example.miniconsole.bedwars.match.Match;
import com.example.miniconsole.bedwars.match.MatchManager;
import com.example.miniconsole.bedwars.match.StatsStore;
import com.example.miniconsole.bedwars.ui.Msg;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/**
 * /bw leave — выйти из матча (вещи вернутся)
 * /bw stats [ник] — статистика
 * /bw top — лучшие игроки
 * /bw info — что сейчас идёт
 * /bw stop, /bw event — для администраторов
 */
public final class BwCommands {
    private BwCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("bw")
                .then(Commands.literal("leave").executes(BwCommands::leave))
                .then(Commands.literal("info").executes(BwCommands::info))
                .then(Commands.literal("top").executes(BwCommands::top))
                .then(Commands.literal("mm")
                        .executes(c -> mmStats(c, c.getSource().getPlayerOrException().getGameProfile().getName()))
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> mmStats(c, StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("stats")
                        .executes(c -> stats(c, c.getSource().getPlayerOrException().getGameProfile().getName()))
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> stats(c, StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("stop").requires(s -> s.hasPermission(2)).executes(c -> {
                    boolean ok = MatchManager.get() != null && MatchManager.get().forceStop();
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Матч остановлен" : "Матча нет"), true);
                    return ok ? 1 : 0;
                }))
                .then(Commands.literal("event").requires(s -> s.hasPermission(2)).executes(c -> {
                    boolean ok = MatchManager.get() != null && MatchManager.get().forceEvent();
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Событие запущено" : "Матча нет"), false);
                    return ok ? 1 : 0;
                })));
    }

    private static int leave(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        com.example.miniconsole.murder.MurderManager mm = com.example.miniconsole.murder.MurderManager.get();
        if (mm != null && mm.leave(p)) return 1;
        if (MatchManager.get() != null) MatchManager.get().leave(p);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> c) {
        MatchManager mm = MatchManager.get();
        Match m = mm == null ? null : mm.match();
        c.getSource().sendSuccess(() -> Component.literal(Msg.PREFIX + (m == null ? "§7Матча нет. Садитесь за телевизор!" : m.summary())), false);
        return 1;
    }

    private static int stats(CommandContext<CommandSourceStack> c, String name) {
        StatsStore.Stats s = StatsStore.get(c.getSource().getServer()).find(name);
        if (s == null) {
            c.getSource().sendSuccess(() -> Component.literal(Msg.PREFIX + "§7Нет статистики для §f" + name), false);
            return 0;
        }
        String text = Msg.PREFIX + "§d" + s.name + "§7: игр §f" + s.games + "§7, побед §a" + s.wins
                + "§7, убийств §f" + s.kills + "§7, финалов §b" + s.finals + "§7, кроватей §e" + s.beds
                + "§7, K/D §f" + String.format(Locale.ROOT, "%.2f", s.kd());
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int top(CommandContext<CommandSourceStack> c) {
        var list = StatsStore.get(c.getSource().getServer()).top(5);
        c.getSource().sendSuccess(() -> Component.literal(Msg.PREFIX + "§6§lЛучшие игроки"), false);
        for (int i = 0; i < list.size(); i++) {
            StatsStore.Stats s = list.get(i);
            int n = i + 1;
            c.getSource().sendSuccess(() -> Component.literal("§e" + n + ". §f" + s.name + " §7— побед §a" + s.wins + "§7, финалов §b" + s.finals), false);
        }
        return 1;
    }

    private static int mmStats(CommandContext<CommandSourceStack> c, String name) {
        var e = com.example.miniconsole.murder.MurderStats.get(c.getSource().getServer()).find(name);
        String text = e == null ? Msg.PREFIX + "§7Нет статистики Murder Mystery для §f" + name : Msg.PREFIX + e.line();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return e == null ? 0 : 1;
    }
}
