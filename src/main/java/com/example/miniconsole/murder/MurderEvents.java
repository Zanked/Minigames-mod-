package com.example.miniconsole.murder;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.bedwars.ui.Msg;
import com.example.miniconsole.murder.bot.MurderBot;
import com.example.miniconsole.murder.core.MurderCore.Role;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Правила Murder Mystery на его арене. С BedWars не пересекается: другое измерение. */
@EventBusSubscriber(modid = MiniConsole.MODID)
public final class MurderEvents {
    private MurderEvents() {}

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        MurderManager.init(e.getServer());
        ServerLevel arena = MurderWorld.level(e.getServer());
        if (arena != null) MurderWorld.forceChunks(arena, false);
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        MurderManager.shutdown();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MurderManager mm = MurderManager.get();
        if (mm != null) mm.tick();
    }

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent e) {
        e.addListener(new MurderMap.Registry());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        MurderManager mm = MurderManager.get();
        if (mm != null && e.getEntity() instanceof ServerPlayer sp) mm.onLogout(sp);
    }

    private static MurderMatch match(Level level) {
        if (!MurderWorld.isArena(level)) return null;
        MurderManager mm = MurderManager.get();
        return mm == null ? null : mm.match();
    }

    private static boolean editor(Entity e) {
        return e instanceof ServerPlayer sp && sp.isCreative() && sp.hasPermissions(2);
    }

    // ------------------------------------------------------------ урон: только меч убийцы, его бросок и стрелы

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent e) {
        LivingEntity victim = e.getEntity();
        if (!MurderWorld.isArena(victim.level())) return;
        e.setCanceled(true); // весь обычный урон на арене выключен; смерти решает матч
        MurderMatch m = match(victim.level());
        if (m == null || m.phase() != MurderMatch.Phase.RUNNING) return;
        MurderParticipant vp = m.participant(victim);
        if (vp == null) return;
        DamageSource src = e.getSource();
        Entity direct = src.getDirectEntity();
        MurderParticipant ap = m.participant(src.getEntity());
        if (direct instanceof AbstractArrow arrow) {
            arrow.discard();
            m.arrowHit(ap, vp);
            return;
        }
        if (direct instanceof Snowball) return; // бросок меча обрабатывается при попадании снаряда
        if (ap != null && direct == src.getEntity() && direct instanceof LivingEntity attacker
                && attacker.getMainHandItem().is(Items.IRON_SWORD)) {
            m.melee(ap, vp);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (!MurderWorld.isArena(e.getEntity().level())) return;
        if (e.getEntity() instanceof ServerPlayer || e.getEntity() instanceof MurderBot) {
            e.setCanceled(true);
            e.getEntity().setHealth(e.getEntity().getMaxHealth());
        }
    }

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent e) {
        // стрелы решаем при попадании, а не через урон: на Мирной сложности урон по игроку не доходит до событий
        if (e.getProjectile() instanceof AbstractArrow a && MurderWorld.isArena(a.level())
                && e.getRayTraceResult() instanceof EntityHitResult hit) {
            MurderMatch m = match(a.level());
            if (m == null) return;
            MurderParticipant victim = m.participant(hit.getEntity());
            if (victim == null) return;
            MurderParticipant shooter = m.participant(a.getOwner());
            e.setCanceled(true);
            a.discard();
            if (shooter != victim && m.phase() == MurderMatch.Phase.RUNNING) m.arrowHit(shooter, victim);
            return;
        }
        if (!(e.getProjectile() instanceof Snowball s) || !s.getTags().contains("mm_sword")) return;
        MurderMatch m = match(s.level());
        if (m == null) return;
        if (e.getRayTraceResult() instanceof EntityHitResult hit) {
            MurderParticipant victim = m.participant(hit.getEntity());
            MurderParticipant thrower = m.participant(s.getOwner());
            if (victim != null && victim != thrower) m.swordHit(thrower, victim);
        }
    }

    /** Стрелы на арене нельзя подобрать с земли — стрелы выдаёт только игра. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (e.getEntity() instanceof AbstractArrow a && MurderWorld.isArena(e.getLevel())) a.pickup = AbstractArrow.Pickup.DISALLOWED;
    }

    // ------------------------------------------------------------ предметы

    @SubscribeEvent
    public static void onPickupPre(ItemEntityPickupEvent.Pre e) {
        if (!MurderWorld.isArena(e.getPlayer().level())) return;
        MurderMatch m = match(e.getPlayer().level());
        MurderParticipant p = m == null ? null : m.participant(e.getPlayer());
        var item = e.getItemEntity();
        if (p == null || !p.active()) {
            e.setCanPickup(TriState.FALSE);
            return;
        }
        if (item.getItem().is(Items.GOLD_INGOT)) return;
        if (item.getTags().contains("mm_bow") && m.canPickBow(p)) return;
        e.setCanPickup(TriState.FALSE);
    }

    @SubscribeEvent
    public static void onPickupPost(ItemEntityPickupEvent.Post e) {
        MurderMatch m = match(e.getPlayer().level());
        MurderParticipant p = m == null ? null : m.participant(e.getPlayer());
        if (p == null) return;
        int n = e.getOriginalStack().getCount() - e.getCurrentStack().getCount();
        if (e.getOriginalStack().is(Items.GOLD_INGOT)) m.gold(p, n);
        else if (e.getOriginalStack().is(Items.BOW)) m.bowPicked(p);
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent e) {
        if (!MurderWorld.isArena(e.getPlayer().level())) return;
        e.setCanceled(true);
        e.getPlayer().getInventory().add(e.getEntity().getItem().copy());
    }

    // ------------------------------------------------------------ бросок меча, рычаги, блоки

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || !e.getItemStack().is(Items.IRON_SWORD)) return;
        MurderMatch m = match(sp.level());
        MurderParticipant p = m == null ? null : m.participant(sp);
        if (p == null || p.role != Role.MURDERER) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (sp.getCooldowns().isOnCooldown(Items.IRON_SWORD)) return;
        if (m.throwSword(p, sp, sp.getXRot(), sp.getYRot())) {
            sp.getCooldowns().addCooldown(Items.IRON_SWORD, com.example.miniconsole.murder.core.MurderCore.Balance.SWORD_THROW_COOLDOWN);
            sp.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || !MurderWorld.isArena(sp.level())) return;
        if (editor(sp)) return;
        MurderMatch m = match(sp.level());
        var state = sp.level().getBlockState(e.getPos());
        if (state.getBlock() instanceof LeverBlock && m != null) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            if (m.useLever(e.getPos())) Msg.bar(sp, "§dЧто-то щёлкнуло...");
            return;
        }
        if (state.getBlock() instanceof net.minecraft.world.level.block.ButtonBlock && m != null) {
            int trap = m.trapAt(e.getPos());
            if (trap >= 0) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
                if (!m.triggerTrap(trap, m.participant(sp))) Msg.bar(sp, "§7Ловушка перезаряжается...");
                return;
            }
        }
        // сундук в тайнике можно открыть; остальное — декорации
        // (ПКМ мечом по блоку: блок не «используется», дальше сработает бросок через RightClickItem)
        if (!state.is(net.minecraft.world.level.block.Blocks.CHEST)) e.setUseBlock(TriState.FALSE);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof Level l && MurderWorld.isArena(l) && !editor(e.getPlayer())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof Level l && MurderWorld.isArena(l) && !editor(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onChat(ServerChatEvent e) {
        MurderManager mm = MurderManager.get();
        MurderMatch m = mm == null ? null : mm.match();
        if (m == null || m.phase() == MurderMatch.Phase.DONE) return;
        ServerPlayer sp = e.getPlayer();
        if (!m.participants.containsKey(sp.getUUID())) return;
        String text = e.getRawText();
        m.server.execute(() -> m.chat.onHumanChat(sp, text));
    }
}
