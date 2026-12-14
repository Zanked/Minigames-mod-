package com.example.miniconsole.bedwars.bot;

import com.example.miniconsole.MiniConsole;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;

/**
 * Урон ботов по игрокам. Обычный «урон моба» зависит от сложности мира: на Мирной он равен нулю
 * (боты не могли ударить игрока), на Лёгкой — вдвое слабее. Свои типы урона со scaling=never бьют одинаково.
 */
public final class BotDamage {
    private BotDamage() {}

    public static final ResourceKey<DamageType> ATTACK = key("bot_attack");
    public static final ResourceKey<DamageType> ARROW = key("bot_arrow");

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, name));
    }

    public static DamageSource melee(LivingEntity bot) {
        return new DamageSource(bot.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ATTACK), bot);
    }

    public static DamageSource arrow(Entity arrow, Entity owner) {
        return new DamageSource(arrow.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ARROW), arrow, owner);
    }

    /** Попадание стрелы бота: урон как у ванильной стрелы, но без зависимости от сложности. */
    public static void arrowHit(AbstractArrow a, LivingEntity target, Entity owner) {
        double speed = a.getDeltaMovement().length();
        int dmg = Mth.ceil(Mth.clamp(speed * a.getBaseDamage(), 0.0, Integer.MAX_VALUE));
        if (a.isCritArrow()) dmg += a.getRandom().nextInt(dmg / 2 + 2);
        if (target.hurt(arrow(a, owner), dmg)) {
            Vec3Knock.push(a, target);
        }
        a.discard();
    }

    private static final class Vec3Knock {
        static void push(AbstractArrow a, LivingEntity target) {
            var v = a.getDeltaMovement().multiply(1, 0, 1);
            if (v.lengthSqr() > 1e-4) {
                v = v.normalize().scale(0.35);
                target.push(v.x, 0.1, v.z);
                target.hurtMarked = true;
            }
        }
    }
}
