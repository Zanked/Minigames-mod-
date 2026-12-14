package com.example.miniconsole.console;

import com.example.miniconsole.bedwars.match.MatchManager;
import com.example.miniconsole.bedwars.shop.ButtonMenu;
import com.example.miniconsole.murder.MurderManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

/** Приставка: ПКМ по телевизору — выбор диска (игры). Каждая игра дальше открывает своё лобби. */
public final class ConsoleHub {
    private ConsoleHub() {}

    public static void open(ServerPlayer p, BlockPos tv) {
        MatchManager bw = MatchManager.get();
        MurderManager mm = MurderManager.get();
        ButtonMenu.open(p, "Выбор диска", 3, menu -> {
            menu.button(11, ButtonMenu.icon(Items.RED_BED, 1, "§d§lBED§f§lWARS", "§74 команды, кровати, мосты, боты",
                    bw != null && bw.match() != null ? "§eИдёт матч" : "§aНажми, чтобы вставить диск"), who -> {
                who.closeContainer();
                if (bw != null) bw.onTvUse(who, tv);
            });
            menu.button(15, ButtonMenu.icon(Items.IRON_SWORD, 1, "§c§lMURDER §f§lMYSTERY", "§7Невиновные, детектив и убийца",
                    mm != null && mm.match() != null ? "§eИдёт раунд" : "§aНажми, чтобы вставить диск"), who -> {
                who.closeContainer();
                if (mm != null) mm.onTvUse(who, tv);
            });
            for (int i = 0; i < 27; i++) if (i != 11 && i != 15) menu.set(i, ButtonMenu.icon(Items.BLACK_STAINED_GLASS_PANE, 1, " "));
        });
    }
}
