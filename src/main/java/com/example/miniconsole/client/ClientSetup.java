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
@EventBusSubscriber(modid = MiniConsole.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(BotRegistry.BOT.get(), BotRenderer::new);
    }

    public static final class BotRenderer extends HumanoidMobRenderer<BotEntity, PlayerModel<BotEntity>> {
        private static final String[] SKINS = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};
        private static final ResourceLocation[] TEXTURES = new ResourceLocation[SKINS.length];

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

        @Override
        public ResourceLocation getTextureLocation(BotEntity bot) {
            // по имени: после возрождения у бота новая сущность, а скин должен остаться тем же
            String key = bot.getCustomName() != null ? bot.getCustomName().getString() : bot.getStringUUID();
            return TEXTURES[Math.floorMod(key.hashCode(), TEXTURES.length)];
        }
    }
}
