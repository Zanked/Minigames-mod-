package com.example.miniconsole.movers;

/** Звук игр на программном 3D-движке: эффекты по id и фоновая музыка («» — тишина). */
public interface MAudio {
    void sfx(String id, float pitch, float vol);

    void music(String id);
}
