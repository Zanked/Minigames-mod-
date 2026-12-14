package com.example.miniconsole.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** Цвет комплекта "телевизор + приставка". */
public enum DeviceColor implements StringRepresentable {
    YELLOW("yellow"), MINT("mint"), PINK("pink"), BLUE("blue");

    public static final Codec<DeviceColor> CODEC = StringRepresentable.fromEnum(DeviceColor::values);
    private final String name;

    DeviceColor(String name) { this.name = name; }

    @Override
    public String getSerializedName() { return name; }
}
