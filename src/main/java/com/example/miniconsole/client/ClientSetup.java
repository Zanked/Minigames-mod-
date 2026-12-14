package com.example.miniconsole.client;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.bedwars.bot.BotEntity;
import com.example.miniconsole.bedwars.bot.BotRegistry;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Клиент: бот рисуется моделью игрока с ванильными скинами и бронёй. */
@EventBusSubscriber(modid = MiniConsole.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(BotRegistry.BOT.get(), BotRenderer::new);
        e.registerEntityRenderer(com.example.miniconsole.murder.bot.MurderRegistry.BOT.get(), HumanRenderer::new);
    }

    public static final class BotRenderer extends HumanoidMobRenderer<BotEntity, PlayerModel<BotEntity>> {
        private static final String[] SKINS = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};
        static final ResourceLocation[] TEXTURES = new ResourceLocation[SKINS.length];

        static {
            for (int i = 0; i < SKINS.length; i++) {
                TEXTURES[i] = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/" + SKINS[i] + ".png");
            }
        }

        public BotRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
            addLayer(new HumanoidArmorLayer<>(this,
                    new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                    ctx.getModelManager()));
        }

        /** Поза рук как у игрока: натянутый лук, предмет в руке, еда. */
        @Override
        public void render(BotEntity bot, float yaw, float partialTicks, com.mojang.blaze3d.vertex.PoseStack pose,
                           net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
            net.minecraft.world.item.ItemStack hand = bot.getMainHandItem();
            net.minecraft.client.model.HumanoidModel.ArmPose arm;
            if (bot.isUsingItem() && hand.is(net.minecraft.world.item.Items.BOW)) arm = net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW;
            else if (hand.isEmpty()) arm = net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
            else arm = net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
            getModel().rightArmPose = arm;
            getModel().leftArmPose = arm == net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW
                    ? net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY : net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
            super.render(bot, yaw, partialTicks, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(BotEntity bot) {
            // по имени: после возрождения у бота новая сущность, а скин должен остаться тем же
            String key = bot.getCustomName() != null ? bot.getCustomName().getString() : bot.getStringUUID();
            return TEXTURES[Math.floorMod(key.hashCode(), TEXTURES.length)];
        }
    }

    /** Любой «человечек»-моб (бот Murder Mystery, тело) — модель игрока, скин по имени. */
    public static final class HumanRenderer<T extends net.minecraft.world.entity.Mob> extends HumanoidMobRenderer<T, PlayerModel<T>> {
        public HumanRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        }

        @Override
        public void render(T bot, float yaw, float partialTicks, com.mojang.blaze3d.vertex.PoseStack pose,
                           net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
            net.minecraft.world.item.ItemStack hand = bot.getMainHandItem();
            getModel().rightArmPose = bot.isUsingItem() && hand.is(net.minecraft.world.item.Items.BOW)
                    ? net.minecraft.client.model.HumanoidModel.ArmPose.BOW_AND_ARROW
                    : hand.isEmpty() ? net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY : net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
            super.render(bot, yaw, partialTicks, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(T bot) {
            String key = bot.getCustomName() != null ? bot.getCustomName().getString() : bot.getStringUUID();
            return BotRenderer.TEXTURES[Math.floorMod(key.hashCode(), BotRenderer.TEXTURES.length)];
        }
    }
}
