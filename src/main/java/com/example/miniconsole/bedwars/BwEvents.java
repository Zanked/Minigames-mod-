package com.example.miniconsole.bedwars;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.bedwars.core.Balance;
import com.example.miniconsole.bedwars.match.Kit;
import com.example.miniconsole.bedwars.match.Match;
import com.example.miniconsole.bedwars.match.MatchManager;
import com.example.miniconsole.bedwars.match.MatchTeam;
import com.example.miniconsole.bedwars.match.Participant;
import com.example.miniconsole.bedwars.shop.ShopScreens;
import com.example.miniconsole.bedwars.ui.Msg;
import com.example.miniconsole.bedwars.world.ArenaWorld;
import com.example.miniconsole.bedwars.world.MapRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Правила BedWars на арене: блоки, кровати, урон, смерть, огненные шары, TNT, магазины. */
@EventBusSubscriber(modid = MiniConsole.MODID)
public final class BwEvents {
    private BwEvents() {}

    // ------------------------------------------------------------ жизненный цикл

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent e) {
        MatchManager.init(e.getServer());
        ServerLevel arena = ArenaWorld.level(e.getServer());
        if (arena != null) ArenaWorld.forceChunks(arena, false);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent e) {
        MatchManager.shutdown();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MatchManager mm = MatchManager.get();
        if (mm != null) mm.tick();
    }

    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent e) {
        e.addListener(new MapRegistry());
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        BwCommands.register(e.getDispatcher());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        MatchManager mm = MatchManager.get();
        if (mm != null && e.getEntity() instanceof ServerPlayer sp) mm.onLogin(sp);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        MatchManager mm = MatchManager.get();
        if (mm != null && e.getEntity() instanceof ServerPlayer sp) mm.onLogout(sp);
    }

    // ------------------------------------------------------------ помощники

    /** Идущий матч в этом мире (или null). */
    private static Match running(LevelAccessor level) {
        if (!(level instanceof Level l) || !ArenaWorld.isArena(l)) return null;
        MatchManager mm = MatchManager.get();
        Match m = mm == null ? null : mm.match();
        return m != null && m.phase() == Match.Phase.RUNNING ? m : null;
    }

    private static boolean isEditor(Entity e) {
        MatchManager mm = MatchManager.get();
        return e instanceof ServerPlayer sp && sp.isCreative() && sp.hasPermissions(2)
                && (mm == null || !mm.isPlaying(sp));
    }

    private static boolean isGlass(BlockState s) {
        return s.is(Blocks.GLASS) || s.getBlock() instanceof StainedGlassBlock;
    }

    /** Что можно ставить на арене — только блоки из магазина. */
    private static boolean allowedBlock(BlockState s) {
        return s.is(BlockTags.WOOL) || s.is(Blocks.OAK_PLANKS) || s.is(Blocks.END_STONE) || isGlass(s)
                || s.is(Blocks.OBSIDIAN) || s.is(Blocks.LADDER) || s.is(Blocks.TNT);
    }

    // ------------------------------------------------------------ блоки

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof Level level) || !ArenaWorld.isArena(level)) return;
        if (isEditor(e.getPlayer())) return;
        Match m = running(level);
        if (m == null) {
            e.setCanceled(true);
            return;
        }
        BlockPos pos = e.getPos();
        Participant p = m.participant(e.getPlayer());
        if (p == null || !p.alive()) {
            e.setCanceled(true);
            return;
        }
        if (e.getState().getBlock() instanceof BedBlock) {
            e.setCanceled(true);
            MatchTeam owner = m.bedOwner(pos);
            if (owner == null) return;
            if (owner.color == p.team) {
                Msg.bar((ServerPlayer) e.getPlayer(), "§cЭто ваша кровать!");
                return;
            }
            m.destroyBed(owner, p);
            return;
        }
        if (!m.isPlaced(pos)) {
            e.setCanceled(true);
            Msg.bar((ServerPlayer) e.getPlayer(), "§cЛомать можно только поставленные блоки");
            return;
        }
        m.placed.remove(pos.asLong());
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getLevel() instanceof Level level) || !ArenaWorld.isArena(level)) return;
        if (isEditor(e.getEntity())) return;
        Match m = running(level);
        Participant p = m == null ? null : m.participant(e.getEntity());
        if (m == null || p == null || !p.alive()) {
            e.setCanceled(true);
            return;
        }
        BlockPos pos = e.getPos();
        BlockState state = e.getPlacedBlock();
        ServerPlayer sp = e.getEntity() instanceof ServerPlayer s ? s : null;
        if (!allowedBlock(state)) {
            e.setCanceled(true);
            if (sp != null) Msg.bar(sp, "§cЭтот блок здесь ставить нельзя");
            return;
        }
        String denied = m.placeDenied(pos);
        if (denied != null) {
            e.setCanceled(true);
            if (sp != null) Msg.bar(sp, "§c" + denied);
            return;
        }
        m.placed.add(pos.asLong());
        if (state.is(Blocks.TNT)) {
            LivingEntity owner = e.getEntity() instanceof LivingEntity le ? le : null;
            m.later(1, () -> primeTnt(m, pos, owner));
        }
    }

    /** TNT поджигается сам сразу после установки. */
    public static void primeTnt(Match m, BlockPos pos, LivingEntity owner) {
        if (!m.level.getBlockState(pos).is(Blocks.TNT)) return;
        m.level.removeBlock(pos, false);
        m.placed.remove(pos.asLong());
        PrimedTnt tnt = new PrimedTnt(m.level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, owner);
        tnt.setFuse(Balance.TNT_FUSE);
        m.level.addFreshEntity(tnt);
    }

    /** Взрывы ломают только поставленные игроками блоки, и не стекло. */
    @SubscribeEvent
    public static void onExplode(ExplosionEvent.Detonate e) {
        Level level = e.getLevel();
        if (!ArenaWorld.isArena(level)) return;
        MatchManager mm = MatchManager.get();
        Match m = mm == null ? null : mm.match();
        if (m == null) {
            e.getAffectedBlocks().clear();
            return;
        }
        e.getAffectedBlocks().removeIf(pos -> {
            BlockState s = level.getBlockState(pos);
            if (!m.isPlaced(pos) || isGlass(s) || s.getBlock() instanceof BedBlock) return true;
            m.placed.remove(pos.asLong());
            return false;
        });
    }

    // ------------------------------------------------------------ огненный шар

    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent e) {
        Projectile proj = e.getProjectile();
        if (!ArenaWorld.isArena(proj.level())) return;
        // стрела бота по игроку: свой урон, который не обнуляется на Мирной сложности
        if (proj instanceof net.minecraft.world.entity.projectile.AbstractArrow a
                && a.getOwner() instanceof com.example.miniconsole.bedwars.bot.BotEntity owner
                && e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit
                && hit.getEntity() instanceof ServerPlayer target) {
            e.setCanceled(true);
            com.example.miniconsole.bedwars.bot.BotDamage.arrowHit(a, target, owner);
            return;
        }
        if (!(proj instanceof LargeFireball fb)) return;
        e.setCanceled(true);
        Vec3 at = e.getRayTraceResult().getLocation();
        proj.level().explode(fb, at.x, at.y, at.z, Balance.FIREBALL_POWER, false, Level.ExplosionInteraction.TNT);
        fb.discard();
    }

    private static boolean launchFireball(ServerPlayer sp, ItemStack stack) {
        Match m = running(sp.level());
        Participant p = m == null ? null : m.participant(sp);
        if (p == null || !p.alive()) return false;
        if (sp.getCooldowns().isOnCooldown(Items.FIRE_CHARGE)) return true;
        Vec3 look = sp.getLookAngle();
        LargeFireball fb = new LargeFireball(sp.level(), sp, look, 1);
        fb.setPos(sp.getX() + look.x * 1.2, sp.getEyeY() - 0.2 + look.y * 1.2, sp.getZ() + look.z * 1.2);
        fb.setDeltaMovement(look.scale(1.4));
        sp.level().addFreshEntity(fb);
        sp.getCooldowns().addCooldown(Items.FIRE_CHARGE, Balance.FIREBALL_COOLDOWN);
        if (!sp.isCreative()) stack.shrink(1);
        sp.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        return true;
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || !e.getItemStack().is(Items.FIRE_CHARGE)) return;
        if (launchFireball(sp, e.getItemStack())) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || !ArenaWorld.isArena(sp.level())) return;
        if (e.getItemStack().is(Items.FIRE_CHARGE)) {
            if (launchFireball(sp, e.getItemStack())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }
        // сундук чужой команды закрыт, пока она в игре
        Match running = running(sp.level());
        if (running != null) {
            MatchTeam chestOwner = running.chestOwner(e.getPos());
            Participant me = running.participant(sp);
            if (chestOwner != null && (me == null || (me.team != chestOwner.color && !chestOwner.eliminated))) {
                e.setUseBlock(TriState.FALSE);
                Msg.bar(sp, "§cЭто сундук команды " + chestOwner.color.colored());
                return;
            }
        }
        // на кровати не спим и точку возрождения не ставим, но блоки рядом ставить можно
        if (sp.level().getBlockState(e.getPos()).getBlock() instanceof BedBlock) e.setUseBlock(TriState.FALSE);
    }

    // ------------------------------------------------------------ магазины

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getTarget() instanceof Villager v) || !ArenaWorld.isArena(v.level())) return;
        boolean item = v.getTags().contains("bw_shop_item"), upgrade = v.getTags().contains("bw_shop_upgrade");
        if (!item && !upgrade) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (!(e.getEntity() instanceof ServerPlayer sp) || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        Match m = running(sp.level());
        Participant p = m == null ? null : m.participant(sp);
        if (p == null || !p.alive()) return;
        if (item) ShopScreens.openShop(m, p, sp);
        else ShopScreens.openUpgrades(m, p, sp);
    }

    // ------------------------------------------------------------ урон и смерть

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent e) {
        LivingEntity victim = e.getEntity();
        if (!ArenaWorld.isArena(victim.level())) return;
        if (victim instanceof Villager) {
            e.setCanceled(true);
            return;
        }
        Match m = running(victim.level());
        if (m == null) {
            // арена между матчами или празднование победы — никто не получает урон
            if (victim instanceof ServerPlayer || victim instanceof com.example.miniconsole.bedwars.bot.BotEntity) e.setCanceled(true);
            return;
        }
        Participant vp = m.participant(victim);
        if (vp == null) {
            if (victim instanceof ServerPlayer) e.setCanceled(true); // зрители
            return;
        }
        if (vp.protectionTicks > 0 && !e.getSource().is(DamageTypes.FELL_OUT_OF_WORLD)) {
            e.setCanceled(true);
            return;
        }
        DamageSource src = e.getSource();
        Participant ap = m.participant(src.getEntity());
        if (ap != null && ap != vp && ap.team == vp.team) {
            e.setCanceled(true);
            return;
        }
        if (ap == vp && src.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            e.setAmount(e.getAmount() * 0.4f); // свой огненный шар/TNT бьёт слабо — можно «прыгать»
        }
        if (ap != null && ap != vp) m.tagCombat(vp, ap);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity victim = e.getEntity();
        if (!ArenaWorld.isArena(victim.level())) return;
        MatchManager mm = MatchManager.get();
        Match any = mm == null ? null : mm.match();
        Participant vp = any == null ? null : any.participant(victim);
        if (vp == null) return;
        e.setCanceled(true);
        victim.setHealth(victim.getMaxHealth());
        Match m = running(victim.level());
        if (m == null) return; // празднование: просто не умираем
        Participant killer = m.participant(e.getSource().getEntity());
        m.kill(vp, killer, e.getSource().is(DamageTypes.FELL_OUT_OF_WORLD));
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent e) {
        if (!ArenaWorld.isArena(e.getPlayer().level())) return;
        if (Kit.isKit(e.getEntity().getItem())) {
            e.setCanceled(true);
            if (e.getPlayer() instanceof ServerPlayer sp) {
                Kit.give(sp, e.getEntity().getItem().copy());
                Msg.bar(sp, "§cСнаряжение выбросить нельзя");
            }
        }
    }

    // ------------------------------------------------------------ раздел ресурсов и чат

    @SubscribeEvent
    public static void onPickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post e) {
        if (!(e.getPlayer() instanceof ServerPlayer sp) || !ArenaWorld.isArena(sp.level())) return;
        Match m = running(sp.level());
        if (m == null) return;
        Participant p = m.participant(sp);
        if (p == null) return;
        MatchTeam t = m.team(p);
        if (!e.getItemEntity().getTags().contains(Match.genTag(t))) return;
        int taken = e.getOriginalStack().getCount() - e.getCurrentStack().getCount();
        m.shareGenerator(p, e.getOriginalStack().getItem(), taken);
    }

    @SubscribeEvent
    public static void onChat(net.neoforged.neoforge.event.ServerChatEvent e) {
        MatchManager mm = MatchManager.get();
        Match m = mm == null ? null : mm.match();
        if (m == null || m.phase() == Match.Phase.DONE) return;
        ServerPlayer sp = e.getPlayer();
        if (!m.participants.containsKey(sp.getUUID()) && sp.level() != m.level) return;
        String text = e.getRawText();
        m.server.execute(() -> m.chat.onHumanChat(sp, text));
    }
}
