package com.example.miniconsole.fps.client;

import com.example.miniconsole.MiniConsole;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/** Шейдеры 3D-игры и формат вершин: позиция, цвет (альфа = ветер), UV1 (материал|AO, свет ламп), нормаль. */
@EventBusSubscriber(modid = MiniConsole.MODID, value = Dist.CLIENT)
public final class FpsShaders {
    private FpsShaders() {}

    public static final VertexFormat FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("Color", VertexFormatElement.COLOR)
            .add("UV1", VertexFormatElement.UV1)
            .add("Normal", VertexFormatElement.NORMAL)
            .padding(1)
            .build();

    /** Интерфейс: позиция, UV (атлас/локальные координаты), цвет, UV1 (режим|размытие, параметр), UV2 (полуразмеры×4). */
    public static final VertexFormat UI_FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("UV0", VertexFormatElement.UV0)
            .add("Color", VertexFormatElement.COLOR)
            .add("UV1", VertexFormatElement.UV1)
            .add("UV2", VertexFormatElement.UV2)
            .build();

    public static ShaderInstance world, shadow, sky, post, ui;

    public static String error;

    /** Шейдер с ошибкой не роняет игру: 3D-режим просто сообщит о проблеме. */
    @SubscribeEvent
    public static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), rl("fps_world"), FORMAT), s -> world = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), rl("fps_shadow"), FORMAT), s -> shadow = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), rl("fps_sky"), DefaultVertexFormat.POSITION), s -> sky = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), rl("fps_post"), DefaultVertexFormat.POSITION), s -> post = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), rl("fps_ui"), UI_FORMAT), s -> ui = s);
            error = null;
        } catch (IOException ex) {
            error = ex.getMessage();
            com.mojang.logging.LogUtils.getLogger().error("FPS shaders failed", ex);
        }
    }

    private static ResourceLocation rl(String p) {
        return ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, p);
    }

    public static boolean ready() {
        return world != null && shadow != null && sky != null && post != null && ui != null;
    }
}
