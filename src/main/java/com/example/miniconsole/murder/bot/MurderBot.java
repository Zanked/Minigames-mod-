package com.example.miniconsole.murder.bot;

import com.example.miniconsole.murder.MurderMatch;
import com.example.miniconsole.murder.MurderParticipant;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Бот Murder Mystery (модель и скины игрока). Он же — «тело» погибшего: лежит без движения до конца раунда.
 * Не сохраняется в мир.
 */
public class MurderBot extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> CORPSE = SynchedEntityData.defineId(MurderBot.class, EntityDataSerializers.BOOLEAN);

    private MurderMatch match;
    private MurderParticipant part;
    private MurderBrain brain;

    public MurderBot(EntityType<? extends MurderBot> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(false);
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0f);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(CORPSE, false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 128.0)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.STEP_HEIGHT, 0.6);
    }

    public static MurderBot create(ServerLevel level, MurderMatch m, MurderParticipant p, Vec3 pos, float yaw) {
        MurderBot b = MurderRegistry.BOT.get().create(level);
        if (b == null) return null;
        b.match = m;
        b.part = p;
        b.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        b.setYHeadRot(yaw);
        b.setCustomName(Component.literal(p.name));
        b.setCustomNameVisible(false);    // как у игроков в Murder Mystery: ников не видно
        b.brain = new MurderBrain(b, m, p);
        level.addFreshEntity(b);
        return b;
    }

    /** Тело погибшего: лежит, ничего не делает, ни с чем не сталкивается. */
    public static MurderBot corpse(ServerLevel level, String name, Vec3 pos, float yaw) {
        MurderBot b = MurderRegistry.BOT.get().create(level);
        if (b == null) return null;
        b.entityData.set(CORPSE, true);
        b.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        b.setCustomName(Component.literal(name));
        b.setCustomNameVisible(false);
        b.setNoAi(true);
        b.setInvulnerable(true);
        b.setSilent(true);
        b.setPose(Pose.SLEEPING);
        level.addFreshEntity(b);
        return b;
    }

    public boolean isCorpse() {
        return entityData.get(CORPSE);
    }

    public MurderBrain brain() {
        return brain;
    }

    public MurderParticipant participant() {
        return part;
    }

    public void hold(ItemStack stack) {
        if (!ItemStack.isSameItem(getMainHandItem(), stack) || stack.isEmpty() != getMainHandItem().isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, stack);
        }
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (isCorpse()) return;
        if (brain == null || match == null) {
            discard();
            return;
        }
        if (match.phase() == MurderMatch.Phase.RUNNING) brain.tick();
    }

    @Override
    public boolean isPushable() {
        return !isCorpse() && super.isPushable();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isCorpse() && super.hurt(source, amount);
    }

    @Override
    public void swing(InteractionHand hand) {
        swing(hand, true);
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }
}
