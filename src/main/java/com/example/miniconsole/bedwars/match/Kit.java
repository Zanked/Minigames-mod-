package com.example.miniconsole.bedwars.match;

import com.example.miniconsole.bedwars.TeamColor;
import com.example.miniconsole.bedwars.core.Balance;
import com.example.miniconsole.bedwars.core.Offer;
import com.example.miniconsole.bedwars.core.Upgrade;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.List;
import java.util.Optional;

/** Сборка снаряжения: стартовый набор, покупки, перезачарование после командных улучшений. Только ванильные предметы. */
public final class Kit {
    private Kit() {}

    public static final String KIT_TAG = "bw_kit";

    private static final Item[] SWORDS = {Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.DIAMOND_SWORD};
    private static final Item[] PICKS = {Items.WOODEN_PICKAXE, Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE};
    private static final Item[] AXES = {Items.WOODEN_AXE, Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.DIAMOND_AXE};
    private static final Item[][] LEGS_BOOTS = {
            {Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
            {Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
            {Items.IRON_LEGGINGS, Items.IRON_BOOTS},
            {Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS}};

    public static Holder<Enchantment> ench(ServerLevel level, ResourceKey<Enchantment> key) {
        return level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
    }

    private static ItemStack kit(ItemStack s) {
        s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        CompoundTag t = new CompoundTag();
        t.putBoolean(KIT_TAG, true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    public static final String TRACKER_TAG = "bw_tracker";

    /** Обычный компас, который сервер раз в секунду наводит на ближайшего врага. */
    public static ItemStack tracker() {
        ItemStack s = new ItemStack(Items.COMPASS);
        s.set(DataComponents.CUSTOM_NAME, Component.literal("Компас-трекер").withStyle(st -> st.withItalic(false)));
        CompoundTag t = new CompoundTag();
        t.putBoolean(TRACKER_TAG, true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    public static boolean isTracker(ItemStack s) {
        if (!s.is(Items.COMPASS)) return false;
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d != null && d.copyTag().getBoolean(TRACKER_TAG);
    }

    public static boolean isKit(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d != null && d.copyTag().getBoolean(KIT_TAG);
    }

    // ------------------------------------------------------------ отдельные предметы

    public static ItemStack sword(ServerLevel level, int tier, MatchTeam team) {
        ItemStack s = kit(new ItemStack(SWORDS[Math.max(0, Math.min(3, tier))]));
        if (team.level(Upgrade.SHARPNESS) > 0) s.enchant(ench(level, Enchantments.SHARPNESS), 1);
        return s;
    }

    public static ItemStack pickaxe(ServerLevel level, int tier) {
        ItemStack s = kit(new ItemStack(PICKS[Math.max(1, Math.min(4, tier))]));
        s.enchant(ench(level, Enchantments.EFFICIENCY), tier >= 4 ? 3 : tier >= 3 ? 2 : 1);
        return s;
    }

    public static ItemStack axe(ServerLevel level, int tier) {
        ItemStack s = kit(new ItemStack(AXES[Math.max(1, Math.min(4, tier))]));
        s.enchant(ench(level, Enchantments.EFFICIENCY), tier >= 4 ? 3 : tier >= 3 ? 2 : 1);
        return s;
    }

    public static ItemStack armor(ServerLevel level, EquipmentSlot slot, int tier, MatchTeam team) {
        Item item = switch (slot) {
            case HEAD -> Items.LEATHER_HELMET;
            case CHEST -> Items.LEATHER_CHESTPLATE;
            case LEGS -> LEGS_BOOTS[tier][0];
            default -> LEGS_BOOTS[tier][1];
        };
        ItemStack s = kit(new ItemStack(item));
        if (item == Items.LEATHER_HELMET || item == Items.LEATHER_CHESTPLATE
                || item == Items.LEATHER_LEGGINGS || item == Items.LEATHER_BOOTS) {
            s.set(DataComponents.DYED_COLOR, new DyedItemColor(team.color.leatherColor, false));
        }
        int prot = team.level(Upgrade.PROTECTION);
        if (prot > 0) s.enchant(ench(level, Enchantments.PROTECTION), prot);
        return s;
    }

    public static ItemStack bow(ServerLevel level, Offer kind) {
        ItemStack s = kit(new ItemStack(Items.BOW));
        if (kind == Offer.BOW_POWER) s.enchant(ench(level, Enchantments.POWER), 1);
        if (kind == Offer.BOW_FLAME) s.enchant(ench(level, Enchantments.FLAME), 1);
        return s;
    }

    public static ItemStack potion(String title, int color, Holder<MobEffect> effect, int ticks, int amplifier) {
        ItemStack s = new ItemStack(Items.POTION);
        s.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(color),
                List.of(new MobEffectInstance(effect, ticks, amplifier))));
        s.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(st -> st.withItalic(false)));
        return s;
    }

    /** Что выдаётся при покупке (кроме брони и инструментов — они через уровни). */
    public static ItemStack forOffer(ServerLevel level, Offer o, TeamColor color, MatchTeam team) {
        return switch (o) {
            case WOOL -> new ItemStack(color.woolItem, o.amount);
            case PLANKS -> new ItemStack(Items.OAK_PLANKS, o.amount);
            case END_STONE -> new ItemStack(Items.END_STONE, o.amount);
            case GLASS -> new ItemStack(color.glassItem, o.amount);
            case OBSIDIAN -> new ItemStack(Items.OBSIDIAN, o.amount);
            case LADDER -> new ItemStack(Items.LADDER, o.amount);
            case STONE_SWORD -> sword(level, 1, team);
            case IRON_SWORD -> sword(level, 2, team);
            case DIAMOND_SWORD -> sword(level, 3, team);
            case BOW, BOW_POWER, BOW_FLAME -> bow(level, o);
            case ARROWS -> new ItemStack(Items.ARROW, o.amount);
            case SHEARS -> kit(new ItemStack(Items.SHEARS));
            case TNT -> new ItemStack(Items.TNT);
            case FIRE_CHARGE -> new ItemStack(Items.FIRE_CHARGE);
            case GOLDEN_APPLE -> new ItemStack(Items.GOLDEN_APPLE);
            case ENDER_PEARL -> new ItemStack(Items.ENDER_PEARL);
            case WATER_BUCKET -> new ItemStack(Items.WATER_BUCKET);
            case TRACKER -> tracker();
            case POTION_SPEED -> potion("Зелье скорости II", 0x7CAFC6, MobEffects.MOVEMENT_SPEED, Balance.SPEED_TICKS, 1);
            case POTION_JUMP -> potion("Зелье прыгучести V", 0x22FF4C, MobEffects.JUMP, Balance.JUMP_TICKS, 4);
            case POTION_INVIS -> potion("Зелье невидимости", 0xF6F6F6, MobEffects.INVISIBILITY, Balance.INVIS_TICKS, 0);
            case POTION_SLOW_FALL -> potion("Зелье плавного падения", 0xF3CFB9, MobEffects.SLOW_FALLING, Balance.SLOW_FALL_TICKS, 0);
            default -> ItemStack.EMPTY; // броня, кирка, топор — отдельно
        };
    }

    // ------------------------------------------------------------ игрок

    /** Полный стартовый набор после (воз)рождения. */
    public static void equipFresh(ServerPlayer p, Participant part, MatchTeam team) {
        ServerLevel level = p.serverLevel();
        Inventory inv = p.getInventory();
        inv.clearContent();
        inv.add(sword(level, 0, team));
        if (part.pickTier > 0) inv.add(pickaxe(level, part.pickTier));
        if (part.axeTier > 0) inv.add(axe(level, part.axeTier));
        if (part.shears) inv.add(kit(new ItemStack(Items.SHEARS)));
        equipArmor(p, part, team);
        p.inventoryMenu.broadcastChanges();
    }

    public static void equipArmor(ServerPlayer p, Participant part, MatchTeam team) {
        ServerLevel level = p.serverLevel();
        p.setItemSlot(EquipmentSlot.HEAD, armor(level, EquipmentSlot.HEAD, 0, team));
        p.setItemSlot(EquipmentSlot.CHEST, armor(level, EquipmentSlot.CHEST, 0, team));
        p.setItemSlot(EquipmentSlot.LEGS, armor(level, EquipmentSlot.LEGS, part.armorTier, team));
        p.setItemSlot(EquipmentSlot.FEET, armor(level, EquipmentSlot.FEET, part.armorTier, team));
    }

    /** Убирает предметы указанного вида (например, старый меч при покупке нового). */
    public static void removeWhere(ServerPlayer p, java.util.function.Predicate<ItemStack> what) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (what.test(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    public static boolean isSword(ItemStack s) {
        return s.getItem() instanceof SwordItem;
    }

    public static boolean isPick(ItemStack s) {
        return s.getItem() instanceof PickaxeItem;
    }

    public static boolean isAxe(ItemStack s) {
        return s.getItem() instanceof AxeItem;
    }

    public static boolean isToolOrWeapon(ItemStack s) {
        return isSword(s) || isPick(s) || isAxe(s) || s.getItem() instanceof ShearsItem
                || s.getItem() instanceof BowItem || s.getItem() instanceof ArmorItem;
    }

    /** Лучший меч в инвентаре (для замены деревянного). */
    public static int bestSwordTier(ServerPlayer p) {
        int best = -1;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            Item it = inv.getItem(i).getItem();
            for (int t = 0; t < SWORDS.length; t++) if (it == SWORDS[t]) best = Math.max(best, t);
        }
        return best;
    }

    /** После покупки Остроты/Защиты — перезачаровать всё, что уже есть у игрока. */
    public static void refreshEnchants(ServerPlayer p, Participant part, MatchTeam team) {
        ServerLevel level = p.serverLevel();
        Inventory inv = p.getInventory();
        if (team.level(Upgrade.SHARPNESS) > 0) {
            Holder<Enchantment> sharp = ench(level, Enchantments.SHARPNESS);
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (isSword(s) && s.getEnchantments().getLevel(sharp) < 1) s.enchant(sharp, 1);
            }
        }
        equipArmor(p, part, team);
        p.inventoryMenu.broadcastChanges();
    }

    // ------------------------------------------------------------ ресурсы

    public static Item currencyItem(com.example.miniconsole.bedwars.core.Currency c) {
        return switch (c) {
            case IRON -> Items.IRON_INGOT;
            case GOLD -> Items.GOLD_INGOT;
            case DIAMOND -> Items.DIAMOND;
            case EMERALD -> Items.EMERALD;
        };
    }

    public static int count(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    /** Снимает {@code amount} предметов; false — если не хватило (тогда ничего не снято). */
    public static boolean take(ServerPlayer p, Item item, int amount) {
        if (count(p, item) < amount) return false;
        Inventory inv = p.getInventory();
        int left = amount;
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) {
                int n = Math.min(left, s.getCount());
                s.shrink(n);
                left -= n;
            }
        }
        return true;
    }

    public static void give(ServerPlayer p, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }
}
