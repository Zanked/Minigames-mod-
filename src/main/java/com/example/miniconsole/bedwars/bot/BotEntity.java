package com.example.miniconsole.bedwars.bot;

import com.example.miniconsole.bedwars.core.BotState;
import com.example.miniconsole.bedwars.core.Upgrade;
import com.example.miniconsole.bedwars.match.Kit;
import com.example.miniconsole.bedwars.match.Match;
import com.example.miniconsole.bedwars.match.MatchTeam;
import com.example.miniconsole.bedwars.match.Participant;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Бот-игрок: выглядит как игрок (модель и скины игрока), носит обычную броню и мечи.
 * Не сохраняется в мир — живёт только в матче. Всё поведение — в {@link BotBrain}.
 */
public class BotEntity extends PathfinderMob {
    private Match match;
    private Participant part;
    private BotBrain brain;
    private ItemStack forcedHand = ItemStack.EMPTY;

    public BotEntity(EntityType<? extends BotEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(false);
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.31)
                .add(Attributes.FOLLOW_RANGE, 96.0)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.STEP_HEIGHT, 0.6);
    }

    public static BotEntity create(ServerLevel level, Match m, Participant p, Vec3 pos, float yaw) {
        BotEntity b = BotRegistry.BOT.get().create(level);
        if (b == null) return null;
        b.match = m;
        b.part = p;
        b.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        b.setYHeadRot(yaw);
        b.setCustomName(Component.literal(p.team.chat + p.name));
        b.setCustomNameVisible(true);
        b.brain = new BotBrain(b, m, p);
        b.refreshEquipment();
        level.addFreshEntity(b);
        return b;
    }

    public BotBrain brain() {
        return brain;
    }

    public Participant participant() {
        return part;
    }

    public Match match() {
        return match;
    }

    // ------------------------------------------------------------ снаряжение

    /** Броня, меч и зачарования по уровням участника и командным улучшениям. */
    public void refreshEquipment() {
        if (match == null || part == null) return;
        MatchTeam t = match.team(part);
        ServerLevel level = (ServerLevel) level();
        BotState s = part.botState;
        setItemSlot(EquipmentSlot.HEAD, Kit.armor(level, EquipmentSlot.HEAD, 0, t));
        setItemSlot(EquipmentSlot.CHEST, Kit.armor(level, EquipmentSlot.CHEST, 0, t));
        setItemSlot(EquipmentSlot.LEGS, Kit.armor(level, EquipmentSlot.LEGS, part.armorTier, t));
        setItemSlot(EquipmentSlot.FEET, Kit.armor(level, EquipmentSlot.FEET, part.armorTier, t));
        if (forcedHand.isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, Kit.sword(level, s.swordTier, t));
        for (Upgrade u : Upgrade.values()) s.teamUpgrades.put(u, t.level(u));
    }

    /** Взять в руку предмет (шерсть при постройке, кирку при копании); EMPTY — вернуть меч. */
    public void hold(ItemStack stack) {
        if (stack.isEmpty()) {
            if (!forcedHand.isEmpty()) {
                forcedHand = ItemStack.EMPTY;
                refreshEquipment();
            }
            return;
        }
        if (ItemStack.isSameItem(forcedHand, stack)) return;
        forcedHand = stack;
        setItemSlot(EquipmentSlot.MAINHAND, stack);
    }

    public ItemStack swordStack() {
        return Kit.sword((ServerLevel) level(), part.botState.swordTier, match.team(part));
    }

    // ------------------------------------------------------------ жизнь

    @Override
    protected void registerGoals() {
        // поведение целиком в BotBrain
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (brain == null || match == null || match.phase() != Match.Phase.RUNNING) {
            if (match == null) discard(); // после перезагрузки мира бот без матча не нужен
            return;
        }
        brain.tick();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    /** Удар мечом «как у игрока»: урон по уровню меча, Острота, крит в падении, отбрасывание при беге. */
    public void strike(LivingEntity target, boolean crit, boolean sprintHit) {
        BotState s = part.botState;
        float dmg = switch (s.swordTier) {
            case 1 -> 5f;
            case 2 -> 6f;
            case 3 -> 7f;
            default -> 4f;
        };
        if (s.level(Upgrade.SHARPNESS) > 0) dmg += 1f;
        if (crit) dmg *= 1.5f;
        swing(InteractionHand.MAIN_HAND, true);
        boolean hit = target.hurt(damageSources().mobAttack(this), dmg);
        if (hit && sprintHit) {
            double yaw = Math.toRadians(getYRot());
            target.knockback(0.45, Math.sin(yaw), -Math.cos(yaw));
            target.hurtMarked = true;
        }
        if (hit && crit && level() instanceof ServerLevel sl) {
            sl.getChunkSource().broadcastAndSend(this, new net.minecraft.network.protocol.game.ClientboundAnimatePacket(target, 4));
        }
    }
}
